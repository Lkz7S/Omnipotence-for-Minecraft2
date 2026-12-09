package com.onipotencia.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * A skin em 3D (como as "camadas 3D" das skins): cada pixel da skin vira um cubinho saltado da superfície, com a cor
 * daquele pixel em cima e a borda dele nos lados. A altura de cada cubinho vem do mapa de relevo (o que brilha mais,
 * estrelas e galáxia, salta mais). As faces e as coordenadas seguem exatamente o jeito que o jogo cola a skin nas caixas.
 */
final class Voxels3D {
    /** Uma caixa do corpo de jogador (posição em pixels, relativa ao pivô da peça) e onde ela fica na skin (grade de 64). */
    record Caixa(int u, int v, float x, float y, float z, int w, int h, int d) {}

    static final Caixa CABECA = new Caixa(0, 0, -4, -8, -4, 8, 8, 8);
    static final Caixa TRONCO = new Caixa(16, 16, -4, 0, -2, 8, 12, 4);
    static final Caixa BRACO_D = new Caixa(40, 16, -3, -2, -2, 4, 12, 4);
    static final Caixa BRACO_E = new Caixa(32, 48, -1, -2, -2, 4, 12, 4);
    static final Caixa PERNA_D = new Caixa(0, 16, -2, 0, -2, 4, 12, 4);
    static final Caixa PERNA_E = new Caixa(16, 48, -2, 0, -2, 4, 12, 4);

    /** Cada quad: 4 vértices x (x, y, z, u, v) + normal (3) + brilho (1) = 24 floats. */
    private static final int Q = 24;

    private final float[][] partes = new float[6][];

    private Voxels3D(int[][] relevo) {
        Caixa[] cs = {CABECA, TRONCO, BRACO_D, BRACO_E, PERNA_D, PERNA_E};
        for (int i = 0; i < cs.length; i++) partes[i] = construir(cs[i], relevo);
    }

    private static final java.util.Map<ResourceLocation, Voxels3D> CACHE = new java.util.HashMap<>();

    /** A partir de um mapa de relevo pronto (64x64, 0..255). */
    static Voxels3D de(int[][] relevo) {
        return new Voxels3D(relevo);
    }

    static Voxels3D obter(ResourceLocation relevo) {
        if (CACHE.containsKey(relevo)) return CACHE.get(relevo);
        int[][] r = new int[64][64];
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(relevo)) {
            NativeImage img = NativeImage.read(in);
            for (int y = 0; y < 64; y++) {
                for (int x = 0; x < 64; x++) {
                    r[y][x] = img.getPixelRGBA(x * img.getWidth() / 64, y * img.getHeight() / 64) & 255;
                }
            }
            img.close();
        } catch (Exception ex) {
            for (int[] l : r) java.util.Arrays.fill(l, 120);
        }
        Voxels3D v = new Voxels3D(r);
        CACHE.put(relevo, v);
        return v;
    }

    // =====================================================================
    // Montagem (uma vez)
    // =====================================================================

    private static float[] construir(Caixa c, int[][] relevo) {
        float x0 = c.x, y0 = c.y, z0 = c.z, x1 = x0 + c.w, y1 = y0 + c.h, z1 = z0 + c.d;
        float[] v43 = {x0, y0, z0}, v20 = {x1, y0, z0}, v21 = {x1, y1, z0}, v22 = {x0, y1, z0};
        float[] v23 = {x0, y0, z1}, v24 = {x1, y0, z1}, v25 = {x1, y1, z1}, v26 = {x0, y1, z1};
        float u27 = c.u, u28 = c.u + c.d, u29 = c.u + c.d + c.w, u30 = c.u + c.d + c.w + c.w, u31 = c.u + c.d + c.w + c.d,
                u32 = c.u + c.d + c.w + c.d + c.w;
        float v33 = c.v, v34 = c.v + c.d, v35 = c.v + c.d + c.h;
        List<float[]> quads = new ArrayList<>();
        face(quads, relevo, new float[][]{v24, v23, v43, v20}, u28, v33, u29, v34, new float[]{0, -1, 0});
        face(quads, relevo, new float[][]{v21, v22, v26, v25}, u29, v34, u30, v33, new float[]{0, 1, 0});
        face(quads, relevo, new float[][]{v43, v23, v26, v22}, u27, v34, u28, v35, new float[]{-1, 0, 0});
        face(quads, relevo, new float[][]{v20, v43, v22, v21}, u28, v34, u29, v35, new float[]{0, 0, -1});
        face(quads, relevo, new float[][]{v24, v20, v21, v25}, u29, v34, u31, v35, new float[]{1, 0, 0});
        face(quads, relevo, new float[][]{v23, v24, v25, v26}, u31, v34, u32, v35, new float[]{0, 0, 1});
        float[] out = new float[quads.size() * Q];
        for (int i = 0; i < quads.size(); i++) System.arraycopy(quads.get(i), 0, out, i * Q, Q);
        return out;
    }

    /** Uma face da caixa: vértice 0 = (u2, v1), 1 = (u1, v1), 2 = (u1, v2), 3 = (u2, v2), como o jogo faz. */
    private static void face(List<float[]> quads, int[][] relevo, float[][] vs, float u1, float v1, float u2, float v2, float[] n) {
        float[] A = vs[1], B = vs[0], C = vs[2], D = vs[3];
        int nu = Math.round(Math.abs(u2 - u1)), nv = Math.round(Math.abs(v2 - v1));
        float[][] prof = new float[nv][nu];
        for (int j = 0; j < nv; j++) {
            for (int i = 0; i < nu; i++) {
                float uc = u1 + (i + 0.5F) / nu * (u2 - u1), vc = v1 + (j + 0.5F) / nv * (v2 - v1);
                int px = Math.max(0, Math.min(63, (int) Math.floor(uc))), py = Math.max(0, Math.min(63, (int) Math.floor(vc)));
                prof[j][i] = relevo[py][px];
            }
        }
        float eps = 0.015F;
        for (int j = 0; j < nv; j++) {
            for (int i = 0; i < nu; i++) {
                float rel = prof[j][i];
                float d = 0.22F + 0.95F * rel / 255.0F;
                float a0 = (float) i / nu, a1 = (float) (i + 1) / nu, b0 = (float) j / nv, b1 = (float) (j + 1) / nv;
                float[] p00 = bil(A, B, C, D, a0, b0), p10 = bil(A, B, C, D, a1, b0), p11 = bil(A, B, C, D, a1, b1), p01 = bil(A, B, C, D, a0, b1);
                float ua0 = u1 + a0 * (u2 - u1), ua1 = u1 + a1 * (u2 - u1), vb0 = v1 + b0 * (v2 - v1), vb1 = v1 + b1 * (v2 - v1);
                // um pouquinho para dentro da célula, para não pegar a cor do vizinho
                float ucen = (ua0 + ua1) / 2, vcen = (vb0 + vb1) / 2;
                float iu0 = ua0 + (ucen - ua0) * 0.04F, iu1 = ua1 + (ucen - ua1) * 0.04F, iv0 = vb0 + (vcen - vb0) * 0.04F, iv1 = vb1 + (vcen - vb1) * 0.04F;
                float topo = eps + d, base = eps;
                // em cima
                quads.add(quad(sobe(p00, n, topo), sobe(p10, n, topo), sobe(p11, n, topo), sobe(p01, n, topo),
                        iu0, iv0, iu1, iv0, iu1, iv1, iu0, iv1, n, rel));
                // os quatro lados (some se o vizinho for mais alto: fica escondido)
                float bu0 = ua0 + (ucen - ua0) * 0.06F, bu1 = ua1 + (ucen - ua1) * 0.06F, bv0 = vb0 + (vcen - vb0) * 0.06F, bv1 = vb1 + (vcen - vb1) * 0.06F;
                float[] cel = bil(A, B, C, D, (a0 + a1) / 2, (b0 + b1) / 2);
                if (j == 0 || prof[j - 1][i] < rel) lado(quads, p00, p10, n, base, topo, bu0, bv0, bu1, bv0, cel, rel);
                if (i == nu - 1 || prof[j][i + 1] < rel) lado(quads, p10, p11, n, base, topo, bu1, bv0, bu1, bv1, cel, rel);
                if (j == nv - 1 || prof[j + 1][i] < rel) lado(quads, p11, p01, n, base, topo, bu1, bv1, bu0, bv1, cel, rel);
                if (i == 0 || prof[j][i - 1] < rel) lado(quads, p01, p00, n, base, topo, bu0, bv1, bu0, bv0, cel, rel);
            }
        }
    }

    private static void lado(List<float[]> quads, float[] pa, float[] pb, float[] n, float base, float topo,
                             float ua, float va, float ub, float vb, float[] cel, float rel) {
        float[] meio = {(pa[0] + pb[0]) / 2 - cel[0], (pa[1] + pb[1]) / 2 - cel[1], (pa[2] + pb[2]) / 2 - cel[2]};
        float l = (float) Math.sqrt(meio[0] * meio[0] + meio[1] * meio[1] + meio[2] * meio[2]);
        float[] nl = l < 1.0E-6F ? n : new float[]{meio[0] / l, meio[1] / l, meio[2] / l};
        quads.add(quad(sobe(pa, n, base), sobe(pb, n, base), sobe(pb, n, topo), sobe(pa, n, topo), ua, va, ub, vb, ub, vb, ua, va, nl, rel * 0.5F));
    }

    private static float[] bil(float[] A, float[] B, float[] C, float[] D, float a, float b) {
        float[] p = new float[3];
        for (int k = 0; k < 3; k++) p[k] = A[k] * (1 - a) * (1 - b) + B[k] * a * (1 - b) + C[k] * (1 - a) * b + D[k] * a * b;
        return p;
    }

    private static float[] sobe(float[] p, float[] n, float d) {
        return new float[]{p[0] + n[0] * d, p[1] + n[1] * d, p[2] + n[2] * d};
    }

    private static float[] quad(float[] a, float[] b, float[] c, float[] d, float ua, float va, float ub, float vb, float uc, float vc,
                                float ud, float vd, float[] n, float brilho) {
        return new float[]{a[0], a[1], a[2], ua, va, b[0], b[1], b[2], ub, vb, c[0], c[1], c[2], uc, vc, d[0], d[1], d[2], ud, vd,
                n[0], n[1], n[2], brilho};
    }

    // =====================================================================
    // Desenho (todo quadro)
    // =====================================================================

    private final Vector4f p4 = new Vector4f();
    private final Vector3f n3 = new Vector3f();

    /**
     * Desenha as seis peças (cabeça, tronco, braços, pernas) seguindo a pose de cada uma.
     * brilhoMinimo > 0: só os cubinhos mais claros que isso, com a cor multiplicada por k (para a camada de brilho).
     */
    void desenhar(PoseStack pose, VertexConsumer vc, ModelPart[] pecas, int luz, float k, float brilhoMinimo) {
        for (int i = 0; i < 6; i++) {
            ModelPart parte = pecas[i];
            if (parte == null || !parte.visible) continue;
            pose.pushPose();
            parte.translateAndRotate(pose);
            PoseStack.Pose ult = pose.last();
            Matrix4f m = ult.pose();
            Matrix3f nm = ult.normal();
            float[] q = partes[i];
            for (int o = 0; o < q.length; o += Q) {
                float brilho = q[o + 23];
                if (brilhoMinimo > 0 && brilho < brilhoMinimo) continue;
                float cor = brilhoMinimo > 0 ? k * Math.min(1.0F, brilho / 255.0F + 0.2F) : k;
                int argb = net.minecraft.util.FastColor.ARGB32.colorFromFloat(1.0F, cor, cor, cor);
                n3.set(q[o + 20], q[o + 21], q[o + 22]);
                nm.transform(n3);
                for (int v = 0; v < 4; v++) {
                    int b = o + v * 5;
                    p4.set(q[b] / 16.0F, q[b + 1] / 16.0F, q[b + 2] / 16.0F, 1.0F);
                    m.transform(p4);
                    vc.addVertex(p4.x, p4.y, p4.z, argb, q[b + 3] / 64.0F, q[b + 4] / 64.0F, OverlayTexture.NO_OVERLAY, luz,
                            n3.x, n3.y, n3.z);
                }
            }
            pose.popPose();
        }
    }
}
