package com.mayank.aicompanion.entity.ai;

import com.mayank.aicompanion.entity.CompanionEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.NoPenaltyTargeting;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ItemStackParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

public class CompanionRetreatHealGoal extends Goal {
    private final CompanionEntity companion;
    private int eatTicks = 0;
    private int foodSlot = -1;
    private int repathTicks = 0;

    public CompanionRetreatHealGoal(CompanionEntity companion) {
        this.companion = companion;
        this.setControls(EnumSet.of(Control.MOVE, Control.LOOK));
    }

    @Override
    public boolean canStart() {
        if (companion.isImmediateEatRequested() && companion.hasAnyFood()) return true;
        if (!companion.isAutoHealRetreat()) return false;
        if (companion.getHealth() >= companion.getMaxHealth() * 0.40F) return false;
        return companion.hasAnyFood();
    }

    @Override
    public boolean shouldContinue() {
        if (companion.isImmediateEatRequested() && companion.hasAnyFood()) return true;
        if (!companion.isAutoHealRetreat()) return false;
        if (companion.getHealth() >= companion.getMaxHealth() * 0.80F) return false;
        return companion.hasAnyFood();
    }

    @Override
    public void start() {
        companion.setRetreating(true);
        companion.setTarget(null);
        eatTicks = 0;
        repathTicks = 0;
        foodSlot = companion.findBestFoodSlot();
        if (!companion.isImmediateEatRequested()) {
            companion.tryAmbientReaction("Meri HP kam ho rahi hai, thoda peeche hat ke kha rahi hoon!");
        }
    }

    @Override
    public void stop() {
        companion.setRetreating(false);
        companion.setEatingNow(false);
        companion.setShieldBlocking(false);
        companion.clearImmediateEatRequest();
        eatTicks = 0;
        foodSlot = -1;
        companion.equipAttackWeapon();
    }

    @Override
    public void tick() {
        LivingEntity threat = findNearestThreat();

        if (threat != null && companion.squaredDistanceTo(threat) < 8.5 * 8.5) {
            companion.setEatingNow(false);
            eatTicks = 0;

            if (companion.getOffHandStack().isOf(Items.SHIELD)) {
                companion.setShieldBlocking(true);
            }

            if (--repathTicks <= 0) {
                repathTicks = 10;
                Vec3d awayTarget = NoPenaltyTargeting.findFrom(companion, 12, 5, threat.getPos());
                if (awayTarget == null) {
                    Vec3d dir = companion.getPos().subtract(threat.getPos());
                    if (dir.lengthSquared() < 0.001) {
                        dir = new Vec3d(1, 0, 0);
                    }
                    dir = dir.normalize().multiply(10.0);
                    awayTarget = companion.getPos().add(dir.x, 0, dir.z);
                }
                companion.getNavigation().startMovingTo(awayTarget.x, awayTarget.y, awayTarget.z, 1.32);
            }
            return;
        }

        companion.getNavigation().stop();
        companion.setShieldBlocking(false);

        if (foodSlot < 0 || !companion.getCompanionInventory().getStack(foodSlot).contains(DataComponentTypes.FOOD)) {
            foodSlot = companion.findBestFoodSlot();
            if (foodSlot < 0) return;
        }

        ItemStack foodStack = companion.getCompanionInventory().getStack(foodSlot);
        FoodComponent food = foodStack.get(DataComponentTypes.FOOD);
        if (food == null) return;

        if (foodSlot != CompanionEntity.SLOT_OFFHAND) {
            companion.selectMainHandSlot(foodSlot);
        }

        companion.setEatingNow(true);
        eatTicks++;

        if (eatTicks % 4 == 0) {
            companion.playSound(SoundEvents.ENTITY_GENERIC_EAT, 0.7F, 0.9F + companion.getRandom().nextFloat() * 0.2F);
            if (companion.getWorld() instanceof ServerWorld serverWorld) {
                Vec3d look = companion.getRotationVector();
                serverWorld.spawnParticles(
                        new ItemStackParticleEffect(ParticleTypes.ITEM, foodStack),
                        companion.getX() + look.x * 0.4,
                        companion.getEyeY() - 0.15,
                        companion.getZ() + look.z * 0.4,
                        5, 0.1, 0.1, 0.1, 0.05
                );
            }
        }

        if (eatTicks >= 32) {
            float healAmount = Math.max(4.0F, food.nutrition() * 1.5F);
            companion.heal(healAmount);

            for (FoodComponent.StatusEffectEntry entry : food.effects()) {
                if (companion.getRandom().nextFloat() < entry.probability()) {
                    companion.addStatusEffect(new StatusEffectInstance(entry.effect()));
                }
            }

            companion.playSound(SoundEvents.ENTITY_PLAYER_BURP, 0.6F, 1.0F);
            foodStack.decrement(1);
            companion.getCompanionInventory().setStack(foodSlot, foodStack);
            companion.syncEquipmentFromInventory();

            companion.clearImmediateEatRequest();
            eatTicks = 0;
            companion.setEatingNow(false);
            foodSlot = companion.findBestFoodSlot();
        }
    }

    @Nullable
    private LivingEntity findNearestThreat() {
        List<HostileEntity> hostiles = companion.getWorld().getEntitiesByClass(
                HostileEntity.class,
                companion.getBoundingBox().expand(14.0, 6.0, 14.0),
                LivingEntity::isAlive
        );
        return hostiles.stream()
                .min(Comparator.comparingDouble(companion::squaredDistanceTo))
                .orElse(null);
    }
}
