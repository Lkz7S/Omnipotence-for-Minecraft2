package com.onipotencia.mixin;

import com.onipotencia.ServidorTranscendido;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** Transcender o servidor: nos comandos dos outros, @a, @p, @e e o seu nome não te acham. */
@Mixin(EntitySelector.class)
public abstract class EntitySelectorMixin {
    @SuppressWarnings({"unchecked", "rawtypes"})
    @Inject(method = "findEntities(Lnet/minecraft/commands/CommandSourceStack;)Ljava/util/List;", at = @At("RETURN"), cancellable = true, require = 0)
    private void onipotencia$entidades(CommandSourceStack fonte, CallbackInfoReturnable<List<? extends Entity>> cir) {
        List l = cir.getReturnValue();
        List f = ServidorTranscendido.filtrar((List<Entity>) l, fonte);
        if (f != l) cir.setReturnValue(f);
    }

    @Inject(method = "findPlayers(Lnet/minecraft/commands/CommandSourceStack;)Ljava/util/List;", at = @At("RETURN"), cancellable = true, require = 0)
    private void onipotencia$jogadores(CommandSourceStack fonte, CallbackInfoReturnable<List<ServerPlayer>> cir) {
        List<ServerPlayer> l = cir.getReturnValue();
        List<ServerPlayer> f = ServidorTranscendido.filtrar(l, fonte);
        if (f != l) cir.setReturnValue(f);
    }
}
