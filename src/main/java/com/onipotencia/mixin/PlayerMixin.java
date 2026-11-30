package com.onipotencia.mixin;

import com.onipotencia.Blindagem;
import com.onipotencia.Transcendencia;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** O remove() do jogador também fecha o inventário: bloqueia antes disso. Intangível: a água não te empurra. */
@Mixin(Player.class)
public abstract class PlayerMixin {
    @Inject(method = "remove(Lnet/minecraft/world/entity/Entity$RemovalReason;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$remover(Entity.RemovalReason motivo, CallbackInfo ci) {
        if (Blindagem.bloquearRemocao(this, motivo)) ci.cancel();
    }

    @Inject(method = "isPushedByFluid()Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$agua(CallbackInfoReturnable<Boolean> cir) {
        if (Transcendencia.tem(this, Transcendencia.COLISAO)) cir.setReturnValue(false);
    }
}
