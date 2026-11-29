package com.onipotencia.client;

import com.onipotencia.Desejos;
import com.onipotencia.Poderes;
import com.onipotencia.network.AtacarPayload;
import com.onipotencia.network.PedirTelaPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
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
 */
public final class ClientSetup {
    public static final KeyMapping ABRIR_INFINITO =
            new KeyMapping("key.onipotencia.abrir", GLFW.GLFW_KEY_I, "key.categories.onipotencia");

    private ClientSetup() {}

    public static void init(IEventBus modEventBus) {
        modEventBus.addListener(ClientSetup::registrarTeclas);
        NeoForge.EVENT_BUS.addListener(ClientSetup::aoTick);
        NeoForge.EVENT_BUS.addListener(ClientSetup::aoAtacar);
        NeoForge.EVENT_BUS.addListener(ClientSetup::aoDesenharHud);
        NeoForge.EVENT_BUS.addListener(ClientSetup::aoMostrarDescricao);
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

    /** Clique de ataque: se a criatura estiver longe demais para o Minecraft, o mod faz o ataque. */
    private static void aoAtacar(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack() || ClientHooks.alcance <= 0) return;
        Minecraft mc = Minecraft.getInstance();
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

    /** Tempo parado: tela levemente roxa e um aviso no topo. */
    private static void aoDesenharHud(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.tickRateManager().isFrozen()) return;
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth();
        int h = g.guiHeight();
        g.fill(0, 0, w, h, 0x3A2B1055);
        g.drawCenteredString(mc.font, Component.translatable("onipotencia.msg.hud_tempo_parado")
                .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), w / 2, 6, 0xFFFFFF);
    }

    /** Mostra "⚔ Dano onipotente: ∞" nos itens com dano personalizado. */
    private static void aoMostrarDescricao(ItemTooltipEvent event) {
        double dano = Poderes.lerDano(event.getItemStack());
        if (dano < 0) return;
        event.getToolTip().add(Component.translatable("onipotencia.msg.tooltip_dano", Desejos.formatar(dano))
                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
    }
}
