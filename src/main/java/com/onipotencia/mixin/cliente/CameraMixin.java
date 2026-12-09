package com.onipotencia.mixin.cliente;

import com.onipotencia.client.Cameras;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A câmera das dimensões que não se vêem "de dentro": de cima na 2ª, de lado na 1ª, de fora na 11ª.
 * Fica no fim de Camera#setup, depois de o jogo calcular a câmera normal.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    private boolean detached;

    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "setup", at = @At("TAIL"), require = 0)
    private void onipotencia$dimensao(BlockGetter nivel, Entity foco, boolean destacada, boolean invertida, float parcial, CallbackInfo ci) {
        Cameras.Pose p = Cameras.pose(foco, parcial, destacada);
        if (p == null) {
            Cameras.rollPose = 0.0F;
            return;
        }
        this.detached = p.destacada();
        this.setRotation(p.yaw(), p.pitch());
        // no 1.20.1 a câmera não tem "roll": ele entra no evento de ângulos da câmera (Cameras#angulos)
        Cameras.rollPose = p.roll();
        this.setPosition(p.x(), p.y(), p.z());
    }
}
