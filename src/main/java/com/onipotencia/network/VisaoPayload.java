package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Servidor -> cliente: como o lugar era no ponto do círculo da 6ª dimensão onde você está (vazio = presente). */
public record VisaoPayload(long[] pos, int[] ids) implements CustomPacketPayload {
    public static final Type<VisaoPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "visao"));

    public static final StreamCodec<FriendlyByteBuf, VisaoPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeLongArray(p.pos);
                buf.writeVarIntArray(p.ids);
            },
            buf -> new VisaoPayload(buf.readLongArray(), buf.readVarIntArray()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
