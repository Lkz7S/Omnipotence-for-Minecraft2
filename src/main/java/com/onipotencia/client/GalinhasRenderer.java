package com.onipotencia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.onipotencia.entity.GalinhaCorrompida;
import com.onipotencia.entity.GalinhaCosmica;
import net.minecraft.client.model.ChickenModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** As galinhas: a Cósmica (6x, nebulosa acesa) e a Corrompida (vermelho-escuro, olhos vermelhos acesos). */
public final class GalinhasRenderer {
    private GalinhasRenderer() {}

    public static class Cosmica extends MobRenderer<GalinhaCosmica, ChickenModel<GalinhaCosmica>> {
        public Cosmica(EntityRendererProvider.Context contexto) {
            super(contexto, new ChickenModel<>(contexto.bakeLayer(ModelLayers.CHICKEN)), 1.6F);
            this.addLayer(new RenderLayer<>(this) {
                @Override
                public void render(PoseStack pose, MultiBufferSource buf, int luz, GalinhaCosmica e, float passo, float quanto, float pt,
                                   float idade, float yaw, float pitch) {
                    float k = Mth.clamp(0.35F + 0.2F * Mth.sin(idade * 0.15F) + (e.acao() != GalinhaCosmica.NADA ? 0.3F : 0), 0, 1);
                    this.getParentModel().renderToBuffer(pose, buf.getBuffer(RenderType.eyes(TexturasExtras.galinhaCosmica())), 15728880, OverlayTexture.NO_OVERLAY, net.minecraft.util.FastColor.ARGB32.colorFromFloat(1.0F, k, k, k));
                }
            });
        }

        @Override
        public ResourceLocation getTextureLocation(GalinhaCosmica e) {
            return TexturasExtras.galinhaCosmica();
        }

        @Override
        protected void scale(GalinhaCosmica e, PoseStack pose, float pt) {
            pose.scale(GalinhaCosmica.ESCALA, GalinhaCosmica.ESCALA, GalinhaCosmica.ESCALA);
        }

        @Override
        protected float getBob(GalinhaCosmica e, float pt) {
            float f = Mth.lerp(pt, e.asaO, e.asa), f1 = Mth.lerp(pt, e.velAsaO, e.velAsa);
            return (Mth.sin(f) + 1.0F) * f1;
        }

        @Override
        protected int getBlockLightLevel(GalinhaCosmica e, BlockPos pos) {
            return Math.max(12, super.getBlockLightLevel(e, pos));
        }
    }

    public static class Corrompida extends MobRenderer<GalinhaCorrompida, ChickenModel<GalinhaCorrompida>> {
        public Corrompida(EntityRendererProvider.Context contexto) {
            super(contexto, new ChickenModel<>(contexto.bakeLayer(ModelLayers.CHICKEN)), 0.4F);
            this.addLayer(new Olhos(this));
        }

        @Override
        public ResourceLocation getTextureLocation(GalinhaCorrompida e) {
            return TexturasExtras.galinhaCorrompida();
        }

        @Override
        protected void scale(GalinhaCorrompida e, PoseStack pose, float pt) {
            pose.scale(1.25F, 1.25F, 1.25F);
        }

        @Override
        protected float getBob(GalinhaCorrompida e, float pt) {
            float f = Mth.lerp(pt, e.asaO, e.asa), f1 = Mth.lerp(pt, e.velAsaO, e.velAsa);
            return (Mth.sin(f) + 1.0F) * f1;
        }
    }

    static class Olhos extends RenderLayer<GalinhaCorrompida, ChickenModel<GalinhaCorrompida>> {
        Olhos(RenderLayerParent<GalinhaCorrompida, ChickenModel<GalinhaCorrompida>> pai) {
            super(pai);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buf, int luz, GalinhaCorrompida e, float passo, float quanto, float pt,
                           float idade, float yaw, float pitch) {
            ResourceLocation olhos = TexturasExtras.corrompidaOlhos();
            if (olhos == null) return;
            this.getParentModel().renderToBuffer(pose, buf.getBuffer(RenderType.eyes(olhos)), 15728880, OverlayTexture.NO_OVERLAY, net.minecraft.util.FastColor.ARGB32.colorFromFloat(1, 1, 1, 1));
        }
    }
}
