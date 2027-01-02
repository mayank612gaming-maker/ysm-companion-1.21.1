package com.mayank.aicompanion.network;

import com.mayank.aicompanion.AiCompanionMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * V2 Step 3B — Commands sent from Home Stick Menu GUI or [H] hotkey.
 */
public record HomeCommandPayload(int commandId, int value) implements CustomPayload {
    public static final CustomPayload.Id<HomeCommandPayload> ID =
            new CustomPayload.Id<>(Identifier.of(AiCompanionMod.MOD_ID, "home_command"));

    public static final PacketCodec<RegistryByteBuf, HomeCommandPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, HomeCommandPayload::commandId,
            PacketCodecs.VAR_INT, HomeCommandPayload::value,
            HomeCommandPayload::new
    );

    public static final int CMD_GO_HOME = 0;
    public static final int CMD_COME = 1;
    public static final int CMD_TOGGLE_HOME = 2;
    public static final int CMD_UP_DELTA = 3;
    public static final int CMD_DOWN_DELTA = 4;
    public static final int CMD_TOGGLE_SHOW_BOX = 5;
    public static final int CMD_CLEAR_HOME = 6;
    public static final int CMD_TOGGLE_NIGHT_SLEEP = 7;

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
