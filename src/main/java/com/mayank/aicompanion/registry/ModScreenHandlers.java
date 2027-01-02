package com.mayank.aicompanion.registry;

import com.mayank.aicompanion.AiCompanionMod;
import com.mayank.aicompanion.screen.CompanionScreenHandler;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.util.Identifier;

public class ModScreenHandlers {
    public static final ScreenHandlerType<CompanionScreenHandler> COMPANION_SCREEN_HANDLER = Registry.register(
            Registries.SCREEN_HANDLER,
            Identifier.of(AiCompanionMod.MOD_ID, "companion_inventory"),
            new ExtendedScreenHandlerType<>(CompanionScreenHandler::new, PacketCodecs.VAR_INT)
    );

    public static void register() {
        // Registered via static initializer
    }
}
