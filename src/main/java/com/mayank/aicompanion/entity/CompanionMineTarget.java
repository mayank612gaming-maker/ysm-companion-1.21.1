package com.mayank.aicompanion.entity;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.registry.tag.BlockTags;

public enum CompanionMineTarget {
    NONE(0, "OFF"),
    STONE(1, "Stone"),
    WOOD(2, "Wood"),
    DIRT_GRASS(3, "Grass/Dirt"),
    SAND_GRAVEL(4, "Sand/Grvl"),
    DEEPSLATE(5, "Deepslate"),
    ALL_ORES(6, "All Ores"),
    COAL_ORE(7, "Coal Ore"),
    IRON_ORE(8, "Iron Ore"),
    GOLD_ORE(9, "Gold Ore"),
    DIAMOND_ORE(10, "Diamond"),
    OBSIDIAN(11, "Obsidian"),
    CLAY_SNOW(12, "Clay/Snow");

    private final int id;
    private final String label;

    CompanionMineTarget(int id, String label) {
        this.id = id;
        this.label = label;
    }

    public int getId() {
        return id;
    }

    public String getLabel() {
        return label;
    }

    public boolean matches(BlockState state) {
        if (state.isAir()) return false;
        Block b = state.getBlock();
        return switch (this) {
            case NONE -> false;
            case STONE -> b == Blocks.STONE
                    || b == Blocks.COBBLESTONE
                    || b == Blocks.MOSSY_COBBLESTONE
                    || b == Blocks.ANDESITE
                    || b == Blocks.DIORITE
                    || b == Blocks.GRANITE
                    || b == Blocks.TUFF
                    || b == Blocks.CALCITE
                    || b == Blocks.SANDSTONE
                    || b == Blocks.RED_SANDSTONE
                    || b == Blocks.NETHERRACK
                    || b == Blocks.BASALT
                    || b == Blocks.BLACKSTONE;
            case WOOD -> state.isIn(BlockTags.LOGS)
                    || b == Blocks.BAMBOO_BLOCK
                    || b == Blocks.STRIPPED_BAMBOO_BLOCK;
            case DIRT_GRASS -> b == Blocks.GRASS_BLOCK
                    || b == Blocks.DIRT
                    || b == Blocks.COARSE_DIRT
                    || b == Blocks.PODZOL
                    || b == Blocks.ROOTED_DIRT
                    || b == Blocks.MUD
                    || b == Blocks.MYCELIUM
                    || b == Blocks.MOSS_BLOCK;
            case SAND_GRAVEL -> b == Blocks.SAND
                    || b == Blocks.RED_SAND
                    || b == Blocks.GRAVEL
                    || b == Blocks.SOUL_SAND
                    || b == Blocks.SOUL_SOIL;
            case DEEPSLATE -> b == Blocks.DEEPSLATE
                    || b == Blocks.COBBLED_DEEPSLATE;
            case ALL_ORES -> state.isIn(BlockTags.COAL_ORES)
                    || state.isIn(BlockTags.IRON_ORES)
                    || state.isIn(BlockTags.COPPER_ORES)
                    || state.isIn(BlockTags.GOLD_ORES)
                    || state.isIn(BlockTags.REDSTONE_ORES)
                    || state.isIn(BlockTags.LAPIS_ORES)
                    || state.isIn(BlockTags.DIAMOND_ORES)
                    || state.isIn(BlockTags.EMERALD_ORES)
                    || b == Blocks.NETHER_QUARTZ_ORE
                    || b == Blocks.ANCIENT_DEBRIS;
            case COAL_ORE -> state.isIn(BlockTags.COAL_ORES);
            case IRON_ORE -> state.isIn(BlockTags.IRON_ORES);
            case GOLD_ORE -> state.isIn(BlockTags.GOLD_ORES);
            case DIAMOND_ORE -> state.isIn(BlockTags.DIAMOND_ORES);
            case OBSIDIAN -> b == Blocks.OBSIDIAN || b == Blocks.CRYING_OBSIDIAN;
            case CLAY_SNOW -> b == Blocks.CLAY
                    || b == Blocks.SNOW_BLOCK
                    || b == Blocks.SNOW
                    || state.isIn(BlockTags.TERRACOTTA);
        };
    }

    public static CompanionMineTarget byId(int id) {
        for (CompanionMineTarget t : values()) {
            if (t.id == id) return t;
        }
        return NONE;
    }
}
