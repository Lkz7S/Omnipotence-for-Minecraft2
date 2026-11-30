package com.onipotencia.network;

import com.onipotencia.Coordenadas;
import com.onipotencia.Onipotencia;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Servidor -> cliente: onde uma entidade está além das 3 dimensões. */
public record CoordenadasPayload(int entidade, double w, double v, double fase, int prof, boolean superposto, boolean visao8,
                                 int posto, boolean dez, boolean onze) implements CustomPacketPayload {
    public static final Type<CoordenadasPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "coordenadas"));

    public static final StreamCodec<FriendlyByteBuf, CoordenadasPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.entidade);
                buf.writeDouble(p.w);
                buf.writeDouble(p.v);
                buf.writeDouble(p.fase);
                buf.writeVarInt(p.prof);
                buf.writeBoolean(p.superposto);
                buf.writeBoolean(p.visao8);
                buf.writeVarInt(p.posto);
                buf.writeBoolean(p.dez);
                buf.writeBoolean(p.onze);
            },
            buf -> new CoordenadasPayload(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readVarInt(),
                    buf.readBoolean(), buf.readBoolean(), buf.readVarInt(), buf.readBoolean(), buf.readBoolean()));

    public static CoordenadasPayload de(int id, Coordenadas c) {
        return c == null ? new CoordenadasPayload(id, 0, 0, 0, 0, false, false, 3, false, false)
                : new CoordenadasPayload(id, c.w, c.v, c.fase, c.prof, c.superposto, c.visao8, c.posto, c.dez, c.onze);
    }

    public Coordenadas coordenadas() {
        Coordenadas c = new Coordenadas();
        c.w = w;
        c.v = v;
        c.fase = fase;
        c.prof = prof;
        c.superposto = superposto;
        c.visao8 = visao8;
        c.posto = posto;
        c.dez = dez;
        c.onze = onze;
        return c;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
