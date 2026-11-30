package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Servidor -> cliente: onde Azathoth dorme neste mundo. Para cada um, 6 números: x, y, z, raio, semente e o tique
 * em que nasceu. Vai para todo mundo no mesmo mundo, a qualquer distância (ele é visto de muito longe).
 */
public record AzathothPayload(double[] dados) implements CustomPacketPayload {
    public static final Type<AzathothPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "azathoth"));

    public static final StreamCodec<FriendlyByteBuf, AzathothPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.dados.length);
                for (double d : p.dados) buf.writeDouble(d);
            },
            buf -> {
                int n = Math.min(buf.readVarInt(), 6 * 64);
                double[] d = new double[n];
                for (int i = 0; i < n; i++) d[i] = buf.readDouble();
                return new AzathothPayload(d);
            });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
