package com.mayank.aicompanion.client.screen;

import com.mayank.aicompanion.ai.AiConfig;
import com.mayank.aicompanion.entity.CompanionEntity;
import com.mayank.aicompanion.network.RenameCompanionPayload;
import com.mayank.aicompanion.network.UpdateInstructionPayload;
import com.mayank.aicompanion.screen.CompanionScreenHandler;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/**
 * AI Player Companion GUI (v1.0.0):
 * Left: 42-Slot Inventory (36 main + 4 Hidden Armor + Off-Hand + Dedicated Attack Slot + HP Bar).
 * Right: Live Rename Box (sets name & chat trigger!) + Models & Size (1-3B) + AI Brain & API + Quick Chat Guide!
 */
public class CompanionScreen extends HandledScreen<CompanionScreenHandler> {
    private TextFieldWidget nameField;
    private ButtonWidget saveNameBtn;
    private ButtonWidget modelsBtn;
    private ButtonWidget aiBrainBtn;
    private ButtonWidget hideArmorBtn;
    private ButtonWidget guardBtn;

    private String feedbackMsg = "";
    private int feedbackTicks = 0;

    public CompanionScreen(CompanionScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
        this.backgroundWidth = 176;
        this.backgroundHeight = 224;
    }

    @Override
    protected void init() {
        super.init();

        int rx = this.x + this.backgroundWidth + 8;
        int topY = this.y + 8;
        int pw = 128;

        CompanionEntity comp = this.handler.getCompanion();
        String curName = comp != null ? comp.getCompanionName() : CompanionEntity.DEFAULT_COMPANION_NAME;

        // 1. Rename TextField + Save Button
        this.nameField = new TextFieldWidget(this.textRenderer, rx, topY + 14, pw - 36, 16, Text.literal("Name"));
        this.nameField.setMaxLength(24);
        this.nameField.setText(curName);
        this.addDrawableChild(this.nameField);

        this.saveNameBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("Save"), btn -> saveCompanionName())
                        .dimensions(rx + pw - 33, topY + 14, 33, 16)
                        .build()
        );

        // 2. Models & Size (1-3B) Picker
        this.modelsBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("Models & Size ▶"), btn -> openModelsGui())
                        .dimensions(rx, topY + 38, pw, 19)
                        .build()
        );

        // 3. AI Brain & API Settings
        this.aiBrainBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("AI Brain & API ▶"), btn -> openAiSettingsGui())
                        .dimensions(rx, topY + 61, pw, 19)
                        .build()
        );

        // 4. Two quick utility buttons (Hide Armor + Guard Mode)
        this.hideArmorBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("Hide Armor: ON"), btn ->
                                sendAction(UpdateInstructionPayload.ACTION_TOGGLE_HIDE_ARMOR, 0))
                        .dimensions(rx, topY + 84, pw, 16)
                        .build()
        );

        this.guardBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("Chat Control: ON"), btn -> openAiSettingsGui())
                        .dimensions(rx, topY + 103, pw, 16)
                        .build()
        );

        refreshLabels();
    }

    private void saveCompanionName() {
        CompanionEntity comp = this.handler.getCompanion();
        if (comp == null || nameField == null) return;
        String newName = nameField.getText().trim();
        if (newName.isEmpty()) return;
        ClientPlayNetworking.send(new RenameCompanionPayload(comp.getId(), newName));
        this.nameField.setFocused(false);
        this.feedbackMsg = "Renamed to " + newName + "!";
        this.feedbackTicks = 55;
    }

    private void openModelsGui() {
        CompanionEntity comp = this.handler.getCompanion();
        if (comp != null && this.client != null) {
            this.client.setScreen(new YsmModelPickerScreen(comp, this));
        }
    }

    private void openAiSettingsGui() {
        if (this.client != null) {
            this.client.setScreen(new AiSettingsScreen(this));
        }
    }

    private void sendAction(int actionId, int value) {
        CompanionEntity comp = this.handler.getCompanion();
        if (comp != null) {
            ClientPlayNetworking.send(new UpdateInstructionPayload(comp.getId(), actionId, value));
        }
    }

    private void refreshLabels() {
        CompanionEntity c = this.handler.getCompanion();
        if (c == null) return;
        modelsBtn.setMessage(Text.literal("Models (" + String.format(java.util.Locale.ROOT, "%.1fB", c.getNpcHeightBlocks()) + ") ▶"));
        hideArmorBtn.setMessage(Text.literal("Hide Armor: " + (c.isHideArmor() ? "ON" : "OFF")));
        AiConfig cfg = AiConfig.get();
        guardBtn.setMessage(Text.literal(cfg.hasLiveLlm() ? "Brain: LIVE LLM" : "Brain: Offline AI"));
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.nameField != null && this.nameField.isFocused()) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                this.nameField.setFocused(false);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                saveCompanionName();
                return true;
            }
            // Swallow inventory key 'E' while typing her name so GUI doesn't close!
            this.nameField.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    protected void handledScreenTick() {
        super.handledScreenTick();
        if (feedbackTicks > 0) {
            feedbackTicks--;
            if (feedbackTicks == 0) feedbackMsg = "";
        }
        refreshLabels();
    }

    @Override
    protected void drawBackground(DrawContext context, float delta, int mouseX, int mouseY) {
        int left = this.x;
        int top = this.y;

        // Main Inventory Panel
        context.fill(left, top, left + this.backgroundWidth, top + this.backgroundHeight, 0xE61A1E2E);
        context.drawBorder(left, top, this.backgroundWidth, this.backgroundHeight, 0xFF4CC9F0);

        // Right AI Profile & Chat Guide Panel
        int px = left + this.backgroundWidth + 3;
        context.fill(px, top, px + 138, top + this.backgroundHeight, 0xE6141826);
        context.drawBorder(px, top, 138, this.backgroundHeight, 0xFFFF66C4);

        // Slots
        for (int i = 0; i < this.handler.slots.size(); i++) {
            Slot slot = this.handler.slots.get(i);
            int sx = left + slot.x - 1;
            int sy = top + slot.y - 1;

            int bgColor = 0xFF282F44;
            int borderColor = 0xFF455073;
            if (i < 4) {
                bgColor = 0xFF1F3347;
                borderColor = 0xFF4CC9F0;
            } else if (i == 4) {
                bgColor = 0xFF2E234A;
                borderColor = 0xFFA87BFF;
            } else if (i == 5) {
                bgColor = 0xFF42222B;
                borderColor = 0xFFFF6B6B;
            }
            context.fill(sx, sy, sx + 18, sy + 18, bgColor);
            context.drawBorder(sx, sy, 18, 18, borderColor);
        }

        // HP Bar
        CompanionEntity comp = this.handler.getCompanion();
        if (comp != null) {
            float hpPct = Math.max(0.0F, Math.min(1.0F, comp.getHealth() / Math.max(1.0F, comp.getMaxHealth())));
            int barX = left + 8;
            int barY = top + 43;
            int barW = 160;
            context.fill(barX, barY, barX + barW, barY + 6, 0xFF11131D);
            int fillColor = hpPct < 0.4F ? 0xFFFF4D6D : (hpPct < 0.7F ? 0xFFFFBE0B : 0xFF38D39F);
            context.fill(barX + 1, barY + 1, barX + 1 + (int) ((barW - 2) * hpPct), barY + 5, fillColor);
        }
    }

    @Override
    protected void drawForeground(DrawContext context, int mouseX, int mouseY) {
        CompanionEntity comp = this.handler.getCompanion();
        String name = comp != null ? comp.getCompanionName() : "Mariya";
        String header = comp != null
                ? name + " [" + comp.getStatusText() + "] " + (int) Math.ceil(comp.getHealth()) + "/" + (int) comp.getMaxHealth()
                : "AI Companion";
        context.drawText(this.textRenderer, header, 8, 5, 0xFFFF9CE0, false);

        context.drawText(this.textRenderer, "Armor(Hidden)", 8, 13, 0xFF7AD7F0, false);
        context.drawText(this.textRenderer, "OffHand", 98, 13, 0xFFC5A3FF, false);
        context.drawText(this.textRenderer, "Atk", 148, 13, 0xFFFF8A8A, false);
        context.drawText(this.textRenderer, "Your Inventory", 8, 131, 0xFFB0BCD6, false);

        // Right Panel Text: Rename label + Chat Command Examples!
        int rx = this.backgroundWidth + 8;
        context.drawText(this.textRenderer, "Companion Name:", rx, 10, 0xFFFFD166, false);

        context.drawText(this.textRenderer, "Say her name in Chat:", rx, 132, 0xFF2EE6B8, false);
        String shortName = name.length() > 9 ? name.substring(0, 9) : name;
        context.drawText(this.textRenderer, "\"" + shortName + " come with me\"", rx, 144, 0xFFE8F1FF, false);
        context.drawText(this.textRenderer, "\"" + shortName + " wood kaat de\"", rx, 155, 0xFFCBD5E1, false);
        context.drawText(this.textRenderer, "\"" + shortName + " iron de do\"", rx, 166, 0xFFCBD5E1, false);
        context.drawText(this.textRenderer, "\"" + shortName + " guard me\"", rx, 177, 0xFFCBD5E1, false);
        context.drawText(this.textRenderer, "\"" + shortName + " ghar jao/so jao\"", rx, 188, 0xFFCBD5E1, false);
        context.drawText(this.textRenderer, "\"" + shortName + " kaisi ho?\"", rx, 199, 0xFFFF9CE0, false);

        if (!feedbackMsg.isEmpty()) {
            context.drawText(this.textRenderer, feedbackMsg, rx, 211, 0xFF2EE6B8, false);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        this.drawMouseoverTooltip(context, mouseX, mouseY);
    }
}
