package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Servidor -> cliente: "pode abrir a tela de desejos" (só se o jogador for onipotente). */
public record AbrirTelaPayload() implements CustomPacketPayload {
    public static final AbrirTelaPayload INSTANCE = new AbrirTelaPayload();

    public static final Type<AbrirTelaPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "abrir_tela"));

    public static final StreamCodec<ByteBuf, AbrirTelaPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
