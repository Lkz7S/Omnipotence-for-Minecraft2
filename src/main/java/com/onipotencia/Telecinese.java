package com.onipotencia;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Telecinese: com ela ligada, o botão de atacar pega o que você está olhando (criatura, item ou bloco) e ele flutua
 * na frente dos seus olhos, seguindo a sua mira com suavidade (balançando de leve, brilhando, com runas entrando nele
 * e um fio de energia saindo da sua mão). Clique de novo: arremessa. Agachado + clique: solta devagar.
 * Agachar segurando algo puxa para mais perto. "levantar tudo" ergue tudo em volta e faz girar em volta da mira.
 */
public final class Telecinese {
    private Telecinese() {}

    private static final class Segurando {
        final List<UUID> coisas = new ArrayList<>();
        double distancia = 6;
    }

    private static final Map<UUID, Segurando> ATIVOS = new HashMap<>();
    /** Coisas arremessadas: batem e machucam por alguns segundos. */
    private static final Map<UUID, Integer> ARREMESSADOS = new HashMap<>();
    private static final DustParticleOptions FIO = new DustParticleOptions(new Vector3f(0.62F, 0.35F, 1.0F), 0.9F);

    public static boolean ativa(Player p) {
        return ATIVOS.containsKey(p.getUUID());
    }

    // =====================================================================
    // Pedido
    // =====================================================================

    public static void comando(ServerPlayer p, Desejos.Pedido d) {
        if (!d.ligar() || d.tem(" parar", " pare ", " stop", " solt", " larg", " release", " drop")) {
            soltarTudo(p, false);
            ATIVOS.remove(p.getUUID());
            Poderes.sincronizarCliente(p);
            Desejos.ok(p, "telecinese_off");
            return;
        }
        Segurando s = ATIVOS.computeIfAbsent(p.getUUID(), u -> new Segurando());
        Poderes.sincronizarCliente(p);
        if (d.tem(" tudo", " todos", " todas", " everything", " all ", " todo ", " em volta", " around")) {
            int n = levantarTudo(p, s, d.numero(16));
            Desejos.ok(p, "telecinese_tudo", n);
            return;
        }
        Desejos.ok(p, "telecinese_on");
    }

    /** Clique de atacar com a telecinese ligada. */
    public static void clique(ServerPlayer p, boolean agachado) {
        Segurando s = ATIVOS.get(p.getUUID());
        if (s == null) return;
        p.swing(InteractionHand.MAIN_HAND, true);
        if (!s.coisas.isEmpty()) {
            soltarTudo(p, !agachado);
            return;
        }
        pegar(p, s);
    }

    // =====================================================================
    // Pegar, soltar, arremessar
    // =====================================================================

    private static boolean pode(ServerPlayer p, Entity e) {
        if (e == null || e == p || e.isRemoved() || e.isSpectator()) return false;
        if (Transcendencia.transcendente(e)) return false; // intangível / fora dos eventos: não se pega
        return !(e instanceof Player pl && pl.hasData(ModAttachments.ESTADO.get()) && ModAttachments.get(pl).onipotente());
    }

    private static void pegar(ServerPlayer p, Segurando s) {
        ServerLevel nivel = p.serverLevel();
        Entity alvo = Alvos.entidadeMirada(p, 64.0);
        if (!pode(p, alvo)) alvo = null;
        if (alvo == null) {
            HitResult hit = p.pick(64.0, 0.0F, false);
            if (hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK) {
                BlockPos pos = b.getBlockPos();
                BlockState st = nivel.getBlockState(pos);
                if (!st.isAir() && st.getDestroySpeed(nivel, pos) >= 0 && st.getRenderShape() == RenderShape.MODEL
                        && st.getFluidState().isEmpty()) {
                    FallingBlockEntity bloco = FallingBlockEntity.fall(nivel, pos, st);
                    bloco.setNoGravity(true);
                    bloco.setDeltaMovement(0, 0.15, 0);
                    alvo = bloco;
                }
            }
        }
        if (alvo == null) {
            p.displayClientMessage(Desejos.msg("telecinese_nada").withStyle(ChatFormatting.GRAY), true);
            return;
        }
        s.distancia = Math.max(2.5, Math.min(48.0, alvo.position().distanceTo(p.getEyePosition())));
        segurar(nivel, s, alvo);
        nivel.playSound(null, alvo.getX(), alvo.getY(), alvo.getZ(), SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.PLAYERS, 1.0F, 1.4F);
    }

    private static void segurar(ServerLevel nivel, Segurando s, Entity e) {
        if (s.coisas.contains(e.getUUID())) return;
        s.coisas.add(e.getUUID());
        e.setNoGravity(true);
        e.setGlowingTag(true);
        if (e instanceof Mob mob) mob.getNavigation().stop();
        nivel.sendParticles(ParticleTypes.REVERSE_PORTAL, e.getX(), e.getY() + e.getBbHeight() / 2, e.getZ(), 30,
                e.getBbWidth() / 2, e.getBbHeight() / 2, e.getBbWidth() / 2, 0.05);
    }

    private static int levantarTudo(ServerPlayer p, Segurando s, int raio) {
        ServerLevel nivel = p.serverLevel();
        double r = Math.max(4, Math.min(raio, 48));
        List<Entity> lista = nivel.getEntities(p, p.getBoundingBox().inflate(r), x -> pode(p, x));
        int n = 0;
        for (Entity e : lista) {
            if (n >= 60) break;
            segurar(nivel, s, e);
            n++;
        }
        s.distancia = 8;
        nivel.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 1.2F, 0.8F);
        return n;
    }

    private static void soltarTudo(ServerPlayer p, boolean arremessar) {
        Segurando s = ATIVOS.get(p.getUUID());
        if (s == null || s.coisas.isEmpty()) return;
        ServerLevel nivel = p.serverLevel();
        Vec3 olhar = p.getLookAngle();
        for (UUID id : s.coisas) {
            Entity e = nivel.getEntity(id);
            if (e == null) continue;
            e.setNoGravity(false);
            e.setGlowingTag(false);
            if (arremessar) {
                e.setDeltaMovement(olhar.scale(3.2).add(0, 0.15, 0));
                ARREMESSADOS.put(e.getUUID(), 60);
            } else {
                e.setDeltaMovement(e.getDeltaMovement().scale(0.2));
            }
            e.hurtMarked = true;
            e.resetFallDistance();
        }
        s.coisas.clear();
        if (arremessar) {
            nivel.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0F, 0.6F);
            nivel.sendParticles(ParticleTypes.SWEEP_ATTACK, p.getX() + olhar.x * 2, p.getEyeY() + olhar.y * 2,
                    p.getZ() + olhar.z * 2, 1, 0, 0, 0, 0);
        }
    }

    // =====================================================================
    // Tick: as coisas seguem a sua mira
    // =====================================================================

    @SubscribeEvent
    public static void aoTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (!ATIVOS.isEmpty()) {
            for (Iterator<Map.Entry<UUID, Segurando>> it = ATIVOS.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<UUID, Segurando> par = it.next();
                ServerPlayer p = server.getPlayerList().getPlayer(par.getKey());
                if (p == null) {
                    it.remove();
                    continue;
                }
                mover(p, par.getValue());
            }
        }
        if (!ARREMESSADOS.isEmpty()) impactos(server);
    }

    private static void mover(ServerPlayer p, Segurando s) {
        if (s.coisas.isEmpty()) return;
        ServerLevel nivel = p.serverLevel();
        if (p.isShiftKeyDown()) s.distancia = Math.max(2.5, s.distancia - 0.25); // agachado: puxa para perto
        Vec3 olho = p.getEyePosition();
        Vec3 olhar = p.getLookAngle();
        Vec3 direita = olhar.cross(new Vec3(0, 1, 0));
        direita = direita.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : direita.normalize();
        Vec3 cima = direita.cross(olhar).normalize();
        Vec3 mira = olho.add(olhar.scale(s.distancia));
        int total = s.coisas.size();
        long tempo = nivel.getGameTime();
        int i = 0;
        for (Iterator<UUID> it = s.coisas.iterator(); it.hasNext(); i++) {
            Entity e = nivel.getEntity(it.next());
            if (e == null || e.isRemoved() || (e instanceof LivingEntity v && !v.isAlive())) {
                it.remove();
                continue;
            }
            // vários: giram em volta da mira; um só: fica nela, balançando de leve
            Vec3 alvo = mira;
            if (total > 1) {
                double ang = (2 * Math.PI * i) / total + tempo * 0.05;
                double raio = 1.5 + total * 0.35;
                alvo = mira.add(direita.scale(Math.cos(ang) * raio)).add(cima.scale(Math.sin(ang) * raio));
            }
            alvo = alvo.add(0, Math.sin(tempo * 0.15 + i) * 0.15 - e.getBbHeight() / 2.0, 0);
            Vec3 falta = alvo.subtract(e.position());
            Vec3 desejada = falta.scale(0.35);
            if (desejada.lengthSqr() > 9.0) desejada = desejada.normalize().scale(3.0);
            Vec3 v = e.getDeltaMovement().scale(0.4).add(desejada.scale(0.6));
            e.setDeltaMovement(v);
            e.hurtMarked = true;
            e.resetFallDistance();
            e.setNoGravity(true);
            if (e instanceof FallingBlockEntity bloco) bloco.time = 1;
            if (e instanceof Mob mob) mob.getNavigation().stop();
            if (e instanceof LivingEntity vivo && !(e instanceof Player)) {
                vivo.setYRot(vivo.getYRot() + 4.0F);
                vivo.yBodyRot = vivo.getYRot();
                vivo.setYHeadRot(vivo.getYRot());
            }
            efeitos(nivel, p, e, olho, olhar);
        }
    }

    /** Runas entrando no objeto, faíscas e um fio de energia saindo da mão. */
    private static void efeitos(ServerLevel nivel, ServerPlayer p, Entity e, Vec3 olho, Vec3 olhar) {
        double cx = e.getX(), cy = e.getY() + e.getBbHeight() / 2, cz = e.getZ();
        double w = Math.max(0.6, e.getBbWidth());
        for (int k = 0; k < 3; k++) {
            double ox = (nivel.random.nextDouble() - 0.5) * w * 3, oy = (nivel.random.nextDouble() - 0.5) * w * 3;
            double oz = (nivel.random.nextDouble() - 0.5) * w * 3;
            // runas da mesa de encantamento: nascem em volta e entram no objeto
            nivel.sendParticles(ParticleTypes.ENCHANT, cx, cy, cz, 0, ox, oy, oz, 1.0);
        }
        if (nivel.getGameTime() % 3 == 0) {
            nivel.sendParticles(ParticleTypes.END_ROD, cx, cy, cz, 1, w / 2, e.getBbHeight() / 2, w / 2, 0.01);
        }
        if (nivel.getGameTime() % 2 == 0) {
            Vec3 mao = olho.add(olhar.scale(0.8)).add(0, -0.35, 0);
            Vec3 ate = new Vec3(cx, cy, cz);
            double dist = mao.distanceTo(ate);
            int passos = (int) Math.min(40, dist / 0.6);
            for (int k = 1; k < passos; k++) {
                Vec3 ponto = mao.lerp(ate, (double) k / passos);
                nivel.sendParticles(FIO, ponto.x, ponto.y, ponto.z, 1, 0.02, 0.02, 0.02, 0);
            }
        }
    }

    /** O que foi arremessado machuca quem acerta e o que bate. */
    private static void impactos(MinecraftServer server) {
        for (Iterator<Map.Entry<UUID, Integer>> it = ARREMESSADOS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Integer> par = it.next();
            Entity e = null;
            for (ServerLevel nivel : server.getAllLevels()) {
                e = nivel.getEntity(par.getKey());
                if (e != null) break;
            }
            int resta = par.getValue() - 1;
            if (e == null || e.isRemoved() || resta <= 0) {
                it.remove();
                continue;
            }
            par.setValue(resta);
            double vel = e.getDeltaMovement().length();
            if (vel < 0.6 || !(e.level() instanceof ServerLevel nivel)) continue;
            AABB caixa = e.getBoundingBox().inflate(0.4);
            boolean bateu = e.horizontalCollision || e.verticalCollision;
            for (Entity outro : nivel.getEntities(e, caixa, x -> x instanceof LivingEntity && x.isAlive())) {
                if (outro instanceof Player pl && pl.hasData(ModAttachments.ESTADO.get()) && ModAttachments.get(pl).onipotente()) continue;
                outro.hurt(nivel.damageSources().flyIntoWall(), (float) (vel * 7));
                outro.setDeltaMovement(outro.getDeltaMovement().add(e.getDeltaMovement().scale(0.6)));
                outro.hurtMarked = true;
                bateu = true;
            }
            if (bateu) {
                if (e instanceof LivingEntity vivo) vivo.hurt(nivel.damageSources().flyIntoWall(), (float) (vel * 6));
                nivel.sendParticles(ParticleTypes.EXPLOSION, e.getX(), e.getY() + e.getBbHeight() / 2, e.getZ(), 1, 0, 0, 0, 0);
                nivel.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.6F, 0.6F);
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void aoSair(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) soltarTudo(p, false);
        ATIVOS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void aoDesligar(ServerStoppingEvent event) {
        ATIVOS.clear();
        ARREMESSADOS.clear();
    }
}
