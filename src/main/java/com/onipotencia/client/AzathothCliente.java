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
    /** Onde cada um aparece (suavizado): semente -> {x, y, z antes; x, y, z agora}. */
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
            double[] m = MOSTRADO.computeIfAbsent(s.semente(), k -> new double[]{s.x(), s.y(), s.z(), s.x(), s.y(), s.z()});
            m[0] = m[3];
            m[1] = m[4];
            m[2] = m[5];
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
        forca += (alvo - forca) * 0.05F;
        float precisa = 0;
        for (Ser s : SERES) {
            double d = olho.distanceTo(centro(s, 1.0F));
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
        double maxD = mc.gameRenderer.getDepthFar() * 0.97;
        for (Ser s : SERES) desenhar(s, ps, buf, camera, cam, tempo, tiques, maxD, event.getFrustum());
        buf.endBatch();
    }

    private static void desenhar(Ser s, PoseStack ps, MultiBufferSource.BufferSource buf, Camera camera, Vec3 cam, double tempo,
                                 double tiques, double maxD, Frustum frustum) {
        double cres = crescimento(s, tiques);
        if (cres <= 0.001) return;
        double r = s.raio() * cres;
        Vec3 centro = centro(s, (float) (tiques - Math.floor(tiques))); // a parte fracionária é o partialTick
        Vec3 rel = centro.subtract(cam);
        double d = rel.length();
        double alcance = r * (GOLPES.isEmpty() ? 2.7 : 3.8);
        // a câmera enxerga longe o bastante para ele (mixin): ele fica no lugar e no tamanho de verdade;
        // só muito, muito longe ele é trazido para perto e encolhido na mesma proporção
        double esc = Math.min(1.0, maxD / (d + alcance));
        Vec3 centroVisto = cam.add(rel.scale(esc));
        // a onda do despertar pode vir de trás de você: com ela, a caixa visível é a dela
        double frenteDaOnda = onda(s, tiques, r);
        double meio = Math.max(alcance, frenteDaOnda) * esc;
        if (frustum != null && !frustum.isVisible(new AABB(centroVisto.x - meio, centroVisto.y - meio, centroVisto.z - meio,
                centroVisto.x + meio, centroVisto.y + meio, centroVisto.z + meio))) return;

        double aparente = r / Math.max(1.0, d);
        int lat = d < r * 1.4 ? 56 : (int) Mth.clamp(12 + aparente * 140, 12, 56);
        Vec3 camLocal = rel.scale(-1);
        double[] p = FormaAzathoth.pesos((tiques - s.nascimento()) / 20.0);
        Forma f = new Forma(s.semente(), s.ax(), s.ay(), s.az(), p, tempo);
        double acorda = acordado(s, tiques);
        double frente = frenteDaOnda;

        ps.pushPose();
        ps.translate(rel.x * esc, rel.y * esc, rel.z * esc);
        ps.scale((float) esc, (float) esc, (float) esc);
        Matrix4f m = ps.last().pose();

        VertexConsumer solido = buf.getBuffer(TiposDesenho.SOLIDO);
        corpo(m, solido, r, lat, f);
        tentaculos(m, solido, r, f, Math.max(10, lat / 2));
        golpes(m, solido, r, f, centro, tiques, 0);
        olhos(m, solido, r, f, acorda, camLocal);
        dentes(m, solido, r, f);
        corte(m, solido, r, tempo, s.semente(), Math.max(8, lat / 5));
        buf.endBatch(TiposDesenho.SOLIDO);

        VertexConsumer nevoa = buf.getBuffer(TiposDesenho.ESCURO);
        nevoa(m, nevoa, r, Math.max(10, lat / 2), f, 0);
        nevoa(m, nevoa, r, Math.max(10, lat / 2), f, 1);
        buf.endBatch(TiposDesenho.ESCURO);

        VertexConsumer brilho = buf.getBuffer(TiposDesenho.BRILHO);
        borda(m, brilho, r, Math.max(10, lat / 2), f, camLocal);
        pontasAcesas(m, brilho, r, f);
        golpes(m, brilho, r, f, centro, tiques, 1);
        if (acorda > 0) olhosAcesos(m, brilho, r, f, acorda, camLocal);
        if (frente > 0 && frente < d) ondaDoFim(m, brilho, frente, camLocal, tiques - s.despertar() - FormaAzathoth.ABRIR);
        ps.pushPose();
        ps.mulPose(camera.rotation());
        halo(ps.last().pose(), brilho, r, f);
        ps.popPose();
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

        /** Mistura três cores (0xRRGGBB) pelos pesos das formas. */
        int tinta(int a, int b, int c) {
            double rr = ((a >> 16) & 255) * p[0] + ((b >> 16) & 255) * p[1] + ((c >> 16) & 255) * p[2];
            double gg = ((a >> 8) & 255) * p[0] + ((b >> 8) & 255) * p[1] + ((c >> 8) & 255) * p[2];
            double bb = (a & 255) * p[0] + (b & 255) * p[1] + (c & 255) * p[2];
            return ((int) rr << 16) | ((int) gg << 8) | (int) bb;
        }
    }

    // ---------------- A massa (as três formas misturadas) ----------------

    private static void corpo(Matrix4f m, VertexConsumer vc, double r, int lat, Forma f) {
        int lon = lat * 2;
        double t = f.t();
        int sem = f.sem();
        double[] p = f.p();
        double ab = FormaAzathoth.abertura(t);
        float[] px = new float[(lat + 1) * (lon + 1)], py = new float[px.length], pz = new float[px.length];
        int[] cor = new int[px.length];
        for (int i = 0; i <= lat; i++) {
            double teta = Math.PI * i / lat, st = Math.sin(teta), ct = Math.cos(teta);
            for (int j = 0; j <= lon; j++) {
                double fi = 2 * Math.PI * j / lon;
                double nx = st * Math.cos(fi), ny = ct, nz = st * Math.sin(fi);
                double ra = p[0] > 0 ? FormaAzathoth.deformacao(nx, ny, nz, t, sem) : 0;
                double rb = p[1] > 0 ? FormaAzathoth.boca(nx, ny, nz, t, sem, f.ax(), f.ay(), f.az()) : 0;
                double rc = p[2] > 0 ? FormaAzathoth.caos(nx, ny, nz, t, sem) : 0;
                double def = ra * p[0] + rb * p[1] + rc * p[2];
                int k = i * (lon + 1) + j;
                px[k] = (float) (nx * r * def);
                py[k] = (float) (ny * r * def);
                pz[k] = (float) (nz * r * def);
                double cr = 0, cg = 0, cb = 0;
                if (p[0] > 0) {
                    // A: escuro, com veias de luz roxa onde o caos aparece
                    double veia = FormaAzathoth.veia(nx, ny, nz, t, sem);
                    double calor = Mth.clamp((ra - 1.05) * 3.5, 0.0, 1.0);
                    double pulso = 0.75 + 0.25 * Math.sin(t * 1.3 + nx * 3 + ny * 2);
                    cr += p[0] * (10 + (210 * veia + 70 * calor) * pulso);
                    cg += p[0] * (3 + (60 * veia + 12 * calor) * pulso);
                    cb += p[0] * (22 + (235 * veia + 90 * calor) * pulso);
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
        int base = camada == 0 ? f.tinta(0x9628DC, 0xC0502A, 0x6A2AE0) : f.tinta(0x32AAC8, 0x8A3A20, 0x40E0FF);
        double fraca = 1.0 - 0.65 * f.p()[1];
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
        int tom = f.tinta(0xDC5AFF, 0xFF8232, 0x5ADCFF);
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
                int a = (int) Mth.clamp(brilho * 210 * (0.8 + 0.2 * Math.sin(t * 0.9 + fi * 3)), 0, 255);
                cor[k] = (a << 24) | tom;
            }
        }
        malha(m, vc, px, py, pz, cor, lat, lon, -1);
    }

    // ---------------- Tentáculos ----------------

    private static void tentaculos(Matrix4f m, VertexConsumer vc, double r, Forma f, int seg) {
        int volta = 8;
        double t = f.t();
        double[] p = f.p();
        int escuro = f.tinta(0x12061E, 0x4A1C16, 0x140A2A), listra = f.tinta(0x281436, 0x7A3424, 0x283C5A),
                ponta = f.tinta(0xD050FF, 0xFF9040, 0x50E0FF);
        for (int i = 0; i < FormaAzathoth.TENTACULOS; i++) {
            Vec3[] pt = new Vec3[seg + 1];
            for (int k = 0; k <= seg; k++) pt[k] = f.tentaculo(i, (double) k / seg, r);
            Vec3[][] anel = new Vec3[seg + 1][volta + 1];
            int[] cor = new int[seg + 1];
            for (int k = 0; k <= seg; k++) {
                Vec3 tg = pt[Math.min(seg, k + 1)].subtract(pt[Math.max(0, k - 1)]);
                tg = tg.lengthSqr() < 1.0E-9 ? new Vec3(0, 1, 0) : tg.normalize();
                Vec3 ref = Math.abs(tg.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
                Vec3 a = tg.cross(ref).normalize(), b = tg.cross(a);
                double s = (double) k / seg;
                double g = FormaAzathoth.grossura(s, r, p);
                for (int q = 0; q <= volta; q++) {
                    double ang = 2 * Math.PI * q / volta;
                    anel[k][q] = pt[k].add(a.scale(Math.cos(ang) * g)).add(b.scale(Math.sin(ang) * g));
                }
                double aceso = s > 0.75 ? (s - 0.75) / 0.25 * (0.7 + 0.3 * Math.sin(t * 2.0 + i)) : 0;
                double faixa = 0.5 + 0.5 * Math.sin(s * 40 - t * 3 + i);
                cor[k] = misturar(misturar(escuro, listra, faixa), ponta, aceso);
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
        int tom = f.tinta(0xC060FF, 0xFF8A3A, 0x50D8FF);
        for (int i = 0; i < FormaAzathoth.TENTACULOS; i++) {
            Vec3 pt = f.tentaculo(i, 1.0, r);
            double g = FormaAzathoth.grossura(1.0, r, f.p()) * 3.0;
            esferaSimples(m, vc, pt, g, 6, tom, (int) (60 + 35 * Math.sin(f.t() * 2.0 + i)));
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
        double some = angBoca < ab * 1.4 ? f.p()[1] * (1 - acorda) : 0;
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

    private static void golpes(Matrix4f m, VertexConsumer vc, double r, Forma f, Vec3 centro, double tiques, int passe) {
        if (GOLPES.isEmpty()) return;
        int escuro = f.tinta(0x12061E, 0x4A1C16, 0x140A2A), listra = f.tinta(0x281436, 0x7A3424, 0x283C5A),
                ponta = f.tinta(0xD050FF, 0xFF9040, 0x50E0FF);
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
            tubo(m, vc, pt, gr, cor, 8);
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

    // ---------------- A corte ----------------

    private static void corte(Matrix4f m, VertexConsumer vc, double r, double t, int sem, int lat) {
        int n = 10;
        for (int k = 0; k < n; k++) {
            double ang = 2 * Math.PI * k / n + t * 0.05;
            double orbita = r * 1.8;
            double danca = Math.sin(t * 0.7 + k * 1.3) * r * 0.18 + Math.sin(ang * 2 + t * 0.3) * r * 0.08;
            Vec3 c = new Vec3(Math.cos(ang) * orbita, danca, Math.sin(ang) * orbita);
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
        float pulso = (float) (0.8 + 0.2 * Math.sin(f.t() * 0.55));
        int claro = f.tinta(0xFF9AFF, 0xFFB070, 0x9AF0FF), meio = f.tinta(0xB040FF, 0xFF6020, 0x40B0FF), fundo = f.tinta(0x3010A0, 0x601808, 0x103070);
        for (int j = 0; j < fatias; j++) {
            float f0 = (float) (2 * Math.PI * j / fatias), f1 = (float) (2 * Math.PI * (j + 1) / fatias);
            anel(m, vc, (float) (r * 0.9), (float) (r * 1.35), f0, f1, claro, (int) (150 * pulso), meio, (int) (90 * pulso));
            anel(m, vc, (float) (r * 1.35), (float) (r * 2.6), f0, f1, meio, (int) (90 * pulso), fundo, 0);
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
            double esc = Math.min(1.0, mc.gameRenderer.getDepthFar() * 0.97 / (rel.length() + r * 2.7));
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
