package com.mayank.aicompanion.entity.ai;

import com.mayank.aicompanion.entity.CompanionEntity;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.item.BowItem;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

import java.util.EnumSet;

/**
 * Real-Player Style Combat AI:
 * - Creeper Kiting: backs away immediately if a Creeper starts swelling (fuseSpeed > 0)!
 * - Melee PvP Movement: dynamic left/right strafing + occasional critical hit jump attacks!
 * - Smart Ranged Bow/Crossbow combat with arrow & Infinity support.
 */
public class CompanionCombatGoal extends Goal {
    private final CompanionEntity companion;
    private int attackCooldown = 0;
    private int repathTicks = 0;
    private int strafeSwitchTicks = 0;
    private float strafeDir = 0.55F;

    public CompanionCombatGoal(CompanionEntity companion) {
        this.companion = companion;
        this.setControls(EnumSet.of(Control.MOVE, Control.LOOK));
    }

    @Override
    public boolean canStart() {
        if (!companion.isAttackMyTarget() || companion.isRetreating()) return false;
        LivingEntity target = companion.getTarget();
        return target != null && target.isAlive() && companion.squaredDistanceTo(target) <= 36.0 * 36.0;
    }

    @Override
    public boolean shouldContinue() {
        return canStart();
    }

    @Override
    public void start() {
        companion.equipAttackWeapon();
        attackCooldown = 0;
        repathTicks = 0;
        strafeSwitchTicks = 0;
    }

    @Override
    public void stop() {
        companion.setSprinting(false);
        companion.getMoveControl().strafeTo(0.0F, 0.0F);
        companion.getNavigation().stop();
    }

    @Override
    public void tick() {
        LivingEntity target = companion.getTarget();
        if (target == null || !target.isAlive()) {
            companion.setTarget(null);
            return;
        }

        companion.equipAttackWeapon();
        companion.getLookControl().lookAt(target, 35.0F, 35.0F);
        if (attackCooldown > 0) attackCooldown--;

        // Real-player Creeper Kiting: back off whenever a Creeper starts hissing!
        if (target instanceof CreeperEntity creeper && creeper.getFuseSpeed() > 0 && companion.squaredDistanceTo(creeper) < 6.5 * 6.5) {
            Vec3d away = companion.getPos().subtract(creeper.getPos());
            if (away.lengthSquared() < 0.001) away = new Vec3d(1, 0, 0);
            away = away.normalize().multiply(6.0);
            companion.setSprinting(true);
            companion.getNavigation().startMovingTo(companion.getX() + away.x, companion.getY(), companion.getZ() + away.z, 1.38);
            return;
        }

        ItemStack weapon = companion.getMainHandStack();
        boolean isRanged = weapon.getItem() instanceof BowItem || weapon.getItem() instanceof CrossbowItem;
        int arrowSlot = isRanged ? findArrowSlot() : -1;

        if (isRanged && arrowSlot != -1) {
            handleRangedCombat(target, weapon, arrowSlot);
        } else {
            handleMeleeCombat(target, weapon);
        }
    }

    private void handleMeleeCombat(LivingEntity target, ItemStack weapon) {
        double distSq = companion.squaredDistanceTo(target);
        double reachSq = Math.pow(companion.getWidth() * 2.0F + target.getWidth() + 1.15, 2);

        if (--strafeSwitchTicks <= 0) {
            strafeSwitchTicks = 18 + companion.getRandom().nextInt(20);
            strafeDir = companion.getRandom().nextBoolean() ? 0.55F : -0.55F;
        }

        if (distSq > reachSq * 0.9) {
            companion.setSprinting(distSq > 16.0);
            if (--repathTicks <= 0) {
                repathTicks = 5;
                companion.getNavigation().startMovingTo(target, distSq > 16.0 ? 1.32 : 1.18);
            }
        } else {
            // Player-like melee strafing around the mob!
            companion.getNavigation().stop();
            float forward = distSq < 2.2 ? -0.35F : 0.2F;
            companion.getMoveControl().strafeTo(forward, strafeDir);
        }

        if (distSq <= reachSq && attackCooldown <= 0) {
            // Occasional critical-hit jump like a real Minecraft PvP player!
            if (companion.isOnGround() && !companion.isStrictJumpSync() && companion.getRandom().nextInt(3) == 0) {
                companion.getJumpControl().setActive();
            }
            companion.swingHand(Hand.MAIN_HAND);
            boolean hit = companion.tryAttack(target);
            if (hit && !weapon.isEmpty() && weapon.isDamageable() && CompanionEntity.isItemSafeDurability(weapon)) {
                weapon.damage(1, companion, EquipmentSlot.MAINHAND);
                companion.getCompanionInventory().setStack(companion.getActiveMainHandSlot(), weapon.copy());
            }
            attackCooldown = 11;
        }
    }

    private void handleRangedCombat(LivingEntity target, ItemStack bow, int arrowSlot) {
        double distSq = companion.squaredDistanceTo(target);
        boolean canSee = companion.getVisibilityCache().canSee(target);

        if (distSq > 16.0 * 16.0 || !canSee) {
            if (--repathTicks <= 0) {
                repathTicks = 8;
                companion.getNavigation().startMovingTo(target, 1.18);
            }
        } else {
            companion.getNavigation().stop();
            // Gentle ranged strafing
            companion.getMoveControl().strafeTo(distSq < 25.0 ? -0.35F : 0.0F, strafeDir * 0.7F);
        }

        if (canSee && distSq <= 24.0 * 24.0 && attackCooldown <= 0) {
            ItemStack arrowStack = companion.getCompanionInventory().getStack(arrowSlot);
            ArrowEntity arrow = new ArrowEntity(companion.getWorld(), companion, arrowStack.copyWithCount(1), bow);

            double dx = target.getX() - companion.getX();
            double dy = target.getBodyY(0.4) - arrow.getY();
            double dz = target.getZ() - companion.getZ();
            double horizontal = Math.sqrt(dx * dx + dz * dz);

            arrow.setVelocity(dx, dy + horizontal * 0.18, dz, 1.7F, 2.5F);
            companion.getWorld().spawnEntity(arrow);
            companion.swingHand(Hand.MAIN_HAND);
            companion.playSound(SoundEvents.ENTITY_ARROW_SHOOT, 1.0F, 1.0F / (companion.getRandom().nextFloat() * 0.4F + 0.8F));

            boolean hasInfinity = bow.getEnchantments().getEnchantments().stream()
                    .anyMatch(entry -> entry.matchesKey(Enchantments.INFINITY));
            if (!hasInfinity) {
                arrowStack.decrement(1);
                companion.getCompanionInventory().setStack(arrowSlot, arrowStack);
                companion.syncEquipmentFromInventory();
            }

            if (bow.isDamageable() && CompanionEntity.isItemSafeDurability(bow)) {
                bow.damage(1, companion, EquipmentSlot.MAINHAND);
                companion.getCompanionInventory().setStack(companion.getActiveMainHandSlot(), bow.copy());
            }
            attackCooldown = 22;
        }
    }

    private int findArrowSlot() {
        if (companion.getCompanionInventory().getStack(CompanionEntity.SLOT_OFFHAND).isIn(ItemTags.ARROWS)) {
            return CompanionEntity.SLOT_OFFHAND;
        }
        for (int i = CompanionEntity.SLOT_MAIN_START; i <= CompanionEntity.SLOT_MAIN_END; i++) {
            if (companion.getCompanionInventory().getStack(i).isIn(ItemTags.ARROWS)) {
                return i;
            }
        }
        return -1;
    }
}
