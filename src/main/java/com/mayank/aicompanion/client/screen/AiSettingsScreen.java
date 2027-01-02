package com.mayank.aicompanion.client.screen;

import com.mayank.aicompanion.ai.AiConfig;
import com.mayank.aicompanion.network.UpdateAiConfigPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

/**
 * In-Game AI Brain & API Settings Screen.
 * Lets the player configure Gemini (Free), Groq (Free), OpenRouter, OpenAI, Localhost, or Offline Brain
 * without ever leaving Minecraft!
 */
public class AiSettingsScreen extends Screen {
    private static final String[] PROVIDERS = {"gemini", "groq", "openrouter", "openai", "local", "offline"};
    private static final int PANEL_W = 290;
    private static final int PANEL_H = 216;

    @Nullable
    private final Screen parentScreen;

    private int left, top;
    private int providerIdx = 0;
    private boolean llmEnabled = true;
    private boolean ambientChat = true;

    private ButtonWidget providerBtn;
    private ButtonWidget ambientBtn;
    private TextFieldWidget apiKeyField;
    private TextFieldWidget modelField;
    private TextFieldWidget endpointField;

    private String statusToast = "";
    private int toastTicks = 0;

    public AiSettingsScreen(@Nullable Screen parentScreen) {
        super(Text.translatable("screen.aicompanion.ai_settings"));
        this.parentScreen = parentScreen;
    }

    @Override
    protected void init() {
        super.init();
        this.left = (this.width - PANEL_W) / 2;
        this.top = (this.height - PANEL_H) / 2;

        AiConfig cfg = AiConfig.get();
        this.llmEnabled = cfg.llmEnabled;
        this.ambientChat = cfg.ambientChat;
        this.providerIdx = 0;
        for (int i = 0; i < PROVIDERS.length; i++) {
            if (PROVIDERS[i].equalsIgnoreCase(cfg.provider)) {
                this.providerIdx = i;
                break;
            }
        }

        int bx = left + 12;
        int bw = PANEL_W - 24;

        this.providerBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("Provider: GEMINI"), btn -> {
                            providerIdx = (providerIdx + 1) % PROVIDERS.length;
                            String p = PROVIDERS[providerIdx];
                            llmEnabled = !p.equals("offline");
                            if (modelField != null) modelField.setText(AiConfig.defaultModelFor(p));
                            if (endpointField != null && p.equals("local") && endpointField.getText().isBlank()) {
                                endpointField.setText("http://localhost:3001/v1/chat/completions");
                            }
                            refreshLabels();
                        })
                        .dimensions(bx, top + 28, bw - 96, 18)
                        .build()
        );

        this.ambientBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("Ambient: ON"), btn -> {
                            ambientChat = !ambientChat;
                            refreshLabels();
                        })
                        .dimensions(bx + bw - 92, top + 28, 92, 18)
                        .build()
        );

        this.apiKeyField = new TextFieldWidget(this.textRenderer, bx, top + 64, bw, 17, Text.literal("API Key"));
        this.apiKeyField.setMaxLength(256);
        this.apiKeyField.setPlaceholder(Text.literal("Paste free Gemini / Groq / OpenRouter API key..."));
        this.apiKeyField.setText(cfg.apiKey != null ? cfg.apiKey : "");
        this.addDrawableChild(this.apiKeyField);

        this.modelField = new TextFieldWidget(this.textRenderer, bx, top + 100, bw, 17, Text.literal("Model"));
        this.modelField.setMaxLength(128);
        this.modelField.setText(cfg.model != null ? cfg.model : AiConfig.defaultModelFor(PROVIDERS[providerIdx]));
        this.addDrawableChild(this.modelField);

        this.endpointField = new TextFieldWidget(this.textRenderer, bx, top + 136, bw, 17, Text.literal("Endpoint"));
        this.endpointField.setMaxLength(256);
        this.endpointField.setPlaceholder(Text.literal("For Local provider: http://localhost:3001/v1/chat/completions"));
        this.endpointField.setText(cfg.customEndpoint != null ? cfg.customEndpoint : "");
        this.addDrawableChild(this.endpointField);

        this.addDrawableChild(
                ButtonWidget.builder(Text.literal("✓ Save AI Settings"), btn -> saveConfig())
                        .dimensions(bx, top + 166, 130, 18)
                        .build()
        );
        this.addDrawableChild(
                ButtonWidget.builder(Text.literal("◀ Back"), btn -> closeAndReturn())
                        .dimensions(bx + bw - 120, top + 166, 120, 18)
                        .build()
        );

        refreshLabels();
    }

    private void saveConfig() {
        String provider = PROVIDERS[providerIdx];
        String key = apiKeyField.getText().trim();
        String model = modelField.getText().trim();
        String endpoint = endpointField.getText().trim();
        boolean useLlm = !provider.equals("offline");

        // Update local client copy too so re-opening screen shows updated values immediately
        AiConfig cfg = AiConfig.get();
        cfg.provider = provider;
        cfg.apiKey = key;
        cfg.model = model.isEmpty() ? AiConfig.defaultModelFor(provider) : model;
        cfg.customEndpoint = endpoint;
        cfg.llmEnabled = useLlm;
        cfg.ambientChat = ambientChat;
        AiConfig.save();

        ClientPlayNetworking.send(new UpdateAiConfigPayload(
                cfg.provider, cfg.apiKey, cfg.model, cfg.customEndpoint, cfg.llmEnabled, cfg.ambientChat
        ));

        statusToast = "Saved! " + cfg.getStatusSummary();
        toastTicks = 70;
    }

    private void refreshLabels() {
        String p = PROVIDERS[providerIdx].toUpperCase(Locale.ROOT);
        providerBtn.setMessage(Text.literal("Provider: " + p));
        ambientBtn.setMessage(Text.literal("Ambient: " + (ambientChat ? "ON" : "OFF")));
    }

    private void closeAndReturn() {
        if (this.client != null) {
            this.client.setScreen(this.parentScreen);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (toastTicks > 0) {
            toastTicks--;
            if (toastTicks == 0) statusToast = "";
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            closeAndReturn();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);

        context.fill(left, top, left + PANEL_W, top + PANEL_H, 0xEC111524);
        context.drawBorder(left, top, PANEL_W, PANEL_H, 0xFF4CC9F0);
        context.fill(left + 1, top + 1, left + PANEL_W - 1, top + 20, 0xFF1A2238);
        context.drawCenteredTextWithShadow(this.textRenderer, "AI Brain & LLM API Settings", left + PANEL_W / 2, top + 6, 0xFF7AD7F0);

        int bx = left + 12;
        context.drawText(this.textRenderer, "API Key (Leave empty for Smart Offline Female AI):", bx, top + 53, 0xFFFFD166, false);
        context.drawText(this.textRenderer, "Model Name (e.g. gemini-2.5-flash / llama-3.3-70b-versatile):", bx, top + 89, 0xFFCBD5E1, false);
        context.drawText(this.textRenderer, "Local Endpoint (Only for LOCAL provider):", bx, top + 125, 0xFFCBD5E1, false);

        String tip = "Tip: Works 100% offline too! Or use /aicompanion apikey <key>";
        context.drawCenteredTextWithShadow(this.textRenderer, tip, left + PANEL_W / 2, top + 194, 0xFF94A3B8);

        if (!statusToast.isEmpty()) {
            context.drawCenteredTextWithShadow(this.textRenderer, statusToast, left + PANEL_W / 2, top + PANEL_H + 6, 0xFF2EE6B8);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
    }
}
