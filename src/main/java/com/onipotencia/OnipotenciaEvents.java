package com.onipotencia;

import com.onipotencia.item.OmnipotenceItem;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Poderes que precisam rodar o tempo todo:
 * - Onipotente: voo e invencibilidade (só se ele pediu), Infinito nunca se perde.
 * - Coroa da Onipotência (extra): poderes enquanto estiver no inventário.
 */
public final class OnipotenciaEvents {
    private static final String TAG_VOO_COROA = "onipotencia_voo";

    private OnipotenciaEvents() {}

    public static boolean temCoroa(Player player) {
        return player.getInventory().hasAnyMatching(stack -> stack.is(ModItems.COROA.get()));
    }

    @SubscribeEvent
    public static void aoTickDoJogador(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide()) return;

        EstadoOnipotente estado = ModAttachments.get(player);
        boolean coroa = temCoroa(player);
        var dados = player.getPersistentData();

        // Voo do Onipotente (pedido com "voar") ou da Coroa
        boolean deveVoar = (estado.onipotente() && estado.voo()) || coroa;
        if (deveVoar && !player.getAbilities().mayfly) {
            player.getAbilities().mayfly = true;
            player.onUpdateAbilities();
        }

        if (coroa) {
            dados.putBoolean(TAG_VOO_COROA, true);
            if (player.tickCount % 40 == 0) {
                dar(player, MobEffects.REGENERATION, 4);
                dar(player, MobEffects.DAMAGE_RESISTANCE, 4);
                dar(player, MobEffects.FIRE_RESISTANCE, 0);
                dar(player, MobEffects.WATER_BREATHING, 0);
                dar(player, MobEffects.NIGHT_VISION, 0);
                dar(player, MobEffects.SATURATION, 0);
                dar(player, MobEffects.MOVEMENT_SPEED, 2);
                dar(player, MobEffects.DIG_SPEED, 9);
                dar(player, MobEffects.DAMAGE_BOOST, 9);
            }
        } else if (dados.getBoolean(TAG_VOO_COROA)) {
            dados.remove(TAG_VOO_COROA);
            if (!deveVoar && !player.isCreative() && !player.isSpectator()) {
                player.getAbilities().mayfly = false;
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
            }
        }
    }

    @SubscribeEvent
    public static void aoReceberDano(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Player player) {
            EstadoOnipotente estado = ModAttachments.get(player);
            boolean protegido = (estado.onipotente() && estado.invencivel()) || temCoroa(player);
            // Só o /kill e o vazio ainda afetam um deus
            if (protegido && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                event.setCanceled(true);
            }
        }
    }

    /** O Infinito não cai no chão quando o Onipotente morre... */
    @SubscribeEvent
    public static void aoDroparItens(LivingDropsEvent event) {
        if (event.getEntity() instanceof Player player && ModAttachments.get(player).onipotente()) {
            event.getDrops().removeIf(e -> e.getItem().is(ModItems.INFINITO.get()));
        }
    }

    /** ...ele volta para o inventário ao renascer. */
    @SubscribeEvent
    public static void aoRenascer(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && ModAttachments.get(sp).onipotente()) {
            OmnipotenceItem.darInfinito(sp);
            if (ModAttachments.get(sp).voo()) {
                sp.getAbilities().mayfly = true;
                sp.onUpdateAbilities();
            }
        }
    }

    private static void dar(Player player, Holder<MobEffect> efeito, int nivel) {
        player.addEffect(new MobEffectInstance(efeito, 400, nivel, true, false));
    }
}
