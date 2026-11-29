package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Servidor -> cliente: a hitbox de uma entidade foi multiplicada (1 = normal) e a altura dela (1 = normal). */
public record HitboxPayload(int entidade, float multiplicador, float altura) implements CustomPacketPayload {
    public static final Type<HitboxPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "hitbox"));

    public static final StreamCodec<ByteBuf, HitboxPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, HitboxPayload::entidade,
            ByteBufCodecs.FLOAT, HitboxPayload::multiplicador,
            ByteBufCodecs.FLOAT, HitboxPayload::altura,
            HitboxPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
