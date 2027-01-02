package com.mayank.aicompanion.entity.ai;

import com.mayank.aicompanion.entity.CompanionEntity;
import com.mayank.aicompanion.entity.CompanionMoveMode;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.player.PlayerEntity;

import java.util.EnumSet;

/**
 * V2.2.0 Natural Player-Like Follow AI:
 * - Starts following when owner moves > startDistance away, stops gently at stopDistance.
 * - Walks smoothly when nearby, sprints naturally when > 7 blocks behind.
 * - Respects Box-First Rule (mining box) and At-Home mode.
 */
public class CompanionFollowGoal extends Goal {
    private final CompanionEntity companion;
    private final double walkSpeed;
    private final float startDistance;
    private final float stopDistance;
    private final float teleportDistance;
    private PlayerEntity owner;
    private int updateCountdownTicks;

    public CompanionFollowGoal(CompanionEntity companion, double walkSpeed,
                               float startDistance, float stopDistance, float teleportDistance) {
        this.companion = companion;
        this.walkSpeed = walkSpeed;
        this.startDistance = startDistance;
        this.stopDistance = stopDistance;
        this.teleportDistance = teleportDistance;
        this.setControls(EnumSet.of(Control.MOVE, Control.LOOK));
    }

    @Override
    public boolean canStart() {
        if (companion.getMoveMode() != CompanionMoveMode.FOLLOW
                || companion.isRetreating()
                || companion.isBoxMiningActive()
                || companion.isAtHomeMode()
                || companion.isSleeping()) {
            return false;
        }
        PlayerEntity ownerPlayer = companion.getOwnerPlayer();
        if (ownerPlayer == null || ownerPlayer.isSpectator()) return false;
        if (companion.squaredDistanceTo(ownerPlayer) < (double) (startDistance * startDistance)) return false;
        this.owner = ownerPlayer;
        return true;
    }

    @Override
    public boolean shouldContinue() {
        if (companion.getMoveMode() != CompanionMoveMode.FOLLOW
                || companion.isRetreating()
                || companion.isBoxMiningActive()
                || companion.isAtHomeMode()
                || companion.isSleeping()) {
            return false;
        }
        if (owner == null || !owner.isAlive() || owner.isSpectator()) return false;
        return companion.squaredDistanceTo(owner) > (double) (stopDistance * stopDistance);
    }

    @Override
    public void start() {
        this.updateCountdownTicks = 0;
    }

    @Override
    public void stop() {
        this.owner = null;
        companion.setSprinting(false);
        companion.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (owner == null) return;
        companion.getLookControl().lookAt(owner, 18.0F, companion.getMaxLookPitchChange());

        if (--this.updateCountdownTicks <= 0) {
            this.updateCountdownTicks = 6;
            double distSq = companion.squaredDistanceTo(owner);
            if (companion.isSafeTeleport() && distSq >= (double) (teleportDistance * teleportDistance)) {
                companion.setSprinting(false);
                companion.teleportSafelyNear(owner);
            } else {
                boolean shouldSprint = !companion.isSneaking() && distSq > 49.0; // > 7 blocks away -> sprint
                companion.setSprinting(shouldSprint);
                double moveSpeed = companion.isSneaking()
                        ? 0.65
                        : (shouldSprint ? Math.max(1.32, this.walkSpeed * 1.2) : this.walkSpeed);
                companion.getNavigation().startMovingTo(owner, moveSpeed);
            }
        }
    }
}
