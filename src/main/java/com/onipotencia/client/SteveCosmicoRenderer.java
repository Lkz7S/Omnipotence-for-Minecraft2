package com.onipotencia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.onipotencia.entity.SteveCosmico;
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

/** O Steve Cósmico: 50 blocos, a pele do Steve virada em espaço, em 3D (voxels) e acesa. */
public class SteveCosmicoRenderer extends HumanoidMobRenderer<SteveCosmico, ModeloSteveCosmico> {
    public SteveCosmicoRenderer(EntityRendererProvider.Context contexto) {
        super(contexto, new ModeloSteveCosmico(contexto.bakeLayer(ModelLayers.PLAYER)), SteveCosmico.LARGURA * 0.5F);
        this.addLayer(new Camada3D(this));
    }

    @Override
    public ResourceLocation getTextureLocation(SteveCosmico e) {
        return TexturasExtras.steveCosmico();
    }

    @Override
    protected void scale(SteveCosmico e, PoseStack pose, float pt) {
        float s = SteveCosmico.ESCALA;
        pose.scale(s, s, s);
    }

    @Override
    protected int getBlockLightLevel(SteveCosmico e, BlockPos pos) {
        return 15;
    }

    @Override
    protected float getFlipDegrees(SteveCosmico e) {
        return 0.0F;
    }

    static class Camada3D extends RenderLayer<SteveCosmico, ModeloSteveCosmico> {
        Camada3D(RenderLayerParent<SteveCosmico, ModeloSteveCosmico> pai) {
            super(pai);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buf, int luz, SteveCosmico e, float passo, float quanto, float pt,
                           float idade, float yaw, float pitch) {
            if (e.isInvisible()) return;
            ResourceLocation tex = TexturasExtras.steveCosmico();
            Voxels3D v = TexturasExtras.voxelsSteve();
            ModeloSteveCosmico m = this.getParentModel();
            ModelPart[] pecas = {m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg};
            float k = Mth.clamp(0.4F + 0.2F * Mth.sin(idade * 0.1F) + (e.acao() != SteveCosmico.NADA ? 0.3F : 0), 0, 1);
            if (v != null) {
                v.desenhar(pose, buf.getBuffer(RenderType.entityCutoutNoCull(tex)), pecas, 15728880, 1.0F, 0);
                v.desenhar(pose, buf.getBuffer(RenderType.eyes(tex)), pecas, 15728880, k, 205.0F);
            } else {
                m.renderToBuffer(pose, buf.getBuffer(RenderType.eyes(tex)), 15728880, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, net.minecraft.util.FastColor.ARGB32.colorFromFloat(1.0F, k, k, k));
            }
        }
    }
}
