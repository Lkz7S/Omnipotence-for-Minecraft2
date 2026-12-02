package com.onipotencia.client;

import com.onipotencia.entity.BuracoNegro;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.lang.reflect.Method;
import java.util.List;

/**
 * A distorção do espaço-tempo em volta do buraco negro: um efeito de tela (shader) que dobra a imagem
 * do que está atrás dele (lente gravitacional), gira e escurece perto da sombra.
 * Se a placa de vídeo não aceitar o shader, o buraco negro continua aparecendo, só sem a distorção.
 */
public final class Lente {
    private Lente() {}

    private static final ResourceLocation EFEITO = ResourceLocation.withDefaultNamespace("shaders/post/onipotencia_lente.json");
    private static Method carregar, atual, desligar;
    private static boolean procurou = false;
    private static boolean quebrado = false;
    /** O efeito está ligado agora (o desenho do buraco negro usa para não duplicar a lente). */
    public static boolean ativa = false;
    /** 0 a 1: o quanto o buraco negro está à vista (suavizado). */
    private static float visto = 1.0F;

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

    private static void ligar(GameRenderer gr) {
        PostChain pc = efeitoAtual(gr);
        if (ehNosso(pc)) return;
        if (pc != null) return; // outro efeito (espectador) está ligado: não mexe
        try {
            carregar.invoke(gr, EFEITO);
        } catch (Throwable t) {
            quebrado = true;
        }
        if (!ehNosso(efeitoAtual(gr))) quebrado = true; // não carregou (shader não compilou): desiste
    }

    private static void desligarSeNosso(GameRenderer gr) {
        if (!ehNosso(efeitoAtual(gr))) return;
        try {
            desligar.invoke(gr);
        } catch (Throwable ignored) {
            // nada
        }
    }

    /** Depois do mundo desenhado: calcula onde o buraco negro está na tela e passa para o shader. */
    @SubscribeEvent
    public static void aoDesenhar(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        Minecraft mc = Minecraft.getInstance();
        GameRenderer gr = mc.gameRenderer;
        procurar();
        List<BuracoNegro> buracos = EfeitosEspaco.buracos();
        if (quebrado || buracos.isEmpty() || mc.level == null) {
            if (!quebrado && ativa) desligarSeNosso(gr);
            ativa = false;
            return;
        }
        Vec3 cam = event.getCamera().getPosition();
        BuracoNegro alvo = null;
        double melhor = Double.MAX_VALUE;
        for (BuracoNegro b : buracos) {
            double d = b.position().distanceTo(cam) / Math.max(1.0, b.raio());
            if (d < melhor) {
                melhor = d;
                alvo = b;
            }
        }
        if (alvo == null || melhor > 160) {
            desligarSeNosso(gr);
            ativa = false;
            return;
        }
        ligar(gr);
        PostChain pc = efeitoAtual(gr);
        if (!ehNosso(pc)) {
            ativa = false;
            return;
        }
        ativa = true;

        // escondido atrás do chão ou dentro dele: a lente não pode entortar o terreno na frente (era o "buraco negro
        // bugado" quando ele nascia enterrado)
        boolean visivel = true;
        double dCam = alvo.position().distanceTo(cam);
        if (mc.player != null && dCam > alvo.raio() * 1.2) {
            Vec3 ate = cam.add(alvo.position().subtract(cam).scale((dCam - alvo.raio() * 1.05) / dCam));
            net.minecraft.world.phys.BlockHitResult hit = mc.level.clip(new net.minecraft.world.level.ClipContext(cam, ate,
                    net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
            visivel = hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS;
        }
        visto += ((visivel ? 1.0F : 0.0F) - visto) * 0.15F;

        Matrix4f proj = event.getProjectionMatrix();
        Matrix4f vista = event.getModelViewMatrix();
        Vec3 centro = alvo.position().subtract(cam);
        Vector4f c = projetar(proj, vista, centro);
        float forca = 0;
        float cx = 0.5F, cy = 0.5F, raio = 0;
        if (c.w > 0.05F) {
            cx = c.x / c.w * 0.5F + 0.5F;
            cy = c.y / c.w * 0.5F + 0.5F;
            // raio na tela: um ponto na borda da esfera, para o lado de "cima" da câmera
            Vector3f cima = event.getCamera().getUpVector();
            Vec3 borda = centro.add(cima.x() * alvo.raio(), cima.y() * alvo.raio(), cima.z() * alvo.raio());
            Vector4f b = projetar(proj, vista, borda);
            if (b.w > 0.05F) {
                float bx = b.x / b.w * 0.5F + 0.5F, by = b.y / b.w * 0.5F + 0.5F;
                float aspecto = (float) mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());
                float dx = (bx - cx) * aspecto, dy = by - cy;
                raio = (float) Math.sqrt(dx * dx + dy * dy);
            }
            boolean naTela = cx > -0.6F && cx < 1.6F && cy > -0.6F && cy < 1.6F;
            forca = naTela ? (float) Math.max(0.0, Math.min(1.0, 1.6 - melhor / 100.0)) * visto : 0.0F;
        }
        pc.setUniform("CentroX", cx);
        pc.setUniform("CentroY", cy);
        pc.setUniform("Raio", raio);
        pc.setUniform("Forca", forca);
        pc.setUniform("Tempo", (mc.level.getGameTime() % 100000L) / 20.0F);
    }

    private static Vector4f projetar(Matrix4f proj, Matrix4f vista, Vec3 relativo) {
        Vector4f v = new Vector4f((float) relativo.x, (float) relativo.y, (float) relativo.z, 1.0F);
        vista.transform(v);
        proj.transform(v);
        return v;
    }
}
