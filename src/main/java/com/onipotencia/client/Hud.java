package com.onipotencia.client;

import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Esconder um pedaço da tela (corações, mira...) sem deixar o "Pre" sem o "Post".
 *
 * Quando um RenderGuiLayerEvent.Pre é cancelado, o Post daquele pedaço não é mandado. Há mods que contam os Pre e os
 * Post e, quando sobram muitos Pre sem Post, acham que "um mod ruim está falhando" e desligam os eventos dos outros mods
 * (a tecla I, o dano das armas, tudo da Onipotência). Os corações viram o ESTADO quando você é inclassificável (o
 * "transcender tudo"), e isso cancelava o Pre a cada quadro.
 *
 * Aqui o pedaço é cancelado e o Post é mandado mesmo assim (o nosso desenho fez o papel dele), então as contas fecham.
 */
public final class Hud {
    private Hud() {}

    public static void esconder(RenderGuiLayerEvent.Pre event) {
        event.setCanceled(true);
        try {
            NeoForge.EVENT_BUS.post(new RenderGuiLayerEvent.Post(event.getGuiGraphics(), event.getPartialTick(), event.getName(), event.getLayer()));
        } catch (Throwable ignored) {
            // nunca derrubar o desenho da tela por causa disto
        }
    }
}
