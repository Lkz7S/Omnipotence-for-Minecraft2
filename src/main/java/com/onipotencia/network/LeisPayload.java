package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Servidor -> cliente: as leis do mundo (o cliente precisa delas para prever a física e não mostrar o que não pode). */
public record LeisPayload(int regras, float gravidade, int modo, double cx, double cy, double cz, double raio, boolean isento,
                          boolean observador, int[] proibidos) implements CustomPacketPayload {
    public static final Type<LeisPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "leis"));

    public static final StreamCodec<FriendlyByteBuf, LeisPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.regras);
                buf.writeFloat(p.gravidade);
                buf.writeVarInt(p.modo);
                buf.writeDouble(p.cx);
                buf.writeDouble(p.cy);
                buf.writeDouble(p.cz);
                buf.writeDouble(p.raio);
                buf.writeBoolean(p.isento);
                buf.writeBoolean(p.observador);
                buf.writeVarIntArray(p.proibidos);
            },
            buf -> new LeisPayload(buf.readVarInt(), buf.readFloat(), buf.readVarInt(), buf.readDouble(), buf.readDouble(),
                    buf.readDouble(), buf.readDouble(), buf.readBoolean(), buf.readBoolean(), buf.readVarIntArray()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
