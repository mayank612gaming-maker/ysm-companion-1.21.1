package com.mayank.aicompanion.network;

import com.mayank.aicompanion.ai.AiBrainManager;
import com.mayank.aicompanion.ai.AiConfig;
import com.mayank.aicompanion.entity.CompanionEntity;
import com.mayank.aicompanion.item.CompanionWhistleItem;
import com.mayank.aicompanion.item.HomeStickItem;
import com.mayank.aicompanion.item.MiningStickItem;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.Box;

import java.util.List;

public class ModNetworking {
    public static void registerPayloads() {
        PayloadTypeRegistry.playC2S().register(UpdateInstructionPayload.ID, UpdateInstructionPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(OwnerJumpPayload.ID, OwnerJumpPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(RecallCompanionPayload.ID, RecallCompanionPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ToggleBoxMiningPayload.ID, ToggleBoxMiningPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(CycleMiningDepthPayload.ID, CycleMiningDepthPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(CycleHomeHeightPayload.ID, CycleHomeHeightPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(HomeCommandPayload.ID, HomeCommandPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(SetCompanionModelPayload.ID, SetCompanionModelPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(RenameCompanionPayload.ID, RenameCompanionPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(UpdateAiConfigPayload.ID, UpdateAiConfigPayload.CODEC);
    }

    public static void registerServerReceivers() {
        // GUI instruction, model, mining & home controls
        ServerPlayNetworking.registerGlobalReceiver(UpdateInstructionPayload.ID, (payload, context) -> {
            ServerPlayerEntity player = context.player();
            context.server().execute(() -> {
                Entity entity = player.getWorld().getEntityById(payload.entityId());
                if (entity instanceof CompanionEntity companion && companion.isOwnedBy(player)) {
                    companion.handleInstructionAction(payload.actionId(), payload.value());
                }
            });
        });

        // Strict Jump Sync from owner
        ServerPlayNetworking.registerGlobalReceiver(OwnerJumpPayload.ID, (payload, context) -> {
            ServerPlayerEntity player = context.player();
            context.server().execute(() -> {
                Box box = player.getBoundingBox().expand(32.0);
                List<CompanionEntity> companions = player.getWorld().getEntitiesByClass(
                        CompanionEntity.class,
                        box,
                        c -> c.isAlive() && c.isOwnedBy(player) && c.isStrictJumpSync() && !c.isAtHomeMode()
                );
                for (CompanionEntity companion : companions) {
                    companion.triggerSyncedJump();
                }
            });
        });

        // Recall hotkey [R]
        ServerPlayNetworking.registerGlobalReceiver(RecallCompanionPayload.ID, (payload, context) -> {
            ServerPlayerEntity player = context.player();
            context.server().execute(() -> {
                int count = CompanionWhistleItem.recallOwnedCompanions(player.getWorld(), player);
                player.getWorld().playSound(null, player.getBlockPos(),
                        SoundEvents.BLOCK_NOTE_BLOCK_FLUTE.value(), SoundCategory.PLAYERS, 0.9F, 1.5F);
                player.sendMessage(
                        count > 0
                                ? Text.literal("Recalled " + count + " companion(s)!")
                                : Text.literal("No owned companions nearby."),
                        true
                );
            });
        });

        // V2 Step 2: Start / Stop Box Mining hotkey [M]
        ServerPlayNetworking.registerGlobalReceiver(ToggleBoxMiningPayload.ID, (payload, context) -> {
            ServerPlayerEntity player = context.player();
            context.server().execute(() -> {
                ItemStack stick = MiningStickItem.findMiningStickInPlayerInventory(player);
                MiningStickItem.toggleStartStop(player.getWorld(), player, stick);
            });
        });

        // V2 Step 2: Cycle Box Mining Depth hotkey [N]
        ServerPlayNetworking.registerGlobalReceiver(CycleMiningDepthPayload.ID, (payload, context) -> {
            ServerPlayerEntity player = context.player();
            context.server().execute(() -> {
                ItemStack stick = MiningStickItem.findMiningStickInPlayerInventory(player);
                MiningStickItem.cycleDepth(player.getWorld(), player, stick);
            });
        });

        // V2 Step 3A: Cycle Home Box Up [U] / Down [J]
        ServerPlayNetworking.registerGlobalReceiver(CycleHomeHeightPayload.ID, (payload, context) -> {
            ServerPlayerEntity player = context.player();
            context.server().execute(() -> {
                ItemStack stick = HomeStickItem.findHomeStickInPlayerInventory(player);
                if (payload.isUp()) {
                    HomeStickItem.cycleUpHeight(player.getWorld(), player, stick);
                } else {
                    HomeStickItem.cycleDownDepth(player.getWorld(), player, stick);
                }
            });
        });

        // V2 Step 3B: Home Stick Menu GUI & [H] Hotkey commands (Go Home / Come / Up / Down / Show / Clear)
        ServerPlayNetworking.registerGlobalReceiver(HomeCommandPayload.ID, (payload, context) -> {
            ServerPlayerEntity player = context.player();
            context.server().execute(() -> {
                ItemStack stick = HomeStickItem.findHomeStickInPlayerInventory(player);
                HomeStickItem.handleHomeCommand(player.getWorld(), player, stick, payload.commandId(), payload.value());
            });
        });

        // V2 Step 4: Per-NPC YSM Model & Texture Selection
        ServerPlayNetworking.registerGlobalReceiver(SetCompanionModelPayload.ID, (payload, context) -> {
            ServerPlayerEntity player = context.player();
            context.server().execute(() -> {
                Entity entity = player.getWorld().getEntityById(payload.entityId());
                if (entity instanceof CompanionEntity companion && companion.isOwnedBy(player)) {
                    String safeModel = payload.modelId() == null ? "" : payload.modelId().trim();
                    String safeTex = (payload.textureId() == null || payload.textureId().isBlank())
                            ? "default" : payload.textureId().trim();
                    if (safeModel.length() > 128) safeModel = safeModel.substring(0, 128);
                    if (safeTex.length() > 128) safeTex = safeTex.substring(0, 128);

                    companion.setCustomYsmModel(payload.useCustomModel(), safeModel, safeTex);
                    player.getWorld().playSound(null, companion.getBlockPos(),
                            SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.7F, 1.35F);
                    if (payload.useCustomModel() && !safeModel.isEmpty()) {
                        player.sendMessage(Text.literal("NPC Model set to: " + safeModel + " (" + safeTex + ")"), true);
                    } else {
                        player.sendMessage(Text.literal("Model updated!"), true);
                    }
                }
            });
        });

        // Rename Companion from GUI
        ServerPlayNetworking.registerGlobalReceiver(RenameCompanionPayload.ID, (payload, context) -> {
            ServerPlayerEntity player = context.player();
            context.server().execute(() -> {
                Entity entity = player.getWorld().getEntityById(payload.entityId());
                if (entity instanceof CompanionEntity companion && companion.isOwnedBy(player)) {
                    companion.setCompanionName(payload.newName());
                    companion.triggerCrouchGreet();
                    player.getWorld().playSound(null, companion.getBlockPos(),
                            SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.55F, 1.4F);
                    AiBrainManager.sendCompanionChat(companion, player,
                            "Yay! Ab se mera naam " + companion.getCompanionName() + " hai — chat me mera naam leke kabhi bhi bula lena!");
                }
            });
        });

        // Update AI Brain & API Settings from GUI
        ServerPlayNetworking.registerGlobalReceiver(UpdateAiConfigPayload.ID, (payload, context) -> {
            ServerPlayerEntity player = context.player();
            context.server().execute(() -> {
                AiConfig cfg = AiConfig.get();
                cfg.provider = payload.provider().trim();
                cfg.apiKey = payload.apiKey().trim();
                cfg.model = payload.model().trim();
                cfg.customEndpoint = payload.customEndpoint().trim();
                cfg.llmEnabled = payload.llmEnabled();
                cfg.ambientChat = payload.ambientChat();
                AiConfig.save();
                player.sendMessage(Text.literal("AI Brain saved: " + cfg.getStatusSummary()), true);
            });
        });
    }
}
