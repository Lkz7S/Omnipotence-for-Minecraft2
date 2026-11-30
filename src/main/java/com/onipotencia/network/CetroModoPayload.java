package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Cliente -> servidor: a tecla do Cetro foi apertada (troca o jeito de mandar raios). */
public record CetroModoPayload() implements CustomPacketPayload {
    public static final CetroModoPayload INSTANCE = new CetroModoPayload();

    public static final Type<CetroModoPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "cetro_modo"));

    public static final StreamCodec<ByteBuf, CetroModoPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
