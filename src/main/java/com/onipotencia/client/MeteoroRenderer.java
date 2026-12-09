package com.onipotencia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.onipotencia.entity.Meteoro;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * O meteoro em 3D: uma rocha irregular (com a textura de pedra-negra do jogo), girando,
 * com a face da frente em brasa, um brilho em volta e uma cauda de fogo atrás.
 */
public class MeteoroRenderer extends EntityRenderer<Meteoro> {
    private static final ResourceLocation PEDRA = ResourceLocation.withDefaultNamespace("block/blackstone");
    private static final Map<Integer, List<float[]>> MALHAS = new HashMap<>();

    public MeteoroRenderer(EntityRendererProvider.Context contexto) {
        super(contexto);
    }

    @Override
    public ResourceLocation getTextureLocation(Meteoro entidade) {
        return TextureAtlas.LOCATION_BLOCKS;
    }

    @Override
    public boolean shouldRender(Meteoro entidade, Frustum frustum, double x, double y, double z) {
        return entidade.shouldRenderAtSqrDistance(entidade.distanceToSqr(x, y, z))
                && frustum.isVisible(entidade.getBoundingBoxForCulling());
    }

    @Override
    public void render(Meteoro e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int luz) {
        desenhar(this.entityRenderDispatcher, e, e.raio(), e.velocidade(), false, pt, ps, buf);
        super.render(e, yaw, pt, ps, buf, luz);
    }

    /** A rocha em brasa com a cauda (também usada pelos chefes cósmicos; alma = fogo azul de alma). */
    public static void desenhar(net.minecraft.client.renderer.entity.EntityRenderDispatcher d, net.minecraft.world.entity.Entity e,
                                float r, Vec3 v, boolean alma, float pt, PoseStack ps, MultiBufferSource buf) {
        float tempo = (e.tickCount + pt) / 20.0F;
        Vector3f dir = v.lengthSqr() < 1.0E-6 ? new Vector3f(0, -1, 0) : new Vector3f((float) v.x, (float) v.y, (float) v.z).normalize();
        Vec3 camera = d.camera.getPosition();
        double ex = Mth.lerp(pt, e.xo, e.getX()), ey = Mth.lerp(pt, e.yo, e.getY()), ez = Mth.lerp(pt, e.zo, e.getZ());
        Vector3f cam = new Vector3f((float) (camera.x - ex), (float) (camera.y - ey), (float) (camera.z - ez));

        List<float[]> malha = malha(e.getId());
        Quaternionf giro = new Quaternionf().rotateY(tempo * 0.6F).rotateX(tempo * 0.37F);
        PoseStack.Pose pose = ps.last();
        Matrix4f m = pose.pose();

        // 1) A rocha
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(PEDRA);
        VertexConsumer rocha = buf.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
        Vector3f luzSol = new Vector3f(0.3F, 1.0F, 0.2F).normalize();
        for (float[] t : malha) {
            Vector3f a = new Vector3f(t[0], t[1], t[2]).rotate(giro).mul(r);
            Vector3f b = new Vector3f(t[3], t[4], t[5]).rotate(giro).mul(r);
            Vector3f c = new Vector3f(t[6], t[7], t[8]).rotate(giro).mul(r);
            Vector3f n = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a)).normalize();
            Vector3f centro = new Vector3f(a).add(b).add(c).div(3);
            if (n.dot(centro) < 0) n.negate();
            float sombra = 0.35F + 0.65F * Math.max(0, n.dot(luzSol));
            float calor = (float) Math.pow(Math.max(0, n.dot(dir)), 1.3) * 0.9F;
            int cr = (int) Mth.clamp(Mth.lerp(calor, 150 * sombra + 25, alma ? 90 : 255), 0, 255);
            int cg = (int) Mth.clamp(Mth.lerp(calor, 135 * sombra + 8, alma ? 235 : 125), 0, 255);
            int cb = (int) Mth.clamp(Mth.lerp(calor, 130 * sombra, alma ? 255 : 35), 0, 255);
            float u0 = sprite.getU0(), u1 = sprite.getU1(), v0 = sprite.getV0(), v1 = sprite.getV1();
            verticeRocha(rocha, m, pose, a, u0, v0, cr, cg, cb, n);
            verticeRocha(rocha, m, pose, b, u1, v0, cr, cg, cb, n);
            verticeRocha(rocha, m, pose, c, (u0 + u1) / 2, v1, cr, cg, cb, n);
            verticeRocha(rocha, m, pose, c, (u0 + u1) / 2, v1, cr, cg, cb, n);
        }

        // 2) Brilho em volta (mais forte na borda, como ar pegando fogo)
        VertexConsumer brilho = buf.getBuffer(RenderType.lightning());
        for (float[] t : malha) {
            Vector3f[] p = new Vector3f[3];
            int[] alfa = new int[3];
            for (int k = 0; k < 3; k++) {
                Vector3f unit = new Vector3f(t[k * 3], t[k * 3 + 1], t[k * 3 + 2]).normalize();
                p[k] = new Vector3f(unit).rotate(giro).mul(r * 1.18F);
                Vector3f paraCam = new Vector3f(cam).sub(p[k]).normalize();
                float borda = 1.0F - Math.abs(new Vector3f(unit).rotate(giro).dot(paraCam));
                alfa[k] = (int) Mth.clamp(25 + 170 * borda * borda, 0, 255);
            }
            int gr = alma ? 50 : 255, gg = alma ? 200 : 130, gb = alma ? 255 : 40;
            for (int k = 0; k < 3; k++) brilho.addVertex(m, p[k].x, p[k].y, p[k].z).setColor(gr, gg, gb, alfa[k]);
            brilho.addVertex(m, p[2].x, p[2].y, p[2].z).setColor(gr, gg, gb, alfa[2]);
            for (int k = 2; k >= 0; k--) brilho.addVertex(m, p[k].x, p[k].y, p[k].z).setColor(gr, gg, gb, alfa[k]);
            brilho.addVertex(m, p[0].x, p[0].y, p[0].z).setColor(gr, gg, gb, alfa[0]);
        }

        // 3) Cauda de fogo, para trás
        cauda(m, brilho, r, dir, tempo, alma);
    }

    private static void verticeRocha(VertexConsumer vc, Matrix4f m, PoseStack.Pose pose, Vector3f p, float u, float v,
                                     int r, int g, int b, Vector3f n) {
        vc.addVertex(m, p.x, p.y, p.z).setColor(r, g, b, 255).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, n.x, n.y, n.z);
    }

    private static void cauda(Matrix4f m, VertexConsumer vc, float r, Vector3f dir, float tempo, boolean alma) {
        Vector3f w = new Vector3f(dir).negate();
        Vector3f ref = Math.abs(w.y) > 0.9F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
        Vector3f u = new Vector3f(w).cross(ref).normalize();
        Vector3f b = new Vector3f(w).cross(u).normalize();
        float comprimento = r * 7.0F;
        float[] ts = {0.0F, 0.12F, 0.3F, 0.55F, 0.8F, 1.0F};
        int lados = 18;
        for (int i = 0; i < ts.length - 1; i++) {
            float t0 = ts[i], t1 = ts[i + 1];
            float r0 = raioCauda(r, t0, tempo), r1 = raioCauda(r, t1, tempo);
            int[] c0 = corCauda(t0, alma), c1 = corCauda(t1, alma);
            for (int j = 0; j < lados; j++) {
                float f0 = (float) (2 * Math.PI) * j / lados, f1 = (float) (2 * Math.PI) * (j + 1) / lados;
                Vector3f a0 = pontoCauda(u, b, w, r0, f0, comprimento * t0);
                Vector3f a1 = pontoCauda(u, b, w, r0, f1, comprimento * t0);
                Vector3f b1 = pontoCauda(u, b, w, r1, f1, comprimento * t1);
                Vector3f b0 = pontoCauda(u, b, w, r1, f0, comprimento * t1);
                quad(m, vc, a0, a1, b1, b0, c0, c0, c1, c1);
                quad(m, vc, b0, b1, a1, a0, c1, c1, c0, c0);
            }
        }
    }

    private static float raioCauda(float r, float t, float tempo) {
        float tremor = 1.0F + 0.08F * Mth.sin(tempo * 25.0F + t * 9.0F);
        return r * 1.1F * (float) Math.pow(1.0F - t, 0.8) * tremor;
    }

    private static int[] corCauda(float t, boolean alma) {
        if (alma) {
            if (t < 0.15F) return new int[]{200, 250, 255, 210};
            if (t < 0.4F) return new int[]{60, 210, 255, 150};
            if (t < 0.7F) return new int[]{20, 110, 200, 80};
            return new int[]{10, 30, 90, 0};
        }
        if (t < 0.15F) return new int[]{255, 235, 160, 210};
        if (t < 0.4F) return new int[]{255, 160, 50, 150};
        if (t < 0.7F) return new int[]{230, 80, 20, 80};
        return new int[]{120, 30, 10, 0};
    }

    private static Vector3f pontoCauda(Vector3f u, Vector3f b, Vector3f w, float raio, float fi, float atras) {
        return new Vector3f(u).mul(raio * Mth.cos(fi)).add(new Vector3f(b).mul(raio * Mth.sin(fi))).add(new Vector3f(w).mul(atras));
    }

    private static void quad(Matrix4f m, VertexConsumer vc, Vector3f a, Vector3f b, Vector3f c, Vector3f d,
                             int[] ca, int[] cb, int[] cc, int[] cd) {
        vc.addVertex(m, a.x, a.y, a.z).setColor(ca[0], ca[1], ca[2], ca[3]);
        vc.addVertex(m, b.x, b.y, b.z).setColor(cb[0], cb[1], cb[2], cb[3]);
        vc.addVertex(m, c.x, c.y, c.z).setColor(cc[0], cc[1], cc[2], cc[3]);
        vc.addVertex(m, d.x, d.y, d.z).setColor(cd[0], cd[1], cd[2], cd[3]);
    }

    // =====================================================================
    // Malha: icosfera irregular (cada meteoro tem a sua forma)
    // =====================================================================

    private static List<float[]> malha(int semente) {
        if (MALHAS.size() > 64) MALHAS.clear();
        return MALHAS.computeIfAbsent(semente, MeteoroRenderer::criarMalha);
    }

    private static List<float[]> criarMalha(int semente) {
        float t = (1.0F + (float) Math.sqrt(5.0)) / 2.0F;
        float[][] vs = {
                {-1, t, 0}, {1, t, 0}, {-1, -t, 0}, {1, -t, 0},
                {0, -1, t}, {0, 1, t}, {0, -1, -t}, {0, 1, -t},
                {t, 0, -1}, {t, 0, 1}, {-t, 0, -1}, {-t, 0, 1}};
        int[][] fs = {
                {0, 11, 5}, {0, 5, 1}, {0, 1, 7}, {0, 7, 10}, {0, 10, 11},
                {1, 5, 9}, {5, 11, 4}, {11, 10, 2}, {10, 7, 6}, {7, 1, 8},
                {3, 9, 4}, {3, 4, 2}, {3, 2, 6}, {3, 6, 8}, {3, 8, 9},
                {4, 9, 5}, {2, 4, 11}, {6, 2, 10}, {8, 6, 7}, {9, 8, 1}};
        List<Vector3f[]> tris = new ArrayList<>();
        for (int[] f : fs) {
            tris.add(new Vector3f[]{vetor(vs[f[0]]), vetor(vs[f[1]]), vetor(vs[f[2]])});
        }
        for (int nivel = 0; nivel < 2; nivel++) {
            List<Vector3f[]> novos = new ArrayList<>();
            for (Vector3f[] tr : tris) {
                Vector3f ab = new Vector3f(tr[0]).add(tr[1]).normalize();
                Vector3f bc = new Vector3f(tr[1]).add(tr[2]).normalize();
                Vector3f ca = new Vector3f(tr[2]).add(tr[0]).normalize();
                novos.add(new Vector3f[]{tr[0], ab, ca});
                novos.add(new Vector3f[]{tr[1], bc, ab});
                novos.add(new Vector3f[]{tr[2], ca, bc});
                novos.add(new Vector3f[]{ab, bc, ca});
            }
            tris = novos;
        }
        List<float[]> saida = new ArrayList<>();
        for (Vector3f[] tr : tris) {
            float[] f = new float[9];
            for (int k = 0; k < 3; k++) {
                Vector3f p = tr[k];
                float d = 1.0F + relevo(p.x, p.y, p.z, semente);
                f[k * 3] = p.x * d;
                f[k * 3 + 1] = p.y * d;
                f[k * 3 + 2] = p.z * d;
            }
            saida.add(f);
        }
        return saida;
    }

    private static Vector3f vetor(float[] v) {
        return new Vector3f(v[0], v[1], v[2]).normalize();
    }

    /** Relevo da rocha: algumas ondas sobrepostas (sempre igual para o mesmo meteoro). */
    private static float relevo(float x, float y, float z, int semente) {
        float s = semente * 0.618F;
        float n = 0.16F * Mth.sin(x * 2.3F + s) * Mth.sin(y * 1.9F + s * 1.7F) * Mth.sin(z * 2.1F + s * 0.4F)
                + 0.09F * Mth.sin(x * 4.7F - s * 2.1F + y * 3.1F) * Mth.cos(z * 5.3F + s)
                + 0.05F * Mth.sin(x * 9.1F + z * 7.7F + s * 3.3F) * Mth.sin(y * 8.3F - s);
        return Mth.clamp(n, -0.3F, 0.3F);
    }
}
