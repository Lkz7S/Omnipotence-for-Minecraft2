package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Cliente -> servidor: o Onipotente clicou (botão de atacar) com a destruição ligada. */
public record GolpePayload() implements CustomPacketPayload {
    public static final GolpePayload INSTANCE = new GolpePayload();

    public static final Type<GolpePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "golpe"));

    public static final StreamCodec<ByteBuf, GolpePayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
