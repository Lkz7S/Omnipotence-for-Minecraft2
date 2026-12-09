package com.onipotencia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.onipotencia.entity.ServoHumano;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/** O Herobrine normal (o Steve de olhos brancos acesos) e o Steve. */
public class ServoHumanoRenderer extends HumanoidMobRenderer<ServoHumano, PlayerModel<ServoHumano>> {
    public ServoHumanoRenderer(EntityRendererProvider.Context contexto) {
        super(contexto, new PlayerModel<>(contexto.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
        this.addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack pose, MultiBufferSource buf, int luz, ServoHumano e, float passo, float quanto, float pt,
                               float idade, float yaw, float pitch) {
                if (!e.herobrine()) return;
                ResourceLocation olhos = TexturasExtras.herobrineOlhos();
                if (olhos == null) return;
                this.getParentModel().renderToBuffer(pose, buf.getBuffer(RenderType.eyes(olhos)), 15728880, OverlayTexture.NO_OVERLAY, net.minecraft.util.FastColor.ARGB32.colorFromFloat(1, 1, 1, 1));
            }
        });
    }

    @Override
    public ResourceLocation getTextureLocation(ServoHumano e) {
        return e.herobrine() ? TexturasExtras.herobrine() : TexturasExtras.STEVE;
    }

    @Override
    protected void scale(ServoHumano e, PoseStack pose, float pt) {
        pose.scale(0.9375F, 0.9375F, 0.9375F);
    }
}
