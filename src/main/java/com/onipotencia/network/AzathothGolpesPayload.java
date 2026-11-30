package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Servidor -> cliente: tentáculos que saíram de Azathoth atrás de comida. Para cada um, 5 números:
 * o ponto (x, y, z), o raio da mordida e o tique em que ele chega lá.
 */
public record AzathothGolpesPayload(double[] dados) implements CustomPacketPayload {
    public static final int CAMPOS = 5;

    public static final Type<AzathothGolpesPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "azathoth_golpes"));

    public static final StreamCodec<FriendlyByteBuf, AzathothGolpesPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.dados.length);
                for (double d : p.dados) buf.writeDouble(d);
            },
            buf -> {
                int n = buf.readVarInt();
                if (n < 0 || n > CAMPOS * 256) throw new IllegalArgumentException("golpes demais: " + n);
                double[] d = new double[n];
                for (int i = 0; i < n; i++) d[i] = buf.readDouble();
                return new AzathothGolpesPayload(d);
            });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
