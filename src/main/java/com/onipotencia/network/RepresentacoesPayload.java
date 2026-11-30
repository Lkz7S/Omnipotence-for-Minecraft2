package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Servidor -> cliente: a tabela da 8ª dimensão. tipos = ids de bloco; pos = lugares desta dimensão.
 * dados = 5 números por representação (aparência, som, colisão, drop, número).
 */
public record RepresentacoesPayload(int[] tipos, int[] dadosTipos, long[] pos, int[] dadosPos) implements CustomPacketPayload {
    public static final Type<RepresentacoesPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "representacoes"));

    public static final StreamCodec<FriendlyByteBuf, RepresentacoesPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarIntArray(p.tipos);
                buf.writeVarIntArray(p.dadosTipos);
                buf.writeLongArray(p.pos);
                buf.writeVarIntArray(p.dadosPos);
            },
            buf -> new RepresentacoesPayload(buf.readVarIntArray(), buf.readVarIntArray(), buf.readLongArray(), buf.readVarIntArray()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
