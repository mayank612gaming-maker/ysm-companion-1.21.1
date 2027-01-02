package com.mayank.aicompanion.entity.ai;

import com.mayank.aicompanion.entity.CompanionEntity;
import net.minecraft.block.BlockState;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/**
 * V2 Step 2 — Mining Stick 3D Box Excavation Goal.
 * Mines every breakable solid/non-fluid block inside the yellow 3D box (top layer down to depth 1-10),
 * automatically switching right hand to the fastest tool per block, yielding temporarily to Combat/Healing,
 * and refusing to follow the owner until the box is 100% cleared (or manually stopped).
 */
public class CompanionBoxMineGoal extends Goal {
    private final CompanionEntity companion;
    @Nullable
    private BlockPos currentTargetPos = null;
    private int miningProgressTicks = 0;
    private int requiredTicks = 18;
    private int stuckTicks = 0;
    private int repathTicks = 0;

    public CompanionBoxMineGoal(CompanionEntity companion) {
        this.companion = companion;
        this.setControls(EnumSet.of(Control.MOVE, Control.LOOK));
    }

    @Override
    public boolean canStart() {
        if (!companion.isBoxMiningActive() || companion.isRetreating() || companion.getTarget() != null) {
            return false;
        }
        currentTargetPos = findNextBoxBlock();
        if (currentTargetPos == null) {
            finishBoxAndResumeFollow();
            return false;
        }
        return true;
    }

    @Override
    public boolean shouldContinue() {
        if (!companion.isBoxMiningActive() || companion.isRetreating() || companion.getTarget() != null) {
            return false;
        }
        return currentTargetPos != null;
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
        }
        companion.setMiningNow(false);
        currentTargetPos = null;
        miningProgressTicks = 0;
        stuckTicks = 0;
        // Switch back to attack weapon if combat interrupted or box finished/stopped
        if (companion.getTarget() != null || !companion.isBoxMiningActive()) {
            companion.equipAttackWeapon();
        }
    }

    @Override
    public void tick() {
        if (currentTargetPos == null) return;
        World world = companion.getWorld();
        BlockState state = world.getBlockState(currentTargetPos);

        if (!isMineableBoxBlock(world, currentTargetPos, state)) {
            world.setBlockBreakingInfo(companion.getId(), currentTargetPos, -1);
            pickNextBlock();
            return;
        }

        double distSq = companion.squaredDistanceTo(
                currentTargetPos.getX() + 0.5,
                currentTargetPos.getY() + 0.5,
                currentTargetPos.getZ() + 0.5
        );

        // If far away from the mining box, teleport safely near the target block to start right away
        if (distSq > 24.0 * 24.0 && companion.isSafeTeleport()) {
            companion.teleportSafelyNearPos(currentTargetPos.up());
            stuckTicks = 0;
            repathTicks = 0;
            return;
        }

        // Standard reach is 4.8 blocks; if slightly stuck on an edge, extend reach slightly to 5.6
        double effectiveReach = (stuckTicks > 40) ? 5.6 : 4.8;

        if (distSq > effectiveReach * effectiveReach) {
            if (--repathTicks <= 0) {
                repathTicks = 8;
                companion.getNavigation().startMovingTo(
                        currentTargetPos.getX() + 0.5,
                        currentTargetPos.getY() + 0.5,
                        currentTargetPos.getZ() + 0.5,
                        1.22
                );
            }
            stuckTicks++;
            if (stuckTicks >= 80) {
                // Step closer safely if wedged on pit geometry
                companion.teleportSafelyNearPos(currentTargetPos.up());
                stuckTicks = 0;
            }
            return;
        }

        // In reach — mine block with fastest matching tool!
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
        currentTargetPos = findNextBoxBlock();
        miningProgressTicks = 0;
        stuckTicks = 0;
        repathTicks = 0;
        if (currentTargetPos != null) {
            prepareToolAndBreakTime();
        } else {
            finishBoxAndResumeFollow();
        }
    }

    private void finishBoxAndResumeFollow() {
        companion.clearMiningBox();
        companion.playSound(SoundEvents.ENTITY_PLAYER_LEVELUP, 0.7F, 1.4F);
        PlayerEntity owner = companion.getOwnerPlayer();
        if (owner != null) {
            owner.sendMessage(
                    Text.literal("Mining Box complete! Companion is now following you again.")
                            .formatted(Formatting.GREEN),
                    true
            );
        }
    }

    private void prepareToolAndBreakTime() {
        if (currentTargetPos == null) return;
        World world = companion.getWorld();
        BlockState state = world.getBlockState(currentTargetPos);
        float hardness = state.getHardness(world, currentTargetPos);
        if (hardness < 0) {
            pickNextBlock();
            return;
        }

        companion.equipBestToolForBlock(state);
        ItemStack tool = companion.getMainHandStack();
        float speed = Math.max(1.0F, tool.getMiningSpeedMultiplier(state));
        int eff = CompanionEntity.getEfficiencyLevel(tool);
        if (speed > 1.0F && eff > 0) {
            speed += (eff * eff + 1);
        }
        float multiplier = (!state.isToolRequired() || tool.isSuitableFor(state)) ? 22.0F : 70.0F;
        requiredTicks = Math.max(3, Math.min(180, (int) ((hardness * multiplier) / speed)));
    }

    /**
     * Scans the 3D box from TOP layer down to BOTTOM layer (depth 1..10).
     * Always clears the highest remaining layer first so the companion works cleanly top-down!
     */
    @Nullable
    private BlockPos findNextBoxBlock() {
        if (!companion.hasMineBox()) return null;

        World world = companion.getWorld();
        BlockPos min = companion.getMineBoxMin();
        BlockPos max = companion.getMineBoxMax();
        int topY = max.getY();
        int bottomY = companion.getMineBoxBottomY();

        BlockPos.Mutable mutable = new BlockPos.Mutable();

        for (int y = topY; y >= bottomY; y--) {
            BlockPos bestOnLayer = null;
            double bestDistSq = Double.MAX_VALUE;

            for (int x = min.getX(); x <= max.getX(); x++) {
                for (int z = min.getZ(); z <= max.getZ(); z++) {
                    mutable.set(x, y, z);
                    BlockState state = world.getBlockState(mutable);
                    if (!isMineableBoxBlock(world, mutable, state)) continue;

                    double distSq = companion.squaredDistanceTo(x + 0.5, y + 0.5, z + 0.5);
                    if (distSq < bestDistSq) {
                        bestDistSq = distSq;
                        bestOnLayer = mutable.toImmutable();
                    }
                }
            }
            if (bestOnLayer != null) {
                return bestOnLayer;
            }
        }
        return null;
    }

    private boolean isMineableBoxBlock(World world, BlockPos pos, BlockState state) {
        if (state.isAir()) return false;
        // Skip liquids (water/lava) and unbreakable blocks (bedrock, barriers, end portal frames)
        if (!state.getFluidState().isEmpty() && state.isReplaceable()) return false;
        return state.getHardness(world, pos) >= 0.0F;
    }
}
