package com.mayank.aicompanion.network;

import com.mayank.aicompanion.AiCompanionMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

public record UpdateAiConfigPayload(
        String provider,
        String apiKey,
        String model,
        String customEndpoint,
        boolean llmEnabled,
        boolean ambientChat
) implements CustomPayload {
    public static final CustomPayload.Id<UpdateAiConfigPayload> ID =
            new CustomPayload.Id<>(Identifier.of(AiCompanionMod.MOD_ID, "update_ai_config"));

    public static final PacketCodec<RegistryByteBuf, UpdateAiConfigPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.STRING, UpdateAiConfigPayload::provider,
            PacketCodecs.STRING, UpdateAiConfigPayload::apiKey,
            PacketCodecs.STRING, UpdateAiConfigPayload::model,
            PacketCodecs.STRING, UpdateAiConfigPayload::customEndpoint,
            PacketCodecs.BOOL, UpdateAiConfigPayload::llmEnabled,
            PacketCodecs.BOOL, UpdateAiConfigPayload::ambientChat,
            UpdateAiConfigPayload::new
    );

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
