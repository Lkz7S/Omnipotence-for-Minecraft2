package com.onipotencia.mixin.cliente;

import com.onipotencia.client.XRay;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Raio X: o terreno não é desenhado (só os minérios e a bedrock, que client/XRay desenha por conta própria). */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Inject(method = "renderSectionLayer", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$raioX(CallbackInfo ci) {
        if (XRay.ativo) {
            XRay.escondeu = true;
            ci.cancel();
        }
    }
}
