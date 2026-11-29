package com.onipotencia;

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

    public static EstadoOnipotente get(Player player) {
        return player.getData(ESTADO);
    }

    public static void set(Player player, EstadoOnipotente estado) {
        player.setData(ESTADO, estado);
    }

    private ModAttachments() {}
}
