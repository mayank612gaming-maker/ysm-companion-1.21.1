package com.mayank.aicompanion.entity.ai;

import com.mayank.aicompanion.entity.CompanionEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

import java.util.EnumSet;
import java.util.Locale;

/**
 * Player-Like Item Delivery Goal:
 * When the owner asks in chat ("mariya mujhe iron de do" / "drop all"), the companion walks up,
 * looks at the owner, swings her hand, and tosses the requested items cleanly toward them!
 */
public class CompanionGiveItemGoal extends Goal {
    private final CompanionEntity companion;
    private int repathTicks = 0;
    private int timeoutTicks = 0;

    public CompanionGiveItemGoal(CompanionEntity companion) {
        this.companion = companion;
        this.setControls(EnumSet.of(Control.MOVE, Control.LOOK));
    }

    @Override
    public boolean canStart() {
        if (!companion.hasGiveItemRequest() || companion.isRetreating()) return false;
        PlayerEntity owner = companion.getOwnerPlayer();
        return owner != null && owner.isAlive();
    }

    @Override
    public boolean shouldContinue() {
        return canStart() && timeoutTicks < 160;
    }

    @Override
    public void start() {
        repathTicks = 0;
        timeoutTicks = 0;
    }

    @Override
    public void stop() {
        companion.getNavigation().stop();
        companion.clearGiveItemRequest();
    }

    @Override
    public void tick() {
        PlayerEntity owner = companion.getOwnerPlayer();
        if (owner == null) {
            companion.clearGiveItemRequest();
            return;
        }

        timeoutTicks++;
        companion.getLookControl().lookAt(owner, 30.0F, 30.0F);
        double distSq = companion.squaredDistanceTo(owner);

        if (distSq > 3.2 * 3.2) {
            if (distSq > 20.0 * 20.0 && companion.isSafeTeleport()) {
                companion.teleportSafelyNear(owner);
                return;
            }
            if (--repathTicks <= 0) {
                repathTicks = 8;
                companion.getNavigation().startMovingTo(owner, 1.22);
            }
            return;
        }

        // Arrived near owner — toss matching items gently toward them!
        companion.getNavigation().stop();
        String kw = companion.getGiveItemKeyword();
        int tossedStacks = tossMatchingItems(owner, kw);
        companion.swingHand(Hand.MAIN_HAND);
        if (tossedStacks > 0) {
            companion.playSound(SoundEvents.ENTITY_ITEM_PICKUP, 0.55F, 0.9F);
        } else {
            companion.tryAmbientReaction("Arre mere bag me " + kw + " nahi hai abhi!");
        }
        companion.clearGiveItemRequest();
    }

    private int tossMatchingItems(PlayerEntity owner, String keyword) {
        String kw = keyword == null ? "all" : keyword.trim().toLowerCase(Locale.ROOT);
        boolean dropAll = kw.isEmpty() || kw.equals("all") || kw.equals("everything");
        int droppedCount = 0;

        Vec3d dir = owner.getEyePos().subtract(companion.getEyePos());
        if (dir.lengthSquared() < 0.001) dir = new Vec3d(0, 0.1, 0.2);
        dir = dir.normalize().multiply(0.32);

        for (int i = CompanionEntity.SLOT_MAIN_START; i <= CompanionEntity.SLOT_MAIN_END; i++) {
            ItemStack st = companion.getCompanionInventory().getStack(i);
            if (st.isEmpty()) continue;

            if (dropAll || matchesKeyword(st, kw)) {
                ItemStack toDrop = st.copy();
                companion.getCompanionInventory().setStack(i, ItemStack.EMPTY);
                ItemEntity itemEnt = companion.dropStack(toDrop, 1.15F);
                if (itemEnt != null) {
                    itemEnt.setVelocity(dir.x, Math.max(0.16, dir.y + 0.14), dir.z);
                    itemEnt.setPickupDelay(10);
                }
                droppedCount++;
            }
        }
        if (droppedCount > 0) {
            companion.syncEquipmentFromInventory();
        }
        return droppedCount;
    }

    private boolean matchesKeyword(ItemStack stack, String kw) {
        if (kw.equals("food")) {
            return stack.contains(DataComponentTypes.FOOD);
        }
        String path = Registries.ITEM.getId(stack.getItem()).getPath().toLowerCase(Locale.ROOT);
        String display = stack.getName().getString().toLowerCase(Locale.ROOT);
        return path.contains(kw) || display.contains(kw);
    }
}
