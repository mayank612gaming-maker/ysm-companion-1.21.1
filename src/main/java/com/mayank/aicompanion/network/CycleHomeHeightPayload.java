package com.mayank.aicompanion.network;

import com.mayank.aicompanion.AiCompanionMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

public record CycleHomeHeightPayload(boolean isUp) implements CustomPayload {
    public static final CustomPayload.Id<CycleHomeHeightPayload> ID =
            new CustomPayload.Id<>(Identifier.of(AiCompanionMod.MOD_ID, "cycle_home_height"));

    public static final PacketCodec<RegistryByteBuf, CycleHomeHeightPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.BOOL, CycleHomeHeightPayload::isUp,
            CycleHomeHeightPayload::new
    );

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
