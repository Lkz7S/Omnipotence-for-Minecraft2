package com.onipotencia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.onipotencia.entity.AzathothCoracao;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;

/**
 * O coração de Azathoth não desenha nada sozinho: o corpo inteiro é desenhado por AzathothCliente.
 * (A caixa de colisão aparece no F3+B, como a de qualquer entidade.)
 */
public class CoracaoRenderer extends EntityRenderer<AzathothCoracao> {
    public CoracaoRenderer(EntityRendererProvider.Context contexto) {
        super(contexto);
    }

    @Override
    public ResourceLocation getTextureLocation(AzathothCoracao entidade) {
        return TextureAtlas.LOCATION_BLOCKS;
    }

    @Override
    public void render(AzathothCoracao e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int luz) {
        // nada
    }
}
