package com.mayank.aicompanion.client.render;

import com.mayank.aicompanion.entity.CompanionEntity;
import com.mayank.aicompanion.item.MiningStickItem;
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
 * Renders the crisp 3D Yellow Wireframe Box for:
 * 1. The Mining Stick's Pos 1 (single block yellow outline on all sides) or Pos 1 -> Pos 2 + Depth box.
 * 2. Any owned Companion's assigned / active Mining Box so you always see the dig zone!
 */
public class MiningBoxRenderer {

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

        // 1. Render held Mining Stick selection (Pos 1 outline OR full Pos 1 -> Pos 2 + Depth box)
        ItemStack stick = getHeldMiningStick(player);
        BlockPos stickMinDrawn = null;
        BlockPos stickMaxDrawn = null;
        int stickBottomDrawn = Integer.MIN_VALUE;

        if (!stick.isEmpty()) {
            BlockPos p1 = MiningStickItem.getPos1(stick);
            BlockPos p2 = MiningStickItem.getPos2(stick);
            int depth = MiningStickItem.getDepth(stick);

            if (p1 != null && p2 == null) {
                // Single block yellow outline on all sides
                drawYellowBox(matrices, lines,
                        p1.getX(), p1.getY(), p1.getZ(),
                        p1.getX() + 1, p1.getY() + 1, p1.getZ() + 1,
                        1.0F, 0.94F, 0.12F, 1.0F, 0.005);
            } else if (p1 != null) {
                int minX = Math.min(p1.getX(), p2.getX());
                int maxX = Math.max(p1.getX(), p2.getX());
                int minY = Math.min(p1.getY(), p2.getY());
                int maxY = Math.max(p1.getY(), p2.getY());
                int minZ = Math.min(p1.getZ(), p2.getZ());
                int maxZ = Math.max(p1.getZ(), p2.getZ());
                int bottomY = Math.max(world.getBottomY(), minY - (depth - 1));

                // Full excavation volume in bright yellow
                drawYellowBox(matrices, lines,
                        minX, bottomY, minZ,
                        maxX + 1, maxY + 1, maxZ + 1,
                        1.0F, 0.94F, 0.12F, 1.0F, 0.006);

                // Subtle golden top-layer guide when digging deeper than 1 block
                if (depth > 1) {
                    drawYellowBox(matrices, lines,
                            minX, maxY, minZ,
                            maxX + 1, maxY + 1, maxZ + 1,
                            1.0F, 0.72F, 0.0F, 0.95F, 0.012);
                }

                stickMinDrawn = new BlockPos(minX, minY, minZ);
                stickMaxDrawn = new BlockPos(maxX, maxY, maxZ);
                stickBottomDrawn = bottomY;
            }
        }

        // 2. Render owned Companions' active/assigned Mining Boxes
        for (Entity entity : world.getEntities()) {
            if (entity instanceof CompanionEntity comp && comp.isOwnedBy(player) && comp.hasMineBox()) {
                BlockPos min = comp.getMineBoxMin();
                BlockPos max = comp.getMineBoxMax();
                int bottomY = comp.getMineBoxBottomY();

                // Skip exact duplicate if stick already drew the same box
                if (stickMinDrawn != null
                        && min.equals(stickMinDrawn)
                        && max.equals(stickMaxDrawn)
                        && bottomY == stickBottomDrawn
                        && !comp.isBoxMiningActive()) {
                    continue;
                }

                boolean active = comp.isBoxMiningActive();
                float r = 1.0F;
                float g = active ? 0.92F : 0.78F;
                float b = active ? 0.05F : 0.18F;
                float a = active ? 1.0F : 0.85F;

                drawYellowBox(matrices, lines,
                        min.getX(), bottomY, min.getZ(),
                        max.getX() + 1, max.getY() + 1, max.getZ() + 1,
                        r, g, b, a, 0.008);

                // Double-line outer glow when actively mining!
                if (active) {
                    drawYellowBox(matrices, lines,
                            min.getX(), bottomY, min.getZ(),
                            max.getX() + 1, max.getY() + 1, max.getZ() + 1,
                            1.0F, 0.78F, 0.0F, 0.75F, 0.022);
                }
            }
        }

        matrices.pop();
    }

    private static void drawYellowBox(MatrixStack matrices, VertexConsumer lines,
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

    private static ItemStack getHeldMiningStick(ClientPlayerEntity player) {
        if (player.getMainHandStack().getItem() instanceof MiningStickItem) {
            return player.getMainHandStack();
        }
        if (player.getOffHandStack().getItem() instanceof MiningStickItem) {
            return player.getOffHandStack();
        }
        return ItemStack.EMPTY;
    }
}
