package com.onipotencia;

import com.onipotencia.client.ClientHooks;
import com.onipotencia.client.ClientSetup;
import com.onipotencia.item.InfinitoItem;
import com.onipotencia.network.AbrirTelaPayload;
import com.onipotencia.network.AtacarPayload;
import com.onipotencia.network.DesejoPayload;
import com.onipotencia.network.GolpePayload;
import com.onipotencia.network.HitboxPayload;
import com.onipotencia.network.PedirTelaPayload;
import com.onipotencia.network.RespostaPayload;
import com.onipotencia.network.SincPayload;
import com.onipotencia.network.TelecinesePayload;
import com.onipotencia.network.PiscarPayload;
import com.onipotencia.network.TranscendenciaPayload;
import com.onipotencia.network.AcaoCamadaPayload;
import com.onipotencia.network.CamadaPayload;
import com.onipotencia.network.CoordenadasPayload;
import com.onipotencia.network.AxiomasPayload;
import com.onipotencia.network.AzathothPayload;
import com.onipotencia.network.ClienteComandoPayload;
import com.onipotencia.network.LeisPayload;
import com.onipotencia.network.RepresentacoesPayload;
import com.onipotencia.network.VisaoPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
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
    public static final String VERSAO = "1.20";

    public Onipotencia(IEventBus modEventBus, ModContainer modContainer) {
        ModItems.ITEMS.register(modEventBus);
        ModCreativeTabs.TABS.register(modEventBus);
        ModAttachments.ATTACHMENTS.register(modEventBus);
        Mundos.GERADORES.register(modEventBus);
        ModBlocks.BLOCOS.register(modEventBus);
        ModEntities.ENTIDADES.register(modEventBus);
        modEventBus.addListener(ModEntities::atributos);
        modEventBus.addListener(Onipotencia::registrarPacotes);

        // Eventos do jogo
        NeoForge.EVENT_BUS.register(OnipotenciaEvents.class);
        NeoForge.EVENT_BUS.register(TempoParado.class);
        NeoForge.EVENT_BUS.register(Maldicoes.class);
        NeoForge.EVENT_BUS.register(Existencia.class);
        NeoForge.EVENT_BUS.register(Dimensoes.class);
        NeoForge.EVENT_BUS.register(Comportamentos.class);
        NeoForge.EVENT_BUS.register(Controle.class);
        NeoForge.EVENT_BUS.register(Corpos.class);
        NeoForge.EVENT_BUS.register(Portais.class);
        NeoForge.EVENT_BUS.register(Encantos.class);
        NeoForge.EVENT_BUS.register(Catastrofes.class);
        NeoForge.EVENT_BUS.register(Apocalipse.class);
        NeoForge.EVENT_BUS.register(Blindagem.class);
        NeoForge.EVENT_BUS.register(Aniquilacao.class);
        NeoForge.EVENT_BUS.register(Regeneracao.class);
        NeoForge.EVENT_BUS.register(Meteoros.class);
        NeoForge.EVENT_BUS.register(Telecinese.class);
        NeoForge.EVENT_BUS.register(Transcendencia.class);
        NeoForge.EVENT_BUS.register(Hiperespaco.class);
        NeoForge.EVENT_BUS.register(Leis.class);
        NeoForge.EVENT_BUS.register(Transmutacao.class);
        NeoForge.EVENT_BUS.register(Axiomas.class);
        NeoForge.EVENT_BUS.register(Onze.class);
        NeoForge.EVENT_BUS.register(Versoes.class);
        NeoForge.EVENT_BUS.register(Mundos.class);
        NeoForge.EVENT_BUS.register(Planos.class);
        NeoForge.EVENT_BUS.register(Azathoth.class);
        NeoForge.EVENT_BUS.register(AzathothControle.class);
        NeoForge.EVENT_BUS.register(Fim.class);
        NeoForge.EVENT_BUS.register(Unico.class);
        NeoForge.EVENT_BUS.register(Raios.class);
        NeoForge.EVENT_BUS.register(Reconstrucao.class);
        NeoForge.EVENT_BUS.register(RaioX.class);
        NeoForge.EVENT_BUS.register(Metamorfose.class);

        // Tira o limite de 2048 do dano (e de armadura)
        Limites.elevar();

        // Só no cliente: tecla do Infinito, alcance longo, tela roxa do tempo parado, descrição do dano
        if (FMLEnvironment.dist.isClient()) {
            ClientSetup.init(modEventBus);
        }
    }

    private static void registrarPacotes(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("14");

        // ---- Cliente -> servidor ----
        registrar.playToServer(DesejoPayload.TYPE, DesejoPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer sp) {
                        Desejos.processar(sp, payload.texto(), payload.idioma());
                    }
                }));

        registrar.playToServer(PedirTelaPayload.TYPE, PedirTelaPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer sp) {
                        InfinitoItem.tentarAbrir(sp);
                    }
                }));

        registrar.playToServer(PiscarPayload.TYPE, PiscarPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer sp) Velocidades.piscar(sp, payload.frente(), payload.lado());
                }));
        registrar.playToClient(TranscendenciaPayload.TYPE, TranscendenciaPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> ClientHooks.transcendencia(payload.entidade(), payload.leis())));
        registrar.playToServer(AcaoCamadaPayload.TYPE, AcaoCamadaPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer sp) Hiperespaco.acao(sp, payload);
                }));
        registrar.playToClient(CoordenadasPayload.TYPE, CoordenadasPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> com.onipotencia.client.ClienteHiper.coordenadas(payload)));
        registrar.playToClient(CamadaPayload.TYPE, CamadaPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> com.onipotencia.client.ClienteHiper.camada(payload)));
        registrar.playToClient(VisaoPayload.TYPE, VisaoPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> com.onipotencia.client.ClienteHiper.visao(payload)));
        registrar.playToClient(RepresentacoesPayload.TYPE, RepresentacoesPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> com.onipotencia.client.ClienteHiper.representacoes(payload)));
        registrar.playToClient(AzathothPayload.TYPE, AzathothPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> com.onipotencia.client.AzathothCliente.receber(payload)));
        registrar.playToClient(com.onipotencia.network.AzathothGolpesPayload.TYPE, com.onipotencia.network.AzathothGolpesPayload.STREAM_CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> com.onipotencia.client.AzathothCliente.receberGolpes(payload)));
        registrar.playToClient(com.onipotencia.network.AzathothControlePayload.TYPE, com.onipotencia.network.AzathothControlePayload.STREAM_CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> com.onipotencia.client.ControleCliente.definir(payload.ativo())));
        registrar.playToClient(com.onipotencia.network.RaioPayload.TYPE, com.onipotencia.network.RaioPayload.STREAM_CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> com.onipotencia.client.RaiosCliente.receber(payload)));
        registrar.playToServer(com.onipotencia.network.MiraPayload.TYPE, com.onipotencia.network.MiraPayload.STREAM_CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer sp) Mira.disparar(sp, payload);
                }));
        registrar.playToServer(com.onipotencia.network.AzathothAcaoPayload.TYPE, com.onipotencia.network.AzathothAcaoPayload.STREAM_CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer sp) AzathothControle.acao(sp, payload);
                }));
        registrar.playToServer(com.onipotencia.network.CetroModoPayload.TYPE, com.onipotencia.network.CetroModoPayload.STREAM_CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer sp) Raios.trocarModo(sp);
                }));
        registrar.playToClient(AxiomasPayload.TYPE, AxiomasPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> com.onipotencia.client.ClienteHiper.axiomas(payload)));
        registrar.playToClient(ClienteComandoPayload.TYPE, ClienteComandoPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> com.onipotencia.client.TelaObservatorio.receber(payload)));
        registrar.playToClient(LeisPayload.TYPE, LeisPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> Leis.receber(payload)));
        registrar.playToServer(TelecinesePayload.TYPE, TelecinesePayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer sp) Telecinese.clique(sp, payload.agachado());
                }));
        registrar.playToServer(GolpePayload.TYPE, GolpePayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer sp) Golpe.golpear(sp);
                }));

        registrar.playToServer(AtacarPayload.TYPE, AtacarPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> {
                    if (!(ctx.player() instanceof ServerPlayer sp)) return;
                    EstadoOnipotente e = ModAttachments.get(sp);
                    if (!e.onipotente() || e.alcance() <= 0) return;
                    Entity alvo = sp.serverLevel().getEntity(payload.entidade());
                    if (alvo == null || alvo == sp || !alvo.isAlive()) return;
                    if (sp.distanceTo(alvo) > e.alcance() + 8.0) return;
                    sp.attack(alvo);
                    sp.swing(InteractionHand.MAIN_HAND, true);
                }));

        // ---- Servidor -> cliente (só executam no cliente) ----
        registrar.playToClient(AbrirTelaPayload.TYPE, AbrirTelaPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> ClientHooks.abrirTela()));
        registrar.playToClient(RespostaPayload.TYPE, RespostaPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> ClientHooks.receber(payload.mensagem())));
        registrar.playToClient(SincPayload.TYPE, SincPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> ClientHooks.sincronizar(payload.alcance(), payload.atravessar(), payload.destruicao(), payload.telecinese(),
                        payload.imensuravel())));
        registrar.playToClient(HitboxPayload.TYPE, HitboxPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> ClientHooks.definirHitbox(payload.entidade(), payload.multiplicador(), payload.altura())));
    }
}
