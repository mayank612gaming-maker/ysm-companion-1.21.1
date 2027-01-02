package com.mayank.aicompanion.item;

import com.mayank.aicompanion.ai.AiBrainManager;
import com.mayank.aicompanion.entity.CompanionEntity;
import com.mayank.aicompanion.registry.ModEntities;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class CompanionCrystalItem extends Item {
    public CompanionCrystalItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        World world = context.getWorld();
        PlayerEntity player = context.getPlayer();
        if (player == null) {
            return ActionResult.PASS;
        }
        if (!world.isClient) {
            BlockPos spawnPos = context.getBlockPos().offset(context.getSide());
            CompanionEntity companion = ModEntities.COMPANION.create(world);
            if (companion != null) {
                companion.refreshPositionAndAngles(
                        spawnPos.getX() + 0.5,
                        spawnPos.getY(),
                        spawnPos.getZ() + 0.5,
                        player.getYaw(),
                        0.0F
                );
                companion.setOwnerUuid(player.getUuid());
                companion.setCompanionName(CompanionEntity.DEFAULT_COMPANION_NAME);
                companion.triggerCrouchGreet();
                world.spawnEntity(companion);
                world.playSound(null, spawnPos, SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.7F, 1.3F);

                ItemStack stack = context.getStack();
                if (!player.getAbilities().creativeMode) {
                    stack.decrement(1);
                }
                if (player instanceof ServerPlayerEntity sp) {
                    AiBrainManager.sendCompanionChat(companion, sp,
                            "Heyy " + sp.getName().getString() + "! Main " + companion.getCompanionName()
                                    + " hoon — bas chat me mera naam leke kuch bhi bolo, aur right-click se rename ya model change kar sakte ho!");
                }
            }
        }
        return ActionResult.success(world.isClient);
    }
}
