package com.onipotencia.mixin;

import com.onipotencia.Atravessar;
import com.onipotencia.Axiomas;
import com.onipotencia.Blindagem;
import com.onipotencia.Coordenadas;
import com.onipotencia.Hiperespaco;
import com.onipotencia.Leis;
import com.onipotencia.Multidimensional;
import com.onipotencia.Mundos;
import com.onipotencia.Planos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Imortal não é removido do mundo: remove(), setRemoved() e discard() viram nada.
 * O Fim (Azathoth): um campo com a marca na alma (quem foi marcado deixou de existir; ver com.onipotencia.Fim).
 *
 * Dimensões de cima: cada entidade ganha um campo com as coordenadas além da 3ª. Quem está noutra fatia (4D/5D)
 * não empurra nem é empurrado, aparece transparente (fatia vizinha) ou some (fatia longe) para quem olha.
 * Leis do mundo: a gravidade (Entity#getGravity) e a lava que não queima (Entity#lavaHurt).
 */
@Mixin(Entity.class)
public abstract class EntityMixin implements Multidimensional, com.onipotencia.Marcado {
    @Unique
    private Coordenadas onipotencia$coord;
    @Unique
    private long onipotencia$obs;
    /** A marca do Fim (Azathoth): esta entidade deixou de existir. */
    @Unique
    private boolean onipotencia$fim;

    @Override
    public boolean onipotencia$fim() {
        return onipotencia$fim;
    }

    @Override
    public void onipotencia$marcarFim() {
        onipotencia$fim = true;
    }

    @Override
    public Coordenadas onipotencia$coordenadas() {
        return onipotencia$coord;
    }

    @Override
    public void onipotencia$definirCoordenadas(Coordenadas c) {
        onipotencia$coord = c;
    }

    @Override
    public long onipotencia$observacao() {
        return onipotencia$obs;
    }

    @Override
    public void onipotencia$definirObservacao(long v) {
        onipotencia$obs = v;
    }

    @Inject(method = "remove(Lnet/minecraft/world/entity/Entity$RemovalReason;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$remover(Entity.RemovalReason motivo, CallbackInfo ci) {
        if (Blindagem.bloquearRemocao(this, motivo)) ci.cancel();
    }

    @Inject(method = "setRemoved(Lnet/minecraft/world/entity/Entity$RemovalReason;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$marcarRemovido(Entity.RemovalReason motivo, CallbackInfo ci) {
        if (Blindagem.bloquearRemocao(this, motivo)) ci.cancel();
    }

    /** Atravessar paredes: o mod faz o movimento sem colisão (só o chão segura). */
    @Inject(method = "move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$mover(MoverType tipo, Vec3 movimento, CallbackInfo ci) {
        Entity eu = (Entity) (Object) this;
        if (Mundos.ehBaixo(eu.level())) {
            // num ponto nada se move; numa linha só existe x
            Vec3 certo = Planos.movimento(eu, movimento);
            if (certo != movimento) {
                ci.cancel();
                if (certo.lengthSqr() > 0) eu.move(tipo, certo);
                return;
            }
        }
        if (Atravessar.mover(this, tipo, movimento)) ci.cancel();
    }

    @Inject(method = "discard()V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$descartar(CallbackInfo ci) {
        if (Blindagem.bloquearRemocao(this, Entity.RemovalReason.DISCARDED)) ci.cancel();
    }

    // ---------------- Leis do mundo ----------------

    @Inject(method = "getGravity()D", at = @At("RETURN"), cancellable = true, require = 0)
    private void onipotencia$gravidade(CallbackInfoReturnable<Double> cir) {
        boolean leis = Leis.gravidade != 1.0F || Leis.modo != Leis.GRAV_NORMAL;
        boolean axioma = Axiomas.sentido != Axiomas.BAIXO
                && (Mundos.ehDez(((Entity) (Object) this).level()) || (onipotencia$coord != null && onipotencia$coord.dez));
        if (!leis && !axioma) return;
        double g = cir.getReturnValue();
        if (leis) g = Leis.gravidade((Entity) (Object) this, g);
        if (axioma) g = Axiomas.gravidade((Entity) (Object) this, g);
        cir.setReturnValue(g);
    }

    /**
     * No fim do tick de cada entidade:
     * 10ª dimensão: a gravidade em 10 sentidos e o tempo não linear;
     * 0ª, 1ª e 2ª: x, y e z travados no que a dimensão permite (um ponto fica em (0,8,0); a linha só tem x; o plano não tem altura).
     */
    @Inject(method = "tick()V", at = @At("TAIL"), require = 0)
    private void onipotencia$aposTick(CallbackInfo ci) {
        Entity eu = (Entity) (Object) this;
        if (Mundos.ehDez(eu.level()) || (onipotencia$coord != null && onipotencia$coord.dez)) Axiomas.aposTick(eu);
        else if (Mundos.ehBaixo(eu.level())) Planos.travar(eu);
    }

    /** O olhar: um ponto não olha para lugar nenhum; a linha só olha para frente ou para trás; o plano não olha para cima. */
    @Inject(method = "turn(DD)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$virar(double giroY, double giroX, CallbackInfo ci) {
        Entity eu = (Entity) (Object) this;
        if (Mundos.ehBaixo(eu.level()) && Planos.virar(eu, giroY, giroX)) ci.cancel();
    }

    @Inject(method = "turn(DD)V", at = @At("TAIL"), require = 0)
    private void onipotencia$virou(double giroY, double giroX, CallbackInfo ci) {
        Entity eu = (Entity) (Object) this;
        if (Mundos.ehPlano(eu.level())) Planos.aposVirar(eu);
    }

    @Inject(method = "lavaHurt()V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$lava(CallbackInfo ci) {
        if (Leis.regras != 0 && Leis.lavaInofensiva((Entity) (Object) this)) ci.cancel();
    }

    // ---------------- 4ª e 5ª dimensões ----------------

    @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$empurrar(Entity outra, CallbackInfo ci) {
        if (Mundos.ehPonto(((Entity) (Object) this).level())) {
            ci.cancel(); // um ponto não tem corpo
            return;
        }
        if (!Hiperespaco.ATIVO) return;
        if (!Coordenadas.mesmaFatia(onipotencia$coord, Hiperespaco.de(outra))) ci.cancel();
    }

    @Inject(method = "isInvisible()Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$invisivel(CallbackInfoReturnable<Boolean> cir) {
        if (!Hiperespaco.ATIVO) return;
        Entity eu = (Entity) (Object) this;
        if (eu.level() != null && eu.level().isClientSide() && Hiperespaco.cliente.fantasma(eu)) cir.setReturnValue(true);
    }

    @Inject(method = "isInvisibleTo(Lnet/minecraft/world/entity/player/Player;)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$invisivelPara(Player quem, CallbackInfoReturnable<Boolean> cir) {
        if (!Hiperespaco.ATIVO) return;
        Entity eu = (Entity) (Object) this;
        if (eu.level() == null || !eu.level().isClientSide()) return;
        if (Hiperespaco.cliente.fantasma(eu)) cir.setReturnValue(Hiperespaco.cliente.escondida(eu));
    }
}
