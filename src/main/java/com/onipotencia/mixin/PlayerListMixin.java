package com.onipotencia.mixin;

import com.mojang.authlib.GameProfile;
import com.onipotencia.ServidorTranscendido;
import net.minecraft.network.chat.Component;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.net.SocketAddress;

/** Transcender o servidor: ban, ban-ip, whitelist e servidor cheio não seguram quem transcendeu na porta. */
@Mixin(PlayerList.class)
public abstract class PlayerListMixin {
    @Inject(method = "canPlayerLogin(Ljava/net/SocketAddress;Lcom/mojang/authlib/GameProfile;)Lnet/minecraft/network/chat/Component;",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$entrar(SocketAddress endereco, GameProfile perfil, CallbackInfoReturnable<Component> cir) {
        if (ServidorTranscendido.entraSempre(perfil)) cir.setReturnValue(null);
    }
}
