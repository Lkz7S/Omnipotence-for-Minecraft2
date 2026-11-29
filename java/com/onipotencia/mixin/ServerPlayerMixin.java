package com.onipotencia.mixin;

import com.onipotencia.Blindagem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** O die() do jogador no servidor (tela de morte, itens no chão): não acontece com o imortal. */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
    @Inject(method = "die(Lnet/minecraft/world/damagesource/DamageSource;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$morrer(DamageSource fonte, CallbackInfo ci) {
        if (Blindagem.bloquearMorte(this)) ci.cancel();
    }
}
