package com.mayank.aicompanion.item;

import com.mayank.aicompanion.entity.CompanionEntity;
import com.mayank.aicompanion.entity.CompanionMineTarget;
import com.mayank.aicompanion.entity.CompanionMoveMode;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

import java.util.List;

public class CompanionWhistleItem extends Item {
    public CompanionWhistleItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!world.isClient) {
            int recalled = recallOwnedCompanions(world, user);
            world.playSound(null, user.getBlockPos(), SoundEvents.BLOCK_NOTE_BLOCK_FLUTE.value(), SoundCategory.PLAYERS, 1.0F, 1.5F);
            if (recalled > 0) {
                user.sendMessage(Text.literal("Recalled " + recalled + " companion(s) to your side!"), true);
            } else {
                user.sendMessage(Text.literal("No owned companions found within 128 blocks."), true);
            }
            user.getItemCooldownManager().set(this, 30);
        }
        return TypedActionResult.success(stack, world.isClient);
    }

    public static int recallOwnedCompanions(World world, PlayerEntity owner) {
        Box box = owner.getBoundingBox().expand(128.0);
        List<CompanionEntity> companions = world.getEntitiesByClass(
                CompanionEntity.class,
                box,
                c -> c.isAlive() && c.isOwnedBy(owner)
        );
        int count = 0;
        for (CompanionEntity companion : companions) {
            companion.setMoveMode(CompanionMoveMode.FOLLOW);
            companion.setTarget(null);
            companion.clearMirrorMine();
            companion.setSelectedMineTarget(CompanionMineTarget.NONE);
            companion.setBoxMiningActive(false);
            companion.setAtHomeMode(false);
            if (companion.teleportSafelyNear(owner)) {
                count++;
            }
        }
        return count;
    }
}
