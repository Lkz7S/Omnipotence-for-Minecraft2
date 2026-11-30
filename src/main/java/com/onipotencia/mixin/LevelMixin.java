package com.onipotencia.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.onipotencia.Axiomas;
import com.onipotencia.Mundos;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 10ª dimensão (o mundo inteiro dela, no servidor e no cliente): Level#getBlockState só devolve o bloco se os axiomas
 * deixarem que ele exista; senão é ar (não aparece, não se mira, não segura o que estava apoiado nele).
 * A água e a lava também somem se não existirem. No cliente, o céu não anda em linha reta (tempo não linear).
 *
 * Os blocos de verdade continuam guardados: quando o axioma é revogado, eles voltam.
 */
@Mixin(Level.class)
public abstract class LevelMixin {
    @Unique
    private boolean onipotencia$filtrar() {
        Level eu = (Level) (Object) this;
        if (!Axiomas.temExistencia() || !Mundos.ehDez(eu)) return false;
        return eu.isClientSide() ? Axiomas.escrevendoCliente == 0 : Axiomas.escrevendoServidor == 0;
    }

    @ModifyReturnValue(method = "getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;",
            at = @At("RETURN"), require = 0)
    private BlockState onipotencia$existe(BlockState s) {
        if (s.isAir() || !onipotencia$filtrar()) return s;
        return Axiomas.existe(s) ? s : Blocks.AIR.defaultBlockState();
    }

    @ModifyReturnValue(method = "getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;",
            at = @At("RETURN"), require = 0)
    private FluidState onipotencia$liquidoExiste(FluidState f) {
        if (f.isEmpty() || !onipotencia$filtrar()) return f;
        return Axiomas.existe(f.createLegacyBlock()) ? f : Fluids.EMPTY.defaultFluidState();
    }

    @ModifyReturnValue(method = {"dayTime()J", "getDayTime()J"}, at = @At("RETURN"), require = 0)
    private long onipotencia$tempoTorto(long t) {
        if (!Axiomas.tempoTortoNoCliente || !((Level) (Object) this).isClientSide()) return t;
        return Axiomas.tempoTorto(t, ((Level) (Object) this).getGameTime());
    }

    /** Enquanto o próprio jogo troca um bloco, ele precisa ver o bloco de verdade. */
    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at = @At("HEAD"), require = 0)
    private void onipotencia$escreverInicio(BlockPos pos, BlockState s, int flags, int recursao, CallbackInfoReturnable<Boolean> cir) {
        if (!Mundos.ehDez((Level) (Object) this)) return;
        if (((Level) (Object) this).isClientSide()) Axiomas.escrevendoCliente++;
        else Axiomas.escrevendoServidor++;
    }

    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at = @At("RETURN"), require = 0)
    private void onipotencia$escreverFim(BlockPos pos, BlockState s, int flags, int recursao, CallbackInfoReturnable<Boolean> cir) {
        if (!Mundos.ehDez((Level) (Object) this)) return;
        if (((Level) (Object) this).isClientSide()) {
            if (Axiomas.escrevendoCliente > 0) Axiomas.escrevendoCliente--;
        } else if (Axiomas.escrevendoServidor > 0) Axiomas.escrevendoServidor--;
    }
}
