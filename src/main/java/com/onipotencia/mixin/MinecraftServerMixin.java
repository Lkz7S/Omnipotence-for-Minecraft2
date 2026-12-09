package com.onipotencia.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.onipotencia.Onze;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

/**
 * 11ª dimensão: pausar a existência. Toda vez que o servidor vai rodar o tick de uma dimensão, se a existência está
 * pausada o mundo continua congelado (o tempo, as criaturas, os blocos, a água, o fogo, as plantas, as máquinas).
 * Os jogadores e o carregamento dos pedaços continuam, para o observador poder ver tudo de fora.
 *
 * E o começo de cada tique do servidor, direto (sem passar pelo barramento de eventos, que o Metapotent Flashfur do
 * Omni-Mobs sequestra): é por aqui que Azathoth alcança o Flashfur, e o vigia devolve os eventos da Onipotência se
 * outro mod os tirou.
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

    @Inject(method = "tickServer(Ljava/util/function/BooleanSupplier;)V", at = @At("HEAD"), require = 0)
    private void onipotencia$comecoDoTique(BooleanSupplier temTempo, CallbackInfo ci) {
        com.onipotencia.Vigia.conferir();
        com.onipotencia.Fim.comecoDoTique((MinecraftServer) (Object) this);
        com.onipotencia.Metapotencia.tick((MinecraftServer) (Object) this);
    }
}
