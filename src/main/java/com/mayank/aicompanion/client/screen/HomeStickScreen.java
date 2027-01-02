package com.mayank.aicompanion.client.screen;

import com.mayank.aicompanion.entity.CompanionEntity;
import com.mayank.aicompanion.item.HomeStickItem;
import com.mayank.aicompanion.network.HomeCommandPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

/**
 * V2 Step 3B — Home Stick Control Menu (Right-Click Air with Home Stick).
 * Gives direct tap/click buttons for Go Home, Come, Up/Down height, Show Box, and Clear Home!
 */
public class HomeStickScreen extends Screen {
    private static final int PANEL_W = 210;
    private static final int PANEL_H = 212;

    private int left;
    private int top;

    private ButtonWidget goHomeBtn;
    private ButtonWidget comeBtn;
    private ButtonWidget upDecBtn;
    private ButtonWidget upIncBtn;
    private ButtonWidget downDecBtn;
    private ButtonWidget downIncBtn;
    private ButtonWidget showBoxBtn;
    private ButtonWidget nightSleepBtn;
    private ButtonWidget clearBtn;

    public HomeStickScreen() {
        super(Text.translatable("screen.aicompanion.home_stick"));
    }

    @Override
    protected void init() {
        super.init();
        this.left = (this.width - PANEL_W) / 2;
        this.top = (this.height - PANEL_H) / 2;

        int bx = left + 12;

        // Primary Row: Go Home & Come
        this.goHomeBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("Go Home"), btn -> {
                            sendHomeCmd(HomeCommandPayload.CMD_GO_HOME, 0);
                            this.close();
                        })
                        .dimensions(bx, top + 56, 90, 22)
                        .build()
        );
        this.comeBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("Come"), btn -> {
                            sendHomeCmd(HomeCommandPayload.CMD_COME, 0);
                            this.close();
                        })
                        .dimensions(bx + 96, top + 56, 90, 22)
                        .build()
        );

        // Height Controls: Up -1 / Up +1 and Down -1 / Down +1
        this.upDecBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("Up -1"), btn -> sendHomeCmd(HomeCommandPayload.CMD_UP_DELTA, -1))
                        .dimensions(bx, top + 86, 90, 18)
                        .build()
        );
        this.upIncBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("Up +1"), btn -> sendHomeCmd(HomeCommandPayload.CMD_UP_DELTA, 1))
                        .dimensions(bx + 96, top + 86, 90, 18)
                        .build()
        );
        this.downDecBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("Down -1"), btn -> sendHomeCmd(HomeCommandPayload.CMD_DOWN_DELTA, -1))
                        .dimensions(bx, top + 108, 90, 18)
                        .build()
        );
        this.downIncBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("Down +1"), btn -> sendHomeCmd(HomeCommandPayload.CMD_DOWN_DELTA, 1))
                        .dimensions(bx + 96, top + 108, 90, 18)
                        .build()
        );

        // Night Sleep toggle (full width)
        this.nightSleepBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("Night Sleep: ON"), btn -> sendHomeCmd(HomeCommandPayload.CMD_TOGGLE_NIGHT_SLEEP, 0))
                        .dimensions(bx, top + 132, 186, 18)
                        .build()
        );

        // Wireframe toggle + Clear Home + Close
        this.showBoxBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("Show Box: ON"), btn -> sendHomeCmd(HomeCommandPayload.CMD_TOGGLE_SHOW_BOX, 0))
                        .dimensions(bx, top + 154, 90, 18)
                        .build()
        );
        this.clearBtn = this.addDrawableChild(
                ButtonWidget.builder(Text.literal("Clear Home"), btn -> sendHomeCmd(HomeCommandPayload.CMD_CLEAR_HOME, 0))
                        .dimensions(bx + 96, top + 154, 90, 18)
                        .build()
        );

        this.addDrawableChild(
                ButtonWidget.builder(Text.literal("Close"), btn -> this.close())
                        .dimensions(bx + 48, top + 180, 90, 18)
                        .build()
        );

        refreshLabels();
    }

    private void sendHomeCmd(int cmdId, int value) {
        ClientPlayNetworking.send(new HomeCommandPayload(cmdId, value));
    }

    @Nullable
    private CompanionEntity findOwnedCompanion() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return null;
        CompanionEntity closest = null;
        double bestDist = Double.MAX_VALUE;
        for (Entity e : mc.world.getEntities()) {
            if (e instanceof CompanionEntity comp && comp.isOwnedBy(mc.player)) {
                double d = comp.squaredDistanceTo(mc.player);
                if (d < bestDist) {
                    bestDist = d;
                    closest = comp;
                }
            }
        }
        return closest;
    }

    private ItemStack getHeldStick() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return ItemStack.EMPTY;
        if (mc.player.getMainHandStack().getItem() instanceof HomeStickItem) return mc.player.getMainHandStack();
        if (mc.player.getOffHandStack().getItem() instanceof HomeStickItem) return mc.player.getOffHandStack();
        return ItemStack.EMPTY;
    }

    private void refreshLabels() {
        CompanionEntity comp = findOwnedCompanion();
        ItemStack stick = getHeldStick();

        boolean stickHasBox = !stick.isEmpty() && HomeStickItem.hasPos1(stick) && HomeStickItem.hasPos2(stick);
        boolean compHasBox = comp != null && comp.hasHomeBox();
        boolean hasAnyBox = stickHasBox || compHasBox;

        int up = compHasBox ? comp.getHomeBoxUp() : (!stick.isEmpty() ? HomeStickItem.getUpHeight(stick) : HomeStickItem.DEFAULT_UP);
        int down = compHasBox ? comp.getHomeBoxDown() : (!stick.isEmpty() ? HomeStickItem.getDownDepth(stick) : 0);

        boolean atHome = comp != null && comp.isAtHomeMode();

        goHomeBtn.active = hasAnyBox;
        goHomeBtn.setMessage(Text.literal(atHome ? "★ At Home" : "▶ Go Home"));
        comeBtn.active = (comp != null);
        comeBtn.setMessage(Text.literal(!atHome && comp != null ? "★ Come" : "◀ Come"));

        upIncBtn.setMessage(Text.literal("Up +1 (+" + up + ")"));
        downIncBtn.setMessage(Text.literal("Dn +1 (-" + down + ")"));
        nightSleepBtn.active = (comp != null);
        nightSleepBtn.setMessage(Text.literal("Night Sleep (At Home): " + (comp == null || comp.isHomeNightSleep() ? "ON" : "OFF")));
        showBoxBtn.setMessage(Text.literal("Box: " + (comp == null || comp.isShowHomeBox() ? "ON" : "OFF")));
        clearBtn.active = hasAnyBox;
    }

    @Override
    public void tick() {
        super.tick();
        refreshLabels();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        // Draw dark card panel BEFORE super.render (1.21.1 super.render calls renderBackground once cleanly)
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);

        // Sleek Cyan-Emerald Card Backdrop
        context.fill(left, top, left + PANEL_W, top + PANEL_H, 0xEC141826);
        context.drawBorder(left, top, PANEL_W, PANEL_H, 0xFF2EE6B8);
        context.fill(left + 1, top + 1, left + PANEL_W - 1, top + 20, 0xFF1A2538);

        context.drawCenteredTextWithShadow(this.textRenderer, "Home Stick Controls", left + PANEL_W / 2, top + 6, 0xFF2EE6B8);

        CompanionEntity comp = findOwnedCompanion();
        ItemStack stick = getHeldStick();

        String statusLine;
        String sizeLine;

        if (comp != null && comp.hasHomeBox()) {
            BlockPos min = comp.getHomeBoxMin();
            BlockPos max = comp.getHomeBoxMax();
            int dx = (max.getX() - min.getX()) + 1;
            int dz = (max.getZ() - min.getZ()) + 1;
            int totalH = (comp.getHomeBoxTopY() - comp.getHomeBoxBottomY()) + 1;
            statusLine = "NPC Status: " + comp.getStatusText();
            sizeLine = "Home Box: " + dx + "x" + dz + " (H: " + totalH + " | +" + comp.getHomeBoxUp() + " / -" + comp.getHomeBoxDown() + ")";
        } else if (!stick.isEmpty() && HomeStickItem.hasPos1(stick) && HomeStickItem.hasPos2(stick)) {
            BlockPos p1 = HomeStickItem.getPos1(stick);
            BlockPos p2 = HomeStickItem.getPos2(stick);
            int dx = Math.abs(p2.getX() - p1.getX()) + 1;
            int dz = Math.abs(p2.getZ() - p1.getZ()) + 1;
            statusLine = comp != null ? "NPC Status: " + comp.getStatusText() : "No Companion nearby!";
            sizeLine = "Stick Box: " + dx + "x" + dz + " (+" + HomeStickItem.getUpHeight(stick) + " / -" + HomeStickItem.getDownDepth(stick) + ")";
        } else {
            statusLine = "No Home Box set yet!";
            sizeLine = "Right-click 2 corner blocks with Stick";
        }

        context.drawCenteredTextWithShadow(this.textRenderer, statusLine, left + PANEL_W / 2, top + 27, 0xFFE8F1FF);
        context.drawCenteredTextWithShadow(this.textRenderer, sizeLine, left + PANEL_W / 2, top + 39, 0xFF7AD7F0);
    }
}
