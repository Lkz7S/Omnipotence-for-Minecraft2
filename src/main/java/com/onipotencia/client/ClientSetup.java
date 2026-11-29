package com.onipotencia.client;

import com.onipotencia.network.PedirTelaPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Tecla de atalho do Infinito (padrão: I, dá pra trocar em Opções > Controles). */
public final class ClientSetup {
    public static final KeyMapping ABRIR_INFINITO =
            new KeyMapping("key.onipotencia.abrir", GLFW.GLFW_KEY_I, "key.categories.onipotencia");

    private ClientSetup() {}

    public static void init(IEventBus modEventBus) {
        modEventBus.addListener(ClientSetup::registrarTeclas);
        NeoForge.EVENT_BUS.addListener(ClientSetup::aoTick);
    }

    private static void registrarTeclas(RegisterKeyMappingsEvent event) {
        event.register(ABRIR_INFINITO);
    }

    private static void aoTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (ABRIR_INFINITO.consumeClick()) {
            if (mc.player != null && mc.screen == null) {
                // O servidor confere se você é onipotente e manda abrir a tela
                PacketDistributor.sendToServer(PedirTelaPayload.INSTANCE);
            }
        }
    }
}
