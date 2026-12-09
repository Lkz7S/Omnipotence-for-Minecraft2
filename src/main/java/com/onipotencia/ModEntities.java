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

    /** O coração de Azathoth: a caixa de colisão pequena no centro dele (o desenho dele inteiro é do cliente). */
    public static final DeferredHolder<EntityType<?>, EntityType<com.onipotencia.entity.AzathothCoracao>> AZATHOTH =
            ENTIDADES.register("azathoth", () -> EntityType.Builder.<com.onipotencia.entity.AzathothCoracao>of(
                            com.onipotencia.entity.AzathothCoracao::new, MobCategory.MISC)
                    .sized(com.onipotencia.entity.AzathothCoracao.LARGURA, com.onipotencia.entity.AzathothCoracao.ALTURA)
                    .fireImmune()
                    .noSummon()
                    .clientTrackingRange(32)
                    .updateInterval(1)
                    .build("azathoth"));

    /** O Filho de Azathoth (maior que uma casa; ataca tudo, menos o Onipotente). */
    public static final DeferredHolder<EntityType<?>, EntityType<com.onipotencia.entity.FilhoAzathoth>> FILHO =
            ENTIDADES.register("filho_azathoth", () -> EntityType.Builder.<com.onipotencia.entity.FilhoAzathoth>of(
                            com.onipotencia.entity.FilhoAzathoth::new, MobCategory.MONSTER)
                    .sized(com.onipotencia.entity.FilhoAzathoth.LARGURA, com.onipotencia.entity.FilhoAzathoth.ALTURA)
                    .eyeHeight(11.5F)
                    .fireImmune()
                    .clientTrackingRange(12)
                    .build("filho_azathoth"));

    /** O Herobrine Cósmico (chefe de 87 octilhões de vida, com a skin de galáxia em 3D). */
    public static final net.neoforged.neoforge.registries.DeferredHolder<EntityType<?>, EntityType<com.onipotencia.entity.HerobrineCosmico>> HEROBRINE =
            ENTIDADES.register("herobrine_cosmico", () -> EntityType.Builder.<com.onipotencia.entity.HerobrineCosmico>of(
                            com.onipotencia.entity.HerobrineCosmico::new, MobCategory.MONSTER)
                    .sized(com.onipotencia.entity.HerobrineCosmico.LARGURA, com.onipotencia.entity.HerobrineCosmico.ALTURA)
                    .fireImmune()
                    .clientTrackingRange(16)
                    .updateInterval(1)
                    .build("herobrine_cosmico"));

    /** O Warden Cósmico (chefe de 55 octilhões de vida, uns 140 blocos de altura). */
    public static final net.neoforged.neoforge.registries.DeferredHolder<EntityType<?>, EntityType<com.onipotencia.entity.WardenCosmico>> WARDEN =
            ENTIDADES.register("warden_cosmico", () -> EntityType.Builder.<com.onipotencia.entity.WardenCosmico>of(
                            com.onipotencia.entity.WardenCosmico::new, MobCategory.MONSTER)
                    .sized(com.onipotencia.entity.WardenCosmico.LARGURA, com.onipotencia.entity.WardenCosmico.ALTURA)
                    .fireImmune()
                    .clientTrackingRange(32)
                    .updateInterval(2)
                    .build("warden_cosmico"));

    /** O Steve Cósmico (chefe de 585 octilhões de vida, 50 blocos de altura). */
    public static final net.neoforged.neoforge.registries.DeferredHolder<EntityType<?>, EntityType<com.onipotencia.entity.SteveCosmico>> STEVE_COSMICO =
            ENTIDADES.register("steve_cosmico", () -> EntityType.Builder.<com.onipotencia.entity.SteveCosmico>of(com.onipotencia.entity.SteveCosmico::new, MobCategory.MONSTER)
                    .sized(com.onipotencia.entity.SteveCosmico.LARGURA, com.onipotencia.entity.SteveCosmico.ALTURA).fireImmune().clientTrackingRange(32).updateInterval(1)
                    .build("steve_cosmico"));

    /** O Notch Cósmico (vida infinita, ataques de dano infinito, poderes de código). */
    public static final net.neoforged.neoforge.registries.DeferredHolder<EntityType<?>, EntityType<com.onipotencia.entity.NotchCosmico>> NOTCH_COSMICO =
            ENTIDADES.register("notch_cosmico", () -> EntityType.Builder.<com.onipotencia.entity.NotchCosmico>of(com.onipotencia.entity.NotchCosmico::new, MobCategory.MONSTER)
                    .sized(com.onipotencia.entity.NotchCosmico.LARGURA, com.onipotencia.entity.NotchCosmico.ALTURA).fireImmune().clientTrackingRange(16).updateInterval(1)
                    .build("notch_cosmico"));

    /** A Galinha Cósmica (chefe de 1 octilhão de vida). */
    public static final net.neoforged.neoforge.registries.DeferredHolder<EntityType<?>, EntityType<com.onipotencia.entity.GalinhaCosmica>> GALINHA_COSMICA =
            ENTIDADES.register("galinha_cosmica", () -> EntityType.Builder.<com.onipotencia.entity.GalinhaCosmica>of(com.onipotencia.entity.GalinhaCosmica::new, MobCategory.MONSTER)
                    .sized(0.4F * com.onipotencia.entity.GalinhaCosmica.ESCALA, 0.7F * com.onipotencia.entity.GalinhaCosmica.ESCALA).fireImmune().clientTrackingRange(16)
                    .build("galinha_cosmica"));

    public static final net.neoforged.neoforge.registries.DeferredHolder<EntityType<?>, EntityType<com.onipotencia.entity.GalinhaCorrompida>> GALINHA_CORROMPIDA =
            ENTIDADES.register("galinha_corrompida", () -> EntityType.Builder.<com.onipotencia.entity.GalinhaCorrompida>of(com.onipotencia.entity.GalinhaCorrompida::new, MobCategory.MONSTER)
                    .sized(0.5F, 0.875F).clientTrackingRange(10).build("galinha_corrompida"));

    public static final net.neoforged.neoforge.registries.DeferredHolder<EntityType<?>, EntityType<com.onipotencia.entity.OvoCosmico>> OVO_COSMICO =
            ENTIDADES.register("ovo_cosmico", () -> EntityType.Builder.<com.onipotencia.entity.OvoCosmico>of(com.onipotencia.entity.OvoCosmico::new, MobCategory.MISC)
                    .sized(0.3F, 0.3F).clientTrackingRange(8).updateInterval(5).build("ovo_cosmico"));

    /** Os servos humanos: o Herobrine normal e o Steve do tamanho de um jogador. */
    public static final net.neoforged.neoforge.registries.DeferredHolder<EntityType<?>, EntityType<com.onipotencia.entity.ServoHumano>> HEROBRINE_NORMAL =
            ENTIDADES.register("herobrine", () -> EntityType.Builder.<com.onipotencia.entity.ServoHumano>of(com.onipotencia.entity.ServoHumano::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.8F).fireImmune().clientTrackingRange(10).build("herobrine"));
    public static final net.neoforged.neoforge.registries.DeferredHolder<EntityType<?>, EntityType<com.onipotencia.entity.ServoHumano>> STEVE_NORMAL =
            ENTIDADES.register("steve", () -> EntityType.Builder.<com.onipotencia.entity.ServoHumano>of(com.onipotencia.entity.ServoHumano::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.8F).clientTrackingRange(10).build("steve"));

    /** O que os chefes cósmicos põem no mundo para ser visto (meteoros, buraco negro, feixes, ondas...). */
    public static final net.neoforged.neoforge.registries.DeferredHolder<EntityType<?>, EntityType<com.onipotencia.entity.EfeitoCosmico>> EFEITO_COSMICO =
            ENTIDADES.register("efeito_cosmico", () -> EntityType.Builder.<com.onipotencia.entity.EfeitoCosmico>of(
                            com.onipotencia.entity.EfeitoCosmico::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .fireImmune()
                    .noSave()
                    .noSummon()
                    .clientTrackingRange(24)
                    .updateInterval(1)
                    .build("efeito_cosmico"));

    public static void atributos(EntityAttributeCreationEvent event) {
        event.put(HEROBRINE.get(), com.onipotencia.entity.HerobrineCosmico.atributos().build());
        event.put(WARDEN.get(), com.onipotencia.entity.WardenCosmico.atributos().build());
        event.put(STEVE_COSMICO.get(), com.onipotencia.entity.SteveCosmico.atributos().build());
        event.put(GALINHA_COSMICA.get(), com.onipotencia.entity.GalinhaCosmica.atributos().build());
        event.put(NOTCH_COSMICO.get(), com.onipotencia.entity.NotchCosmico.atributos().build());
        event.put(GALINHA_CORROMPIDA.get(), com.onipotencia.entity.GalinhaCorrompida.atributos().build());
        event.put(HEROBRINE_NORMAL.get(), com.onipotencia.entity.ServoHumano.atributosHerobrine().build());
        event.put(STEVE_NORMAL.get(), com.onipotencia.entity.ServoHumano.atributosSteve().build());
        event.put(CLONE.get(), Corpo.atributos().build());
        event.put(FILHO.get(), com.onipotencia.entity.FilhoAzathoth.atributos().build());
    }

    private ModEntities() {}
}
