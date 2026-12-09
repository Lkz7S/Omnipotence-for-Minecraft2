package com.onipotencia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.onipotencia.entity.WardenCosmico;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** O Warden Cósmico: o corpo do Warden em 48x (uns 140 blocos), com a pele de espaço e as partes acesas pulsando. */
public class WardenCosmicoRenderer extends MobRenderer<WardenCosmico, ModeloWardenCosmico> {
    public WardenCosmicoRenderer(EntityRendererProvider.Context contexto) {
        super(contexto, new ModeloWardenCosmico(contexto.bakeLayer(ModelLayers.WARDEN)), WardenCosmico.ESCALA * 0.35F);
        this.addLayer(new Aceso(this, 0));
        this.addLayer(new Aceso(this, 1));
        this.addLayer(new Aceso(this, 2));
    }

    @Override
    public ResourceLocation getTextureLocation(WardenCosmico e) {
        return TexturasWarden.base();
    }

    @Override
    protected void scale(WardenCosmico e, PoseStack pose, float pt) {
        float s = WardenCosmico.ESCALA;
        pose.scale(s, s, s);
    }

    @Override
    protected int getBlockLightLevel(WardenCosmico e, BlockPos pos) {
        return Math.max(11, super.getBlockLightLevel(e, pos));
    }

    @Override
    protected float getFlipDegrees(WardenCosmico e) {
        return 0.0F; // gigante não tomba de lado ao morrer
    }

    /** As partes acesas: 0 = veias (sempre), 1 = coração (bate), 2 = pintas (pulsam). */
    static class Aceso extends RenderLayer<WardenCosmico, ModeloWardenCosmico> {
        private final int qual;

        Aceso(RenderLayerParent<WardenCosmico, ModeloWardenCosmico> pai, int qual) {
            super(pai);
            this.qual = qual;
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buf, int luz, WardenCosmico e, float passo, float quanto, float pt,
                           float idade, float yaw, float pitch) {
            if (e.isInvisible()) return;
            float a;
            ResourceLocation tex;
            switch (qual) {
                case 0 -> {
                    tex = TexturasWarden.veias();
                    a = 0.75F + 0.25F * Mth.sin(idade * 0.05F);
                }
                case 1 -> {
                    tex = TexturasWarden.coracao();
                    int ritmo = e.faseVista() >= 3 ? 40 : 60;
                    float t = (idade % ritmo) / ritmo;
                    a = 0.35F + 0.65F * (float) Math.exp(-t * 9.0F) + (e.acao() == WardenCosmico.FOME ? 0.4F : 0);
                }
                default -> {
                    tex = TexturasWarden.pintas();
                    a = 0.4F + 0.6F * Math.max(0.0F, Mth.cos(idade * 0.045F));
                }
            }
            a = Mth.clamp(a, 0.0F, 1.0F);
            VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucentEmissive(tex));
            this.getParentModel().renderToBuffer(pose, vc, luz, LivingEntityRenderer.getOverlayCoords(e, 0.0F), net.minecraft.util.FastColor.ARGB32.colorFromFloat(a, 1.0F, 1.0F, 1.0F));
        }
    }
}
