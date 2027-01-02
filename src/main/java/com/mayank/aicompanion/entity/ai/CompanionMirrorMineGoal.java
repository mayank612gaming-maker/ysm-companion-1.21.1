package com.mayank.aicompanion.entity.ai;

import com.mayank.aicompanion.entity.CompanionEntity;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

public class CompanionMirrorMineGoal extends Goal {
    private final CompanionEntity companion;
    @Nullable
    private BlockPos currentTargetPos = null;
    private int miningProgressTicks = 0;
    private int requiredTicks = 20;
    private int stuckTicks = 0;

    public CompanionMirrorMineGoal(CompanionEntity companion) {
        this.companion = companion;
        this.setControls(EnumSet.of(Control.MOVE, Control.LOOK));
    }

    @Override
    public boolean canStart() {
        if (!companion.isMirrorMining() || companion.isBoxMiningActive() || companion.isAtHomeMode()
                || companion.isRetreating() || companion.getTarget() != null) {
            return false;
        }
        if (!companion.hasPendingMine()) return false;
        currentTargetPos = findNearestMatchingBlock();
        if (currentTargetPos == null) {
            companion.clearMirrorMine();
            return false;
        }
        return true;
    }

    @Override
    public boolean shouldContinue() {
        if (!companion.isMirrorMining() || companion.isBoxMiningActive() || companion.isAtHomeMode()
                || companion.isRetreating() || companion.getTarget() != null) {
            return false;
        }
        if (currentTargetPos == null || !companion.hasPendingMine()) return false;
        Block targetBlock = companion.getPendingMineBlock();
        return targetBlock != null && companion.getWorld().getBlockState(currentTargetPos).isOf(targetBlock) && stuckTicks < 100;
    }

    @Override
    public void start() {
        miningProgressTicks = 0;
        stuckTicks = 0;
        equipBestToolForCurrentBlock();
    }

    @Override
    public void stop() {
        if (currentTargetPos != null) {
            companion.getWorld().setBlockBreakingInfo(companion.getId(), currentTargetPos, -1);
        }
        companion.setMiningNow(false);
        currentTargetPos = null;
        miningProgressTicks = 0;
        companion.equipAttackWeapon();
    }

    @Override
    public void tick() {
        if (currentTargetPos == null) return;
        World world = companion.getWorld();
        BlockState state = world.getBlockState(currentTargetPos);
        Block targetBlock = companion.getPendingMineBlock();

        if (targetBlock == null || !state.isOf(targetBlock)) {
            world.setBlockBreakingInfo(companion.getId(), currentTargetPos, -1);
            currentTargetPos = findNearestMatchingBlock();
            miningProgressTicks = 0;
            if (currentTargetPos != null) {
                equipBestToolForCurrentBlock();
            } else {
                companion.clearMirrorMine();
            }
            return;
        }

        double distSq = companion.squaredDistanceTo(
                currentTargetPos.getX() + 0.5,
                currentTargetPos.getY() + 0.5,
                currentTargetPos.getZ() + 0.5
        );

        if (distSq > 4.4 * 4.4) {
            companion.getNavigation().startMovingTo(
                    currentTargetPos.getX() + 0.5,
                    currentTargetPos.getY(),
                    currentTargetPos.getZ() + 0.5,
                    1.15
            );
            companion.setMiningNow(false);
            stuckTicks++;
            return;
        }

        stuckTicks = 0;
        companion.getNavigation().stop();
        companion.getLookControl().lookAt(
                currentTargetPos.getX() + 0.5,
                currentTargetPos.getY() + 0.5,
                currentTargetPos.getZ() + 0.5
        );

        if (miningProgressTicks % 5 == 0) {
            companion.triggerMiningSwing();
        }

        miningProgressTicks++;
        int stage = Math.min(9, (int) ((miningProgressTicks / (float) Math.max(1, requiredTicks)) * 10.0F));
        world.setBlockBreakingInfo(companion.getId(), currentTargetPos, stage);

        if (miningProgressTicks >= requiredTicks) {
            world.setBlockBreakingInfo(companion.getId(), currentTargetPos, -1);
            companion.breakBlockWithEquippedTool(currentTargetPos);
            companion.consumePendingMineQuota();
            miningProgressTicks = 0;

            if (companion.hasPendingMine()) {
                currentTargetPos = findNearestMatchingBlock();
                if (currentTargetPos != null) {
                    equipBestToolForCurrentBlock();
                } else {
                    companion.clearMirrorMine();
                }
            } else {
                currentTargetPos = null;
            }
        }
    }

    private void equipBestToolForCurrentBlock() {
        if (currentTargetPos == null) return;
        BlockState state = companion.getWorld().getBlockState(currentTargetPos);
        float hardness = state.getHardness(companion.getWorld(), currentTargetPos);
        if (hardness < 0) {
            companion.clearMirrorMine();
            currentTargetPos = null;
            return;
        }
        int toolSlot = companion.findBestMatchingToolSlot(companion.getPendingMineToolCategory(), state);
        if (toolSlot != -1) {
            companion.selectMainHandSlot(toolSlot);
        } else {
            companion.equipBestToolForBlock(state);
        }
        ItemStack tool = companion.getMainHandStack();
        float speed = Math.max(1.0F, tool.getMiningSpeedMultiplier(state));
        int eff = CompanionEntity.getEfficiencyLevel(tool);
        if (speed > 1.0F && eff > 0) {
            speed += (eff * eff + 1);
        }
        requiredTicks = Math.max(4, Math.min(120, (int) ((hardness * 22.0F) / speed)));
    }

    @Nullable
    private BlockPos findNearestMatchingBlock() {
        Block targetBlock = companion.getPendingMineBlock();
        BlockPos origin = companion.getPendingMineOrigin();
        if (targetBlock == null || origin == null) return null;

        World world = companion.getWorld();
        BlockPos best = null;
        double bestDistSq = Double.MAX_VALUE;
        int radius = 6;

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -3; dy <= 4; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    BlockPos pos = origin.add(dx, dy, dz);
                    BlockState st = world.getBlockState(pos);
                    if (st.isOf(targetBlock) && st.getHardness(world, pos) >= 0) {
                        double d = companion.squaredDistanceTo(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                        if (d < bestDistSq) {
                            bestDistSq = d;
                            best = pos.toImmutable();
                        }
                    }
                }
            }
        }
        return best;
    }
}
