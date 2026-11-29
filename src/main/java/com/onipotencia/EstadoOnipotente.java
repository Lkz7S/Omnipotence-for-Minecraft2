package com.onipotencia;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Estado salvo em cada jogador. Sobrevive à morte e ao sair do mundo.
 */
public record EstadoOnipotente(boolean onipotente, boolean voo, boolean invencivel) {
    public static final EstadoOnipotente MORTAL = new EstadoOnipotente(false, false, false);

    public static final Codec<EstadoOnipotente> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("onipotente", false).forGetter(EstadoOnipotente::onipotente),
            Codec.BOOL.optionalFieldOf("voo", false).forGetter(EstadoOnipotente::voo),
            Codec.BOOL.optionalFieldOf("invencivel", false).forGetter(EstadoOnipotente::invencivel)
    ).apply(i, EstadoOnipotente::new));

    public EstadoOnipotente comOnipotente(boolean v) { return new EstadoOnipotente(v, voo, invencivel); }
    public EstadoOnipotente comVoo(boolean v) { return new EstadoOnipotente(onipotente, v, invencivel); }
    public EstadoOnipotente comInvencivel(boolean v) { return new EstadoOnipotente(onipotente, voo, v); }
}
