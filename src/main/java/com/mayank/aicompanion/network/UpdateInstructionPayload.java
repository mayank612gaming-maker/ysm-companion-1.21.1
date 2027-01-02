package com.mayank.aicompanion.network;

import com.mayank.aicompanion.AiCompanionMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

public record UpdateInstructionPayload(int entityId, int actionId, int value) implements CustomPayload {
    public static final CustomPayload.Id<UpdateInstructionPayload> ID =
            new CustomPayload.Id<>(Identifier.of(AiCompanionMod.MOD_ID, "update_instruction"));

    public static final PacketCodec<RegistryByteBuf, UpdateInstructionPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, UpdateInstructionPayload::entityId,
            PacketCodecs.VAR_INT, UpdateInstructionPayload::actionId,
            PacketCodecs.VAR_INT, UpdateInstructionPayload::value,
            UpdateInstructionPayload::new
    );

    public static final int ACTION_CYCLE_MOVE_MODE = 0;
    public static final int ACTION_TOGGLE_ATTACK_TARGET = 1;
    public static final int ACTION_TOGGLE_MIRROR_MINING = 2;
    public static final int ACTION_TOGGLE_SNEAK_SYNC = 3;
    public static final int ACTION_TOGGLE_STRICT_JUMP = 4;
    public static final int ACTION_TOGGLE_AUTO_CLIMB = 5;
    public static final int ACTION_TOGGLE_AUTO_LOOT = 6;
    public static final int ACTION_TOGGLE_AUTO_HEAL = 7;
    public static final int ACTION_TOGGLE_SAFE_TELEPORT = 8;
    public static final int ACTION_TOGGLE_HIDE_ARMOR = 9;
    public static final int ACTION_TOGGLE_YSM_MIRROR = 10;
    // V2 Step 1: Block Mining Selector & Radius
    public static final int ACTION_SET_MINE_TARGET = 11;
    public static final int ACTION_CYCLE_MINE_RADIUS = 12;
    // V2 Step 2: Mining Stick 3D Box Controls
    public static final int ACTION_TOGGLE_BOX_MINING = 13;
    public static final int ACTION_CYCLE_BOX_DEPTH = 14;
    public static final int ACTION_CLEAR_BOX_MINING = 15;
    // V2 Step 3A: Home Stick 3D Home Box Controls
    public static final int ACTION_HOME_UP_DELTA = 16;
    public static final int ACTION_HOME_DOWN_DELTA = 17;
    public static final int ACTION_TOGGLE_SHOW_HOME_BOX = 18;
    public static final int ACTION_CLEAR_HOME_BOX = 19;
    // V2 Step 3B: Go Home & Come
    public static final int ACTION_GO_HOME = 20;
    public static final int ACTION_COME_FROM_HOME = 21;
    // V2 Step 3C: Night Sleep at Home toggle
    public static final int ACTION_TOGGLE_HOME_SLEEP = 22;
    // V3.2.0: NPC Size Control (1.0 to 3.0 blocks)
    public static final int ACTION_NPC_SIZE_DELTA = 23;
    public static final int ACTION_NPC_SIZE_RESET = 24;

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
