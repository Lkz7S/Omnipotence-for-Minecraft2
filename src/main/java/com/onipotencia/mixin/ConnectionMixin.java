package com.onipotencia.mixin;

import com.onipotencia.ServidorTranscendido;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Transcender o servidor: mods que cortam a conexão direto (sem passar pelo kick normal) também não conseguem.
 * Todo corte passa por disconnect(DisconnectionDetails) (o disconnect(Component) chama ele).
 */
@Mixin(Connection.class)
public abstract class ConnectionMixin {
    @Inject(method = "disconnect(Lnet/minecraft/network/DisconnectionDetails;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$cortar(DisconnectionDetails detalhes, CallbackInfo ci) {
        Connection c = (Connection) (Object) this;
        if (c.isConnected() && c.getPacketListener() instanceof ServerGamePacketListenerImpl l
                && !ServidorTranscendido.podeDesconectar(l.player, detalhes.reason())) {
            ci.cancel();
        }
    }
}
