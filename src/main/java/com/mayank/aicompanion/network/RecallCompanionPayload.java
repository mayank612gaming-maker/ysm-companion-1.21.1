package com.mayank.aicompanion.network;

import com.mayank.aicompanion.AiCompanionMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

public record RecallCompanionPayload() implements CustomPayload {
    public static final CustomPayload.Id<RecallCompanionPayload> ID =
            new CustomPayload.Id<>(Identifier.of(AiCompanionMod.MOD_ID, "recall_companion"));

    public static final PacketCodec<RegistryByteBuf, RecallCompanionPayload> CODEC =
            PacketCodec.unit(new RecallCompanionPayload());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
