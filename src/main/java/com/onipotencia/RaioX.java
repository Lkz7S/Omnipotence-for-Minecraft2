package com.onipotencia;

import com.onipotencia.network.ClienteComandoPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Raio X: o Onipotente vê só os minérios e a bedrock (o resto do terreno some da tela dele). O desenho é todo do cliente
 * (client/XRay); aqui só liga, desliga e lembra (continua ligado depois de sair e entrar no mundo).
 */
public final class RaioX {
    private RaioX() {}

    private static final String TAG = "onipotencia_xray";

    static void comando(ServerPlayer p, Desejos.Pedido d) {
        boolean ligar = d.ligar() && !d.tem(" deslig", " tira ", " tire ", " tirar ", " remov", " off", " apag", " quit", " desactiv",
                " disable", " sem raio", " sin rayo");
        p.getPersistentData().putBoolean(TAG, ligar);
        PacketDistributor.sendToPlayer(p, new ClienteComandoPayload("xray", ligar ? "1" : "0"));
        Desejos.ok(p, ligar ? "xray_on" : "xray_off");
    }

    @SubscribeEvent
    public static void aoEntrar(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && p.getPersistentData().getBoolean(TAG)) {
            PacketDistributor.sendToPlayer(p, new ClienteComandoPayload("xray", "1"));
        }
    }

    @SubscribeEvent
    public static void aoRenascer(PlayerEvent.Clone event) {
        if (event.getOriginal().getPersistentData().getBoolean(TAG)) event.getEntity().getPersistentData().putBoolean(TAG, true);
    }
}
