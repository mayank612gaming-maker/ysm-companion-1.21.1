package com.mayank.aicompanion.item;

import com.mayank.aicompanion.entity.CompanionEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * V2 Step 2 — Companion Mining Stick.
 * - Right-Click Block #1: Sets Pos 1 (Yellow outline appears around the block)
 * - Right-Click Block #2: Sets Pos 2 (Full 3D yellow box appears & assigns to Companion)
 * - Right-Click Air: Start / Stop Box Mining
 * - Sneak + Right-Click (Air or Block): Cycle Mining Depth (1 to 10 blocks down)
 */
public class MiningStickItem extends Item {
    public static final int MAX_DEPTH = 10;
    public static final int MAX_HORIZONTAL_SPAN = 48;

    private static final String KEY_HAS_POS1 = "HasPos1";
    private static final String KEY_POS1_X = "Pos1X";
    private static final String KEY_POS1_Y = "Pos1Y";
    private static final String KEY_POS1_Z = "Pos1Z";

    private static final String KEY_HAS_POS2 = "HasPos2";
    private static final String KEY_POS2_X = "Pos2X";
    private static final String KEY_POS2_Y = "Pos2Y";
    private static final String KEY_POS2_Z = "Pos2Z";

    private static final String KEY_DEPTH = "MineDepth";

    public MiningStickItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        World world = context.getWorld();
        PlayerEntity player = context.getPlayer();
        if (player == null) return ActionResult.PASS;

        ItemStack stack = context.getStack();

        // Sneak + Right-Click = Cycle Depth (1..10)
        if (player.isSneaking()) {
            if (!world.isClient) {
                cycleDepth(world, player, stack);
            }
            return ActionResult.success(world.isClient);
        }

        if (!world.isClient) {
            BlockPos clicked = context.getBlockPos().toImmutable();
            boolean hasPos1 = hasPos1(stack);
            boolean hasPos2 = hasPos2(stack);

            if (!hasPos1 || hasPos2) {
                // Start fresh Pos 1 selection
                setPos1(stack, clicked);
                clearPos2(stack);
                world.playSound(null, clicked, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 0.85F, 1.15F);
                player.sendMessage(
                        Text.literal("Mining Pos 1 set (" + clicked.getX() + ", " + clicked.getY() + ", " + clicked.getZ() + ")! Right-click 2nd block.")
                                .formatted(Formatting.YELLOW),
                        true
                );
            } else {
                BlockPos pos1 = getPos1(stack);
                if (pos1 == null) return ActionResult.PASS;

                int dx = Math.abs(clicked.getX() - pos1.getX()) + 1;
                int dz = Math.abs(clicked.getZ() - pos1.getZ()) + 1;
                if (dx > MAX_HORIZONTAL_SPAN || dz > MAX_HORIZONTAL_SPAN) {
                    world.playSound(null, clicked, SoundEvents.BLOCK_NOTE_BLOCK_BASS.value(), SoundCategory.PLAYERS, 0.8F, 0.6F);
                    player.sendMessage(
                            Text.literal("Box too large (" + dx + "x" + dz + ")! Max allowed is " + MAX_HORIZONTAL_SPAN + "x" + MAX_HORIZONTAL_SPAN + ".")
                                    .formatted(Formatting.RED),
                            true
                    );
                    return ActionResult.FAIL;
                }

                setPos2(stack, clicked);
                int depth = getDepth(stack);

                // Assign box to nearby owned companions (paused so player can adjust depth or start immediately)
                List<CompanionEntity> companions = findOwnedCompanions(world, player);
                for (CompanionEntity comp : companions) {
                    comp.setMiningBox(pos1, clicked, depth);
                }

                int totalHeight = (Math.max(pos1.getY(), clicked.getY()) - (Math.min(pos1.getY(), clicked.getY()) - (depth - 1))) + 1;
                world.playSound(null, clicked, SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.85F, 1.25F);
                player.sendMessage(
                        Text.literal("Box set: " + dx + "x" + dz + " (Depth: " + depth + ", Height: " + totalHeight + ") | Right-Click Air or [M] to START!")
                                .formatted(Formatting.GOLD),
                        true
                );
            }
        }
        return ActionResult.success(world.isClient);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!world.isClient) {
            if (user.isSneaking()) {
                cycleDepth(world, user, stack);
            } else {
                toggleStartStop(world, user, stack);
            }
        }
        return TypedActionResult.success(stack, world.isClient);
    }

    public static void cycleDepth(World world, PlayerEntity player, @Nullable ItemStack stick) {
        int current = (stick != null && !stick.isEmpty()) ? getDepth(stick) : 1;
        List<CompanionEntity> companions = findOwnedCompanions(world, player);

        if (stick == null || stick.isEmpty()) {
            // Triggered by hotkey [N] when not holding the stick: read from first companion with box
            for (CompanionEntity comp : companions) {
                if (comp.hasMineBox()) {
                    current = comp.getMineBoxDepth();
                    break;
                }
            }
        }

        int next = (current >= MAX_DEPTH) ? 1 : current + 1;
        if (stick != null && !stick.isEmpty()) {
            setDepth(stick, next);
        }

        for (CompanionEntity comp : companions) {
            if (comp.hasMineBox()) {
                comp.setMineBoxDepth(next);
            }
        }

        world.playSound(null, player.getBlockPos(), SoundEvents.UI_BUTTON_CLICK.value(), SoundCategory.PLAYERS, 0.65F, 0.9F + next * 0.05F);
        player.sendMessage(
                Text.literal("Mining Stick Depth: " + next + " / " + MAX_DEPTH + " block(s) down")
                        .formatted(Formatting.YELLOW),
                true
        );
    }

    public static void toggleStartStop(World world, PlayerEntity player, @Nullable ItemStack stick) {
        List<CompanionEntity> companions = findOwnedCompanions(world, player);
        if (companions.isEmpty()) {
            player.sendMessage(Text.literal("No owned Companion found within 96 blocks!").formatted(Formatting.RED), true);
            return;
        }

        // If any companion is currently actively box-mining -> STOP all of them
        boolean anyActive = companions.stream().anyMatch(CompanionEntity::isBoxMiningActive);
        if (anyActive) {
            for (CompanionEntity comp : companions) {
                if (comp.isBoxMiningActive()) {
                    comp.setBoxMiningActive(false);
                    comp.equipAttackWeapon();
                }
            }
            world.playSound(null, player.getBlockPos(), SoundEvents.BLOCK_NOTE_BLOCK_BASS.value(), SoundCategory.PLAYERS, 0.8F, 0.8F);
            player.sendMessage(Text.literal("Box Mining STOPPED! Companion can follow you again.").formatted(Formatting.YELLOW), true);
            return;
        }

        // Otherwise START box mining: sync from stick if stick has both Pos 1 & Pos 2
        boolean stickHasBox = (stick != null && !stick.isEmpty() && hasPos1(stick) && hasPos2(stick));
        int started = 0;
        int displayDepth = 1;

        for (CompanionEntity comp : companions) {
            if (stickHasBox) {
                BlockPos p1 = getPos1(stick);
                BlockPos p2 = getPos2(stick);
                int depth = getDepth(stick);
                if (p1 != null && p2 != null) {
                    comp.setMiningBox(p1, p2, depth);
                    comp.setBoxMiningActive(true);
                    displayDepth = depth;
                    started++;
                }
            } else if (comp.hasMineBox()) {
                comp.setBoxMiningActive(true);
                displayDepth = comp.getMineBoxDepth();
                started++;
            }
        }

        if (started > 0) {
            world.playSound(null, player.getBlockPos(), SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), SoundCategory.PLAYERS, 0.9F, 1.4F);
            player.sendMessage(
                    Text.literal("Box Mining STARTED (Depth: " + displayDepth + ")! NPC will finish box before following.")
                            .formatted(Formatting.GREEN),
                    true
            );
        } else {
            player.sendMessage(
                    Text.literal("Right-click 2 blocks with Mining Stick first to select a box!")
                            .formatted(Formatting.RED),
                    true
            );
        }
    }

    @Nullable
    public static ItemStack findMiningStickInPlayerInventory(PlayerEntity player) {
        if (player.getMainHandStack().getItem() instanceof MiningStickItem) {
            return player.getMainHandStack();
        }
        if (player.getOffHandStack().getItem() instanceof MiningStickItem) {
            return player.getOffHandStack();
        }
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack st = player.getInventory().getStack(i);
            if (st.getItem() instanceof MiningStickItem) {
                return st;
            }
        }
        return null;
    }

    public static List<CompanionEntity> findOwnedCompanions(World world, PlayerEntity owner) {
        Box search = owner.getBoundingBox().expand(96.0);
        return world.getEntitiesByClass(
                CompanionEntity.class,
                search,
                c -> c.isAlive() && c.isOwnedBy(owner)
        );
    }

    // ---- 1.21.1 CUSTOM_DATA NBT HELPERS ----
    private static NbtCompound getNbt(ItemStack stack) {
        return stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT).copyNbt();
    }

    private static void saveNbt(ItemStack stack, NbtCompound nbt) {
        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(nbt));
    }

    public static boolean hasPos1(ItemStack stack) {
        return getNbt(stack).getBoolean(KEY_HAS_POS1);
    }

    public static boolean hasPos2(ItemStack stack) {
        return getNbt(stack).getBoolean(KEY_HAS_POS2);
    }

    @Nullable
    public static BlockPos getPos1(ItemStack stack) {
        NbtCompound nbt = getNbt(stack);
        if (!nbt.getBoolean(KEY_HAS_POS1)) return null;
        return new BlockPos(nbt.getInt(KEY_POS1_X), nbt.getInt(KEY_POS1_Y), nbt.getInt(KEY_POS1_Z));
    }

    @Nullable
    public static BlockPos getPos2(ItemStack stack) {
        NbtCompound nbt = getNbt(stack);
        if (!nbt.getBoolean(KEY_HAS_POS2)) return null;
        return new BlockPos(nbt.getInt(KEY_POS2_X), nbt.getInt(KEY_POS2_Y), nbt.getInt(KEY_POS2_Z));
    }

    public static int getDepth(ItemStack stack) {
        NbtCompound nbt = getNbt(stack);
        int d = nbt.contains(KEY_DEPTH) ? nbt.getInt(KEY_DEPTH) : 1;
        return Math.max(1, Math.min(MAX_DEPTH, d));
    }

    public static void setPos1(ItemStack stack, BlockPos pos) {
        NbtCompound nbt = getNbt(stack);
        nbt.putBoolean(KEY_HAS_POS1, true);
        nbt.putInt(KEY_POS1_X, pos.getX());
        nbt.putInt(KEY_POS1_Y, pos.getY());
        nbt.putInt(KEY_POS1_Z, pos.getZ());
        if (!nbt.contains(KEY_DEPTH)) nbt.putInt(KEY_DEPTH, 1);
        saveNbt(stack, nbt);
    }

    public static void setPos2(ItemStack stack, BlockPos pos) {
        NbtCompound nbt = getNbt(stack);
        nbt.putBoolean(KEY_HAS_POS2, true);
        nbt.putInt(KEY_POS2_X, pos.getX());
        nbt.putInt(KEY_POS2_Y, pos.getY());
        nbt.putInt(KEY_POS2_Z, pos.getZ());
        saveNbt(stack, nbt);
    }

    public static void clearPos2(ItemStack stack) {
        NbtCompound nbt = getNbt(stack);
        nbt.putBoolean(KEY_HAS_POS2, false);
        saveNbt(stack, nbt);
    }

    public static void setDepth(ItemStack stack, int depth) {
        NbtCompound nbt = getNbt(stack);
        nbt.putInt(KEY_DEPTH, Math.max(1, Math.min(MAX_DEPTH, depth)));
        saveNbt(stack, nbt);
    }

    @Override
    public void appendTooltip(ItemStack stack, Item.TooltipContext context, List<Text> tooltip, TooltipType type) {
        int depth = getDepth(stack);
        BlockPos p1 = getPos1(stack);
        BlockPos p2 = getPos2(stack);

        tooltip.add(Text.literal("Depth: " + depth + " / " + MAX_DEPTH + " block(s) down").formatted(Formatting.GOLD));
        if (p1 != null) {
            tooltip.add(Text.literal("Pos 1: " + p1.getX() + ", " + p1.getY() + ", " + p1.getZ()).formatted(Formatting.YELLOW));
        }
        if (p2 != null) {
            tooltip.add(Text.literal("Pos 2: " + p2.getX() + ", " + p2.getY() + ", " + p2.getZ()).formatted(Formatting.YELLOW));
        }
        tooltip.add(Text.literal("Right-Click Block: Set Pos 1 & Pos 2").formatted(Formatting.GRAY));
        tooltip.add(Text.literal("Right-Click Air / [M]: Start / Stop Mining").formatted(Formatting.GREEN));
        tooltip.add(Text.literal("Sneak + Right-Click / [N]: Depth 1-10").formatted(Formatting.AQUA));
    }
}
