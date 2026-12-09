package com.onipotencia.client;

import com.onipotencia.Desejos;
import com.onipotencia.Encantos;
import com.onipotencia.Numeros;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.enchantment.Enchantment;
import com.onipotencia.Onipotencia;
import com.onipotencia.Poderes;
import com.onipotencia.network.DesejoPayload;
import com.onipotencia.network.AtacarPayload;
import com.onipotencia.network.GolpePayload;
import com.onipotencia.network.TelecinesePayload;
import com.onipotencia.ModBlocks;
import com.onipotencia.ModEntities;
import com.onipotencia.block.PortalBlock;
import com.onipotencia.network.PedirTelaPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Coisas que só existem no cliente:
 * - Tecla I abre o Infinito
 * - Alcance gigante: bater em criaturas longe (além dos 64 blocos que o Minecraft permite)
 * - Tela levemente roxa enquanto o tempo está parado
 * - Mostrar o dano personalizado na descrição do item
 * - Tecla Z: controlar Azathoth (ControleCliente); tecla V com o Cetro na mão: o jeito de mandar raios (RaiosCliente)
 */
public final class ClientSetup {
    public static final KeyMapping ABRIR_INFINITO =
            new KeyMapping("key.onipotencia.abrir", GLFW.GLFW_KEY_I, "key.categories.onipotencia");
    /** 4ª dimensão: "ana" (W+1) e "kata" (W-1) */
    public static final KeyMapping ANA =
            new KeyMapping("key.onipotencia.ana", GLFW.GLFW_KEY_Y, "key.categories.onipotencia");
    public static final KeyMapping KATA =
            new KeyMapping("key.onipotencia.kata", GLFW.GLFW_KEY_H, "key.categories.onipotencia");
    /** 5ª dimensão: o eixo V. */
    public static final KeyMapping V_MAIS =
            new KeyMapping("key.onipotencia.v_mais", GLFW.GLFW_KEY_U, "key.categories.onipotencia");
    public static final KeyMapping V_MENOS =
            new KeyMapping("key.onipotencia.v_menos", GLFW.GLFW_KEY_J, "key.categories.onipotencia");
    /** 6ª dimensão: girar no círculo (agachado: para trás). */
    public static final KeyMapping GIRAR =
            new KeyMapping("key.onipotencia.girar", GLFW.GLFW_KEY_R, "key.categories.onipotencia");
    /** 7ª dimensão: mergulhar na esfera (agachado: emergir). */
    public static final KeyMapping MERGULHAR =
            new KeyMapping("key.onipotencia.mergulhar", GLFW.GLFW_KEY_G, "key.categories.onipotencia");

    /** 11ª dimensão: abrir o Observatório (só quando você está fora do mundo). */
    public static final KeyMapping OBSERVATORIO =
            new KeyMapping("key.onipotencia.observatorio", GLFW.GLFW_KEY_O, "key.categories.onipotencia");

    private ClientSetup() {}

    public static void init(IEventBus modEventBus) {
        modEventBus.addListener(ClientSetup::registrarTeclas);
        modEventBus.addListener(ClientSetup::registrarRenderizadores);
        modEventBus.addListener(ClientSetup::registrarCores);
        modEventBus.addListener(ClientSetup::registrarCeus);
        NeoForge.EVENT_BUS.addListener(ClientSetup::aoTick);
        NeoForge.EVENT_BUS.addListener(ClientSetup::aoAtacar);
        NeoForge.EVENT_BUS.addListener(ClientSetup::aoDesenharHud);
        NeoForge.EVENT_BUS.addListener(ClientSetup::aoMostrarDescricao);
        com.onipotencia.Vigia.registrar(EfeitosEspaco.class);
        com.onipotencia.Vigia.registrar(Lente.class);
        com.onipotencia.Vigia.registrar(Transcendentes.class);
        com.onipotencia.Vigia.registrar(ClienteHiper.class);
        com.onipotencia.Vigia.registrar(TelaDimensional.class);
        com.onipotencia.Vigia.registrar(Atmosfera.class);
        com.onipotencia.Vigia.registrar(Cameras.class);
        com.onipotencia.Vigia.registrar(AzathothCliente.class);
        com.onipotencia.Vigia.registrar(ControleCliente.class);
        com.onipotencia.Vigia.registrar(RaiosCliente.class);
        com.onipotencia.Vigia.registrar(XRay.class);
        com.onipotencia.Vigia.registrar(MiraCliente.class);
        com.onipotencia.Vigia.registrar(Metamorfoses.class);
        com.onipotencia.Vigia.registrar(AbismoCliente.class);
        com.onipotencia.Vigia.registrar(BarraChefe.class);
        NeoForge.EVENT_BUS.addListener(ClientSetup::aoSair);
        ClienteHiper.instalar();
    }

    // ---- Aviso: outro mod mexeu na Onipotência (uma vez por mundo) ----

    private static boolean avisouGanchos = false;
    private static int eventosAvisados = 0;

    private static Component culpado() {
        return com.onipotencia.Vigia.pig2() ? Component.literal("Pig2 (pig2mod)")
                : Component.translatable("onipotencia.aviso.outro_mod");
    }

    private static void avisarSabotagem(Minecraft mc) {
        if (mc.player == null) return;
        int ganchos = com.onipotencia.Vigia.ganchosDevolvidos();
        if (!avisouGanchos && ganchos > 0 && mc.player.tickCount > 40) {
            avisouGanchos = true;
            mc.player.displayClientMessage(Component.translatable("onipotencia.aviso.ganchos", culpado(), ganchos)
                    .withStyle(ChatFormatting.GOLD), false);
        }
        int d = com.onipotencia.Vigia.devolucoes;
        if (d > eventosAvisados) {
            if (eventosAvisados == 0) {
                mc.player.displayClientMessage(Component.translatable("onipotencia.aviso.eventos", culpado())
                        .withStyle(ChatFormatting.GOLD), false);
            }
            eventosAvisados = d;
        }
    }

    private static void aoSair(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        avisouGanchos = false;
        eventosAvisados = 0;
        com.onipotencia.Vigia.devolucoes = 0;
        ClienteHiper.esquecer();
        AzathothCliente.esquecer();
        ControleCliente.esquecer();
        RaiosCliente.esquecer();
        XRay.esquecer();
        MiraCliente.esquecer();
        Metamorfoses.esquecer();
        if (Minecraft.getInstance().getSingleplayerServer() == null) {
            com.onipotencia.Leis.esquecer();
            com.onipotencia.Axiomas.esquecer();
        }
    }

    /** O "céu" das dimensões sem céu (ponto, linha, plano, 4ª e o lado de fora): só a cor de fundo, sem sol, lua ou nuvens. */
    private static void registrarCeus(net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent event) {
        event.register(Cameras.EFEITO_VAZIO, new Cameras.EfeitoVazio());
        event.register(AbismoCliente.EFEITO, new AbismoCliente.EfeitoAbismo());
    }

    private static void registrarTeclas(RegisterKeyMappingsEvent event) {
        event.register(ABRIR_INFINITO);
        event.register(ANA);
        event.register(KATA);
        event.register(V_MAIS);
        event.register(V_MENOS);
        event.register(GIRAR);
        event.register(MERGULHAR);
        event.register(OBSERVATORIO);
        event.register(ControleCliente.TECLA);
        event.register(ControleCliente.OLHOS);
        event.register(RaiosCliente.TECLA_MODO);
    }

    private static void registrarRenderizadores(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.CLONE.get(), CorpoRenderer::new);
        event.registerEntityRenderer(ModEntities.BURACO_NEGRO.get(), BuracoNegroRenderer::new);
        event.registerEntityRenderer(ModEntities.METEORO.get(), MeteoroRenderer::new);
        event.registerEntityRenderer(ModEntities.TSUNAMI.get(), TsunamiRenderer::new);
        event.registerEntityRenderer(ModEntities.ESTRELA.get(), EstrelaRenderer::new);
        event.registerEntityRenderer(ModEntities.AZATHOTH.get(), CoracaoRenderer::new);
        event.registerEntityRenderer(ModEntities.FILHO.get(), FilhoRenderer::new);
        event.registerEntityRenderer(ModEntities.HEROBRINE.get(), HerobrineCosmicoRenderer::new);
        event.registerEntityRenderer(ModEntities.WARDEN.get(), WardenCosmicoRenderer::new);
        event.registerEntityRenderer(ModEntities.EFEITO_COSMICO.get(), EfeitoCosmicoRenderer::new);
        event.registerEntityRenderer(ModEntities.STEVE_COSMICO.get(), SteveCosmicoRenderer::new);
        event.registerEntityRenderer(ModEntities.NOTCH_COSMICO.get(), NotchCosmicoRenderer::new);
        event.registerEntityRenderer(ModEntities.GALINHA_COSMICA.get(), GalinhasRenderer.Cosmica::new);
        event.registerEntityRenderer(ModEntities.GALINHA_CORROMPIDA.get(), GalinhasRenderer.Corrompida::new);
        event.registerEntityRenderer(ModEntities.OVO_COSMICO.get(), net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        event.registerEntityRenderer(ModEntities.HEROBRINE_NORMAL.get(), ServoHumanoRenderer::new);
        event.registerEntityRenderer(ModEntities.STEVE_NORMAL.get(), ServoHumanoRenderer::new);
    }

    /** O portal é tingido com a cor escolhida (a textura é cinza). */
    private static void registrarCores(RegisterColorHandlersEvent.Block event) {
        event.register((estado, nivel, pos, indice) -> estado.getValue(PortalBlock.COR).rgb(), ModBlocks.PORTAL.get());
    }

    private static void aoTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        avisarSabotagem(mc);
        while (ABRIR_INFINITO.consumeClick()) {
            if (mc.player != null && mc.screen == null) {
                // O servidor confere se você é onipotente e manda abrir a tela
                PacketDistributor.sendToServer(PedirTelaPayload.INSTANCE);
            }
        }
        while (ANA.consumeClick()) desejar(mc, "ana");
        while (KATA.consumeClick()) desejar(mc, "kata");
        boolean agachado = mc.player != null && mc.player.isShiftKeyDown();
        while (V_MAIS.consumeClick()) desejar(mc, "#hiper 5 1");
        while (V_MENOS.consumeClick()) desejar(mc, "#hiper 5 -1");
        while (GIRAR.consumeClick()) desejar(mc, agachado ? "#hiper 6 -1" : "#hiper 6 1");
        while (MERGULHAR.consumeClick()) desejar(mc, agachado ? "#hiper 7 -1" : "#hiper 7 1");
        while (OBSERVATORIO.consumeClick()) {
            if (mc.level != null && com.onipotencia.Mundos.ehOnze(mc.level)) desejar(mc, "#onze abrir");
        }
        ClienteHiper.aoTick(mc);
        if (mc.player != null && mc.player.tickCount % 10 == 0) ClientHooks.conferirHitboxPropria();
    }

    private static void desejar(Minecraft mc, String texto) {
        if (mc.player != null && mc.screen == null) {
            PacketDistributor.sendToServer(new DesejoPayload(texto, mc.getLanguageManager().getSelected()));
        }
    }

    /** Clique de ataque: se a criatura estiver longe demais para o Minecraft, o mod faz o ataque. */
    @net.neoforged.bus.api.SubscribeEvent
    public static void aoAtacar(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack()) return;
        if (ControleCliente.ativo()) return; // controlando Azathoth: o clique é dele
        Minecraft mc = Minecraft.getInstance();
        // Telecinese: o clique pega / arremessa (agachado: solta devagar) em vez de bater
        if (ClientHooks.telecinese && mc.player != null && mc.screen == null) {
            PacketDistributor.sendToServer(new TelecinesePayload(mc.player.isShiftKeyDown()));
            event.setSwingHand(true);
            event.setCanceled(true);
            return;
        }
        // Destruição ligada: cada clique abre uma cratera onde você mira (o servidor faz o resto)
        if (ClientHooks.destruicao > 0 && mc.player != null && mc.screen == null) {
            PacketDistributor.sendToServer(GolpePayload.INSTANCE);
        }
        if (ClientHooks.alcance <= 0) return;
        if (mc.player == null || mc.level == null) return;
        if (mc.hitResult instanceof EntityHitResult) return; // perto: o jogo resolve sozinho

        double alcance = Math.min(ClientHooks.alcance, Math.max(64.0, mc.options.getEffectiveRenderDistance() * 16.0));
        Vec3 olho = mc.player.getEyePosition(1.0F);
        Vec3 dir = mc.player.getViewVector(1.0F);
        HitResult bloco = mc.level.clip(new ClipContext(olho, olho.add(dir.scale(alcance)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
        double limite = bloco.getType() == HitResult.Type.MISS ? alcance : bloco.getLocation().distanceTo(olho);
        AABB caixa = mc.player.getBoundingBox().expandTowards(dir.scale(limite)).inflate(1.0);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(mc.player, olho, olho.add(dir.scale(limite)), caixa,
                e -> !e.isSpectator() && e.isPickable() && e != mc.player, limite * limite);
        if (hit == null) return;

        PacketDistributor.sendToServer(new AtacarPayload(hit.getEntity().getId()));
        event.setSwingHand(true);
        event.setCanceled(true);
    }

    /** Tempo parado: tela levemente roxa e um aviso no topo. Na 4ª dimensão: mostra a camada W. */
    @net.neoforged.bus.api.SubscribeEvent
    public static void aoDesenharHud(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        GuiGraphics g = event.getGuiGraphics();
        ResourceLocation dim = mc.level.dimension().location();
        if (dim.getNamespace().equals(Onipotencia.MODID) && dim.getPath().startsWith("w")) {
            g.drawString(mc.font, Component.translatable("onipotencia.msg.hud_w", dim.getPath().substring(1))
                    .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), 6, 6, 0xFFFFFF);
        }
        ClienteHiper.desenharHud(event);
        if (!mc.level.tickRateManager().isFrozen()) return;
        int w = g.guiWidth();
        int h = g.guiHeight();
        g.fill(0, 0, w, h, 0x3A2B1055);
        g.drawCenteredString(mc.font, Component.translatable("onipotencia.msg.hud_tempo_parado")
                .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), w / 2, 6, 0xFFFFFF);
    }

    /** Mostra "⚔ Dano onipotente: ∞" nos itens com dano personalizado. */
    @net.neoforged.bus.api.SubscribeEvent
    public static void aoMostrarDescricao(ItemTooltipEvent event) {
        ItemStack item = event.getItemStack();
        if (Encantos.temAlgum(item)) {
            // o jogo só mostraria até 255: aqui vai o nível de verdade
            ItemEnchantments lista = item.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
            int linha = Math.min(1, event.getToolTip().size());
            for (Holder<Enchantment> h : lista.keySet()) {
                String id = Encantos.id(h);
                double real = Encantos.nivel(item, id);
                String texto = Encantos.texto(item, id);
                String nivel = real > 255 ? (texto != null ? texto : Desejos.formatar(real)) : String.valueOf(lista.getLevel(h));
                event.getToolTip().add(linha++, h.value().description().copy().append(" " + nivel)
                        .withStyle(real > 255 ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GRAY));
            }
        }
        double dano = Poderes.lerDano(event.getItemStack());
        if (dano < 0) return;
        Component numero = Numeros.mostrar(dano, Poderes.nivelDano(item), Poderes.textoDano(item));
        event.getToolTip().add(Component.translatable("onipotencia.msg.tooltip_dano", numero)
                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
    }
}
