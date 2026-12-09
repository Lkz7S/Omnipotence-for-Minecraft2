package com.onipotencia.mixin;

import com.onipotencia.Blindagem;
import com.onipotencia.Fim;
import com.onipotencia.Transcendencia;
import com.onipotencia.Transcendivel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Vida do imortal: setHealth() nunca abaixa; die() não acontece; remove() não acontece.
 *
 * Transcendência: cada criatura ganha um campo "leis". Só quando ele não é zero o jogo muda para ela:
 * getHealth() responde o ESTADO (INDESTRUTÍVEL = sempre cheia, INCLASSIFICÁVEL = NaN, não é número),
 * isAlive()/isDeadOrDying() dizem que ela vive mesmo com 0 corações, hurt() é ignorado/devolvido,
 * tickEffects() não passa (fora do tempo), isPushable()/isPickable() somem (intangível).
 *
 * O Fim (Azathoth) vem antes de tudo: quem tem a marca responde vida 0, não vivo e morrendo, e nenhuma lei segura.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin implements Transcendivel {
    @Unique
    private int onipotencia$leis;

    @Override
    public int onipotencia$leis() {
        return onipotencia$leis;
    }

    @Override
    public void onipotencia$definirLeis(int leis) {
        onipotencia$leis = leis;
    }

    @ModifyVariable(method = "setHealth(F)V", at = @At("HEAD"), argsOnly = true, require = 0)
    private float onipotencia$vida(float vida) {
        return Blindagem.vida(this, vida);
    }

    @Inject(method = "die(Lnet/minecraft/world/damagesource/DamageSource;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$morrer(DamageSource fonte, CallbackInfo ci) {
        if (Blindagem.bloquearMorte(this)) ci.cancel();
        else if (onipotencia$leis != 0 && Transcendencia.bloquearMorte((LivingEntity) (Object) this)) ci.cancel();
    }

    /** Vida escrita direto nos dados (sem setHealth): se foi uma linha que o Yog-Sothoth apagou, volta na hora. */
    @Inject(method = "onSyncedDataUpdated(Lnet/minecraft/network/syncher/EntityDataAccessor;)V", at = @At("HEAD"), require = 0)
    private void onipotencia$dadoMudou(net.minecraft.network.syncher.EntityDataAccessor<?> chave, CallbackInfo ci) {
        com.onipotencia.MorteContinua.dadoMudou((LivingEntity) (Object) this, chave);
    }

    @Inject(method = "remove(Lnet/minecraft/world/entity/Entity$RemovalReason;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$remover(Entity.RemovalReason motivo, CallbackInfo ci) {
        if (Blindagem.bloquearRemocao(this, motivo)) ci.cancel();
    }

    // ---------------- Transcendência ----------------

    @Inject(method = "getHealth()F", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$vidaPorEstado(CallbackInfoReturnable<Float> cir) {
        if (Fim.marcado(this)) {
            cir.setReturnValue(0.0F); // deixou de existir: não há vida
            return;
        }
        int l = onipotencia$leis;
        if (l == 0) return;
        Float v = Transcendencia.vidaPorEstado((LivingEntity) (Object) this, l);
        if (v != null) cir.setReturnValue(v);
    }

    @Inject(method = "isAlive()Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$vivo(CallbackInfoReturnable<Boolean> cir) {
        if (Fim.marcado(this)) {
            cir.setReturnValue(false);
            return;
        }
        if (onipotencia$leis != 0 && Transcendencia.naoMorre(onipotencia$leis)) cir.setReturnValue(!((Entity) (Object) this).isRemoved());
    }

    @Inject(method = "isDeadOrDying()Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$morrendo(CallbackInfoReturnable<Boolean> cir) {
        if (Fim.marcado(this)) {
            cir.setReturnValue(true);
            return;
        }
        if (onipotencia$leis != 0 && Transcendencia.naoMorre(onipotencia$leis)) cir.setReturnValue(false);
    }

    @Inject(method = "hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$ferir(DamageSource fonte, float dano, CallbackInfoReturnable<Boolean> cir) {
        int l = onipotencia$leis;
        if (l != 0 && !Fim.marcado(this) && Transcendencia.bloquearDano((LivingEntity) (Object) this, l, fonte, dano)) cir.setReturnValue(false);
    }

    @Inject(method = "tickEffects()V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$efeitos(CallbackInfo ci) {
        if ((onipotencia$leis & Transcendencia.TEMPO) != 0 && !Fim.marcado(this)) ci.cancel();
    }

    @Inject(method = "isPushable()Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$empurravel(CallbackInfoReturnable<Boolean> cir) {
        if ((onipotencia$leis & (Transcendencia.COLISAO | Transcendencia.EVENTOS)) != 0) cir.setReturnValue(false);
    }

    @Inject(method = "isPickable()Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$tocavel(CallbackInfoReturnable<Boolean> cir) {
        if ((onipotencia$leis & Transcendencia.COLISAO) != 0) cir.setReturnValue(false);
        else if (com.onipotencia.Mundos.ehPonto(((Entity) (Object) this).level())) cir.setReturnValue(false); // um ponto não se acerta
        else if (com.onipotencia.Hiperespaco.ATIVO && ((Entity) (Object) this).level() != null
                && ((Entity) (Object) this).level().isClientSide() && com.onipotencia.Hiperespaco.cliente.naoTocavel((Entity) (Object) this)) {
            cir.setReturnValue(false); // noutra fatia: a mira passa direto
        }
    }
}
