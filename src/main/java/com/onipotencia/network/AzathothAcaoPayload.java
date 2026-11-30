package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Cliente -> servidor: o que o Onipotente quer que Azathoth faça.
 * acao: 0 controlar/soltar (tecla), 1 mover (frente, lado, subir de -1 a 1; correr), 2 devorar ao acaso, 3 acordar, 4 soltar.
 */
public record AzathothAcaoPayload(int acao, float frente, float lado, float subir, boolean correr) implements CustomPacketPayload {
    public static final Type<AzathothAcaoPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "azathoth_acao"));

    public static final StreamCodec<FriendlyByteBuf, AzathothAcaoPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.acao);
                buf.writeFloat(p.frente);
                buf.writeFloat(p.lado);
                buf.writeFloat(p.subir);
                buf.writeBoolean(p.correr);
            },
            buf -> new AzathothAcaoPayload(buf.readVarInt(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readBoolean()));

    public static AzathothAcaoPayload so(int acao) {
        return new AzathothAcaoPayload(acao, 0, 0, 0, false);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
