package com.onipotencia.client;

import com.onipotencia.entity.SteveCosmico;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** O corpo do Steve Cósmico: passos de gigante e as poses dos poderes (soco, investida, conjurar, feixes). */
public class ModeloSteveCosmico extends PlayerModel<SteveCosmico> {
    public ModeloSteveCosmico(ModelPart raiz) {
        super(raiz, false);
    }

    @Override
    public void setupAnim(SteveCosmico e, float passo, float quanto, float idade, float yaw, float pitch) {
        super.setupAnim(e, passo * 0.12F, quanto, idade, yaw, pitch);
        float pt = idade - e.tickCount;
        int a = e.acao();
        float f = e.faseDaAcao(pt);
        switch (a) {
            case SteveCosmico.SOCO -> {
                float s = f < 0.5F ? f * 2 : 1 - (f - 0.5F) * 2;
                this.rightArm.xRot = -0.3F - 1.9F * s;
                this.rightArm.yRot = -0.2F * s;
                this.body.yRot = -0.35F * s;
            }
            case SteveCosmico.INVESTIDA -> {
                this.body.xRot = 0.5F;
                this.head.xRot -= 0.4F;
                this.rightArm.xRot = 1.0F;
                this.leftArm.xRot = 1.0F;
                this.rightArm.zRot = 0.25F;
                this.leftArm.zRot = -0.25F;
                float c = Mth.cos(idade * 0.9F);
                this.rightLeg.xRot = c * 1.1F;
                this.leftLeg.xRot = -c * 1.1F;
                this.rightLeg.z = 2.0F;
                this.leftLeg.z = 2.0F;
            }
            case SteveCosmico.FEIXES -> {
                float sobe = Mth.clamp(f * 5, 0, 1);
                this.rightArm.xRot = Mth.lerp(sobe, 0.0F, -1.57F) + this.head.xRot;
                this.leftArm.xRot = Mth.lerp(sobe, 0.0F, -1.57F) + this.head.xRot;
                this.rightArm.yRot = -0.1F;
                this.leftArm.yRot = 0.1F;
            }
            case SteveCosmico.RAIOS, SteveCosmico.EXPLOSOES, SteveCosmico.BURACO, SteveCosmico.INVOCAR -> {
                float sobe = Mth.clamp(f * 4, 0, 1);
                float treme = Mth.sin(idade * 0.9F) * 0.04F;
                this.rightArm.xRot = Mth.lerp(sobe, 0.0F, -2.8F) + treme;
                this.leftArm.xRot = Mth.lerp(sobe, 0.0F, -2.8F) - treme;
                this.rightArm.zRot = 0.3F * sobe;
                this.leftArm.zRot = -0.3F * sobe;
            }
            default -> {
            }
        }
        // a camada de fora vai em 3D (voxels): as caixas planas dela ficam escondidas
        this.hat.visible = false;
        this.jacket.visible = false;
        this.leftSleeve.visible = false;
        this.rightSleeve.visible = false;
        this.leftPants.visible = false;
        this.rightPants.visible = false;
    }
}
