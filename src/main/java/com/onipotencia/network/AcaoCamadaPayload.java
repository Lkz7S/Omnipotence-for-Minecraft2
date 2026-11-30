package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Cliente -> servidor: quebrar, colocar ou colapsar um bloco na camada da realidade onde você está
 * (noutra fatia, profundidade ou na superposição da 9ª dimensão).
 */
public record AcaoCamadaPayload(int acao, long pos, int face, boolean principal, int estado) implements CustomPacketPayload {
    public static final int QUEBRAR = 0, COLOCAR = 1, COLAPSAR = 2;

    public static final Type<AcaoCamadaPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "acao_camada"));

    public static final StreamCodec<FriendlyByteBuf, AcaoCamadaPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.acao);
                buf.writeLong(p.pos);
                buf.writeVarInt(p.face);
                buf.writeBoolean(p.principal);
                buf.writeVarInt(p.estado);
            },
            buf -> new AcaoCamadaPayload(buf.readVarInt(), buf.readLong(), buf.readVarInt(), buf.readBoolean(), buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
