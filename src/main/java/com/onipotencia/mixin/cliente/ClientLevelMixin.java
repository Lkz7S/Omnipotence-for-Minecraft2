package com.onipotencia.mixin.cliente;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.onipotencia.client.Atmosfera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** O céu e as nuvens tomam a cor da dimensão em que você está (como o céu do End ou a névoa do Nether). */
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
    @ModifyReturnValue(method = "getSkyColor(Lnet/minecraft/world/phys/Vec3;F)Lnet/minecraft/world/phys/Vec3;", at = @At("RETURN"), require = 0)
    private Vec3 onipotencia$ceu(Vec3 cor) {
        return Atmosfera.ceu(cor, 0.75F);
    }

    @ModifyReturnValue(method = "getCloudColor(F)Lnet/minecraft/world/phys/Vec3;", at = @At("RETURN"), require = 0)
    private Vec3 onipotencia$nuvens(Vec3 cor) {
        return Atmosfera.ceu(cor, 0.5F);
    }
}
