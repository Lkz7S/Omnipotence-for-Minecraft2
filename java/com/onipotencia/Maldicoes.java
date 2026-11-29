package com.onipotencia;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Maldições que o Onipotente lança em outras criaturas e jogadores:
 *
 * ALMA removida: a vítima perde o controle do corpo (não anda, não ataca, não usa nada) e toma dano
 *   que DOBRA a cada segundo (1, 2, 4, 8, 16...), até morrer ou ter a alma devolvida.
 * AR removido: a vítima sufoca, como se estivesse afogando, em qualquer lugar.
 */
public final class Maldicoes {
    public static final String TAG_ALMA = "onipotencia_sem_alma";
    public static final String TAG_AR = "onipotencia_sem_ar";

    private static final class Estado {
        ResourceKey<Level> dimensao;
        boolean semAlma;
        boolean semAr;
        int segundos;
        int ticks;
        Vec3 posicao;
    }

    private static final Map<UUID, Estado> MALDITOS = new HashMap<>();

    private Maldicoes() {}

    private static Estado estado(Entity e) {
        Estado s = MALDITOS.computeIfAbsent(e.getUUID(), k -> new Estado());
        s.dimensao = e.level().dimension();
        if (s.posicao == null) s.posicao = e.position();
        return s;
    }

    public static boolean semAlma(Entity e) {
        Estado s = MALDITOS.get(e.getUUID());
        return s != null && s.semAlma;
    }

    // =====================================================================
    // Lançar / desfazer
    // =====================================================================

    public static void removerAlma(Entity e) {
        Estado s = estado(e);
        s.semAlma = true;
        s.segundos = 0;
        s.posicao = e.position();
        e.getPersistentData().putBoolean(TAG_ALMA, true);
        if (e instanceof Mob m) m.setNoAi(true);
        if (e.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.SOUL, e.getX(), e.getY() + e.getBbHeight(), e.getZ(), 40, 0.3, 0.5, 0.3, 0.05);
        }
        if (e instanceof ServerPlayer vitima) {
            vitima.displayClientMessage(Desejos.msg("alma_removida_vitima").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), true);
        }
    }

    public static void devolverAlma(Entity e) {
        Estado s = MALDITOS.get(e.getUUID());
        if (s != null) {
            s.semAlma = false;
            if (!s.semAr) MALDITOS.remove(e.getUUID());
        }
        e.getPersistentData().remove(TAG_ALMA);
        if (e instanceof Mob m) m.setNoAi(false);
    }

    public static void removerAr(Entity e) {
        Estado s = estado(e);
        s.semAr = true;
        e.getPersistentData().putBoolean(TAG_AR, true);
    }

    public static void devolverAr(Entity e) {
        Estado s = MALDITOS.get(e.getUUID());
        if (s != null) {
            s.semAr = false;
            if (!s.semAlma) MALDITOS.remove(e.getUUID());
        }
        e.getPersistentData().remove(TAG_AR);
        if (e instanceof LivingEntity vivo) vivo.setAirSupply(vivo.getMaxAirSupply());
    }

    // =====================================================================
    // Efeito contínuo
    // =====================================================================

    @SubscribeEvent
    public static void aoTickDoServidor(ServerTickEvent.Post event) {
        if (MALDITOS.isEmpty()) return;
        MinecraftServer server = event.getServer();
        for (Map.Entry<UUID, Estado> entrada : new ArrayList<>(MALDITOS.entrySet())) {
            Estado s = entrada.getValue();
            ServerLevel level = server.getLevel(s.dimensao);
            Entity e = level == null ? null : level.getEntity(entrada.getKey());
            if (e == null) {
                // jogador pode ter trocado de dimensão
                ServerPlayer p = server.getPlayerList().getPlayer(entrada.getKey());
                if (p == null) continue;
                e = p;
                s.dimensao = p.level().dimension();
            }
            if (!(e instanceof LivingEntity vivo) || !vivo.isAlive()) {
                if (e.isRemoved()) MALDITOS.remove(entrada.getKey());
                continue;
            }
            s.ticks++;

            if (s.semAlma) {
                // Sem controle do corpo: fica parado onde estava
                if (vivo instanceof ServerPlayer p) {
                    if (p.position().distanceToSqr(s.posicao) > 0.0025) {
                        p.teleportTo(s.posicao.x, s.posicao.y, s.posicao.z);
                    }
                    p.setDeltaMovement(Vec3.ZERO);
                    p.hurtMarked = true;
                } else {
                    vivo.setDeltaMovement(0, Math.min(0, vivo.getDeltaMovement().y), 0);
                }
                if (s.ticks % 20 == 0) {
                    double dano = Math.pow(2.0, s.segundos);
                    s.segundos++;
                    vivo.invulnerableTime = 0;
                    vivo.hurt(vivo.damageSources().magic(), (float) Math.min(dano, Float.MAX_VALUE));
                    if (vivo.level() instanceof ServerLevel lv) {
                        lv.sendParticles(ParticleTypes.SOUL, vivo.getX(), vivo.getY() + vivo.getBbHeight() * 0.8, vivo.getZ(), 6, 0.2, 0.3, 0.2, 0.02);
                    }
                }
            }

            if (s.semAr) {
                vivo.setAirSupply(-1);
                if (s.ticks % 20 == 10) {
                    vivo.invulnerableTime = 0;
                    vivo.hurt(vivo.damageSources().drown(), 2.0F);
                }
            }
        }
    }

    /** Criaturas salvas com a maldição continuam malditas quando o mundo carrega de novo. */
    @SubscribeEvent
    public static void aoEntrarNoMundo(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        Entity e = event.getEntity();
        if (!e.getPersistentData().contains(TAG_ALMA) && !e.getPersistentData().contains(TAG_AR)) return;
        Estado s = estado(e);
        s.posicao = e.position();
        if (e.getPersistentData().getBoolean(TAG_ALMA)) {
            s.semAlma = true;
            if (e instanceof Mob m) m.setNoAi(true);
        }
        if (e.getPersistentData().getBoolean(TAG_AR)) s.semAr = true;
    }

    @SubscribeEvent
    public static void aoMorrer(LivingDeathEvent event) {
        if (event.isCanceled()) return;
        LivingEntity e = event.getEntity();
        MALDITOS.remove(e.getUUID());
        e.getPersistentData().remove(TAG_ALMA);
        e.getPersistentData().remove(TAG_AR);
    }

    // Sem alma = sem controle: não ataca, não quebra, não usa nada
    private static boolean travado(Player p) {
        return !p.level().isClientSide() && semAlma(p);
    }

    @SubscribeEvent
    public static void aoAtacar(AttackEntityEvent event) {
        if (travado(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void aoQuebrar(BlockEvent.BreakEvent event) {
        if (travado(event.getPlayer())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void aoUsarItem(PlayerInteractEvent.RightClickItem event) {
        if (travado(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void aoUsarBloco(PlayerInteractEvent.RightClickBlock event) {
        if (travado(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void aoBaterBloco(PlayerInteractEvent.LeftClickBlock event) {
        if (travado(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void aoInteragir(PlayerInteractEvent.EntityInteract event) {
        if (travado(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void aoDesligar(ServerStoppingEvent event) {
        MALDITOS.clear();
    }
}
