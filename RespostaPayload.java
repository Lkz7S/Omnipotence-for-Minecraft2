package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Servidor -> cliente: resposta do Infinito, mostrada dentro da tela de desejos. */
public record RespostaPayload(Component mensagem) implements CustomPacketPayload {
    public static final Type<RespostaPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "resposta"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RespostaPayload> STREAM_CODEC =
            StreamCodec.composite(ComponentSerialization.STREAM_CODEC, RespostaPayload::mensagem, RespostaPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
