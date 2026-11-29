package com.onipotencia.mixin;

import com.onipotencia.Blindagem;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.RelativeMovement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

/**
 * Todo teleporte de jogador (/tp, teleportTo(), portais...) passa por teleport(): aqui o forçado é barrado.
 * E o fim de handleMovePlayer diz onde você está de verdade (para desfazer setPos() de outros mods).
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {
    @Inject(method = "teleport(DDDFFLjava/util/Set;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$teleporte(double x, double y, double z, float yRot, float xRot, Set<RelativeMovement> relativo,
                                       CallbackInfo ci) {
        ServerPlayer p = ((ServerGamePacketListenerImpl) (Object) this).player;
        if (!Blindagem.teleporte(p, x, y, z, relativo)) ci.cancel();
    }

    @Inject(method = "handleMovePlayer", at = @At("RETURN"), require = 0)
    private void onipotencia$moveu(ServerboundMovePlayerPacket pacote, CallbackInfo ci) {
        ServerPlayer p = ((ServerGamePacketListenerImpl) (Object) this).player;
        Blindagem.moveu(p, pacote.getX(Double.NaN), pacote.getY(Double.NaN), pacote.getZ(Double.NaN));
    }
}
