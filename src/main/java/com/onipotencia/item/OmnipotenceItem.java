package com.onipotencia.item;

import com.onipotencia.Desejos;
import com.onipotencia.EstadoOnipotente;
import com.onipotencia.ModAttachments;
import com.onipotencia.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Onipotência: /give @s onipotencia:omnipotence
 * Ao usar, o jogador se transforma em Onipotente (para sempre) e recebe o Infinito.
 */
public class OmnipotenceItem extends ItemDaOnipotencia {
    public OmnipotenceItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        if (level instanceof ServerLevel server && player instanceof ServerPlayer sp) {
            EstadoOnipotente estado = ModAttachments.get(sp);
            if (estado.onipotente()) {
                sp.displayClientMessage(Desejos.msg("ja_onipotente").withStyle(ChatFormatting.GOLD), true);
                darInfinito(sp);
                return InteractionResultHolder.fail(stack);
            }

            // só existe um Onipotente por mundo
            String outro = com.onipotencia.Unico.ocupadoPor(sp);
            if (outro != null) {
                sp.displayClientMessage(Desejos.msg("unico_ocupado", outro).withStyle(ChatFormatting.RED), false);
                return InteractionResultHolder.fail(stack);
            }
            ModAttachments.set(sp, estado.comOnipotente(true));
            com.onipotencia.Unico.assumir(sp);
            transformar(server, sp);

            boolean jaTem = sp.getInventory().hasAnyMatching(s -> s.is(ModItems.INFINITO.get()));
            if (sp.getAbilities().instabuild) {
                // Criativo: a Onipotência não é gasta, o Infinito vai para o inventário
                darInfinito(sp);
                return InteractionResultHolder.success(stack);
            }
            stack.shrink(1);
            if (stack.isEmpty() && !jaTem) {
                // A Onipotência se transforma no Infinito direto na sua mão.
                // (Antes ele ia para o slot vazio da mão e o jogo apagava esse slot logo depois.)
                return InteractionResultHolder.success(new ItemStack(ModItems.INFINITO.get()));
            }
            darInfinito(sp);
            return InteractionResultHolder.success(stack);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    private static void transformar(ServerLevel server, ServerPlayer sp) {
        // Sobe flutuando...
        sp.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 50, 0, false, false));
        sp.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 160, 0, false, false));
        sp.addEffect(new MobEffectInstance(MobEffects.GLOWING, 120, 0, false, false));

        // ...um raio cai sobre você (só visual)...
        LightningBolt raio = EntityType.LIGHTNING_BOLT.create(server);
        if (raio != null) {
            raio.moveTo(sp.position());
            raio.setVisualOnly(true);
            server.addFreshEntity(raio);
        }

        // ...partículas e som...
        server.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, sp.getX(), sp.getY() + 1, sp.getZ(), 300, 0.6, 1.2, 0.6, 0.6);
        server.sendParticles(ParticleTypes.END_ROD, sp.getX(), sp.getY() + 1, sp.getZ(), 120, 1.5, 1.5, 1.5, 0.05);
        server.playSound(null, sp.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.0F, 0.8F);
        server.playSound(null, sp.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 0.6F);

        // ...e o título na tela.
        sp.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
        sp.connection.send(new ClientboundSetTitleTextPacket(
                Desejos.msg("transformacao_titulo").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)));
        sp.connection.send(new ClientboundSetSubtitleTextPacket(
                Desejos.msg("transformacao_sub").withStyle(ChatFormatting.LIGHT_PURPLE)));
    }

    public static void darInfinito(ServerPlayer sp) {
        if (sp.getInventory().hasAnyMatching(s -> s.is(ModItems.INFINITO.get()))) return;
        ItemStack infinito = new ItemStack(ModItems.INFINITO.get());
        if (!sp.getInventory().add(infinito)) {
            sp.drop(infinito, false);
        }
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.onipotencia.omnipotence.desc").withStyle(ChatFormatting.GOLD));
    }
}
