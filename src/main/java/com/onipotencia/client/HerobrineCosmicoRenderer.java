package com.onipotencia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.onipotencia.Onipotencia;
import com.onipotencia.entity.HerobrineCosmico;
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
 * O Herobrine Cósmico: a skin de galáxia em alta (512x512, tirada da imagem), o dobro do tamanho de um jogador, sempre
 * aceso; por cima, a skin inteira em 3D (cada pixel um cubinho; estrelas e galáxia saltam mais) e o brilho delas.
 */
public class HerobrineCosmicoRenderer extends HumanoidMobRenderer<HerobrineCosmico, ModeloCosmico> {
    static final ResourceLocation SKIN = ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "textures/entity/herobrine_cosmico.png");
    static final ResourceLocation RELEVO = ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "textures/entity/herobrine_cosmico_relevo.png");

    public HerobrineCosmicoRenderer(EntityRendererProvider.Context contexto) {
        super(contexto, new ModeloCosmico(contexto.bakeLayer(ModelLayers.PLAYER)), 0.9F);
        this.addLayer(new Camada3D(this));
    }

    @Override
    public ResourceLocation getTextureLocation(HerobrineCosmico e) {
        return SKIN;
    }

    @Override
    protected void scale(HerobrineCosmico e, PoseStack pose, float pt) {
        float s = HerobrineCosmico.ESCALA;
        pose.scale(s, s, s);
    }

    @Override
    protected int getBlockLightLevel(HerobrineCosmico e, BlockPos pos) {
        return 15;
    }

    /** A skin em 3D e o brilho das partes claras. */
    static class Camada3D extends RenderLayer<HerobrineCosmico, ModeloCosmico> {
        Camada3D(RenderLayerParent<HerobrineCosmico, ModeloCosmico> pai) {
            super(pai);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buf, int luz, HerobrineCosmico e, float passo, float quanto, float pt,
                           float idade, float yaw, float pitch) {
            if (e.isInvisible()) return;
            Voxels3D v = Voxels3D.obter(RELEVO);
            if (v == null) return;
            ModeloCosmico m = this.getParentModel();
            ModelPart[] pecas = {m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg};
            v.desenhar(pose, buf.getBuffer(RenderType.entityCutoutNoCull(SKIN)), pecas, 15728880, 1.0F, 0);
            float k = 0.45F + 0.2F * Mth.sin(idade * 0.12F) + 0.1F * (e.faseVista() - 1);
            if (e.acao() != HerobrineCosmico.NADA) k += 0.25F;
            k = Mth.clamp(k, 0.0F, 1.0F);
            v.desenhar(pose, buf.getBuffer(RenderType.eyes(SKIN)), pecas, 15728880, k, 110.0F);
        }
    }
}
