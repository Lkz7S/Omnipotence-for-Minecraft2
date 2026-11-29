package com.onipotencia;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Estado salvo em cada jogador. Sobrevive à morte e ao sair do mundo.
 *
 * vidaExtra / vidaExtraMax: vida além do limite do Minecraft (1024), em pontos de vida. Pode ser infinita.
 * alcance: alcance para bater em criaturas, em blocos (0 = normal). Pode ser infinito.
 * atravessar: atravessa paredes andando contra elas.
 */
public record EstadoOnipotente(boolean onipotente, boolean voo, boolean invencivel,
                               double vidaExtra, double vidaExtraMax, double alcance, boolean atravessar) {
    public static final EstadoOnipotente MORTAL = new EstadoOnipotente(false, false, false, 0, 0, 0, false);

    public static final Codec<EstadoOnipotente> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("onipotente", false).forGetter(EstadoOnipotente::onipotente),
            Codec.BOOL.optionalFieldOf("voo", false).forGetter(EstadoOnipotente::voo),
            Codec.BOOL.optionalFieldOf("invencivel", false).forGetter(EstadoOnipotente::invencivel),
            Codec.DOUBLE.optionalFieldOf("vida_extra", 0.0).forGetter(EstadoOnipotente::vidaExtra),
            Codec.DOUBLE.optionalFieldOf("vida_extra_max", 0.0).forGetter(EstadoOnipotente::vidaExtraMax),
            Codec.DOUBLE.optionalFieldOf("alcance", 0.0).forGetter(EstadoOnipotente::alcance),
            Codec.BOOL.optionalFieldOf("atravessar", false).forGetter(EstadoOnipotente::atravessar)
    ).apply(i, EstadoOnipotente::new));

    public EstadoOnipotente comOnipotente(boolean v) { return new EstadoOnipotente(v, voo, invencivel, vidaExtra, vidaExtraMax, alcance, atravessar); }
    public EstadoOnipotente comVoo(boolean v) { return new EstadoOnipotente(onipotente, v, invencivel, vidaExtra, vidaExtraMax, alcance, atravessar); }
    public EstadoOnipotente comInvencivel(boolean v) { return new EstadoOnipotente(onipotente, voo, v, vidaExtra, vidaExtraMax, alcance, atravessar); }
    public EstadoOnipotente comVidaExtra(double atual) { return new EstadoOnipotente(onipotente, voo, invencivel, atual, vidaExtraMax, alcance, atravessar); }
    public EstadoOnipotente comVidaExtra(double atual, double max) { return new EstadoOnipotente(onipotente, voo, invencivel, atual, max, alcance, atravessar); }
    public EstadoOnipotente comAlcance(double v) { return new EstadoOnipotente(onipotente, voo, invencivel, vidaExtra, vidaExtraMax, v, atravessar); }
    public EstadoOnipotente comAtravessar(boolean v) { return new EstadoOnipotente(onipotente, voo, invencivel, vidaExtra, vidaExtraMax, alcance, v); }

    /** Nada consegue matar: imortal pedido, ou vida extra infinita. */
    public boolean intocavel() {
        return onipotente && (invencivel || Double.isInfinite(vidaExtra));
    }
}
