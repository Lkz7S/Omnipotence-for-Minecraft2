package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Cliente -> servidor: o Onipotente mirou e clicou. tipo: 0 meteoro, 1 chuva de meteoros, 2 buraco negro.
 * tamanho: o diâmetro do meteoro (ou o raio do buraco negro); destruicao: o raio da cratera (ou o alcance da gravidade);
 * area: até onde o fogo vai; quantidade: quantos meteoros na chuva.
 */
public record MiraPayload(int tipo, double x, double y, double z, double tamanho, double destruicao, double area, int quantidade)
        implements CustomPacketPayload {
    public static final Type<MiraPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "mira"));

    public static final StreamCodec<FriendlyByteBuf, MiraPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.tipo);
                buf.writeDouble(p.x);
                buf.writeDouble(p.y);
                buf.writeDouble(p.z);
                buf.writeDouble(p.tamanho);
                buf.writeDouble(p.destruicao);
                buf.writeDouble(p.area);
                buf.writeVarInt(p.quantidade);
            },
            buf -> new MiraPayload(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readDouble(), buf.readDouble(), buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
