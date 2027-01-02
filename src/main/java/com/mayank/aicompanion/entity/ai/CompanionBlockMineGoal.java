package com.mayank.aicompanion.entity.ai;

import com.mayank.aicompanion.entity.CompanionEntity;
import com.mayank.aicompanion.entity.CompanionMineTarget;
import net.minecraft.block.BlockState;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;

public class CompanionBlockMineGoal extends Goal {
    private final CompanionEntity companion;
    @Nullable
    private BlockPos currentTargetPos = null;
    private int miningProgressTicks = 0;
    private int requiredTicks = 20;
    private int stuckTicks = 0;
    private int repathTicks = 0;
    private int scanCooldownTicks = 0;
    private final Map<BlockPos, Long> unreachableCooldown = new HashMap<>();

    public CompanionBlockMineGoal(CompanionEntity companion) {
        this.companion = companion;
        this.setControls(EnumSet.of(Control.MOVE, Control.LOOK));
    }

    @Override
    public boolean canStart() {
        if (!companion.hasBlockMineTarget() || companion.isBoxMiningActive() || companion.isAtHomeMode()
                || companion.isRetreating() || companion.getTarget() != null) {
            return false;
        }
        if (scanCooldownTicks > 0) {
            scanCooldownTicks--;
            return false;
        }
        currentTargetPos = findNearestTargetBlock();
        if (currentTargetPos == null) {
            scanCooldownTicks = 25;
            return false;
        }
        return true;
    }

    @Override
    public boolean shouldContinue() {
        if (!companion.hasBlockMineTarget() || companion.isBoxMiningActive() || companion.isAtHomeMode()
                || companion.isRetreating() || companion.getTarget() != null) {
            return false;
        }
        if (currentTargetPos == null) return false;
        BlockState state = companion.getWorld().getBlockState(currentTargetPos);
        return companion.getSelectedMineTarget().matches(state) && stuckTicks < 85;
    }

    @Override
    public void start() {
        miningProgressTicks = 0;
        stuckTicks = 0;
        repathTicks = 0;
        prepareToolAndBreakTime();
    }

    @Override
    public void stop() {
        if (currentTargetPos != null) {
            companion.getWorld().setBlockBreakingInfo(companion.getId(), currentTargetPos, -1);
            if (stuckTicks >= 85) {
                unreachableCooldown.put(currentTargetPos.toImmutable(), companion.getWorld().getTime() + 300L);
            }
        }
        companion.setMiningNow(false);
        currentTargetPos = null;
        miningProgressTicks = 0;
        stuckTicks = 0;
        if (companion.getTarget() != null || !companion.hasBlockMineTarget()) {
            companion.equipAttackWeapon();
        }
    }

    @Override
    public void tick() {
        if (currentTargetPos == null) return;
        World world = companion.getWorld();
        BlockState state = world.getBlockState(currentTargetPos);
        CompanionMineTarget mineTarget = companion.getSelectedMineTarget();

        if (!mineTarget.matches(state)) {
            world.setBlockBreakingInfo(companion.getId(), currentTargetPos, -1);
            pickNextBlock();
            return;
        }

        double distSq = companion.squaredDistanceTo(
                currentTargetPos.getX() + 0.5,
                currentTargetPos.getY() + 0.5,
                currentTargetPos.getZ() + 0.5
        );

        double maxReach = (mineTarget == CompanionMineTarget.WOOD) ? 5.2 : 4.5;

        if (distSq > maxReach * maxReach) {
            if (--repathTicks <= 0) {
                repathTicks = 10;
                companion.getNavigation().startMovingTo(
                        currentTargetPos.getX() + 0.5,
                        currentTargetPos.getY(),
                        currentTargetPos.getZ() + 0.5,
                        1.18
                );
            }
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

        if (miningProgressTicks == 0) {
            prepareToolAndBreakTime();
        }

        if (miningProgressTicks % 5 == 0) {
            companion.triggerMiningSwing();
        }

        miningProgressTicks++;
        int stage = Math.min(9, (int) ((miningProgressTicks / (float) Math.max(1, requiredTicks)) * 10.0F));
        world.setBlockBreakingInfo(companion.getId(), currentTargetPos, stage);

        if (miningProgressTicks >= requiredTicks) {
            world.setBlockBreakingInfo(companion.getId(), currentTargetPos, -1);
            companion.breakBlockWithEquippedTool(currentTargetPos);
            miningProgressTicks = 0;
            pickNextBlock();
        }
    }

    private void pickNextBlock() {
        currentTargetPos = findNearestTargetBlock();
        miningProgressTicks = 0;
        stuckTicks = 0;
        repathTicks = 0;
        if (currentTargetPos != null) {
            prepareToolAndBreakTime();
        }
    }

    private void prepareToolAndBreakTime() {
        if (currentTargetPos == null) return;
        World world = companion.getWorld();
        BlockState state = world.getBlockState(currentTargetPos);
        float hardness = state.getHardness(world, currentTargetPos);
        if (hardness < 0) {
            unreachableCooldown.put(currentTargetPos.toImmutable(), world.getTime() + 600L);
            currentTargetPos = null;
            return;
        }

        companion.equipBestToolForBlock(state);
        ItemStack tool = companion.getMainHandStack();
        float speed = Math.max(1.0F, tool.getMiningSpeedMultiplier(state));
        int eff = CompanionEntity.getEfficiencyLevel(tool);
        if (speed > 1.0F && eff > 0) {
            speed += (eff * eff + 1);
        }
        float multiplier = (!state.isToolRequired() || tool.isSuitableFor(state)) ? 24.0F : 75.0F;
        requiredTicks = Math.max(4, Math.min(180, (int) ((hardness * multiplier) / speed)));
    }

    @Nullable
    private BlockPos findNearestTargetBlock() {
        CompanionMineTarget target = companion.getSelectedMineTarget();
        if (target == CompanionMineTarget.NONE) return null;

        World world = companion.getWorld();
        long now = world.getTime();
        unreachableCooldown.entrySet().removeIf(e -> e.getValue() <= now);

        BlockPos origin = companion.getBlockPos();
        int radius = companion.getMineRadius();
        int minDy = -4;
        int maxDy = (target == CompanionMineTarget.WOOD) ? 10 : 5;

        BlockPos bestExposed = null;
        double bestExposedDistSq = Double.MAX_VALUE;
        BlockPos bestAny = null;
        double bestAnyDistSq = Double.MAX_VALUE;

        BlockPos.Mutable mutable = new BlockPos.Mutable();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > radius * radius) continue;
                for (int dy = minDy; dy <= maxDy; dy++) {
                    mutable.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
                    if (unreachableCooldown.containsKey(mutable)) continue;

                    BlockState st = world.getBlockState(mutable);
                    if (!target.matches(st) || st.getHardness(world, mutable) < 0) continue;

                    double distSq = companion.squaredDistanceTo(
                            mutable.getX() + 0.5,
                            mutable.getY() + 0.5,
                            mutable.getZ() + 0.5
                    );

                    boolean exposed = isBlockExposed(world, mutable);
                    if (exposed) {
                        if (distSq < bestExposedDistSq) {
                            bestExposedDistSq = distSq;
                            bestExposed = mutable.toImmutable();
                        }
                    } else if (distSq < bestAnyDistSq) {
                        bestAnyDistSq = distSq;
                        bestAny = mutable.toImmutable();
                    }
                }
            }
        }
        return bestExposed != null ? bestExposed : bestAny;
    }

    private boolean isBlockExposed(World world, BlockPos pos) {
        for (Direction dir : Direction.values()) {
            BlockPos neighbor = pos.offset(dir);
            if (!world.getBlockState(neighbor).isOpaqueFullCube(world, neighbor)) {
                return true;
            }
        }
        return false;
    }
}
