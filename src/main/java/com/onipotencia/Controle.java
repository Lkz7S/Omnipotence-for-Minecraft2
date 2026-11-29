package com.onipotencia;

import com.onipotencia.entity.Corpo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Controlar mobs, clones e jogadores com o cursor:
 * eles vão até o ponto para onde você está olhando e atacam o que você bater.
 */
public final class Controle {
    public enum Modo { CURSOR, SEGUIR, PARADO }

    private static final class Estado {
        final Set<UUID> alvos = new LinkedHashSet<>();
        Modo modo = Modo.CURSOR;
        UUID foco;
        long focoAte;
    }

    private static final Map<UUID, Estado> CONTROLES = new HashMap<>();
    /** Quem está sendo controlado -> quem controla. */
    private static final Map<UUID, UUID> DONO_DO_CONTROLE = new HashMap<>();
    /** Mobs que tiveram a movimentação própria desligada (para religar ao soltar). */
    private static final Set<UUID> MOVIMENTO_DESLIGADO = new HashSet<>();

    private Controle() {}

    public static boolean controlado(Entity e) {
        return DONO_DO_CONTROLE.containsKey(e.getUUID());
    }

    public static int quantos(ServerPlayer p) {
        Estado e = CONTROLES.get(p.getUUID());
        return e == null ? 0 : e.alvos.size();
    }

    // =====================================================================
    // Pedidos
    // =====================================================================

    public static void comando(ServerPlayer p, Desejos.Pedido d) {
        if (!d.ligar() || d.tem(" soltar", " solte", " liberar", " libere", " release", " stop control", " dejar de", " suelta",
                " libera ", " parar de controlar", " pare de controlar")) {
            soltar(p, true);
            return;
        }
        Estado estado = CONTROLES.get(p.getUUID());
        boolean temAlguem = estado != null && !estado.alvos.isEmpty();
        if (temAlguem && d.tem(" cursor", " mira", " olhar", " olho", " aim", " look", " apunt")) {
            estado.modo = Modo.CURSOR;
            Desejos.ok(p, "controle_modo", Desejos.msg("controle_modo_cursor"));
            return;
        }
        if (temAlguem && d.tem(" sigam", " siga", " seguir", " follow", " sigan", " venham", " come ")) {
            estado.modo = Modo.SEGUIR;
            Desejos.ok(p, "controle_modo", Desejos.msg("controle_modo_seguir"));
            return;
        }
        if (temAlguem && d.tem(" parem", " fiquem", " parados", " stay", " wait", " quietos", " paren", " qued")) {
            estado.modo = Modo.PARADO;
            Desejos.ok(p, "controle_modo", Desejos.msg("controle_modo_parado"));
            return;
        }

        List<Entity> novos = new ArrayList<>();
        if (d.tem(" clone", " corpo", " clon", " body", " bodies", " cuerpo")) {
            novos.addAll(Corpos.doDono(p));
        } else {
            Alvos.Resultado r = Alvos.escolher(p, d.texto(), false, d.idioma());
            if (r.vazio()) {
                Desejos.semAlvo(p, r);
                return;
            }
            novos.addAll(r.alvos());
        }
        int n = 0;
        int protegidos = 0;
        for (Entity e : novos) {
            if (e == p || !(e instanceof LivingEntity)) continue;
            if (e instanceof Player outro && ModAttachments.get(outro).onipotente()) {
                protegidos++;
                continue;
            }
            if (adicionar(p, e)) n++;
        }
        if (protegidos > 0) Desejos.erro(p, "controle_onipotente");
        if (n == 0) {
            if (protegidos == 0) Desejos.erro(p, "alvo_nenhum");
            return;
        }
        Estado atual = CONTROLES.get(p.getUUID());
        atual.modo = Modo.CURSOR;
        Desejos.ok(p, "controle_ok", n, atual.alvos.size());
        Desejos.responder(p, Desejos.msg("controle_dica").withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    private static boolean adicionar(ServerPlayer p, Entity e) {
        UUID antigo = DONO_DO_CONTROLE.get(e.getUUID());
        if (antigo != null && !antigo.equals(p.getUUID())) {
            Estado outro = CONTROLES.get(antigo);
            if (outro != null) outro.alvos.remove(e.getUUID());
        }
        Estado estado = CONTROLES.computeIfAbsent(p.getUUID(), k -> new Estado());
        if (!estado.alvos.add(e.getUUID())) return true;
        DONO_DO_CONTROLE.put(e.getUUID(), p.getUUID());
        if (e instanceof Mob mob) {
            mob.setTarget(null);
            desligarMovimento(mob);
            Comportamentos.garantirAtaque(mob);
        }
        if (e.level() instanceof ServerLevel nivel) {
            nivel.sendParticles(ParticleTypes.WITCH, e.getX(), e.getY() + e.getBbHeight(), e.getZ(), 15, 0.3, 0.3, 0.3, 0.05);
        }
        return true;
    }

    /** Solta todo mundo que o jogador controla. */
    public static void soltar(ServerPlayer p, boolean avisar) {
        Estado estado = CONTROLES.remove(p.getUUID());
        int n = 0;
        if (estado != null) {
            MinecraftServer server = p.getServer();
            for (UUID u : estado.alvos) {
                DONO_DO_CONTROLE.remove(u);
                Entity e = server == null ? null : acharEntidade(server, u);
                if (e instanceof Mob mob) liberarMob(mob);
                n++;
            }
        }
        if (avisar) {
            if (n == 0) Desejos.erro(p, "controle_ninguem");
            else Desejos.ok(p, "controle_solto", n);
        }
    }

    private static void desligarMovimento(Mob mob) {
        GoalSelector acoes = Comportamentos.seletor(mob, false);
        if (acoes != null) acoes.disableControlFlag(Goal.Flag.MOVE);
        MOVIMENTO_DESLIGADO.add(mob.getUUID());
    }

    private static void ligarMovimento(Mob mob) {
        GoalSelector acoes = Comportamentos.seletor(mob, false);
        if (acoes != null) acoes.enableControlFlag(Goal.Flag.MOVE);
    }

    private static void liberarMob(Mob mob) {
        if (MOVIMENTO_DESLIGADO.remove(mob.getUUID())) ligarMovimento(mob);
        Comportamentos.tirarAtaqueExtra(mob);
        mob.setTarget(null);
        mob.getNavigation().stop();
    }

    private static Entity acharEntidade(MinecraftServer server, UUID u) {
        for (ServerLevel nivel : server.getAllLevels()) {
            Entity e = nivel.getEntity(u);
            if (e != null) return e;
        }
        return null;
    }

    // =====================================================================
    // A cada tick: ir até o cursor / seguir / ficar / atacar o foco
    // =====================================================================

    @SubscribeEvent
    public static void aoTick(ServerTickEvent.Post event) {
        if (CONTROLES.isEmpty()) return;
        MinecraftServer server = event.getServer();
        for (Map.Entry<UUID, Estado> entrada : new ArrayList<>(CONTROLES.entrySet())) {
            ServerPlayer dono = server.getPlayerList().getPlayer(entrada.getKey());
            Estado estado = entrada.getValue();
            if (dono == null) continue;
            ServerLevel nivel = dono.serverLevel();
            long agora = nivel.getGameTime();
            Vec3 ponto = chao(nivel, cursor(dono));
            // marca no chão para onde eles vão (só você vê) e um lembrete na barra
            if (estado.modo == Modo.CURSOR && agora % 4 == 0) {
                nivel.sendParticles(dono, ParticleTypes.HAPPY_VILLAGER, true, ponto.x, ponto.y + 0.2, ponto.z, 4, 0.4, 0.1, 0.4, 0.0);
            }
            if (agora % 40 == 0) {
                dono.displayClientMessage(Desejos.msg("controle_barra", estado.alvos.size(),
                        Desejos.msg("controle_modo_" + estado.modo.name().toLowerCase())), true);
            }
            LivingEntity foco = null;
            if (estado.foco != null && agora < estado.focoAte && nivel.getEntity(estado.foco) instanceof LivingEntity f && f.isAlive()) {
                foco = f;
            } else {
                estado.foco = null;
            }
            List<UUID> sumiram = new ArrayList<>();
            int i = 0;
            for (UUID u : estado.alvos) {
                Entity e = nivel.getEntity(u);
                if (e == null) {
                    if (acharEntidade(server, u) == null) sumiram.add(u);
                    continue;
                }
                if (!e.isAlive()) {
                    sumiram.add(u);
                    continue;
                }
                // Cada um vai para um lugar um pouco diferente, para não se amontoarem
                double ang = i * 2.399963;
                double raio = Math.min(4.0, 0.6 * Math.sqrt(i));
                Vec3 meu = ponto.add(Math.cos(ang) * raio, 0, Math.sin(ang) * raio);
                guiar(dono, estado, e, meu, foco, agora);
                i++;
            }
            for (UUID u : sumiram) {
                estado.alvos.remove(u);
                DONO_DO_CONTROLE.remove(u);
            }
            if (estado.alvos.isEmpty()) CONTROLES.remove(entrada.getKey());
        }
    }

    /** Desce (ou sobe) até achar chão firme, para o destino ser um lugar onde dá para andar. */
    private static Vec3 chao(ServerLevel nivel, Vec3 ponto) {
        BlockPos pos = BlockPos.containing(ponto);
        if (!nivel.hasChunkAt(pos)) return ponto;
        int min = nivel.getMinBuildHeight();
        int max = nivel.getMaxBuildHeight() - 1;
        BlockPos.MutableBlockPos m = pos.mutable();
        if (!nivel.getBlockState(m).getCollisionShape(nivel, m).isEmpty()) {
            for (int i = 0; i < 48 && m.getY() < max && !nivel.getBlockState(m).getCollisionShape(nivel, m).isEmpty(); i++) m.move(0, 1, 0);
            return new Vec3(ponto.x, m.getY(), ponto.z);
        }
        for (int i = 0; i < 64 && m.getY() > min; i++) {
            BlockPos abaixo = m.below();
            if (!nivel.getBlockState(abaixo).getCollisionShape(nivel, abaixo).isEmpty()) break;
            m.move(0, -1, 0);
        }
        return new Vec3(ponto.x, m.getY(), ponto.z);
    }

    /** Faz o mob andar até o destino: por caminho, em etapas de até 12 blocos; se não achar caminho, vai reto. */
    private static void andar(Mob mob, ServerLevel nivel, Vec3 destino, double velocidade) {
        Vec3 meu = mob.position();
        Vec3 falta = destino.subtract(meu);
        Vec3 etapa = falta.lengthSqr() > 14.0 * 14.0 ? chao(nivel, meu.add(falta.normalize().scale(12.0))) : destino;
        boolean foi = mob.getNavigation().moveTo(etapa.x, etapa.y, etapa.z, velocidade);
        if (!foi) mob.getMoveControl().setWantedPosition(etapa.x, etapa.y, etapa.z, velocidade);
        mob.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(etapa, (float) velocidade, 1));
    }

    /** O ponto do mundo para onde o jogador está olhando (até 128 blocos). */
    private static Vec3 cursor(ServerPlayer p) {
        HitResult hit = p.pick(128.0, 0.0F, false);
        if (hit instanceof BlockHitResult b && hit.getType() != HitResult.Type.MISS) {
            BlockPos acima = b.getBlockPos().relative(b.getDirection());
            return new Vec3(acima.getX() + 0.5, acima.getY(), acima.getZ() + 0.5);
        }
        return p.getEyePosition().add(p.getViewVector(1.0F).scale(24.0));
    }

    private static void guiar(ServerPlayer dono, Estado estado, Entity e, Vec3 ponto, LivingEntity foco, long agora) {
        if (e instanceof Mob mob) {
            if (foco != null && foco != mob) {
                if (MOVIMENTO_DESLIGADO.remove(mob.getUUID())) ligarMovimento(mob);
                if (mob.getTarget() != foco) mob.setTarget(foco);
                mob.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, foco);
                return;
            }
            if (!MOVIMENTO_DESLIGADO.contains(mob.getUUID())) desligarMovimento(mob);
            if (mob.getTarget() != null) mob.setTarget(null);
            Vec3 destino = switch (estado.modo) {
                case CURSOR -> ponto;
                case SEGUIR -> dono.position();
                case PARADO -> null;
            };
            if (destino == null) {
                mob.getNavigation().stop();
                return;
            }
            double dist = mob.position().distanceToSqr(destino);
            double perto = estado.modo == Modo.SEGUIR ? 9.0 : 2.0;
            if (dist <= perto) {
                mob.getNavigation().stop();
                return;
            }
            if ((agora + mob.getId()) % 5 == 0 || mob.getNavigation().isDone()) {
                andar(mob, (ServerLevel) mob.level(), destino, 1.35);
            }
            return;
        }
        if (e instanceof ServerPlayer vitima) {
            Vec3 destino;
            if (foco != null && foco != vitima) destino = foco.position();
            else destino = switch (estado.modo) {
                case CURSOR -> ponto;
                case SEGUIR -> dono.position();
                case PARADO -> null;
            };
            if (destino == null) return;
            Vec3 falta = destino.subtract(vitima.position());
            double dist = falta.length();
            if (foco != null && foco != vitima && dist < 3.0) {
                if (agora % 10 == 0) {
                    vitima.attack(foco);
                    vitima.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
                }
                return;
            }
            double parar = estado.modo == Modo.SEGUIR && foco == null ? 3.0 : 0.8;
            if (dist <= parar) return;
            Vec3 passo = falta.scale(Math.min(0.45, dist) / dist);
            Vec3 novo = vitima.position().add(passo);
            float yaw = (float) (Math.toDegrees(Math.atan2(-falta.x, falta.z)));
            vitima.connection.teleport(novo.x, novo.y, novo.z, yaw, vitima.getXRot());
            vitima.resetFallDistance();
        }
    }

    // =====================================================================
    // Eventos
    // =====================================================================

    /** Bater em algo = mandar os controlados atacarem. */
    @SubscribeEvent
    public static void aoAtacar(AttackEntityEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (controlado(event.getEntity())) {
            event.setCanceled(true); // jogador controlado não age por conta própria
            return;
        }
        marcarFoco(event.getEntity(), event.getTarget());
    }

    @SubscribeEvent
    public static void aoDano(LivingIncomingDamageEvent event) {
        LivingEntity vitima = event.getEntity();
        if (vitima.level().isClientSide()) return;
        Entity atacante = event.getSource().getEntity();
        if (atacante == null) return;
        // Controlados nunca machucam quem os controla
        UUID dono = DONO_DO_CONTROLE.get(atacante.getUUID());
        if (dono != null && dono.equals(vitima.getUUID())) {
            event.setCanceled(true);
            return;
        }
        if (atacante instanceof Player p) marcarFoco(p, vitima);
    }

    private static void marcarFoco(Player p, Entity alvo) {
        Estado estado = CONTROLES.get(p.getUUID());
        if (estado == null || !(alvo instanceof LivingEntity) || controlado(alvo)) return;
        estado.foco = alvo.getUUID();
        estado.focoAte = p.level().getGameTime() + 400;
    }

    // Jogador controlado não quebra, não usa e não interage com nada
    private static boolean preso(Player p) {
        return !p.level().isClientSide() && controlado(p);
    }

    @SubscribeEvent
    public static void aoQuebrar(BlockEvent.BreakEvent event) {
        if (preso(event.getPlayer())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void aoUsarItem(PlayerInteractEvent.RightClickItem event) {
        if (preso(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void aoUsarBloco(PlayerInteractEvent.RightClickBlock event) {
        if (preso(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void aoBaterBloco(PlayerInteractEvent.LeftClickBlock event) {
        if (preso(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void aoInteragir(PlayerInteractEvent.EntityInteract event) {
        if (preso(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void aoSair(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) soltar(p, false);
        Estado estado = null;
        UUID dono = DONO_DO_CONTROLE.remove(event.getEntity().getUUID());
        if (dono != null) estado = CONTROLES.get(dono);
        if (estado != null) estado.alvos.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void aoDesligar(ServerStoppingEvent event) {
        CONTROLES.clear();
        DONO_DO_CONTROLE.clear();
        MOVIMENTO_DESLIGADO.clear();
    }
}
