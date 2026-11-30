package com.onipotencia.mixin;

import com.onipotencia.Transcendencia;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fora do tempo, a fome não passa (nem gasta, nem fere). */
@Mixin(FoodData.class)
public abstract class FoodDataMixin {
    @Inject(method = "tick(Lnet/minecraft/world/entity/player/Player;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$fome(Player jogador, CallbackInfo ci) {
        if (Transcendencia.tem(jogador, Transcendencia.TEMPO)) ci.cancel();
    }
}
