package com.onipotencia.mixin;

import com.onipotencia.Blindagem;
import net.minecraft.world.entity.Entity;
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

    @Inject(method = "discard()V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$descartar(CallbackInfo ci) {
        if (Blindagem.bloquearRemocao(this, Entity.RemovalReason.DISCARDED)) ci.cancel();
    }
}
