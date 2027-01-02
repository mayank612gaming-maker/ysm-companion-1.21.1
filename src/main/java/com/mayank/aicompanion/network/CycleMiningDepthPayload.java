package com.mayank.aicompanion.network;

import com.mayank.aicompanion.AiCompanionMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

public record CycleMiningDepthPayload() implements CustomPayload {
    public static final CustomPayload.Id<CycleMiningDepthPayload> ID =
            new CustomPayload.Id<>(Identifier.of(AiCompanionMod.MOD_ID, "cycle_mining_depth"));

    public static final PacketCodec<RegistryByteBuf, CycleMiningDepthPayload> CODEC =
            PacketCodec.unit(new CycleMiningDepthPayload());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
