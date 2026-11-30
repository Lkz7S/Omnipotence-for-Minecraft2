package com.onipotencia.mixin.cliente;

import com.onipotencia.Hiperespaco;
import com.onipotencia.client.ClienteHiper;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * O desenho dos pedaços do mundo usa o bloco que VOCÊ vê: a sua fatia (4D/5D), o passado (6D), a profundidade (7D)
 * e a aparência da representação (8D). Roda nas threads que montam os pedaços: só lê dados prontos e imutáveis.
 */
@Mixin(targets = "net.minecraft.client.renderer.chunk.RenderChunkRegion")
public abstract class RenderChunkRegionMixin {
    @Inject(method = "getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;",
            at = @At("RETURN"), cancellable = true, require = 0)
    private void onipotencia$bloco(BlockPos pos, CallbackInfoReturnable<BlockState> cir) {
        if (!Hiperespaco.ATIVO || !ClienteHiper.mudaDesenho()) return;
        BlockState real = cir.getReturnValue();
        BlockState s = ClienteHiper.desenho(pos.asLong(), real);
        if (s != real) cir.setReturnValue(s);
    }

    @Inject(method = "getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;",
            at = @At("RETURN"), cancellable = true, require = 0)
    private void onipotencia$fluido(BlockPos pos, CallbackInfoReturnable<FluidState> cir) {
        if (!Hiperespaco.ATIVO || !ClienteHiper.mudaDesenho()) return;
        // o bloco já passa pelo mixin de cima: a água/lava acompanha o bloco que você vê
        cir.setReturnValue(((BlockAndTintGetter) (Object) this).getBlockState(pos).getFluidState());
    }
}
