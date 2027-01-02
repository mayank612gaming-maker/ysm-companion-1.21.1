package com.mayank.aicompanion.screen;

import com.mayank.aicompanion.entity.CompanionEntity;
import com.mayank.aicompanion.registry.ModScreenHandlers;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.Equipment;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import org.jetbrains.annotations.Nullable;

public class CompanionScreenHandler extends ScreenHandler {
    private final Inventory companionInventory;
    @Nullable
    private final CompanionEntity companion;

    public CompanionScreenHandler(int syncId, PlayerInventory playerInventory, Integer entityId) {
        this(syncId, playerInventory, findCompanion(playerInventory, entityId));
    }

    public CompanionScreenHandler(int syncId, PlayerInventory playerInventory, @Nullable CompanionEntity companion) {
        super(ModScreenHandlers.COMPANION_SCREEN_HANDLER, syncId);
        this.companion = companion;
        this.companionInventory = companion != null
                ? companion.getCompanionInventory()
                : new SimpleInventory(CompanionEntity.INV_SIZE);

        this.companionInventory.onOpen(playerInventory.player);

        this.addSlot(new ArmorFilterSlot(companionInventory, CompanionEntity.SLOT_HEAD, 8, 22, EquipmentSlot.HEAD));
        this.addSlot(new ArmorFilterSlot(companionInventory, CompanionEntity.SLOT_CHEST, 28, 22, EquipmentSlot.CHEST));
        this.addSlot(new ArmorFilterSlot(companionInventory, CompanionEntity.SLOT_LEGS, 48, 22, EquipmentSlot.LEGS));
        this.addSlot(new ArmorFilterSlot(companionInventory, CompanionEntity.SLOT_FEET, 68, 22, EquipmentSlot.FEET));

        this.addSlot(new Slot(companionInventory, CompanionEntity.SLOT_OFFHAND, 108, 22));
        this.addSlot(new Slot(companionInventory, CompanionEntity.SLOT_ATTACK, 148, 22));

        for (int row = 0; row < 4; row++) {
            for (int col = 0; col < 9; col++) {
                int index = col + row * 9;
                this.addSlot(new Slot(companionInventory, index, 8 + col * 18, 54 + row * 18));
            }
        }

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 142 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, 8 + col * 18, 200));
        }
    }

    @Nullable
    private static CompanionEntity findCompanion(PlayerInventory playerInventory, int entityId) {
        Entity entity = playerInventory.player.getWorld().getEntityById(entityId);
        return entity instanceof CompanionEntity c ? c : null;
    }

    @Nullable
    public CompanionEntity getCompanion() {
        return companion;
    }

    @Override
    public boolean canUse(PlayerEntity player) {
        return companion != null && companion.isAlive() && companion.squaredDistanceTo(player) <= 64.0;
    }

    @Override
    public ItemStack quickMove(PlayerEntity player, int slotIndex) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(slotIndex);
        if (slot != null && slot.hasStack()) {
            ItemStack original = slot.getStack();
            result = original.copy();

            int compSlotCount = CompanionEntity.INV_SIZE;
            int totalSlots = this.slots.size();

            if (slotIndex < compSlotCount) {
                if (!this.insertItem(original, compSlotCount, totalSlots, true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                Equipment eq = Equipment.fromStack(original);
                if (eq != null && eq.getSlotType().isArmorSlot()) {
                    if (!this.insertItem(original, 0, 4, false)) {
                        if (!this.insertItem(original, 6, compSlotCount, false)) {
                            return ItemStack.EMPTY;
                        }
                    }
                } else {
                    if (!this.insertItem(original, 6, compSlotCount, false)) {
                        return ItemStack.EMPTY;
                    }
                }
            }

            if (original.isEmpty()) {
                slot.setStack(ItemStack.EMPTY);
            } else {
                slot.markDirty();
            }
        }
        return result;
    }

    @Override
    public void onClosed(PlayerEntity player) {
        super.onClosed(player);
        this.companionInventory.onClose(player);
    }

    private static class ArmorFilterSlot extends Slot {
        private final EquipmentSlot requiredSlot;

        public ArmorFilterSlot(Inventory inventory, int index, int x, int y, EquipmentSlot requiredSlot) {
            super(inventory, index, x, y);
            this.requiredSlot = requiredSlot;
        }

        @Override
        public int getMaxItemCount() {
            return 1;
        }

        @Override
        public boolean canInsert(ItemStack stack) {
            Equipment eq = Equipment.fromStack(stack);
            return eq != null && eq.getSlotType() == this.requiredSlot;
        }
    }
}
