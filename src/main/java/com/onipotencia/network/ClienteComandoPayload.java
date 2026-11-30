package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Servidor -> cliente: um aviso para a tela (abrir o Observatório da 11ª dimensão, a lista de entidades e de versões,
 * se a existência está pausada, recarregar o jogo no hot-swap).
 */
public record ClienteComandoPayload(String acao, String dados) implements CustomPacketPayload {
    public static final Type<ClienteComandoPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "cliente_comando"));

    public static final StreamCodec<FriendlyByteBuf, ClienteComandoPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeUtf(p.acao, 64);
                buf.writeUtf(p.dados, 262144);
            },
            buf -> new ClienteComandoPayload(buf.readUtf(64), buf.readUtf(262144)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
