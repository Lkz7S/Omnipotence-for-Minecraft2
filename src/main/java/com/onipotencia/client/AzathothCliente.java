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
 * - Desenhado como um astro: de longe ele é trazido para dentro do alcance da câmera e encolhido na mesma proporção
 *   (parece do mesmo tamanho, a qualquer distância).
 * - Flauta e tambor monótonos, mais altos quanto mais perto; a tela distorce, as cores se separam e a câmera respira.
 */
public final class AzathothCliente {
    private AzathothCliente() {}

    private record Ser(double x, double y, double z, float raio, int semente, long nascimento) {}

    private static final List<Ser> SERES = new ArrayList<>();
    private static Level mundo;
    /** 0 a 1: o quanto a presença dele chega até você (a tela e a câmera usam). */
    private static float forca = 0;
    private static int tique = 0;

    public static void receber(AzathothPayload p) {
        SERES.clear();
        double[] d = p.dados();
        for (int i = 0; i + 5 < d.length; i += 6) {
            SERES.add(new Ser(d[i], d[i + 1], d[i + 2], (float) d[i + 3], (int) d[i + 4], (long) d[i + 5]));
        }
        mundo = Minecraft.getInstance().level;
    }

    public static void esquecer() {
        SERES.clear();
        mundo = null;
        forca = 0;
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
            return;
        }
        double tempo = mc.level.getGameTime();
        float alvo = 0;
        Ser perto = null;
        double dPerto = 0, rPerto = 0;
        Vec3 olho = mc.player.getEyePosition();
        for (Ser s : SERES) {
            double r = s.raio() * crescimento(s, tempo);
            if (r < 1) continue;
            double d = olho.distanceTo(new Vec3(s.x(), s.y(), s.z()));
            float f = (float) Mth.clamp(1.0 - (d - r) / (r * 2.5 + 1.0), 0.0, 1.0);
            if (perto == null || f > alvo) {
                alvo = f;
                perto = s;
                dPerto = d;
                rPerto = r;
            }
        }
        forca += (alvo - forca) * 0.05F;
        if (perto != null && !mc.isPaused()) sons(mc, perto, dPerto, rPerto, olho);
    }

    private static void sons(Minecraft mc, Ser s, double d, double r, Vec3 olho) {
        float vol = (float) Mth.clamp(1.0 - (d - r) / (r * 6.0 + 1.0), 0.0, 1.0);
        if (vol <= 0.02F) return;
        tique++;
        Vec3 dir = new Vec3(s.x(), s.y(), s.z()).subtract(olho);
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
        double maxD = mc.gameRenderer.getDepthFar() * 0.85;
        for (Ser s : SERES) desenhar(s, ps, buf, camera, cam, tempo, tiques, maxD, event.getFrustum());
        buf.endBatch();
    }

    private static void desenhar(Ser s, PoseStack ps, MultiBufferSource.BufferSource buf, Camera camera, Vec3 cam, double tempo,
                                 double tiques, double maxD, Frustum frustum) {
        double cres = crescimento(s, tiques);
        if (cres <= 0.001) return;
        double r = s.raio() * cres;
        Vec3 rel = new Vec3(s.x() - cam.x, s.y() - cam.y, s.z() - cam.z);
        double d = rel.length();
        double alcance = r * 2.7;
        double esc = Math.min(1.0, maxD / (d + alcance));
        Vec3 centroVisto = cam.add(rel.scale(esc));
        double meio = alcance * esc;
        if (frustum != null && !frustum.isVisible(new AABB(centroVisto.x - meio, centroVisto.y - meio, centroVisto.z - meio,
                centroVisto.x + meio, centroVisto.y + meio, centroVisto.z + meio))) return;

        double aparente = r / Math.max(1.0, d);
        int lat = d < r * 1.4 ? 64 : (int) Mth.clamp(12 + aparente * 150, 12, 64);
        Vec3 camLocal = rel.scale(-1);

        ps.pushPose();
        ps.translate(rel.x * esc, rel.y * esc, rel.z * esc);
        ps.scale((float) esc, (float) esc, (float) esc);
        Matrix4f m = ps.last().pose();

        VertexConsumer solido = buf.getBuffer(TiposDesenho.SOLIDO);
        corpo(m, solido, r, lat, tempo, s.semente());
        tentaculos(m, solido, r, tempo, s.semente(), Math.max(10, lat / 2));
        olhos(m, solido, r, tempo, s.semente());
        corte(m, solido, r, tempo, s.semente(), Math.max(8, lat / 5));
        buf.endBatch(TiposDesenho.SOLIDO);

        VertexConsumer nevoa = buf.getBuffer(TiposDesenho.ESCURO);
        nevoa(m, nevoa, r, Math.max(10, lat / 2), tempo, s.semente(), 0);
        nevoa(m, nevoa, r, Math.max(10, lat / 2), tempo, s.semente(), 1);
        buf.endBatch(TiposDesenho.ESCURO);

        VertexConsumer brilho = buf.getBuffer(TiposDesenho.BRILHO);
        borda(m, brilho, r, Math.max(10, lat / 2), tempo, s.semente(), camLocal);
        pontasAcesas(m, brilho, r, tempo, s.semente());
        ps.pushPose();
        ps.mulPose(camera.rotation());
        halo(ps.last().pose(), brilho, r, tempo);
        ps.popPose();
        buf.endBatch(TiposDesenho.BRILHO);

        ps.popPose();
    }

    // ---------------- A massa ----------------

    private static void corpo(Matrix4f m, VertexConsumer vc, double r, int lat, double t, int sem) {
        int lon = lat * 2;
        float[] px = new float[(lat + 1) * (lon + 1)], py = new float[px.length], pz = new float[px.length];
        int[] cor = new int[px.length];
        for (int i = 0; i <= lat; i++) {
            double teta = Math.PI * i / lat, st = Math.sin(teta), ct = Math.cos(teta);
            for (int j = 0; j <= lon; j++) {
                double fi = 2 * Math.PI * j / lon;
                double nx = st * Math.cos(fi), ny = ct, nz = st * Math.sin(fi);
                double def = FormaAzathoth.deformacao(nx, ny, nz, t, sem);
                int k = i * (lon + 1) + j;
                px[k] = (float) (nx * r * def);
                py[k] = (float) (ny * r * def);
                pz[k] = (float) (nz * r * def);
                double veia = FormaAzathoth.veia(nx, ny, nz, t, sem);
                double calor = Mth.clamp((def - 1.05) * 3.5, 0.0, 1.0);
                double pulso = 0.75 + 0.25 * Math.sin(t * 1.3 + nx * 3 + ny * 2);
                int cr = (int) Mth.clamp(10 + (210 * veia + 70 * calor) * pulso, 0, 255);
                int cg = (int) Mth.clamp(3 + (60 * veia + 12 * calor) * pulso, 0, 255);
                int cb = (int) Mth.clamp(22 + (235 * veia + 90 * calor) * pulso, 0, 255);
                cor[k] = (cr << 16) | (cg << 8) | cb;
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

    private static void nevoa(Matrix4f m, VertexConsumer vc, double r, int lat, double t, int sem, int camada) {
        int lon = lat * 2;
        float[] px = new float[(lat + 1) * (lon + 1)], py = new float[px.length], pz = new float[px.length];
        int[] cor = new int[px.length];
        double escala = 1.08 + 0.1 * camada;
        int br = camada == 0 ? 150 : 50, bg = camada == 0 ? 40 : 170, bb = camada == 0 ? 220 : 200;
        for (int i = 0; i <= lat; i++) {
            double teta = Math.PI * i / lat, st = Math.sin(teta), ct = Math.cos(teta);
            for (int j = 0; j <= lon; j++) {
                double fi = 2 * Math.PI * j / lon;
                double nx = st * Math.cos(fi), ny = ct, nz = st * Math.sin(fi);
                double def = FormaAzathoth.deformacao(nx, ny, nz, t * 1.3 + camada * 5.0, sem + 77 * (camada + 1));
                int k = i * (lon + 1) + j;
                double rr = r * escala * def;
                px[k] = (float) (nx * rr);
                py[k] = (float) (ny * rr);
                pz[k] = (float) (nz * rr);
                int a = (int) (FormaAzathoth.nevoa(nx, ny, nz, t, sem, camada) * (camada == 0 ? 120 : 80));
                cor[k] = (a << 24) | (br << 16) | (bg << 8) | bb;
            }
        }
        malha(m, vc, px, py, pz, cor, lat, lon, -1);
    }

    /** A borda da massa acende (mais forte onde você a vê de lado). */
    private static void borda(Matrix4f m, VertexConsumer vc, double r, int lat, double t, int sem, Vec3 cam) {
        int lon = lat * 2;
        float[] px = new float[(lat + 1) * (lon + 1)], py = new float[px.length], pz = new float[px.length];
        int[] cor = new int[px.length];
        for (int i = 0; i <= lat; i++) {
            double teta = Math.PI * i / lat, st = Math.sin(teta), ct = Math.cos(teta);
            for (int j = 0; j <= lon; j++) {
                double fi = 2 * Math.PI * j / lon;
                double nx = st * Math.cos(fi), ny = ct, nz = st * Math.sin(fi);
                double rr = r * 1.015 * FormaAzathoth.deformacao(nx, ny, nz, t, sem);
                int k = i * (lon + 1) + j;
                px[k] = (float) (nx * rr);
                py[k] = (float) (ny * rr);
                pz[k] = (float) (nz * rr);
                double vx = px[k] - cam.x, vy = py[k] - cam.y, vz = pz[k] - cam.z;
                double vl = Math.sqrt(vx * vx + vy * vy + vz * vz);
                double de = vl < 1.0E-6 ? 0 : Math.abs(nx * vx + ny * vy + nz * vz) / vl;
                double f = Math.pow(1.0 - de, 3.0);
                int a = (int) Mth.clamp(f * 210 * (0.8 + 0.2 * Math.sin(t * 0.9 + fi * 3)), 0, 255);
                cor[k] = (a << 24) | (220 << 16) | (90 << 8) | 255;
            }
        }
        malha(m, vc, px, py, pz, cor, lat, lon, -1);
    }

    // ---------------- Tentáculos ----------------

    private static void tentaculos(Matrix4f m, VertexConsumer vc, double r, double t, int sem, int seg) {
        int volta = 8;
        for (int i = 0; i < FormaAzathoth.TENTACULOS; i++) {
            Vec3[] p = new Vec3[seg + 1];
            for (int k = 0; k <= seg; k++) p[k] = FormaAzathoth.tentaculo(i, (double) k / seg, t, sem, r);
            Vec3[][] anel = new Vec3[seg + 1][volta + 1];
            int[] cor = new int[seg + 1];
            for (int k = 0; k <= seg; k++) {
                Vec3 tg = p[Math.min(seg, k + 1)].subtract(p[Math.max(0, k - 1)]);
                tg = tg.lengthSqr() < 1.0E-9 ? new Vec3(0, 1, 0) : tg.normalize();
                Vec3 ref = Math.abs(tg.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
                Vec3 a = tg.cross(ref).normalize(), b = tg.cross(a);
                double s = (double) k / seg;
                double g = FormaAzathoth.grossura(s, r);
                for (int q = 0; q <= volta; q++) {
                    double ang = 2 * Math.PI * q / volta;
                    anel[k][q] = p[k].add(a.scale(Math.cos(ang) * g)).add(b.scale(Math.sin(ang) * g));
                }
                double aceso = s > 0.75 ? (s - 0.75) / 0.25 * (0.7 + 0.3 * Math.sin(t * 2.0 + i)) : 0;
                double faixa = 0.5 + 0.5 * Math.sin(s * 40 - t * 3 + i);
                int cr = (int) Mth.clamp(18 + 20 * faixa + 200 * aceso, 0, 255);
                int cg = (int) Mth.clamp(6 + 6 * faixa + 90 * aceso, 0, 255);
                int cb = (int) Mth.clamp(30 + 30 * faixa + 225 * aceso, 0, 255);
                cor[k] = (cr << 16) | (cg << 8) | cb;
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

    /** Um brilho em volta da ponta de cada tentáculo. */
    private static void pontasAcesas(Matrix4f m, VertexConsumer vc, double r, double t, int sem) {
        for (int i = 0; i < FormaAzathoth.TENTACULOS; i++) {
            Vec3 p = FormaAzathoth.tentaculo(i, 1.0, t, sem, r);
            double g = FormaAzathoth.grossura(1.0, r) * 3.0;
            esferaSimples(m, vc, p, g, 6, 0xC060FF, (int) (70 + 40 * Math.sin(t * 2.0 + i)));
        }
    }

    // ---------------- Olhos cegos ----------------

    private static final int OLHOS = 40;

    private static void olhos(Matrix4f m, VertexConsumer vc, double r, double t, int sem) {
        for (int i = 0; i < OLHOS; i++) {
            double y = FormaAzathoth.h(sem, i, 11) * 2 - 1, fi = FormaAzathoth.h(sem, i, 12) * Math.PI * 2;
            double anel = Math.sqrt(Math.max(0, 1 - y * y));
            Vec3 n = new Vec3(Math.cos(fi) * anel, y, Math.sin(fi) * anel);
            double def = FormaAzathoth.deformacao(n.x, n.y, n.z, t, sem);
            Vec3 centro = n.scale(r * def + r * 0.01);
            double tam = r * (0.02 + 0.035 * FormaAzathoth.h(sem, i, 13));
            double abre = Mth.clamp(Math.sin(t * (0.15 + 0.3 * FormaAzathoth.h(sem, i, 14)) + FormaAzathoth.h(sem, i, 15) * 6.283) * 1.8 - 0.3,
                    0.0, 1.0);
            Vec3 ref = Math.abs(n.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            Vec3 u = n.cross(ref).normalize(), w = n.cross(u);
            if (abre < 0.04) {
                // fechado: só a fenda
                elipse(m, vc, centro, u, w, tam, tam * 0.05, 0x2A0814, 0x2A0814);
                continue;
            }
            elipse(m, vc, centro, u, w, tam * 1.12, tam * (0.06 + 0.62 * abre) * 1.12, 0x5A0F1C, 0x3A0812);
            Vec3 frente = centro.add(n.scale(r * 0.001));
            elipse(m, vc, frente, u, w, tam, tam * 0.62 * abre, 0xE6E0CF, 0xB8B2A6);
            // a pupila turva (cega), vagando devagar sem olhar para nada
            Vec3 anda = u.scale(Math.sin(t * 0.2 + i) * 0.25 * tam).add(w.scale(Math.cos(t * 0.17 + i * 1.7) * 0.15 * tam * abre));
            elipse(m, vc, frente.add(n.scale(r * 0.001)).add(anda), u, w, tam * 0.32, tam * 0.32 * abre, 0xAAB2B9, 0x9AA2A9);
        }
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

    private static void halo(Matrix4f m, VertexConsumer vc, double r, double t) {
        int fatias = 96;
        float pulso = (float) (0.8 + 0.2 * Math.sin(t * 0.55));
        for (int j = 0; j < fatias; j++) {
            float f0 = (float) (2 * Math.PI * j / fatias), f1 = (float) (2 * Math.PI * (j + 1) / fatias);
            anel(m, vc, (float) (r * 0.9), (float) (r * 1.35), f0, f1, 0xFF9AFF, (int) (150 * pulso), 0xB040FF, (int) (90 * pulso));
            anel(m, vc, (float) (r * 1.35), (float) (r * 2.6), f0, f1, 0xB040FF, (int) (90 * pulso), 0x3010A0, 0);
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
            double d = new Vec3(s.x(), s.y(), s.z()).distanceTo(cam) / Math.max(1.0, s.raio());
            if (d < melhor) {
                melhor = d;
                alvo = s;
            }
        }
        float cx = 0.5F, cy = 0.5F, raioTela = 0, naTela = 0;
        if (alvo != null) {
            Vec3 rel = new Vec3(alvo.x() - cam.x, alvo.y() - cam.y, alvo.z() - cam.z);
            double r = alvo.raio() * crescimento(alvo, mc.level.getGameTime());
            double esc = Math.min(1.0, mc.gameRenderer.getDepthFar() * 0.85 / (rel.length() + r * 2.7));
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
