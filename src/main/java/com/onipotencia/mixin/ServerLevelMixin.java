package com.onipotencia.mixin;

import com.onipotencia.Camadas;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A 6ª dimensão grava a história: cada bloco que muda (o que era, o que virou, quando). */
@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
    @Inject(method = "onBlockStateChange(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;)V",
            at = @At("HEAD"), require = 0)
    private void onipotencia$historia(BlockPos pos, BlockState velho, BlockState novo, CallbackInfo ci) {
        try {
            ServerLevel eu = (ServerLevel) (Object) this;
            Camadas c = Camadas.seCarregada(eu);
            if (c != null) c.registrar(pos, velho, novo, eu.getGameTime());
        } catch (Throwable ignored) {
            // nunca atrapalhar a troca de bloco
        }
    }
}
