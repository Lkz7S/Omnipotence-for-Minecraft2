package com.onipotencia.mixin;

import com.onipotencia.ServidorTranscendido;
import net.minecraft.server.players.StoredUserEntry;
import net.minecraft.server.players.StoredUserList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Transcender o servidor: o ban e o ban-ip não entram na lista; o deop e a saída da whitelist não te tiram. */
@Mixin(StoredUserList.class)
public abstract class StoredUserListMixin {
    @Inject(method = "add(Lnet/minecraft/server/players/StoredUserEntry;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$adicionar(StoredUserEntry<?> entrada, CallbackInfo ci) {
        Object usuario = entrada == null ? null : ((StoredUserEntryAcesso) entrada).onipotencia$usuario();
        if (ServidorTranscendido.barrarNaLista(this, usuario)) ci.cancel();
    }

    @Inject(method = "remove(Ljava/lang/Object;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$tirar(Object usuario, CallbackInfo ci) {
        if (ServidorTranscendido.barrarSaida(this, usuario)) ci.cancel();
    }

    @Inject(method = "remove(Lnet/minecraft/server/players/StoredUserEntry;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$tirarEntrada(StoredUserEntry<?> entrada, CallbackInfo ci) {
        Object usuario = entrada == null ? null : ((StoredUserEntryAcesso) entrada).onipotencia$usuario();
        if (ServidorTranscendido.barrarSaida(this, usuario)) ci.cancel();
    }
}
