package com.onipotencia.mixin.cliente;

import com.onipotencia.Atravessar;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Atravessando paredes, o jogo não te empurra para fora do bloco (era o "puxão para trás"). */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @Inject(method = "moveTowardsClosestSpace(DD)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$naoEmpurrar(double x, double z, CallbackInfo ci) {
        if (Atravessar.ativo(this)) ci.cancel();
    }

    /** Vida inclassificável (não é número): o servidor manda NaN; não pisca o vermelho de dano a cada tick. */
    @Inject(method = "hurtTo(F)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$vidaInclassificavel(float vida, CallbackInfo ci) {
        if (com.onipotencia.Transcendencia.tem(this, com.onipotencia.Transcendencia.INCLASSIFICAVEL)) ci.cancel();
    }
}
