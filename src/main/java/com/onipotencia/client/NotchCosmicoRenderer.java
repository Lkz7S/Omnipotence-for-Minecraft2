package com.onipotencia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.onipotencia.entity.NotchCosmico;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * O Notch Cósmico: a pele de espaço e código (em alta, feita na hora), o dobro do tamanho de um jogador, aceso; por cima,
 * a pele em 3D (voxels) e o brilho das partes claras (olhos, "{ }"); em volta, um anel de código girando.
 */
public class NotchCosmicoRenderer extends HumanoidMobRenderer<NotchCosmico, ModeloNotchCosmico> {
    private static final String ANEL = "while(true){ cosmos.create(); } 0101 ∞ ";

    public NotchCosmicoRenderer(EntityRendererProvider.Context contexto) {
        super(contexto, new ModeloNotchCosmico(contexto.bakeLayer(ModelLayers.PLAYER)), 0.8F);
        this.addLayer(new Camada3D(this));
    }

    @Override
    public ResourceLocation getTextureLocation(NotchCosmico e) {
        return TexturasExtras.notchCosmico();
    }

    @Override
    protected void scale(NotchCosmico e, PoseStack pose, float pt) {
        float s = NotchCosmico.ESCALA;
        pose.scale(s, s, s);
    }

    @Override
    protected int getBlockLightLevel(NotchCosmico e, BlockPos pos) {
        return 15;
    }

    @Override
    public void render(NotchCosmico e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int luz) {
        super.render(e, yaw, pt, ps, buf, luz);
        if (e.isInvisible() || e.isDeadOrDying()) return;
        // o anel de código girando na altura da cintura (cada caractere de frente para quem olha)
        float idade = e.tickCount + pt;
        Font fonte = this.getFont();
        int n = ANEL.length();
        float raio = 1.7F, altura = NotchCosmico.ALTURA * 0.48F;
        for (int i = 0; i < n; i++) {
            char c = ANEL.charAt(i);
            if (c == ' ') continue;
            float ang = idade * 0.035F + i * Mth.TWO_PI / n;
            float x = Mth.cos(ang) * raio, z = Mth.sin(ang) * raio;
            float y = altura + Mth.sin(ang * 2 + idade * 0.05F) * 0.15F;
            int alfa = (int) (170 + 85 * Mth.sin(idade * 0.2F + i));
            ps.pushPose();
            ps.translate(x, y, z);
            ps.mulPose(this.entityRenderDispatcher.cameraOrientation());
            float k = 0.3F / 9.0F;
            ps.scale(-k, -k, k);
            String s = String.valueOf(c);
            fonte.drawInBatch(s, -fonte.width(s) / 2.0F, -4.0F, (Mth.clamp(alfa, 16, 255) << 24) | 0x50FF90, false, ps.last().pose(), buf,
                    Font.DisplayMode.NORMAL, 0, 15728880);
            ps.popPose();
        }
    }

    /** A pele em 3D e o brilho das partes claras. */
    static class Camada3D extends RenderLayer<NotchCosmico, ModeloNotchCosmico> {
        Camada3D(RenderLayerParent<NotchCosmico, ModeloNotchCosmico> pai) {
            super(pai);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buf, int luz, NotchCosmico e, float passo, float quanto, float pt,
                           float idade, float yaw, float pitch) {
            if (e.isInvisible()) return;
            ResourceLocation tex = TexturasExtras.notchCosmico();
            Voxels3D v = TexturasExtras.voxelsNotch();
            ModeloNotchCosmico m = this.getParentModel();
            ModelPart[] pecas = {m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg};
            float k = Mth.clamp(0.55F + 0.25F * Mth.sin(idade * 0.25F) + (e.acao() != NotchCosmico.NADA ? 0.25F : 0), 0, 1);
            if (v != null) {
                v.desenhar(pose, buf.getBuffer(RenderType.entityCutoutNoCull(tex)), pecas, 15728880, 1.0F, 0);
                v.desenhar(pose, buf.getBuffer(RenderType.eyes(tex)), pecas, 15728880, k, 150.0F);
            } else {
                m.renderToBuffer(pose, buf.getBuffer(RenderType.eyes(tex)), 15728880, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, net.minecraft.util.FastColor.ARGB32.colorFromFloat(1.0F, k, k, k));
            }
        }
    }
}
