package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Cliente -> servidor: o jogador apertou a tecla do Infinito. */
public record PedirTelaPayload() implements CustomPacketPayload {
    public static final PedirTelaPayload INSTANCE = new PedirTelaPayload();

    public static final Type<PedirTelaPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "pedir_tela"));

    public static final StreamCodec<ByteBuf, PedirTelaPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
