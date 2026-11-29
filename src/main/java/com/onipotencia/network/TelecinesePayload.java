package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Cliente -> servidor: clique de atacar com a telecinese ligada (pegar, arremessar ou, agachado, soltar devagar). */
public record TelecinesePayload(boolean agachado) implements CustomPacketPayload {
    public static final Type<TelecinesePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "telecinese"));

    public static final StreamCodec<ByteBuf, TelecinesePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, TelecinesePayload::agachado,
            TelecinesePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
