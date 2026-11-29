package com.onipotencia.client;

import com.onipotencia.entity.Corpo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/** O clone é desenhado com o corpo e a skin do dono (armadura e itens na mão também aparecem). */
public class CorpoRenderer extends HumanoidMobRenderer<Corpo, PlayerModel<Corpo>> {
    public CorpoRenderer(EntityRendererProvider.Context contexto) {
        super(contexto, new PlayerModel<>(contexto.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
        this.addLayer(new HumanoidArmorLayer<>(this,
                new HumanoidArmorModel<>(contexto.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidArmorModel<>(contexto.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                contexto.getModelManager()));
    }

    @Override
    public ResourceLocation getTextureLocation(Corpo corpo) {
        UUID dono = corpo.getDono();
        if (dono == null) return DefaultPlayerSkin.getDefaultTexture();
        ClientPacketListener conexao = Minecraft.getInstance().getConnection();
        if (conexao != null) {
            PlayerInfo info = conexao.getPlayerInfo(dono);
            if (info != null) return info.getSkin().texture();
        }
        return DefaultPlayerSkin.get(dono).texture();
    }
}
