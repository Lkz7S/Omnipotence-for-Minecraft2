package com.onipotencia.network;

import com.onipotencia.Onipotencia;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Servidor -> cliente: você está (ou não) controlando Azathoth. Controlando, a tela fica preta: ele é cego. */
public record AzathothControlePayload(boolean ativo) implements CustomPacketPayload {
    public static final Type<AzathothControlePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "azathoth_controle"));

    public static final StreamCodec<ByteBuf, AzathothControlePayload> STREAM_CODEC =
            ByteBufCodecs.BOOL.map(AzathothControlePayload::new, AzathothControlePayload::ativo);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
