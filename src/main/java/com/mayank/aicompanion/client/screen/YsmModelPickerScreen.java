package com.mayank.aicompanion.client.screen;

import com.mayank.aicompanion.client.model.NpcModelRegistry;
import com.mayank.aicompanion.entity.CompanionEntity;
import com.mayank.aicompanion.network.SetCompanionModelPayload;
import com.mayank.aicompanion.network.UpdateInstructionPayload;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * V3.1.0 Real YSM Models & Independent Animations Picker GUI (Zero Player Mirroring!).
 * Displays all 27 real YSM built-in models + custom folder models + bundled models,
 * with live 3D rotating preview, texture variant switcher, and animation tester!
 */
public class YsmModelPickerScreen extends Screen {
    private enum FilterTab {
        ALL("All"),
        YSM("YSM"),
        CUSTOM("Custom"),
        FAVORITES("★ Fav");

        final String label;
        FilterTab(String label) { this.label = label; }
    }

    private static final String[] PREVIEW_ANIMS = {"idle", "walk", "run", "swing_hand", "jump", "sneak"};

    private final CompanionEntity companion;
    @Nullable
    private final Screen parentScreen;

    private int guiLeft, guiTop, guiWidth, guiHeight;
    private int leftPanelWidth, rightPanelX, rightPanelWidth;

    private FilterTab currentTab = FilterTab.ALL;
    private List<NpcModelRegistry.LoadedNpcModel> filteredModels = new ArrayList<>();
    private int scrollRow = 0;

    private String selectedModelId;
    private String selectedTextureId;
    private List<String> currentTextures = new ArrayList<>();
    private int currentTextureIndex = 0;
    private int previewAnimIndex = 0;

    private float previewYaw = 28.0F;
    private boolean draggingPreview = false;
    private boolean autoSpin = true;

    private String feedbackMessage = "";
    private int feedbackTimer = 0;

    private TextFieldWidget searchField;
    private ButtonWidget tabAllBtn, tabYsmBtn, tabCustomBtn, tabFavBtn;
    private ButtonWidget prevTexBtn, nextTexBtn, sizeDecBtn, sizeResetBtn, sizeIncBtn, animPreviewBtn, applyBtn, spinBtn;
    private ButtonWidget scrollUpBtn, scrollDownBtn;

    private int gridX, gridY, gridW, gridH;
    private int cols = 3, visibleRows = 3, cardW, cardH;
    private static final int CARD_GAP = 4;

    public YsmModelPickerScreen(CompanionEntity companion, @Nullable Screen parentScreen) {
        super(Text.translatable("screen.aicompanion.models"));
        this.companion = companion;
        this.parentScreen = parentScreen;
        this.selectedModelId = companion.getCustomModelId();
        this.selectedTextureId = companion.getCustomTextureId();
    }

    @Override
    protected void init() {
        super.init();

        this.guiWidth = Math.min(this.width - 16, 420);
        this.guiHeight = Math.min(this.height - 16, 236);
        this.guiLeft = (this.width - this.guiWidth) / 2;
        this.guiTop = (this.height - this.guiHeight) / 2;

        this.leftPanelWidth = Math.max(134, (int) (this.guiWidth * 0.36));
        this.rightPanelX = this.guiLeft + this.leftPanelWidth + 6;
        this.rightPanelWidth = this.guiWidth - this.leftPanelWidth - 12;

        int lx = this.guiLeft + 6;
        int lw = this.leftPanelWidth - 12;
        int bottomY = this.guiTop + this.guiHeight;

        // ---- LEFT PANEL ----
        this.spinBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("↻"), btn -> autoSpin = !autoSpin)
                        .dimensions(lx + lw - 18, this.guiTop + 24, 18, 16)
                        .build()
        );

        int texRowY = bottomY - 94;
        this.prevTexBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("◀"), btn -> cycleTexture(-1))
                        .dimensions(lx, texRowY, 18, 15)
                        .build()
        );
        this.nextTexBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("▶"), btn -> cycleTexture(1))
                        .dimensions(lx + lw - 18, texRowY, 18, 15)
                        .build()
        );

        // NPC Size Control Row: [-] [Size: 1.8B] [+] (Range: 1.0 to 3.0 blocks!)
        int sizeRowY = bottomY - 76;
        this.sizeDecBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("-"), btn -> sendSizeDelta(-2))
                        .dimensions(lx, sizeRowY, 18, 15)
                        .build()
        );
        this.sizeResetBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("Size: 1.8B"), btn -> sendSizeReset())
                        .dimensions(lx + 20, sizeRowY, lw - 40, 15)
                        .build()
        );
        this.sizeIncBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("+"), btn -> sendSizeDelta(2))
                        .dimensions(lx + lw - 18, sizeRowY, 18, 15)
                        .build()
        );

        this.animPreviewBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("Anim: Idle"), btn -> {
                            previewAnimIndex = (previewAnimIndex + 1) % PREVIEW_ANIMS.length;
                            updateLivePreview();
                            refreshButtonLabels();
                        })
                        .dimensions(lx, bottomY - 58, lw, 15)
                        .build()
        );

        this.applyBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("✓ Apply Model"), btn -> applySelectedModel())
                        .dimensions(lx, bottomY - 40, lw, 17)
                        .build()
        );

        this.addDrawableChild(
                ButtonWidget.builder(Text.literal("◀ Back"), btn -> closeAndReturn())
                        .dimensions(lx, bottomY - 20, lw, 15)
                        .build()
        );

        // ---- RIGHT PANEL ----
        int rx = this.rightPanelX;
        int rw = this.rightPanelWidth;

        this.searchField = new TextFieldWidget(this.textRenderer, rx, this.guiTop + 22, rw - 24, 16, Text.literal("Search"));
        this.searchField.setMaxLength(64);
        this.searchField.setPlaceholder(Text.literal("Search YSM & 3D models..."));
        this.searchField.setChangedListener(q -> {
            this.scrollRow = 0;
            rebuildFilteredList();
        });
        this.addDrawableChild(this.searchField);

        this.addDrawableChild(
                ButtonWidget.builder(Text.literal("↻"), btn -> {
                            NpcModelRegistry.getAllModels(true);
                            syncSelectedModelTextures();
                            rebuildFilteredList();
                            updateLivePreview();
                            showFeedback("Reloaded " + filteredModels.size() + " models!");
                        })
                        .dimensions(rx + rw - 20, this.guiTop + 22, 20, 16)
                        .build()
        );

        int tabY = this.guiTop + 42;
        int tabW = (rw - 9) / 4;
        this.tabAllBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("All"), btn -> setFilterTab(FilterTab.ALL))
                        .dimensions(rx, tabY, tabW, 15)
                        .build()
        );
        this.tabYsmBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("YSM"), btn -> setFilterTab(FilterTab.YSM))
                        .dimensions(rx + tabW + 3, tabY, tabW, 15)
                        .build()
        );
        this.tabCustomBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("Custom"), btn -> setFilterTab(FilterTab.CUSTOM))
                        .dimensions(rx + (tabW + 3) * 2, tabY, tabW, 15)
                        .build()
        );
        this.tabFavBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("★ Fav"), btn -> setFilterTab(FilterTab.FAVORITES))
                        .dimensions(rx + (tabW + 3) * 3, tabY, rw - (tabW + 3) * 3, 15)
                        .build()
        );

        this.gridX = rx;
        this.gridY = this.guiTop + 61;
        this.gridW = rw - 16;
        this.gridH = this.guiHeight - 82;
        this.cols = this.gridW >= 210 ? 3 : 2;
        this.visibleRows = Math.max(2, this.gridH / 46);
        this.cardW = (this.gridW - CARD_GAP * (this.cols - 1)) / this.cols;
        this.cardH = (this.gridH - CARD_GAP * (this.visibleRows - 1)) / this.visibleRows;

        this.scrollUpBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("▲"), btn -> scrollBy(-1))
                        .dimensions(rx + rw - 14, this.gridY, 14, 18)
                        .build()
        );
        this.scrollDownBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("▼"), btn -> scrollBy(1))
                        .dimensions(rx + rw - 14, this.gridY + this.gridH - 18, 14, 18)
                        .build()
        );

        NpcModelRegistry.getAllModels(false);
        syncSelectedModelTextures();
        rebuildFilteredList();
        updateLivePreview();
        refreshButtonLabels();
    }

    private void setFilterTab(FilterTab tab) {
        this.currentTab = tab;
        this.scrollRow = 0;
        rebuildFilteredList();
        refreshButtonLabels();
    }

    private void rebuildFilteredList() {
        List<NpcModelRegistry.LoadedNpcModel> all = NpcModelRegistry.getAllModels(false);
        String query = searchField != null ? searchField.getText().trim().toLowerCase(Locale.ROOT) : "";

        List<NpcModelRegistry.LoadedNpcModel> out = new ArrayList<>();
        for (NpcModelRegistry.LoadedNpcModel m : all) {
            boolean tabMatch = switch (currentTab) {
                case ALL -> true;
                case YSM -> m.category == NpcModelRegistry.Category.YSM;
                case CUSTOM -> m.category == NpcModelRegistry.Category.CUSTOM
                        || m.category == NpcModelRegistry.Category.BUILTIN;
                case FAVORITES -> NpcModelRegistry.isFavorite(m.id);
            };
            if (!tabMatch) continue;
            if (!query.isEmpty()
                    && !m.displayName.toLowerCase(Locale.ROOT).contains(query)
                    && !m.id.toLowerCase(Locale.ROOT).contains(query)) {
                continue;
            }
            out.add(m);
        }
        this.filteredModels = out;
        clampScroll();
    }

    private void syncSelectedModelTextures() {
        NpcModelRegistry.LoadedNpcModel m = NpcModelRegistry.getModel(selectedModelId);
        if (m == null) {
            currentTextures = new ArrayList<>(List.of("default"));
            currentTextureIndex = 0;
            return;
        }
        selectedModelId = m.id;
        currentTextures = m.getTextureNames();
        if (currentTextures.isEmpty()) currentTextures.add("default");
        int idx = currentTextures.indexOf(selectedTextureId);
        currentTextureIndex = Math.max(0, idx);
        selectedTextureId = currentTextures.get(currentTextureIndex);
    }

    private void selectModel(NpcModelRegistry.LoadedNpcModel model) {
        this.selectedModelId = model.id;
        this.currentTextures = model.getTextureNames();
        if (this.currentTextures.isEmpty()) this.currentTextures.add("default");
        this.currentTextureIndex = 0;
        this.selectedTextureId = this.currentTextures.get(0);
        updateLivePreview();
        refreshButtonLabels();
    }

    private void cycleTexture(int delta) {
        if (currentTextures.isEmpty()) return;
        currentTextureIndex = (currentTextureIndex + delta + currentTextures.size()) % currentTextures.size();
        selectedTextureId = currentTextures.get(currentTextureIndex);
        updateLivePreview();
        refreshButtonLabels();
    }

    private void applySelectedModel() {
        ClientPlayNetworking.send(new SetCompanionModelPayload(
                companion.getId(),
                true,
                selectedModelId,
                selectedTextureId
        ));
        NpcModelRegistry.LoadedNpcModel m = NpcModelRegistry.getModel(selectedModelId);
        String label = m != null ? m.displayName : selectedModelId;
        showFeedback("Applied: " + label + " (" + selectedTextureId + ")");
    }

    private void sendSizeDelta(int tenthsDelta) {
        ClientPlayNetworking.send(new UpdateInstructionPayload(
                companion.getId(),
                UpdateInstructionPayload.ACTION_NPC_SIZE_DELTA,
                tenthsDelta
        ));
    }

    private void sendSizeReset() {
        ClientPlayNetworking.send(new UpdateInstructionPayload(
                companion.getId(),
                UpdateInstructionPayload.ACTION_NPC_SIZE_RESET,
                0
        ));
        showFeedback("NPC Size reset to 1.8 blocks");
    }

    private void updateLivePreview() {
        NpcModelRegistry.setPreview(
                companion.getUuid(),
                selectedModelId,
                selectedTextureId,
                PREVIEW_ANIMS[previewAnimIndex]
        );
    }

    private void showFeedback(String msg) {
        this.feedbackMessage = msg;
        this.feedbackTimer = 65;
    }

    private int getMaxScrollRow() {
        int totalRows = (int) Math.ceil(filteredModels.size() / (double) cols);
        return Math.max(0, totalRows - visibleRows);
    }

    private void clampScroll() {
        int max = getMaxScrollRow();
        if (scrollRow < 0) scrollRow = 0;
        if (scrollRow > max) scrollRow = max;
    }

    private void scrollBy(int deltaRows) {
        scrollRow += deltaRows;
        clampScroll();
    }

    private void refreshButtonLabels() {
        tabAllBtn.setMessage(Text.literal(currentTab == FilterTab.ALL ? "▼All" : "All"));
        tabYsmBtn.setMessage(Text.literal(currentTab == FilterTab.YSM ? "▼YSM" : "YSM"));
        tabCustomBtn.setMessage(Text.literal(currentTab == FilterTab.CUSTOM ? "▼Extra" : "Extra"));
        tabFavBtn.setMessage(Text.literal(currentTab == FilterTab.FAVORITES ? "▼★Fav" : "★ Fav"));

        boolean multiTex = currentTextures.size() > 1;
        prevTexBtn.active = multiTex;
        nextTexBtn.active = multiTex;

        float curH = companion.getNpcHeightBlocks();
        sizeDecBtn.active = curH > CompanionEntity.MIN_NPC_HEIGHT + 0.01F;
        sizeIncBtn.active = curH < CompanionEntity.MAX_NPC_HEIGHT - 0.01F;
        sizeResetBtn.setMessage(Text.literal(String.format(Locale.ROOT, "Size: %.1fB", curH)));

        String rawAnim = PREVIEW_ANIMS[previewAnimIndex];
        String animLabel = rawAnim.equals("swing_hand") ? "Swing" : NpcModelRegistry.prettifyName(rawAnim);
        animPreviewBtn.setMessage(Text.literal("Preview Anim: " + animLabel));
        spinBtn.setMessage(Text.literal(autoSpin ? "↻" : "❚❚"));

        scrollUpBtn.active = scrollRow > 0;
        scrollDownBtn.active = scrollRow < getMaxScrollRow();
    }

    private void closeAndReturn() {
        NpcModelRegistry.clearPreview();
        if (this.client != null) {
            this.client.setScreen(this.parentScreen);
        }
    }

    @Override
    public void close() {
        NpcModelRegistry.clearPreview();
        super.close();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (autoSpin && !draggingPreview) {
            previewYaw = (previewYaw + 1.3F) % 360.0F;
        }
        if (feedbackTimer > 0) {
            feedbackTimer--;
            if (feedbackTimer == 0) feedbackMessage = "";
        }
        refreshButtonLabels();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;

        int px1 = this.guiLeft + 6;
        int py1 = this.guiTop + 22;
        int px2 = this.guiLeft + this.leftPanelWidth - 6;
        int py2 = this.guiTop + this.guiHeight - 110;
        if (button == 0 && mouseX >= px1 && mouseX <= px2 && mouseY >= py1 && mouseY <= py2) {
            draggingPreview = true;
            autoSpin = false;
            return true;
        }

        if (button == 0 && mouseX >= gridX && mouseX <= gridX + gridW && mouseY >= gridY && mouseY <= gridY + gridH) {
            int startIndex = scrollRow * cols;
            for (int r = 0; r < visibleRows; r++) {
                for (int c = 0; c < cols; c++) {
                    int idx = startIndex + r * cols + c;
                    if (idx >= filteredModels.size()) break;
                    int cx = gridX + c * (cardW + CARD_GAP);
                    int cy = gridY + r * (cardH + CARD_GAP);
                    if (mouseX >= cx && mouseX <= cx + cardW && mouseY >= cy && mouseY <= cy + cardH) {
                        NpcModelRegistry.LoadedNpcModel model = filteredModels.get(idx);
                        if (mouseX >= cx + cardW - 14 && mouseY <= cy + 14) {
                            NpcModelRegistry.toggleFavorite(model.id);
                            rebuildFilteredList();
                            return true;
                        }
                        boolean same = model.id.equals(selectedModelId);
                        selectModel(model);
                        if (same) {
                            applySelectedModel();
                        }
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingPreview = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (draggingPreview) {
            previewYaw = (previewYaw - (float) deltaX * 1.6F) % 360.0F;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (mouseX >= gridX && mouseX <= gridX + gridW + 16 && mouseY >= gridY && mouseY <= gridY + gridH) {
            scrollBy(verticalAmount > 0 ? -1 : 1);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            closeAndReturn();
            return true;
        }
        if (searchField != null && searchField.isFocused()) {
            return searchField.keyPressed(keyCode, scanCode, modifiers);
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);

        context.fill(guiLeft, guiTop, guiLeft + guiWidth, guiTop + guiHeight, 0xEC111524);
        context.drawBorder(guiLeft, guiTop, guiWidth, guiHeight, 0xFFFF66C4);

        context.fill(guiLeft + 1, guiTop + 1, guiLeft + guiWidth - 1, guiTop + 18, 0xFF1A1F36);
        int ysmCnt = NpcModelRegistry.getYsmLoadedCount();
        String title = ysmCnt > 0
                ? "AI Models v1.0.1 [" + ysmCnt + " Real YSM]"
                : "AI Models v1.0.1 [Built-in]";
        context.drawTextWithShadow(this.textRenderer, title, guiLeft + 8, guiTop + 5, 0xFFFF9CE0);

        String countStr = filteredModels.size() + " models";
        int cw = this.textRenderer.getWidth(countStr);
        context.drawText(this.textRenderer, countStr, guiLeft + guiWidth - cw - 8, guiTop + 5, 0xFF7AD7F0, false);

        int px1 = this.guiLeft + 6;
        int py1 = this.guiTop + 22;
        int px2 = this.guiLeft + this.leftPanelWidth - 6;
        int py2 = this.guiTop + this.guiHeight - 110;
        context.fill(px1, py1, px2, py2, 0xFF0B0E1A);
        context.drawBorder(px1, py1, px2 - px1, py2 - py1, 0xFF4CC9F0);

        int pedY = py2 - 12;
        context.fill(px1 + 14, pedY, px2 - 14, pedY + 2, 0x88FF66C4);

        int centerX = (px1 + px2) / 2;
        int modelBottomY = py2 - 14;
        int previewScale = Math.max(26, Math.min(48, (py2 - py1 - 22) / 2));
        context.enableScissor(px1 + 1, py1 + 1, px2 - 1, py2 - 1);
        drawRotatingCompanion(context, centerX, modelBottomY, previewScale, previewYaw);
        context.disableScissor();

        NpcModelRegistry.LoadedNpcModel sel = NpcModelRegistry.getModel(selectedModelId);
        String nameLabel = sel != null ? sel.displayName : selectedModelId;
        context.drawCenteredTextWithShadow(this.textRenderer, trimToWidth(nameLabel, leftPanelWidth - 16), (px1 + px2) / 2, py2 + 3, 0xFFFFE047);

        int texY = this.guiTop + this.guiHeight - 91;
        String texLabel = trimToWidth(NpcModelRegistry.prettifyName(selectedTextureId) + " (" + (currentTextureIndex + 1) + "/" + Math.max(1, currentTextures.size()) + ")", leftPanelWidth - 52);
        context.drawCenteredTextWithShadow(this.textRenderer, texLabel, (px1 + px2) / 2, texY, 0xFFCBD5E1);

        drawModelGrid(context, mouseX, mouseY);

        String hint = "Real YSM + config/aicompanion/models/";
        context.drawText(this.textRenderer, trimToWidth(hint, rightPanelWidth), rightPanelX, guiTop + guiHeight - 14, 0xFF94A3B8, false);

        if (!feedbackMessage.isEmpty()) {
            int fw = Math.min(this.textRenderer.getWidth(feedbackMessage) + 10, guiWidth - 16);
            int fx = guiLeft + (guiWidth - fw) / 2;
            int fy = guiTop + guiHeight - 32;
            context.fill(fx, fy, fx + fw, fy + 14, 0xE6142A24);
            context.drawBorder(fx, fy, fw, 14, 0xFF2EE6B8);
            context.drawCenteredTextWithShadow(this.textRenderer, trimToWidth(feedbackMessage, fw - 6), fx + fw / 2, fy + 3, 0xFF2EE6B8);
        }
    }

    private void drawModelGrid(DrawContext context, int mouseX, int mouseY) {
        context.fill(gridX - 2, gridY - 2, gridX + gridW + 2, gridY + gridH + 2, 0x990D111E);
        context.drawBorder(gridX - 2, gridY - 2, gridW + 4, gridH + 4, 0xFF334155);

        if (filteredModels.isEmpty()) {
            context.drawCenteredTextWithShadow(this.textRenderer, "No models in this tab", gridX + gridW / 2, gridY + gridH / 2 - 8, 0xFF94A3B8);
            return;
        }

        int startIndex = scrollRow * cols;
        for (int r = 0; r < visibleRows; r++) {
            for (int c = 0; c < cols; c++) {
                int idx = startIndex + r * cols + c;
                if (idx >= filteredModels.size()) break;

                NpcModelRegistry.LoadedNpcModel model = filteredModels.get(idx);
                int cx = gridX + c * (cardW + CARD_GAP);
                int cy = gridY + r * (cardH + CARD_GAP);

                boolean hovered = mouseX >= cx && mouseX <= cx + cardW && mouseY >= cy && mouseY <= cy + cardH;
                boolean selected = model.id.equals(selectedModelId);
                boolean fav = NpcModelRegistry.isFavorite(model.id);

                int bg = selected ? 0xFF2A1D42 : (hovered ? 0xFF232B45 : 0xFF181E32);
                int border = selected ? 0xFFFF66C4 : (hovered ? 0xFF4CC9F0 : 0xFF3B4666);

                context.fill(cx, cy, cx + cardW, cy + cardH, bg);
                context.drawBorder(cx, cy, cardW, cardH, border);

                int accent = switch (model.category) {
                    case YSM -> 0xFFFF66C4;
                    case CUSTOM -> 0xFF2EE6B8;
                    case BUILTIN -> 0xFF7B61FF;
                };
                context.fill(cx + 1, cy + 1, cx + cardW - 1, cy + 3, accent);

                context.drawText(this.textRenderer, fav ? "★" : "☆", cx + cardW - 11, cy + 5, fav ? 0xFFFFD166 : 0xFF64748B, false);
                context.drawText(this.textRenderer, trimToWidth(model.sourceTag, cardW - 16), cx + 4, cy + 6, accent, false);
                context.drawTextWithShadow(this.textRenderer, trimToWidth(model.displayName, cardW - 8), cx + 4, cy + 18, 0xFFF1F5F9);

                int texCount = model.textures.size();
                String sub = texCount + (texCount == 1 ? " skin" : " skins");
                context.drawText(this.textRenderer, sub, cx + 4, cy + cardH - 10, 0xFF94A3B8, false);
            }
        }
    }

    private void drawRotatingCompanion(DrawContext context, int centerX, int bottomY, int scale, float yawDeg) {
        if (companion == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();

        float oldBodyYaw = companion.bodyYaw;
        float oldPrevBodyYaw = companion.prevBodyYaw;
        float oldYaw = companion.getYaw();
        float oldPrevYaw = companion.prevYaw;
        float oldHeadYaw = companion.headYaw;
        float oldPrevHeadYaw = companion.prevHeadYaw;
        float oldPitch = companion.getPitch();
        float oldPrevPitch = companion.prevPitch;

        companion.bodyYaw = yawDeg;
        companion.prevBodyYaw = yawDeg;
        companion.setYaw(yawDeg);
        companion.prevYaw = yawDeg;
        companion.headYaw = yawDeg;
        companion.prevHeadYaw = yawDeg;
        companion.setPitch(0.0F);
        companion.prevPitch = 0.0F;

        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(centerX, bottomY, 80.0F);
        matrices.scale(scale, scale, -scale);

        Quaternionf zFlip = new Quaternionf().rotationZ((float) Math.PI);
        Quaternionf xTilt = new Quaternionf().rotationX((float) Math.toRadians(6.0F));
        zFlip.mul(xTilt);
        matrices.multiply(zFlip);

        DiffuseLighting.disableGuiDepthLighting();
        xTilt.conjugate();
        dispatcher.setRotation(xTilt);
        dispatcher.setRenderShadows(false);

        RenderSystem.runAsFancy(() ->
                dispatcher.render(companion, 0.0, 0.0, 0.0, 0.0F, 1.0F, matrices, context.getVertexConsumers(), 0xF000F0)
        );
        context.draw();

        dispatcher.setRenderShadows(true);
        DiffuseLighting.enableGuiDepthLighting();
        matrices.pop();

        companion.bodyYaw = oldBodyYaw;
        companion.prevBodyYaw = oldPrevBodyYaw;
        companion.setYaw(oldYaw);
        companion.prevYaw = oldPrevYaw;
        companion.headYaw = oldHeadYaw;
        companion.prevHeadYaw = oldPrevHeadYaw;
        companion.setPitch(oldPitch);
        companion.prevPitch = oldPrevPitch;
    }

    private String trimToWidth(String text, int maxWidth) {
        if (text == null) return "";
        if (this.textRenderer.getWidth(text) <= maxWidth) return text;
        String ellipsis = "..";
        int ew = this.textRenderer.getWidth(ellipsis);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            sb.append(text.charAt(i));
            if (this.textRenderer.getWidth(sb.toString()) + ew > maxWidth) {
                if (sb.length() > 0) sb.setLength(sb.length() - 1);
                break;
            }
        }
        return sb + ellipsis;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
    }
}
