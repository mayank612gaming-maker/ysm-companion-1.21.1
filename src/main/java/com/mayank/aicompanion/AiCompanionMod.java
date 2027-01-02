package com.mayank.aicompanion;

import com.mayank.aicompanion.ai.AiBrainManager;
import com.mayank.aicompanion.ai.AiConfig;
import com.mayank.aicompanion.command.AiCompanionCommands;
import com.mayank.aicompanion.entity.CompanionEntity;
import com.mayank.aicompanion.network.ModNetworking;
import com.mayank.aicompanion.registry.ModEntities;
import com.mayank.aicompanion.registry.ModItems;
import com.mayank.aicompanion.registry.ModScreenHandlers;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.Box;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

public class AiCompanionMod implements ModInitializer {
    public static final String MOD_ID = "aicompanion";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        AiConfig.load();
        ModEntities.register();
        ModItems.register();
        ModScreenHandlers.register();
        ModNetworking.registerPayloads();
        ModNetworking.registerServerReceivers();
        registerGameplayEvents();
        registerChatAndCommands();
        LOGGER.info("AI Player Companion v1.0.1 initialized for Minecraft 1.21.1 Fabric! ({})", AiConfig.get().getStatusSummary());
    }

    private void registerChatAndCommands() {
        // Listen to ALL player chat messages — wake up any owned companion whose name appears anywhere!
        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> {
            if (sender != null && message != null) {
                String content = message.getContent().getString();
                AiBrainManager.handlePlayerChat(sender, content);
            }
        });

        // Register /aicompanion command
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                AiCompanionCommands.register(dispatcher)
        );
    }

    private void registerGameplayEvents() {
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (!world.isClient && entity instanceof LivingEntity target && target.isAlive()) {
                if (target instanceof CompanionEntity comp && comp.isOwnedBy(player)) {
                    return ActionResult.PASS;
                }
                Box searchBox = player.getBoundingBox().expand(40.0);
                List<CompanionEntity> companions = world.getEntitiesByClass(
                        CompanionEntity.class,
                        searchBox,
                        c -> c.isAlive() && c.isOwnedBy(player) && c.isAttackMyTarget() && !c.isRetreating()
                );
                for (CompanionEntity companion : companions) {
                    companion.setTarget(target);
                }
            }
            return ActionResult.PASS;
        });

        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (!world.isClient && !state.isAir()) {
                ItemStack ownerTool = player.getMainHandStack();
                CompanionEntity.ToolCategory toolCategory = CompanionEntity.classifyTool(ownerTool);
                Box searchBox = player.getBoundingBox().expand(24.0);
                List<CompanionEntity> companions = world.getEntitiesByClass(
                        CompanionEntity.class,
                        searchBox,
                        c -> c.isAlive() && c.isOwnedBy(player) && c.isMirrorMining()
                                && !c.isRetreating() && !c.isBoxMiningActive() && !c.isAtHomeMode()
                );
                for (CompanionEntity companion : companions) {
                    companion.queueMirrorMine(state.getBlock(), pos.toImmutable(), toolCategory);
                }
            }
        });
    }
}
