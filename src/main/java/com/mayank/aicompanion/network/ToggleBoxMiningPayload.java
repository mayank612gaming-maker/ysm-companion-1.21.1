package com.mayank.aicompanion.network;

import com.mayank.aicompanion.AiCompanionMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

public record ToggleBoxMiningPayload() implements CustomPayload {
    public static final CustomPayload.Id<ToggleBoxMiningPayload> ID =
            new CustomPayload.Id<>(Identifier.of(AiCompanionMod.MOD_ID, "toggle_box_mining"));

    public static final PacketCodec<RegistryByteBuf, ToggleBoxMiningPayload> CODEC =
            PacketCodec.unit(new ToggleBoxMiningPayload());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
