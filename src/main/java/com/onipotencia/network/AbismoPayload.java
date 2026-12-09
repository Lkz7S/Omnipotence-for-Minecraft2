package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Servidor -> cliente: o Yog-Sothoth chamou você.
 * RENASCER = a tela de morte fecha e o jogo pede para voltar à vida (o resto acontece quando você volta);
 * CHEGOU = você chegou ao domínio dele (qualquer tela de morte que sobrou fecha).
 */
public record AbismoPayload(byte acao) implements CustomPacketPayload {
    public static final byte RENASCER = 0;
    public static final byte CHEGOU = 1;
    /** Você está vivo no servidor: a tela de morte que ficou no cliente fecha. */
    public static final byte FECHAR = 2;

    public static final Type<AbismoPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "abismo"));

    public static final StreamCodec<ByteBuf, AbismoPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE, AbismoPayload::acao,
            AbismoPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
