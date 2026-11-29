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
