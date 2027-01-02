package com.mayank.aicompanion.client.render;

import com.mayank.aicompanion.entity.CompanionEntity;
import com.mayank.aicompanion.item.HomeStickItem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/**
 * V2 Step 3A — Renders crisp 3D Cyan/Green Home Box wireframes:
 * 1. Held Home Stick's Corner 1 (single-block cyan outline) or full Corner 1 -> Corner 2 (+Up / -Down) box.
 * 2. Owned Companions' saved Home Boxes (when holding Home Stick OR when Show Home Box is ON).
 */
public class HomeBoxRenderer {

    public static void render(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        MatrixStack matrices = context.matrixStack();
        VertexConsumerProvider consumers = context.consumers();

        if (player == null || world == null || matrices == null || consumers == null) {
            return;
        }

        Vec3d camPos = context.camera().getPos();
        VertexConsumer lines = consumers.getBuffer(RenderLayer.getLines());

        matrices.push();
        matrices.translate(-camPos.x, -camPos.y, -camPos.z);

        ItemStack stick = getHeldHomeStick(player);
        boolean holdingStick = !stick.isEmpty();

        BlockPos stickMinDrawn = null;
        BlockPos stickMaxDrawn = null;
        int stickTopDrawn = Integer.MIN_VALUE;
        int stickBottomDrawn = Integer.MIN_VALUE;

        // 1. Render held Home Stick selection
        if (holdingStick) {
            BlockPos p1 = HomeStickItem.getPos1(stick);
            BlockPos p2 = HomeStickItem.getPos2(stick);
            int up = HomeStickItem.getUpHeight(stick);
            int down = HomeStickItem.getDownDepth(stick);

            if (p1 != null && p2 == null) {
                // Single corner block cyan outline on all sides
                drawBox(matrices, lines,
                        p1.getX(), p1.getY(), p1.getZ(),
                        p1.getX() + 1, p1.getY() + 1, p1.getZ() + 1,
                        0.12F, 0.96F, 0.85F, 1.0F, 0.006);
            } else if (p1 != null) {
                int minX = Math.min(p1.getX(), p2.getX());
                int maxX = Math.max(p1.getX(), p2.getX());
                int minY = Math.min(p1.getY(), p2.getY());
                int maxY = Math.max(p1.getY(), p2.getY());
                int minZ = Math.min(p1.getZ(), p2.getZ());
                int maxZ = Math.max(p1.getZ(), p2.getZ());
                int topY = Math.min(world.getTopY() - 1, maxY + up);
                int bottomY = Math.max(world.getBottomY(), minY - down);

                // Full 3D Home Zone in bright cyan-green
                drawBox(matrices, lines,
                        minX, bottomY, minZ,
                        maxX + 1, topY + 1, maxZ + 1,
                        0.12F, 0.96F, 0.78F, 1.0F, 0.007);

                // Base floor level reference guide in soft emerald
                drawBox(matrices, lines,
                        minX, minY, minZ,
                        maxX + 1, minY + 0.06, maxZ + 1,
                        0.25F, 1.0F, 0.45F, 0.85F, 0.012);

                stickMinDrawn = new BlockPos(minX, minY, minZ);
                stickMaxDrawn = new BlockPos(maxX, maxY, maxZ);
                stickTopDrawn = topY;
                stickBottomDrawn = bottomY;
            }
        }

        // 2. Render owned Companions' saved Home Boxes
        for (Entity entity : world.getEntities()) {
            if (entity instanceof CompanionEntity comp && comp.isOwnedBy(player) && comp.hasHomeBox()) {
                if (!holdingStick && !comp.isShowHomeBox()) {
                    continue;
                }

                BlockPos min = comp.getHomeBoxMin();
                BlockPos max = comp.getHomeBoxMax();
                int topY = comp.getHomeBoxTopY();
                int bottomY = comp.getHomeBoxBottomY();

                // Avoid double-drawing exact same box as held stick
                if (stickMinDrawn != null
                        && min.equals(stickMinDrawn)
                        && max.equals(stickMaxDrawn)
                        && topY == stickTopDrawn
                        && bottomY == stickBottomDrawn) {
                    continue;
                }

                drawBox(matrices, lines,
                        min.getX(), bottomY, min.getZ(),
                        max.getX() + 1, topY + 1, max.getZ() + 1,
                        0.10F, 0.90F, 0.74F, 0.92F, 0.009);

                // Subtle floor guide
                drawBox(matrices, lines,
                        min.getX(), min.getY(), min.getZ(),
                        max.getX() + 1, min.getY() + 0.05, max.getZ() + 1,
                        0.20F, 1.0F, 0.50F, 0.65F, 0.014);
            }
        }

        matrices.pop();
    }

    private static void drawBox(MatrixStack matrices, VertexConsumer lines,
                                double x1, double y1, double z1,
                                double x2, double y2, double z2,
                                float r, float g, float b, float a, double expand) {
        WorldRenderer.drawBox(
                matrices, lines,
                x1 - expand, y1 - expand, z1 - expand,
                x2 + expand, y2 + expand, z2 + expand,
                r, g, b, a
        );
    }

    private static ItemStack getHeldHomeStick(ClientPlayerEntity player) {
        if (player.getMainHandStack().getItem() instanceof HomeStickItem) {
            return player.getMainHandStack();
        }
        if (player.getOffHandStack().getItem() instanceof HomeStickItem) {
            return player.getOffHandStack();
        }
        return ItemStack.EMPTY;
    }
}
