package com.mayank.aicompanion.command;

import com.mayank.aicompanion.ai.AiConfig;
import com.mayank.aicompanion.entity.CompanionEntity;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Box;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class AiCompanionCommands {

    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("aicompanion")
                .then(CommandManager.literal("status").executes(ctx -> {
                    ServerPlayerEntity p = ctx.getSource().getPlayer();
                    AiConfig cfg = AiConfig.get();
                    ctx.getSource().sendFeedback(() -> Text.literal("AI Brain: " + cfg.getStatusSummary())
                            .formatted(Formatting.AQUA), false);
                    if (p != null) {
                        List<CompanionEntity> list = findOwned(p);
                        if (list.isEmpty()) {
                            ctx.getSource().sendFeedback(() -> Text.literal("No AI Companions nearby.")
                                    .formatted(Formatting.GRAY), false);
                        } else {
                            for (CompanionEntity c : list) {
                                ctx.getSource().sendFeedback(() -> Text.literal(" - " + c.getCompanionName()
                                                + " [" + c.getStatusText() + "] HP:" + (int) Math.ceil(c.getHealth()))
                                        .formatted(Formatting.LIGHT_PURPLE), false);
                            }
                        }
                    }
                    return 1;
                }))
                .then(CommandManager.literal("rename")
                        .then(CommandManager.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
                            ServerPlayerEntity p = ctx.getSource().getPlayer();
                            if (p == null) return 0;
                            String newName = StringArgumentType.getString(ctx, "name").trim();
                            CompanionEntity nearest = findOwned(p).stream()
                                    .min(Comparator.comparingDouble(p::squaredDistanceTo)).orElse(null);
                            if (nearest == null) {
                                ctx.getSource().sendFeedback(() -> Text.literal("No owned AI Companion nearby!").formatted(Formatting.RED), false);
                                return 0;
                            }
                            nearest.setCompanionName(newName);
                            ctx.getSource().sendFeedback(() -> Text.literal("Renamed companion to: " + nearest.getCompanionName()
                                    + " (Just say '" + nearest.getCompanionName() + "' anywhere in chat!)").formatted(Formatting.GREEN), false);
                            return 1;
                        })))
                .then(CommandManager.literal("provider")
                        .then(CommandManager.argument("provider", StringArgumentType.word()).executes(ctx -> {
                            String prov = StringArgumentType.getString(ctx, "provider").trim().toLowerCase(Locale.ROOT);
                            AiConfig cfg = AiConfig.get();
                            cfg.provider = prov;
                            cfg.model = AiConfig.defaultModelFor(prov);
                            cfg.llmEnabled = !prov.equals("offline");
                            AiConfig.save();
                            ctx.getSource().sendFeedback(() -> Text.literal("AI Provider set to: " + cfg.getStatusSummary())
                                    .formatted(Formatting.GREEN), false);
                            return 1;
                        })))
                .then(CommandManager.literal("apikey")
                        .then(CommandManager.argument("key", StringArgumentType.greedyString()).executes(ctx -> {
                            String key = StringArgumentType.getString(ctx, "key").trim();
                            AiConfig cfg = AiConfig.get();
                            cfg.apiKey = key.equalsIgnoreCase("clear") ? "" : key;
                            cfg.llmEnabled = true;
                            AiConfig.save();
                            ctx.getSource().sendFeedback(() -> Text.literal("API Key saved! Brain: " + cfg.getStatusSummary())
                                    .formatted(Formatting.GREEN), false);
                            return 1;
                        })))
                .then(CommandManager.literal("model")
                        .then(CommandManager.argument("model", StringArgumentType.greedyString()).executes(ctx -> {
                            AiConfig cfg = AiConfig.get();
                            cfg.model = StringArgumentType.getString(ctx, "model").trim();
                            AiConfig.save();
                            ctx.getSource().sendFeedback(() -> Text.literal("AI Model set to: " + cfg.model)
                                    .formatted(Formatting.GREEN), false);
                            return 1;
                        })))
                .then(CommandManager.literal("endpoint")
                        .then(CommandManager.argument("url", StringArgumentType.greedyString()).executes(ctx -> {
                            AiConfig cfg = AiConfig.get();
                            cfg.customEndpoint = StringArgumentType.getString(ctx, "url").trim();
                            AiConfig.save();
                            ctx.getSource().sendFeedback(() -> Text.literal("Custom Endpoint saved: " + cfg.customEndpoint)
                                    .formatted(Formatting.GREEN), false);
                            return 1;
                        })))
                .then(CommandManager.literal("ambient")
                        .then(CommandManager.argument("state", StringArgumentType.word()).executes(ctx -> {
                            String st = StringArgumentType.getString(ctx, "state").trim().toLowerCase(Locale.ROOT);
                            AiConfig cfg = AiConfig.get();
                            cfg.ambientChat = st.equals("on") || st.equals("true");
                            AiConfig.save();
                            ctx.getSource().sendFeedback(() -> Text.literal("Ambient Companion Chat: " + (cfg.ambientChat ? "ON" : "OFF"))
                                    .formatted(Formatting.AQUA), false);
                            return 1;
                        })))
        );
    }

    private static List<CompanionEntity> findOwned(ServerPlayerEntity player) {
        Box box = player.getBoundingBox().expand(128.0);
        return player.getWorld().getEntitiesByClass(
                CompanionEntity.class,
                box,
                c -> c.isAlive() && c.isOwnedBy(player)
        );
    }
}
