package realclient.module.impl.visuals.custompet;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.passive.FrogEntity;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;

public final class CustomPetRegistry {
    public static final Identifier ID = Identifier.of("realclient", "custom_pet");

    public static final RegistryKey<EntityType<?>> KEY =
            RegistryKey.of(RegistryKeys.ENTITY_TYPE, ID);

    public static final EntityType<CustomPetEntity> CUSTOM_PET =
            EntityType.Builder.<CustomPetEntity>create(CustomPetEntity::new, SpawnGroup.MISC)
                    .dimensions(0.5f, 0.5f)
                    .maxTrackingRange(10)
                    .disableSummon()
                    .disableSaving()
                    .build(KEY);

    private CustomPetRegistry() {
    }

    public static void register() {
        Registry.register(Registries.ENTITY_TYPE, ID, CUSTOM_PET);
        FabricDefaultAttributeRegistry.register(CUSTOM_PET, FrogEntity.createFrogAttributes());
    }
}
