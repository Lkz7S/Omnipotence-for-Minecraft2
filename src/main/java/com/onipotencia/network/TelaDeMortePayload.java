package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Cliente -> servidor: uma tela de morte foi aberta por código de outro mod (não pelo jogo), ou continua aberta à força.
 * "quem" é a classe que abriu.
 */
public record TelaDeMortePayload(String quem) implements CustomPacketPayload {
    public static final Type<TelaDeMortePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "tela_de_morte"));

    public static final StreamCodec<ByteBuf, TelaDeMortePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(1024), TelaDeMortePayload::quem,
            TelaDeMortePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
