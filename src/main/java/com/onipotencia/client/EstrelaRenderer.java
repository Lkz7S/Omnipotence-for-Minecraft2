package com.onipotencia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.onipotencia.entity.Estrela;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A estrela: superfície fervendo (granulação), bordas mais escuras e avermelhadas (como o Sol de verdade),
 * coroa brilhante com raios. Instável: incha e avermelha (gigante vermelha). Colapso: encolhe azulada.
 * Supernova: clarão, uma casca de luz que se expande até a área da explosão e, no centro, um pulsar girando.
 */
public class EstrelaRenderer extends EntityRenderer<Estrela> {
    public EstrelaRenderer(EntityRendererProvider.Context contexto) {
        super(contexto);
    }

    @Override
    public ResourceLocation getTextureLocation(Estrela entidade) {
        return TextureAtlas.LOCATION_BLOCKS;
    }

    @Override
    public boolean shouldRender(Estrela entidade, Frustum frustum, double x, double y, double z) {
        return entidade.shouldRenderAtSqrDistance(entidade.distanceToSqr(x, y, z))
                && frustum.isVisible(entidade.getBoundingBoxForCulling());
    }

    @Override
    public void render(Estrela e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int luz) {
        float r = e.raio();
        float idade = e.idade() + pt;
        float tempo = (e.tickCount + pt) / 20.0F;
        int fase = e.fase();
        Vec3 camera = this.entityRenderDispatcher.camera.getPosition();
        double ex = Mth.lerp(pt, e.xo, e.getX()), ey = Mth.lerp(pt, e.yo, e.getY()), ez = Mth.lerp(pt, e.zo, e.getZ());
        Vector3f cam = new Vector3f((float) (camera.x - ex), (float) (camera.y - ey), (float) (camera.z - ez));
        Matrix4f m = ps.last().pose();

        // tamanho e cores de cada fase
        float raio;
        int[] centro, borda;
        float corona = 1.0F;
        switch (fase) {
            case Estrela.NASCENDO -> {
                float t = Math.min(1, idade / Estrela.T_NASCENDO);
                raio = r * (1 - (1 - t) * (1 - t));
                centro = new int[]{255, 246, 220};
                borda = new int[]{255, 170, 70};
                corona = t;
            }
            case Estrela.INSTAVEL -> {
                float t = Math.min(1, idade / Estrela.T_INSTAVEL);
                raio = r * (1 + 0.35F * t + 0.06F * t * Mth.sin(idade * 0.7F));
                centro = mistura(new int[]{255, 246, 220}, new int[]{255, 140, 70}, t);
                borda = mistura(new int[]{255, 170, 70}, new int[]{190, 40, 15}, t);
                corona = 1 + t;
            }
            case Estrela.COLAPSO -> {
                float t = Math.min(1, idade / Estrela.T_COLAPSO);
                raio = r * 1.35F * (1 - t * t) + r * 0.05F;
                centro = new int[]{220, 235, 255};
                borda = new int[]{140, 170, 255};
                corona = 1.5F * (1 - t);
            }
            case Estrela.SUPERNOVA -> {
                renderSupernova(e, m, ps, buf, r, idade, tempo, cam);
                return;
            }
            default -> {
                raio = r * (1 + 0.01F * Mth.sin(tempo * 1.5F));
                centro = new int[]{255, 246, 220};
                borda = new int[]{255, 170, 70};
            }
        }
        superficie(m, buf.getBuffer(TiposDesenho.SOLIDO), raio, tempo, cam, centro, borda);

        ps.pushPose();
        ps.mulPose(this.entityRenderDispatcher.cameraOrientation());
        coroa(ps.last().pose(), buf.getBuffer(TiposDesenho.BRILHO), raio, tempo, borda, corona);
        ps.popPose();
    }

    private static int[] mistura(int[] a, int[] b, float t) {
        return new int[]{(int) Mth.lerp(t, a[0], b[0]), (int) Mth.lerp(t, a[1], b[1]), (int) Mth.lerp(t, a[2], b[2])};
    }

    /** Esfera com granulação animada e escurecimento de borda. */
    private static void superficie(Matrix4f m, VertexConsumer vc, float r, float tempo, Vector3f cam, int[] centro, int[] borda) {
        int lat = 28, lon = 52;
        for (int i = 0; i < lat; i++) {
            float t0 = (float) Math.PI * i / lat, t1 = (float) Math.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                float p0 = (float) (2 * Math.PI) * j / lon, p1 = (float) (2 * Math.PI) * (j + 1) / lon;
                pontoSol(m, vc, r, t0, p0, tempo, cam, centro, borda);
                pontoSol(m, vc, r, t1, p0, tempo, cam, centro, borda);
                pontoSol(m, vc, r, t1, p1, tempo, cam, centro, borda);
                pontoSol(m, vc, r, t0, p1, tempo, cam, centro, borda);
            }
        }
    }

    private static void pontoSol(Matrix4f m, VertexConsumer vc, float r, float teta, float fi, float tempo, Vector3f cam,
                                 int[] centro, int[] borda) {
        float nx = Mth.sin(teta) * Mth.cos(fi), ny = Mth.cos(teta), nz = Mth.sin(teta) * Mth.sin(fi);
        float x = r * nx, y = r * ny, z = r * nz;
        Vector3f paraCam = new Vector3f(cam).sub(x, y, z).normalize();
        float mu = Math.max(0, nx * paraCam.x + ny * paraCam.y + nz * paraCam.z);
        float limbo = 0.35F + 0.65F * (float) Math.pow(mu, 0.55);
        float grao = 0.86F + 0.14F * (Mth.sin(nx * 23 + tempo * 1.3F) * Mth.sin(ny * 19 - tempo * 0.9F) * Mth.sin(nz * 21 + tempo));
        float t = Mth.clamp(limbo, 0, 1);
        int cr = (int) Mth.clamp(Mth.lerp(t, borda[0], centro[0]) * grao, 0, 255);
        int cg = (int) Mth.clamp(Mth.lerp(t, borda[1], centro[1]) * grao, 0, 255);
        int cb = (int) Mth.clamp(Mth.lerp(t, borda[2], centro[2]) * grao, 0, 255);
        vc.addVertex(m, x, y, z).setColor(cr, cg, cb, 255);
    }

    /** Coroa: brilho em volta, com raios irregulares que mexem. */
    private static void coroa(Matrix4f m, VertexConsumer vc, float r, float tempo, int[] cor, float forca) {
        int fatias = 120;
        for (int j = 0; j < fatias; j++) {
            float f0 = (float) (2 * Math.PI) * j / fatias, f1 = (float) (2 * Math.PI) * (j + 1) / fatias;
            float e0 = r * (1.6F + 0.9F * raio(f0, tempo)) , e1 = r * (1.6F + 0.9F * raio(f1, tempo));
            int a = (int) Mth.clamp(170 * forca, 0, 255);
            quadAnel(m, vc, r * 0.98F, e0, e1, f0, f1, new int[]{255, 235, 190, a}, new int[]{cor[0], cor[1], cor[2], 0});
            quadAnel(m, vc, r * 0.98F, r * 3.0F, r * 3.0F, f0, f1, new int[]{cor[0], cor[1], cor[2], (int) (a * 0.35F)},
                    new int[]{cor[0], cor[1] / 2, 0, 0});
        }
    }

    private static float raio(float fi, float tempo) {
        float s = 0.5F * Mth.sin(fi * 7 + tempo * 0.8F) + 0.3F * Mth.sin(fi * 13 - tempo * 1.3F) + 0.2F * Mth.sin(fi * 29 + tempo * 2.1F);
        return Math.max(0, s);
    }

    private static void quadAnel(Matrix4f m, VertexConsumer vc, float r0, float e0, float e1, float f0, float f1, int[] dentro, int[] fora) {
        vc.addVertex(m, r0 * Mth.cos(f0), r0 * Mth.sin(f0), 0).setColor(dentro[0], dentro[1], dentro[2], dentro[3]);
        vc.addVertex(m, e0 * Mth.cos(f0), e0 * Mth.sin(f0), 0).setColor(fora[0], fora[1], fora[2], fora[3]);
        vc.addVertex(m, e1 * Mth.cos(f1), e1 * Mth.sin(f1), 0).setColor(fora[0], fora[1], fora[2], fora[3]);
        vc.addVertex(m, r0 * Mth.cos(f1), r0 * Mth.sin(f1), 0).setColor(dentro[0], dentro[1], dentro[2], dentro[3]);
    }

    // =====================================================================
    // Supernova
    // =====================================================================

    private void renderSupernova(Estrela e, Matrix4f m, PoseStack ps, MultiBufferSource buf, float r, float idade, float tempo,
                                 Vector3f cam) {
        float area = e.explosao();
        float onda = (float) Estrela.raioDaOnda(area, idade);
        float vida = Mth.clamp(1 - idade / Estrela.T_SUPERNOVA, 0, 1);
        VertexConsumer brilho = buf.getBuffer(TiposDesenho.BRILHO);

        // casca de luz: branca no começo, depois azul e por fim laranja (a nebulosa)
        int[] cor = idade < 15 ? new int[]{255, 255, 255} : (idade < 50 ? new int[]{150, 200, 255} : new int[]{255, 140, 70});
        casca(m, brilho, onda, cor, (int) (200 * vida * vida), cam);
        casca(m, brilho, onda * 0.82F, new int[]{255, 90, 160}, (int) (110 * vida * vida), cam);

        ps.pushPose();
        ps.mulPose(this.entityRenderDispatcher.cameraOrientation());
        Matrix4f b = ps.last().pose();
        // clarão
        float clarao = Mth.clamp(1 - idade / 30.0F, 0, 1);
        if (clarao > 0) {
            int fatias = 64;
            for (int j = 0; j < fatias; j++) {
                float f0 = (float) (2 * Math.PI) * j / fatias, f1 = (float) (2 * Math.PI) * (j + 1) / fatias;
                quadAnel(b, brilho, 0, r * 6 * (1.2F - clarao * 0.2F), r * 6 * (1.2F - clarao * 0.2F), f0, f1,
                        new int[]{255, 255, 255, (int) (255 * clarao)}, new int[]{200, 220, 255, 0});
            }
        }
        // o pulsar que sobra no centro
        float nucleo = Math.max(1.0F, r * 0.04F);
        int fatias = 24;
        for (int j = 0; j < fatias; j++) {
            float f0 = (float) (2 * Math.PI) * j / fatias, f1 = (float) (2 * Math.PI) * (j + 1) / fatias;
            quadAnel(b, brilho, 0, nucleo * 3, nucleo * 3, f0, f1, new int[]{220, 235, 255, 255}, new int[]{120, 160, 255, 0});
        }
        ps.popPose();
        // feixes do pulsar girando
        float ang = tempo * 6.0F;
        Vector3f eixo = new Vector3f(Mth.sin(ang) * 0.4F, 1.0F, Mth.cos(ang) * 0.4F).normalize();
        feixe(m, brilho, eixo, nucleo, r * 4.0F, cam);
        feixe(m, brilho, new Vector3f(eixo).negate(), nucleo, r * 4.0F, cam);
    }

    private static void casca(Matrix4f m, VertexConsumer vc, float raio, int[] cor, int alfa, Vector3f cam) {
        if (alfa <= 0 || raio <= 0.1F) return;
        int lat = 24, lon = 48;
        for (int i = 0; i < lat; i++) {
            float t0 = (float) Math.PI * i / lat, t1 = (float) Math.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                float p0 = (float) (2 * Math.PI) * j / lon, p1 = (float) (2 * Math.PI) * (j + 1) / lon;
                pontoCasca(m, vc, raio, t0, p0, cor, alfa, cam);
                pontoCasca(m, vc, raio, t1, p0, cor, alfa, cam);
                pontoCasca(m, vc, raio, t1, p1, cor, alfa, cam);
                pontoCasca(m, vc, raio, t0, p1, cor, alfa, cam);
            }
        }
    }

    /** Mais brilho na borda da casca (onde você olha "de lado" para ela), como uma bolha de luz. */
    private static void pontoCasca(Matrix4f m, VertexConsumer vc, float r, float teta, float fi, int[] cor, int alfa, Vector3f cam) {
        float nx = Mth.sin(teta) * Mth.cos(fi), ny = Mth.cos(teta), nz = Mth.sin(teta) * Mth.sin(fi);
        float x = r * nx, y = r * ny, z = r * nz;
        Vector3f paraCam = new Vector3f(cam).sub(x, y, z).normalize();
        float lado = 1 - Math.abs(nx * paraCam.x + ny * paraCam.y + nz * paraCam.z);
        int a = (int) Mth.clamp(alfa * (0.25F + 0.75F * lado * lado), 0, 255);
        vc.addVertex(m, x, y, z).setColor(cor[0], cor[1], cor[2], a);
    }

    private static void feixe(Matrix4f m, VertexConsumer vc, Vector3f eixo, float base, float comprimento, Vector3f cam) {
        Vector3f lado = new Vector3f(eixo).cross(cam).normalize().mul(base);
        Vector3f ponta = new Vector3f(eixo).mul(comprimento);
        vc.addVertex(m, -lado.x, -lado.y, -lado.z).setColor(200, 225, 255, 230);
        vc.addVertex(m, lado.x, lado.y, lado.z).setColor(200, 225, 255, 230);
        vc.addVertex(m, ponta.x + lado.x * 4, ponta.y + lado.y * 4, ponta.z + lado.z * 4).setColor(120, 160, 255, 0);
        vc.addVertex(m, ponta.x - lado.x * 4, ponta.y - lado.y * 4, ponta.z - lado.z * 4).setColor(120, 160, 255, 0);
    }
}
