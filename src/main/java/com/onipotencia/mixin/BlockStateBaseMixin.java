package com.onipotencia.mixin;

import com.onipotencia.Hiperespaco;
import com.onipotencia.Representacoes;
import com.onipotencia.Visao;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Cada um toca o bloco que vê: a colisão e o contorno de seleção passam pela camada da realidade de quem pergunta
 * (4D a 7D), e pela representação do bloco (8D). O som também vem da representação.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin {
    @Inject(method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$colisao(BlockGetter nivel, BlockPos pos, CollisionContext ctx, CallbackInfoReturnable<VoxelShape> cir) {
        if (!Hiperespaco.ATIVO) return;
        VoxelShape s = Visao.forma((BlockState) (Object) this, nivel, pos, ctx, false);
        if (s != null) cir.setReturnValue(s);
    }

    @Inject(method = "getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$contorno(BlockGetter nivel, BlockPos pos, CollisionContext ctx, CallbackInfoReturnable<VoxelShape> cir) {
        if (!Hiperespaco.ATIVO) return;
        VoxelShape s = Visao.forma((BlockState) (Object) this, nivel, pos, ctx, true);
        if (s != null) cir.setReturnValue(s);
    }

    @Inject(method = "getSoundType()Lnet/minecraft/world/level/block/SoundType;", at = @At("HEAD"), cancellable = true, require = 0)
    private void onipotencia$som(CallbackInfoReturnable<SoundType> cir) {
        if (!Representacoes.algumaAtiva()) return;
        SoundType s = Representacoes.som((BlockState) (Object) this);
        if (s != null) cir.setReturnValue(s);
    }
}
