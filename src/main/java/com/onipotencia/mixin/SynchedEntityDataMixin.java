package com.onipotencia.mixin;

import com.onipotencia.Blindagem;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Escrita direta em DATA_HEALTH_ID (sem passar pelo setHealth): o imortal continua com a vida cheia. */
@Mixin(SynchedEntityData.class)
public abstract class SynchedEntityDataMixin {
    @SuppressWarnings("unchecked")
    @Inject(method = "set(Lnet/minecraft/network/syncher/EntityDataAccessor;Ljava/lang/Object;Z)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$escrever(EntityDataAccessor<?> chave, Object valor, boolean forcar, CallbackInfo ci) {
        Float certo = Blindagem.dadoDeVida((SynchedEntityData) (Object) this, chave, valor);
        if (certo != null) {
            ci.cancel();
            ((SynchedEntityData) (Object) this).set((EntityDataAccessor<Float>) chave, certo, forcar);
        }
    }
}
