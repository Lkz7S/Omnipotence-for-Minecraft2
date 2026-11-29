package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Cliente -> servidor: o Onipotente bateu numa criatura longe demais para o alcance normal. */
public record AtacarPayload(int entidade) implements CustomPacketPayload {
    public static final Type<AtacarPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "atacar"));

    public static final StreamCodec<ByteBuf, AtacarPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, AtacarPayload::entidade, AtacarPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
