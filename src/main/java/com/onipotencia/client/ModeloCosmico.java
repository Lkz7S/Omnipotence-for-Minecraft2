package com.onipotencia.client;

import com.onipotencia.entity.HerobrineCosmico;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** O corpo do Herobrine Cósmico: o corpo de jogador, flutuando (pernas soltas) e com os braços que conjuram. */
public class ModeloCosmico extends PlayerModel<HerobrineCosmico> {
    public ModeloCosmico(ModelPart raiz) {
        super(raiz, false);
    }

    @Override
    public void setupAnim(HerobrineCosmico e, float passo, float quanto, float idade, float yaw, float pitch) {
        super.setupAnim(e, passo, quanto, idade, yaw, pitch);
        float pt = idade - e.tickCount;
        float lento = Mth.sin(idade * 0.05F);
        // flutuando: as pernas pendem, balançando devagar
        this.rightLeg.xRot = 0.15F + lento * 0.1F;
        this.leftLeg.xRot = 0.1F - lento * 0.1F;
        this.rightLeg.zRot = 0.06F;
        this.leftLeg.zRot = -0.06F;
        this.rightLeg.yRot = 0.0F;
        this.leftLeg.yRot = 0.0F;

        int a = e.acao();
        float f = e.faseDaAcao(pt);
        if (a == HerobrineCosmico.NADA) {
            // braços abertos, como quem segura o espaço
            this.rightArm.xRot = -0.15F + Mth.sin(idade * 0.06F) * 0.08F;
            this.leftArm.xRot = -0.15F - Mth.sin(idade * 0.06F) * 0.08F;
            this.rightArm.zRot = 0.45F + lento * 0.08F;
            this.leftArm.zRot = -0.45F - lento * 0.08F;
        } else if (a == HerobrineCosmico.GOLPE || a == HerobrineCosmico.MINHOCA) {
            // o soco: o braço direito sobe e desce
            float s = f < 0.5F ? f * 2 : 1 - (f - 0.5F) * 2;
            this.rightArm.xRot = -0.3F - 2.4F * s;
            this.rightArm.zRot = 0.1F;
            this.leftArm.xRot = -0.4F;
            this.leftArm.zRot = -0.5F;
        } else if (a == HerobrineCosmico.QUASAR) {
            // os dois braços para a frente: o feixe sai das mãos
            float sobe = Mth.clamp(f * 5, 0, 1);
            this.rightArm.xRot = Mth.lerp(sobe, -0.15F, -1.57F) + this.head.xRot;
            this.leftArm.xRot = Mth.lerp(sobe, -0.15F, -1.57F) + this.head.xRot;
            this.rightArm.yRot = -0.15F;
            this.leftArm.yRot = 0.15F;
            this.rightArm.zRot = 0.0F;
            this.leftArm.zRot = 0.0F;
        } else {
            // conjurando: os braços se erguem e tremem de energia
            float sobe = Mth.clamp(f * 4, 0, 1);
            float treme = Mth.sin(idade * 0.9F) * 0.04F;
            this.rightArm.xRot = Mth.lerp(sobe, -0.15F, -2.75F) + treme;
            this.leftArm.xRot = Mth.lerp(sobe, -0.15F, -2.75F) - treme;
            this.rightArm.zRot = Mth.lerp(sobe, 0.45F, 0.35F);
            this.leftArm.zRot = Mth.lerp(sobe, -0.45F, -0.35F);
            this.rightArm.yRot = 0.0F;
            this.leftArm.yRot = 0.0F;
        }
        // a camada de fora é desenhada em 3D (voxels, Camada3D): as caixas planas dela ficam escondidas
        this.hat.visible = false;
        this.jacket.visible = false;
        this.leftSleeve.visible = false;
        this.rightSleeve.visible = false;
        this.leftPants.visible = false;
        this.rightPants.visible = false;
    }
}
