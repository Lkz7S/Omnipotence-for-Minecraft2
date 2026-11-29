package com.onipotencia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.onipotencia.entity.BuracoNegro;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * O buraco negro em 3D, no estilo do Gargântua (Interstellar):
 * - a esfera negra do horizonte de eventos (nada de luz sai dali);
 * - o disco de acreção em volta, com faixas girando (mais rápido perto do centro, como na física de verdade)
 *   e o lado que vem na sua direção mais brilhante (efeito Doppler);
 * - a imagem do disco de trás curvada por cima e por baixo do buraco (lente gravitacional) e o anel de fótons;
 * - um brilho fraco em volta.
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
        float r = e.raio();
        float tempo = (e.tickCount + pt) / 20.0F;
        Vec3 camera = this.entityRenderDispatcher.camera.getPosition();
        double ex = Mth.lerp(pt, e.xo, e.getX()), ey = Mth.lerp(pt, e.yo, e.getY()), ez = Mth.lerp(pt, e.zo, e.getZ());
        // câmera em relação ao centro do buraco
        float cx = (float) (camera.x - ex), cy = (float) (camera.y - ey), cz = (float) (camera.z - ez);

        // 1) Horizonte de eventos: preto total, escreve profundidade (esconde o disco atrás dele)
        Matrix4f m = ps.last().pose();
        esfera(m, buf.getBuffer(RenderType.debugQuads()), r);

        // 2) Disco de acreção (no plano do "equador", em 3D de verdade)
        VertexConsumer brilho = buf.getBuffer(RenderType.lightning());
        disco(m, brilho, r, tempo, cx, cy, cz);

        // 3) Lente gravitacional + anel de fótons + brilho (sempre virados para você)
        ps.pushPose();
        ps.mulPose(this.entityRenderDispatcher.cameraOrientation());
        float distCam = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
        float deLado = distCam < 1.0E-3F ? 1.0F : 1.0F - Math.abs(cy / distCam); // 1 = vendo o disco de lado
        lente(ps.last().pose(), buf.getBuffer(RenderType.lightning()), r, tempo, 0.35F + 0.65F * deLado);
        ps.popPose();

        super.render(e, yaw, pt, ps, buf, luz);
    }

    // =====================================================================

    private static void esfera(Matrix4f m, VertexConsumer vc, float r) {
        int lat = 18, lon = 32;
        float raio = r * 1.002F;
        for (int i = 0; i < lat; i++) {
            float t0 = (float) Math.PI * i / lat, t1 = (float) Math.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                float p0 = (float) (2 * Math.PI) * j / lon, p1 = (float) (2 * Math.PI) * (j + 1) / lon;
                ponto(m, vc, raio, t0, p0);
                ponto(m, vc, raio, t1, p0);
                ponto(m, vc, raio, t1, p1);
                ponto(m, vc, raio, t0, p1);
            }
        }
    }

    private static void ponto(Matrix4f m, VertexConsumer vc, float r, float teta, float fi) {
        float x = r * Mth.sin(teta) * Mth.cos(fi), y = r * Mth.cos(teta), z = r * Mth.sin(teta) * Mth.sin(fi);
        vc.addVertex(m, x, y, z).setColor(0, 0, 0, 255);
    }

    /** Disco de acreção: do raio interno (1.6 R) ao externo (6 R), com faixas, giro kepleriano e Doppler. */
    private static void disco(Matrix4f m, VertexConsumer vc, float r, float tempo, float cx, float cy, float cz) {
        int aneis = 22, fatias = 96;
        float dentro = r * 1.6F, fora = r * 6.0F;
        for (int i = 0; i < aneis; i++) {
            float a0 = (float) i / aneis, a1 = (float) (i + 1) / aneis;
            float r0 = Mth.lerp(a0 * a0, dentro, fora), r1 = Mth.lerp(a1 * a1, dentro, fora);
            for (int j = 0; j < fatias; j++) {
                float f0 = (float) (2 * Math.PI) * j / fatias, f1 = (float) (2 * Math.PI) * (j + 1) / fatias;
                int[] c00 = corDisco(r, r0, f0, a0, tempo, cx, cy, cz);
                int[] c10 = corDisco(r, r1, f0, a1, tempo, cx, cy, cz);
                int[] c11 = corDisco(r, r1, f1, a1, tempo, cx, cy, cz);
                int[] c01 = corDisco(r, r0, f1, a0, tempo, cx, cy, cz);
                // as duas faces (dá para ver de cima e de baixo)
                v(m, vc, r0, f0, c00); v(m, vc, r1, f0, c10); v(m, vc, r1, f1, c11); v(m, vc, r0, f1, c01);
                v(m, vc, r0, f1, c01); v(m, vc, r1, f1, c11); v(m, vc, r1, f0, c10); v(m, vc, r0, f0, c00);
            }
        }
    }

    private static void v(Matrix4f m, VertexConsumer vc, float raio, float fi, int[] c) {
        vc.addVertex(m, raio * Mth.cos(fi), 0, raio * Mth.sin(fi)).setColor(c[0], c[1], c[2], c[3]);
    }

    private static int[] corDisco(float r, float raio, float fi, float fracao, float tempo, float cx, float cy, float cz) {
        // giro kepleriano: perto do centro gira muito mais rápido
        float omega = 1.6F * (float) Math.pow(raio / (r * 1.6F), -1.5);
        float fase = fi - tempo * omega;
        float faixas = 0.72F + 0.18F * Mth.sin(fase * 7.0F + raio * 0.9F) + 0.10F * Mth.sin(fase * 17.0F - raio * 2.3F);
        // Doppler: o lado do disco que gira na sua direção brilha mais
        float px = raio * Mth.cos(fi), pz = raio * Mth.sin(fi);
        float vx = -Mth.sin(fi), vz = Mth.cos(fi);
        float dx = cx - px, dy = cy, dz = cz - pz;
        float dl = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float doppler = dl < 1.0E-3F ? 1.0F : 1.0F + 0.55F * (vx * dx + vz * dz) / dl;
        float calor = (float) Math.pow(1.0F - fracao, 1.4);
        float brilho = Mth.clamp(calor * faixas * doppler, 0.0F, 1.6F);
        // branco-amarelado por dentro -> laranja -> vermelho escuro por fora
        int vr = (int) Mth.clamp(255 * Math.min(1.0F, 0.55F + brilho), 0, 255);
        int vg = (int) Mth.clamp(255 * (0.18F + 0.75F * calor * calor) * Math.min(1.2F, brilho + 0.2F), 0, 255);
        int vb = (int) Mth.clamp(255 * 0.55F * calor * calor * calor * brilho, 0, 255);
        int alfa = (int) Mth.clamp(255 * brilho * (fracao > 0.85F ? (1.0F - fracao) / 0.15F : 1.0F), 0, 255);
        return new int[]{vr, vg, vb, alfa};
    }

    /** A parte de trás do disco, curvada pela gravidade: um arco grosso por cima e um fino por baixo, + anel de fótons. */
    private static void lente(Matrix4f m, VertexConsumer vc, float r, float tempo, float forca) {
        int fatias = 96;
        for (int j = 0; j < fatias; j++) {
            float f0 = (float) (2 * Math.PI) * j / fatias, f1 = (float) (2 * Math.PI) * (j + 1) / fatias;
            // anel de fótons: fininho, quase branco, logo na borda da sombra
            anel(m, vc, r * 1.0F, r * 1.06F, f0, f1, new int[]{255, 235, 190, (int) (230 * forca)}, new int[]{255, 200, 120, 0});
            // imagem do disco de trás: mais grossa em cima (seno > 0), fina embaixo
            float g0 = espessura(f0), g1 = espessura(f1);
            float pulso = 0.9F + 0.1F * Mth.sin(tempo * 2.0F + f0 * 5.0F);
            int a = (int) (200 * forca * pulso);
            anelVariavel(m, vc, r * 1.06F, f0, f1, r * g0, r * g1, new int[]{255, 200, 110, a}, new int[]{200, 70, 10, 0});
        }
        // brilho em volta (bem fraco)
        for (int j = 0; j < fatias; j++) {
            float f0 = (float) (2 * Math.PI) * j / fatias, f1 = (float) (2 * Math.PI) * (j + 1) / fatias;
            anel(m, vc, r * 1.05F, r * 3.2F, f0, f1, new int[]{255, 120, 40, (int) (45 * forca)}, new int[]{120, 30, 0, 0});
        }
    }

    private static float espessura(float fi) {
        float s = Mth.sin(fi);
        return s >= 0 ? 0.12F + 0.95F * (float) Math.pow(s, 0.7) : 0.06F + 0.28F * (float) Math.pow(-s, 0.7);
    }

    private static void anel(Matrix4f m, VertexConsumer vc, float r0, float r1, float f0, float f1, int[] dentro, int[] fora) {
        anelVariavel(m, vc, r0, f0, f1, r1 - r0, r1 - r0, dentro, fora);
    }

    /** Um pedaço de anel virado para a câmera (as duas faces, porque esse tipo de desenho esconde a face de trás). */
    private static void anelVariavel(Matrix4f m, VertexConsumer vc, float r0, float f0, float f1, float g0, float g1,
                                     int[] dentro, int[] fora) {
        float e0 = r0 + g0, e1 = r0 + g1;
        float[][] p = {
                {r0 * Mth.cos(f0), r0 * Mth.sin(f0)}, {e0 * Mth.cos(f0), e0 * Mth.sin(f0)},
                {e1 * Mth.cos(f1), e1 * Mth.sin(f1)}, {r0 * Mth.cos(f1), r0 * Mth.sin(f1)}};
        int[][] c = {dentro, fora, fora, dentro};
        for (int k = 0; k < 4; k++) vc.addVertex(m, p[k][0], p[k][1], 0).setColor(c[k][0], c[k][1], c[k][2], c[k][3]);
        for (int k = 3; k >= 0; k--) vc.addVertex(m, p[k][0], p[k][1], 0).setColor(c[k][0], c[k][1], c[k][2], c[k][3]);
    }
}
