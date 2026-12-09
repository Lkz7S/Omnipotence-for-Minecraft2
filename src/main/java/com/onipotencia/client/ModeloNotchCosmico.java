package com.onipotencia.client;

import com.onipotencia.entity.NotchCosmico;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** O corpo do Notch Cósmico: flutuando, e as poses rápidas dos poderes (golpe, apontar, as mãos no código). */
public class ModeloNotchCosmico extends PlayerModel<NotchCosmico> {
    public ModeloNotchCosmico(ModelPart raiz) {
        super(raiz, false);
    }

    @Override
    public void setupAnim(NotchCosmico e, float passo, float quanto, float idade, float yaw, float pitch) {
        super.setupAnim(e, passo, quanto, idade, yaw, pitch);
        float pt = idade - e.tickCount;
        float lento = Mth.sin(idade * 0.07F);
        // flutuando: as pernas pendem, balançando
        this.rightLeg.xRot = 0.12F + lento * 0.08F;
        this.leftLeg.xRot = 0.06F - lento * 0.08F;
        this.rightLeg.zRot = 0.05F;
        this.leftLeg.zRot = -0.05F;
        this.rightLeg.yRot = 0.0F;
        this.leftLeg.yRot = 0.0F;

        int a = e.acao();
        float f = e.faseDaAcao(pt);
        switch (a) {
            case NotchCosmico.GOLPE -> {
                // o golpe: rápido, de cima para baixo
                float s = f < 0.35F ? f / 0.35F : 1 - (f - 0.35F) / 0.65F;
                this.rightArm.xRot = -0.4F - 2.2F * s;
                this.rightArm.yRot = -0.25F * s;
                this.body.yRot = -0.3F * s;
                this.leftArm.xRot = 0.3F;
            }
            case NotchCosmico.DELETAR, NotchCosmico.JAULA -> {
                // aponta para o alvo
                this.rightArm.xRot = -1.57F + this.head.xRot;
                this.rightArm.yRot = this.head.yRot - 0.1F;
                this.leftArm.xRot = -0.2F;
                this.leftArm.zRot = -0.25F;
            }
            case NotchCosmico.FEIXE -> {
                this.rightArm.xRot = -1.57F + this.head.xRot;
                this.leftArm.xRot = -1.57F + this.head.xRot;
                this.rightArm.yRot = -0.12F;
                this.leftArm.yRot = 0.12F;
            }
            case NotchCosmico.CHUVA, NotchCosmico.GLITCH, NotchCosmico.VOID -> {
                // as mãos no ar, digitando no vazio
                float tec = Mth.sin(idade * 2.2F) * 0.12F;
                this.rightArm.xRot = -1.1F + tec;
                this.leftArm.xRot = -1.1F - tec;
                this.rightArm.zRot = 0.35F;
                this.leftArm.zRot = -0.35F;
            }
            case NotchCosmico.TELEPORTE -> {
                this.rightArm.zRot = 1.2F;
                this.leftArm.zRot = -1.2F;
            }
            default -> {
                // braços um pouco abertos, os dedos mexendo como quem digita
                float tec = Mth.sin(idade * 0.9F) * 0.05F;
                this.rightArm.xRot = -0.35F + tec;
                this.leftArm.xRot = -0.35F - tec;
                this.rightArm.zRot = 0.3F + lento * 0.05F;
                this.leftArm.zRot = -0.3F - lento * 0.05F;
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
