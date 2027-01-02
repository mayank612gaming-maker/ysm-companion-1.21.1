package com.mayank.aicompanion.registry;

import com.mayank.aicompanion.AiCompanionMod;
import com.mayank.aicompanion.item.CompanionCrystalItem;
import com.mayank.aicompanion.item.CompanionWhistleItem;
import com.mayank.aicompanion.item.HomeStickItem;
import com.mayank.aicompanion.item.MiningStickItem;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

public class ModItems {
    public static final Item COMPANION_CRYSTAL = Registry.register(
            Registries.ITEM,
            Identifier.of(AiCompanionMod.MOD_ID, "companion_crystal"),
            new CompanionCrystalItem(new Item.Settings().maxCount(16))
    );

    public static final Item COMPANION_WHISTLE = Registry.register(
            Registries.ITEM,
            Identifier.of(AiCompanionMod.MOD_ID, "companion_whistle"),
            new CompanionWhistleItem(new Item.Settings().maxCount(1))
    );

    public static final Item MINING_STICK = Registry.register(
            Registries.ITEM,
            Identifier.of(AiCompanionMod.MOD_ID, "mining_stick"),
            new MiningStickItem(new Item.Settings().maxCount(1))
    );

    public static final Item HOME_STICK = Registry.register(
            Registries.ITEM,
            Identifier.of(AiCompanionMod.MOD_ID, "home_stick"),
            new HomeStickItem(new Item.Settings().maxCount(1))
    );

    public static void register() {
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(entries -> {
            entries.add(COMPANION_CRYSTAL);
            entries.add(COMPANION_WHISTLE);
            entries.add(MINING_STICK);
            entries.add(HOME_STICK);
        });
    }
}
