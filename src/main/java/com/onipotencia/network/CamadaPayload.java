package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Servidor -> cliente: blocos de uma camada (fatia de 4D/5D ou profundidade de 7D) desta dimensão.
 * ids = estado de bloco (-1 = o lugar volta a ser igual ao mundo de sempre). substituir = é a camada inteira.
 */
public record CamadaPayload(long chave, boolean ativa, boolean substituir, long[] pos, int[] ids) implements CustomPacketPayload {
    public static final Type<CamadaPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "camada"));

    public static final StreamCodec<FriendlyByteBuf, CamadaPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeLong(p.chave);
                buf.writeBoolean(p.ativa);
                buf.writeBoolean(p.substituir);
                buf.writeLongArray(p.pos);
                buf.writeVarIntArray(p.ids);
            },
            buf -> new CamadaPayload(buf.readLong(), buf.readBoolean(), buf.readBoolean(), buf.readLongArray(), buf.readVarIntArray()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
