package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Servidor -> cliente: os axiomas da 10ª dimensão (leis físicas, sentido da gravidade, o que não existe). */
public record AxiomasPayload(int bits, int sentido, String naoExistem) implements CustomPacketPayload {
    public static final Type<AxiomasPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "axiomas"));

    public static final StreamCodec<FriendlyByteBuf, AxiomasPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.bits);
                buf.writeVarInt(p.sentido);
                buf.writeUtf(p.naoExistem, 262144);
            },
            buf -> new AxiomasPayload(buf.readVarInt(), buf.readVarInt(), buf.readUtf(262144)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
