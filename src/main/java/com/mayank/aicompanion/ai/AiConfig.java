package com.mayank.aicompanion.ai;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mayank.aicompanion.AiCompanionMod;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Persistent configuration for the AI Player Companion Brain.
 * Saved at: .minecraft/config/aicompanion_ai.json
 * Supports: gemini (Free tier), groq (Free tier), openrouter, openai, local (Termux/Ollama), offline.
 */
public class AiConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static AiConfig INSTANCE = null;

    public String provider = "gemini";
    public String apiKey = "";
    public String model = "gemini-2.5-flash";
    public String customEndpoint = "http://localhost:3001/v1/chat/completions";
    public boolean llmEnabled = true;
    public boolean ambientChat = true;

    public static Path getConfigPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("aicompanion_ai.json");
    }

    public static synchronized AiConfig get() {
        if (INSTANCE == null) {
            load();
        }
        return INSTANCE;
    }

    public static synchronized void load() {
        Path path = getConfigPath();
        if (Files.exists(path)) {
            try {
                String json = Files.readString(path, StandardCharsets.UTF_8);
                AiConfig loaded = GSON.fromJson(json, AiConfig.class);
                if (loaded != null) {
                    if (loaded.provider == null || loaded.provider.isBlank()) loaded.provider = "gemini";
                    if (loaded.apiKey == null) loaded.apiKey = "";
                    if (loaded.model == null || loaded.model.isBlank()) loaded.model = defaultModelFor(loaded.provider);
                    if (loaded.customEndpoint == null || loaded.customEndpoint.isBlank()) {
                        loaded.customEndpoint = "http://localhost:3001/v1/chat/completions";
                    }
                    INSTANCE = loaded;
                    return;
                }
            } catch (Throwable t) {
                AiCompanionMod.LOGGER.warn("Failed reading aicompanion_ai.json, resetting defaults: {}", t.getMessage());
            }
        }
        INSTANCE = new AiConfig();
        save();
    }

    public static synchronized void save() {
        if (INSTANCE == null) INSTANCE = new AiConfig();
        try {
            Path path = getConfigPath();
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(INSTANCE), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            AiCompanionMod.LOGGER.warn("Failed saving aicompanion_ai.json: {}", t.getMessage());
        }
    }

    public boolean hasLiveLlm() {
        if (!llmEnabled) return false;
        String p = provider == null ? "offline" : provider.trim().toLowerCase(Locale.ROOT);
        if (p.equals("offline")) return false;
        if (p.equals("local")) return customEndpoint != null && !customEndpoint.isBlank();
        return apiKey != null && !apiKey.trim().isEmpty();
    }

    public String getStatusSummary() {
        if (!llmEnabled || "offline".equalsIgnoreCase(provider)) {
            return "Offline Female AI Brain (Active)";
        }
        if (hasLiveLlm()) {
            return "LIVE LLM (" + provider.toUpperCase(Locale.ROOT) + " / " + model + ")";
        }
        return "Smart Offline AI (Add " + provider.toUpperCase(Locale.ROOT) + " key for Cloud LLM)";
    }

    public static String defaultModelFor(String provider) {
        if (provider == null) return "gemini-2.5-flash";
        return switch (provider.trim().toLowerCase(Locale.ROOT)) {
            case "groq" -> "llama-3.3-70b-versatile";
            case "openrouter" -> "meta-llama/llama-3.3-70b-instruct:free";
            case "openai" -> "gpt-4o-mini";
            case "local" -> "default";
            case "offline" -> "offline-brain";
            default -> "gemini-2.5-flash";
        };
    }

    public static String defaultEndpointFor(String provider) {
        if (provider == null) return "";
        return switch (provider.trim().toLowerCase(Locale.ROOT)) {
            case "groq" -> "https://api.groq.com/openai/v1/chat/completions";
            case "openrouter" -> "https://openrouter.ai/api/v1/chat/completions";
            case "openai" -> "https://api.openai.com/v1/chat/completions";
            case "local" -> "http://localhost:3001/v1/chat/completions";
            default -> "";
        };
    }
}
