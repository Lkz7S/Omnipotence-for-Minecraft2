package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Cliente -> servidor: com velocidade imensurável, apertou W/A/S/D (frente e lado: -1, 0 ou 1). */
public record PiscarPayload(int frente, int lado) implements CustomPacketPayload {
    public static final Type<PiscarPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "piscar"));

    public static final StreamCodec<ByteBuf, PiscarPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, PiscarPayload::frente,
            ByteBufCodecs.VAR_INT, PiscarPayload::lado,
            PiscarPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
