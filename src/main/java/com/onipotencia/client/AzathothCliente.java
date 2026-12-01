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
 * Azathoth no cliente: o som, a tela, a câmera e o desenho (a geometria em client/DesenhoAzathoth).
 *
 * - O corpo é o mesmo do servidor (FormaAzathoth): a cabeça é um buraco negro, preso pelo pescoço a um corpo comprido de
 *   carapaça em placas, oito patas articuladas, a boca-olho vermelha no peito e dezenas de tentáculos pendurados; em volta,
 *   as rochas do que ele devorou girando e caindo no buraco negro.
 * - Ele fica no lugar e no tamanho de verdade, em dois passes: o de longe (antes do terreno, com uma projeção que enxerga
 *   até onde ele vai) e o de perto (com o terreno na frente dele quando está na frente).
 * - Andando, os tentáculos se arrastam para trás; caçando, as patas de baixo se esticam e os tentáculos saem atrás da
 *   comida (os golpes); acordando, ele se ergue, abre as patas, o buraco negro cresce e os olhos do corpo se abrem.
 * - Flauta e tambor monótonos, mais altos quanto mais perto; a tela distorce, as cores se separam e a câmera respira.
 * - Acordando, a onda sai dele e atravessa o mundo (um clarão branco quando ela passa por você).
 */
public final class AzathothCliente {
    private AzathothCliente() {}

    private record Ser(double x, double y, double z, float raio, int semente, long nascimento, double ax, double ay, double az,
                       long despertar, double vx, double vy, double vz, long recebido) {}

    /** Um tentáculo que saiu atrás de comida: o ponto, o raio da mordida e o tique em que chega. */
    private record Golpe(double x, double y, double z, double raio, long chega) {}

    private static final List<Ser> SERES = new ArrayList<>();
    private static final List<Golpe> GOLPES = new ArrayList<>();
    /**
     * Onde cada um aparece (suavizado): semente -> {x, y, z antes; x, y, z agora; eixo x, y, z agora; fome (caçando, 0 a 1);
     * velocidade suavizada x, y, z; eixo x, y, z antes}.
     */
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
        double[] m = MOSTRADO.get(s.semente());
        double vel = m == null ? 0 : Math.sqrt(Math.pow(m[3] - m[0], 2) + Math.pow(m[4] - m[1], 2) + Math.pow(m[5] - m[2], 2));
        String estado = s.despertar() >= 0 ? "ACORDANDO" : (m != null && m[9] > 0.3 ? "caçando" : (vel > 0.05 ? "andando" : "parado"));
        float alcance = alcanceReal > 0 ? alcanceReal : mc.gameRenderer.getDepthFar();
        String como = alcance >= alcanceNecessarioReal * 0.98F ? "câmera do jogo" : "passe de longe";
        event.getLeft().add(String.format(java.util.Locale.ROOT, "Azathoth: %.0f blocos · %.0f de altura · %s · câmera %.0f/%.0f (%s)",
                d, s.raio() * crescimento(s, tiques) * 1.75, estado, alcance, (double) alcanceNecessarioReal, como));
    }

    public static void receber(AzathothPayload p) {
        SERES.clear();
        double[] d = p.dados();
        int n = AzathothPayload.CAMPOS;
        long agora = Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime();
        for (int i = 0; i + n - 1 < d.length; i += n) {
            SERES.add(new Ser(d[i], d[i + 1], d[i + 2], (float) d[i + 3], (int) d[i + 4], (long) d[i + 5], d[i + 6], d[i + 7], d[i + 8],
                    (long) d[i + 9], d[i + 10], d[i + 11], d[i + 12], agora));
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

    /** O eixo mostrado (suavizado, e entre um tique e outro): para onde ele olha e vai. */
    private static double[] eixo(Ser s, float pt) {
        double[] m = MOSTRADO.get(s.semente());
        if (m == null) return new double[]{s.ax(), s.ay(), s.az()};
        return new double[]{Mth.lerp(pt, m[13], m[6]), Mth.lerp(pt, m[14], m[7]), Mth.lerp(pt, m[15], m[8])};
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

    /** O corpo dele neste quadro (o mesmo do servidor, com a velocidade e a fome vistas aqui). */
    private static FormaAzathoth.Corpo corpo(Ser s, double r, double tiques) {
        double[] m = MOSTRADO.get(s.semente());
        double[] ex = eixo(s, (float) (tiques - Math.floor(tiques)));
        double vx = 0, vy = 0, vz = 0, fome = 0;
        if (m != null) {
            // a velocidade suavizada (a de um tique para o outro dava trancos: o corpo e os tentáculos tremiam)
            vx = m[10];
            vy = m[11];
            vz = m[12];
            fome = m[9];
        }
        return FormaAzathoth.corpo(tiques / 20.0, s.semente(), r, ex[0], ex[1], ex[2], vx, vy, vz, fome, acordado(s, tiques));
    }

    /** Para a câmera de primeira pessoa de quem virou Azathoth: o centro do buraco negro (a cabeça dele). null = não há. */
    public static double[] cabeca(float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (SERES.isEmpty() || mc.level == null || mc.level != mundo) return null;
        Ser s = SERES.get(0);
        double tiques = mc.level.getGameTime() + pt;
        double r = s.raio() * crescimento(s, tiques);
        if (r < 1) return null;
        Vec3 c = centro(s, pt).add(corpo(s, r, tiques).cabeca);
        return new double[]{c.x, c.y, c.z};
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
            double[] m = MOSTRADO.computeIfAbsent(s.semente(), k -> new double[]{s.x(), s.y(), s.z(), s.x(), s.y(), s.z(), s.ax(), s.ay(),
                    s.az(), 0, s.vx(), s.vy(), s.vz(), s.ax(), s.ay(), s.az()});
            m[0] = m[3];
            m[1] = m[4];
            m[2] = m[5];
            m[13] = m[6];
            m[14] = m[7];
            m[15] = m[8];
            // ele vira suave
            m[6] += (s.ax() - m[6]) * 0.25;
            m[7] += (s.ay() - m[7]) * 0.25;
            m[8] += (s.az() - m[8]) * 0.25;
            double el = Math.sqrt(m[6] * m[6] + m[7] * m[7] + m[8] * m[8]);
            if (el > 1.0E-6) {
                m[6] /= el;
                m[7] /= el;
                m[8] /= el;
            }
            // anda com a velocidade do servidor (igual a cada tique: sem trancos) e corrige devagar a diferença para onde o
            // servidor diz que ele está agora (a posição do pacote mais o que ele andou desde então)
            m[10] += (s.vx() - m[10]) * 0.2;
            m[11] += (s.vy() - m[11]) * 0.2;
            m[12] += (s.vz() - m[12]) * 0.2;
            double desde = Mth.clamp(tempo - s.recebido(), 0, 40);
            double px = s.x() + s.vx() * desde, py = s.y() + s.vy() * desde, pz = s.z() + s.vz() * desde;
            double dx = px - m[3], dy = py - m[4], dz = pz - m[5];
            if (dx * dx + dy * dy + dz * dz > (double) s.raio() * s.raio() * 4) {
                m[0] = m[3] = px;
                m[1] = m[4] = py;
                m[2] = m[5] = pz;
            } else {
                m[3] += m[10] + (dx - m[10]) * 0.12;
                m[4] += m[11] + (dy - m[11]) * 0.12;
                m[5] += m[12] + (dz - m[12]) * 0.12;
            }
        }
        GOLPES.removeIf(g -> tempo > g.chega() + 45 || tempo < g.chega() - 200);
        // caçando: enquanto houver tentáculos saindo atrás de comida, as patas de baixo se esticam para a frente
        boolean cacando = false;
        for (Golpe g : GOLPES) if (tempo >= g.chega() - 20 && tempo < g.chega() + 30) cacando = true;
        for (double[] m : MOSTRADO.values()) m[9] += ((cacando ? 1.0 : 0.0) - m[9]) * 0.08;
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
        // sempre no lugar e no tamanho de verdade (nunca encolhido perto da câmera)
        double alcance = r * (GOLPES.isEmpty() ? 2.5 : 3.8);
        // a onda do despertar pode vir de trás de você: com ela, a caixa visível é a dela
        double frenteDaOnda = onda(s, tiques, r);
        double meio = Math.max(alcance, frenteDaOnda);
        if (frustum != null && !frustum.isVisible(new AABB(centro.x - meio, centro.y - meio, centro.z - meio,
                centro.x + meio, centro.y + meio, centro.z + meio))) return;

        FormaAzathoth.Corpo c = corpo(s, r, tiques);
        Vec3 camLocal = rel.scale(-1);
        org.joml.Vector3f esq = camera.getLeftVector(), cima = camera.getUpVector();
        DesenhoAzathoth.Quadro q = new DesenhoAzathoth.Quadro(c, camLocal, new Vec3(esq.x(), esq.y(), esq.z()),
                new Vec3(cima.x(), cima.y(), cima.z()), r / Math.max(1.0, d), golpes(centro, tiques));

        ps.pushPose();
        ps.translate(rel.x, rel.y, rel.z);
        Matrix4f m = ps.last().pose();
        VertexConsumer solido = buf.getBuffer(TiposDesenho.SOLIDO);
        DesenhoAzathoth.solido(m, solido, q);
        buf.endBatch(TiposDesenho.SOLIDO);
        VertexConsumer veu = buf.getBuffer(TiposDesenho.ESCURO);
        DesenhoAzathoth.veu(m, veu, q);
        buf.endBatch(TiposDesenho.ESCURO);
        VertexConsumer brilho = buf.getBuffer(TiposDesenho.BRILHO);
        DesenhoAzathoth.brilho(m, brilho, q);
        if (frenteDaOnda > 0 && frenteDaOnda < d) {
            DesenhoAzathoth.ondaDoFim(m, brilho, frenteDaOnda, camLocal, tiques - s.despertar() - FormaAzathoth.ABRIR);
        }
        buf.endBatch(TiposDesenho.BRILHO);
        ps.popPose();
    }

    /** Os tentáculos que saíram atrás de comida, para o desenho: o alvo (relativo ao coração) e o quanto já saíram. */
    private static List<DesenhoAzathoth.Golpe> golpes(Vec3 centro, double tiques) {
        if (GOLPES.isEmpty()) return List.of();
        List<DesenhoAzathoth.Golpe> l = new ArrayList<>();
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
            if (alvo.lengthSqr() < 1.0E-6) continue;
            l.add(new DesenhoAzathoth.Golpe(alvo, e, g.raio(), i + (int) (g.chega() % 1000)));
        }
        return l;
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
