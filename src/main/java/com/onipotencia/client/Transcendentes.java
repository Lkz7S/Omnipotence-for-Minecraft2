package com.onipotencia.client;

import com.onipotencia.Transcendencia;
import com.onipotencia.Transcendivel;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * O lado do cliente da transcendência: guarda o que cada criatura transcendeu (vem do servidor),
 * desenha as partículas em volta delas, troca a barra de vida pelo ESTADO e liga a distorção na tela.
 */
public final class Transcendentes {
    private Transcendentes() {}

    /** Leis que chegaram antes da criatura aparecer no cliente. */
    private static final Map<Integer, Integer> PENDENTES = new HashMap<>();
    /** Quem tem alguma lei (para as partículas). */
    private static final Set<Integer> COM_LEIS = new HashSet<>();
    private static int leisLocaisAntes = 0;
    private static float pulso = 0.0F;

    public static void receber(int id, int leis) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            PENDENTES.put(id, leis);
            return;
        }
        Entity e = mc.level.getEntity(id);
        if (e instanceof Transcendivel t) {
            t.onipotencia$definirLeis(leis);
            if (leis != 0) COM_LEIS.add(id);
            else COM_LEIS.remove(id);
        } else {
            PENDENTES.put(id, leis);
        }
    }

    private static int leisLocais(Minecraft mc) {
        return mc.player == null ? 0 : Transcendencia.leis(mc.player);
    }

    /** Chamado a cada tick do cliente (pelo EfeitosEspaco). */
    public static void aoTick(Minecraft mc) {
        if (mc.level == null) return;
        if (!PENDENTES.isEmpty()) {
            Iterator<Map.Entry<Integer, Integer>> it = PENDENTES.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Integer, Integer> en = it.next();
                Entity e = mc.level.getEntity(en.getKey());
                if (e instanceof Transcendivel t) {
                    t.onipotencia$definirLeis(en.getValue());
                    if (en.getValue() != 0) COM_LEIS.add(en.getKey());
                    it.remove();
                }
            }
            if (PENDENTES.size() > 512) PENDENTES.clear();
        }
        int agora = leisLocais(mc);
        if (agora != leisLocaisAntes) {
            if ((agora & ~leisLocaisAntes) != 0) pulso = 1.0F; // transcendeu algo novo: a realidade treme
            leisLocaisAntes = agora;
        }
        pulso = Math.max(0.0F, pulso - 0.02F);
        if (mc.isPaused()) return;
        RandomSource r = mc.level.random;
        Iterator<Integer> it = COM_LEIS.iterator();
        while (it.hasNext()) {
            Entity e = mc.level.getEntity(it.next());
            if (!(e instanceof LivingEntity v) || e.isRemoved()) {
                it.remove();
                continue;
            }
            int l = Transcendencia.leis(v);
            if (l == 0) {
                it.remove();
                continue;
            }
            if (mc.player != null && v.distanceToSqr(mc.player) > 64 * 64) continue;
            boolean eu = v == mc.player && mc.options.getCameraType().isFirstPerson();
            double w = v.getBbWidth() * 0.8 + 0.3, h = v.getBbHeight();
            // anel de luz girando na cintura
            double ang = (v.tickCount * 0.25) % (Math.PI * 2);
            for (int i = 0; i < (eu ? 1 : 2); i++) {
                double a = ang + i * Math.PI;
                double y = eu ? v.getY() + 0.1 : v.getY() + h * 0.5;
                mc.level.addParticle(ParticleTypes.END_ROD, v.getX() + Math.cos(a) * w, y, v.getZ() + Math.sin(a) * w, 0, 0.01, 0);
            }
            if (!eu && v.tickCount % 3 == 0) {
                mc.level.addParticle(ParticleTypes.REVERSE_PORTAL, v.getX() + (r.nextDouble() - 0.5) * w * 2,
                        v.getY() + r.nextDouble() * h, v.getZ() + (r.nextDouble() - 0.5) * w * 2, 0, 0.02, 0);
            }
            if (Transcendencia.tem(l, Transcendencia.INCLASSIFICAVEL) && v.tickCount % 2 == 0) {
                mc.level.addParticle(ParticleTypes.WITCH, v.getX() + (r.nextDouble() - 0.5) * w * 2,
                        v.getY() + r.nextDouble() * h, v.getZ() + (r.nextDouble() - 0.5) * w * 2, 0, 0, 0);
            }
            if (Transcendencia.tem(l, Transcendencia.ANIQUILADOR) && v.tickCount % 4 == 0) {
                mc.level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, v.getX() + (r.nextDouble() - 0.5) * w,
                        v.getY() + r.nextDouble() * h, v.getZ() + (r.nextDouble() - 0.5) * w, 0, 0.03, 0);
            }
        }
    }

    // =====================================================================
    // A barra de vida vira o ESTADO
    // =====================================================================

    private static Field alturaEsquerda;
    private static boolean procurouAltura = false;

    private static void subirBarras(Gui gui, int quanto) {
        if (!procurouAltura) {
            procurouAltura = true;
            try {
                alturaEsquerda = Gui.class.getField("leftHeight");
            } catch (Throwable ignored) {
                alturaEsquerda = null;
            }
        }
        if (alturaEsquerda == null) return;
        try {
            alturaEsquerda.setInt(gui, alturaEsquerda.getInt(gui) + quanto);
        } catch (Throwable ignored) {
            // sem problema: só a armadura fica um pouco mais baixa
        }
    }

    @SubscribeEvent
    public static void aoDesenharVida(RenderGuiLayerEvent.Pre event) {
        if (!event.getName().equals(VanillaGuiLayers.PLAYER_HEALTH)) return;
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        if (p == null) return;
        int l = Transcendencia.leis(p);
        boolean indestrutivel = Transcendencia.tem(l, Transcendencia.INDESTRUTIVEL);
        boolean inclassificavel = Transcendencia.tem(l, Transcendencia.INCLASSIFICAVEL);
        boolean semVidaVivo = Transcendencia.tem(l, Transcendencia.MORTE) && !(p.getHealth() > 0.0F);
        if (!indestrutivel && !inclassificavel && !semVidaVivo) return;
        Hud.esconder(event); // cancela os corações e manda o Post (ver Hud)
        GuiGraphics g = event.getGuiGraphics();
        int x = g.guiWidth() / 2 - 91;
        int y = g.guiHeight() - 39;
        Component texto;
        int cor;
        float t = p.tickCount * 0.15F;
        if (inclassificavel) {
            // não é número: as letras tremem e mudam de cor
            texto = Component.translatable("onipotencia.hud.inclassificavel");
            float h = (float) ((Math.sin(t) * 0.5 + 0.5) * 0.25 + 0.72);
            cor = net.minecraft.util.Mth.hsvToRgb(h, 0.7F, 1.0F) & 0xFFFFFF;
            int dx = (p.tickCount % 7 == 0) ? 1 : 0;
            g.drawString(mc.font, texto, x + dx, y, cor | 0xFF000000, true);
        } else if (indestrutivel) {
            texto = Component.translatable("onipotencia.hud.indestrutivel");
            int brilho = (int) (200 + 55 * Math.sin(t));
            cor = (0xFF << 24) | (0xFF << 16) | (Math.max(0, Math.min(255, brilho)) << 8) | 0x40;
            g.drawString(mc.font, texto, x, y, cor, true);
        } else {
            texto = Component.translatable("onipotencia.hud.vivo_sem_vida").withStyle(ChatFormatting.LIGHT_PURPLE);
            g.drawString(mc.font, texto, x, y, 0xFFD58CFF, true);
        }
        subirBarras(mc.gui, 10);
    }

    // =====================================================================
    // A distorção na tela (shader) enquanto você é transcendental
    // =====================================================================

    private static final ResourceLocation EFEITO = ResourceLocation.withDefaultNamespace("shaders/post/onipotencia_transcender.json");
    private static Method carregar, atual, desligar;
    private static boolean procurou = false;
    private static boolean quebrado = false;
    private static boolean ligado = false;

    private static void procurar() {
        if (procurou) return;
        procurou = true;
        try {
            for (Method m : GameRenderer.class.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (m.getName().equals("loadEffect") && p.length == 1 && p[0] == ResourceLocation.class) carregar = m;
                else if (m.getName().equals("shutdownEffect") && p.length == 0) desligar = m;
                else if (m.getReturnType() == PostChain.class && p.length == 0) atual = m;
            }
            if (carregar != null) carregar.setAccessible(true);
            if (desligar != null) desligar.setAccessible(true);
            if (atual != null) atual.setAccessible(true);
        } catch (Throwable t) {
            quebrado = true;
        }
        if (carregar == null || desligar == null || atual == null) quebrado = true;
    }

    private static PostChain efeitoAtual(GameRenderer gr) {
        try {
            return (PostChain) atual.invoke(gr);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean ehNosso(PostChain pc) {
        return pc != null && pc.getName().equals(EFEITO.toString());
    }

    private static void apagar(GameRenderer gr) {
        if (ligado && ehNosso(efeitoAtual(gr))) {
            try {
                desligar.invoke(gr);
            } catch (Throwable ignored) {
                // nada
            }
        }
        ligado = false;
    }

    @SubscribeEvent
    public static void aoDesenhar(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        Minecraft mc = Minecraft.getInstance();
        GameRenderer gr = mc.gameRenderer;
        procurar();
        if (quebrado) return;
        int l = leisLocais(mc);
        // o buraco negro tem prioridade (a lente dele usa o mesmo lugar)
        if (l == 0 || mc.level == null || !EfeitosEspaco.buracos().isEmpty() || Lente.ativa || TelaDimensional.quer() || AzathothCliente.quer()) {
            apagar(gr);
            return;
        }
        PostChain pc = efeitoAtual(gr);
        if (!ehNosso(pc)) {
            if (pc != null) return; // outro efeito (espectador) ligado: não mexe
            try {
                carregar.invoke(gr, EFEITO);
            } catch (Throwable t) {
                quebrado = true;
                return;
            }
            pc = efeitoAtual(gr);
            if (!ehNosso(pc)) {
                quebrado = true; // o shader não compilou nesta placa: segue sem
                return;
            }
        }
        ligado = true;
        float base = Transcendencia.tem(l, Transcendencia.INCLASSIFICAVEL) ? 0.55F : 0.3F;
        pc.setUniform("Forca", Math.min(1.0F, base + pulso));
        pc.setUniform("Tempo", (float) ((System.nanoTime() / 1.0E9) % 10000.0));
    }
}
