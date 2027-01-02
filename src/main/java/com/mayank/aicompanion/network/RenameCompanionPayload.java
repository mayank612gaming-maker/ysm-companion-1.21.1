package com.mayank.aicompanion.network;

import com.mayank.aicompanion.AiCompanionMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

public record RenameCompanionPayload(int entityId, String newName) implements CustomPayload {
    public static final CustomPayload.Id<RenameCompanionPayload> ID =
            new CustomPayload.Id<>(Identifier.of(AiCompanionMod.MOD_ID, "rename_companion"));

    public static final PacketCodec<RegistryByteBuf, RenameCompanionPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, RenameCompanionPayload::entityId,
            PacketCodecs.STRING, RenameCompanionPayload::newName,
            RenameCompanionPayload::new
    );

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
