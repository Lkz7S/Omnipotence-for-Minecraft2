package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Cliente -> servidor: o texto que o jogador escreveu e o idioma do jogo dele (ex: pt_br, en_us, es_es). */
public record DesejoPayload(String texto, String idioma) implements CustomPacketPayload {
    public static final Type<DesejoPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "desejo"));

    public static final StreamCodec<ByteBuf, DesejoPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(512), DesejoPayload::texto,
            ByteBufCodecs.stringUtf8(16), DesejoPayload::idioma,
            DesejoPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
