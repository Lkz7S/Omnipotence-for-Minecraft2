package com.onipotencia.client;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Chamado pelos pacotes que o servidor manda. Só existe/roda no cliente. */
public final class ClientHooks {
    private ClientHooks() {}

    public static void abrirTela() {
        TelaDesejo.abrir();
    }

    public static void receber(Component mensagem) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof TelaDesejo tela) {
            tela.adicionar(mensagem);
        } else {
            TelaDesejo.registrar(mensagem);
            if (mc.player != null) mc.player.displayClientMessage(mensagem, false);
        }
    }
}
