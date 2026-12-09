package com.onipotencia.mixin;

import com.onipotencia.ServidorTranscendido;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Transcender o servidor: o kick não passa (as saídas de verdade passam). Todo desconectar do servidor passa por aqui. */
@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class ServerCommonPacketListenerImplMixin {
    @Inject(method = "disconnect(Lnet/minecraft/network/DisconnectionDetails;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$kick(DisconnectionDetails detalhes, CallbackInfo ci) {
        if (!((Object) this instanceof ServerGamePacketListenerImpl jogo)) return;
        if (!ServidorTranscendido.podeDesconectar(jogo.player, detalhes.reason())) ci.cancel();
    }
}
