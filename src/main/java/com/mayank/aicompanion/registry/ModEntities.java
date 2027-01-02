package com.mayank.aicompanion.registry;

import com.mayank.aicompanion.AiCompanionMod;
import com.mayank.aicompanion.entity.CompanionEntity;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

public class ModEntities {
    public static final EntityType<CompanionEntity> COMPANION = Registry.register(
            Registries.ENTITY_TYPE,
            Identifier.of(AiCompanionMod.MOD_ID, "companion"),
            EntityType.Builder.create(CompanionEntity::new, SpawnGroup.CREATURE)
                    .dimensions(0.6F, 1.8F)
                    .maxTrackingRange(10)
                    .build()
    );

    public static void register() {
        FabricDefaultAttributeRegistry.register(COMPANION, CompanionEntity.createCompanionAttributes());
    }
}
