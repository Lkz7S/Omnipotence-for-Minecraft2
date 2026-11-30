package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Servidor -> cliente: raios do Cetro para desenhar. Para cada raio, 9 números:
 * de onde (x, y, z), para onde (x, y, z), a semente (o mesmo raio em todos os clientes), o estilo e a espessura.
 * Estilos: 0 do céu ao chão (clarão e trovão), 1 arco entre dois pontos (corrente), 2 descarga saindo do cetro.
 */
public record RaioPayload(double[] dados) implements CustomPacketPayload {
    public static final int CAMPOS = 9;
    public static final int CEU = 0, ARCO = 1, DESCARGA = 2;

    public static final Type<RaioPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "raio"));

    public static final StreamCodec<FriendlyByteBuf, RaioPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.dados.length);
                for (double d : p.dados) buf.writeDouble(d);
            },
            buf -> {
                int n = buf.readVarInt();
                if (n < 0 || n > CAMPOS * 64) throw new IllegalArgumentException("raios demais: " + n);
                double[] d = new double[n];
                for (int i = 0; i < n; i++) d[i] = buf.readDouble();
                return new RaioPayload(d);
            });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
