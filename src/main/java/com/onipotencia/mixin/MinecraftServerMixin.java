package com.onipotencia.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.onipotencia.Onze;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.BooleanSupplier;

/**
 * 11ª dimensão: pausar a existência. Toda vez que o servidor vai rodar o tick de uma dimensão, se a existência está
 * pausada o mundo continua congelado (o tempo, as criaturas, os blocos, a água, o fogo, as plantas, as máquinas).
 * Os jogadores e o carregamento dos pedaços continuam, para o observador poder ver tudo de fora.
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @WrapOperation(method = "tickChildren(Ljava/util/function/BooleanSupplier;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;tick(Ljava/util/function/BooleanSupplier;)V"),
            require = 0)
    private void onipotencia$existencia(ServerLevel nivel, BooleanSupplier temTempo, Operation<Void> original) {
        if (Onze.pausado) Onze.manterPausado(nivel);
        original.call(nivel, temTempo);
    }
}
