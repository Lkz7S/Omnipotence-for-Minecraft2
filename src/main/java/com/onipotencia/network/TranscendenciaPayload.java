package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Servidor -> cliente: o que uma entidade transcendeu (bits de Transcendencia), para o cliente desenhar e agir certo. */
public record TranscendenciaPayload(int entidade, int leis) implements CustomPacketPayload {
    public static final Type<TranscendenciaPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "transcendencia"));

    public static final StreamCodec<ByteBuf, TranscendenciaPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TranscendenciaPayload::entidade,
            ByteBufCodecs.VAR_INT, TranscendenciaPayload::leis,
            TranscendenciaPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
