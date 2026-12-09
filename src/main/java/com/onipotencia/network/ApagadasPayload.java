package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** Servidor -> cliente: o que o Yog-Sothoth apagou do seu destino (o cliente usa para barrar telas de morte forçadas). */
public record ApagadasPayload(List<String> lista) implements CustomPacketPayload {
    public static final Type<ApagadasPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "apagadas"));

    public static final StreamCodec<ByteBuf, ApagadasPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(1024).apply(ByteBufCodecs.list(4096)), ApagadasPayload::lista,
            ApagadasPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
