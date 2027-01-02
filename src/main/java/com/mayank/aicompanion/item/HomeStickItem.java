package com.mayank.aicompanion.item;

import com.mayank.aicompanion.entity.CompanionEntity;
import com.mayank.aicompanion.network.HomeCommandPayload;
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
import java.util.function.Consumer;

/**
 * V2 Step 3B — Companion Home Stick.
 * - Right-Click Block #1 & #2: Sets Corner 1 & Corner 2 of the 3D Home Box
 * - Right-Click Air: Opens the Home Stick Control Menu (Go Home, Come, Up/Down, Show Box, Clear)
 * - Sneak + Right-Click Air / [U]: Cycle Home Up Height (0..20)
 * - Sneak + Right-Click Block / [J]: Cycle Home Down Depth (0..10)
 * - Hotkey [H]: Quick toggle Go Home / Come from anywhere!
 */
public class HomeStickItem extends Item {
    public static final int DEFAULT_UP = 4;
    public static final int MAX_UP = 20;
    public static final int MAX_DOWN = 10;
    public static final int MAX_HORIZONTAL_SPAN = 64;

    private static final int[] UP_STEPS = {0, 2, 4, 6, 8, 10, 12, 16, 20};
    private static final int[] DOWN_STEPS = {0, 1, 2, 3, 4, 5, 6, 8, 10};

    private static final String KEY_HAS_POS1 = "HomeHasPos1";
    private static final String KEY_POS1_X = "HomePos1X";
    private static final String KEY_POS1_Y = "HomePos1Y";
    private static final String KEY_POS1_Z = "HomePos1Z";

    private static final String KEY_HAS_POS2 = "HomeHasPos2";
    private static final String KEY_POS2_X = "HomePos2X";
    private static final String KEY_POS2_Y = "HomePos2Y";
    private static final String KEY_POS2_Z = "HomePos2Z";

    private static final String KEY_UP = "HomeUp";
    private static final String KEY_DOWN = "HomeDown";

    // Client-side hook registered by AiCompanionClient (keeps server safe from client classes)
    @Nullable
    public static Consumer<ItemStack> clientOpenMenuHandler = null;

    public HomeStickItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        World world = context.getWorld();
        PlayerEntity player = context.getPlayer();
        if (player == null) return ActionResult.PASS;

        ItemStack stack = context.getStack();

        // Sneak + Right-Click Block = Cycle Down Depth (0..10)
        if (player.isSneaking()) {
            if (!world.isClient) {
                cycleDownDepth(world, player, stack);
            }
            return ActionResult.success(world.isClient);
        }

        if (!world.isClient) {
            BlockPos clicked = context.getBlockPos().toImmutable();
            boolean hasPos1 = hasPos1(stack);
            boolean hasPos2 = hasPos2(stack);

            if (!hasPos1 || hasPos2) {
                setPos1(stack, clicked);
                clearPos2(stack);
                world.playSound(null, clicked, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 0.85F, 1.35F);
                player.sendMessage(
                        Text.literal("Home Pos 1 set (" + clicked.getX() + ", " + clicked.getY() + ", " + clicked.getZ() + ")! Right-click 2nd corner.")
                                .formatted(Formatting.AQUA),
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
                            Text.literal("Home Box too large (" + dx + "x" + dz + ")! Max allowed is " + MAX_HORIZONTAL_SPAN + "x" + MAX_HORIZONTAL_SPAN + ".")
                                    .formatted(Formatting.RED),
                            true
                    );
                    return ActionResult.FAIL;
                }

                setPos2(stack, clicked);
                int up = getUpHeight(stack);
                int down = getDownDepth(stack);

                List<CompanionEntity> companions = findOwnedCompanions(world, player);
                for (CompanionEntity comp : companions) {
                    comp.setHomeBox(pos1, clicked, up, down);
                    comp.setShowHomeBox(true);
                }

                int totalHeight = (Math.max(pos1.getY(), clicked.getY()) + up) - (Math.min(pos1.getY(), clicked.getY()) - down) + 1;
                world.playSound(null, clicked, SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.65F, 1.45F);
                player.sendMessage(
                        Text.literal("Home Box saved: " + dx + "x" + dz + " (H:" + totalHeight + ") | Right-Click Air for Go Home / Come menu!")
                                .formatted(Formatting.GREEN),
                        true
                );
            }
        }
        return ActionResult.success(world.isClient);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (user.isSneaking()) {
            // Sneak + Right-Click Air = Cycle Up Height (0..20)
            if (!world.isClient) {
                cycleUpHeight(world, user, stack);
            }
            return TypedActionResult.success(stack, world.isClient);
        }

        // Normal Right-Click Air = Open Home Stick Menu (Go Home / Come / Up / Down) on client
        if (world.isClient && clientOpenMenuHandler != null) {
            clientOpenMenuHandler.accept(stack);
        }
        return TypedActionResult.success(stack, world.isClient);
    }

    // ---- V2 STEP 3B: SERVER-SIDE HOME COMMAND HANDLER ----
    public static void handleHomeCommand(World world, PlayerEntity player, @Nullable ItemStack stick, int commandId, int value) {
        switch (commandId) {
            case HomeCommandPayload.CMD_GO_HOME -> sendCompanionsHome(world, player, stick);
            case HomeCommandPayload.CMD_COME -> callCompanionsFromHome(world, player);
            case HomeCommandPayload.CMD_TOGGLE_HOME -> {
                List<CompanionEntity> companions = findOwnedCompanions(world, player);
                boolean anyAtHome = companions.stream().anyMatch(CompanionEntity::isAtHomeMode);
                if (anyAtHome) {
                    callCompanionsFromHome(world, player);
                } else {
                    sendCompanionsHome(world, player, stick);
                }
            }
            case HomeCommandPayload.CMD_UP_DELTA -> adjustUpHeight(world, player, stick, value);
            case HomeCommandPayload.CMD_DOWN_DELTA -> adjustDownDepth(world, player, stick, value);
            case HomeCommandPayload.CMD_TOGGLE_SHOW_BOX -> {
                List<CompanionEntity> companions = findOwnedCompanions(world, player);
                if (companions.isEmpty()) {
                    player.sendMessage(Text.literal("No owned Companion found within 128 blocks.").formatted(Formatting.RED), true);
                    return;
                }
                boolean next = !companions.get(0).isShowHomeBox();
                for (CompanionEntity c : companions) {
                    c.setShowHomeBox(next);
                }
                player.sendMessage(Text.literal("Home Box Wireframe: " + (next ? "VISIBLE" : "HIDDEN")).formatted(Formatting.AQUA), true);
            }
            case HomeCommandPayload.CMD_TOGGLE_NIGHT_SLEEP -> {
                List<CompanionEntity> companions = findOwnedCompanions(world, player);
                if (companions.isEmpty()) {
                    player.sendMessage(Text.literal("No owned Companion found within 128 blocks.").formatted(Formatting.RED), true);
                    return;
                }
                boolean next = !companions.get(0).isHomeNightSleep();
                for (CompanionEntity c : companions) {
                    c.setHomeNightSleep(next);
                }
                world.playSound(null, player.getBlockPos(), SoundEvents.UI_BUTTON_CLICK.value(), SoundCategory.PLAYERS, 0.65F, next ? 1.2F : 0.85F);
                player.sendMessage(
                        Text.literal("Home Night Sleep: " + (next ? "ON (Sleeps in Home Bed at night)" : "OFF"))
                                .formatted(next ? Formatting.AQUA : Formatting.YELLOW),
                        true
                );
            }
            case HomeCommandPayload.CMD_CLEAR_HOME -> {
                if (stick != null && !stick.isEmpty()) {
                    clearPos1AndPos2(stick);
                }
                List<CompanionEntity> companions = findOwnedCompanions(world, player);
                for (CompanionEntity c : companions) {
                    c.clearHomeBox();
                }
                world.playSound(null, player.getBlockPos(), SoundEvents.BLOCK_NOTE_BLOCK_BASS.value(), SoundCategory.PLAYERS, 0.75F, 0.75F);
                player.sendMessage(Text.literal("Home Box cleared!").formatted(Formatting.YELLOW), true);
            }
            default -> {}
        }
    }

    public static void sendCompanionsHome(World world, PlayerEntity player, @Nullable ItemStack stick) {
        List<CompanionEntity> companions = findOwnedCompanions(world, player);
        if (companions.isEmpty()) {
            player.sendMessage(Text.literal("No owned Companion found within 128 blocks!").formatted(Formatting.RED), true);
            return;
        }

        boolean stickHasBox = (stick != null && !stick.isEmpty() && hasPos1(stick) && hasPos2(stick));
        int sent = 0;

        for (CompanionEntity comp : companions) {
            if (stickHasBox) {
                BlockPos p1 = getPos1(stick);
                BlockPos p2 = getPos2(stick);
                if (p1 != null && p2 != null) {
                    comp.setHomeBox(p1, p2, getUpHeight(stick), getDownDepth(stick));
                }
            }
            if (comp.hasHomeBox()) {
                comp.sendToHome();
                sent++;
            }
        }

        if (sent > 0) {
            world.playSound(null, player.getBlockPos(), SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(), SoundCategory.PLAYERS, 0.9F, 1.25F);
            player.sendMessage(
                    Text.literal("Go Home: " + sent + " companion(s) heading Home to roam!")
                            .formatted(Formatting.AQUA),
                    true
            );
        } else {
            player.sendMessage(
                    Text.literal("Set a Home Box first (Right-Click 2 corner blocks with Home Stick)!")
                            .formatted(Formatting.RED),
                    true
            );
        }
    }

    public static void callCompanionsFromHome(World world, PlayerEntity player) {
        List<CompanionEntity> companions = findOwnedCompanions(world, player);
        if (companions.isEmpty()) {
            player.sendMessage(Text.literal("No owned Companion found within 128 blocks!").formatted(Formatting.RED), true);
            return;
        }

        for (CompanionEntity comp : companions) {
            comp.callFromHome(player);
        }

        world.playSound(null, player.getBlockPos(), SoundEvents.BLOCK_NOTE_BLOCK_FLUTE.value(), SoundCategory.PLAYERS, 0.95F, 1.45F);
        player.sendMessage(
                Text.literal("Come: " + companions.size() + " companion(s) returning to follow you!")
                        .formatted(Formatting.GREEN),
                true
        );
    }

    public static void adjustUpHeight(World world, PlayerEntity player, @Nullable ItemStack stick, int delta) {
        List<CompanionEntity> companions = findOwnedCompanions(world, player);
        int current = (stick != null && !stick.isEmpty()) ? getUpHeight(stick) : DEFAULT_UP;
        if (stick == null || stick.isEmpty()) {
            for (CompanionEntity c : companions) {
                if (c.hasHomeBox()) {
                    current = c.getHomeBoxUp();
                    break;
                }
            }
        }
        int next = Math.max(0, Math.min(MAX_UP, current + delta));
        if (stick != null && !stick.isEmpty()) {
            setUpHeight(stick, next);
        }
        for (CompanionEntity c : companions) {
            if (c.hasHomeBox()) {
                c.setHomeBoxUp(next);
            }
        }
        world.playSound(null, player.getBlockPos(), SoundEvents.UI_BUTTON_CLICK.value(), SoundCategory.PLAYERS, 0.6F, 1.0F + next * 0.025F);
        player.sendMessage(Text.literal("Home Box Up Height: +" + next + " / " + MAX_UP).formatted(Formatting.AQUA), true);
    }

    public static void adjustDownDepth(World world, PlayerEntity player, @Nullable ItemStack stick, int delta) {
        List<CompanionEntity> companions = findOwnedCompanions(world, player);
        int current = (stick != null && !stick.isEmpty()) ? getDownDepth(stick) : 0;
        if (stick == null || stick.isEmpty()) {
            for (CompanionEntity c : companions) {
                if (c.hasHomeBox()) {
                    current = c.getHomeBoxDown();
                    break;
                }
            }
        }
        int next = Math.max(0, Math.min(MAX_DOWN, current + delta));
        if (stick != null && !stick.isEmpty()) {
            setDownDepth(stick, next);
        }
        for (CompanionEntity c : companions) {
            if (c.hasHomeBox()) {
                c.setHomeBoxDown(next);
            }
        }
        world.playSound(null, player.getBlockPos(), SoundEvents.UI_BUTTON_CLICK.value(), SoundCategory.PLAYERS, 0.6F, 0.85F + next * 0.04F);
        player.sendMessage(Text.literal("Home Box Down Depth: -" + next + " / " + MAX_DOWN).formatted(Formatting.GREEN), true);
    }

    public static void cycleUpHeight(World world, PlayerEntity player, @Nullable ItemStack stick) {
        int current = (stick != null && !stick.isEmpty()) ? getUpHeight(stick) : DEFAULT_UP;
        List<CompanionEntity> companions = findOwnedCompanions(world, player);

        if (stick == null || stick.isEmpty()) {
            for (CompanionEntity comp : companions) {
                if (comp.hasHomeBox()) {
                    current = comp.getHomeBoxUp();
                    break;
                }
            }
        }

        int next = nextStep(UP_STEPS, current);
        if (stick != null && !stick.isEmpty()) {
            setUpHeight(stick, next);
        }
        for (CompanionEntity comp : companions) {
            if (comp.hasHomeBox()) {
                comp.setHomeBoxUp(next);
            }
        }

        world.playSound(null, player.getBlockPos(), SoundEvents.UI_BUTTON_CLICK.value(), SoundCategory.PLAYERS, 0.65F, 1.0F + next * 0.025F);
        player.sendMessage(
                Text.literal("Home Box Up Height: +" + next + " / " + MAX_UP + " block(s) upward")
                        .formatted(Formatting.AQUA),
                true
        );
    }

    public static void cycleDownDepth(World world, PlayerEntity player, @Nullable ItemStack stick) {
        int current = (stick != null && !stick.isEmpty()) ? getDownDepth(stick) : 0;
        List<CompanionEntity> companions = findOwnedCompanions(world, player);

        if (stick == null || stick.isEmpty()) {
            for (CompanionEntity comp : companions) {
                if (comp.hasHomeBox()) {
                    current = comp.getHomeBoxDown();
                    break;
                }
            }
        }

        int next = nextStep(DOWN_STEPS, current);
        if (stick != null && !stick.isEmpty()) {
            setDownDepth(stick, next);
        }
        for (CompanionEntity comp : companions) {
            if (comp.hasHomeBox()) {
                comp.setHomeBoxDown(next);
            }
        }

        world.playSound(null, player.getBlockPos(), SoundEvents.UI_BUTTON_CLICK.value(), SoundCategory.PLAYERS, 0.65F, 0.85F + next * 0.04F);
        player.sendMessage(
                Text.literal("Home Box Down Depth: -" + next + " / " + MAX_DOWN + " block(s) downward")
                        .formatted(Formatting.GREEN),
                true
        );
    }

    private static int nextStep(int[] steps, int current) {
        for (int s : steps) {
            if (s > current) return s;
        }
        return steps[0];
    }

    @Nullable
    public static ItemStack findHomeStickInPlayerInventory(PlayerEntity player) {
        if (player.getMainHandStack().getItem() instanceof HomeStickItem) {
            return player.getMainHandStack();
        }
        if (player.getOffHandStack().getItem() instanceof HomeStickItem) {
            return player.getOffHandStack();
        }
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack st = player.getInventory().getStack(i);
            if (st.getItem() instanceof HomeStickItem) {
                return st;
            }
        }
        return null;
    }

    public static List<CompanionEntity> findOwnedCompanions(World world, PlayerEntity owner) {
        Box search = owner.getBoundingBox().expand(128.0);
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

    public static int getUpHeight(ItemStack stack) {
        NbtCompound nbt = getNbt(stack);
        int u = nbt.contains(KEY_UP) ? nbt.getInt(KEY_UP) : DEFAULT_UP;
        return Math.max(0, Math.min(MAX_UP, u));
    }

    public static int getDownDepth(ItemStack stack) {
        NbtCompound nbt = getNbt(stack);
        int d = nbt.contains(KEY_DOWN) ? nbt.getInt(KEY_DOWN) : 0;
        return Math.max(0, Math.min(MAX_DOWN, d));
    }

    public static void setPos1(ItemStack stack, BlockPos pos) {
        NbtCompound nbt = getNbt(stack);
        nbt.putBoolean(KEY_HAS_POS1, true);
        nbt.putInt(KEY_POS1_X, pos.getX());
        nbt.putInt(KEY_POS1_Y, pos.getY());
        nbt.putInt(KEY_POS1_Z, pos.getZ());
        if (!nbt.contains(KEY_UP)) nbt.putInt(KEY_UP, DEFAULT_UP);
        if (!nbt.contains(KEY_DOWN)) nbt.putInt(KEY_DOWN, 0);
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

    public static void clearPos1AndPos2(ItemStack stack) {
        NbtCompound nbt = getNbt(stack);
        nbt.putBoolean(KEY_HAS_POS1, false);
        nbt.putBoolean(KEY_HAS_POS2, false);
        saveNbt(stack, nbt);
    }

    public static void setUpHeight(ItemStack stack, int up) {
        NbtCompound nbt = getNbt(stack);
        nbt.putInt(KEY_UP, Math.max(0, Math.min(MAX_UP, up)));
        saveNbt(stack, nbt);
    }

    public static void setDownDepth(ItemStack stack, int down) {
        NbtCompound nbt = getNbt(stack);
        nbt.putInt(KEY_DOWN, Math.max(0, Math.min(MAX_DOWN, down)));
        saveNbt(stack, nbt);
    }

    @Override
    public void appendTooltip(ItemStack stack, Item.TooltipContext context, List<Text> tooltip, TooltipType type) {
        int up = getUpHeight(stack);
        int down = getDownDepth(stack);
        BlockPos p1 = getPos1(stack);
        BlockPos p2 = getPos2(stack);

        tooltip.add(Text.literal("Up: +" + up + " | Down: -" + down + " blocks").formatted(Formatting.AQUA));
        if (p1 != null) {
            tooltip.add(Text.literal("Corner 1: " + p1.getX() + ", " + p1.getY() + ", " + p1.getZ()).formatted(Formatting.GREEN));
        }
        if (p2 != null) {
            tooltip.add(Text.literal("Corner 2: " + p2.getX() + ", " + p2.getY() + ", " + p2.getZ()).formatted(Formatting.GREEN));
        }
        tooltip.add(Text.literal("Right-Click Block: Set Corner 1 & 2").formatted(Formatting.GRAY));
        tooltip.add(Text.literal("Right-Click Air: Open Go Home / Come Menu").formatted(Formatting.GREEN));
        tooltip.add(Text.literal("Sneak + Right-Click Air / [U]: Up Height").formatted(Formatting.AQUA));
        tooltip.add(Text.literal("Sneak + Right-Click Block / [J]: Down Depth").formatted(Formatting.YELLOW));
        tooltip.add(Text.literal("Hotkey [H]: Quick Go Home / Come").formatted(Formatting.GOLD));
    }
}
