package com.onipotencia.mixin;

import com.onipotencia.Blindagem;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vida do imortal: setHealth() nunca abaixa; die() não acontece; remove() não acontece. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @ModifyVariable(method = "setHealth(F)V", at = @At("HEAD"), argsOnly = true, require = 0)
    private float onipotencia$vida(float vida) {
        return Blindagem.vida(this, vida);
    }

    @Inject(method = "die(Lnet/minecraft/world/damagesource/DamageSource;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$morrer(DamageSource fonte, CallbackInfo ci) {
        if (Blindagem.bloquearMorte(this)) ci.cancel();
    }

    @Inject(method = "remove(Lnet/minecraft/world/entity/Entity$RemovalReason;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$remover(Entity.RemovalReason motivo, CallbackInfo ci) {
        if (Blindagem.bloquearRemocao(this, motivo)) ci.cancel();
    }
}
