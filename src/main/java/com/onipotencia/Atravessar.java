package com.onipotencia;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Atravessar paredes de verdade (noclip), feito por dentro do movimento do jogo (mixin em Entity.move):
 * - andando: você passa por paredes, mas o chão continua te segurando;
 * - agachado olhando para baixo: você afunda pelo chão;
 * - pulando dentro de um bloco: você sobe por ele;
 * - voando: atravessa tudo, para qualquer lado.
 * O jogo não te empurra mais para fora dos blocos (era isso que puxava para trás).
 */
public final class Atravessar {
    private Atravessar() {}

    /** Do lado do cliente: o servidor disse que o seu jogador atravessa paredes. */
    public static volatile boolean cliente = false;

    public static boolean ativo(Object o) {
        if (!(o instanceof Player p)) return false;
        try {
            if (p.level() == null) return false;
            if (Transcendencia.tem(p, Transcendencia.COLISAO)) return !p.level().isClientSide() || p.isLocalPlayer(); // intangível
            if (p.level().isClientSide()) return cliente && p.isLocalPlayer();
            if (!p.hasData(ModAttachments.ESTADO.get())) return false;
            EstadoOnipotente e = ModAttachments.get(p);
            return e.onipotente() && e.atravessar();
        } catch (Throwable t) {
            return false;
        }
    }

    /** Começo de Entity.move: true = o mod já moveu (o movimento normal, com colisão, não acontece). */
    public static boolean mover(Object o, MoverType tipo, Vec3 mov) {
        if (tipo != MoverType.SELF && tipo != MoverType.PLAYER) return false;
        if (!(o instanceof Player p) || !ativo(p)) return false;
        double y = mov.y;
        boolean voando = p.getAbilities().flying;
        boolean descer = p.isShiftKeyDown() && p.getXRot() > 45.0F;
        boolean chao = false;
        if (!voando && !descer && y <= 0) {
            // só o chão segura (blocos em que você já está dentro não contam)
            Vec3 c = Entity.collideBoundingBox(p, new Vec3(0, y, 0), p.getBoundingBox(), p.level(), List.of());
            if (c.y > y + 1.0E-7) {
                chao = true;
                y = c.y;
            }
        }
        p.noPhysics = true;
        p.setPos(p.getX() + mov.x, p.getY() + y, p.getZ() + mov.z);
        p.horizontalCollision = false;
        p.verticalCollision = chao;
        p.setOnGround(chao);
        if (chao) {
            Vec3 v = p.getDeltaMovement();
            if (v.y < 0) p.setDeltaMovement(v.x, 0, v.z);
            p.resetFallDistance();
        }
        return true;
    }
}
