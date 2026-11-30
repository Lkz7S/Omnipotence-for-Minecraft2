package com.onipotencia.mixin.cliente;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.onipotencia.client.Cameras;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 0ª dimensão: o mundo não é desenhado (não há espaço; a tela fica preta com um pixel, desenhado por Cameras).
 * 1ª e 2ª: projeção sem perspectiva (ortográfica), de lado ou de cima.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$ponto(CallbackInfo ci) {
        if (Cameras.ponto()) ci.cancel();
    }

    @ModifyReturnValue(method = "getProjectionMatrix(D)Lorg/joml/Matrix4f;", at = @At("RETURN"), require = 0)
    private Matrix4f onipotencia$ortografica(Matrix4f m) {
        return Cameras.projecao(m);
    }
}
