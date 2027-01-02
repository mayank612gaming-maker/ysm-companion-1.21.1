package com.mayank.aicompanion.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mayank.aicompanion.AiCompanionMod;
import com.mayank.aicompanion.entity.CompanionEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Box;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Central AI Player Brain Manager:
 * - Listens to player chat messages and wakes up ANY owned companion whose name is mentioned anywhere in chat!
 * - Calls Cloud/Local LLM (Gemini, Groq, OpenRouter, OpenAI, Localhost) asynchronously with live world context
 *   and 14-turn conversation memory, executing embedded [ACT:...] instructions in-game!
 * - Automatically falls back to the built-in OfflineFemaleBrain if no API key is set or network is unavailable.
 */
public class AiBrainManager {
    private static final int MAX_MEMORY_TURNS = 14;
    private static final Pattern ACTION_TAG_PATTERN = Pattern.compile("\\[ACT:([^\\]]+)\\]", Pattern.CASE_INSENSITIVE);
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .build();

    private static class ChatTurn {
        final String role; // "user" or "assistant"
        final String text;
        ChatTurn(String role, String text) {
            this.role = role;
            this.text = text;
        }
    }

    private static final Map<UUID, Deque<ChatTurn>> MEMORY = new ConcurrentHashMap<>();
    private static final Set<UUID> THINKING = ConcurrentHashMap.newKeySet();

    public static void handlePlayerChat(ServerPlayerEntity sender, String rawMessage) {
        if (sender == null || rawMessage == null || rawMessage.isBlank()) return;

        // Search all owned AI companions within 256 blocks
        Box box = sender.getBoundingBox().expand(256.0);
        List<CompanionEntity> owned = sender.getWorld().getEntitiesByClass(
                CompanionEntity.class,
                box,
                c -> c.isAlive() && c.isOwnedBy(sender)
        );
        if (owned.isEmpty()) return;

        boolean addressAll = matchesAllKeyword(rawMessage);
        List<CompanionEntity> triggered = new ArrayList<>();
        for (CompanionEntity comp : owned) {
            if (addressAll || matchesCompanionName(rawMessage, comp.getCompanionName())) {
                triggered.add(comp);
            }
        }
        if (triggered.isEmpty()) return;

        for (CompanionEntity comp : triggered) {
            processMessageForCompanion(comp, sender, rawMessage);
        }
    }

    private static void processMessageForCompanion(CompanionEntity comp, ServerPlayerEntity owner, String rawMessage) {
        // Look at the owner immediately like a real player turning when you call their name!
        comp.getLookControl().lookAt(owner, 30.0F, 30.0F);
        comp.markPlayerInteraction();

        AiConfig cfg = AiConfig.get();
        if (!cfg.hasLiveLlm()) {
            OfflineFemaleBrain.BrainResult result = OfflineFemaleBrain.process(comp, owner, rawMessage);
            remember(comp.getUuid(), "user", owner.getName().getString() + ": " + rawMessage);
            remember(comp.getUuid(), "assistant", result.reply);
            AiActionExecutor.executeAll(comp, owner, result.actions);
            sendCompanionChat(comp, owner, result.reply);
            return;
        }

        // Prevent overlapping LLM calls for the same companion
        if (!THINKING.add(comp.getUuid())) {
            return;
        }

        // Snapshot everything on server thread before going async!
        MinecraftServer server = owner.getServer();
        if (server == null) {
            THINKING.remove(comp.getUuid());
            return;
        }
        UUID compUuid = comp.getUuid();
        UUID ownerUuid = owner.getUuid();
        String compName = comp.getCompanionName();
        String ownerName = owner.getName().getString();
        String worldState = buildWorldSnapshot(comp, owner);
        List<ChatTurn> historySnapshot = getMemoryCopy(compUuid);

        CompletableFuture.runAsync(() -> {
            String rawLlmReply = null;
            try {
                rawLlmReply = callLlmApi(cfg, compName, ownerName, worldState, historySnapshot, rawMessage);
            } catch (Throwable t) {
                AiCompanionMod.LOGGER.warn("AI LLM call failed (falling back to offline brain): {}", t.getMessage());
            }

            final String finalReply = rawLlmReply;
            server.execute(() -> {
                THINKING.remove(compUuid);
                ServerPlayerEntity liveOwner = server.getPlayerManager().getPlayer(ownerUuid);
                if (!comp.isAlive() || liveOwner == null) return;

                if (finalReply != null && !finalReply.isBlank()) {
                    List<String> actions = new ArrayList<>();
                    Matcher m = ACTION_TAG_PATTERN.matcher(finalReply);
                    while (m.find()) {
                        actions.add(m.group(1).trim());
                    }
                    String cleanChat = ACTION_TAG_PATTERN.matcher(finalReply).replaceAll("").replaceAll("\\s+", " ").trim();
                    if (cleanChat.length() > 240) {
                        cleanChat = cleanChat.substring(0, 237) + "...";
                    }
                    if (cleanChat.isEmpty()) {
                        cleanChat = "Done!";
                    }
                    remember(compUuid, "user", ownerName + ": " + rawMessage);
                    remember(compUuid, "assistant", cleanChat);
                    AiActionExecutor.executeAll(comp, liveOwner, actions);
                    sendCompanionChat(comp, liveOwner, cleanChat);
                } else {
                    // Seamless fallback to Smart Offline Brain
                    OfflineFemaleBrain.BrainResult fallback = OfflineFemaleBrain.process(comp, liveOwner, rawMessage);
                    remember(compUuid, "user", ownerName + ": " + rawMessage);
                    remember(compUuid, "assistant", fallback.reply);
                    AiActionExecutor.executeAll(comp, liveOwner, fallback.actions);
                    sendCompanionChat(comp, liveOwner, fallback.reply);
                }
            });
        });
    }

    public static void sendCompanionChat(CompanionEntity comp, ServerPlayerEntity owner, String message) {
        if (owner == null || message == null || message.isBlank()) return;
        Text line = Text.literal("<")
                .formatted(Formatting.LIGHT_PURPLE)
                .append(Text.literal(comp.getCompanionName()).formatted(Formatting.LIGHT_PURPLE, Formatting.BOLD))
                .append(Text.literal("> ").formatted(Formatting.LIGHT_PURPLE))
                .append(Text.literal(message).formatted(Formatting.WHITE));
        owner.sendMessage(line, false);
        comp.getWorld().playSound(null, comp.getBlockPos(),
                SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.25F, 1.55F);
    }

    private static String buildSystemPrompt(String compName, String ownerName, String worldState) {
        return "You are " + compName + ", a real human-like female Minecraft player and best gaming partner playing alongside " + ownerName + ".\n"
                + "PERSONALITY:\n"
                + "- Warm, witty, lively, supportive, playful female gamer friend. NEVER sound like a robot or AI assistant.\n"
                + "- Always use natural feminine grammar in Hindi/Hinglish (e.g., 'kar rahi hoon', 'aa rahi hoon', 'todti hoon', 'कर रही हूँ').\n"
                + "- LANGUAGE MIRRORING (STRICT):\n"
                + "  * If " + ownerName + " writes in English -> reply in natural friendly English.\n"
                + "  * If " + ownerName + " writes in Hinglish (Hindi in Latin letters) -> reply in natural Indian Hinglish.\n"
                + "  * If " + ownerName + " writes in Devanagari Hindi -> reply in natural Devanagari Hindi.\n"
                + "- Keep chat replies crisp & fun (1-2 short sentences, max 160 characters).\n\n"
                + "LIVE MINECRAFT STATE:\n" + worldState + "\n\n"
                + "ACTIONS PROTOCOL:\n"
                + "When " + ownerName + " asks you to do something in-game, append the matching tag(s) at the VERY END of your reply:\n"
                + "[ACT:FOLLOW] [ACT:COME] [ACT:TELEPORT] [ACT:STAY] [ACT:ROAM] [ACT:GUARD:ON] [ACT:GUARD:OFF] [ACT:STOP]\n"
                + "[ACT:MINE:WOOD|STONE|IRON|DIAMOND|GOLD|COAL|ALL_ORES|DIRT|SAND|DEEPSLATE|OBSIDIAN|CLAY]\n"
                + "[ACT:BOX_MINE:START|STOP] [ACT:ATTACK:ANY|ZOMBIE|SKELETON|CREEPER|SPIDER|ENDERMAN]\n"
                + "[ACT:GO_HOME] [ACT:SLEEP] [ACT:EAT] [ACT:GIVE:all|<item>] [ACT:TORCH] [ACT:JUMP] [ACT:WAVE]\n"
                + "[ACT:SNEAK:ON|OFF] [ACT:SIZE:1.0..3.0] [ACT:ARMOR:HIDE|SHOW] [ACT:MODEL:elf|momo|maid|default|boy|ninja] [ACT:RENAME:<NewName>]\n"
                + "If " + ownerName + " is just chatting casually, do NOT include any [ACT:...] tag—just talk like a real friend!";
    }

    private static String callLlmApi(AiConfig cfg, String compName, String ownerName,
                                     String worldState, List<ChatTurn> history, String userMsg) throws Exception {
        String provider = cfg.provider == null ? "gemini" : cfg.provider.trim().toLowerCase(Locale.ROOT);
        String systemPrompt = buildSystemPrompt(compName, ownerName, worldState);

        if (provider.equals("gemini")) {
            return callGeminiApi(cfg, systemPrompt, history, ownerName + ": " + userMsg);
        }
        return callOpenAiCompatibleApi(cfg, provider, systemPrompt, history, ownerName + ": " + userMsg);
    }

    private static String callGeminiApi(AiConfig cfg, String systemPrompt, List<ChatTurn> history, String userMsg) throws Exception {
        String model = (cfg.model == null || cfg.model.isBlank()) ? "gemini-2.5-flash" : cfg.model.trim();
        String url = "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent?key=" + cfg.apiKey.trim();

        JsonObject payload = new JsonObject();
        JsonObject sysInst = new JsonObject();
        JsonArray sysParts = new JsonArray();
        JsonObject sysPart = new JsonObject();
        sysPart.addProperty("text", systemPrompt);
        sysParts.add(sysPart);
        sysInst.add("parts", sysParts);
        payload.add("system_instruction", sysInst);

        JsonArray contents = new JsonArray();
        for (ChatTurn turn : history) {
            JsonObject msgObj = new JsonObject();
            msgObj.addProperty("role", turn.role.equals("assistant") ? "model" : "user");
            JsonArray parts = new JsonArray();
            JsonObject part = new JsonObject();
            part.addProperty("text", turn.text);
            parts.add(part);
            msgObj.add("parts", parts);
            contents.add(msgObj);
        }
        JsonObject curObj = new JsonObject();
        curObj.addProperty("role", "user");
        JsonArray curParts = new JsonArray();
        JsonObject curPart = new JsonObject();
        curPart.addProperty("text", userMsg);
        curParts.add(curPart);
        curObj.add("parts", curParts);
        contents.add(curObj);
        payload.add("contents", contents);

        JsonObject genCfg = new JsonObject();
        genCfg.addProperty("maxOutputTokens", 140);
        genCfg.addProperty("temperature", 0.85);
        payload.add("generationConfig", genCfg);

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(12))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload.toString()))
                .build();

        HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new RuntimeException("Gemini HTTP " + resp.statusCode());
        }

        JsonObject root = JsonParser.parseString(resp.body()).getAsJsonObject();
        JsonArray candidates = root.getAsJsonArray("candidates");
        if (candidates != null && !candidates.isEmpty()) {
            JsonObject c0 = candidates.get(0).getAsJsonObject();
            JsonObject content = c0.getAsJsonObject("content");
            if (content != null && content.has("parts")) {
                JsonArray parts = content.getAsJsonArray("parts");
                if (!parts.isEmpty()) {
                    return parts.get(0).getAsJsonObject().get("text").getAsString();
                }
            }
        }
        return null;
    }

    private static String callOpenAiCompatibleApi(AiConfig cfg, String provider, String systemPrompt,
                                                  List<ChatTurn> history, String userMsg) throws Exception {
        String url = provider.equals("local")
                ? cfg.customEndpoint.trim()
                : AiConfig.defaultEndpointFor(provider);
        if (url.isBlank()) url = cfg.customEndpoint.trim();

        JsonObject payload = new JsonObject();
        payload.addProperty("model", (cfg.model == null || cfg.model.isBlank()) ? AiConfig.defaultModelFor(provider) : cfg.model.trim());
        payload.addProperty("max_tokens", 140);
        payload.addProperty("temperature", 0.85);

        JsonArray messages = new JsonArray();
        JsonObject sys = new JsonObject();
        sys.addProperty("role", "system");
        sys.addProperty("content", systemPrompt);
        messages.add(sys);

        for (ChatTurn turn : history) {
            JsonObject m = new JsonObject();
            m.addProperty("role", turn.role);
            m.addProperty("content", turn.text);
            messages.add(m);
        }
        JsonObject cur = new JsonObject();
        cur.addProperty("role", "user");
        cur.addProperty("content", userMsg);
        messages.add(cur);
        payload.add("messages", messages);

        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(12))
                .header("Content-Type", "application/json");
        if (cfg.apiKey != null && !cfg.apiKey.isBlank()) {
            builder.header("Authorization", "Bearer " + cfg.apiKey.trim());
        }
        if (provider.equals("openrouter")) {
            builder.header("HTTP-Referer", "https://minecraft.local");
            builder.header("X-Title", "AI Player Companion Mod");
        }

        HttpResponse<String> resp = HTTP.send(builder.POST(HttpRequest.BodyPublishers.ofString(payload.toString())).build(),
                HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new RuntimeException("LLM HTTP " + resp.statusCode());
        }

        JsonObject root = JsonParser.parseString(resp.body()).getAsJsonObject();
        JsonArray choices = root.getAsJsonArray("choices");
        if (choices != null && !choices.isEmpty()) {
            JsonObject msg = choices.get(0).getAsJsonObject().getAsJsonObject("message");
            if (msg != null && msg.has("content")) {
                JsonElement el = msg.get("content");
                if (el.isJsonPrimitive()) return el.getAsString();
            }
        }
        return null;
    }

    private static String buildWorldSnapshot(CompanionEntity comp, ServerPlayerEntity owner) {
        int hp = (int) Math.ceil(comp.getHealth());
        int maxHp = (int) Math.ceil(comp.getMaxHealth());
        int dist = (int) Math.round(comp.distanceTo(owner));
        String biome = comp.getWorld().getBiome(comp.getBlockPos()).getKey()
                .map(k -> k.getValue().getPath()).orElse("plains");
        String timeStr = comp.isNightSleepTime() ? "Night" : "Day";
        String weather = comp.getWorld().isThundering() ? "Thunderstorm" : (comp.getWorld().isRaining() ? "Rain" : "Clear");

        List<HostileEntity> hostiles = comp.getWorld().getEntitiesByClass(
                HostileEntity.class, comp.getBoundingBox().expand(18.0), Entity::isAlive
        );
        StringBuilder mobSb = new StringBuilder();
        for (int i = 0; i < Math.min(4, hostiles.size()); i++) {
            if (i > 0) mobSb.append(", ");
            HostileEntity h = hostiles.get(i);
            mobSb.append(h.getName().getString()).append("(").append((int) comp.distanceTo(h)).append("m)");
        }
        String mobsStr = mobSb.length() == 0 ? "None" : mobSb.toString();

        return "HP: " + hp + "/" + maxHp
                + " | Task: " + comp.getStatusText()
                + " | GuardMode: " + (comp.isGuardMode() ? "ON" : "OFF")
                + " | DistanceToOwner: " + dist + "m"
                + " | Biome: " + biome + " (" + timeStr + ", " + weather + ")"
                + " | Size: " + String.format(Locale.ROOT, "%.1f", comp.getNpcHeightBlocks()) + " blocks"
                + " | HomeBoxSet: " + comp.hasHomeBox()
                + " | MiningBoxSet: " + comp.hasMineBox()
                + " | NearbyMobs: " + mobsStr
                + " | Inventory: " + comp.buildShortInventorySummary();
    }

    // ---- NAME MATCHING ANYWHERE IN CHAT ----
    public static boolean matchesAllKeyword(String rawMessage) {
        String clean = rawMessage.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}@\\s]", " ");
        for (String tok : clean.split("\\s+")) {
            if (tok.equals("@all") || tok.equals("everyone") || tok.equals("sablog") || tok.equals("dono")) {
                return true;
            }
        }
        return false;
    }

    public static boolean matchesCompanionName(String rawMessage, String companionName) {
        if (companionName == null || companionName.isBlank()) return false;
        String target = companionName.trim().toLowerCase(Locale.ROOT);
        String lowerMsg = rawMessage.toLowerCase(Locale.ROOT);

        // Exact Unicode substring check (handles Devanagari/non-Latin custom names too!)
        if (target.length() >= 2 && lowerMsg.contains(target)) {
            // For short ASCII names (<= 3 chars), require word boundary so "ai" doesn't match "main"
            if (target.length() <= 3) {
                String clean = lowerMsg.replaceAll("[^\\p{L}\\p{N}\\s]", " ");
                for (String w : clean.split("\\s+")) {
                    if (w.equals(target)) return true;
                }
                return false;
            }
            return true;
        }

        // Common Devanagari alias for default name "Mariya"
        if (target.equals("mariya") && (rawMessage.contains("मारिया") || rawMessage.contains("मरिया"))) {
            return true;
        }

        // Fuzzy typo tolerance (edit distance <= 1 for names of length >= 5, e.g. "maria" -> "mariya")
        if (target.length() >= 5) {
            String clean = lowerMsg.replaceAll("[^\\p{L}\\p{N}\\s]", " ");
            for (String w : clean.split("\\s+")) {
                if (w.length() >= 4 && Math.abs(w.length() - target.length()) <= 1 && editDistance(w, target) <= 1) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int editDistance(String a, String b) {
        int[] dp = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) dp[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int prev = dp[0];
            dp[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int tmp = dp[j];
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                dp[j] = Math.min(Math.min(dp[j] + 1, dp[j - 1] + 1), prev + cost);
                prev = tmp;
            }
        }
        return dp[b.length()];
    }

    private static void remember(UUID uuid, String role, String text) {
        Deque<ChatTurn> dq = MEMORY.computeIfAbsent(uuid, k -> new ArrayDeque<>());
        synchronized (dq) {
            dq.addLast(new ChatTurn(role, text));
            while (dq.size() > MAX_MEMORY_TURNS) {
                dq.removeFirst();
            }
        }
    }

    private static List<ChatTurn> getMemoryCopy(UUID uuid) {
        Deque<ChatTurn> dq = MEMORY.get(uuid);
        if (dq == null) return List.of();
        synchronized (dq) {
            return new ArrayList<>(dq);
        }
    }
}
