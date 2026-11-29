package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Servidor -> cliente: poderes que o cliente precisa saber (alcance de ataque e atravessar paredes). */
public record SincPayload(double alcance, boolean atravessar) implements CustomPacketPayload {
    public static final Type<SincPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "sinc"));

    public static final StreamCodec<ByteBuf, SincPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, SincPayload::alcance,
            ByteBufCodecs.BOOL, SincPayload::atravessar,
            SincPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
