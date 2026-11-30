package com.onipotencia.client;

import com.onipotencia.Coordenadas;
import com.onipotencia.Hiperespaco;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.lang.reflect.Method;

/**
 * A distorção na tela das dimensões de cima: girar na 6ª torce a imagem, mergulhar na 7ª dobra e puxa para dentro,
 * estar noutra fatia (4D/5D) deixa o mundo um pouco transparente e frio, e a superposição da 9ª mostra várias
 * imagens ao mesmo tempo. Cede a vez para a lente do buraco negro.
 */
public final class TelaDimensional {
    private TelaDimensional() {}

    private static final ResourceLocation EFEITO = ResourceLocation.withDefaultNamespace("shaders/post/onipotencia_dimensoes.json");
    private static Method carregar, atual, desligar;
    private static boolean procurou = false, quebrado = false, ligado = false;
    private static float giro = 0, mergulho = 0;

    /** Quer a tela agora (o shader da transcendência espera). */
    public static boolean quer() {
        return ligado;
    }

    /** As coordenadas mudaram: girar e mergulhar dão um "tranco" na imagem. */
    public static void mudou(Coordenadas antes, Coordenadas agora) {
        double fa = antes == null ? 0 : antes.faseNormal(), fb = agora == null ? 0 : agora.faseNormal();
        if (Math.abs(fa - fb) > 1.0E-3) giro = Math.min(1.5F, giro + 1.0F);
        int pa = antes == null ? 0 : antes.prof, pb = agora == null ? 0 : agora.prof;
        if (pa != pb) mergulho = Math.min(1.5F, mergulho + 1.0F);
    }

    public static void aoTick(Minecraft mc) {
        giro = Math.max(0, giro - 0.04F);
        mergulho = Math.max(0, mergulho - 0.04F);
    }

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
        Coordenadas c = mc.player == null ? null : Hiperespaco.de(mc.player);
        boolean dez = com.onipotencia.Mundos.ehDez(mc.level), onze = com.onipotencia.Mundos.ehOnze(mc.level);
        boolean precisa = c != null && (!c.naFatiaBase() || c.temFase() || c.prof > 0 || c.superposto)
                || dez || onze || giro > 0 || mergulho > 0 || TelaObservatorio.pausado;
        if (!precisa || mc.level == null || Lente.ativa || !EfeitosEspaco.buracos().isEmpty() || AzathothCliente.quer()) {
            apagar(gr);
            return;
        }
        PostChain pc = efeitoAtual(gr);
        if (!ehNosso(pc)) {
            if (pc != null && !ehDaTranscendencia(pc)) return; // outro efeito (espectador) ligado: não mexe
            try {
                carregar.invoke(gr, EFEITO);
            } catch (Throwable t) {
                quebrado = true;
                return;
            }
            pc = efeitoAtual(gr);
            if (!ehNosso(pc)) {
                quebrado = true;
                return;
            }
        }
        ligado = true;
        float camada = c != null && !c.naFatiaBase() ? 0.45F : 0.0F;
        float g = Math.min(1.0F, giro + (c != null && c.temFase() ? 0.25F : 0.0F));
        float m = Math.min(1.0F, mergulho + (c != null && c.prof > 0 ? 0.2F : 0.0F));
        float s = c != null && c.superposto ? 0.7F : 0.0F;
        pc.setUniform("Camada", camada);
        pc.setUniform("Giro", g);
        pc.setUniform("Mergulho", m);
        pc.setUniform("Superposicao", s);
        pc.setUniform("Tempo", (float) ((System.nanoTime() / 1.0E9) % 10000.0));
        pc.setUniform("Axioma", com.onipotencia.Mundos.ehDez(mc.level) ? 1.0F : 0.0F);
        pc.setUniform("Fora", com.onipotencia.Mundos.ehOnze(mc.level) ? 1.0F : 0.0F);
        pc.setUniform("Pausa", TelaObservatorio.pausado ? 1.0F : 0.0F);
    }

    private static boolean ehDaTranscendencia(PostChain pc) {
        return pc.getName().contains("onipotencia_transcender");
    }
}
