package com.mayank.aicompanion.network;

import com.mayank.aicompanion.AiCompanionMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * V2 Step 4 — Sets a specific Companion NPC's YSM model & texture independently of the owner.
 */
public record SetCompanionModelPayload(
        int entityId,
        boolean useCustomModel,
        String modelId,
        String textureId
) implements CustomPayload {
    public static final CustomPayload.Id<SetCompanionModelPayload> ID =
            new CustomPayload.Id<>(Identifier.of(AiCompanionMod.MOD_ID, "set_companion_model"));

    public static final PacketCodec<RegistryByteBuf, SetCompanionModelPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, SetCompanionModelPayload::entityId,
            PacketCodecs.BOOL, SetCompanionModelPayload::useCustomModel,
            PacketCodecs.STRING, SetCompanionModelPayload::modelId,
            PacketCodecs.STRING, SetCompanionModelPayload::textureId,
            SetCompanionModelPayload::new
    );

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
