package com.onipotencia;

import com.mojang.serialization.Codec;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Onipotencia.MODID);

    public static final Supplier<AttachmentType<EstadoOnipotente>> ESTADO = ATTACHMENTS.register("estado",
            () -> AttachmentType.builder(() -> EstadoOnipotente.MORTAL)
                    .serialize(EstadoOnipotente.CODEC)
                    .copyOnDeath()
                    .build());

    /** Dano do próprio golpe (0 = normal). */
    public static final Supplier<AttachmentType<Double>> FORCA = ATTACHMENTS.register("forca",
            () -> AttachmentType.builder(() -> 0.0).serialize(Codec.DOUBLE).copyOnDeath().build());

    /** Nível da força: 0 finito, 1 ∞, 2 transfinito, 3 Infinito Absoluto. */
    public static final Supplier<AttachmentType<Integer>> FORCA_NIVEL = ATTACHMENTS.register("forca_nivel",
            () -> AttachmentType.builder(() -> 0).serialize(Codec.INT).copyOnDeath().build());

    /** A força exatamente como foi pedida ("" = mostrar o número). */
    public static final Supplier<AttachmentType<String>> FORCA_TEXTO = ATTACHMENTS.register("forca_texto",
            () -> AttachmentType.builder(() -> "").serialize(Codec.STRING).copyOnDeath().build());

    /** Regeneração própria: corações por segundo (0 = desligada, ∞ = vida sempre cheia). */
    public static final Supplier<AttachmentType<Double>> REGENERACAO = ATTACHMENTS.register("regeneracao",
            () -> AttachmentType.builder(() -> 0.0).serialize(Codec.DOUBLE).copyOnDeath().build());

    /** A regeneração exatamente como foi pedida. */
    public static final Supplier<AttachmentType<String>> REGENERACAO_TEXTO = ATTACHMENTS.register("regeneracao_texto",
            () -> AttachmentType.builder(() -> "").serialize(Codec.STRING).copyOnDeath().build());

    /** Velocidade pedida em m/s (-1 = a normal do jogo). */
    public static final Supplier<AttachmentType<Double>> VELOCIDADE = ATTACHMENTS.register("velocidade",
            () -> AttachmentType.builder(() -> -1.0).serialize(Codec.DOUBLE).copyOnDeath().build());

    /** 0 = número, 1 = velocidade infinita, 2 = imensurável. */
    public static final Supplier<AttachmentType<Integer>> VELOCIDADE_NIVEL = ATTACHMENTS.register("velocidade_nivel",
            () -> AttachmentType.builder(() -> 0).serialize(Codec.INT).copyOnDeath().build());

    public static final Supplier<AttachmentType<String>> VELOCIDADE_TEXTO = ATTACHMENTS.register("velocidade_texto",
            () -> AttachmentType.builder(() -> "").serialize(Codec.STRING).copyOnDeath().build());

    /** O que esta criatura transcendeu (bits de Transcendencia). Salvo no NBT dela. */
    public static final Supplier<AttachmentType<Integer>> LEIS = ATTACHMENTS.register("leis",
            () -> AttachmentType.builder(() -> 0).serialize(Codec.INT).copyOnDeath().build());

    /** Quanto já se adaptou a cada tipo de ataque (0 a 1; 1 = transcendido). */
    public static final Supplier<AttachmentType<net.minecraft.nbt.CompoundTag>> ADAPTACOES = ATTACHMENTS.register("adaptacoes",
            () -> AttachmentType.builder(() -> new net.minecraft.nbt.CompoundTag()).serialize(net.minecraft.nbt.CompoundTag.CODEC)
                    .copyOnDeath().build());

    // ---- Dimensões espaciais acima da 3ª (4D a 9D). Ficam no NBT da entidade; outros mods podem ler. ----
    /** 4ª dimensão: o eixo W. */
    public static final Supplier<AttachmentType<Double>> W = ATTACHMENTS.register("w",
            () -> AttachmentType.builder(() -> 0.0).serialize(Codec.DOUBLE).build());
    /** 5ª dimensão: o eixo V. */
    public static final Supplier<AttachmentType<Double>> V = ATTACHMENTS.register("v",
            () -> AttachmentType.builder(() -> 0.0).serialize(Codec.DOUBLE).build());
    /** 6ª dimensão: a fase no círculo minúsculo (radianos). */
    public static final Supplier<AttachmentType<Double>> FASE = ATTACHMENTS.register("fase",
            () -> AttachmentType.builder(() -> 0.0).serialize(Codec.DOUBLE).build());
    /** 7ª dimensão: profundidade na esfera minúscula. */
    public static final Supplier<AttachmentType<Integer>> PROFUNDIDADE = ATTACHMENTS.register("profundidade",
            () -> AttachmentType.builder(() -> 0).serialize(Codec.INT).build());
    /** 8ª dimensão: vendo as representações. */
    public static final Supplier<AttachmentType<Boolean>> VISAO8 = ATTACHMENTS.register("visao8",
            () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).build());
    /** 9ª dimensão: na superposição de todas as possibilidades. */
    public static final Supplier<AttachmentType<Boolean>> SUPERPOSTO = ATTACHMENTS.register("superposto",
            () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).build());
    /** 10ª dimensão: sob os axiomas (outras leis do que é um bloco e da física). */
    public static final Supplier<AttachmentType<Boolean>> DEZ = ATTACHMENTS.register("dez",
            () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).build());
    /** 11ª dimensão: fora do mundo, observando. */
    public static final Supplier<AttachmentType<Boolean>> ONZE = ATTACHMENTS.register("onze",
            () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).build());
    /** Quantas dimensões o corpo tem (3 = um ser comum). */
    public static final Supplier<AttachmentType<Integer>> POSTO = ATTACHMENTS.register("posto",
            () -> AttachmentType.builder(() -> 3).serialize(Codec.INT).copyOnDeath().build());

    /** Raio da cratera que cada clique abre (0 = nenhuma). */
    public static final Supplier<AttachmentType<Double>> DESTRUICAO = ATTACHMENTS.register("destruicao",
            () -> AttachmentType.builder(() -> 0.0).serialize(Codec.DOUBLE).copyOnDeath().build());

    /** Empurrão (knockback) do próprio golpe (0 = normal). */
    public static final Supplier<AttachmentType<Double>> EMPURRAO = ATTACHMENTS.register("empurrao",
            () -> AttachmentType.builder(() -> 0.0).serialize(Codec.DOUBLE).copyOnDeath().build());

    /** Se a consciência do jogador está no corpo poderoso. */
    public static final Supplier<AttachmentType<Boolean>> NO_PODEROSO = ATTACHMENTS.register("no_poderoso",
            () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).copyOnDeath().build());

    public static EstadoOnipotente get(Player player) {
        return player.getData(ESTADO);
    }

    public static void set(Player player, EstadoOnipotente estado) {
        player.setData(ESTADO, estado);
    }

    private ModAttachments() {}
}
