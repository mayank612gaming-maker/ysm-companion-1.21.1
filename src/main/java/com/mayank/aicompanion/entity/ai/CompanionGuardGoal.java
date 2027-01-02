package com.mayank.aicompanion.entity.ai;

import com.mayank.aicompanion.entity.CompanionEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;

import java.util.Comparator;
import java.util.List;

/**
 * Real-Player Awareness & Guard AI:
 * - When Guard Mode is ON, actively scans 18 blocks around the owner and intercepts hostile mobs!
 * - Even when Guard Mode is OFF, warns the owner if a Creeper sneaks up close behind them!
 */
public class CompanionGuardGoal extends Goal {
    private final CompanionEntity companion;
    private int scanCooldown = 0;

    public CompanionGuardGoal(CompanionEntity companion) {
        this.companion = companion;
    }

    @Override
    public boolean canStart() {
        if (companion.isRetreating() || companion.isSleeping() || companion.getTarget() != null) {
            return false;
        }
        if (--scanCooldown > 0) return false;
        scanCooldown = 12;
        return companion.getOwnerPlayer() != null;
    }

    @Override
    public boolean shouldContinue() {
        return false;
    }

    @Override
    public void start() {
        PlayerEntity owner = companion.getOwnerPlayer();
        if (owner == null) return;

        double radius = companion.isGuardMode() ? 18.0 : 9.0;
        Box area = owner.getBoundingBox().expand(radius);
        List<HostileEntity> hostiles = companion.getWorld().getEntitiesByClass(
                HostileEntity.class,
                area,
                Entity::isAlive
        );
        if (hostiles.isEmpty()) return;

        // Alert owner if a Creeper is dangerously close!
        for (HostileEntity h : hostiles) {
            if (h instanceof CreeperEntity && h.squaredDistanceTo(owner) < 8.5 * 8.5) {
                companion.tryAmbientReaction("Arre Creeper paas hai!! Peeche hato jaldi!");
                break;
            }
        }

        if (companion.isGuardMode() && companion.isAttackMyTarget() && !companion.isAtHomeMode()) {
            HostileEntity nearest = hostiles.stream()
                    .min(Comparator.comparingDouble(h -> h.squaredDistanceTo(owner)))
                    .orElse(null);
            if (nearest != null) {
                companion.setTarget(nearest);
                companion.equipAttackWeapon();
            }
        }
    }
}
