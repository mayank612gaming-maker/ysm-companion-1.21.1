package com.mayank.aicompanion.network;

import com.mayank.aicompanion.AiCompanionMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

public record OwnerJumpPayload() implements CustomPayload {
    public static final CustomPayload.Id<OwnerJumpPayload> ID =
            new CustomPayload.Id<>(Identifier.of(AiCompanionMod.MOD_ID, "owner_jump"));

    public static final PacketCodec<RegistryByteBuf, OwnerJumpPayload> CODEC =
            PacketCodec.unit(new OwnerJumpPayload());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
