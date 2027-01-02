package com.mayank.aicompanion.ai;

import com.mayank.aicompanion.entity.CompanionEntity;
import com.mayank.aicompanion.entity.CompanionMineTarget;
import com.mayank.aicompanion.entity.CompanionMoveMode;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.BlazeEntity;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.EndermanEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.mob.SkeletonEntity;
import net.minecraft.entity.mob.SlimeEntity;
import net.minecraft.entity.mob.SpiderEntity;
import net.minecraft.entity.mob.WitchEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Executes high-level AI actions (from either Live LLM or Smart Offline Brain) directly on the CompanionEntity!
 */
public class AiActionExecutor {

    public static void executeAll(CompanionEntity comp, ServerPlayerEntity owner, List<String> actions) {
        if (comp == null || !comp.isAlive() || actions == null || actions.isEmpty()) return;
        for (String raw : actions) {
            if (raw == null || raw.isBlank()) continue;
            executeSingle(comp, owner, raw.trim());
        }
    }

    public static void executeSingle(CompanionEntity comp, ServerPlayerEntity owner, String action) {
        String[] parts = action.split(":", 3);
        String cmd = parts[0].trim().toUpperCase(Locale.ROOT);
        String arg = parts.length >= 2 ? parts[1].trim() : "";

        switch (cmd) {
            case "FOLLOW" -> {
                comp.setAtHomeMode(false);
                comp.setBoxMiningActive(false);
                comp.setSelectedMineTarget(CompanionMineTarget.NONE);
                comp.clearMirrorMine();
                comp.setMoveMode(CompanionMoveMode.FOLLOW);
                if (owner != null && comp.squaredDistanceTo(owner) > 22.0 * 22.0) {
                    comp.teleportSafelyNear(owner);
                }
            }
            case "COME", "TELEPORT", "RECALL" -> {
                comp.setAtHomeMode(false);
                comp.setBoxMiningActive(false);
                comp.setSelectedMineTarget(CompanionMineTarget.NONE);
                comp.clearMirrorMine();
                comp.setTarget(null);
                comp.setMoveMode(CompanionMoveMode.FOLLOW);
                if (owner != null) {
                    if (comp.squaredDistanceTo(owner) > 10.0 * 10.0 || cmd.equals("TELEPORT") || cmd.equals("RECALL")) {
                        comp.teleportSafelyNear(owner);
                    } else {
                        comp.getNavigation().startMovingTo(owner, 1.25);
                    }
                    comp.triggerCrouchGreet();
                }
            }
            case "STAY", "WAIT" -> {
                comp.setAtHomeMode(false);
                comp.setBoxMiningActive(false);
                comp.setSelectedMineTarget(CompanionMineTarget.NONE);
                comp.clearMirrorMine();
                comp.setGuardMode(false);
                comp.setMoveMode(CompanionMoveMode.STAY);
                comp.getNavigation().stop();
            }
            case "ROAM", "EXPLORE" -> {
                comp.setAtHomeMode(false);
                comp.setBoxMiningActive(false);
                comp.setSelectedMineTarget(CompanionMineTarget.NONE);
                comp.setMoveMode(CompanionMoveMode.ROAM);
            }
            case "GUARD" -> {
                boolean enable = !arg.equalsIgnoreCase("OFF");
                comp.setGuardMode(enable);
                if (enable) {
                    comp.setAtHomeMode(false);
                    comp.setMoveMode(CompanionMoveMode.FOLLOW);
                    comp.equipAttackWeapon();
                }
            }
            case "STOP" -> {
                comp.setBoxMiningActive(false);
                comp.setSelectedMineTarget(CompanionMineTarget.NONE);
                comp.clearMirrorMine();
                comp.setTarget(null);
                comp.setGuardMode(false);
                comp.clearGiveItemRequest();
                comp.equipAttackWeapon();
            }
            case "MINE" -> {
                CompanionMineTarget target = parseMineTarget(arg);
                if (target != CompanionMineTarget.NONE) {
                    comp.setAtHomeMode(false);
                    comp.setBoxMiningActive(false);
                    comp.setSelectedMineTarget(target);
                    comp.setMoveMode(CompanionMoveMode.FOLLOW);
                }
            }
            case "BOX_MINE" -> {
                if (arg.equalsIgnoreCase("STOP")) {
                    comp.setBoxMiningActive(false);
                    comp.equipAttackWeapon();
                } else if (comp.hasMineBox()) {
                    comp.setBoxMiningActive(true);
                }
            }
            case "ATTACK" -> {
                LivingEntity mob = findTargetMob(comp, owner, arg);
                if (mob != null) {
                    comp.setAtHomeMode(false);
                    comp.setGuardMode(true);
                    comp.setTarget(mob);
                    comp.equipAttackWeapon();
                } else {
                    comp.setGuardMode(true);
                    comp.equipAttackWeapon();
                }
            }
            case "GO_HOME" -> {
                if (comp.hasHomeBox()) {
                    comp.sendToHome();
                }
            }
            case "SLEEP" -> {
                if (comp.hasHomeBox()) {
                    comp.setHomeNightSleep(true);
                    comp.sendToHome();
                }
            }
            case "EAT", "HEAL" -> {
                comp.requestImmediateEat();
            }
            case "GIVE", "DROP" -> {
                String kw = arg.isBlank() ? "all" : arg.toLowerCase(Locale.ROOT);
                comp.requestGiveItemsToOwner(kw);
            }
            case "TORCH" -> {
                comp.tryPlaceTorchNearSelf();
            }
            case "JUMP" -> {
                comp.triggerPlayfulJump();
            }
            case "SNEAK" -> {
                if (arg.equalsIgnoreCase("WAVE") || arg.isBlank()) {
                    comp.triggerCrouchGreet();
                } else if (arg.equalsIgnoreCase("ON")) {
                    comp.setSneakSync(false);
                    comp.setManualSneak(true);
                } else if (arg.equalsIgnoreCase("OFF")) {
                    comp.setManualSneak(false);
                }
            }
            case "WAVE", "GREET" -> {
                comp.triggerCrouchGreet();
                comp.swingHand(Hand.MAIN_HAND);
            }
            case "SIZE" -> {
                try {
                    float h = Float.parseFloat(arg);
                    comp.setNpcHeightBlocks(h);
                } catch (NumberFormatException ignored) {
                    if (arg.equalsIgnoreCase("BIG") || arg.equalsIgnoreCase("TALL")) {
                        comp.setNpcHeightBlocks(2.6F);
                    } else if (arg.equalsIgnoreCase("SMALL") || arg.equalsIgnoreCase("TINY")) {
                        comp.setNpcHeightBlocks(1.1F);
                    } else {
                        comp.setNpcHeightBlocks(CompanionEntity.DEFAULT_NPC_HEIGHT);
                    }
                }
            }
            case "ARMOR" -> {
                comp.setHideArmor(!arg.equalsIgnoreCase("SHOW"));
            }
            case "MODEL" -> {
                String modelId = resolveModelPreset(arg);
                if (modelId != null) {
                    comp.setCustomYsmModel(true, modelId, "default");
                }
            }
            case "RENAME" -> {
                if (!arg.isBlank()) {
                    comp.setCompanionName(arg);
                }
            }
            default -> {
            }
        }
    }

    private static CompanionMineTarget parseMineTarget(String arg) {
        String s = arg.toLowerCase(Locale.ROOT);
        if (s.contains("diamond") || s.contains("heera")) return CompanionMineTarget.DIAMOND_ORE;
        if (s.contains("iron") || s.contains("loha")) return CompanionMineTarget.IRON_ORE;
        if (s.contains("gold") || s.contains("sona")) return CompanionMineTarget.GOLD_ORE;
        if (s.contains("coal") || s.contains("koyla")) return CompanionMineTarget.COAL_ORE;
        if (s.contains("ore")) return CompanionMineTarget.ALL_ORES;
        if (s.contains("wood") || s.contains("log") || s.contains("tree") || s.contains("lakdi")) return CompanionMineTarget.WOOD;
        if (s.contains("obsidian")) return CompanionMineTarget.OBSIDIAN;
        if (s.contains("deepslate")) return CompanionMineTarget.DEEPSLATE;
        if (s.contains("dirt") || s.contains("grass") || s.contains("mitti")) return CompanionMineTarget.DIRT_GRASS;
        if (s.contains("sand") || s.contains("gravel") || s.contains("ret")) return CompanionMineTarget.SAND_GRAVEL;
        if (s.contains("clay") || s.contains("snow")) return CompanionMineTarget.CLAY_SNOW;
        if (s.contains("stone") || s.contains("cobble") || s.contains("patthar")) return CompanionMineTarget.STONE;
        return CompanionMineTarget.NONE;
    }

    private static LivingEntity findTargetMob(CompanionEntity comp, ServerPlayerEntity owner, String filter) {
        String f = filter == null ? "" : filter.toLowerCase(Locale.ROOT);
        Box search = (owner != null ? owner.getBoundingBox() : comp.getBoundingBox()).expand(28.0);
        List<MobEntity> hostiles = comp.getWorld().getEntitiesByClass(
                MobEntity.class,
                search,
                m -> m.isAlive() && m instanceof Monster
        );
        if (hostiles.isEmpty()) return null;

        if (!f.isEmpty() && !f.equals("any") && !f.equals("mob") && !f.equals("nearest")) {
            List<MobEntity> filtered = hostiles.stream().filter(m -> matchesMobFilter(m, f)).toList();
            if (!filtered.isEmpty()) {
                return filtered.stream().min(Comparator.comparingDouble(comp::squaredDistanceTo)).orElse(null);
            }
        }
        return hostiles.stream().min(Comparator.comparingDouble(comp::squaredDistanceTo)).orElse(null);
    }

    private static boolean matchesMobFilter(MobEntity mob, String f) {
        if (f.contains("zombie") && mob instanceof ZombieEntity) return true;
        if (f.contains("skeleton") && mob instanceof SkeletonEntity) return true;
        if (f.contains("creeper") && mob instanceof CreeperEntity) return true;
        if (f.contains("spider") && mob instanceof SpiderEntity) return true;
        if (f.contains("enderman") && mob instanceof EndermanEntity) return true;
        if (f.contains("witch") && mob instanceof WitchEntity) return true;
        if (f.contains("pillager") && mob instanceof PillagerEntity) return true;
        if (f.contains("slime") && mob instanceof SlimeEntity) return true;
        if (f.contains("blaze") && mob instanceof BlazeEntity) return true;
        return mob.getType().getTranslationKey().toLowerCase(Locale.ROOT).contains(f);
    }

    private static String resolveModelPreset(String arg) {
        String s = arg.toLowerCase(Locale.ROOT);
        if (s.contains("elf")) return "ysm_wine_fox_22_elf";
        if (s.contains("momo")) return "ysm_wine_fox_14_momo";
        if (s.contains("maid") || s.contains("taisho")) return "ysm_wine_fox_01_taisho_maid";
        if (s.contains("nine") || s.contains("tail")) return "ysm_wine_fox_19_nine_tailed";
        if (s.contains("saint")) return "ysm_wine_fox_21_saint";
        if (s.contains("wedding")) return "ysm_wine_fox_18_wedding";
        if (s.contains("jk")) return "ysm_wine_fox_07_jk";
        if (s.contains("hanfu")) return "ysm_wine_fox_06_hanfu";
        if (s.contains("kongfu") || s.contains("kungfu")) return "ysm_wine_fox_04_kongfu";
        if (s.contains("astro")) return "ysm_wine_fox_03_astronaut";
        if (s.contains("magic")) return "ysm_wine_fox_05_magical";
        if (s.contains("mini")) return "ysm_wine_fox_17_mini";
        if (s.contains("little")) return "ysm_wine_fox_12_little";
        if (s.contains("boy")) return "ysm_misc_3_default_boy";
        if (s.contains("ninja")) return "shadow_ninja";
        if (s.contains("neko")) return "neko_maid";
        if (s.contains("kitsune")) return "kitsune_fox";
        if (s.contains("valkyrie") || s.contains("knight")) return "valkyrie_knight";
        if (s.contains("default")) return "ysm_default";
        return null;
    }
}
