package com.onipotencia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.onipotencia.FormaAzathoth;
import com.onipotencia.network.AzathothPayload;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Azathoth no cliente: o desenho inteiro (calculado a cada quadro, sem modelo nem textura), o som, a tela e a câmera.
 *
 * - A massa: uma esfera de dezenas de milhares de pontos deformada por ruído 3D que muda com o tempo (borbulha),
 *   escura, com veias de luz onde o caos aparece por dentro; por cima, duas camadas de névoa viva translúcida e uma borda
 *   brilhante.
 * - Tentáculos que nascem da massa, se estendem e voltam, sempre se curvando, com as pontas acesas.
 * - Dezenas de olhos leitosos e cegos que abrem e fecham sem olhar para nada.
 * - A corte: seres menores girando e dançando em volta dele.
 * - O halo: luz própria somada à tela (brilha no escuro).
 * - Ele fica no lugar e no tamanho de verdade: enquanto ele existe, a câmera enxerga longe o bastante para ele
 *   (mixin em GameRenderer#getDepthFar), então os morros na frente dele ficam na frente dele.
 * - Ele muda de forma sem parar (FormaAzathoth): a névoa, a boca cheia de dentes, o caos rasgado.
 * - Flauta e tambor monótonos, mais altos quanto mais perto; a tela distorce, as cores se separam e a câmera respira.
 * - Controlado pelo Onipotente, ele anda (a posição chega a cada 2 tiques e aqui é suavizada) e estica tentáculos atrás
 *   de comida (os golpes).
 * - Acordando: todos os olhos se abrem, acendem e olham para você; depois a onda sai dele e atravessa o mundo
 *   (um clarão branco quando ela passa por você).
 */
public final class AzathothCliente {
    private AzathothCliente() {}

    private record Ser(double x, double y, double z, float raio, int semente, long nascimento, double ax, double ay, double az,
                       long despertar) {}

    /** Um tentáculo que saiu atrás de comida: o ponto, o raio da mordida e o tique em que chega. */
    private record Golpe(double x, double y, double z, double raio, long chega) {}

    private static final List<Ser> SERES = new ArrayList<>();
    private static final List<Golpe> GOLPES = new ArrayList<>();
    /** Onde cada um aparece (suavizado): semente -> {x, y, z antes; x, y, z agora; eixo da boca x, y, z}. */
    private static final java.util.Map<Integer, double[]> MOSTRADO = new java.util.HashMap<>();
    /** O clarão branco da onda passando por você (0 a 1). */
    private static float clarao = 0, claraoAntes = 0;
    private static double ondaAntes = -1;
    private static Level mundo;
    /** 0 a 1: o quanto a presença dele chega até você (a tela e a câmera usam). */
    private static float forca = 0;
    private static int tique = 0;
    /** Até onde a câmera precisa enxergar para desenhar ele inteiro no lugar de verdade (mixin em GameRenderer#getDepthFar). */
    private static volatile float longe = 0;

    public static float longeNecessario() {
        return longe;
    }

    /** O alcance que a câmera tem de verdade agora (o da matriz de projeção do último quadro). */
    private static volatile float alcanceReal = 0;

    /**
     * O alcance da câmera, direto na matriz de projeção (mixin em GameRenderer#getProjectionMatrix): o plano de longe
     * vai até onde ele precisa. Não depende de nenhum outro método do jogo.
     */
    public static Matrix4f estender(Matrix4f m) {
        try {
            // perspectiva do OpenGL: m23 = -1; m22 = (f+n)/(n-f); m32 = 2fn/(n-f)
            if (Math.abs(m.m23() + 1.0F) > 1.0E-4F) return m; // não é perspectiva (a projeção sem perspectiva da 1ª/2ª)
            float m22 = m.m22(), m32 = m.m32();
            float n = m32 / (m22 - 1.0F), f = m32 / (m22 + 1.0F);
            if (!(n > 0) || !(f > n)) return m;
            float precisa = longe;
            if (precisa > f) {
                m.m22((precisa + n) / (n - precisa));
                m.m32(2.0F * precisa * n / (n - precisa));
                f = precisa;
            }
            alcanceReal = f;
        } catch (Throwable ignored) {
            // nunca quebrar a câmera
        }
        return m;
    }

    /** Linha no F3: a que distância ele está, a forma, e se a câmera alcança ele inteiro. */
    @SubscribeEvent
    public static void aoMostrarF3(net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent.DebugText event) {
        Minecraft mc = Minecraft.getInstance();
        if (SERES.isEmpty() || mc.level == null || mc.level != mundo || mc.player == null) return;
        Ser s = SERES.get(0);
        double tiques = mc.level.getGameTime();
        Vec3 c = centro(s, 1.0F);
        double d = mc.gameRenderer.getMainCamera().getPosition().distanceTo(c);
        String[] nomes = {"bolhas", "boca", "caos", "vórtice", "fera"};
        int forma = FormaAzathoth.principal(FormaAzathoth.pesos((tiques - s.nascimento()) / 20.0, s.semente()));
        float alcance = alcanceReal > 0 ? alcanceReal : mc.gameRenderer.getDepthFar();
        String como = alcance >= alcanceNecessarioReal * 0.98F ? "câmera do jogo" : "passe de longe";
        event.getLeft().add(String.format(java.util.Locale.ROOT, "Azathoth: %.0f blocos · %s · câmera %.0f/%.0f (%s)%s",
                d, nomes[forma], alcance, (double) alcanceNecessarioReal, como, s.despertar() >= 0 ? " · ACORDANDO" : ""));
    }

    public static void receber(AzathothPayload p) {
        SERES.clear();
        double[] d = p.dados();
        int n = AzathothPayload.CAMPOS;
        for (int i = 0; i + n - 1 < d.length; i += n) {
            SERES.add(new Ser(d[i], d[i + 1], d[i + 2], (float) d[i + 3], (int) d[i + 4], (long) d[i + 5], d[i + 6], d[i + 7], d[i + 8],
                    (long) d[i + 9]));
        }
        Level antes = mundo;
        mundo = Minecraft.getInstance().level;
        if (antes != mundo) {
            MOSTRADO.clear();
            GOLPES.clear();
        }
    }

    public static void receberGolpes(com.onipotencia.network.AzathothGolpesPayload p) {
        double[] d = p.dados();
        int n = com.onipotencia.network.AzathothGolpesPayload.CAMPOS;
        for (int i = 0; i + n - 1 < d.length; i += n) GOLPES.add(new Golpe(d[i], d[i + 1], d[i + 2], d[i + 3], (long) d[i + 4]));
        while (GOLPES.size() > 256) GOLPES.remove(0);
    }

    public static void esquecer() {
        SERES.clear();
        GOLPES.clear();
        MOSTRADO.clear();
        mundo = null;
        forca = 0;
        longe = 0;
        clarao = 0;
        claraoAntes = 0;
        ondaAntes = -1;
    }

    /** Onde ele aparece agora (a posição do servidor, suavizada entre os pacotes). */
    private static Vec3 centro(Ser s, float pt) {
        double[] m = MOSTRADO.get(s.semente());
        if (m == null) return new Vec3(s.x(), s.y(), s.z());
        return new Vec3(Mth.lerp(pt, m[0], m[3]), Mth.lerp(pt, m[1], m[4]), Mth.lerp(pt, m[2], m[5]));
    }

    /** O eixo da boca mostrado (suavizado). */
    private static double[] eixo(Ser s) {
        double[] m = MOSTRADO.get(s.semente());
        return m == null ? new double[]{s.ax(), s.ay(), s.az()} : new double[]{m[6], m[7], m[8]};
    }

    /** Para a câmera de quem virou Azathoth: o centro (suavizado) e o raio dele agora. null = não há. */
    public static double[] controlado(float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (SERES.isEmpty() || mc.level == null || mc.level != mundo) return null;
        Ser s = SERES.get(0);
        Vec3 c = centro(s, pt);
        double r = s.raio() * crescimento(s, mc.level.getGameTime() + pt);
        return new double[]{c.x, c.y, c.z, r};
    }

    /** 0 a 1: o quanto ele já acordou (os olhos abrindo). */
    private static double acordado(Ser s, double tiques) {
        if (s.despertar() < 0) return 0;
        return Mth.clamp((tiques - s.despertar()) / (FormaAzathoth.ABRIR * 0.75), 0.0, 1.0);
    }

    /** Até onde a onda do despertar chegou (-1 = não há onda). */
    private static double onda(Ser s, double tiques, double r) {
        if (s.despertar() < 0) return -1;
        double t = tiques - s.despertar() - FormaAzathoth.ABRIR;
        return t < 0 ? -1 : FormaAzathoth.frente(r, t);
    }

    private static double crescimento(Ser s, double tempo) {
        double f = Mth.clamp((tempo - s.nascimento()) / 200.0, 0.0, 1.0);
        return f * f * (3 - 2 * f);
    }

    /** A tela do Azathoth quer o lugar do efeito de tela (os outros efeitos de dimensão dão a vez). */
    public static boolean quer() {
        return forca > 0.02F && !SERES.isEmpty() && !Lente.ativa;
    }

    // =====================================================================
    // Tique: presença, som
    // =====================================================================

    private static final float[] MELODIA = {0.5F, 0.53F, 0.5F, 0.5F, 0.47F, 0.5F, 0.56F, 0.5F};

    @SubscribeEvent
    public static void aoTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.level != mundo) {
            if (!SERES.isEmpty() && mc.level != mundo) SERES.clear();
            forca *= 0.9F;
            longe = 0;
            return;
        }
        double tempo = mc.level.getGameTime();
        // a posição mostrada anda suave até a do servidor (ele anda quando o Onipotente o controla)
        for (Ser s : SERES) {
            double[] m = MOSTRADO.computeIfAbsent(s.semente(), k -> new double[]{s.x(), s.y(), s.z(), s.x(), s.y(), s.z(), s.ax(), s.ay(), s.az()});
            m[0] = m[3];
            m[1] = m[4];
            m[2] = m[5];
            // a boca vira suave
            m[6] += (s.ax() - m[6]) * 0.25;
            m[7] += (s.ay() - m[7]) * 0.25;
            m[8] += (s.az() - m[8]) * 0.25;
            double el = Math.sqrt(m[6] * m[6] + m[7] * m[7] + m[8] * m[8]);
            if (el > 1.0E-6) {
                m[6] /= el;
                m[7] /= el;
                m[8] /= el;
            }
            double dx = s.x() - m[3], dy = s.y() - m[4], dz = s.z() - m[5];
            if (dx * dx + dy * dy + dz * dz > (double) s.raio() * s.raio() * 4) {
                m[0] = m[3] = s.x();
                m[1] = m[4] = s.y();
                m[2] = m[5] = s.z();
            } else {
                m[3] += dx * 0.45;
                m[4] += dy * 0.45;
                m[5] += dz * 0.45;
            }
        }
        GOLPES.removeIf(g -> tempo > g.chega() + 45 || tempo < g.chega() - 200);
        claraoAntes = clarao;
        clarao *= 0.86F;
        float alvo = 0;
        Ser perto = null;
        double dPerto = 0, rPerto = 0;
        Vec3 olho = mc.player.getEyePosition();
        boolean acordando = false;
        for (Ser s : SERES) {
            double r = s.raio() * crescimento(s, tempo);
            if (r < 1) continue;
            Vec3 c = centro(s, 1.0F);
            double d = olho.distanceTo(c);
            float f = (float) Mth.clamp(1.0 - (d - r) / (r * 2.5 + 1.0), 0.0, 1.0);
            // acordando, o mundo inteiro sente
            double ac = acordado(s, tempo);
            if (ac > 0) {
                acordando = true;
                f = Math.max(f, (float) ac);
                double frente = onda(s, tempo, r);
                if (frente > 0 && ondaAntes >= 0 && ondaAntes < d && frente >= d) clarao = 1.0F;
                ondaAntes = frente;
            }
            if (perto == null || f > alvo) {
                alvo = f;
                perto = s;
                dPerto = d;
                rPerto = r;
            }
        }
        if (!acordando) ondaAntes = -1;
        // quem é Azathoth não enlouquece com a própria presença (só um pouco)
        if (ControleCliente.ativo()) alvo = Math.min(alvo, 0.25F);
        forca += (alvo - forca) * 0.05F;
        float precisa = 0;
        // até onde a câmera precisa enxergar (a partir de onde ela está, que pode não ser o seu olho)
        Vec3 posCamera = mc.gameRenderer.getMainCamera().isInitialized() ? mc.gameRenderer.getMainCamera().getPosition() : olho;
        for (Ser s : SERES) {
            double d = Math.max(olho.distanceTo(centro(s, 1.0F)), posCamera.distanceTo(centro(s, 1.0F)));
            precisa = (float) Math.max(precisa, d + s.raio() * (GOLPES.isEmpty() ? 2.8 : 3.9) + 64);
        }
        longe = Math.min(precisa, 16384.0F);
        // acordando: a música para (só o coração dele, que vem do servidor)
        if (perto != null && !mc.isPaused() && !acordando) {
            if (ControleCliente.ativo()) sons(mc, perto, 0, rPerto, olho); // você é ele: a corte toca em volta de você
            else sons(mc, perto, dPerto, rPerto, olho);
        }
    }

    /** O clarão branco quando a onda do despertar passa por você. */
    @SubscribeEvent
    public static void aoDesenharClarao(net.neoforged.neoforge.client.event.RenderGuiEvent.Post event) {
        float a = Mth.lerp(event.getPartialTick().getGameTimeDeltaPartialTick(false), claraoAntes, clarao);
        if (a <= 0.01F) return;
        net.minecraft.client.gui.GuiGraphics g = event.getGuiGraphics();
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), ((int) (Mth.clamp(a, 0.0F, 1.0F) * 255) << 24) | 0xFFF6FF);
    }

    private static void sons(Minecraft mc, Ser s, double d, double r, Vec3 olho) {
        float vol = (float) Mth.clamp(1.0 - (d - r) / (r * 6.0 + 1.0), 0.0, 1.0);
        if (vol <= 0.02F) return;
        tique++;
        Vec3 dir = centro(s, 1.0F).subtract(olho);
        dir = dir.lengthSqr() < 1.0E-6 ? new Vec3(0, 1, 0) : dir.normalize();
        Vec3 onde = olho.add(dir.scale(6));
        if (tique % 7 == 0) tocar(mc, SoundEvents.NOTE_BLOCK_FLUTE.value(), onde, 0.4F * vol, MELODIA[(tique / 7) % MELODIA.length]);
        if (tique % 24 == 0 || tique % 24 == 6) tocar(mc, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), onde, 0.9F * vol, 0.5F);
    }

    private static void tocar(Minecraft mc, SoundEvent som, Vec3 p, float vol, float tom) {
        mc.getSoundManager().play(new SimpleSoundInstance(som, SoundSource.AMBIENT, vol, tom, mc.level.random, p.x, p.y, p.z));
    }

    // =====================================================================
    // A câmera respirando
    // =====================================================================

    @SubscribeEvent
    public static void campoDeVisao(ViewportEvent.ComputeFov event) {
        if (forca <= 0.01F || !event.usedConfiguredFov()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        double t = (mc.level.getGameTime() + event.getPartialTick()) / 20.0;
        event.setFOV(event.getFOV() * (1.0 + 0.04 * Math.sin(t * 0.55) * forca));
    }

    @SubscribeEvent
    public static void angulos(ViewportEvent.ComputeCameraAngles event) {
        if (forca <= 0.01F) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        double t = (mc.level.getGameTime() + event.getPartialTick()) / 20.0;
        event.setRoll(event.getRoll() + (float) (Math.sin(t * 0.4) * 2.2 * forca));
        event.setPitch(event.getPitch() + (float) (Math.sin(t * 0.55) * 0.7 * forca));
        // acordando: o mundo treme
        double tiques = mc.level.getGameTime() + event.getPartialTick();
        for (Ser s : SERES) {
            double ac = acordado(s, tiques);
            if (ac <= 0) continue;
            double tremor = ac * 1.6;
            event.setRoll(event.getRoll() + (float) (Math.sin(tiques * 2.7) * tremor));
            event.setPitch(event.getPitch() + (float) (Math.sin(tiques * 3.3 + 1.0) * tremor * 0.6));
            event.setYaw(event.getYaw() + (float) (Math.sin(tiques * 2.1 + 2.0) * tremor * 0.4));
            break;
        }
    }

    // =====================================================================
    // O desenho
    // =====================================================================

    @SubscribeEvent
    public static void aoDesenhar(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            tela(event);
            return;
        }
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            passeLonge(event);
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (SERES.isEmpty() || mc.level == null || mc.level != mundo || event.getPoseStack() == null) return;
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double tiques = mc.level.getGameTime() + pt;
        double tempo = tiques / 20.0;
        PoseStack ps = event.getPoseStack();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        // passe de perto: no lugar e tamanho de verdade, com o terreno na frente dele quando está na frente
        for (Ser s : SERES) desenhar(s, ps, buf, camera, cam, tempo, tiques, event.getFrustum());
        caixas(ps, buf, cam, pt);
        buf.endBatch();
    }

    /**
     * Passe de longe (antes do terreno, logo depois do céu): ele inteiro, no lugar de verdade, com uma projeção que enxerga
     * até onde ele vai, sem depender de nenhum mixin. A profundidade é apagada depois, então o terreno se desenha por cima
     * dele, como se ele fosse parte do céu (o que está além da distância de renderização está atrás de todo o terreno).
     * As partes perto de você são desenhadas de novo no passe de perto, com o terreno na frente quando está na frente.
     */
    private static void passeLonge(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (SERES.isEmpty() || mc.level == null || mc.level != mundo || ControleCliente.cego()) return;
        Matrix4f proj = event.getProjectionMatrix();
        if (Math.abs(proj.m23() + 1.0F) > 1.0E-3F) return; // sem perspectiva (1ª e 2ª dimensões)
        float A = proj.m22(), B = proj.m32();
        float n = B / (A - 1.0F), fv = B / (A + 1.0F);
        if (!(n > 0) || !(fv > n)) return;
        alcanceReal = fv;
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double tiques = mc.level.getGameTime() + pt;
        double tempo = tiques / 20.0;
        org.joml.Vector3f olhar = camera.getLookVector();
        double tanX = 1.0 / Math.max(1.0E-4, Math.abs(proj.m00())), tanY = 1.0 / Math.max(1.0E-4, Math.abs(proj.m11()));
        double meiaDiagonal = Math.atan(Math.sqrt(tanX * tanX + tanY * tanY));
        float precisa = 0;
        boolean visivel = false;
        for (Ser s : SERES) {
            double r = s.raio() * crescimento(s, tiques);
            if (r < 1) continue;
            Vec3 rel = centro(s, pt).subtract(cam);
            double d = rel.length();
            double ext = r * (GOLPES.isEmpty() ? 2.7 : 3.9);
            double frente = onda(s, tiques, r);
            precisa = (float) Math.max(precisa, d + Math.max(ext, Math.min(frente, 20000)));
            if (d <= ext || frente > 0) {
                visivel = true;
                continue;
            }
            double cos = (rel.x * olhar.x() + rel.y * olhar.y() + rel.z * olhar.z()) / d;
            double ang = Math.acos(Mth.clamp(cos, -1.0, 1.0)), angRaio = Math.asin(Math.min(1.0, ext / d));
            if (ang - angRaio < meiaDiagonal + 0.15) visivel = true;
        }
        alcanceNecessarioReal = precisa;
        if (!visivel || precisa <= fv * 0.98F) return; // a câmera do jogo já alcança ele inteiro: o passe de perto basta
        float F = Math.min(precisa * 1.05F, 60000.0F);
        float A2 = (F + n) / (n - F), B2 = 2.0F * F * n / (n - F);
        Matrix4f ajuste = new Matrix4f();
        ajuste.m22(B2 / B);
        ajuste.m32(B2 * A / B - A2);
        Matrix4f longeProj = new Matrix4f(ajuste).mul(proj);
        Matrix4f projAntes = new Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix());
        com.mojang.blaze3d.vertex.VertexSorting ordemAntes = com.mojang.blaze3d.systems.RenderSystem.getVertexSorting();
        com.mojang.blaze3d.systems.RenderSystem.setProjectionMatrix(longeProj, com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN);
        org.joml.Matrix4fStack mv = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.identity();
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        try {
            PoseStack ps = new PoseStack();
            ps.mulPose(event.getModelViewMatrix());
            MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
            for (Ser s : SERES) desenhar(s, ps, buf, camera, cam, tempo, tiques, null);
            caixas(ps, buf, cam, pt);
            buf.endBatch();
        } finally {
            mv.popMatrix();
            com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
            com.mojang.blaze3d.systems.RenderSystem.setProjectionMatrix(projAntes, ordemAntes);
        }
        // a profundidade dele é de outra projeção: some, e o terreno (mais perto que tudo isso) se desenha por cima
        com.mojang.blaze3d.systems.RenderSystem.clear(256, Minecraft.ON_OSX);
        passesLonge++;
    }

    /** Quantos quadros precisaram do passe de longe (o F3 mostra). */
    private static int passesLonge = 0;
    private static volatile float alcanceNecessarioReal = 0;

    /** F3+B: a caixa de colisão do coração dele (a entidade de verdade só chega até a sua distância de visão). */
    private static void caixas(PoseStack ps, MultiBufferSource.BufferSource buf, Vec3 cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.getEntityRenderDispatcher().shouldRenderHitBoxes()) return;
        VertexConsumer linhas = buf.getBuffer(net.minecraft.client.renderer.RenderType.lines());
        float l = com.onipotencia.entity.AzathothCoracao.LARGURA / 2.0F, h = com.onipotencia.entity.AzathothCoracao.ALTURA / 2.0F;
        for (Ser s : SERES) {
            Vec3 c = centro(s, pt).subtract(cam);
            net.minecraft.client.renderer.LevelRenderer.renderLineBox(ps, linhas, new AABB(c.x - l, c.y - h, c.z - l, c.x + l, c.y + h, c.z + l),
                    1.0F, 1.0F, 1.0F, 1.0F);
        }
        buf.endBatch(net.minecraft.client.renderer.RenderType.lines());
    }

    private static void desenhar(Ser s, PoseStack ps, MultiBufferSource.BufferSource buf, Camera camera, Vec3 cam, double tempo,
                                 double tiques, Frustum frustum) {
        double cres = crescimento(s, tiques);
        if (cres <= 0.001) return;
        double r = s.raio() * cres;
        Vec3 centro = centro(s, (float) (tiques - Math.floor(tiques))); // a parte fracionária é o partialTick
        Vec3 rel = centro.subtract(cam);
        double d = rel.length();
        double alcance = r * (GOLPES.isEmpty() ? 2.7 : 3.8);
        // sempre no lugar e no tamanho de verdade (nunca encolhido perto da câmera: era isso que o fazia "andar junto")
        double esc = 1.0;
        Vec3 centroVisto = cam.add(rel.scale(esc));
        // a onda do despertar pode vir de trás de você: com ela, a caixa visível é a dela
        double frenteDaOnda = onda(s, tiques, r);
        double meio = Math.max(alcance, frenteDaOnda) * esc;
        if (frustum != null && !frustum.isVisible(new AABB(centroVisto.x - meio, centroVisto.y - meio, centroVisto.z - meio,
                centroVisto.x + meio, centroVisto.y + meio, centroVisto.z + meio))) return;

        double aparente = r / Math.max(1.0, d);
        int lat = d < r * 1.4 ? 56 : (int) Mth.clamp(12 + aparente * 140, 12, 56);
        Vec3 camLocal = rel.scale(-1);
        double[] p = FormaAzathoth.pesos((tiques - s.nascimento()) / 20.0, s.semente());
        double[] ex = eixo(s);
        Forma f = new Forma(s.semente(), ex[0], ex[1], ex[2], p, tempo);
        // a câmera dentro dele (quem virou Azathoth, olhando do coração): a casca não é desenhada
        boolean dentro = d < r * 0.8;
        double acorda = acordado(s, tiques);
        double frente = frenteDaOnda;

        ps.pushPose();
        ps.translate(rel.x * esc, rel.y * esc, rel.z * esc);
        ps.scale((float) esc, (float) esc, (float) esc);
        Matrix4f m = ps.last().pose();

        org.joml.Vector3f esq = camera.getLeftVector(), cima = camera.getUpVector();
        VertexConsumer solido = buf.getBuffer(TiposDesenho.SOLIDO);
        if (!dentro) {
            corpo(m, solido, r, lat, f);
            bolhas(m, solido, r, f, camLocal, aparente);
        }
        tentaculos(m, solido, r, f, Math.max(10, lat / 2), camLocal);
        if (!dentro) gavinhas(m, solido, r, f, camLocal, aparente);
        garras(m, solido, r, f);
        golpes(m, solido, r, f, centro, tiques, 0, camLocal);
        if (!dentro) {
            olhos(m, solido, r, f, acorda, camLocal);
            dentes(m, solido, r, f);
            dentesDoVortice(m, solido, r, f);
            olhoDoVortice(m, solido, r, f, camLocal, 0);
        }
        buracoNegro(m, solido, r, f, esq, cima, 0);
        corte(m, solido, r, tempo, s.semente(), Math.max(8, lat / 5));
        buf.endBatch(TiposDesenho.SOLIDO);

        if (!dentro) {
            VertexConsumer nevoa = buf.getBuffer(TiposDesenho.ESCURO);
            nevoa(m, nevoa, r, Math.max(10, lat / 2), f, 0);
            nevoa(m, nevoa, r, Math.max(10, lat / 2), f, 1);
            buf.endBatch(TiposDesenho.ESCURO);
        }

        VertexConsumer brilho = buf.getBuffer(TiposDesenho.BRILHO);
        if (!dentro) borda(m, brilho, r, Math.max(10, lat / 2), f, camLocal);
        pontasAcesas(m, brilho, r, f);
        golpes(m, brilho, r, f, centro, tiques, 1, camLocal);
        if (!dentro) {
            olhoDoVortice(m, brilho, r, f, camLocal, 1);
            nucleoDaFera(m, brilho, r, f, esq, cima);
        }
        buracoNegro(m, brilho, r, f, esq, cima, 1);
        if (acorda > 0 && !dentro) olhosAcesos(m, brilho, r, f, acorda, camLocal);
        if (frente > 0 && frente < d) ondaDoFim(m, brilho, frente, camLocal, tiques - s.despertar() - FormaAzathoth.ABRIR);
        if (!dentro) {
            ps.pushPose();
            ps.mulPose(camera.rotation());
            halo(ps.last().pose(), brilho, r, f);
            ps.popPose();
        }
        buf.endBatch(TiposDesenho.BRILHO);

        ps.popPose();
    }

    /** Tudo o que define a forma neste quadro. */
    private record Forma(int sem, double ax, double ay, double az, double[] p, double t) {
        double raio(double nx, double ny, double nz) {
            return FormaAzathoth.forma(nx, ny, nz, t, sem, ax, ay, az, p);
        }

        Vec3 tentaculo(int i, double s, double r) {
            return FormaAzathoth.tentaculo(i, s, t, sem, r, ax, ay, az, p);
        }

        /** Mistura uma cor (0xRRGGBB) de cada forma (névoa, boca, caos, vórtice, fera) pelos pesos. */
        int tinta(int... cores) {
            double rr = 0, gg = 0, bb = 0;
            for (int i = 0; i < cores.length && i < p.length; i++) {
                int c = cores[i];
                rr += ((c >> 16) & 255) * p[i];
                gg += ((c >> 8) & 255) * p[i];
                bb += (c & 255) * p[i];
            }
            return ((int) Mth.clamp(rr, 0, 255) << 16) | ((int) Mth.clamp(gg, 0, 255) << 8) | (int) Mth.clamp(bb, 0, 255);
        }
    }

    // ---------------- A massa (as três formas misturadas) ----------------

    private static void corpo(Matrix4f m, VertexConsumer vc, double r, int lat, Forma f) {
        int lon = lat * 2;
        double t = f.t();
        int sem = f.sem();
        double[] p = f.p();
        double ab = FormaAzathoth.abertura(t);
        double[] bv = FormaAzathoth.base(f.ax(), f.ay(), f.az());
        float[] px = new float[(lat + 1) * (lon + 1)], py = new float[px.length], pz = new float[px.length];
        int[] cor = new int[px.length];
        for (int i = 0; i <= lat; i++) {
            double teta = Math.PI * i / lat, st = Math.sin(teta), ct = Math.cos(teta);
            for (int j = 0; j <= lon; j++) {
                double fi = 2 * Math.PI * j / lon;
                double nx = st * Math.cos(fi), ny = ct, nz = st * Math.sin(fi);
                double ra = p[0] > 0 ? FormaAzathoth.aglomerado(nx, ny, nz, t, sem, f.ax(), f.ay(), f.az()) : 0;
                double rb = p[1] > 0 ? FormaAzathoth.boca(nx, ny, nz, t, sem, f.ax(), f.ay(), f.az()) : 0;
                double rc = p[2] > 0 ? FormaAzathoth.caos(nx, ny, nz, t, sem) : 0;
                double rd = p[3] > 0 ? FormaAzathoth.vortice(nx, ny, nz, t, sem, f.ax(), f.ay(), f.az()) : 0;
                double re = p[4] > 0 ? FormaAzathoth.fera(nx, ny, nz, t, sem, f.ax(), f.ay(), f.az()) : 0;
                double def = ra * p[0] + rb * p[1] + rc * p[2] + rd * p[3] + re * p[4];
                int k = i * (lon + 1) + j;
                px[k] = (float) (nx * r * def);
                py[k] = (float) (ny * r * def);
                pz[k] = (float) (nz * r * def);
                double cr = 0, cg = 0, cb = 0;
                if (p[0] > 0) {
                    // A: o fundo entre as bolhas, escuro como nanquim (as bolhas são desenhadas por cima)
                    double ruga = 0.6 + 0.4 * FormaAzathoth.perlin(nx * 11 + t * 0.02, ny * 11, nz * 11);
                    cr += p[0] * (20 + 26 * ruga);
                    cg += p[0] * (17 + 22 * ruga);
                    cb += p[0] * (15 + 20 * ruga);
                }
                if (p[1] > 0) {
                    // B: carne com dobras em volta da boca; lá dentro, a garganta escura
                    double ang = FormaAzathoth.anguloDaBoca(nx, ny, nz, f.ax(), f.ay(), f.az());
                    double garganta = ang < ab ? Math.sqrt(1 - ang / ab) : 0;
                    double dobra = 0.5 + 0.5 * Math.sin(ang * 28 + 4 * FormaAzathoth.perlin(nx * 3 + t * 0.1, ny * 3, nz * 3));
                    double ruga = 0.55 + 0.45 * FormaAzathoth.perlin(nx * 14, ny * 14 + t * 0.02, nz * 14);
                    double dl = (ang - ab * 1.08) / 0.17;
                    double labio = Math.exp(-dl * dl);
                    double luz = dobra * ruga;
                    double br = 62 + 105 * luz + 70 * labio, bg = 22 + 42 * luz + 22 * labio, bb = 18 + 30 * luz + 20 * labio;
                    br += (16 - br) * garganta;
                    bg += (2 - bg) * garganta;
                    bb += (3 - bb) * garganta;
                    cr += p[1] * br;
                    cg += p[1] * bg;
                    cb += p[1] * bb;
                }
                if (p[2] > 0) {
                    // C: violeta rasgado, com cristas e veias ciano
                    double crista = Mth.clamp((rc - 0.9) / 0.48, 0.0, 1.0);
                    double veia = FormaAzathoth.veia(nx, ny, nz, t * 2.0, sem + 5);
                    cr += p[2] * (25 + 60 * crista + 60 * veia);
                    cg += p[2] * (8 + 60 * crista + 130 * veia);
                    cb += p[2] * (45 + 110 * crista + 210 * veia);
                }
                if (p[3] > 0) {
                    // D: poeira de ouro e âmbar em espiral; a boca funda escurece até o olho aceso lá no fundo
                    double braco = FormaAzathoth.braco(nx, ny, nz, t, f.ax(), f.ay(), f.az(), bv);
                    double c = nx * f.ax() + ny * f.ay() + nz * f.az();
                    double ang = Math.acos(Mth.clamp(c, -1.0, 1.0));
                    double abv = FormaAzathoth.aberturaVortice(t);
                    double funil = ang < abv ? 1 - ang / abv : 0;
                    double poeira = 0.6 + 0.4 * FormaAzathoth.perlin(nx * 9 + t * 0.03, ny * 9, nz * 9 - t * 0.02);
                    double dr = 34 + 200 * braco * poeira, dg = 22 + 150 * braco * poeira, db = 10 + 70 * braco * poeira;
                    dr *= 1 - 0.75 * funil;
                    dg *= 1 - 0.8 * funil;
                    db *= 1 - 0.85 * funil;
                    double brasa = Math.pow(funil, 4) * 0.9;
                    cr += p[3] * (dr + 255 * brasa);
                    cg += p[3] * (dg + 150 * brasa);
                    cb += p[3] * (db + 50 * brasa);
                }
                if (p[4] > 0) {
                    // E: carne escura avermelhada, placas violeta nas costas, o núcleo vermelho aceso no peito
                    double ca = nx * f.ax() + ny * f.ay() + nz * f.az();
                    double ang = Math.acos(Mth.clamp(ca, -1.0, 1.0));
                    double nucleo = ang < 0.5 ? Math.pow(1 - ang / 0.5, 2) : 0;
                    double placa = Mth.clamp((re - 1.0) * 3.0, 0.0, 1.0) * Math.max(0, -ca);
                    double carne = 0.7 + 0.3 * FormaAzathoth.perlin(nx * 12, ny * 12 + t * 0.03, nz * 12);
                    cr += p[4] * (48 * carne + 70 * placa + 230 * nucleo);
                    cg += p[4] * (12 * carne + 22 * placa + 50 * nucleo);
                    cb += p[4] * (16 * carne + 95 * placa + 25 * nucleo);
                }
                cor[k] = ((int) Mth.clamp(cr, 0, 255) << 16) | ((int) Mth.clamp(cg, 0, 255) << 8) | (int) Mth.clamp(cb, 0, 255);
            }
        }
        malha(m, vc, px, py, pz, cor, lat, lon, 255);
    }

    private static void malha(Matrix4f m, VertexConsumer vc, float[] px, float[] py, float[] pz, int[] cor, int lat, int lon, int alfa) {
        for (int i = 0; i < lat; i++) {
            for (int j = 0; j < lon; j++) {
                int a = i * (lon + 1) + j, b = (i + 1) * (lon + 1) + j, c = b + 1, d = a + 1;
                ponto(m, vc, px, py, pz, cor, a, alfa);
                ponto(m, vc, px, py, pz, cor, b, alfa);
                ponto(m, vc, px, py, pz, cor, c, alfa);
                ponto(m, vc, px, py, pz, cor, d, alfa);
            }
        }
    }

    private static void ponto(Matrix4f m, VertexConsumer vc, float[] px, float[] py, float[] pz, int[] cor, int k, int alfa) {
        int c = cor[k];
        int a = alfa >= 0 ? alfa : (c >>> 24);
        vc.addVertex(m, px[k], py[k], pz[k]).setColor((c >> 16) & 255, (c >> 8) & 255, c & 255, a);
    }

    // ---------------- A névoa viva e a borda acesa ----------------

    private static void nevoa(Matrix4f m, VertexConsumer vc, double r, int lat, Forma f, int camada) {
        int lon = lat * 2;
        double t = f.t();
        float[] px = new float[(lat + 1) * (lon + 1)], py = new float[px.length], pz = new float[px.length];
        int[] cor = new int[px.length];
        double escala = 1.08 + 0.1 * camada;
        int base = camada == 0 ? f.tinta(0x9628DC, 0xC0502A, 0x6A2AE0, 0xB07A30, 0x7A1830)
                : f.tinta(0x32AAC8, 0x8A3A20, 0x40E0FF, 0xE8C070, 0x5A2A90);
        double fraca = Math.max(0.0, 1.0 - 0.65 * f.p()[1] - 0.3 * f.p()[4] - 0.85 * f.p()[0]);
        for (int i = 0; i <= lat; i++) {
            double teta = Math.PI * i / lat, st = Math.sin(teta), ct = Math.cos(teta);
            for (int j = 0; j <= lon; j++) {
                double fi = 2 * Math.PI * j / lon;
                double nx = st * Math.cos(fi), ny = ct, nz = st * Math.sin(fi);
                double balanco = 1.0 + 0.04 * FormaAzathoth.perlin(nx * 2 + t * 0.2 + camada * 3, ny * 2, nz * 2 - t * 0.15);
                double rr = r * escala * f.raio(nx, ny, nz) * balanco;
                int k = i * (lon + 1) + j;
                px[k] = (float) (nx * rr);
                py[k] = (float) (ny * rr);
                pz[k] = (float) (nz * rr);
                int a = (int) (FormaAzathoth.nevoa(nx, ny, nz, t, f.sem(), camada) * (camada == 0 ? 120 : 80) * fraca);
                cor[k] = (a << 24) | base;
            }
        }
        malha(m, vc, px, py, pz, cor, lat, lon, -1);
    }

    /** A borda acende (mais forte onde você a vê de lado): roxa na névoa, laranja na boca, ciano no caos. */
    private static void borda(Matrix4f m, VertexConsumer vc, double r, int lat, Forma f, Vec3 cam) {
        int lon = lat * 2;
        double t = f.t();
        int tom = f.tinta(0xDC5AFF, 0xFF8232, 0x5ADCFF, 0xFFC860, 0xFF4030);
        float[] px = new float[(lat + 1) * (lon + 1)], py = new float[px.length], pz = new float[px.length];
        int[] cor = new int[px.length];
        for (int i = 0; i <= lat; i++) {
            double teta = Math.PI * i / lat, st = Math.sin(teta), ct = Math.cos(teta);
            for (int j = 0; j <= lon; j++) {
                double fi = 2 * Math.PI * j / lon;
                double nx = st * Math.cos(fi), ny = ct, nz = st * Math.sin(fi);
                double rr = r * 1.015 * f.raio(nx, ny, nz);
                int k = i * (lon + 1) + j;
                px[k] = (float) (nx * rr);
                py[k] = (float) (ny * rr);
                pz[k] = (float) (nz * rr);
                double vx = px[k] - cam.x, vy = py[k] - cam.y, vz = pz[k] - cam.z;
                double vl = Math.sqrt(vx * vx + vy * vy + vz * vz);
                double de = vl < 1.0E-6 ? 0 : Math.abs(nx * vx + ny * vy + nz * vz) / vl;
                double brilho = Math.pow(1.0 - de, 3.0);
                int a = (int) Mth.clamp(brilho * 210 * (0.8 + 0.2 * Math.sin(t * 0.9 + fi * 3)) * (1 - 0.8 * f.p()[0]), 0, 255);
                cor[k] = (a << 24) | tom;
            }
        }
        malha(m, vc, px, py, pz, cor, lat, lon, -1);
    }

    // ---------------- Tentáculos ----------------

    private static void tentaculos(Matrix4f m, VertexConsumer vc, double r, Forma f, int seg, Vec3 cam) {
        double t = f.t();
        double[] p = f.p();
        // carne escura (com um pouco de luz em cima e contorno escuro: parecem tubos de verdade, não fitas)
        int escuro = f.tinta(0x4A423C, 0x4A1C16, 0x140A2A, 0x2A1A0A, 0x200608),
                listra = f.tinta(0x6E625A, 0x7A3424, 0x283C5A, 0x6A4A20, 0x501418),
                ponta = f.tinta(0x8A7C72, 0xFF9040, 0x50E0FF, 0xFFD080, 0xFF3A20);
        double acende = 1 - p[0];
        for (int i = 0; i < FormaAzathoth.TENTACULOS; i++) {
            Vec3[] pt = new Vec3[seg + 1];
            double[] gr = new double[seg + 1];
            int[] cor = new int[seg + 1];
            for (int k = 0; k <= seg; k++) {
                double sk = (double) k / seg;
                pt[k] = f.tentaculo(i, sk, r);
                gr[k] = FormaAzathoth.grossura(i, sk, r, p);
                double aceso = sk > 0.75 ? (sk - 0.75) / 0.25 * (0.7 + 0.3 * Math.sin(t * 2.0 + i)) * acende : 0;
                double faixa = 0.5 + 0.5 * Math.sin(sk * 40 - t * 3 + i);
                cor[k] = misturar(misturar(escuro, listra, faixa * (0.35 + 0.65 * acende)), ponta, Math.max(aceso, sk > 0.85 ? (sk - 0.85) * 3 * p[0] : 0));
            }
            tuboSombreado(m, vc, pt, gr, cor, 8, cam);
        }
    }

    /** Um tubo pelos pontos, com luz de cima e o contorno escurecendo (volume de verdade). */
    private static void tuboSombreado(Matrix4f m, VertexConsumer vc, Vec3[] pt, double[] grossura, int[] cor, int volta, Vec3 cam) {
        int seg = pt.length - 1;
        double lx = 0.35, ly = 0.85, lz = 0.25, ll = Math.sqrt(lx * lx + ly * ly + lz * lz);
        lx /= ll;
        ly /= ll;
        lz /= ll;
        Vec3[][] anel = new Vec3[seg + 1][volta + 1];
        int[][] cores = new int[seg + 1][volta + 1];
        for (int k = 0; k <= seg; k++) {
            Vec3 tg = pt[Math.min(seg, k + 1)].subtract(pt[Math.max(0, k - 1)]);
            tg = tg.lengthSqr() < 1.0E-9 ? new Vec3(0, 1, 0) : tg.normalize();
            Vec3 ref = Math.abs(tg.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            Vec3 a = tg.cross(ref).normalize(), b = tg.cross(a);
            Vec3 ver = cam.subtract(pt[k]);
            double vl = ver.length();
            ver = vl < 1.0E-6 ? new Vec3(0, 1, 0) : ver.scale(1.0 / vl);
            for (int q = 0; q <= volta; q++) {
                double ang = 2 * Math.PI * q / volta;
                Vec3 n = a.scale(Math.cos(ang)).add(b.scale(Math.sin(ang)));
                anel[k][q] = pt[k].add(n.scale(grossura[k]));
                double luz = Math.max(0, n.x * lx + n.y * ly + n.z * lz);
                double borda = Math.abs(n.dot(ver));
                cores[k][q] = escurecer(cor[k], (0.35 + 0.65 * luz) * (0.35 + 0.65 * Math.sqrt(borda)) * 1.25);
            }
        }
        for (int k = 0; k < seg; k++) {
            for (int q = 0; q < volta; q++) {
                v(m, vc, anel[k][q], cores[k][q], 255);
                v(m, vc, anel[k + 1][q], cores[k + 1][q], 255);
                v(m, vc, anel[k + 1][q + 1], cores[k + 1][q + 1], 255);
                v(m, vc, anel[k][q + 1], cores[k][q + 1], 255);
            }
        }
    }

    /**
     * As gavinhas do aglomerado: dezenas de tentáculos finos saindo das bolhas, ondulando, com a ponta enrolada em gancho
     * (espiral), como num desenho a nanquim.
     */
    private static void gavinhas(Matrix4f m, VertexConsumer vc, double r, Forma f, Vec3 cam, double aparente) {
        double pa = f.p()[0];
        if (pa < 0.05) return;
        double t = f.t();
        int sem = f.sem();
        int quantas = aparente < 0.2 ? 36 : 80;
        int seg = aparente < 0.2 ? 9 : 16;
        int escuro = 0x3A3430, claro = 0x766A60;
        for (int i = 0; i < quantas; i++) {
            double h1 = FormaAzathoth.h(sem, i, 61), h2 = FormaAzathoth.h(sem, i, 62), h3 = FormaAzathoth.h(sem, i, 63),
                    h4 = FormaAzathoth.h(sem, i, 64);
            double y = (1.0 - 2.0 * (i + 0.5) / quantas) * 0.85;
            double anel = Math.sqrt(Math.max(0, 1 - y * y));
            double fi = i * 2.399963 + h1 * 2.0;
            Vec3 d = new Vec3(Math.cos(fi) * anel, y, Math.sin(fi) * anel);
            Vec3 base = d.scale(r * f.raio(d.x, d.y, d.z) * 0.98);
            double L = r * (0.2 + 0.5 * h2) * pa;
            Vec3 ref = Math.abs(d.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            Vec3 u = d.cross(ref).normalize(), w = d.cross(u);
            double fase = h3 * 6.283, lado = h4 < 0.5 ? 1 : -1;
            Vec3[] pt = new Vec3[seg + 1];
            double[] gr = new double[seg + 1];
            int[] cor = new int[seg + 1];
            for (int k = 0; k <= seg; k++) {
                double sk = (double) k / seg;
                Vec3 p = base.add(d.scale(L * sk))
                        .add(u.scale(Math.sin(sk * 4 + t * 0.6 + fase) * L * 0.12 * sk))
                        .add(w.scale(Math.cos(sk * 3.3 - t * 0.5 + fase) * L * 0.12 * sk));
                if (sk > 0.55) {
                    // a ponta enrola num gancho
                    double q = (sk - 0.55) / 0.45, ang = q * 5.5 * lado + Math.sin(t * 0.4 + fase) * 0.4;
                    double rr = L * 0.17 * q;
                    p = p.add(u.scale((Math.cos(ang) - 1) * rr)).add(w.scale(Math.sin(ang) * rr)).subtract(d.scale(L * 0.25 * q * q));
                }
                pt[k] = p;
                gr[k] = Math.max(0.12, r * 0.012 * pa * (1.0 - 0.8 * sk));
                cor[k] = misturar(escuro, claro, 0.5 + 0.5 * Math.sin(sk * 22 + i));
            }
            tuboSombreado(m, vc, pt, gr, cor, 5, cam);
        }
    }

    private static int misturar(int a, int b, double f) {
        f = Mth.clamp(f, 0.0, 1.0);
        int r = (int) Mth.lerp(f, (a >> 16) & 255, (b >> 16) & 255);
        int g = (int) Mth.lerp(f, (a >> 8) & 255, (b >> 8) & 255);
        int bb = (int) Mth.lerp(f, a & 255, b & 255);
        return (r << 16) | (g << 8) | bb;
    }

    /** Um brilho em volta da ponta de cada tentáculo. */
    private static void pontasAcesas(Matrix4f m, VertexConsumer vc, double r, Forma f) {
        int tom = f.tinta(0xC060FF, 0xFF8A3A, 0x50D8FF, 0xFFC060, 0xFF4028);
        for (int i = 0; i < FormaAzathoth.TENTACULOS; i++) {
            Vec3 pt = f.tentaculo(i, 1.0, r);
            double g = FormaAzathoth.grossura(i, 1.0, r, f.p()) * 3.0;
            esferaSimples(m, vc, pt, g, 6, tom, (int) ((60 + 35 * Math.sin(f.t() * 2.0 + i)) * (1 - 0.85 * f.p()[0])));
        }
    }

    // ---------------- Olhos cegos ----------------

    private static final int OLHOS = 40;

    /** Onde fica cada olho neste quadro (null = escondido, perto da boca). */
    private record Olho(Vec3 n, Vec3 centro, Vec3 u, Vec3 w, double tam, double abre) {}

    private static Olho olho(int i, double r, Forma f, double acorda) {
        double t = f.t();
        int sem = f.sem();
        double ab = FormaAzathoth.abertura(t);
        double y = FormaAzathoth.h(sem, i, 11) * 2 - 1, fi = FormaAzathoth.h(sem, i, 12) * Math.PI * 2;
        double anel = Math.sqrt(Math.max(0, 1 - y * y));
        Vec3 n = new Vec3(Math.cos(fi) * anel, y, Math.sin(fi) * anel);
        // dentro (ou na beira) da boca não há olhos (acordando, todos aparecem)
        double angBoca = FormaAzathoth.anguloDaBoca(n.x, n.y, n.z, f.ax(), f.ay(), f.az());
        double angV = FormaAzathoth.aberturaVortice(t);
        double some = (f.p()[0] + (angBoca < ab * 1.4 ? f.p()[1] : 0) + (angBoca < angV * 1.25 ? f.p()[3] : 0)
                + (angBoca < 0.6 ? f.p()[4] : 0)) * (1 - acorda);
        double tam = r * (0.02 + 0.035 * FormaAzathoth.h(sem, i, 13)) * (1 - some) * (1 + 0.6 * acorda);
        if (tam < r * 0.004) return null;
        Vec3 centro = n.scale(r * f.raio(n.x, n.y, n.z) + r * 0.01);
        double abre = Mth.clamp(Math.sin(t * (0.15 + 0.3 * FormaAzathoth.h(sem, i, 14)) + FormaAzathoth.h(sem, i, 15) * 6.283) * 1.8 - 0.3,
                0.0, 1.0);
        abre = Math.max(abre, acorda);
        Vec3 ref = Math.abs(n.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 u = n.cross(ref).normalize(), w = n.cross(u);
        return new Olho(n, centro, u, w, tam, abre);
    }

    /**
     * Olhos leitosos e cegos, a pupila vagando sem olhar para nada.
     * Acordando: todos se abrem, ficam maiores, a íris pega fogo, a pupila vira uma fenda e todos olham para você.
     */
    private static void olhos(Matrix4f m, VertexConsumer vc, double r, Forma f, double acorda, Vec3 cam) {
        double t = f.t();
        for (int i = 0; i < OLHOS; i++) {
            Olho o = olho(i, r, f, acorda);
            if (o == null) continue;
            Vec3 centro = o.centro(), n = o.n(), u = o.u(), w = o.w();
            double tam = o.tam(), abre = o.abre();
            if (abre < 0.04) {
                elipse(m, vc, centro, u, w, tam, tam * 0.05, 0x2A0814, 0x2A0814);
                continue;
            }
            elipse(m, vc, centro, u, w, tam * 1.12, tam * (0.06 + 0.62 * abre) * 1.12, 0x5A0F1C, 0x3A0812);
            Vec3 frente = centro.add(n.scale(r * 0.001));
            elipse(m, vc, frente, u, w, tam, tam * 0.62 * abre, misturar(0xE6E0CF, 0xFFF2D6, acorda), misturar(0xB8B2A6, 0xC89060, acorda));
            Vec3 anda = u.scale(Math.sin(t * 0.2 + i) * 0.25 * tam).add(w.scale(Math.cos(t * 0.17 + i * 1.7) * 0.15 * tam * abre));
            if (acorda > 0) {
                Vec3 para = cam.subtract(centro);
                double pu = para.dot(u), pw = para.dot(w), l = Math.sqrt(pu * pu + pw * pw);
                Vec3 olhar = l < 1.0E-6 ? Vec3.ZERO : u.scale(pu / l * 0.3 * tam).add(w.scale(pw / l * 0.2 * tam * abre));
                anda = anda.scale(1 - acorda).add(olhar.scale(acorda));
            }
            Vec3 iris = frente.add(n.scale(r * 0.001)).add(anda);
            elipse(m, vc, iris, u, w, tam * 0.32, tam * 0.32 * abre, misturar(0xAAB2B9, 0xFFC030, acorda), misturar(0x9AA2A9, 0xC02810, acorda));
            if (acorda > 0.05) {
                elipse(m, vc, iris.add(n.scale(r * 0.001)), u, w, tam * 0.05 * (0.4 + 0.6 * acorda), tam * 0.27 * abre, 0x080000, 0x140000);
            }
        }
    }

    /** Acordando: cada olho brilha (luz somada). */
    private static void olhosAcesos(Matrix4f m, VertexConsumer vc, double r, Forma f, double acorda, Vec3 cam) {
        int alfa = (int) (170 * acorda);
        for (int i = 0; i < OLHOS; i++) {
            Olho o = olho(i, r, f, acorda);
            if (o == null || o.abre() < 0.1) continue;
            disco(m, vc, o.centro().add(o.n().scale(r * 0.004)), o.u(), o.w(), o.tam() * 1.9, 0xFFB040, alfa);
        }
    }

    /** Um disco de luz: forte no meio, sumindo na borda. */
    private static void disco(Matrix4f m, VertexConsumer vc, Vec3 c, Vec3 u, Vec3 w, double raio, int cor, int alfa) {
        int fatias = 20;
        for (int j = 0; j < fatias; j++) {
            double f0 = 2 * Math.PI * j / fatias, f1 = 2 * Math.PI * (j + 1) / fatias;
            Vec3 p0 = c.add(u.scale(Math.cos(f0) * raio)).add(w.scale(Math.sin(f0) * raio));
            Vec3 p1 = c.add(u.scale(Math.cos(f1) * raio)).add(w.scale(Math.sin(f1) * raio));
            v(m, vc, c, cor, alfa);
            v(m, vc, p0, cor, 0);
            v(m, vc, p1, cor, 0);
            v(m, vc, c, cor, alfa);
        }
    }

    // ---------------- Os tentáculos que saem atrás de comida (devorar ao acaso) ----------------

    private static void golpes(Matrix4f m, VertexConsumer vc, double r, Forma f, Vec3 centro, double tiques, int passe, Vec3 cam) {
        if (GOLPES.isEmpty()) return;
        int escuro = f.tinta(0x4A423C, 0x4A1C16, 0x140A2A, 0x2A1A0A, 0x200608),
                listra = f.tinta(0x6E625A, 0x7A3424, 0x283C5A, 0x6A4A20, 0x501418),
                ponta = f.tinta(0x8A7C72, 0xFF9040, 0x50E0FF, 0xFFD080, 0xFF3A20);
        double t = f.t();
        int seg = 28;
        for (int i = 0; i < GOLPES.size(); i++) {
            Golpe g = GOLPES.get(i);
            double sai = g.chega() - 20;
            if (tiques < sai) continue;
            double e;
            if (tiques < g.chega()) {
                double k = (tiques - sai) / 20.0;
                e = k * k * (3 - 2 * k);
            } else if (tiques < g.chega() + 10) {
                e = 1;
            } else {
                double k = Mth.clamp((tiques - g.chega() - 10) / 34.0, 0.0, 1.0);
                e = 1 - k * k * (3 - 2 * k);
            }
            if (e <= 0.01) continue;
            Vec3 alvo = new Vec3(g.x() - centro.x, g.y() - centro.y, g.z() - centro.z);
            double dist = alvo.length();
            if (dist < 1.0E-3) continue;
            Vec3 dir = alvo.scale(1.0 / dist);
            Vec3 base = dir.scale(r * f.raio(dir.x, dir.y, dir.z) * 0.92);
            Vec3 vao = alvo.subtract(base);
            double comp = vao.length();
            Vec3 ref = Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            Vec3 lado = dir.cross(ref).normalize();
            Vec3 controle = base.add(vao.scale(0.5)).add(0, comp * 0.22, 0).add(lado.scale(Math.sin(t * 1.7 + i * 2.3) * comp * 0.12));
            Vec3[] pt = new Vec3[seg + 1];
            for (int k = 0; k <= seg; k++) {
                double sk = e * k / seg, a = 1 - sk;
                Vec3 b = base.scale(a * a).add(controle.scale(2 * a * sk)).add(alvo.scale(sk * sk));
                pt[k] = b.add(lado.scale(Math.sin(sk * 9 - t * 4 + i) * comp * 0.015 * sk));
            }
            double g0 = Math.max(1.2, r * 0.045), g1 = Math.max(0.6, Math.min(g.raio() * 0.35, r * 0.012));
            if (passe == 1) {
                esferaSimples(m, vc, pt[seg], g1 * 3.5, 6, ponta, (int) (110 * e));
                continue;
            }
            double[] gr = new double[seg + 1];
            int[] cor = new int[seg + 1];
            for (int k = 0; k <= seg; k++) {
                double sk = (double) k / seg;
                gr[k] = Mth.lerp(sk, g0, g1);
                double faixa = 0.5 + 0.5 * Math.sin(sk * 30 - t * 5 + i);
                cor[k] = misturar(misturar(escuro, listra, faixa), ponta, sk > 0.8 ? (sk - 0.8) / 0.2 : 0);
            }
            tuboSombreado(m, vc, pt, gr, cor, 8, cam);
        }
    }

    /** Um tubo pelos pontos, com a grossura e a cor de cada ponto. */
    private static void tubo(Matrix4f m, VertexConsumer vc, Vec3[] pt, double[] grossura, int[] cor, int volta) {
        int seg = pt.length - 1;
        Vec3[][] anel = new Vec3[seg + 1][volta + 1];
        for (int k = 0; k <= seg; k++) {
            Vec3 tg = pt[Math.min(seg, k + 1)].subtract(pt[Math.max(0, k - 1)]);
            tg = tg.lengthSqr() < 1.0E-9 ? new Vec3(0, 1, 0) : tg.normalize();
            Vec3 ref = Math.abs(tg.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            Vec3 a = tg.cross(ref).normalize(), b = tg.cross(a);
            for (int q = 0; q <= volta; q++) {
                double ang = 2 * Math.PI * q / volta;
                anel[k][q] = pt[k].add(a.scale(Math.cos(ang) * grossura[k])).add(b.scale(Math.sin(ang) * grossura[k]));
            }
        }
        for (int k = 0; k < seg; k++) {
            for (int q = 0; q < volta; q++) {
                v(m, vc, anel[k][q], cor[k], 255);
                v(m, vc, anel[k + 1][q], cor[k + 1], 255);
                v(m, vc, anel[k + 1][q + 1], cor[k + 1], 255);
                v(m, vc, anel[k][q + 1], cor[k], 255);
            }
        }
    }

    // ---------------- A onda do despertar ----------------

    /** Uma casca de luz branca saindo dele (vista de fora; a borda brilha mais). */
    private static void ondaDoFim(Matrix4f m, VertexConsumer vc, double raio, Vec3 cam, double t) {
        int lat = 28, lon = lat * 2;
        float[] px = new float[(lat + 1) * (lon + 1)], py = new float[px.length], pz = new float[px.length];
        int[] cor = new int[px.length];
        double pulso = 0.85 + 0.15 * Math.sin(t * 0.9);
        for (int i = 0; i <= lat; i++) {
            double teta = Math.PI * i / lat, st = Math.sin(teta), ct = Math.cos(teta);
            for (int j = 0; j <= lon; j++) {
                double fi = 2 * Math.PI * j / lon;
                double nx = st * Math.cos(fi), ny = ct, nz = st * Math.sin(fi);
                int k = i * (lon + 1) + j;
                px[k] = (float) (nx * raio);
                py[k] = (float) (ny * raio);
                pz[k] = (float) (nz * raio);
                double vx = px[k] - cam.x, vy = py[k] - cam.y, vz = pz[k] - cam.z;
                double vl = Math.sqrt(vx * vx + vy * vy + vz * vz);
                double de = vl < 1.0E-6 ? 0 : Math.abs(nx * vx + ny * vy + nz * vz) / vl;
                double borda = Math.pow(1.0 - de, 2.0);
                int a = (int) Mth.clamp((30 + 200 * borda) * pulso, 0, 255);
                cor[k] = (a << 24) | (borda > 0.6 ? 0xFFFFFF : 0xE6D6FF);
            }
        }
        malha(m, vc, px, py, pz, cor, lat, lon, -1);
    }

    private static void elipse(Matrix4f m, VertexConsumer vc, Vec3 c, Vec3 u, Vec3 w, double a, double b, int corMeio, int corBorda) {
        int fatias = 24;
        for (int j = 0; j < fatias; j++) {
            double f0 = 2 * Math.PI * j / fatias, f1 = 2 * Math.PI * (j + 1) / fatias;
            Vec3 p0 = c.add(u.scale(Math.cos(f0) * a)).add(w.scale(Math.sin(f0) * b));
            Vec3 p1 = c.add(u.scale(Math.cos(f1) * a)).add(w.scale(Math.sin(f1) * b));
            v(m, vc, c, corMeio, 255);
            v(m, vc, p0, corBorda, 255);
            v(m, vc, p1, corBorda, 255);
            v(m, vc, c, corMeio, 255);
        }
    }

    // ---------------- Os dentes (forma da boca) ----------------

    /** Fileiras de dentes na parede de dentro da boca, apontando para o centro dela. */
    private static void dentes(Matrix4f m, VertexConsumer vc, double r, Forma f) {
        double pb = f.p()[1];
        if (pb < 0.02) return;
        double t = f.t();
        Vec3 a = new Vec3(f.ax(), f.ay(), f.az());
        Vec3 ref = Math.abs(a.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 u = a.cross(ref).normalize(), w = a.cross(u);
        double ab = FormaAzathoth.abertura(t);
        for (int fileira = 0; fileira < 3; fileira++) {
            double angFileira = ab * (0.93 - 0.2 * fileira);
            int quantos = 44 - 6 * fileira;
            for (int j = 0; j < quantos; j++) {
                double fi = 2 * Math.PI * j / quantos + fileira * 0.31;
                Vec3 radial = u.scale(Math.cos(fi)).add(w.scale(Math.sin(fi)));
                Vec3 dir = a.scale(Math.cos(angFileira)).add(radial.scale(Math.sin(angFileira)));
                Vec3 base = dir.scale(r * f.raio(dir.x, dir.y, dir.z));
                double h = FormaAzathoth.h(f.sem(), fileira * 100 + j, 31);
                double comp = r * (0.075 - 0.016 * fileira) * pb * (0.75 + 0.5 * h);
                // aponta para o meio da boca e um pouco para fora
                Vec3 ponta = a.scale(0.5).subtract(radial.scale(0.86)).normalize();
                dente(m, vc, base, ponta, comp, comp * 0.3);
            }
        }
    }

    private static void dente(Matrix4f m, VertexConsumer vc, Vec3 base, Vec3 dir, double comp, double largura) {
        Vec3 ref = Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 e1 = dir.cross(ref).normalize().scale(largura), e2 = dir.cross(e1.normalize()).scale(largura);
        Vec3 ponta = base.add(dir.scale(comp));
        Vec3[] pe = {base.add(e1), base.add(e2), base.subtract(e1), base.subtract(e2)};
        int raiz = 0x8C6E4E, topo = 0xEFE6CC;
        for (int k = 0; k < 4; k++) {
            Vec3 p0 = pe[k], p1 = pe[(k + 1) % 4];
            v(m, vc, p0, raiz, 255);
            v(m, vc, p1, raiz, 255);
            v(m, vc, ponta, topo, 255);
            v(m, vc, ponta, topo, 255);
        }
    }

    // ---------------- Forma A: o aglomerado de bolhas ----------------

    private static final int BOLHAS = 170;

    /**
     * Bolhas de todos os tamanhos cobrindo a massa (poucas enormes, muitas pequenas), saltando para fora dela, cada uma
     * respirando; as grandes têm bolhinhas grudadas. Luz de cima e bordas escuras (cara de desenho a nanquim).
     * Uma em cada três é um olho (que pisca e olha para um lado); uma em cada cinco é uma boca com duas fileiras de dentes.
     */
    private static void bolhas(Matrix4f m, VertexConsumer vc, double r, Forma f, Vec3 cam, double aparente) {
        double pa = f.p()[0];
        if (pa < 0.03) return;
        double t = f.t();
        int sem = f.sem();
        boolean perto = aparente > 0.35;
        int quantas = aparente < 0.12 ? 90 : BOLHAS;
        int lat = aparente < 0.12 ? 4 : (perto ? 7 : 5);
        double lx = 0.35, ly = 0.85, lz = 0.25, ll = Math.sqrt(lx * lx + ly * ly + lz * lz);
        lx /= ll;
        ly /= ll;
        lz /= ll;
        int[] tons = {0xE4DED4, 0xCFC8BC, 0xB8B0A4, 0xA0988E, 0xD8D0C0};
        for (int i = 0; i < quantas; i++) {
            double h1 = FormaAzathoth.h(sem, i, 51), h2 = FormaAzathoth.h(sem, i, 52), h3 = FormaAzathoth.h(sem, i, 53);
            double y = 1.0 - 2.0 * (i + 0.5) / quantas;
            double anel = Math.sqrt(Math.max(0, 1 - y * y));
            double fi = i * 2.399963 + h1 * 0.6 + t * 0.006 * (h2 - 0.5);
            Vec3 d = new Vec3(Math.cos(fi) * anel, y, Math.sin(fi) * anel);
            double grande = h3 > 0.94 ? 0.2 : 0.025 + 0.12 * h3 * h3 * h3;
            double tam = r * grande * pa * (1 + 0.07 * Math.sin(t * 0.6 + i * 1.7));
            if (tam < 0.3) continue;
            // salta para fora da massa: o centro fica só um pouco para dentro da superfície
            Vec3 c = d.scale(r * f.raio(d.x, d.y, d.z) - tam * 0.35);
            int tom = tons[(int) (h2 * tons.length) % tons.length];
            esferaSombreada(m, vc, c, tam, lat, cam, lx, ly, lz, tom);
            Vec3 ref = Math.abs(d.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            Vec3 u = d.cross(ref).normalize(), w = d.cross(u);
            // bolhinhas grudadas nas grandes
            if (perto && tam > r * 0.06) {
                for (int k = 0; k < 4; k++) {
                    double a1 = k * 1.5708 + h1 * 6.283, inc = 0.6 + 0.3 * FormaAzathoth.h(sem, i * 7 + k, 54);
                    Vec3 dd = d.scale(Math.cos(inc)).add(u.scale(Math.sin(inc) * Math.cos(a1))).add(w.scale(Math.sin(inc) * Math.sin(a1)));
                    double tt = tam * (0.25 + 0.2 * FormaAzathoth.h(sem, i * 7 + k, 55));
                    esferaSombreada(m, vc, c.add(dd.scale(tam * 0.95)), tt, 5, cam, lx, ly, lz, tons[(k + i) % tons.length]);
                }
            }
            Vec3 frente = c.add(d.scale(tam * 1.002));
            if (i % 3 == 0) {
                // um olho: esclera clara, íris escura, pupila preta (cada um olhando para um lado)
                double abre = Mth.clamp(Math.sin(t * (0.12 + 0.2 * h1) + h2 * 6.283) * 2.0 + 0.6, 0.12, 1.0);
                elipse(m, vc, frente, u, w, tam * 0.66, tam * 0.66 * abre, 0xF4F0E6, 0xC0B8AC);
                Vec3 anda = u.scale(Math.sin(t * 0.25 + i) * 0.2 * tam).add(w.scale(Math.cos(t * 0.21 + i) * 0.14 * tam * abre));
                elipse(m, vc, frente.add(d.scale(tam * 0.01)).add(anda), u, w, tam * 0.3, tam * 0.3 * abre, 0x3E3833, 0x221E1A);
                elipse(m, vc, frente.add(d.scale(tam * 0.02)).add(anda), u, w, tam * 0.13, tam * 0.13 * abre, 0x030303, 0x030303);
            } else if (i % 5 == 0) {
                // uma boca: uma fenda preta com duas fileiras de dentinhos
                double abre = 0.3 + 0.2 * Math.sin(t * 0.8 + i);
                elipse(m, vc, frente, u, w, tam * 0.7, tam * 0.7 * abre, 0x060303, 0x1A0C0A);
                int dentes = perto ? 9 : 5;
                for (int k = 0; k < dentes; k++) {
                    double a1 = (k + 0.5) / dentes * Math.PI;
                    Vec3 base = frente.add(u.scale(Math.cos(a1) * tam * 0.6));
                    double alt = tam * 0.7 * abre * 0.85 * Math.sin(a1);
                    dente(m, vc, base.add(w.scale(alt)), w.scale(-1), tam * 0.2, tam * 0.05);
                    dente(m, vc, base.subtract(w.scale(alt)), w, tam * 0.2, tam * 0.05);
                }
            }
        }
    }

    /** Uma esfera com luz de cima e bordas escurecendo (o contorno escuro do desenho). */
    private static void esferaSombreada(Matrix4f m, VertexConsumer vc, Vec3 c, double raio, int lat, Vec3 cam,
                                        double lx, double ly, double lz, int cor) {
        int lon = lat * 2;
        float[] px = new float[(lat + 1) * (lon + 1)], py = new float[px.length], pz = new float[px.length];
        int[] cores = new int[px.length];
        double vx0 = cam.x - c.x, vy0 = cam.y - c.y, vz0 = cam.z - c.z;
        double vl = Math.sqrt(vx0 * vx0 + vy0 * vy0 + vz0 * vz0);
        if (vl < 1.0E-6) vl = 1;
        vx0 /= vl;
        vy0 /= vl;
        vz0 /= vl;
        for (int i = 0; i <= lat; i++) {
            double teta = Math.PI * i / lat, st = Math.sin(teta), ct = Math.cos(teta);
            for (int j = 0; j <= lon; j++) {
                double fi = 2 * Math.PI * j / lon;
                double nx = st * Math.cos(fi), ny = ct, nz = st * Math.sin(fi);
                int k = i * (lon + 1) + j;
                px[k] = (float) (c.x + nx * raio);
                py[k] = (float) (c.y + ny * raio);
                pz[k] = (float) (c.z + nz * raio);
                double luz = Math.max(0, nx * lx + ny * ly + nz * lz);
                double borda = Math.abs(nx * vx0 + ny * vy0 + nz * vz0);
                double f = (0.3 + 0.7 * luz) * (0.25 + 0.75 * Math.pow(borda, 0.55));
                cores[k] = escurecer(cor, f);
            }
        }
        malha(m, vc, px, py, pz, cores, lat, lon, 255);
    }

    // ---------------- Forma D: o vórtice (anéis de dentes descendo em espiral até o olho) ----------------

    private static void dentesDoVortice(Matrix4f m, VertexConsumer vc, double r, Forma f) {
        double pd = f.p()[FormaAzathoth.VORTICE];
        if (pd < 0.02) return;
        double t = f.t();
        Vec3 a = new Vec3(f.ax(), f.ay(), f.az());
        double[] b = FormaAzathoth.base(f.ax(), f.ay(), f.az());
        Vec3 u = new Vec3(b[0], b[1], b[2]), w = new Vec3(b[3], b[4], b[5]);
        double ab = FormaAzathoth.aberturaVortice(t);
        for (int anel = 0; anel < 6; anel++) {
            double angAnel = ab * (0.92 - 0.14 * anel);
            int quantos = 40 - 4 * anel;
            // cada anel gira para um lado: a boca parece um redemoinho
            double giro = t * 0.06 * (anel % 2 == 0 ? 1 : -1) + anel * 0.35;
            for (int j = 0; j < quantos; j++) {
                double fi = 2 * Math.PI * j / quantos + giro;
                Vec3 radial = u.scale(Math.cos(fi)).add(w.scale(Math.sin(fi)));
                Vec3 dir = a.scale(Math.cos(angAnel)).add(radial.scale(Math.sin(angAnel)));
                Vec3 base = dir.scale(r * f.raio(dir.x, dir.y, dir.z));
                double h = FormaAzathoth.h(f.sem(), anel * 100 + j, 41);
                double comp = r * (0.06 - 0.007 * anel) * pd * (0.75 + 0.5 * h);
                Vec3 ponta = a.scale(-0.35).subtract(radial).normalize();
                dente(m, vc, base, ponta, comp, comp * 0.28);
            }
        }
    }

    /** O olho no fundo do vórtice: sólido (passe 0) e a luz em volta (passe 1). */
    private static void olhoDoVortice(Matrix4f m, VertexConsumer vc, double r, Forma f, Vec3 cam, int passe) {
        double pd = f.p()[FormaAzathoth.VORTICE];
        if (pd < 0.02) return;
        Vec3 a = new Vec3(f.ax(), f.ay(), f.az());
        Vec3 c = a.scale(r * 0.1);
        double raio = r * 0.11 * pd;
        double[] b = FormaAzathoth.base(f.ax(), f.ay(), f.az());
        Vec3 u = new Vec3(b[0], b[1], b[2]), w = new Vec3(b[3], b[4], b[5]);
        if (passe == 0) {
            esferaSimples(m, vc, c, raio, 10, 0xF2D2A0, 255);
            Vec3 frente = c.add(a.scale(raio * 1.01));
            elipse(m, vc, frente, u, w, raio * 0.62, raio * 0.62, 0xFFB040, 0xC04010);
            // a pupila: uma fenda que segue você
            elipse(m, vc, frente.add(a.scale(raio * 0.01)), u, w, raio * 0.12, raio * 0.5, 0x060000, 0x100200);
            return;
        }
        disco(m, vc, c.add(a.scale(raio * 1.05)), u, w, raio * 3.2, 0xFFA040, (int) (200 * pd));
    }

    // ---------------- Forma E: a fera (garras, núcleo e o buraco negro atrás) ----------------

    private static void garras(Matrix4f m, VertexConsumer vc, double r, Forma f) {
        double pe = f.p()[FormaAzathoth.FERA];
        if (pe < 0.05) return;
        for (int i = 0; i < FormaAzathoth.MEMBROS; i++) {
            Vec3 ponta = f.tentaculo(i, 1.0, r), antes = f.tentaculo(i, 0.94, r);
            Vec3 dir = ponta.subtract(antes);
            if (dir.lengthSqr() < 1.0E-9) continue;
            dir = dir.normalize();
            Vec3 ref = Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            Vec3 lado = dir.cross(ref).normalize();
            double comp = r * 0.07 * pe, larg = r * 0.016 * pe;
            // três garras abertas na ponta de cada membro
            for (int k = -1; k <= 1; k++) {
                Vec3 d = dir.add(lado.scale(k * 0.45)).normalize();
                dente(m, vc, ponta, d, comp, larg);
            }
        }
    }

    private static void nucleoDaFera(Matrix4f m, VertexConsumer vc, double r, Forma f, org.joml.Vector3f esq, org.joml.Vector3f cima) {
        double pe = f.p()[FormaAzathoth.FERA];
        if (pe < 0.02) return;
        Vec3 a = new Vec3(f.ax(), f.ay(), f.az());
        Vec3 c = a.scale(r * 0.6);
        double pulso = 0.8 + 0.2 * Math.sin(f.t() * 2.2);
        esferaSimples(m, vc, c, r * 0.12 * pe, 8, 0xFF3018, (int) (220 * pe * pulso));
        disco(m, vc, c, new Vec3(esq.x(), esq.y(), esq.z()), new Vec3(cima.x(), cima.y(), cima.z()), r * 0.45 * pe, 0xFF2A10,
                (int) (150 * pe * pulso));
    }

    /**
     * O buraco negro atrás da fera: a sombra (um disco preto que esconde o que está atrás, passe 0) e a luz presa em volta
     * (o anel de fótons e o disco de acreção inclinado, passe 1).
     */
    private static void buracoNegro(Matrix4f m, VertexConsumer vc, double r, Forma f, org.joml.Vector3f esq, org.joml.Vector3f cima, int passe) {
        double pe = f.p()[FormaAzathoth.FERA];
        if (pe < 0.02) return;
        Vec3 a = new Vec3(f.ax(), f.ay(), f.az());
        Vec3 c = a.scale(-r * 1.8);
        double R = r * 0.5 * pe;
        Vec3 l = new Vec3(esq.x(), esq.y(), esq.z()), u = new Vec3(cima.x(), cima.y(), cima.z());
        if (passe == 0) {
            int fatias = 48;
            for (int j = 0; j < fatias; j++) {
                double f0 = 2 * Math.PI * j / fatias, f1 = 2 * Math.PI * (j + 1) / fatias;
                Vec3 p0 = c.add(l.scale(Math.cos(f0) * R)).add(u.scale(Math.sin(f0) * R));
                Vec3 p1 = c.add(l.scale(Math.cos(f1) * R)).add(u.scale(Math.sin(f1) * R));
                v(m, vc, c, 0x000000, 255);
                v(m, vc, p0, 0x000000, 255);
                v(m, vc, p1, 0x000000, 255);
                v(m, vc, c, 0x000000, 255);
            }
            return;
        }
        int a1 = (int) (230 * pe), a2 = (int) (140 * pe);
        // o anel de fótons (sempre de frente para você)
        anelEm(m, vc, c, l, u, R * 1.0, R * 1.12, 0xFFF0D0, a1, 0xFF9040, 0);
        // o disco de acreção, inclinado, girando
        double[] e = FormaAzathoth.coluna(f.ax(), f.ay(), f.az());
        Vec3 col = new Vec3(e[0], e[1], e[2]);
        Vec3 n = col.add(a.scale(0.4)).normalize();
        Vec3 d1 = a.cross(n);
        if (d1.lengthSqr() < 1.0E-9) d1 = l;
        d1 = d1.normalize();
        Vec3 d2 = n.cross(d1).normalize();
        double giro = f.t() * 0.4;
        Vec3 g1 = d1.scale(Math.cos(giro)).add(d2.scale(Math.sin(giro))), g2 = d2.scale(Math.cos(giro)).subtract(d1.scale(Math.sin(giro)));
        anelEm(m, vc, c, g1, g2, R * 1.25, R * 1.9, 0xFFD080, a2, 0xFF5020, 0);
        anelEm(m, vc, c, g1, g2, R * 1.9, R * 2.8, 0xFF5020, a2 / 2, 0x601008, 0);
    }

    /** Um anel no plano (eu, ev), do raio r0 (cor c0) ao r1 (cor c1). */
    private static void anelEm(Matrix4f m, VertexConsumer vc, Vec3 c, Vec3 eu, Vec3 ev, double r0, double r1, int c0, int a0, int c1, int a1) {
        int fatias = 64;
        for (int j = 0; j < fatias; j++) {
            double f0 = 2 * Math.PI * j / fatias, f1 = 2 * Math.PI * (j + 1) / fatias;
            Vec3 d0 = eu.scale(Math.cos(f0)).add(ev.scale(Math.sin(f0))), d1 = eu.scale(Math.cos(f1)).add(ev.scale(Math.sin(f1)));
            v(m, vc, c.add(d0.scale(r0)), c0, a0);
            v(m, vc, c.add(d0.scale(r1)), c1, a1);
            v(m, vc, c.add(d1.scale(r1)), c1, a1);
            v(m, vc, c.add(d1.scale(r0)), c0, a0);
        }
    }

    // ---------------- A corte ----------------

    private static void corte(Matrix4f m, VertexConsumer vc, double r, double t, int sem, int lat) {
        int n = 10;
        for (int k = 0; k < n; k++) {
            // cada um na sua órbita (inclinada, de tamanho e velocidade próprios): nada de anel redondo
            double h1 = FormaAzathoth.h(sem, k, 23), h2 = FormaAzathoth.h(sem, k, 24), h3 = FormaAzathoth.h(sem, k, 25);
            double ang = 2 * Math.PI * h1 + t * (0.03 + 0.05 * h2) * (k % 2 == 0 ? 1 : -1);
            double orbita = r * (1.5 + 0.9 * h3);
            double incl = (h2 - 0.5) * 1.6;
            double danca = Math.sin(t * 0.7 + k * 1.3) * r * 0.18;
            double ox = Math.cos(ang) * orbita, oz = Math.sin(ang) * orbita;
            Vec3 c = new Vec3(ox, oz * Math.sin(incl) + danca, oz * Math.cos(incl));
            double tam = r * 0.07 * (0.8 + 0.4 * FormaAzathoth.h(sem, k, 21));
            int tom = (int) (FormaAzathoth.h(sem, k, 22) * 3);
            int cor = tom == 0 ? 0x9AA58A : (tom == 1 ? 0x8C7FA0 : 0xA7967D);
            bolha(m, vc, c, tam, lat, t * 1.6 + k, sem + 1000 * (k + 1), cor);
        }
    }

    private static void bolha(Matrix4f m, VertexConsumer vc, Vec3 c, double tam, int lat, double t, int sem, int cor) {
        int lon = lat * 2;
        float[] px = new float[(lat + 1) * (lon + 1)], py = new float[px.length], pz = new float[px.length];
        int[] cores = new int[px.length];
        for (int i = 0; i <= lat; i++) {
            double teta = Math.PI * i / lat, st = Math.sin(teta), ct = Math.cos(teta);
            for (int j = 0; j <= lon; j++) {
                double fi = 2 * Math.PI * j / lon;
                double nx = st * Math.cos(fi), ny = ct, nz = st * Math.sin(fi);
                double rr = tam * (1.0 + 0.3 * FormaAzathoth.perlin(nx * 2.0 + t * 0.4, ny * 2.0 + sem * 0.001, nz * 2.0 - t * 0.3));
                int k = i * (lon + 1) + j;
                px[k] = (float) (c.x + nx * rr);
                py[k] = (float) (c.y + ny * rr);
                pz[k] = (float) (c.z + nz * rr);
                double sombra = 0.55 + 0.45 * (ny * 0.5 + 0.5);
                cores[k] = escurecer(cor, sombra);
            }
        }
        malha(m, vc, px, py, pz, cores, lat, lon, 255);
    }

    private static int escurecer(int cor, double f) {
        int r = (int) (((cor >> 16) & 255) * f), g = (int) (((cor >> 8) & 255) * f), b = (int) ((cor & 255) * f);
        return (r << 16) | (g << 8) | b;
    }

    // ---------------- Halo (luz própria) ----------------

    private static void halo(Matrix4f m, VertexConsumer vc, double r, Forma f) {
        int fatias = 96;
        // um brilho fraco e curto (o halo grande o deixava com cara de bola de luz redonda)
        float pulso = (float) ((0.8 + 0.2 * Math.sin(f.t() * 0.55)) * 0.45 * (1 - 0.9 * f.p()[0]));
        if (pulso < 0.02F) return;
        int claro = f.tinta(0xFF9AFF, 0xFFB070, 0x9AF0FF, 0xFFE0A0, 0xFF7060),
                meio = f.tinta(0xB040FF, 0xFF6020, 0x40B0FF, 0xD08020, 0xB01020),
                fundo = f.tinta(0x3010A0, 0x601808, 0x103070, 0x402008, 0x200008);
        for (int j = 0; j < fatias; j++) {
            float f0 = (float) (2 * Math.PI * j / fatias), f1 = (float) (2 * Math.PI * (j + 1) / fatias);
            anel(m, vc, (float) (r * 0.9), (float) (r * 1.35), f0, f1, claro, (int) (150 * pulso), meio, (int) (90 * pulso));
            anel(m, vc, (float) (r * 1.35), (float) (r * 1.8), f0, f1, meio, (int) (90 * pulso), fundo, 0);
        }
    }

    private static void anel(Matrix4f m, VertexConsumer vc, float r0, float r1, float f0, float f1, int c0, int a0, int c1, int a1) {
        vc.addVertex(m, r0 * Mth.cos(f0), r0 * Mth.sin(f0), 0).setColor((c0 >> 16) & 255, (c0 >> 8) & 255, c0 & 255, a0);
        vc.addVertex(m, r1 * Mth.cos(f0), r1 * Mth.sin(f0), 0).setColor((c1 >> 16) & 255, (c1 >> 8) & 255, c1 & 255, a1);
        vc.addVertex(m, r1 * Mth.cos(f1), r1 * Mth.sin(f1), 0).setColor((c1 >> 16) & 255, (c1 >> 8) & 255, c1 & 255, a1);
        vc.addVertex(m, r0 * Mth.cos(f1), r0 * Mth.sin(f1), 0).setColor((c0 >> 16) & 255, (c0 >> 8) & 255, c0 & 255, a0);
    }

    private static void esferaSimples(Matrix4f m, VertexConsumer vc, Vec3 c, double raio, int lat, int cor, int alfa) {
        int lon = lat * 2;
        for (int i = 0; i < lat; i++) {
            double t0 = Math.PI * i / lat, t1 = Math.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                double p0 = 2 * Math.PI * j / lon, p1 = 2 * Math.PI * (j + 1) / lon;
                v(m, vc, esfera(c, raio, t0, p0), cor, alfa);
                v(m, vc, esfera(c, raio, t1, p0), cor, alfa);
                v(m, vc, esfera(c, raio, t1, p1), cor, alfa);
                v(m, vc, esfera(c, raio, t0, p1), cor, alfa);
            }
        }
    }

    private static Vec3 esfera(Vec3 c, double r, double teta, double fi) {
        return new Vec3(c.x + r * Math.sin(teta) * Math.cos(fi), c.y + r * Math.cos(teta), c.z + r * Math.sin(teta) * Math.sin(fi));
    }

    private static void v(Matrix4f m, VertexConsumer vc, Vec3 p, int cor, int alfa) {
        vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor((cor >> 16) & 255, (cor >> 8) & 255, cor & 255, alfa);
    }

    // =====================================================================
    // A tela: distorção, cores separando, brilho somado (efeito de tela)
    // =====================================================================

    private static final ResourceLocation EFEITO = ResourceLocation.withDefaultNamespace("shaders/post/onipotencia_azathoth.json");
    private static Method carregar, atual, desligar;
    private static boolean procurou = false, quebrado = false;
    /** O efeito de tela dele está ligado agora. */
    public static boolean ativa = false;

    private static void procurar() {
        if (procurou) return;
        procurou = true;
        try {
            for (Method mt : GameRenderer.class.getDeclaredMethods()) {
                Class<?>[] p = mt.getParameterTypes();
                if (mt.getName().equals("loadEffect") && p.length == 1 && p[0] == ResourceLocation.class) carregar = mt;
                else if (mt.getName().equals("shutdownEffect") && p.length == 0) desligar = mt;
                else if (mt.getReturnType() == PostChain.class && p.length == 0) atual = mt;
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

    private static void tela(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        GameRenderer gr = mc.gameRenderer;
        procurar();
        if (quebrado) return;
        if (!quer() || mc.level == null) {
            if (ativa && ehNosso(efeitoAtual(gr))) {
                try {
                    desligar.invoke(gr);
                } catch (Throwable ignored) {
                    // nada
                }
            }
            ativa = false;
            return;
        }
        PostChain pc = efeitoAtual(gr);
        if (!ehNosso(pc)) {
            if (pc != null) return; // outro efeito ainda está ligado (ele dá a vez no próximo quadro)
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
        ativa = true;
        // onde ele está na tela (o mais perto)
        Vec3 cam = event.getCamera().getPosition();
        Ser alvo = null;
        double melhor = Double.MAX_VALUE;
        for (Ser s : SERES) {
            double d = centro(s, 1.0F).distanceTo(cam) / Math.max(1.0, s.raio());
            if (d < melhor) {
                melhor = d;
                alvo = s;
            }
        }
        float cx = 0.5F, cy = 0.5F, raioTela = 0, naTela = 0;
        if (alvo != null) {
            Vec3 rel = centro(alvo, 1.0F).subtract(cam);
            double r = alvo.raio() * crescimento(alvo, mc.level.getGameTime());
            double esc = 1.0; // a posição de verdade (x e y na tela valem mesmo além do alcance da câmera)
            Matrix4f proj = event.getProjectionMatrix(), vista = event.getModelViewMatrix();
            Vector4f c = projetar(proj, vista, rel.scale(esc));
            if (c.w > 0.05F) {
                cx = c.x / c.w * 0.5F + 0.5F;
                cy = c.y / c.w * 0.5F + 0.5F;
                org.joml.Vector3f cima = event.getCamera().getUpVector();
                Vec3 borda = rel.scale(esc).add(cima.x() * r * esc, cima.y() * r * esc, cima.z() * r * esc);
                Vector4f b = projetar(proj, vista, borda);
                if (b.w > 0.05F) {
                    float bx = b.x / b.w * 0.5F + 0.5F, by = b.y / b.w * 0.5F + 0.5F;
                    float aspecto = (float) mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());
                    float dx = (bx - cx) * aspecto, dy = by - cy;
                    raioTela = (float) Math.sqrt(dx * dx + dy * dy);
                }
                naTela = cx > -0.5F && cx < 1.5F && cy > -0.5F && cy < 1.5F ? 1.0F : 0.0F;
            }
        }
        pc.setUniform("Forca", forca);
        pc.setUniform("Tempo", (mc.level.getGameTime() % 100000L) / 20.0F);
        pc.setUniform("CentroX", cx);
        pc.setUniform("CentroY", cy);
        pc.setUniform("RaioTela", raioTela);
        pc.setUniform("NaTela", naTela);
    }

    private static Vector4f projetar(Matrix4f proj, Matrix4f vista, Vec3 relativo) {
        Vector4f v = new Vector4f((float) relativo.x, (float) relativo.y, (float) relativo.z, 1.0F);
        vista.transform(v);
        proj.transform(v);
        return v;
    }
}
