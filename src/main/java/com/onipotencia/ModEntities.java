package com.onipotencia;

import com.onipotencia.entity.BuracoNegro;
import com.onipotencia.entity.Corpo;
import com.onipotencia.entity.Estrela;
import com.onipotencia.entity.Meteoro;
import com.onipotencia.entity.Tsunami;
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

    /** Buraco negro (horizonte de eventos, singularidade, disco de acreção). */
    public static final DeferredHolder<EntityType<?>, EntityType<BuracoNegro>> BURACO_NEGRO = ENTIDADES.register("buraco_negro",
            () -> EntityType.Builder.<BuracoNegro>of(BuracoNegro::new, MobCategory.MISC)
                    .sized(1.0F, 1.0F)
                    .fireImmune()
                    .noSummon()
                    .clientTrackingRange(24)
                    .updateInterval(20)
                    .build("buraco_negro"));

    /** Meteoro caindo do céu. */
    public static final DeferredHolder<EntityType<?>, EntityType<Meteoro>> METEORO = ENTIDADES.register("meteoro",
            () -> EntityType.Builder.<Meteoro>of(Meteoro::new, MobCategory.MISC)
                    .sized(1.0F, 1.0F)
                    .fireImmune()
                    .noSummon()
                    .clientTrackingRange(20)
                    .updateInterval(1)
                    .build("meteoro"));

    /** Onda do tsunami. */
    public static final DeferredHolder<EntityType<?>, EntityType<Tsunami>> TSUNAMI = ENTIDADES.register("tsunami",
            () -> EntityType.Builder.<Tsunami>of(Tsunami::new, MobCategory.MISC)
                    .sized(1.0F, 1.0F)
                    .fireImmune()
                    .noSummon()
                    .clientTrackingRange(16)
                    .updateInterval(1)
                    .build("tsunami"));

    /** Estrela (e a supernova). */
    public static final DeferredHolder<EntityType<?>, EntityType<Estrela>> ESTRELA = ENTIDADES.register("estrela",
            () -> EntityType.Builder.<Estrela>of(Estrela::new, MobCategory.MISC)
                    .sized(1.0F, 1.0F)
                    .fireImmune()
                    .noSummon()
                    .clientTrackingRange(32)
                    .updateInterval(20)
                    .build("estrela"));

    public static void atributos(EntityAttributeCreationEvent event) {
        event.put(CLONE.get(), Corpo.atributos().build());
    }

    private ModEntities() {}
}
