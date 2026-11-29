package com.onipotencia.mixin;

import com.onipotencia.Blindagem;
import com.onipotencia.Atravessar;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Imortal não é removido do mundo: remove(), setRemoved() e discard() viram nada. */
@Mixin(Entity.class)
public abstract class EntityMixin {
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
        if (Atravessar.mover(this, tipo, movimento)) ci.cancel();
    }

    @Inject(method = "discard()V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$descartar(CallbackInfo ci) {
        if (Blindagem.bloquearRemocao(this, Entity.RemovalReason.DISCARDED)) ci.cancel();
    }
}
