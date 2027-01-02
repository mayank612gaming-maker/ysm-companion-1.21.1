package com.mayank.aicompanion.entity.ai;

import com.mayank.aicompanion.entity.CompanionEntity;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.enums.BedPart;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/**
 * V2 Step 3C — Night Sleep at Home AI.
 * Rules:
 * 1. ONLY activates when the companion is in Go Home mode (AtHomeMode) and Night Sleep is ON.
 *    Never sleeps during normal Follow, Stay, Roam, or Mining!
 * 2. When night falls (or during a thunderstorm) in a bed-safe dimension (Overworld),
 *    finds the nearest unoccupied Bed HEAD inside (or within 2 blocks of) the 3D Home Box.
 * 3. Walks to the bed and enters proper EntityPose.SLEEPING using LivingEntity.sleep(bedHeadPos).
 *    Because CompanionEntity is a PathAwareEntity (not a ServerPlayerEntity), sleeping NEVER
 *    triggers Minecraft's morning time-skip!
 * 4. Automatically wakes up at dawn, if the bed is broken, if called with Come/Recall, or if attacked.
 */
public class CompanionSleepAtHomeGoal extends Goal {
    private final CompanionEntity companion;
    @Nullable
    private BlockPos targetBedHead = null;
    private int scanCooldownTicks = 0;
    private int repathTicks = 0;
    private int stuckTicks = 0;
    private int sleepHealTicks = 0;

    public CompanionSleepAtHomeGoal(CompanionEntity companion) {
        this.companion = companion;
        this.setControls(EnumSet.of(Control.MOVE, Control.LOOK));
    }

    @Override
    public boolean canStart() {
        if (!companion.isAtHomeMode()
                || !companion.hasHomeBox()
                || !companion.isHomeNightSleep()
                || !companion.isNightSleepTime()
                || companion.isRetreating()
                || companion.getTarget() != null) {
            return false;
        }

        if (companion.isSleeping()) {
            targetBedHead = companion.getSleepingPosition().orElse(null);
            return targetBedHead != null && isBedStillValidForCompanion(targetBedHead, true);
        }

        if (scanCooldownTicks > 0) {
            scanCooldownTicks--;
            return false;
        }

        targetBedHead = companion.findNearestAvailableBedInHomeBox();
        if (targetBedHead == null) {
            scanCooldownTicks = 40; // Re-check every 2 seconds if no free bed right now
            return false;
        }
        return true;
    }

    @Override
    public boolean shouldContinue() {
        if (!companion.isAtHomeMode()
                || !companion.hasHomeBox()
                || !companion.isHomeNightSleep()
                || !companion.isNightSleepTime()
                || companion.isRetreating()
                || companion.getTarget() != null) {
            return false;
        }
        if (targetBedHead == null) return false;
        return isBedStillValidForCompanion(targetBedHead, companion.isSleeping());
    }

    @Override
    public void start() {
        repathTicks = 0;
        stuckTicks = 0;
        sleepHealTicks = 0;
    }

    @Override
    public void stop() {
        if (companion.isSleeping()) {
            companion.wakeUp();
        }
        companion.setHeadingToBed(false);
        targetBedHead = null;
        repathTicks = 0;
        stuckTicks = 0;
        sleepHealTicks = 0;
        companion.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (targetBedHead == null) return;

        // Already peacefully sleeping in bed
        if (companion.isSleeping()) {
            companion.setHeadingToBed(false);
            companion.getNavigation().stop();

            // Gentle rest recovery while sleeping (1 HP every 5 seconds)
            if (++sleepHealTicks >= 100) {
                sleepHealTicks = 0;
                if (companion.getHealth() < companion.getMaxHealth()) {
                    companion.heal(1.0F);
                }
            }
            return;
        }

        // Heading to bed
        companion.setHeadingToBed(true);

        double distSq = companion.squaredDistanceTo(
                targetBedHead.getX() + 0.5,
                targetBedHead.getY() + 0.5,
                targetBedHead.getZ() + 0.5
        );

        // Close enough to climb into bed
        if (distSq <= 2.75 * 2.75) {
            companion.getNavigation().stop();
            if (isBedStillValidForCompanion(targetBedHead, false)) {
                companion.setHeadingToBed(false);
                companion.sleep(targetBedHead);
                stuckTicks = 0;
            } else {
                targetBedHead = null;
            }
            return;
        }

        // If very far away from the bed inside a huge house or stuck on furniture/doors, safely step near the bed
        if ((distSq > 32.0 * 32.0 && companion.isSafeTeleport()) || stuckTicks >= 110) {
            if (companion.teleportSafelyNearPos(targetBedHead)) {
                stuckTicks = 0;
                repathTicks = 0;
                return;
            } else if (stuckTicks >= 150) {
                // Directly hop into bed if completely wedged next to it
                if (distSq <= 6.5 * 6.5 && isBedStillValidForCompanion(targetBedHead, false)) {
                    companion.setHeadingToBed(false);
                    companion.sleep(targetBedHead);
                    stuckTicks = 0;
                    return;
                }
                // Otherwise give up briefly and re-scan
                targetBedHead = null;
                scanCooldownTicks = 40;
                return;
            }
        }

        if (--repathTicks <= 0) {
            repathTicks = 12;
            companion.getNavigation().startMovingTo(
                    targetBedHead.getX() + 0.5,
                    targetBedHead.getY(),
                    targetBedHead.getZ() + 0.5,
                    1.05
            );
        }
        stuckTicks++;
    }

    private boolean isBedStillValidForCompanion(BlockPos bedHeadPos, boolean alreadySleepingHere) {
        World world = companion.getWorld();
        BlockState state = world.getBlockState(bedHeadPos);
        if (!(state.getBlock() instanceof BedBlock)) return false;
        if (state.get(BedBlock.PART) != BedPart.HEAD) return false;
        if (!alreadySleepingHere && state.get(BedBlock.OCCUPIED)) return false;
        return true;
    }
}
