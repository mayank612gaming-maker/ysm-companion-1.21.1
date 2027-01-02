package com.mayank.aicompanion.entity;

import com.mayank.aicompanion.entity.ai.CompanionBlockMineGoal;
import com.mayank.aicompanion.entity.ai.CompanionBoxMineGoal;
import com.mayank.aicompanion.entity.ai.CompanionCombatGoal;
import com.mayank.aicompanion.ai.AiBrainManager;
import com.mayank.aicompanion.ai.AiConfig;
import com.mayank.aicompanion.entity.ai.CompanionFollowGoal;
import com.mayank.aicompanion.entity.ai.CompanionGiveItemGoal;
import com.mayank.aicompanion.entity.ai.CompanionGuardGoal;
import com.mayank.aicompanion.entity.ai.CompanionHomeGoal;
import com.mayank.aicompanion.entity.ai.CompanionMirrorMineGoal;
import com.mayank.aicompanion.entity.ai.CompanionRetreatHealGoal;
import com.mayank.aicompanion.entity.ai.CompanionSleepAtHomeGoal;
import com.mayank.aicompanion.item.HomeStickItem;
import com.mayank.aicompanion.item.MiningStickItem;
import com.mayank.aicompanion.network.UpdateInstructionPayload;
import com.mayank.aicompanion.screen.CompanionScreenHandler;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.block.BedBlock;
import net.minecraft.block.Block;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.control.JumpControl;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventories;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.AxeItem;
import net.minecraft.item.HoeItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.PickaxeItem;
import net.minecraft.item.ShearsItem;
import net.minecraft.item.ShovelItem;
import net.minecraft.item.SwordItem;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class CompanionEntity extends PathAwareEntity implements ExtendedScreenHandlerFactory<Integer> {

    public static final int INV_SIZE = 42;
    public static final int SLOT_MAIN_START = 0;
    public static final int SLOT_MAIN_END = 35;
    public static final int SLOT_FEET = 36;
    public static final int SLOT_LEGS = 37;
    public static final int SLOT_CHEST = 38;
    public static final int SLOT_HEAD = 39;
    public static final int SLOT_OFFHAND = 40;
    public static final int SLOT_ATTACK = 41;

    private static final TrackedData<Optional<UUID>> OWNER_UUID =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.OPTIONAL_UUID);
    private static final TrackedData<Integer> MOVE_MODE =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> ATTACK_MY_TARGET =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Boolean> MIRROR_MINING =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Boolean> SNEAK_SYNC =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Boolean> STRICT_JUMP_SYNC =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Boolean> AUTO_CLIMB =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Boolean> AUTO_LOOT =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Boolean> AUTO_HEAL_RETREAT =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Boolean> SAFE_TELEPORT =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Boolean> HIDE_ARMOR =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Boolean> YSM_MIRROR_OWNER =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Boolean> SHIELD_BLOCKING =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Boolean> EATING_NOW =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Boolean> RETREATING =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

    // V2 Step 1: Block Mining Mode tracked state
    private static final TrackedData<Integer> MINE_TARGET =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> MINE_RADIUS =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.INTEGER);

    // V2 Step 2: Mining Stick 3D Box tracked state (synced to client for 3D yellow box rendering!)
    private static final TrackedData<Boolean> HAS_MINE_BOX =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<BlockPos> MINE_BOX_MIN =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BLOCK_POS);
    private static final TrackedData<BlockPos> MINE_BOX_MAX =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BLOCK_POS);
    private static final TrackedData<Integer> MINE_BOX_DEPTH =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> BOX_MINING_ACTIVE =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

    // V2 Step 3A: Home Stick 3D Home Box tracked state
    private static final TrackedData<Boolean> HAS_HOME_BOX =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<BlockPos> HOME_BOX_MIN =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BLOCK_POS);
    private static final TrackedData<BlockPos> HOME_BOX_MAX =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BLOCK_POS);
    private static final TrackedData<Integer> HOME_BOX_UP =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> HOME_BOX_DOWN =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> SHOW_HOME_BOX =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Boolean> AT_HOME_MODE =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    // V2 Step 3C: Night Sleep at Home tracked state
    private static final TrackedData<Boolean> HOME_NIGHT_SLEEP =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Boolean> HEADING_TO_BED =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Boolean> MINING_NOW =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    // V2 Step 4: Per-NPC YSM Model & Texture tracked state
    private static final TrackedData<Boolean> USE_CUSTOM_MODEL =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<String> CUSTOM_MODEL_ID =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.STRING);
    private static final TrackedData<String> CUSTOM_TEXTURE_ID =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.STRING);
    // V3.2.0: Per-NPC Height / Size (1.0 to 3.0 blocks, default 1.8 blocks)
    public static final float MIN_NPC_HEIGHT = 1.0F;
    public static final float MAX_NPC_HEIGHT = 3.0F;
    public static final float DEFAULT_NPC_HEIGHT = 1.8F;
    private static final TrackedData<Float> NPC_HEIGHT =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.FLOAT);
    public static final String DEFAULT_COMPANION_NAME = "Mariya";
    private static final TrackedData<String> COMPANION_NAME =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.STRING);
    private static final TrackedData<Boolean> GUARD_MODE =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

    private final SimpleInventory companionInventory = new SimpleInventory(INV_SIZE);
    private boolean syncingInventory = false;
    private int activeMainHandSlot = SLOT_ATTACK;

    private boolean allowSyncedJump = false;
    private int shieldRaiseTicks = 0;
    private int shieldCooldownTicks = 0;
    private int miningSwingTicks = 0;
    private int crouchGreetTicks = 0;
    private boolean manualSneak = false;
    private boolean immediateEatRequested = false;
    @Nullable
    private String pendingGiveItemKeyword = null;
    private long lastAmbientChatTime = -2000L;
    private boolean notifiedNightfall = false;
    private int playerInteractionLookTicks = 0;

    // Mirror mining state
    @Nullable
    private Block pendingMineBlock = null;
    @Nullable
    private BlockPos pendingMineOrigin = null;
    private ToolCategory pendingMineToolCategory = ToolCategory.NONE;
    private int pendingMineQuota = 0;

    public enum ToolCategory {
        NONE, PICKAXE, AXE, SHOVEL, HOE, SHEARS
    }

    public CompanionEntity(EntityType<? extends PathAwareEntity> entityType, World world) {
        super(entityType, world);
        this.jumpControl = new CompanionJumpControl(this);
        this.setPersistent();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            this.setEquipmentDropChance(slot, 0.0F);
        }
        this.companionInventory.addListener(inv -> {
            if (!this.getWorld().isClient && !this.syncingInventory) {
                syncEquipmentFromInventory();
            }
        });
        this.setCustomName(Text.literal(DEFAULT_COMPANION_NAME));
        this.setCustomNameVisible(true);
    }

    public static DefaultAttributeContainer.Builder createCompanionAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 40.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.34)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 2.0)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 36.0)
                .add(EntityAttributes.GENERIC_ARMOR, 0.0)
                .add(EntityAttributes.GENERIC_ARMOR_TOUGHNESS, 0.0);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(OWNER_UUID, Optional.empty());
        builder.add(MOVE_MODE, CompanionMoveMode.FOLLOW.getId());
        builder.add(ATTACK_MY_TARGET, true);
        builder.add(MIRROR_MINING, true);
        builder.add(SNEAK_SYNC, false);
        builder.add(STRICT_JUMP_SYNC, false);
        builder.add(AUTO_CLIMB, false);
        builder.add(AUTO_LOOT, true);
        builder.add(AUTO_HEAL_RETREAT, true);
        builder.add(SAFE_TELEPORT, true);
        builder.add(HIDE_ARMOR, true);
        builder.add(YSM_MIRROR_OWNER, false);
        builder.add(SHIELD_BLOCKING, false);
        builder.add(EATING_NOW, false);
        builder.add(RETREATING, false);
        builder.add(MINE_TARGET, CompanionMineTarget.NONE.getId());
        builder.add(MINE_RADIUS, 16);
        builder.add(HAS_MINE_BOX, false);
        builder.add(MINE_BOX_MIN, BlockPos.ORIGIN);
        builder.add(MINE_BOX_MAX, BlockPos.ORIGIN);
        builder.add(MINE_BOX_DEPTH, 1);
        builder.add(BOX_MINING_ACTIVE, false);
        builder.add(HAS_HOME_BOX, false);
        builder.add(HOME_BOX_MIN, BlockPos.ORIGIN);
        builder.add(HOME_BOX_MAX, BlockPos.ORIGIN);
        builder.add(HOME_BOX_UP, HomeStickItem.DEFAULT_UP);
        builder.add(HOME_BOX_DOWN, 0);
        builder.add(SHOW_HOME_BOX, true);
        builder.add(AT_HOME_MODE, false);
        builder.add(HOME_NIGHT_SLEEP, true);
        builder.add(HEADING_TO_BED, false);
        builder.add(MINING_NOW, false);
        builder.add(USE_CUSTOM_MODEL, true);
        builder.add(CUSTOM_MODEL_ID, "ysm_default");
        builder.add(CUSTOM_TEXTURE_ID, "default");
        builder.add(NPC_HEIGHT, DEFAULT_NPC_HEIGHT);
        builder.add(COMPANION_NAME, DEFAULT_COMPANION_NAME);
        builder.add(GUARD_MODE, false);
    }

    @Override
    protected void initGoals() {
        this.goalSelector.add(0, new SwimGoal(this));
        this.goalSelector.add(1, new CompanionRetreatHealGoal(this));
        this.goalSelector.add(2, new CompanionCombatGoal(this));
        this.goalSelector.add(2, new CompanionGiveItemGoal(this));
        this.goalSelector.add(3, new CompanionGuardGoal(this));
        this.goalSelector.add(3, new CompanionBoxMineGoal(this));
        this.goalSelector.add(4, new CompanionSleepAtHomeGoal(this));
        this.goalSelector.add(5, new CompanionHomeGoal(this));
        this.goalSelector.add(6, new CompanionMirrorMineGoal(this));
        this.goalSelector.add(7, new CompanionBlockMineGoal(this));
        this.goalSelector.add(8, new CompanionFollowGoal(this, 1.10, 3.6F, 2.5F, 28.0F));
        this.goalSelector.add(9, new WanderAroundFarGoal(this, 0.85) {
            @Override
            public boolean canStart() {
                return CompanionEntity.this.getMoveMode() == CompanionMoveMode.ROAM
                        && !CompanionEntity.this.isRetreating()
                        && !CompanionEntity.this.isAtHomeMode()
                        && !CompanionEntity.this.isBoxMiningActive()
                        && !CompanionEntity.this.hasBlockMineTarget()
                        && super.canStart();
            }
        });
        this.goalSelector.add(10, new LookAtEntityGoal(this, PlayerEntity.class, 10.0F));
        this.goalSelector.add(11, new LookAroundGoal(this));
    }

    @Override
    public float getStepHeight() {
        // Allow stepping smoothly up 1-block ledges while actively excavating a mining box pit
        return (this.isAutoClimb() || this.isBoxMiningActive() || this.isAtHomeMode()) ? 1.0F : 0.6F;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.getWorld().isClient) {
            // CRITICAL FIX: MobEntity only calls tickHandSwing() inside server-only tickNewAi(),
            // so we MUST tick hand swing on the client to prevent mining/attack animations getting stuck!
            this.tickHandSwing();
        } else {
            if (miningSwingTicks > 0) {
                miningSwingTicks--;
                if (miningSwingTicks == 0) {
                    setMiningNow(false);
                }
            }
            syncConsumedHandsBackToInventory();

            if (shieldCooldownTicks > 0) {
                shieldCooldownTicks--;
            }
            if (shieldRaiseTicks > 0) {
                shieldRaiseTicks--;
                if (shieldRaiseTicks == 0 && !this.isRetreating()) {
                    setShieldBlocking(false);
                }
            }

            PlayerEntity owner = getOwnerPlayer();

            // V2 Step 3C: Sleep safety watchdog — wake up cleanly if morning, bed broken, or left Home mode
            if (this.isSleeping()) {
                BlockPos sleepPos = this.getSleepingPosition().orElse(null);
                boolean bedValid = sleepPos != null && this.getWorld().getBlockState(sleepPos).getBlock() instanceof BedBlock;
                if (!bedValid || !isAtHomeMode() || !isHomeNightSleep() || !isNightSleepTime()
                        || isRetreating() || getTarget() != null) {
                    this.wakeUp();
                }
            }

            // Player-like Crouch-Spam Greeting & Sneak control (never override EntityPose.SLEEPING!)
            if (!this.isSleeping()) {
                if (crouchGreetTicks > 0) {
                    crouchGreetTicks--;
                    boolean bob = (crouchGreetTicks >= 11 && crouchGreetTicks <= 15)
                            || (crouchGreetTicks >= 3 && crouchGreetTicks <= 7);
                    this.setSneaking(bob);
                    this.setPose(bob ? EntityPose.CROUCHING : EntityPose.STANDING);
                } else if (manualSneak) {
                    this.setSneaking(true);
                    this.setPose(EntityPose.CROUCHING);
                } else if (owner != null && isSneakSync() && !isBoxMiningActive() && !isAtHomeMode() && this.squaredDistanceTo(owner) <= 32.0 * 32.0) {
                    boolean sneaking = owner.isSneaking();
                    this.setSneaking(sneaking);
                    this.setPose(sneaking ? EntityPose.CROUCHING : EntityPose.STANDING);
                } else if (this.isSneaking()) {
                    this.setSneaking(false);
                    this.setPose(EntityPose.STANDING);
                }
            }

            if (playerInteractionLookTicks > 0 && owner != null) {
                playerInteractionLookTicks--;
                this.getLookControl().lookAt(owner, 25.0F, 25.0F);
            }

            // Gentle player-like nightfall ambient comment (once per night)
            if (this.age % 60 == 0 && owner != null && this.squaredDistanceTo(owner) <= 24.0 * 24.0) {
                boolean nightNow = isNightSleepTime();
                if (nightNow && !notifiedNightfall) {
                    notifiedNightfall = true;
                    tryAmbientReaction("Raat ho rahi hai! Mobs aane wale hain, guard karun ya ghar chalein?");
                } else if (!nightNow) {
                    notifiedNightfall = false;
                }
            }

            // Defend owner if owner was recently attacked
            if (owner != null && isAttackMyTarget() && !isRetreating() && this.getTarget() == null) {
                LivingEntity attacker = owner.getAttacker();
                if (attacker != null && attacker.isAlive()
                        && !(attacker instanceof CompanionEntity c && c.isOwnedBy(owner))
                        && this.squaredDistanceTo(attacker) <= 24.0 * 24.0) {
                    this.setTarget(attacker);
                }
            }

            // Stay mode freezes navigation unless retreating, fighting, or actively mining
            if (getMoveMode() == CompanionMoveMode.STAY
                    && !isRetreating()
                    && getTarget() == null
                    && !isAtHomeMode()
                    && !isBoxMiningActive()
                    && !hasPendingMine()
                    && !hasBlockMineTarget()) {
                this.getNavigation().stop();
            }

            // Natural Player-Like Auto-Jump over 1-block hills/ledges (when Jump Sync is OFF)
            if (!isStrictJumpSync() && !isAutoClimb() && !this.isSleeping()
                    && this.isOnGround() && this.horizontalCollision
                    && this.getNavigation().isFollowingPath()) {
                this.getJumpControl().setActive();
            }

            // Auto-Loot Collector
            if (isAutoLoot() && this.age % 5 == 0) {
                collectNearbyLoot();
            }
        }
    }

    private void syncConsumedHandsBackToInventory() {
        ItemStack entityOff = this.getOffHandStack();
        ItemStack invOff = this.companionInventory.getStack(SLOT_OFFHAND);
        if (!ItemStack.areEqual(entityOff, invOff)) {
            this.syncingInventory = true;
            this.companionInventory.setStack(SLOT_OFFHAND, entityOff.copy());
            this.syncingInventory = false;
        }
        ItemStack entityMain = this.getMainHandStack();
        ItemStack invMain = this.companionInventory.getStack(this.activeMainHandSlot);
        if (!ItemStack.areEqual(entityMain, invMain)) {
            this.syncingInventory = true;
            this.companionInventory.setStack(this.activeMainHandSlot, entityMain.copy());
            this.syncingInventory = false;
        }
    }

    public void syncEquipmentFromInventory() {
        this.syncingInventory = true;
        super.equipStack(EquipmentSlot.FEET, this.companionInventory.getStack(SLOT_FEET).copy());
        super.equipStack(EquipmentSlot.LEGS, this.companionInventory.getStack(SLOT_LEGS).copy());
        super.equipStack(EquipmentSlot.CHEST, this.companionInventory.getStack(SLOT_CHEST).copy());
        super.equipStack(EquipmentSlot.HEAD, this.companionInventory.getStack(SLOT_HEAD).copy());
        super.equipStack(EquipmentSlot.OFFHAND, this.companionInventory.getStack(SLOT_OFFHAND).copy());
        super.equipStack(EquipmentSlot.MAINHAND, this.companionInventory.getStack(this.activeMainHandSlot).copy());
        this.syncingInventory = false;
    }

    public void selectMainHandSlot(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= INV_SIZE) return;
        this.activeMainHandSlot = slotIndex;
        syncEquipmentFromInventory();
    }

    public void equipAttackWeapon() {
        ItemStack attackStack = this.companionInventory.getStack(SLOT_ATTACK);
        if (!attackStack.isEmpty() && isItemSafeDurability(attackStack)) {
            selectMainHandSlot(SLOT_ATTACK);
            return;
        }
        int bestSlot = SLOT_ATTACK;
        int bestScore = 0;
        for (int i = SLOT_MAIN_START; i <= SLOT_MAIN_END; i++) {
            ItemStack st = this.companionInventory.getStack(i);
            if (!st.isEmpty() && isItemSafeDurability(st)) {
                int score = (st.getItem() instanceof SwordItem) ? 20 : (st.getItem() instanceof AxeItem ? 15 : 0);
                if (score > bestScore) {
                    bestScore = score;
                    bestSlot = i;
                }
            }
        }
        selectMainHandSlot(bestSlot);
    }

    /**
     * Smart Auto-Tool Switcher: equips fastest suitable tool in right hand for any block.
     */
    public int equipBestToolForBlock(BlockState state) {
        int bestSlot = -1;
        float bestScore = 1.0F;
        int emptySlot = -1;

        for (int i = SLOT_MAIN_START; i <= SLOT_MAIN_END; i++) {
            ItemStack stack = this.companionInventory.getStack(i);
            if (stack.isEmpty()) {
                if (emptySlot == -1) emptySlot = i;
                continue;
            }
            if (!isItemSafeDurability(stack)) continue;
            float score = computeToolScore(stack, state);
            if (score > bestScore) {
                bestScore = score;
                bestSlot = i;
            }
        }

        ItemStack attackStack = this.companionInventory.getStack(SLOT_ATTACK);
        if (!attackStack.isEmpty() && isItemSafeDurability(attackStack)) {
            float score = computeToolScore(attackStack, state);
            if (score > bestScore) {
                bestScore = score;
                bestSlot = SLOT_ATTACK;
            }
        }

        if (bestSlot != -1) {
            selectMainHandSlot(bestSlot);
            return bestSlot;
        }
        if (emptySlot != -1) {
            selectMainHandSlot(emptySlot);
            return emptySlot;
        }
        return this.activeMainHandSlot;
    }

    public static float computeToolScore(ItemStack stack, BlockState state) {
        if (stack.isEmpty()) return 1.0F;
        float speed = stack.getMiningSpeedMultiplier(state);
        boolean suitable = stack.isSuitableFor(state);

        if (stack.getItem() instanceof SwordItem && !suitable && speed <= 1.5F) {
            return 0.5F;
        }

        if (speed > 1.0F) {
            int eff = getEfficiencyLevel(stack);
            if (eff > 0) {
                speed += (eff * eff + 1);
            }
        }
        if (suitable) {
            speed += 25.0F;
        }
        return speed;
    }

    public static int getEfficiencyLevel(ItemStack stack) {
        ItemEnchantmentsComponent enchants = stack.getEnchantments();
        for (RegistryEntry<Enchantment> entry : enchants.getEnchantments()) {
            if (entry.matchesKey(Enchantments.EFFICIENCY)) {
                return enchants.getLevel(entry);
            }
        }
        return 0;
    }

    public boolean breakBlockWithEquippedTool(BlockPos pos) {
        World world = this.getWorld();
        BlockState state = world.getBlockState(pos);
        if (state.isAir() || state.getHardness(world, pos) < 0) {
            return false;
        }

        ItemStack tool = this.getMainHandStack();
        boolean canHarvest = !state.isToolRequired() || tool.isSuitableFor(state);

        world.syncWorldEvent(2001, pos, Block.getRawIdFromState(state));

        if (canHarvest) {
            Block.dropStacks(state, world, pos, world.getBlockEntity(pos), this, tool);
        }
        world.removeBlock(pos, false);
        if (state.isOf(Blocks.DIAMOND_ORE) || state.isOf(Blocks.DEEPSLATE_DIAMOND_ORE)) {
            tryAmbientReaction("Oye Diamond mil gaya!! Mast luck hai aaj!");
        }

        if (!tool.isEmpty() && tool.isDamageable() && isItemSafeDurability(tool)) {
            tool.damage(1, this, EquipmentSlot.MAINHAND);
            this.syncingInventory = true;
            this.companionInventory.setStack(this.activeMainHandSlot, tool.copy());
            this.syncingInventory = false;
            syncEquipmentFromInventory();
        }
        return true;
    }

    public static boolean isItemSafeDurability(ItemStack stack) {
        if (stack.isEmpty() || !stack.isDamageable()) return true;
        return (stack.getMaxDamage() - stack.getDamage()) > 2;
    }

    // ---- SHIELD BLOCKING, DAMAGE & SELF-DEFENSE ----
    @Override
    public boolean damage(DamageSource source, float amount) {
        if (!this.getWorld().isClient && amount > 0.0F) {
            if (source.getAttacker() instanceof PlayerEntity attacker && this.isOwnedBy(attacker)) {
                return false;
            }

            if (source.getAttacker() instanceof LivingEntity attacker && attacker.isAlive()
                    && isAttackMyTarget() && !isRetreating()) {
                PlayerEntity owner = getOwnerPlayer();
                if (!(attacker instanceof CompanionEntity other && owner != null && other.isOwnedBy(owner))) {
                    this.setTarget(attacker);
                }
            }

            ItemStack offhand = this.getOffHandStack();
            if (offhand.isOf(Items.SHIELD) && shieldCooldownTicks <= 0 && !source.isIn(DamageTypeTags.BYPASSES_SHIELD)) {
                setShieldBlocking(true);
                shieldRaiseTicks = 22;
                this.getWorld().playSound(null, this.getBlockPos(), SoundEvents.ITEM_SHIELD_BLOCK, this.getSoundCategory(), 1.0F, 0.9F + this.random.nextFloat() * 0.2F);

                int shieldDmg = Math.max(1, (int) Math.ceil(amount));
                offhand.damage(shieldDmg, this, EquipmentSlot.OFFHAND);
                this.syncingInventory = true;
                this.companionInventory.setStack(SLOT_OFFHAND, offhand.copy());
                this.syncingInventory = false;

                if (source.getAttacker() instanceof LivingEntity attacker && attacker.getMainHandStack().getItem() instanceof AxeItem) {
                    shieldCooldownTicks = 100;
                    setShieldBlocking(false);
                    this.getWorld().playSound(null, this.getBlockPos(), SoundEvents.ITEM_SHIELD_BREAK, this.getSoundCategory(), 0.9F, 1.0F);
                }
                return false;
            }
        }
        return super.damage(source, amount);
    }

    // ---- STRICT JUMP SYNC ----
    @Override
    public void jump() {
        if (isStrictJumpSync() && !isAutoClimb() && !isBoxMiningActive() && !isAtHomeMode() && !allowSyncedJump && !this.isTouchingWater() && !this.isInLava()) {
            return;
        }
        super.jump();
    }

    public void triggerSyncedJump() {
        if (this.isOnGround() && !this.isTouchingWater()) {
            this.allowSyncedJump = true;
            this.jump();
            this.allowSyncedJump = false;
        }
    }

    private static class CompanionJumpControl extends JumpControl {
        private final CompanionEntity companion;

        public CompanionJumpControl(CompanionEntity companion) {
            super(companion);
            this.companion = companion;
        }

        @Override
        public void setActive() {
            if (companion.isStrictJumpSync() && !companion.isAutoClimb() && !companion.isBoxMiningActive() && !companion.isAtHomeMode()
                    && !companion.isTouchingWater() && !companion.isInLava()) {
                return;
            }
            super.setActive();
        }
    }

    // ---- AUTO-LOOT COLLECTOR ----
    private void collectNearbyLoot() {
        List<ItemEntity> items = this.getWorld().getEntitiesByClass(
                ItemEntity.class,
                this.getBoundingBox().expand(3.5, 1.8, 3.5),
                item -> item.isAlive() && !item.cannotPickup() && !item.getStack().isEmpty()
        );
        for (ItemEntity itemEntity : items) {
            ItemStack stack = itemEntity.getStack();
            ItemStack remainder = insertIntoMainInventory(stack.copy());
            if (remainder.getCount() != stack.getCount()) {
                this.playSound(SoundEvents.ENTITY_ITEM_PICKUP, 0.35F, 1.2F + this.random.nextFloat() * 0.4F);
                if (remainder.isEmpty()) {
                    itemEntity.discard();
                } else {
                    itemEntity.setStack(remainder);
                }
            }
        }
    }

    public ItemStack insertIntoMainInventory(ItemStack toInsert) {
        if (toInsert.isEmpty()) return ItemStack.EMPTY;
        for (int i = SLOT_MAIN_START; i <= SLOT_MAIN_END && !toInsert.isEmpty(); i++) {
            ItemStack existing = this.companionInventory.getStack(i);
            if (!existing.isEmpty() && ItemStack.areItemsAndComponentsEqual(existing, toInsert)) {
                int space = existing.getMaxCount() - existing.getCount();
                if (space > 0) {
                    int move = Math.min(space, toInsert.getCount());
                    existing.increment(move);
                    toInsert.decrement(move);
                    this.companionInventory.setStack(i, existing);
                }
            }
        }
        for (int i = SLOT_MAIN_START; i <= SLOT_MAIN_END && !toInsert.isEmpty(); i++) {
            if (this.companionInventory.getStack(i).isEmpty()) {
                this.companionInventory.setStack(i, toInsert.copy());
                toInsert = ItemStack.EMPTY;
            }
        }
        return toInsert;
    }

    // ---- FOOD & HEALING HELPERS ----
    public int findBestFoodSlot() {
        ItemStack offhand = this.companionInventory.getStack(SLOT_OFFHAND);
        if (offhand.contains(DataComponentTypes.FOOD)) {
            return SLOT_OFFHAND;
        }
        int bestSlot = -1;
        int bestNutrition = -1;
        for (int i = SLOT_MAIN_START; i <= SLOT_MAIN_END; i++) {
            ItemStack stack = this.companionInventory.getStack(i);
            FoodComponent food = stack.get(DataComponentTypes.FOOD);
            if (food != null && food.nutrition() > bestNutrition) {
                bestNutrition = food.nutrition();
                bestSlot = i;
            }
        }
        return bestSlot;
    }

    public boolean hasAnyFood() {
        return findBestFoodSlot() != -1;
    }

    // ---- MIRROR MINING HELPERS ----
    public static ToolCategory classifyTool(ItemStack stack) {
        if (stack.isEmpty()) return ToolCategory.NONE;
        if (stack.getItem() instanceof PickaxeItem) return ToolCategory.PICKAXE;
        if (stack.getItem() instanceof AxeItem) return ToolCategory.AXE;
        if (stack.getItem() instanceof ShovelItem) return ToolCategory.SHOVEL;
        if (stack.getItem() instanceof HoeItem) return ToolCategory.HOE;
        if (stack.getItem() instanceof ShearsItem) return ToolCategory.SHEARS;
        return ToolCategory.NONE;
    }

    public int findBestMatchingToolSlot(ToolCategory category, BlockState state) {
        if (category == ToolCategory.NONE) {
            return -1;
        }
        int bestSlot = -1;
        float bestSpeed = 0.0F;
        for (int i = SLOT_MAIN_START; i <= SLOT_MAIN_END; i++) {
            ItemStack stack = this.companionInventory.getStack(i);
            if (classifyTool(stack) == category && isItemSafeDurability(stack)) {
                float speed = computeToolScore(stack, state);
                if (speed > bestSpeed) {
                    bestSpeed = speed;
                    bestSlot = i;
                }
            }
        }
        ItemStack attackStack = this.companionInventory.getStack(SLOT_ATTACK);
        if (classifyTool(attackStack) == category && isItemSafeDurability(attackStack)) {
            float speed = computeToolScore(attackStack, state);
            if (speed > bestSpeed) {
                bestSlot = SLOT_ATTACK;
            }
        }
        return bestSlot;
    }

    public void queueMirrorMine(Block block, BlockPos origin, ToolCategory category) {
        this.pendingMineBlock = block;
        this.pendingMineOrigin = origin;
        this.pendingMineToolCategory = category;
        this.pendingMineQuota = 4;
    }

    public boolean hasPendingMine() {
        return pendingMineBlock != null && pendingMineOrigin != null && pendingMineQuota > 0;
    }

    @Nullable
    public Block getPendingMineBlock() { return pendingMineBlock; }

    @Nullable
    public BlockPos getPendingMineOrigin() { return pendingMineOrigin; }

    public ToolCategory getPendingMineToolCategory() { return pendingMineToolCategory; }

    public void consumePendingMineQuota() {
        this.pendingMineQuota--;
        if (this.pendingMineQuota <= 0) {
            clearMirrorMine();
        }
    }

    public void clearMirrorMine() {
        this.pendingMineBlock = null;
        this.pendingMineOrigin = null;
        this.pendingMineQuota = 0;
        this.equipAttackWeapon();
    }

    // ---- V2 STEP 2: MINING STICK 3D BOX HELPERS ----
    public void setMiningBox(BlockPos pos1, BlockPos pos2, int depth) {
        BlockPos minPos = new BlockPos(
                Math.min(pos1.getX(), pos2.getX()),
                Math.min(pos1.getY(), pos2.getY()),
                Math.min(pos1.getZ(), pos2.getZ())
        );
        BlockPos maxPos = new BlockPos(
                Math.max(pos1.getX(), pos2.getX()),
                Math.max(pos1.getY(), pos2.getY()),
                Math.max(pos1.getZ(), pos2.getZ())
        );
        this.dataTracker.set(MINE_BOX_MIN, minPos);
        this.dataTracker.set(MINE_BOX_MAX, maxPos);
        this.dataTracker.set(MINE_BOX_DEPTH, Math.max(1, Math.min(MiningStickItem.MAX_DEPTH, depth)));
        this.dataTracker.set(HAS_MINE_BOX, true);
    }

    public void clearMiningBox() {
        this.dataTracker.set(BOX_MINING_ACTIVE, false);
        this.dataTracker.set(HAS_MINE_BOX, false);
        this.dataTracker.set(MINE_BOX_MIN, BlockPos.ORIGIN);
        this.dataTracker.set(MINE_BOX_MAX, BlockPos.ORIGIN);
        this.equipAttackWeapon();
    }

    public boolean hasMineBox() {
        return this.dataTracker.get(HAS_MINE_BOX);
    }

    public BlockPos getMineBoxMin() {
        return this.dataTracker.get(MINE_BOX_MIN);
    }

    public BlockPos getMineBoxMax() {
        return this.dataTracker.get(MINE_BOX_MAX);
    }

    public int getMineBoxDepth() {
        return Math.max(1, Math.min(MiningStickItem.MAX_DEPTH, this.dataTracker.get(MINE_BOX_DEPTH)));
    }

    public void setMineBoxDepth(int depth) {
        this.dataTracker.set(MINE_BOX_DEPTH, Math.max(1, Math.min(MiningStickItem.MAX_DEPTH, depth)));
    }

    /**
     * Effective bottom Y of the 3D mining box (extends depth-1 blocks below minY).
     */
    public int getMineBoxBottomY() {
        int rawBottom = getMineBoxMin().getY() - (getMineBoxDepth() - 1);
        return Math.max(this.getWorld().getBottomY(), rawBottom);
    }

    public boolean isBoxMiningActive() {
        return this.dataTracker.get(BOX_MINING_ACTIVE) && hasMineBox();
    }

    public void setBoxMiningActive(boolean active) {
        this.dataTracker.set(BOX_MINING_ACTIVE, active && hasMineBox());
        if (active && hasMineBox()) {
            clearMirrorMine();
            setAtHomeMode(false);
        }
    }

    // ---- V2 STEP 3A: HOME STICK 3D HOME BOX HELPERS ----
    public void setHomeBox(BlockPos pos1, BlockPos pos2, int up, int down) {
        BlockPos minPos = new BlockPos(
                Math.min(pos1.getX(), pos2.getX()),
                Math.min(pos1.getY(), pos2.getY()),
                Math.min(pos1.getZ(), pos2.getZ())
        );
        BlockPos maxPos = new BlockPos(
                Math.max(pos1.getX(), pos2.getX()),
                Math.max(pos1.getY(), pos2.getY()),
                Math.max(pos1.getZ(), pos2.getZ())
        );
        this.dataTracker.set(HOME_BOX_MIN, minPos);
        this.dataTracker.set(HOME_BOX_MAX, maxPos);
        this.dataTracker.set(HOME_BOX_UP, Math.max(0, Math.min(HomeStickItem.MAX_UP, up)));
        this.dataTracker.set(HOME_BOX_DOWN, Math.max(0, Math.min(HomeStickItem.MAX_DOWN, down)));
        this.dataTracker.set(HAS_HOME_BOX, true);
    }

    public void clearHomeBox() {
        this.dataTracker.set(AT_HOME_MODE, false);
        this.dataTracker.set(HAS_HOME_BOX, false);
        this.dataTracker.set(HOME_BOX_MIN, BlockPos.ORIGIN);
        this.dataTracker.set(HOME_BOX_MAX, BlockPos.ORIGIN);
        this.dataTracker.set(HOME_BOX_UP, HomeStickItem.DEFAULT_UP);
        this.dataTracker.set(HOME_BOX_DOWN, 0);
    }

    public boolean hasHomeBox() {
        return this.dataTracker.get(HAS_HOME_BOX);
    }

    public BlockPos getHomeBoxMin() {
        return this.dataTracker.get(HOME_BOX_MIN);
    }

    public BlockPos getHomeBoxMax() {
        return this.dataTracker.get(HOME_BOX_MAX);
    }

    public int getHomeBoxUp() {
        return Math.max(0, Math.min(HomeStickItem.MAX_UP, this.dataTracker.get(HOME_BOX_UP)));
    }

    public void setHomeBoxUp(int up) {
        this.dataTracker.set(HOME_BOX_UP, Math.max(0, Math.min(HomeStickItem.MAX_UP, up)));
    }

    public int getHomeBoxDown() {
        return Math.max(0, Math.min(HomeStickItem.MAX_DOWN, this.dataTracker.get(HOME_BOX_DOWN)));
    }

    public void setHomeBoxDown(int down) {
        this.dataTracker.set(HOME_BOX_DOWN, Math.max(0, Math.min(HomeStickItem.MAX_DOWN, down)));
    }

    public boolean isShowHomeBox() {
        return this.dataTracker.get(SHOW_HOME_BOX);
    }

    public void setShowHomeBox(boolean show) {
        this.dataTracker.set(SHOW_HOME_BOX, show);
    }

    public int getHomeBoxTopY() {
        int rawTop = getHomeBoxMax().getY() + getHomeBoxUp();
        return Math.min(this.getWorld().getTopY() - 1, rawTop);
    }

    public int getHomeBoxBottomY() {
        int rawBottom = getHomeBoxMin().getY() - getHomeBoxDown();
        return Math.max(this.getWorld().getBottomY(), rawBottom);
    }

    public boolean isInsideHomeBox(BlockPos pos) {
        if (!hasHomeBox()) return false;
        BlockPos min = getHomeBoxMin();
        BlockPos max = getHomeBoxMax();
        return pos.getX() >= min.getX() && pos.getX() <= max.getX()
                && pos.getZ() >= min.getZ() && pos.getZ() <= max.getZ()
                && pos.getY() >= getHomeBoxBottomY() && pos.getY() <= getHomeBoxTopY();
    }

    public boolean isInsideHomeBoxExpanded(BlockPos pos, int padXZ) {
        if (!hasHomeBox()) return false;
        BlockPos min = getHomeBoxMin();
        BlockPos max = getHomeBoxMax();
        return pos.getX() >= (min.getX() - padXZ) && pos.getX() <= (max.getX() + padXZ)
                && pos.getZ() >= (min.getZ() - padXZ) && pos.getZ() <= (max.getZ() + padXZ)
                && pos.getY() >= (getHomeBoxBottomY() - 1) && pos.getY() <= (getHomeBoxTopY() + 1);
    }

    public boolean isAtHomeMode() {
        return this.dataTracker.get(AT_HOME_MODE) && hasHomeBox();
    }

    public void setAtHomeMode(boolean atHome) {
        boolean next = atHome && hasHomeBox();
        this.dataTracker.set(AT_HOME_MODE, next);
        if (!next) {
            setHeadingToBed(false);
            if (this.isSleeping()) {
                this.wakeUp();
            }
        }
    }

    // ---- V2 STEP 3C: NIGHT SLEEP AT HOME HELPERS ----
    public boolean isHomeNightSleep() {
        return this.dataTracker.get(HOME_NIGHT_SLEEP);
    }

    public void setHomeNightSleep(boolean enabled) {
        this.dataTracker.set(HOME_NIGHT_SLEEP, enabled);
        if (!enabled) {
            setHeadingToBed(false);
            if (this.isSleeping()) {
                this.wakeUp();
            }
        }
    }

    public boolean isHeadingToBed() {
        return this.dataTracker.get(HEADING_TO_BED);
    }

    public void setHeadingToBed(boolean heading) {
        this.dataTracker.set(HEADING_TO_BED, heading);
    }

    public boolean isMiningNow() {
        return this.dataTracker.get(MINING_NOW);
    }

    public void setMiningNow(boolean mining) {
        this.dataTracker.set(MINING_NOW, mining);
        if (!mining) {
            this.miningSwingTicks = 0;
        }
    }

    public void triggerMiningSwing() {
        this.miningSwingTicks = 9;
        this.dataTracker.set(MINING_NOW, true);
        this.swingHand(Hand.MAIN_HAND);
    }

    /**
     * Returns true during vanilla sleep hours (night or thunderstorm) in bed-safe dimensions (Overworld).
     */
    public boolean isNightSleepTime() {
        World world = this.getWorld();
        if (!world.getDimension().bedWorks()) return false;
        if (world.isThundering()) return true;
        long timeOfDay = world.getTimeOfDay() % 24000L;
        return timeOfDay >= 12541L && timeOfDay <= 23458L;
    }

    /**
     * Searches inside the 3D Home Box (+2 block perimeter) for the nearest unoccupied Bed HEAD.
     */
    @Nullable
    public BlockPos findNearestAvailableBedInHomeBox() {
        if (!hasHomeBox()) return null;
        World world = this.getWorld();
        BlockPos min = getHomeBoxMin();
        BlockPos max = getHomeBoxMax();
        int minX = min.getX() - 2;
        int maxX = max.getX() + 2;
        int minZ = min.getZ() - 2;
        int maxZ = max.getZ() + 2;
        int bottomY = Math.max(world.getBottomY(), getHomeBoxBottomY() - 1);
        int topY = Math.min(world.getTopY() - 1, getHomeBoxTopY() + 1);

        BlockPos best = null;
        double bestDistSq = Double.MAX_VALUE;
        BlockPos.Mutable mutable = new BlockPos.Mutable();

        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = bottomY; y <= topY; y++) {
                    mutable.set(x, y, z);
                    BlockState state = world.getBlockState(mutable);
                    if (state.getBlock() instanceof BedBlock
                            && state.get(BedBlock.PART) == BedPart.HEAD
                            && !state.get(BedBlock.OCCUPIED)) {
                        double d = this.squaredDistanceTo(x + 0.5, y + 0.5, z + 0.5);
                        if (d < bestDistSq) {
                            bestDistSq = d;
                            best = mutable.toImmutable();
                        }
                    }
                }
            }
        }
        return best;
    }

    public BlockPos getHomeBoxCenterPos() {
        BlockPos min = getHomeBoxMin();
        BlockPos max = getHomeBoxMax();
        return new BlockPos(
                (min.getX() + max.getX()) / 2,
                min.getY(),
                (min.getZ() + max.getZ()) / 2
        );
    }

    @Nullable
    public BlockPos findSafeSpotInHomeBox(int padXZ) {
        if (!hasHomeBox()) return null;
        World world = this.getWorld();
        BlockPos min = getHomeBoxMin();
        BlockPos max = getHomeBoxMax();
        int minX = min.getX() - padXZ;
        int maxX = max.getX() + padXZ;
        int minZ = min.getZ() - padXZ;
        int maxZ = max.getZ() + padXZ;
        int bottomY = getHomeBoxBottomY();
        int topY = getHomeBoxTopY();

        int spanX = Math.max(1, maxX - minX + 1);
        int spanZ = Math.max(1, maxZ - minZ + 1);
        int spanY = Math.max(1, topY - bottomY + 1);

        // Try 30 random candidate columns/levels inside the home volume
        for (int attempt = 0; attempt < 30; attempt++) {
            int rx = minX + this.random.nextInt(spanX);
            int rz = minZ + this.random.nextInt(spanZ);
            int startY = bottomY + this.random.nextInt(spanY);

            // Scan slightly up/down from startY to find a valid floor
            for (int dy = 0; dy <= Math.min(6, spanY); dy++) {
                int yUp = startY + dy;
                if (yUp <= topY) {
                    BlockPos cand = new BlockPos(rx, yUp, rz);
                    if (isSafeStandingPos(world, cand)) return cand;
                }
                if (dy > 0) {
                    int yDown = startY - dy;
                    if (yDown >= bottomY) {
                        BlockPos cand = new BlockPos(rx, yDown, rz);
                        if (isSafeStandingPos(world, cand)) return cand;
                    }
                }
            }
        }
        return null;
    }

    private boolean isSafeStandingPos(World world, BlockPos pos) {
        BlockPos below = pos.down();
        BlockState belowState = world.getBlockState(below);
        if (!belowState.isSolidBlock(world, below)) return false;
        if (!world.getBlockState(pos).getCollisionShape(world, pos).isEmpty()) return false;
        if (!world.getBlockState(pos.up()).getCollisionShape(world, pos.up()).isEmpty()) return false;
        return world.getFluidState(pos).isEmpty() && world.getFluidState(pos.up()).isEmpty();
    }

    public boolean teleportSafelyInsideHomeBox() {
        BlockPos spot = findSafeSpotInHomeBox(0);
        if (spot == null) {
            spot = findSafeSpotInHomeBox(2);
        }
        if (spot != null) {
            this.refreshPositionAndAngles(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, this.getYaw(), this.getPitch());
            this.getNavigation().stop();
            return true;
        }
        return false;
    }

    public void sendToHome() {
        if (!hasHomeBox()) return;
        setBoxMiningActive(false);
        clearMirrorMine();
        setSelectedMineTarget(CompanionMineTarget.NONE);
        setTarget(null);
        setAtHomeMode(true);
        equipAttackWeapon();

        // If very far away from Home Box (> 28 blocks), safely teleport right inside Home
        BlockPos center = getHomeBoxCenterPos();
        if (isSafeTeleport() && this.squaredDistanceTo(center.getX() + 0.5, center.getY(), center.getZ() + 0.5) > 28.0 * 28.0) {
            teleportSafelyInsideHomeBox();
        }
    }

    public void callFromHome(@Nullable PlayerEntity owner) {
        setAtHomeMode(false);
        setMoveMode(CompanionMoveMode.FOLLOW);
        setTarget(null);
        this.getNavigation().stop();

        if (owner != null) {
            if (this.squaredDistanceTo(owner) > 14.0 * 14.0) {
                teleportSafelyNear(owner);
            } else {
                this.getNavigation().startMovingTo(owner, 1.2);
            }
        }
    }

    // ---- SAFE TELEPORT ----
    public boolean teleportSafelyNear(LivingEntity target) {
        return teleportSafelyNearPos(target.getBlockPos());
    }

    public boolean teleportSafelyNearPos(BlockPos base) {
        for (int attempt = 0; attempt < 20; attempt++) {
            int dx = this.random.nextInt(7) - 3;
            int dy = this.random.nextInt(5) - 1;
            int dz = this.random.nextInt(7) - 3;
            if (Math.abs(dx) < 2 && Math.abs(dz) < 2) continue;
            BlockPos pos = base.add(dx, dy, dz);
            BlockPos below = pos.down();
            if (this.getWorld().getBlockState(below).isSolidBlock(this.getWorld(), below)
                    && this.getWorld().getBlockState(pos).isAir()
                    && this.getWorld().getBlockState(pos.up()).isAir()
                    && this.getWorld().getFluidState(pos).isEmpty()) {
                this.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, this.getYaw(), this.getPitch());
                this.getNavigation().stop();
                return true;
            }
        }
        return false;
    }

    // ---- INTERACTION & GUI ----
    @Override
    protected ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (hand != Hand.MAIN_HAND) return ActionResult.PASS;
        // Let Mining Stick right-click in air/block work cleanly even if looking near the NPC
        if (player.getStackInHand(hand).getItem() instanceof MiningStickItem
                || player.getStackInHand(hand).getItem() instanceof HomeStickItem) {
            return ActionResult.PASS;
        }
        if (!this.getWorld().isClient) {
            if (this.getOwnerUuid() == null) {
                this.setOwnerUuid(player.getUuid());
                player.sendMessage(Text.literal("You are now this companion's owner!"), true);
            }
            if (this.isOwnedBy(player)) {
                player.openHandledScreen(this);
                return ActionResult.SUCCESS;
            } else {
                player.sendMessage(Text.literal("This companion belongs to another player."), true);
                return ActionResult.FAIL;
            }
        }
        return ActionResult.SUCCESS;
    }

    @Override
    public Integer getScreenOpeningData(ServerPlayerEntity player) {
        return this.getId();
    }

    @Override
    public Text getDisplayName() {
        return this.hasCustomName() ? this.getCustomName() : Text.translatable("screen.aicompanion.companion");
    }

    @Nullable
    @Override
    public ScreenHandler createMenu(int syncId, PlayerInventory playerInventory, PlayerEntity player) {
        return new CompanionScreenHandler(syncId, playerInventory, this);
    }

    public void handleInstructionAction(int actionId, int value) {
        switch (actionId) {
            case UpdateInstructionPayload.ACTION_CYCLE_MOVE_MODE -> {
                setAtHomeMode(false);
                setMoveMode(getMoveMode().next());
            }
            case UpdateInstructionPayload.ACTION_TOGGLE_ATTACK_TARGET -> setAttackMyTarget(!isAttackMyTarget());
            case UpdateInstructionPayload.ACTION_TOGGLE_MIRROR_MINING -> {
                boolean next = !isMirrorMining();
                setMirrorMining(next);
                if (!next) clearMirrorMine();
            }
            case UpdateInstructionPayload.ACTION_TOGGLE_SNEAK_SYNC -> setSneakSync(!isSneakSync());
            case UpdateInstructionPayload.ACTION_TOGGLE_STRICT_JUMP -> setStrictJumpSync(!isStrictJumpSync());
            case UpdateInstructionPayload.ACTION_TOGGLE_AUTO_CLIMB -> setAutoClimb(!isAutoClimb());
            case UpdateInstructionPayload.ACTION_TOGGLE_AUTO_LOOT -> setAutoLoot(!isAutoLoot());
            case UpdateInstructionPayload.ACTION_TOGGLE_AUTO_HEAL -> setAutoHealRetreat(!isAutoHealRetreat());
            case UpdateInstructionPayload.ACTION_TOGGLE_SAFE_TELEPORT -> setSafeTeleport(!isSafeTeleport());
            case UpdateInstructionPayload.ACTION_TOGGLE_HIDE_ARMOR -> setHideArmor(!isHideArmor());
            case UpdateInstructionPayload.ACTION_TOGGLE_YSM_MIRROR -> setYsmMirrorOwner(!isYsmMirrorOwner());
            case UpdateInstructionPayload.ACTION_SET_MINE_TARGET -> {
                CompanionMineTarget clicked = CompanionMineTarget.byId(value);
                if (clicked == getSelectedMineTarget()) {
                    setSelectedMineTarget(CompanionMineTarget.NONE);
                    equipAttackWeapon();
                } else {
                    setAtHomeMode(false);
                    setSelectedMineTarget(clicked);
                }
            }
            case UpdateInstructionPayload.ACTION_CYCLE_MINE_RADIUS -> {
                int curr = getMineRadius();
                int next = (curr == 16) ? 24 : (curr == 24 ? 32 : 16);
                setMineRadius(next);
            }
            case UpdateInstructionPayload.ACTION_TOGGLE_BOX_MINING -> {
                if (hasMineBox()) {
                    setBoxMiningActive(!isBoxMiningActive());
                    if (!isBoxMiningActive()) {
                        equipAttackWeapon();
                    }
                }
            }
            case UpdateInstructionPayload.ACTION_CYCLE_BOX_DEPTH -> {
                int next = (getMineBoxDepth() >= MiningStickItem.MAX_DEPTH) ? 1 : getMineBoxDepth() + 1;
                setMineBoxDepth(next);
            }
            case UpdateInstructionPayload.ACTION_CLEAR_BOX_MINING -> clearMiningBox();
            case UpdateInstructionPayload.ACTION_HOME_UP_DELTA -> {
                if (hasHomeBox()) {
                    setHomeBoxUp(getHomeBoxUp() + value);
                }
            }
            case UpdateInstructionPayload.ACTION_HOME_DOWN_DELTA -> {
                if (hasHomeBox()) {
                    setHomeBoxDown(getHomeBoxDown() + value);
                }
            }
            case UpdateInstructionPayload.ACTION_TOGGLE_SHOW_HOME_BOX -> setShowHomeBox(!isShowHomeBox());
            case UpdateInstructionPayload.ACTION_CLEAR_HOME_BOX -> clearHomeBox();
            case UpdateInstructionPayload.ACTION_GO_HOME -> {
                if (hasHomeBox()) {
                    sendToHome();
                }
            }
            case UpdateInstructionPayload.ACTION_COME_FROM_HOME -> callFromHome(getOwnerPlayer());
            case UpdateInstructionPayload.ACTION_TOGGLE_HOME_SLEEP -> setHomeNightSleep(!isHomeNightSleep());
            case UpdateInstructionPayload.ACTION_NPC_SIZE_DELTA -> {
                float delta = value / 10.0F;
                float next = Math.round((getNpcHeightBlocks() + delta) * 10.0F) / 10.0F;
                setNpcHeightBlocks(next);
            }
            case UpdateInstructionPayload.ACTION_NPC_SIZE_RESET -> setNpcHeightBlocks(DEFAULT_NPC_HEIGHT);
            default -> {}
        }
    }

    // ---- DROP INVENTORY ON DEATH ----
    @Override
    public void onDeath(DamageSource damageSource) {
        if (!this.getWorld().isClient && this.isSleeping()) {
            this.wakeUp();
        }
        super.onDeath(damageSource);
        if (!this.getWorld().isClient) {
            for (int i = 0; i < INV_SIZE; i++) {
                ItemStack stack = this.companionInventory.getStack(i);
                if (!stack.isEmpty()) {
                    this.dropStack(stack.copy());
                    this.companionInventory.setStack(i, ItemStack.EMPTY);
                }
            }
        }
    }

    // ---- NBT PERSISTENCE ----
    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        if (getOwnerUuid() != null) nbt.putUuid("OwnerUuid", getOwnerUuid());
        nbt.putInt("MoveMode", getMoveMode().getId());
        nbt.putBoolean("AttackMyTarget", isAttackMyTarget());
        nbt.putBoolean("MirrorMining", isMirrorMining());
        nbt.putBoolean("SneakSync", isSneakSync());
        nbt.putBoolean("StrictJumpSync", isStrictJumpSync());
        nbt.putBoolean("MigratedV22", true);
        nbt.putBoolean("AutoClimb", isAutoClimb());
        nbt.putBoolean("AutoLoot", isAutoLoot());
        nbt.putBoolean("AutoHealRetreat", isAutoHealRetreat());
        nbt.putBoolean("SafeTeleport", isSafeTeleport());
        nbt.putBoolean("HideArmor", isHideArmor());
        nbt.putBoolean("YsmMirrorOwner", isYsmMirrorOwner());
        nbt.putBoolean("UseCustomModel", isUseCustomModel());
        nbt.putString("CustomModelId", getCustomModelId());
        nbt.putString("CustomTextureId", getCustomTextureId());
        nbt.putFloat("NpcHeightBlocks", getNpcHeightBlocks());
        nbt.putString("CompanionName", getCompanionName());
        nbt.putBoolean("GuardMode", isGuardMode());
        nbt.putInt("MineTarget", getSelectedMineTarget().getId());
        nbt.putInt("MineRadius", getMineRadius());

        // Save V2 Step 2 Mining Box state
        nbt.putBoolean("HasMineBox", hasMineBox());
        if (hasMineBox()) {
            BlockPos min = getMineBoxMin();
            BlockPos max = getMineBoxMax();
            nbt.putInt("MineBoxMinX", min.getX());
            nbt.putInt("MineBoxMinY", min.getY());
            nbt.putInt("MineBoxMinZ", min.getZ());
            nbt.putInt("MineBoxMaxX", max.getX());
            nbt.putInt("MineBoxMaxY", max.getY());
            nbt.putInt("MineBoxMaxZ", max.getZ());
            nbt.putInt("MineBoxDepth", getMineBoxDepth());
            nbt.putBoolean("BoxMiningActive", isBoxMiningActive());
        }

        // Save V2 Step 3A Home Box state
        nbt.putBoolean("HasHomeBox", hasHomeBox());
        nbt.putBoolean("ShowHomeBox", isShowHomeBox());
        nbt.putBoolean("HomeNightSleep", isHomeNightSleep());
        if (hasHomeBox()) {
            BlockPos hMin = getHomeBoxMin();
            BlockPos hMax = getHomeBoxMax();
            nbt.putInt("HomeBoxMinX", hMin.getX());
            nbt.putInt("HomeBoxMinY", hMin.getY());
            nbt.putInt("HomeBoxMinZ", hMin.getZ());
            nbt.putInt("HomeBoxMaxX", hMax.getX());
            nbt.putInt("HomeBoxMaxY", hMax.getY());
            nbt.putInt("HomeBoxMaxZ", hMax.getZ());
            nbt.putInt("HomeBoxUp", getHomeBoxUp());
            nbt.putInt("HomeBoxDown", getHomeBoxDown());
            nbt.putBoolean("AtHomeMode", isAtHomeMode());
        }

        DefaultedList<ItemStack> list = DefaultedList.ofSize(INV_SIZE, ItemStack.EMPTY);
        for (int i = 0; i < INV_SIZE; i++) {
            list.set(i, this.companionInventory.getStack(i));
        }
        NbtCompound invNbt = new NbtCompound();
        Inventories.writeNbt(invNbt, list, this.getRegistryManager());
        nbt.put("CompanionInventory", invNbt);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        if (nbt.containsUuid("OwnerUuid")) setOwnerUuid(nbt.getUuid("OwnerUuid"));
        if (nbt.contains("MoveMode")) setMoveMode(CompanionMoveMode.byId(nbt.getInt("MoveMode")));
        if (nbt.contains("AttackMyTarget")) setAttackMyTarget(nbt.getBoolean("AttackMyTarget"));
        if (nbt.contains("MirrorMining")) setMirrorMining(nbt.getBoolean("MirrorMining"));
        if (nbt.getBoolean("MigratedV22")) {
            if (nbt.contains("SneakSync")) setSneakSync(nbt.getBoolean("SneakSync"));
            if (nbt.contains("StrictJumpSync")) setStrictJumpSync(nbt.getBoolean("StrictJumpSync"));
        } else {
            // Upgrade old saves from v1/v2.0/v2.1 where StrictJumpSync blocked natural jumping
            setSneakSync(false);
            setStrictJumpSync(false);
        }
        if (nbt.contains("AutoClimb")) setAutoClimb(nbt.getBoolean("AutoClimb"));
        if (nbt.contains("AutoLoot")) setAutoLoot(nbt.getBoolean("AutoLoot"));
        if (nbt.contains("AutoHealRetreat")) setAutoHealRetreat(nbt.getBoolean("AutoHealRetreat"));
        if (nbt.contains("SafeTeleport")) setSafeTeleport(nbt.getBoolean("SafeTeleport"));
        if (nbt.contains("HideArmor")) setHideArmor(nbt.getBoolean("HideArmor"));
        if (nbt.contains("YsmMirrorOwner")) setYsmMirrorOwner(nbt.getBoolean("YsmMirrorOwner"));
        String loadedModel = nbt.contains("CustomModelId") ? nbt.getString("CustomModelId") : "";
        String loadedTex = nbt.contains("CustomTextureId") ? nbt.getString("CustomTextureId") : "";
        if (loadedModel.isBlank() || loadedModel.startsWith("captured_") || loadedModel.equals("default")) {
            this.dataTracker.set(CUSTOM_MODEL_ID, "ysm_default");
            this.dataTracker.set(CUSTOM_TEXTURE_ID, "default");
        } else {
            this.dataTracker.set(CUSTOM_MODEL_ID, loadedModel);
            this.dataTracker.set(CUSTOM_TEXTURE_ID, loadedTex.isBlank() ? "default" : loadedTex);
        }
        this.dataTracker.set(USE_CUSTOM_MODEL, true);
        this.dataTracker.set(YSM_MIRROR_OWNER, false);
        if (nbt.contains("NpcHeightBlocks")) {
            setNpcHeightBlocks(nbt.getFloat("NpcHeightBlocks"));
        } else {
            setNpcHeightBlocks(DEFAULT_NPC_HEIGHT);
        }
        if (nbt.contains("CompanionName") && !nbt.getString("CompanionName").isBlank()) {
            setCompanionName(nbt.getString("CompanionName"));
        } else {
            setCompanionName(DEFAULT_COMPANION_NAME);
        }
        if (nbt.contains("GuardMode")) {
            setGuardMode(nbt.getBoolean("GuardMode"));
        }
        if (nbt.contains("MineTarget")) setSelectedMineTarget(CompanionMineTarget.byId(nbt.getInt("MineTarget")));
        if (nbt.contains("MineRadius")) setMineRadius(Math.max(8, Math.min(32, nbt.getInt("MineRadius"))));

        if (nbt.getBoolean("HasMineBox")) {
            BlockPos min = new BlockPos(nbt.getInt("MineBoxMinX"), nbt.getInt("MineBoxMinY"), nbt.getInt("MineBoxMinZ"));
            BlockPos max = new BlockPos(nbt.getInt("MineBoxMaxX"), nbt.getInt("MineBoxMaxY"), nbt.getInt("MineBoxMaxZ"));
            int depth = nbt.contains("MineBoxDepth") ? nbt.getInt("MineBoxDepth") : 1;
            setMiningBox(min, max, depth);
            setBoxMiningActive(nbt.getBoolean("BoxMiningActive"));
        }

        if (nbt.contains("ShowHomeBox")) {
            setShowHomeBox(nbt.getBoolean("ShowHomeBox"));
        }
        if (nbt.contains("HomeNightSleep")) {
            setHomeNightSleep(nbt.getBoolean("HomeNightSleep"));
        }
        if (nbt.getBoolean("HasHomeBox")) {
            BlockPos hMin = new BlockPos(nbt.getInt("HomeBoxMinX"), nbt.getInt("HomeBoxMinY"), nbt.getInt("HomeBoxMinZ"));
            BlockPos hMax = new BlockPos(nbt.getInt("HomeBoxMaxX"), nbt.getInt("HomeBoxMaxY"), nbt.getInt("HomeBoxMaxZ"));
            int hUp = nbt.contains("HomeBoxUp") ? nbt.getInt("HomeBoxUp") : HomeStickItem.DEFAULT_UP;
            int hDown = nbt.contains("HomeBoxDown") ? nbt.getInt("HomeBoxDown") : 0;
            setHomeBox(hMin, hMax, hUp, hDown);
            setAtHomeMode(nbt.getBoolean("AtHomeMode"));
        }

        if (nbt.contains("CompanionInventory")) {
            DefaultedList<ItemStack> list = DefaultedList.ofSize(INV_SIZE, ItemStack.EMPTY);
            Inventories.readNbt(nbt.getCompound("CompanionInventory"), list, this.getRegistryManager());
            this.syncingInventory = true;
            for (int i = 0; i < INV_SIZE; i++) {
                this.companionInventory.setStack(i, list.get(i));
            }
            this.syncingInventory = false;
            syncEquipmentFromInventory();
        }
    }

    // ---- GETTERS & SETTERS ----
    public SimpleInventory getCompanionInventory() { return companionInventory; }
    public int getActiveMainHandSlot() { return activeMainHandSlot; }

    @Nullable
    public UUID getOwnerUuid() { return this.dataTracker.get(OWNER_UUID).orElse(null); }
    public void setOwnerUuid(@Nullable UUID uuid) { this.dataTracker.set(OWNER_UUID, Optional.ofNullable(uuid)); }

    @Nullable
    public PlayerEntity getOwnerPlayer() {
        UUID uuid = getOwnerUuid();
        return uuid != null ? this.getWorld().getPlayerByUuid(uuid) : null;
    }

    public boolean isOwnedBy(PlayerEntity player) {
        UUID uuid = getOwnerUuid();
        return uuid != null && uuid.equals(player.getUuid());
    }

    public CompanionMoveMode getMoveMode() { return CompanionMoveMode.byId(this.dataTracker.get(MOVE_MODE)); }
    public void setMoveMode(CompanionMoveMode mode) { this.dataTracker.set(MOVE_MODE, mode.getId()); }

    public boolean isAttackMyTarget() { return this.dataTracker.get(ATTACK_MY_TARGET); }
    public void setAttackMyTarget(boolean val) { this.dataTracker.set(ATTACK_MY_TARGET, val); }

    public boolean isMirrorMining() { return this.dataTracker.get(MIRROR_MINING); }
    public void setMirrorMining(boolean val) { this.dataTracker.set(MIRROR_MINING, val); }

    public boolean isSneakSync() { return this.dataTracker.get(SNEAK_SYNC); }
    public void setSneakSync(boolean val) { this.dataTracker.set(SNEAK_SYNC, val); }

    public boolean isStrictJumpSync() { return this.dataTracker.get(STRICT_JUMP_SYNC); }
    public void setStrictJumpSync(boolean val) { this.dataTracker.set(STRICT_JUMP_SYNC, val); }

    public boolean isAutoClimb() { return this.dataTracker.get(AUTO_CLIMB); }
    public void setAutoClimb(boolean val) { this.dataTracker.set(AUTO_CLIMB, val); }

    public boolean isAutoLoot() { return this.dataTracker.get(AUTO_LOOT); }
    public void setAutoLoot(boolean val) { this.dataTracker.set(AUTO_LOOT, val); }

    public boolean isAutoHealRetreat() { return this.dataTracker.get(AUTO_HEAL_RETREAT); }
    public void setAutoHealRetreat(boolean val) { this.dataTracker.set(AUTO_HEAL_RETREAT, val); }

    public boolean isSafeTeleport() { return this.dataTracker.get(SAFE_TELEPORT); }
    public void setSafeTeleport(boolean val) { this.dataTracker.set(SAFE_TELEPORT, val); }

    public boolean isHideArmor() { return this.dataTracker.get(HIDE_ARMOR); }
    public void setHideArmor(boolean val) { this.dataTracker.set(HIDE_ARMOR, val); }

    public boolean isYsmMirrorOwner() { return this.dataTracker.get(YSM_MIRROR_OWNER); }
    public void setYsmMirrorOwner(boolean val) {
        this.dataTracker.set(YSM_MIRROR_OWNER, val);
        if (val) {
            this.dataTracker.set(USE_CUSTOM_MODEL, false);
        }
    }

    public boolean isUseCustomModel() {
        return true;
    }

    public String getCustomModelId() {
        String id = this.dataTracker.get(CUSTOM_MODEL_ID);
        return (id == null || id.isBlank()) ? "ysm_default" : id;
    }

    public String getCustomTextureId() {
        String tex = this.dataTracker.get(CUSTOM_TEXTURE_ID);
        return (tex == null || tex.isBlank()) ? "default" : tex;
    }

    public void setCustomYsmModel(boolean useCustom, String modelId, String textureId) {
        String cleanModel = (modelId == null || modelId.isBlank()) ? "ysm_default" : modelId.trim();
        String cleanTex = (textureId == null || textureId.isBlank()) ? "default" : textureId.trim();
        this.dataTracker.set(CUSTOM_MODEL_ID, cleanModel);
        this.dataTracker.set(CUSTOM_TEXTURE_ID, cleanTex);
        this.dataTracker.set(USE_CUSTOM_MODEL, true);
        this.dataTracker.set(YSM_MIRROR_OWNER, false);
    }

    public float getNpcHeightBlocks() {
        float h = this.dataTracker.get(NPC_HEIGHT);
        return Math.max(MIN_NPC_HEIGHT, Math.min(MAX_NPC_HEIGHT, h));
    }

    public float getNpcScaleFactor() {
        return getNpcHeightBlocks() / DEFAULT_NPC_HEIGHT;
    }

    public void setNpcHeightBlocks(float blocks) {
        float clamped = Math.max(MIN_NPC_HEIGHT, Math.min(MAX_NPC_HEIGHT, Math.round(blocks * 10.0F) / 10.0F));
        this.dataTracker.set(NPC_HEIGHT, clamped);
        EntityAttributeInstance scaleAttr = this.getAttributeInstance(EntityAttributes.GENERIC_SCALE);
        if (scaleAttr != null) {
            scaleAttr.setBaseValue(clamped / DEFAULT_NPC_HEIGHT);
        }
    }

    public String getShortModelName() {
        String id = getCustomModelId();
        int colon = id.indexOf(':');
        if (colon >= 0 && colon + 1 < id.length()) {
            id = id.substring(colon + 1);
        }
        int slash = id.lastIndexOf('/');
        if (slash >= 0 && slash + 1 < id.length()) {
            id = id.substring(slash + 1);
        }
        return id.length() > 10 ? id.substring(0, 10) : id;
    }

    public boolean isShieldBlocking() { return this.dataTracker.get(SHIELD_BLOCKING); }
    public void setShieldBlocking(boolean val) { this.dataTracker.set(SHIELD_BLOCKING, val); }

    public boolean isEatingNow() { return this.dataTracker.get(EATING_NOW); }
    public void setEatingNow(boolean val) { this.dataTracker.set(EATING_NOW, val); }

    public boolean isRetreating() { return this.dataTracker.get(RETREATING); }
    public void setRetreating(boolean val) { this.dataTracker.set(RETREATING, val); }

    public CompanionMineTarget getSelectedMineTarget() {
        return CompanionMineTarget.byId(this.dataTracker.get(MINE_TARGET));
    }
    public void setSelectedMineTarget(CompanionMineTarget target) {
        this.dataTracker.set(MINE_TARGET, target.getId());
    }
    public boolean hasBlockMineTarget() {
        return getSelectedMineTarget() != CompanionMineTarget.NONE;
    }

    public int getMineRadius() { return this.dataTracker.get(MINE_RADIUS); }
    public void setMineRadius(int radius) { this.dataTracker.set(MINE_RADIUS, radius); }

    public String getCompanionName() {
        String n = this.dataTracker.get(COMPANION_NAME);
        if (n == null || n.isBlank()) {
            if (this.hasCustomName() && this.getCustomName() != null) {
                return this.getCustomName().getString();
            }
            return DEFAULT_COMPANION_NAME;
        }
        return n;
    }

    public void setCompanionName(String rawName) {
        String clean = (rawName == null || rawName.isBlank()) ? DEFAULT_COMPANION_NAME : rawName.trim();
        if (clean.length() > 24) clean = clean.substring(0, 24);
        this.dataTracker.set(COMPANION_NAME, clean);
        this.setCustomName(Text.literal(clean));
        this.setCustomNameVisible(true);
    }

    public boolean isGuardMode() { return this.dataTracker.get(GUARD_MODE); }
    public void setGuardMode(boolean val) { this.dataTracker.set(GUARD_MODE, val); }

    public void markPlayerInteraction() { this.playerInteractionLookTicks = 50; }
    public void triggerCrouchGreet() { this.crouchGreetTicks = 16; }
    public void setManualSneak(boolean val) { this.manualSneak = val; }

    public void triggerPlayfulJump() {
        if (this.isOnGround() && !this.isSleeping()) {
            this.allowSyncedJump = true;
            super.jump();
            this.allowSyncedJump = false;
        }
    }

    public boolean isImmediateEatRequested() { return this.immediateEatRequested; }
    public void requestImmediateEat() { this.immediateEatRequested = true; }
    public void clearImmediateEatRequest() { this.immediateEatRequested = false; }

    public void requestGiveItemsToOwner(String keyword) {
        this.pendingGiveItemKeyword = (keyword == null || keyword.isBlank()) ? "all" : keyword.trim();
    }
    public boolean hasGiveItemRequest() { return this.pendingGiveItemKeyword != null; }
    public String getGiveItemKeyword() { return this.pendingGiveItemKeyword == null ? "all" : this.pendingGiveItemKeyword; }
    public void clearGiveItemRequest() { this.pendingGiveItemKeyword = null; }

    public boolean tryPlaceTorchNearSelf() {
        int torchSlot = -1;
        for (int i = SLOT_MAIN_START; i <= SLOT_MAIN_END; i++) {
            ItemStack st = this.companionInventory.getStack(i);
            if (st.isOf(Items.TORCH) || st.isOf(Items.SOUL_TORCH)) {
                torchSlot = i;
                break;
            }
        }
        if (torchSlot == -1 && (this.companionInventory.getStack(SLOT_OFFHAND).isOf(Items.TORCH))) {
            torchSlot = SLOT_OFFHAND;
        }
        if (torchSlot == -1) return false;

        BlockPos pos = this.getBlockPos();
        World world = this.getWorld();
        if (world.getBlockState(pos).isAir() && world.getBlockState(pos.down()).isSolidBlock(world, pos.down())) {
            ItemStack stack = this.companionInventory.getStack(torchSlot);
            BlockState torchState = stack.isOf(Items.SOUL_TORCH) ? Blocks.SOUL_TORCH.getDefaultState() : Blocks.TORCH.getDefaultState();
            world.setBlockState(pos, torchState);
            this.swingHand(Hand.MAIN_HAND);
            stack.decrement(1);
            this.companionInventory.setStack(torchSlot, stack);
            syncEquipmentFromInventory();
            return true;
        }
        return false;
    }

    public String buildShortInventorySummary() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (int i = SLOT_MAIN_START; i <= SLOT_MAIN_END; i++) {
            ItemStack st = this.companionInventory.getStack(i);
            if (st.isEmpty()) continue;
            String itemName = Registries.ITEM.getId(st.getItem()).getPath();
            counts.merge(itemName, st.getCount(), Integer::sum);
        }
        if (counts.isEmpty()) return "Empty";
        StringBuilder sb = new StringBuilder();
        int shown = 0;
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            if (shown >= 6) break;
            if (shown > 0) sb.append(", ");
            sb.append(e.getValue()).append(" ").append(e.getKey());
            shown++;
        }
        return sb.toString();
    }

    public void tryAmbientReaction(String message) {
        if (this.getWorld().isClient || !AiConfig.get().ambientChat) return;
        long now = this.getWorld().getTime();
        if (now - lastAmbientChatTime < 900L) return; // At least 45 sec between ambient chats
        PlayerEntity owner = getOwnerPlayer();
        if (owner instanceof ServerPlayerEntity sp && this.squaredDistanceTo(sp) <= 32.0 * 32.0) {
            lastAmbientChatTime = now;
            AiBrainManager.sendCompanionChat(this, sp, message);
        }
    }

    public String getStatusText() {
        if (isRetreating()) return isEatingNow() ? "Healing..." : "Retreating!";
        if (getTarget() != null && getTarget().isAlive()) return "Combat";
        if (hasGiveItemRequest()) return "Giving Items";
        if (isBoxMiningActive()) return "Box Mining";
        if (isSleeping()) return "Sleeping";
        if (isAtHomeMode()) {
            if (isHeadingToBed()) return "Bedtime";
            return isInsideHomeBoxExpanded(getBlockPos(), 2) ? "At Home" : "Going Home";
        }
        if (hasPendingMine()) return "Mine Sync";
        if (hasBlockMineTarget()) return "Mining " + getSelectedMineTarget().getLabel();
        if (isGuardMode()) return "Guarding";
        return getMoveMode().getLabel();
    }
}
