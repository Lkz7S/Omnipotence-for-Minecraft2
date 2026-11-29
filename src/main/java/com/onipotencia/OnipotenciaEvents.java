package com.onipotencia;

import com.onipotencia.item.OmnipotenceItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Poderes que precisam rodar o tempo todo:
 * - Onipotente: voo e imortalidade ABSOLUTA (só se ele pediu), Infinito nunca se perde.
 * - Coroa da Onipotência (extra): poderes enquanto estiver no inventário.
 */
public final class OnipotenciaEvents {
    private static final String TAG_VOO_COROA = "onipotencia_voo";

    private OnipotenciaEvents() {}

    public static boolean temCoroa(Player player) {
        return player.getInventory().hasAnyMatching(stack -> stack.is(ModItems.COROA.get()));
    }

    /** Onipotente que pediu para ser invencível: nada, absolutamente nada, o mata. */
    public static boolean imortal(Player player) {
        EstadoOnipotente e = ModAttachments.get(player);
        return e.onipotente() && e.invencivel();
    }

    @SubscribeEvent
    public static void aoTickDoJogador(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide()) return;

        EstadoOnipotente estado = ModAttachments.get(player);
        boolean coroa = temCoroa(player);
        var dados = player.getPersistentData();

        // ---- Imortal: vida sempre cheia e o vazio não te engole ----
        if (estado.onipotente() && estado.invencivel()) {
            if (player.getHealth() < player.getMaxHealth()) {
                player.setHealth(player.getMaxHealth());
            }
            if (player instanceof ServerPlayer sp && sp.getY() < sp.level().getMinBuildHeight() - 16) {
                resgatarDoVazio(sp);
            }
        }

        // ---- Voo do Onipotente (pedido com "voar") ou da Coroa ----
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

    private static void resgatarDoVazio(ServerPlayer sp) {
        ServerLevel level = sp.serverLevel();
        int x = sp.getBlockX();
        int z = sp.getBlockZ();
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (y <= level.getMinBuildHeight()) {
            // Não existe chão aqui (ex: vazio do End): o Onipotente cria um
            y = Math.max(level.getMinBuildHeight() + 1, 64);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos p = new BlockPos(x + dx, y - 1, z + dz);
                    if (level.getBlockState(p).canBeReplaced()) {
                        level.setBlockAndUpdate(p, Blocks.OBSIDIAN.defaultBlockState());
                    }
                }
            }
        }
        sp.teleportTo(x + 0.5, y, z + 0.5);
        sp.setDeltaMovement(Vec3.ZERO);
        sp.hurtMarked = true;
        sp.resetFallDistance();
        Desejos.responder(sp, Component.literal("✦ O vazio não pode conter um deus.").withStyle(ChatFormatting.DARK_PURPLE));
    }

    // ---- Camada 1: o dano nem chega (inclui /kill e vazio) ----
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void aoReceberDano(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Player player) {
            if (imortal(player)) {
                event.setCanceled(true);
                return;
            }
            // A Coroa (item extra) protege de tudo, menos /kill e vazio
            if (temCoroa(player) && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                event.setCanceled(true);
            }
        }
    }

    // ---- Camada 2: se algum dano passar, ele vira zero ----
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void aoTomarDano(LivingDamageEvent.Pre event) {
        if (event.getEntity() instanceof Player player && imortal(player)) {
            event.setNewDamage(0.0F);
        }
    }

    // ---- Camada 3: se mesmo assim tentar morrer, a morte é cancelada ----
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void aoMorrer(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player player && imortal(player)) {
            event.setCanceled(true);
            player.setHealth(player.getMaxHealth());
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
