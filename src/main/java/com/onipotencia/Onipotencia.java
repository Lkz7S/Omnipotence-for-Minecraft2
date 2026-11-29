package com.onipotencia;

import com.onipotencia.client.ClientHooks;
import com.onipotencia.client.ClientSetup;
import com.onipotencia.item.InfinitoItem;
import com.onipotencia.network.AbrirTelaPayload;
import com.onipotencia.network.DesejoPayload;
import com.onipotencia.network.PedirTelaPayload;
import com.onipotencia.network.RespostaPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@Mod(Onipotencia.MODID)
public class Onipotencia {
    public static final String MODID = "onipotencia";

    public Onipotencia(IEventBus modEventBus, ModContainer modContainer) {
        ModItems.ITEMS.register(modEventBus);
        ModCreativeTabs.TABS.register(modEventBus);
        ModAttachments.ATTACHMENTS.register(modEventBus);
        modEventBus.addListener(Onipotencia::registrarPacotes);

        // Eventos do jogo (poderes do Onipotente e da Coroa)
        NeoForge.EVENT_BUS.register(OnipotenciaEvents.class);

        // Só no cliente: tecla de atalho do Infinito
        if (FMLEnvironment.dist.isClient()) {
            ClientSetup.init(modEventBus);
        }
    }

    private static void registrarPacotes(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("2");

        // Cliente -> servidor: um desejo
        registrar.playToServer(DesejoPayload.TYPE, DesejoPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer sp) {
                        Desejos.processar(sp, payload.texto());
                    }
                }));

        // Cliente -> servidor: apertou a tecla do Infinito
        registrar.playToServer(PedirTelaPayload.TYPE, PedirTelaPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer sp) {
                        InfinitoItem.tentarAbrir(sp);
                    }
                }));

        // Servidor -> cliente (só executam no cliente)
        registrar.playToClient(AbrirTelaPayload.TYPE, AbrirTelaPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> ClientHooks.abrirTela()));
        registrar.playToClient(RespostaPayload.TYPE, RespostaPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> ClientHooks.receber(payload.mensagem())));
    }
}
