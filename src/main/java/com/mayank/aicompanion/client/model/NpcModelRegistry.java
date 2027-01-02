package com.mayank.aicompanion.client.model;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mayank.aicompanion.AiCompanionMod;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * V3.1.0 Independent 3D Model & Animation Registry (REAL YSM Models + Animations, ZERO Player Mirroring!).
 * Load Order:
 * 1. REAL YSM Built-in Models (all 27 models from installed yes_steve_model mod via FabricLoader NIO Path,
 *    including Default, Wine Fox Taisho Maid, MoMo, Elf, Nine-tailed, Saintess, Astronaut, Kongfu, JK, etc.!).
 * 2. External Custom Models in config/aicompanion/models/ & config/yes_steve_model/custom/ (.geo.json/main.json + .png).
 * 3. Built-in Bundled Fallback Models (5 anime models if YSM is not installed).
 */
public class NpcModelRegistry {

    public enum Category {
        YSM("YSM"),
        CUSTOM("Custom"),
        BUILTIN("Built-in");

        public final String label;
        Category(String label) { this.label = label; }
    }

    public static class LoadedNpcModel {
        public final String id;
        public final String displayName;
        public final Category category;
        public final String sourceTag;
        public final BedrockGeometryParser.ParsedModel geometry;
        public final BedrockAnimationParser.AnimationSet animations;
        public final float renderScale;
        public final boolean isYsmNative;
        public final Map<String, Identifier> textures = new LinkedHashMap<>();

        public LoadedNpcModel(String id, String displayName, Category category, String sourceTag,
                              BedrockGeometryParser.ParsedModel geometry,
                              BedrockAnimationParser.AnimationSet animations,
                              float renderScale, boolean isYsmNative) {
            this.id = id;
            this.displayName = displayName;
            this.category = category;
            this.sourceTag = sourceTag;
            this.geometry = geometry;
            this.animations = animations;
            this.renderScale = renderScale;
            this.isYsmNative = isYsmNative;
        }

        public List<String> getTextureNames() {
            return new ArrayList<>(textures.keySet());
        }

        public Identifier resolveTexture(@Nullable String texName) {
            if (texName != null && textures.containsKey(texName)) {
                return textures.get(texName);
            }
            if (!textures.isEmpty()) {
                return textures.values().iterator().next();
            }
            return Identifier.ofVanilla("textures/entity/player/wide/steve.png");
        }
    }

    public static class PreviewState {
        public final UUID entityUuid;
        public final String modelId;
        public final String textureId;
        public final String previewAnim;

        public PreviewState(UUID entityUuid, String modelId, String textureId, String previewAnim) {
            this.entityUuid = entityUuid;
            this.modelId = modelId;
            this.textureId = textureId;
            this.previewAnim = previewAnim;
        }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Map<String, LoadedNpcModel> MODELS = new LinkedHashMap<>();
    private static final Set<String> FAVORITES = new HashSet<>();
    private static boolean initialized = false;
    private static boolean favoritesLoaded = false;
    private static int ysmLoadedCount = 0;

    @Nullable
    private static PreviewState activePreview = null;

    public static void setPreview(UUID entityUuid, String modelId, String textureId, String previewAnim) {
        activePreview = new PreviewState(entityUuid, modelId, textureId, previewAnim);
    }

    public static void clearPreview() {
        activePreview = null;
    }

    @Nullable
    public static PreviewState getPreview(UUID entityUuid) {
        return (activePreview != null && activePreview.entityUuid.equals(entityUuid)) ? activePreview : null;
    }

    public static int getYsmLoadedCount() {
        ensureLoaded();
        return ysmLoadedCount;
    }

    public static void ensureLoaded() {
        if (!initialized) {
            reloadAll();
        }
    }

    public static List<LoadedNpcModel> getAllModels(boolean forceRefresh) {
        loadFavoritesOnce();
        if (!initialized || forceRefresh) {
            reloadAll();
        }
        List<LoadedNpcModel> list = new ArrayList<>(MODELS.values());
        list.sort(Comparator
                .comparing((LoadedNpcModel m) -> !isFavorite(m.id))
                .thenComparingInt(m -> m.category.ordinal())
                .thenComparing(m -> m.displayName.toLowerCase(Locale.ROOT)));
        return list;
    }

    @Nullable
    public static LoadedNpcModel getModel(@Nullable String id) {
        ensureLoaded();
        if (id != null && MODELS.containsKey(id)) {
            return MODELS.get(id);
        }
        if (MODELS.containsKey("ysm_default")) {
            return MODELS.get("ysm_default");
        }
        if (MODELS.containsKey("kitsune_fox")) {
            return MODELS.get("kitsune_fox");
        }
        return MODELS.isEmpty() ? null : MODELS.values().iterator().next();
    }

    public static Path getCustomModelsDir() {
        return FabricLoader.getInstance().getConfigDir().resolve("aicompanion").resolve("models");
    }

    public static void reloadAll() {
        initialized = true;
        loadFavoritesOnce();
        MODELS.clear();
        ysmLoadedCount = 0;

        ensureCustomDirHelperFile();

        // 1. Load ALL real YSM built-in models directly from installed yes_steve_model mod!
        loadInstalledYsmBuiltinModels();

        // 2. Scan external custom folders (.minecraft/config/aicompanion/models/ & config/yes_steve_model/custom/)
        scanExternalDir(getCustomModelsDir(), "Custom");
        Path ysmCustom = FabricLoader.getInstance().getConfigDir().resolve("yes_steve_model").resolve("custom");
        if (Files.isDirectory(ysmCustom)) {
            scanExternalDir(ysmCustom, "YSM Custom");
        }

        // 3. Load bundled built-in anime models
        loadBundledModels();

        AiCompanionMod.LOGGER.info("NpcModelRegistry loaded {} total models ({} real YSM models)!", MODELS.size(), ysmLoadedCount);
    }

    // ---- 1. DIRECT REAL YSM BUILT-IN MODEL LOADER (Via FabricLoader ModContainer NIO!) ----
    private static void loadInstalledYsmBuiltinModels() {
        Optional<ModContainer> ysmMod = FabricLoader.getInstance().getModContainer("yes_steve_model");
        if (ysmMod.isEmpty()) {
            ysmMod = FabricLoader.getInstance().getModContainer("yesstevemodel");
        }
        if (ysmMod.isEmpty()) return;

        Optional<Path> builtinOpt = ysmMod.get().findPath("assets/yes_steve_model/builtin");
        if (builtinOpt.isEmpty() || !Files.isDirectory(builtinOpt.get())) return;

        Path builtinRoot = builtinOpt.get();
        List<Path> ysmJsonPaths = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(builtinRoot, 4)) {
            walk.filter(p -> Files.isRegularFile(p)
                            && p.getFileName().toString().equalsIgnoreCase("ysm.json"))
                    .sorted()
                    .forEach(ysmJsonPaths::add);
        } catch (Throwable t) {
            AiCompanionMod.LOGGER.warn("Failed walking YSM builtin models: {}", t.getMessage());
            return;
        }

        for (Path ysmJsonPath : ysmJsonPaths) {
            try {
                Path modelDir = ysmJsonPath.getParent();
                if (modelDir == null) continue;
                loadYsmModelFolder(modelDir, builtinRoot, Category.YSM, "YSM Real");
            } catch (Throwable t) {
                AiCompanionMod.LOGGER.warn("Skipping YSM model {}: {}", ysmJsonPath, t.getMessage());
            }
        }
    }

    private static void loadYsmModelFolder(Path modelDir, Path builtinRoot, Category category, String sourceTag) throws Exception {
        String rawJson = Files.readString(modelDir.resolve("ysm.json"), StandardCharsets.UTF_8);
        JsonObject root = JsonParser.parseString(rawJson).getAsJsonObject();
        if (!root.has("files") || !root.get("files").isJsonObject()) return;
        JsonObject files = root.getAsJsonObject("files");
        if (!files.has("player") || !files.get("player").isJsonObject()) return;
        JsonObject player = files.getAsJsonObject("player");

        // Resolve main geometry path
        String mainGeoRel = "models/main.json";
        if (player.has("model") && player.get("model").isJsonObject()) {
            JsonObject mObj = player.getAsJsonObject("model");
            if (mObj.has("main") && mObj.get("main").isJsonPrimitive()) {
                mainGeoRel = mObj.get("main").getAsString();
            }
        }
        Path geoPath = modelDir.resolve(mainGeoRel);
        if (!Files.isRegularFile(geoPath)) return;

        BedrockGeometryParser.ParsedModel geom = BedrockGeometryParser.parse(Files.readString(geoPath, StandardCharsets.UTF_8));
        if (geom == null) return;

        // Resolve main animation path
        BedrockAnimationParser.AnimationSet anims = new BedrockAnimationParser.AnimationSet();
        if (player.has("animation") && player.get("animation").isJsonObject()) {
            JsonObject aObj = player.getAsJsonObject("animation");
            if (aObj.has("main") && aObj.get("main").isJsonPrimitive()) {
                Path animPath = modelDir.resolve(aObj.get("main").getAsString());
                if (Files.isRegularFile(animPath)) {
                    anims = BedrockAnimationParser.parse(Files.readString(animPath, StandardCharsets.UTF_8));
                }
            }
        }

        // Resolve height_scale from properties (YSM anime models default to 0.7F when tall, 1.0F for standard 24px head)
        float scale = geom.headPivotY > 26.0F ? 0.7F : 1.0F;
        if (root.has("properties") && root.get("properties").isJsonObject()) {
            JsonObject props = root.getAsJsonObject("properties");
            if (props.has("height_scale") && props.get("height_scale").isJsonPrimitive()) {
                float hs = props.get("height_scale").getAsFloat();
                if (hs >= 0.3F && hs <= 1.5F) {
                    scale = hs;
                }
            }
        }

        // Build stable unique ID (e.g. "ysm_default", "ysm_wine_fox_01_taisho_maid", "ysm_wine_fox_14_momo")
        String relFolder = builtinRoot.relativize(modelDir).toString().replace('\\', '/');
        String id = "ysm_" + sanitizeId(relFolder.replace('/', '_'));

        // Resolve clean English display name from lang/en_us.json or metadata.name
        String displayName = prettifyName(modelDir.getFileName().toString());
        if (root.has("metadata") && root.get("metadata").isJsonObject()) {
            JsonObject meta = root.getAsJsonObject("metadata");
            if (meta.has("name") && meta.get("name").isJsonPrimitive()) {
                String mn = stripFormattingCodes(meta.get("name").getAsString());
                if (!mn.isBlank() && !mn.startsWith("{")) displayName = mn;
            }
        }
        Path enLang = modelDir.resolve("lang/en_us.json");
        if (Files.isRegularFile(enLang)) {
            try {
                JsonObject langObj = JsonParser.parseString(Files.readString(enLang, StandardCharsets.UTF_8)).getAsJsonObject();
                if (langObj.has("metadata.name") && langObj.get("metadata.name").isJsonPrimitive()) {
                    String ln = stripFormattingCodes(langObj.get("metadata.name").getAsString());
                    if (!ln.isBlank()) displayName = ln;
                }
            } catch (Throwable ignored) {
            }
        }

        LoadedNpcModel model = new LoadedNpcModel(id, displayName, category, sourceTag, geom, anims, scale, true);

        // Register all texture variants via NativeImageBackedTexture (safe for uppercase/Unicode filenames!)
        if (player.has("texture") && player.get("texture").isJsonArray()) {
            for (JsonElement texEl : player.getAsJsonArray("texture")) {
                String texRel = null;
                if (texEl.isJsonPrimitive()) {
                    texRel = texEl.getAsString();
                } else if (texEl.isJsonObject() && texEl.getAsJsonObject().has("uv")) {
                    texRel = texEl.getAsJsonObject().get("uv").getAsString();
                }
                if (texRel == null || texRel.isBlank()) continue;
                Path texPath = modelDir.resolve(texRel);
                if (!Files.isRegularFile(texPath)) continue;

                String texFileName = texPath.getFileName().toString();
                String texVariant = stripExt(texFileName);
                Identifier texId = registerDynamicTexture(id + "_" + sanitizeId(texVariant), Files.readAllBytes(texPath));
                if (texId != null) {
                    model.textures.put(texVariant, texId);
                }
            }
        }

        if (!model.textures.isEmpty()) {
            MODELS.put(id, model);
            if (category == Category.YSM) ysmLoadedCount++;
        }
    }

    private static void ensureCustomDirHelperFile() {
        try {
            Path dir = getCustomModelsDir();
            Files.createDirectories(dir);
            Path guide = dir.resolve("HOW_TO_ADD_MODELS.txt");
            if (!Files.exists(guide)) {
                String content = String.join(System.lineSeparator(),
                        "=== How to add Custom 3D Models & Animations to Companion NPC ===",
                        "1. If Yes Steve Model (YSM) is installed, all 27 real YSM built-in models load automatically!",
                        "2. You can also drop any unencrypted Bedrock / Blockbench / YSM model folder OR .zip here:",
                        "   config/aicompanion/models/my_character/",
                        "     - model.geo.json  (or main.json / *.geo.json)",
                        "     - animations.animation.json  (optional)",
                        "     - default.png  (plus extra .png skin variants)",
                        "3. Click Refresh inside the Companion Models GUI in-game!"
                );
                Files.writeString(guide, content, StandardCharsets.UTF_8);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void loadBundledModels() {
        Object[][] specs = {
                {"kitsune_fox", "Kitsune Fox Girl", new String[]{"mint", "sakura", "midnight"}},
                {"neko_maid", "Neko Cat Girl", new String[]{"classic", "sky"}},
                {"shadow_ninja", "Shadow Ninja", new String[]{"cyan", "crimson"}},
                {"valkyrie_knight", "Valkyrie Knight", new String[]{"azure", "rose"}},
                {"classic_adventurer", "Adventurer", new String[]{"ranger", "explorer"}}
        };

        ResourceManager rm = MinecraftClient.getInstance().getResourceManager();
        for (Object[] spec : specs) {
            String id = (String) spec[0];
            String name = (String) spec[1];
            String[] variants = (String[]) spec[2];
            try {
                String geoJson = readResourceText(rm, Identifier.of(AiCompanionMod.MOD_ID, "npc_models/" + id + "/model.geo.json"));
                if (geoJson == null) continue;

                BedrockGeometryParser.ParsedModel geom = BedrockGeometryParser.parse(geoJson);
                if (geom == null) continue;

                String animJson = readResourceText(rm, Identifier.of(AiCompanionMod.MOD_ID, "npc_models/" + id + "/animations.animation.json"));
                BedrockAnimationParser.AnimationSet anims = animJson != null
                        ? BedrockAnimationParser.parse(animJson)
                        : new BedrockAnimationParser.AnimationSet();

                LoadedNpcModel model = new LoadedNpcModel(id, name, Category.BUILTIN, "Built-in", geom, anims, 0.9375F, false);
                for (String var : variants) {
                    model.textures.put(var, Identifier.of(AiCompanionMod.MOD_ID, "npc_models/" + id + "/" + var + ".png"));
                }
                MODELS.put(id, model);
            } catch (Throwable t) {
                AiCompanionMod.LOGGER.warn("Failed to load built-in NPC model {}: {}", id, t.getMessage());
            }
        }
    }

    @Nullable
    private static String readResourceText(ResourceManager rm, Identifier id) {
        try {
            Optional<Resource> res = rm.getResource(id);
            if (res.isEmpty()) return null;
            try (InputStream is = res.get().getInputStream()) {
                return new String(is.readAllBytes(), StandardCharsets.UTF_8);
            }
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void scanExternalDir(Path dir, String sourceTag) {
        if (!Files.isDirectory(dir)) return;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
            for (Path child : ds) {
                String fn = child.getFileName().toString();
                if (fn.startsWith(".")) continue;
                if (Files.isDirectory(child)) {
                    if (Files.isRegularFile(child.resolve("ysm.json"))) {
                        try {
                            loadYsmModelFolder(child, dir, Category.CUSTOM, sourceTag);
                        } catch (Throwable ignored) {
                        }
                    } else {
                        tryLoadExternalFolder(child, sourceTag);
                    }
                } else if (fn.toLowerCase(Locale.ROOT).endsWith(".zip")) {
                    tryLoadExternalZip(child, sourceTag);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void tryLoadExternalFolder(Path folder, String sourceTag) {
        try {
            Path geoFile = findFileRecursive(folder, ".geo.json", "main.json", "model.json");
            if (geoFile == null) return;

            BedrockGeometryParser.ParsedModel geom = BedrockGeometryParser.parse(Files.readString(geoFile, StandardCharsets.UTF_8));
            if (geom == null) return;

            Path animFile = findFileRecursive(folder, ".animation.json", "main.animation.json", "animations.json");
            BedrockAnimationParser.AnimationSet anims = animFile != null
                    ? BedrockAnimationParser.parse(Files.readString(animFile, StandardCharsets.UTF_8))
                    : new BedrockAnimationParser.AnimationSet();

            float scale = geom.headPivotY > 26.0F ? 0.7F : 0.9375F;
            boolean isYsm = geom.headPivotY > 26.0F;
            String rawName = folder.getFileName().toString();
            String id = "custom_" + sanitizeId(rawName);
            LoadedNpcModel model = new LoadedNpcModel(id, prettifyName(rawName), Category.CUSTOM, sourceTag, geom, anims, scale, isYsm);

            for (Path png : collectPngsRecursive(folder)) {
                String texName = stripExt(png.getFileName().toString());
                Identifier texId = registerDynamicTexture(id + "_" + sanitizeId(texName), Files.readAllBytes(png));
                if (texId != null) {
                    model.textures.put(texName, texId);
                }
            }
            if (!model.textures.isEmpty()) {
                MODELS.put(id, model);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void tryLoadExternalZip(Path zipPath, String sourceTag) {
        try (ZipFile zip = new ZipFile(zipPath.toFile())) {
            String geoText = null;
            String animText = null;
            Map<String, byte[]> pngBytes = new LinkedHashMap<>();

            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry ze = entries.nextElement();
                if (ze.isDirectory()) continue;
                String name = ze.getName();
                String base = name.contains("/") ? name.substring(name.lastIndexOf('/') + 1) : name;
                String baseLow = base.toLowerCase(Locale.ROOT);

                if (geoText == null && (baseLow.endsWith(".geo.json") || baseLow.equals("main.json") || baseLow.equals("model.json"))) {
                    try (InputStream is = zip.getInputStream(ze)) {
                        geoText = new String(is.readAllBytes(), StandardCharsets.UTF_8);
                    }
                } else if (animText == null && (baseLow.endsWith(".animation.json") || baseLow.equals("animations.json"))) {
                    try (InputStream is = zip.getInputStream(ze)) {
                        animText = new String(is.readAllBytes(), StandardCharsets.UTF_8);
                    }
                } else if (baseLow.endsWith(".png") && !baseLow.contains("icon") && !baseLow.contains("arm") && !name.toLowerCase(Locale.ROOT).contains("avatar/")) {
                    try (InputStream is = zip.getInputStream(ze)) {
                        pngBytes.put(stripExt(base), is.readAllBytes());
                    }
                }
            }

            if (geoText == null || pngBytes.isEmpty()) return;
            BedrockGeometryParser.ParsedModel geom = BedrockGeometryParser.parse(geoText);
            if (geom == null) return;

            BedrockAnimationParser.AnimationSet anims = animText != null
                    ? BedrockAnimationParser.parse(animText)
                    : new BedrockAnimationParser.AnimationSet();

            float scale = geom.headPivotY > 26.0F ? 0.7F : 0.9375F;
            boolean isYsm = geom.headPivotY > 26.0F;
            String rawName = stripExt(zipPath.getFileName().toString());
            String id = "custom_" + sanitizeId(rawName);
            LoadedNpcModel model = new LoadedNpcModel(id, prettifyName(rawName), Category.CUSTOM, sourceTag + " ZIP", geom, anims, scale, isYsm);

            for (Map.Entry<String, byte[]> pe : pngBytes.entrySet()) {
                Identifier texId = registerDynamicTexture(id + "_" + sanitizeId(pe.getKey()), pe.getValue());
                if (texId != null) {
                    model.textures.put(pe.getKey(), texId);
                }
            }
            if (!model.textures.isEmpty()) {
                MODELS.put(id, model);
            }
        } catch (Throwable ignored) {
        }
    }

    @Nullable
    private static Identifier registerDynamicTexture(String key, byte[] bytes) {
        try {
            NativeImage image = NativeImage.read(new ByteArrayInputStream(bytes));
            NativeImageBackedTexture tex = new NativeImageBackedTexture(image);
            Identifier id = Identifier.of(AiCompanionMod.MOD_ID, "dynamic/" + sanitizeId(key));
            MinecraftClient.getInstance().getTextureManager().registerTexture(id, tex);
            return id;
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Nullable
    private static Path findFileRecursive(Path dir, String... suffixesOrExact) {
        try (Stream<Path> walk = Files.walk(dir, 3)) {
            List<Path> found = walk.filter(Files::isRegularFile).toList();
            for (String target : suffixesOrExact) {
                for (Path p : found) {
                    String low = p.getFileName().toString().toLowerCase(Locale.ROOT);
                    if (low.equals(target) || low.endsWith(target)) {
                        return p;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static List<Path> collectPngsRecursive(Path dir) {
        List<Path> out = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(dir, 3)) {
            walk.filter(Files::isRegularFile).forEach(p -> {
                String low = p.getFileName().toString().toLowerCase(Locale.ROOT);
                String fullLow = p.toString().toLowerCase(Locale.ROOT).replace('\\', '/');
                if (low.endsWith(".png") && !low.contains("icon") && !low.contains("arm")
                        && !fullLow.contains("/avatar/") && !fullLow.contains("/avatars/")
                        && !fullLow.contains("/gui/") && !fullLow.contains("/pbr/")) {
                    out.add(p);
                }
            });
        } catch (Throwable ignored) {
        }
        return out;
    }

    // ---- FAVORITES ----
    public static boolean isFavorite(String modelId) {
        loadFavoritesOnce();
        return FAVORITES.contains(modelId);
    }

    public static void toggleFavorite(String modelId) {
        loadFavoritesOnce();
        if (FAVORITES.contains(modelId)) FAVORITES.remove(modelId);
        else FAVORITES.add(modelId);
        saveFavorites();
    }

    private static Path getFavoritesFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("aicompanion_favorites.json");
    }

    private static void loadFavoritesOnce() {
        if (favoritesLoaded) return;
        favoritesLoaded = true;
        Path path = getFavoritesFile();
        if (!Files.exists(path)) return;
        try {
            JsonElement el = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
            if (el.isJsonArray()) {
                for (JsonElement item : el.getAsJsonArray()) {
                    if (item.isJsonPrimitive()) FAVORITES.add(item.getAsString());
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void saveFavorites() {
        try {
            JsonArray arr = new JsonArray();
            List<String> sorted = new ArrayList<>(FAVORITES);
            Collections.sort(sorted);
            for (String s : sorted) arr.add(s);
            Files.createDirectories(getFavoritesFile().getParent());
            Files.writeString(getFavoritesFile(), GSON.toJson(arr), StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
        }
    }

    public static String sanitizeId(String raw) {
        String s = raw == null ? "custom" : raw.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
        return s.isEmpty() ? "custom" : s;
    }

    private static String stripExt(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private static String stripFormattingCodes(String s) {
        if (s == null) return "";
        return s.replaceAll("§[0-9a-fk-orA-FK-OR]", "").trim();
    }

    public static String prettifyName(String raw) {
        String clean = stripFormattingCodes(raw).replace('_', ' ').replace('-', ' ').trim();
        String[] words = clean.split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0)));
            if (w.length() > 1) sb.append(w.substring(1));
        }
        return sb.length() > 0 ? sb.toString() : raw;
    }
}
