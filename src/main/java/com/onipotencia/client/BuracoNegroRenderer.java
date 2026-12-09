package com.onipotencia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.onipotencia.entity.BuracoNegro;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * O buraco negro, no estilo do Gargântua (Interstellar):
 * - nasce só com a sombra negra (o horizonte de eventos) e a lente dobrando o espaço em volta (Lente);
 * - conforme engole matéria, ganha o disco de acreção: fino, com anéis concêntricos laranja/amarelos,
 *   mais quente e brilhante perto do centro, girando mais rápido por dentro;
 * - o anel de fótons fininho na borda da sombra;
 * - o arco do disco de trás, por cima (grosso) e por baixo (fino); a lente de tela (Lente) curva e empurra tudo isso.
 */
public class BuracoNegroRenderer extends EntityRenderer<BuracoNegro> {
    public BuracoNegroRenderer(EntityRendererProvider.Context contexto) {
        super(contexto);
    }

    @Override
    public ResourceLocation getTextureLocation(BuracoNegro entidade) {
        return TextureAtlas.LOCATION_BLOCKS;
    }

    @Override
    public boolean shouldRender(BuracoNegro entidade, Frustum frustum, double x, double y, double z) {
        return entidade.shouldRenderAtSqrDistance(entidade.distanceToSqr(x, y, z))
                && frustum.isVisible(entidade.getBoundingBoxForCulling());
    }

    @Override
    public void render(BuracoNegro e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int luz) {
        desenhar(this.entityRenderDispatcher, e, e.raio(), e.disco(), pt, ps, buf);
    }

    /** A sombra, o disco de acreção, o anel de fótons e os arcos (também usado pelos chefes cósmicos). */
    public static void desenhar(net.minecraft.client.renderer.entity.EntityRenderDispatcher d, net.minecraft.world.entity.Entity e,
                                float r, float disco, float pt, PoseStack ps, MultiBufferSource buf) {
        float tempo = (e.tickCount + pt) / 20.0F;
        Vec3 camera = d.camera.getPosition();
        double ex = Mth.lerp(pt, e.xo, e.getX()), ey = Mth.lerp(pt, e.yo, e.getY()), ez = Mth.lerp(pt, e.zo, e.getZ());
        float cx = (float) (camera.x - ex), cy = (float) (camera.y - ey), cz = (float) (camera.z - ez);
        Matrix4f m = ps.last().pose();

        // 1) Horizonte de eventos: preto total (esconde o que está atrás)
        esfera(m, buf.getBuffer(TiposDesenho.SOLIDO), r);

        // 2) Sem a lente de verdade: um halo escuro em volta (a luz sendo engolida)
        if (!Lente.ativa) {
            ps.pushPose();
            ps.mulPose(d.cameraOrientation());
            halo(ps.last().pose(), buf.getBuffer(TiposDesenho.ESCURO), r);
            ps.popPose();
        }

        if (disco <= 0.001F) return; // ainda não engoliu nada: só a sombra

        // 3) Disco de acreção (fino, em 3D, no plano do equador)
        VertexConsumer brilho = buf.getBuffer(TiposDesenho.BRILHO);
        float dentro = r * 1.55F;
        float fora = dentro + (r * 8.0F - dentro) * (float) Math.sqrt(disco);
        float[] alturas = {-0.035F * r, 0.0F, 0.035F * r};
        float[] pesos = {0.35F, 0.65F, 0.35F};
        for (int camada = 0; camada < 3; camada++) {
            disco(m, brilho, r, dentro, fora, alturas[camada], pesos[camada] * (float) Math.sqrt(disco), tempo, cx, cy, cz);
        }

        // 4) Anel de fótons + (sem shader) a imagem do disco de trás curvada pela gravidade
        ps.pushPose();
        ps.mulPose(d.cameraOrientation());
        Matrix4f b = ps.last().pose();
        float distCam = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
        float deLado = distCam < 1.0E-3F ? 1.0F : 1.0F - Math.abs(cy / distCam);
        anelDeFotons(b, brilho, r, disco);
        // o disco de trás curvado por cima e por baixo (a lente de tela ainda empurra e curva esses arcos)
        arcos(b, brilho, r, dentro, fora, disco * (0.4F + 0.6F * deLado));
        ps.popPose();
    }

    // =====================================================================
    // Cores do disco: anéis concêntricos, quente por dentro
    // =====================================================================

    /** Temperatura do gás num raio (0..1), com as faixas (anéis) do disco. */
    private static float temperatura(float r, float raio, float dentro, float fora) {
        float t = Mth.clamp((raio - dentro) / Math.max(0.001F, fora - dentro), 0, 1);
        float borda = Mth.clamp((raio - dentro) / (r * 0.18F), 0, 1); // a borda de dentro acende rápido
        float base = (float) Math.pow(1.0F - t, 1.8) * borda;
        float x = raio / r;
        float faixas = 0.5F * Mth.sin(x * 9.3F + 1.7F) + 0.3F * Mth.sin(x * 23.1F + 0.4F) + 0.2F * Mth.sin(x * 41.7F + 2.2F);
        return Mth.clamp(base * (0.62F + 0.38F * faixas), 0, 1);
    }

    /** Branco-amarelado (mais quente) -> amarelo -> laranja -> vermelho -> quase preto. */
    private static int[] cor(float temp, float alfa) {
        float[][] paleta = {
                {0.0F, 70, 12, 0}, {0.15F, 170, 50, 5}, {0.35F, 245, 120, 25},
                {0.6F, 255, 185, 80}, {0.85F, 255, 230, 170}, {1.0F, 255, 248, 225}};
        int i = 0;
        while (i < paleta.length - 2 && temp > paleta[i + 1][0]) i++;
        float[] a = paleta[i], b = paleta[i + 1];
        float f = Mth.clamp((temp - a[0]) / (b[0] - a[0]), 0, 1);
        return new int[]{(int) Mth.lerp(f, a[1], b[1]), (int) Mth.lerp(f, a[2], b[2]), (int) Mth.lerp(f, a[3], b[3]),
                (int) Mth.clamp(255 * alfa, 0, 255)};
    }

    private static void disco(Matrix4f m, VertexConsumer vc, float r, float dentro, float fora, float y, float peso,
                              float tempo, float cx, float cy, float cz) {
        int aneis = 44, fatias = 80;
        for (int i = 0; i < aneis; i++) {
            float a0 = (float) i / aneis, a1 = (float) (i + 1) / aneis;
            float r0 = Mth.lerp(a0 * a0, dentro, fora), r1 = Mth.lerp(a1 * a1, dentro, fora);
            float t0 = temperatura(r, r0, dentro, fora), t1 = temperatura(r, r1, dentro, fora);
            if (t0 < 0.01F && t1 < 0.01F) continue;
            for (int j = 0; j < fatias; j++) {
                float f0 = (float) (2 * Math.PI) * j / fatias, f1 = (float) (2 * Math.PI) * (j + 1) / fatias;
                v(m, vc, r0, f0, y, t0, peso, r, tempo, cx, cy, cz);
                v(m, vc, r1, f0, y, t1, peso, r, tempo, cx, cy, cz);
                v(m, vc, r1, f1, y, t1, peso, r, tempo, cx, cy, cz);
                v(m, vc, r0, f1, y, t0, peso, r, tempo, cx, cy, cz);
            }
        }
    }

    private static void v(Matrix4f m, VertexConsumer vc, float raio, float fi, float y, float temp, float peso, float r,
                          float tempo, float cx, float cy, float cz) {
        float px = raio * Mth.cos(fi), pz = raio * Mth.sin(fi);
        // turbulência girando (mais rápido por dentro, como num disco de verdade)
        float omega = 1.4F * (float) Math.pow(raio / (r * 1.55F), -1.5);
        float turb = 1.0F + 0.12F * Mth.sin(fi * 3.0F - tempo * omega + raio * 0.7F);
        // o lado que vem na sua direção brilha um pouco mais
        float dx = cx - px, dy = cy - y, dz = cz - pz;
        float dl = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float doppler = dl < 1.0E-3F ? 1.0F : 1.0F + 0.3F * (-Mth.sin(fi) * dx + Mth.cos(fi) * dz) / dl;
        float t = Mth.clamp(temp * turb * doppler, 0, 1);
        int[] c = cor(t, t * 1.25F * peso);
        vc.addVertex(m, px, y, pz).setColor(c[0], c[1], c[2], c[3]);
    }

    // =====================================================================
    // Sombra, halo, anel de fótons e arcos
    // =====================================================================

    private static void esfera(Matrix4f m, VertexConsumer vc, float r) {
        int lat = 20, lon = 36;
        for (int i = 0; i < lat; i++) {
            float t0 = (float) Math.PI * i / lat, t1 = (float) Math.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                float p0 = (float) (2 * Math.PI) * j / lon, p1 = (float) (2 * Math.PI) * (j + 1) / lon;
                ponto(m, vc, r, t0, p0);
                ponto(m, vc, r, t1, p0);
                ponto(m, vc, r, t1, p1);
                ponto(m, vc, r, t0, p1);
            }
        }
    }

    private static void ponto(Matrix4f m, VertexConsumer vc, float r, float teta, float fi) {
        float x = r * Mth.sin(teta) * Mth.cos(fi), y = r * Mth.cos(teta), z = r * Mth.sin(teta) * Mth.sin(fi);
        vc.addVertex(m, x, y, z).setColor(0, 0, 0, 255);
    }

    private static void halo(Matrix4f m, VertexConsumer vc, float r) {
        int fatias = 64;
        for (int j = 0; j < fatias; j++) {
            float f0 = (float) (2 * Math.PI) * j / fatias, f1 = (float) (2 * Math.PI) * (j + 1) / fatias;
            anel(m, vc, r, r * 1.6F, f0, f1, new int[]{0, 0, 0, 200}, new int[]{0, 0, 0, 120});
            anel(m, vc, r * 1.6F, r * 4.0F, f0, f1, new int[]{0, 0, 0, 120}, new int[]{0, 0, 0, 0});
        }
    }

    private static void anelDeFotons(Matrix4f m, VertexConsumer vc, float r, float disco) {
        int fatias = 96;
        int a = (int) (235 * Math.sqrt(disco));
        for (int j = 0; j < fatias; j++) {
            float f0 = (float) (2 * Math.PI) * j / fatias, f1 = (float) (2 * Math.PI) * (j + 1) / fatias;
            anel(m, vc, r * 0.99F, r * 1.025F, f0, f1, new int[]{255, 225, 170, 0}, new int[]{255, 240, 200, a});
            anel(m, vc, r * 1.025F, r * 1.07F, f0, f1, new int[]{255, 240, 200, a}, new int[]{255, 160, 60, 0});
        }
    }

    /** O disco de trás visto por cima (arco grosso) e por baixo (arco fino), com os mesmos anéis do disco. */
    private static void arcos(Matrix4f m, VertexConsumer vc, float r, float dentro, float fora, float forca) {
        int fatias = 96, camadas = 14;
        float base = r * 1.07F;
        for (int j = 0; j < fatias; j++) {
            float f0 = (float) (2 * Math.PI) * j / fatias, f1 = (float) (2 * Math.PI) * (j + 1) / fatias;
            float g0 = espessura(f0) * r, g1 = espessura(f1) * r;
            for (int k = 0; k < camadas; k++) {
                float q0 = (float) k / camadas, q1 = (float) (k + 1) / camadas;
                float t0 = temperatura(r, Mth.lerp(q0, dentro, dentro + (fora - dentro) * 0.55F), dentro, fora);
                float t1 = temperatura(r, Mth.lerp(q1, dentro, dentro + (fora - dentro) * 0.55F), dentro, fora);
                int[] c0 = cor(t0, t0 * 1.6F * forca), c1 = cor(t1, t1 * 1.6F * forca);
                float a0 = base + g0 * q0, a1 = base + g0 * q1, b0 = base + g1 * q0, b1 = base + g1 * q1;
                vc.addVertex(m, a0 * Mth.cos(f0), a0 * Mth.sin(f0), 0).setColor(c0[0], c0[1], c0[2], c0[3]);
                vc.addVertex(m, a1 * Mth.cos(f0), a1 * Mth.sin(f0), 0).setColor(c1[0], c1[1], c1[2], c1[3]);
                vc.addVertex(m, b1 * Mth.cos(f1), b1 * Mth.sin(f1), 0).setColor(c1[0], c1[1], c1[2], c1[3]);
                vc.addVertex(m, b0 * Mth.cos(f1), b0 * Mth.sin(f1), 0).setColor(c0[0], c0[1], c0[2], c0[3]);
            }
        }
    }

    private static float espessura(float fi) {
        float s = Mth.sin(fi);
        return s >= 0 ? 0.05F + 0.85F * (float) Math.pow(s, 0.65) : 0.03F + 0.28F * (float) Math.pow(-s, 0.65);
    }

    private static void anel(Matrix4f m, VertexConsumer vc, float r0, float r1, float f0, float f1, int[] dentro, int[] fora) {
        vc.addVertex(m, r0 * Mth.cos(f0), r0 * Mth.sin(f0), 0).setColor(dentro[0], dentro[1], dentro[2], dentro[3]);
        vc.addVertex(m, r1 * Mth.cos(f0), r1 * Mth.sin(f0), 0).setColor(fora[0], fora[1], fora[2], fora[3]);
        vc.addVertex(m, r1 * Mth.cos(f1), r1 * Mth.sin(f1), 0).setColor(fora[0], fora[1], fora[2], fora[3]);
        vc.addVertex(m, r0 * Mth.cos(f1), r0 * Mth.sin(f1), 0).setColor(dentro[0], dentro[1], dentro[2], dentro[3]);
    }
}
