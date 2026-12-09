package com.onipotencia.client;

import com.onipotencia.entity.WardenCosmico;
import net.minecraft.client.animation.definitions.WardenAnimation;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/**
 * O corpo do Warden (as mesmas peças do jogo) com o nosso jeito de mexer: passos lentos de gigante, a respiração, os
 * tentáculos da cabeça ondulando, as animações do Warden (emergir, golpe, estrondo, rugido, farejar) e as poses dos
 * golpes novos (pisão, chuva de almas, fome do vazio com as costelas abertas, agarrar).
 */
public class ModeloWardenCosmico extends HierarchicalModel<WardenCosmico> {
    private final ModelPart raiz, corpo, cabeca, pernaD, pernaE, bracoD, bracoE, tentD, tentE, costelaD, costelaE;

    public ModeloWardenCosmico(ModelPart raiz) {
        this.raiz = raiz;
        ModelPart osso = raiz.getChild("bone");
        this.corpo = osso.getChild("body");
        this.cabeca = corpo.getChild("head");
        this.pernaD = osso.getChild("right_leg");
        this.pernaE = osso.getChild("left_leg");
        this.bracoD = corpo.getChild("right_arm");
        this.bracoE = corpo.getChild("left_arm");
        this.tentD = cabeca.getChild("right_tendril");
        this.tentE = cabeca.getChild("left_tendril");
        this.costelaD = corpo.getChild("right_ribcage");
        this.costelaE = corpo.getChild("left_ribcage");
    }

    @Override
    public ModelPart root() {
        return raiz;
    }

    @Override
    public void setupAnim(WardenCosmico e, float passo, float quanto, float idade, float yaw, float pitch) {
        raiz.getAllParts().forEach(ModelPart::resetPose);
        float pt = idade - e.tickCount;
        cabeca.xRot = pitch * Mth.DEG_TO_RAD;
        cabeca.yRot = yaw * Mth.DEG_TO_RAD;

        // passos de gigante: o ciclo é bem mais lento que o do Warden
        float k = Math.min(0.5F, 3.0F * quanto);
        float ciclo = passo * 0.16F;
        float c = Mth.cos(ciclo), s = Mth.sin(ciclo);
        float kk = Math.min(0.35F, k);
        cabeca.zRot += 0.25F * s * k;
        cabeca.xRot += 0.8F * Mth.cos(ciclo + Mth.HALF_PI) * kk;
        corpo.zRot = 0.08F * s * k;
        corpo.xRot = 0.6F * c * kk;
        pernaE.xRot = 0.9F * c * k;
        pernaD.xRot = -0.9F * c * k;
        bracoE.xRot = -0.7F * c * k;
        bracoD.xRot = -0.7F * s * k;

        // respiração e os tentáculos da cabeça
        float r = idade * 0.06F;
        cabeca.zRot += 0.05F * Mth.cos(r);
        cabeca.xRot += 0.05F * Mth.sin(r);
        corpo.zRot += 0.02F * Mth.sin(r);
        corpo.xRot += 0.02F * Mth.cos(r);
        float tent = Mth.sin(idade * 0.09F) * 0.35F + Mth.sin(idade * 0.23F) * 0.1F;
        tentE.xRot = tent;
        tentD.xRot = -tent;
        tentE.yRot = 0.15F * Mth.cos(idade * 0.07F);
        tentD.yRot = -0.15F * Mth.cos(idade * 0.07F);

        // as animações do próprio Warden
        this.animate(e.animEmergir, WardenAnimation.WARDEN_EMERGE, idade, 1.0F);
        this.animate(e.animAtaque, WardenAnimation.WARDEN_ATTACK, idade, 0.4F);
        this.animate(e.animSonico, WardenAnimation.WARDEN_SONIC_BOOM, idade, 1.0F);
        this.animate(e.animRugido, WardenAnimation.WARDEN_ROAR, idade, 1.0F);
        this.animate(e.animFarejar, WardenAnimation.WARDEN_SNIFF, idade, 1.0F);

        // as poses dos golpes novos
        int a = e.acao();
        float f = e.faseDaAcao(pt);
        switch (a) {
            case WardenCosmico.PISAO -> {
                float sobe = f < 0.55F ? Mth.sin(Math.min(1.0F, f / 0.55F) * Mth.HALF_PI) : Math.max(0, 1 - (f - 0.55F) / 0.08F);
                pernaD.xRot = -1.3F * sobe;
                corpo.xRot = 0.25F * sobe;
                bracoD.zRot = 0.5F * sobe;
                bracoE.zRot = -0.5F * sobe;
            }
            case WardenCosmico.ALMAS, WardenCosmico.BURACO -> {
                float sobe = Mth.clamp(f * 5, 0, 1) * Mth.clamp((1 - f) * 6, 0, 1);
                bracoD.xRot = -2.8F * sobe;
                bracoE.xRot = -2.8F * sobe;
                bracoD.zRot = 0.3F * sobe;
                bracoE.zRot = -0.3F * sobe;
                cabeca.xRot -= 0.6F * sobe;
                corpo.xRot -= 0.15F * sobe;
            }
            case WardenCosmico.FOME -> {
                float abre = Mth.clamp(f * 7, 0, 1) * Mth.clamp((1 - f) * 10, 0, 1);
                costelaD.yRot = -1.3F * abre;
                costelaE.yRot = 1.3F * abre;
                bracoD.zRot = 0.9F * abre;
                bracoE.zRot = -0.9F * abre;
                bracoD.xRot = -0.4F * abre;
                bracoE.xRot = -0.4F * abre;
                cabeca.xRot -= 0.7F * abre;
                corpo.xRot -= 0.2F * abre;
            }
            case WardenCosmico.AGARRAR -> {
                float t = f * WardenCosmico.DURACAO[WardenCosmico.AGARRAR];
                if (t < 22) {
                    float desce = Mth.sin(Math.min(1, t / 22.0F) * Mth.HALF_PI);
                    bracoD.xRot = -1.1F * desce;
                    corpo.xRot = 0.5F * desce;
                } else if (t < 52) {
                    float sobe = Math.min(1, (t - 22) / 8.0F);
                    bracoD.xRot = Mth.lerp(sobe, -1.1F, -2.2F) + Mth.sin(idade * 0.6F) * 0.03F;
                    corpo.xRot = Mth.lerp(sobe, 0.5F, -0.1F);
                    cabeca.xRot -= 0.3F * sobe;
                } else {
                    float joga = Math.min(1, (t - 52) / 5.0F);
                    bracoD.xRot = Mth.lerp(joga, -2.2F, -0.6F);
                    corpo.xRot = 0.3F * joga;
                }
            }
            default -> {
            }
        }
    }
}
