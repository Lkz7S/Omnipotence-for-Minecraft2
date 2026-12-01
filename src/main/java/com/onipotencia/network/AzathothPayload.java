package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Servidor -> cliente: onde Azathoth dorme neste mundo. Para cada um, 13 números: x, y, z, raio, semente, o tique
 * em que nasceu, para onde ele olha, o tique em que começou a acordar (-1 = dormindo) e a velocidade (o cliente anda
 * com ela entre um pacote e outro, sem trancos).
 * Vai para todo mundo no mesmo mundo, a qualquer distância.
 */
public record AzathothPayload(double[] dados) implements CustomPacketPayload {
    /** Números por Azathoth: x, y, z, raio, semente, nascimento, o eixo (3), o despertar e a velocidade (3). */
    public static final int CAMPOS = 13;

    public static final Type<AzathothPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "azathoth"));

    public static final StreamCodec<FriendlyByteBuf, AzathothPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.dados.length);
                for (double d : p.dados) buf.writeDouble(d);
            },
            buf -> {
                int n = Math.min(buf.readVarInt(), CAMPOS * 64);
                double[] d = new double[n];
                for (int i = 0; i < n; i++) d[i] = buf.readDouble();
                return new AzathothPayload(d);
            });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
