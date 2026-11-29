package com.onipotencia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.onipotencia.entity.Tsunami;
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
import org.joml.Vector3f;

/**
 * A onda do tsunami em 3D: costas inclinadas, crista com espuma, a "boca" curvando para frente e o tubo por dentro.
 * Usa a textura animada da água do próprio jogo, transparente; as pontas da onda são mais baixas.
 */
public class TsunamiRenderer extends EntityRenderer<Tsunami> {
    private static final ResourceLocation AGUA = ResourceLocation.withDefaultNamespace("block/water_still");

    /** Perfil da onda (para frente, altura), em frações da altura. */
    private static final float[][] PERFIL = {
            {-3.0F, 0.0F}, {-2.0F, 0.16F}, {-1.25F, 0.42F}, {-0.6F, 0.78F}, {-0.15F, 0.97F}, {0.2F, 1.0F},
            {0.5F, 0.93F}, {0.78F, 0.76F}, {0.82F, 0.56F}, {0.62F, 0.48F}, {0.42F, 0.4F}, {0.3F, 0.22F}, {0.24F, 0.0F}};

    public TsunamiRenderer(EntityRendererProvider.Context contexto) {
        super(contexto);
    }

    @Override
    public ResourceLocation getTextureLocation(Tsunami entidade) {
        return TextureAtlas.LOCATION_BLOCKS;
    }

    @Override
    public boolean shouldRender(Tsunami entidade, Frustum frustum, double x, double y, double z) {
        return entidade.shouldRenderAtSqrDistance(entidade.distanceToSqr(x, y, z))
                && frustum.isVisible(entidade.getBoundingBoxForCulling());
    }

    @Override
    public void render(Tsunami e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int luz) {
        Vec3 d = e.direcao();
        float h = e.altura(), meia = e.largura() / 2.0F;
        float tempo = (e.tickCount + pt) / 20.0F;
        Vector3f frente = new Vector3f((float) d.x, 0, (float) d.z);
        Vector3f lado = new Vector3f((float) -d.z, 0, (float) d.x);
        TextureAtlasSprite agua = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(AGUA);
        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS));
        PoseStack.Pose pose = ps.last();
        Matrix4f m = pose.pose();
        int luzOnda = Math.max(luz, LightTexture.pack(10, 12));

        int segmentos = (int) Mth.clamp(e.largura() / 2.0F, 16, 96);
        for (int i = 0; i < segmentos; i++) {
            float w0 = -meia + 2 * meia * i / segmentos, w1 = -meia + 2 * meia * (i + 1) / segmentos;
            float h0 = (float) Tsunami.alturaNaLargura(h, w0, meia), h1 = (float) Tsunami.alturaNaLargura(h, w1, meia);
            for (int k = 0; k < PERFIL.length - 1; k++) {
                Vector3f a = ponto(frente, lado, w0, h0, PERFIL[k], tempo);
                Vector3f b = ponto(frente, lado, w1, h1, PERFIL[k], tempo);
                Vector3f c = ponto(frente, lado, w1, h1, PERFIL[k + 1], tempo);
                Vector3f dd = ponto(frente, lado, w0, h0, PERFIL[k + 1], tempo);
                Vector3f n = new Vector3f(b).sub(a).cross(new Vector3f(dd).sub(a));
                if (n.lengthSquared() < 1.0E-8F) n.set(0, 1, 0);
                else n.normalize();
                int[] c0 = cor(k), c1 = cor(k + 1);
                vertice(vc, m, pose, a, agua.getU0(), agua.getV0(), c0, luzOnda, n);
                vertice(vc, m, pose, b, agua.getU1(), agua.getV0(), c0, luzOnda, n);
                vertice(vc, m, pose, c, agua.getU1(), agua.getV1(), c1, luzOnda, n);
                vertice(vc, m, pose, dd, agua.getU0(), agua.getV1(), c1, luzOnda, n);
            }
        }
        super.render(e, yaw, pt, ps, buf, luz);
    }

    /** Ponto do perfil, com um balanço leve na superfície. */
    private static Vector3f ponto(Vector3f frente, Vector3f lado, float w, float hLocal, float[] perfil, float tempo) {
        float f = perfil[0] * hLocal, y = perfil[1] * hLocal;
        float onda = 0.25F * Mth.sin(w * 0.35F + tempo * 3.0F + perfil[0]) * Math.min(1.0F, hLocal / 6.0F);
        return new Vector3f(frente).mul(f).add(new Vector3f(lado).mul(w)).add(0, y + onda, 0);
    }

    /** Azul profundo nas costas, espuma branca na crista, mais escuro dentro do tubo. */
    private static int[] cor(int k) {
        if (k <= 2) return new int[]{40, 95, 185, 200};
        if (k <= 4) return new int[]{70, 135, 215, 210};
        if (k <= 7) return new int[]{220, 235, 248, 225};
        if (k <= 9) return new int[]{90, 150, 220, 215};
        return new int[]{30, 75, 160, 205};
    }

    private static void vertice(VertexConsumer vc, Matrix4f m, PoseStack.Pose pose, Vector3f p, float u, float v,
                                int[] c, int luz, Vector3f n) {
        vc.addVertex(m, p.x, p.y, p.z).setColor(c[0], c[1], c[2], c[3]).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(luz).setNormal(pose, n.x, n.y, n.z);
    }
}
