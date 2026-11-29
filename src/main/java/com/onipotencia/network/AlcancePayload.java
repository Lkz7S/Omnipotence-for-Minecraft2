package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Servidor -> cliente: o alcance de ataque do Onipotente (0 = normal, pode ser infinito). */
public record AlcancePayload(double alcance) implements CustomPacketPayload {
    public static final Type<AlcancePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "alcance"));

    public static final StreamCodec<ByteBuf, AlcancePayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.DOUBLE, AlcancePayload::alcance, AlcancePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
