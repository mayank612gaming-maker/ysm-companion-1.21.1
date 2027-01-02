package com.mayank.aicompanion.client;

import com.mayank.aicompanion.client.render.CompanionEntityRenderer;
import com.mayank.aicompanion.client.render.HomeBoxRenderer;
import com.mayank.aicompanion.client.render.MiningBoxRenderer;
import com.mayank.aicompanion.client.screen.CompanionScreen;
import com.mayank.aicompanion.client.screen.HomeStickScreen;
import com.mayank.aicompanion.item.HomeStickItem;
import com.mayank.aicompanion.network.CycleHomeHeightPayload;
import com.mayank.aicompanion.network.CycleMiningDepthPayload;
import com.mayank.aicompanion.network.HomeCommandPayload;
import com.mayank.aicompanion.network.OwnerJumpPayload;
import com.mayank.aicompanion.network.RecallCompanionPayload;
import com.mayank.aicompanion.network.ToggleBoxMiningPayload;
import com.mayank.aicompanion.registry.ModEntities;
import com.mayank.aicompanion.registry.ModScreenHandlers;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public class AiCompanionClient implements ClientModInitializer {
    private static KeyBinding recallKey;
    private static KeyBinding toggleBoxMiningKey;
    private static KeyBinding cycleBoxDepthKey;
    private static KeyBinding cycleHomeUpKey;
    private static KeyBinding cycleHomeDownKey;
    private static KeyBinding toggleGoHomeKey;
    private static boolean wasJumping = false;

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(ModEntities.COMPANION, CompanionEntityRenderer::new);
        HandledScreens.register(ModScreenHandlers.COMPANION_SCREEN_HANDLER, CompanionScreen::new);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(MiningBoxRenderer::render);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(HomeBoxRenderer::render);

        // Register Home Stick Air Right-Click Menu Screen
        HomeStickItem.clientOpenMenuHandler = stack -> {
            MinecraftClient client = MinecraftClient.getInstance();
            client.execute(() -> client.setScreen(new HomeStickScreen()));
        };

        recallKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.aicompanion.recall",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_R,
                "category.aicompanion.keys"
        ));

        toggleBoxMiningKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.aicompanion.toggle_box_mining",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_M,
                "category.aicompanion.keys"
        ));

        cycleBoxDepthKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.aicompanion.cycle_box_depth",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_N,
                "category.aicompanion.keys"
        ));

        cycleHomeUpKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.aicompanion.cycle_home_up",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_U,
                "category.aicompanion.keys"
        ));

        cycleHomeDownKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.aicompanion.cycle_home_down",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_J,
                "category.aicompanion.keys"
        ));

        toggleGoHomeKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.aicompanion.toggle_go_home",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_H,
                "category.aicompanion.keys"
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.world == null) {
                wasJumping = false;
                return;
            }

            while (recallKey.wasPressed()) {
                ClientPlayNetworking.send(new RecallCompanionPayload());
            }

            while (toggleBoxMiningKey.wasPressed()) {
                ClientPlayNetworking.send(new ToggleBoxMiningPayload());
            }

            while (cycleBoxDepthKey.wasPressed()) {
                ClientPlayNetworking.send(new CycleMiningDepthPayload());
            }

            while (cycleHomeUpKey.wasPressed()) {
                ClientPlayNetworking.send(new CycleHomeHeightPayload(true));
            }

            while (cycleHomeDownKey.wasPressed()) {
                ClientPlayNetworking.send(new CycleHomeHeightPayload(false));
            }

            while (toggleGoHomeKey.wasPressed()) {
                ClientPlayNetworking.send(new HomeCommandPayload(HomeCommandPayload.CMD_TOGGLE_HOME, 0));
            }

            boolean jumpingNow = client.player.input != null && client.player.input.jumping;
            if (jumpingNow && !wasJumping && client.player.isOnGround()) {
                ClientPlayNetworking.send(new OwnerJumpPayload());
            }
            wasJumping = jumpingNow;
        });
    }
}
