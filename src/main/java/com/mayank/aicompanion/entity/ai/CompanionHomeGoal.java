package com.mayank.aicompanion.entity.ai;

import com.mayank.aicompanion.entity.CompanionEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/**
 * V2 Step 3B — Go Home & Roam Around Home AI.
 * When AtHomeMode is ON:
 * - Walks (or safely teleports if very far / stuck) back into the 3D Home Box.
 * - Gently strolls & hangs out inside and immediately around the Home Box.
 * - Automatically yields if the companion needs to Retreat/Heal or defend itself in Combat.
 */
public class CompanionHomeGoal extends Goal {
    private final CompanionEntity companion;
    @Nullable
    private BlockPos currentRoamTarget = null;
    private int waitTicks = 0;
    private int repathTicks = 0;
    private int stuckTicks = 0;

    public CompanionHomeGoal(CompanionEntity companion) {
        this.companion = companion;
        this.setControls(EnumSet.of(Control.MOVE, Control.LOOK));
    }

    @Override
    public boolean canStart() {
        return companion.isAtHomeMode()
                && companion.hasHomeBox()
                && !companion.isSleeping()
                && !companion.isHeadingToBed()
                && !companion.isRetreating()
                && companion.getTarget() == null;
    }

    @Override
    public boolean shouldContinue() {
        return canStart();
    }

    @Override
    public void start() {
        currentRoamTarget = null;
        waitTicks = 0;
        repathTicks = 0;
        stuckTicks = 0;
    }

    @Override
    public void stop() {
        currentRoamTarget = null;
        companion.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (!companion.hasHomeBox()) {
            companion.setAtHomeMode(false);
            return;
        }

        BlockPos pos = companion.getBlockPos();
        // Allow roaming inside Home Box and up to 2 blocks around its perimeter
        boolean nearHome = companion.isInsideHomeBoxExpanded(pos, 2);

        // 1. Companion is outside the Home Zone -> return home!
        if (!nearHome) {
            BlockPos homeCenter = companion.getHomeBoxCenterPos();
            double distSq = companion.squaredDistanceTo(
                    homeCenter.getX() + 0.5,
                    homeCenter.getY(),
                    homeCenter.getZ() + 0.5
            );

            // If very far away (> 34 blocks) or stuck trying to reach home, safely teleport inside Home Box
            if ((distSq > 34.0 * 34.0 && companion.isSafeTeleport()) || stuckTicks > 110) {
                if (companion.teleportSafelyInsideHomeBox()) {
                    stuckTicks = 0;
                    repathTicks = 0;
                    currentRoamTarget = null;
                    waitTicks = 25;
                    return;
                }
            }

            if (currentRoamTarget == null || !companion.isInsideHomeBox(currentRoamTarget)) {
                currentRoamTarget = companion.findSafeSpotInHomeBox(0);
                if (currentRoamTarget == null) {
                    currentRoamTarget = homeCenter;
                }
            }

            if (--repathTicks <= 0) {
                repathTicks = 12;
                companion.getNavigation().startMovingTo(
                        currentRoamTarget.getX() + 0.5,
                        currentRoamTarget.getY(),
                        currentRoamTarget.getZ() + 0.5,
                        1.15
                );
            }
            stuckTicks++;
            return;
        }

        // 2. Companion is inside / around the Home Box -> relax and roam naturally!
        stuckTicks = 0;

        if (waitTicks > 0) {
            waitTicks--;
            return;
        }

        if (currentRoamTarget == null) {
            // 75% chance to pick a spot strictly inside Home Box, 25% chance right around perimeter (+2)
            int pad = companion.getRandom().nextInt(4) == 0 ? 2 : 0;
            currentRoamTarget = companion.findSafeSpotInHomeBox(pad);
            repathTicks = 0;
            if (currentRoamTarget == null) {
                waitTicks = 40;
                return;
            }
        }

        double distSq = companion.squaredDistanceTo(
                currentRoamTarget.getX() + 0.5,
                currentRoamTarget.getY(),
                currentRoamTarget.getZ() + 0.5
        );

        if (distSq <= 2.25) {
            // Arrived at stroll spot — pause and look around naturally
            companion.getNavigation().stop();
            currentRoamTarget = null;
            waitTicks = 45 + companion.getRandom().nextInt(70);
            return;
        }

        if (--repathTicks <= 0) {
            repathTicks = 16;
            boolean started = companion.getNavigation().startMovingTo(
                    currentRoamTarget.getX() + 0.5,
                    currentRoamTarget.getY(),
                    currentRoamTarget.getZ() + 0.5,
                    0.82
            );
            if (!started) {
                // Spot unreachable (e.g. blocked by closed door or wall), pick another spot
                currentRoamTarget = null;
                waitTicks = 25;
            }
        }
    }
}
