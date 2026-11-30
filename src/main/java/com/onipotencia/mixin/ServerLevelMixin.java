package com.onipotencia.mixin;

import com.onipotencia.Camadas;
import com.onipotencia.Versoes;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProgressListener;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A 6ª dimensão grava a história: cada bloco que muda (o que era, o que virou, quando).
 * A 11ª duplica o mundo: logo depois que uma dimensão termina de salvar, os arquivos dela são copiados para a versão nova.
 */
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

    @Inject(method = "save(Lnet/minecraft/util/ProgressListener;ZZ)V", at = @At("RETURN"), require = 0)
    private void onipotencia$duplicar(ProgressListener progresso, boolean descarregar, boolean pular, CallbackInfo ci) {
        Versoes.aposSalvar((ServerLevel) (Object) this);
    }
}
