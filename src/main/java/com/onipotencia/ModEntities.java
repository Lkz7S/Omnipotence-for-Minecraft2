package com.onipotencia;

import com.onipotencia.entity.Corpo;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTIDADES =
            DeferredRegister.create(Registries.ENTITY_TYPE, Onipotencia.MODID);

    /** Clone / corpo extra do Onipotente (não pode ser invocado por comando: só pelo Infinito). */
    public static final DeferredHolder<EntityType<?>, EntityType<Corpo>> CLONE = ENTIDADES.register("clone",
            () -> EntityType.Builder.<Corpo>of(Corpo::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F)
                    .eyeHeight(1.62F)
                    .fireImmune()
                    .noSummon()
                    .clientTrackingRange(10)
                    .build("clone"));

    public static void atributos(EntityAttributeCreationEvent event) {
        event.put(CLONE.get(), Corpo.atributos().build());
    }

    private ModEntities() {}
}
