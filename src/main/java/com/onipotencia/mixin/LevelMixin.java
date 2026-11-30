package com.onipotencia.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.onipotencia.Axiomas;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 10ª dimensão, no computador de quem está nela: Level#getBlockState só devolve o bloco se o axioma permitir que ele
 * exista (senão é ar: não dá para mirar, quebrar, pisar ou ouvir). A água e a lava também somem se não existirem.
 * O tempo do céu não é linear (vai e volta).
 *
 * No servidor o mundo é um só para todos, então lá quem decide o que cada um vê é a visão por jogador (Visao),
 * e o mundo de verdade não muda.
 */
@Mixin(Level.class)
public abstract class LevelMixin {
    @ModifyReturnValue(method = "getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;",
            at = @At("RETURN"), require = 0)
    private BlockState onipotencia$existe(BlockState s) {
        if (!Axiomas.blocosSomemNoCliente || Axiomas.escrevendo > 0 || !((Level) (Object) this).isClientSide) return s;
        return Axiomas.existe(s) ? s : Blocks.AIR.defaultBlockState();
    }

    @ModifyReturnValue(method = "getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;",
            at = @At("RETURN"), require = 0)
    private FluidState onipotencia$liquidoExiste(FluidState f) {
        if (!Axiomas.blocosSomemNoCliente || f.isEmpty() || Axiomas.escrevendo > 0 || !((Level) (Object) this).isClientSide) return f;
        return Axiomas.existe(f.createLegacyBlock()) ? f : Fluids.EMPTY.defaultFluidState();
    }

    @ModifyReturnValue(method = {"dayTime()J", "getDayTime()J"}, at = @At("RETURN"), require = 0)
    private long onipotencia$tempoTorto(long t) {
        if (!Axiomas.tempoTortoNoCliente || !((Level) (Object) this).isClientSide) return t;
        return Axiomas.tempoTorto(t, ((Level) (Object) this).getGameTime());
    }

    /** Enquanto o próprio jogo troca um bloco, ele precisa ver o bloco de verdade (senão não manda redesenhar). */
    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at = @At("HEAD"), require = 0)
    private void onipotencia$escreverInicio(BlockPos pos, BlockState s, int flags, int recursao, CallbackInfoReturnable<Boolean> cir) {
        if (((Level) (Object) this).isClientSide) Axiomas.escrevendo++;
    }

    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at = @At("RETURN"), require = 0)
    private void onipotencia$escreverFim(BlockPos pos, BlockState s, int flags, int recursao, CallbackInfoReturnable<Boolean> cir) {
        if (((Level) (Object) this).isClientSide && Axiomas.escrevendo > 0) Axiomas.escrevendo--;
    }
}
