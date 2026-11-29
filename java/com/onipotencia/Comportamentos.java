package com.onipotencia;

import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Muda o comportamento das criaturas:
 * - PACÍFICO: não ataca ninguém, nem explode (creeper), nem causa dano.
 * - HOSTIL:   ataca jogadores (até ovelhas, vacas, aldeões...).
 * - NEUTRO:   só revida se apanhar.
 * Vale para uma criatura (salvo nela) ou para a espécie inteira (salvo no mundo, inclusive para as que nascerem depois).
 */
public final class Comportamentos {
    private static final Logger LOGGER = LogUtils.getLogger();

    public enum Tipo { PACIFICO, HOSTIL, NEUTRO }

    public static final String TAG = "onipotencia_comportamento";

    /** O que foi tirado/colocado em cada mob, para poder desfazer. */
    private record Mudancas(Tipo tipo, List<WrappedGoal> tiradosAlvo, List<Goal> postosAlvo, List<Goal> postosAcao) {}

    private static final Map<Mob, Mudancas> MUDANCAS = new WeakHashMap<>();
    /** Ataque que o controle (cursor) deu para mobs que não sabem atacar. */
    private static final Map<Mob, Goal> ATAQUE_EXTRA = new WeakHashMap<>();

    private static Field campoAcoes;
    private static Field campoAlvos;
    private static boolean reflexaoFalhou = false;

    private Comportamentos() {}

    // =====================================================================
    // Acesso às metas (goalSelector/targetSelector são protegidos no jogo)
    // =====================================================================

    private static boolean prepararReflexao() {
        if (campoAcoes != null) return true;
        if (reflexaoFalhou) return false;
        try {
            Field acoes = Mob.class.getDeclaredField("goalSelector");
            Field alvos = Mob.class.getDeclaredField("targetSelector");
            acoes.setAccessible(true);
            alvos.setAccessible(true);
            campoAcoes = acoes;
            campoAlvos = alvos;
            return true;
        } catch (Throwable t) {
            reflexaoFalhou = true;
            LOGGER.error("[Onipotencia] Não consegui acessar a IA dos mobs", t);
            return false;
        }
    }

    public static boolean reflexaoOk() {
        return prepararReflexao();
    }

    /** O seletor de ações (goalSelector) ou de alvos (targetSelector) do mob, ou null. */
    public static GoalSelector seletor(Mob mob, boolean alvos) {
        if (!prepararReflexao()) return null;
        try {
            return (GoalSelector) (alvos ? campoAlvos : campoAcoes).get(mob);
        } catch (Throwable t) {
            return null;
        }
    }

    public static Tipo tipoDe(Mob mob) {
        Mudancas m = MUDANCAS.get(mob);
        return m == null ? null : m.tipo();
    }

    public static Tipo ler(String nome) {
        if (nome == null || nome.isEmpty()) return null;
        try {
            return Tipo.valueOf(nome);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // =====================================================================
    // Mudar / desfazer
    // =====================================================================

    /** Muda o comportamento de um mob. lembrar = salva nele (continua depois de sair e voltar ao mundo). */
    public static void definir(Mob mob, Tipo tipo, boolean lembrar) {
        restaurarMetas(mob);
        GoalSelector alvos = seletor(mob, true);
        GoalSelector acoes = seletor(mob, false);
        List<WrappedGoal> tirados = new ArrayList<>();
        List<Goal> postosAlvo = new ArrayList<>();
        List<Goal> postosAcao = new ArrayList<>();
        if (alvos != null && acoes != null) {
            for (WrappedGoal w : new ArrayList<>(alvos.getAvailableGoals())) {
                boolean tirar = tipo == Tipo.PACIFICO || (tipo == Tipo.NEUTRO && !(w.getGoal() instanceof HurtByTargetGoal));
                if (tirar) tirados.add(w);
            }
            for (WrappedGoal w : tirados) alvos.removeGoal(w.getGoal());
            if (tipo == Tipo.HOSTIL) {
                Goal caca = new NearestAttackableTargetGoal<>(mob, Player.class, true);
                alvos.addGoal(1, caca);
                postosAlvo.add(caca);
            }
            if (tipo != Tipo.PACIFICO && precisaDeAtaque(mob)) {
                Goal ataque = new AtacarGoal(mob);
                acoes.addGoal(0, ataque);
                postosAcao.add(ataque);
            }
        }
        MUDANCAS.put(mob, new Mudancas(tipo, tirados, postosAlvo, postosAcao));
        if (tipo != Tipo.HOSTIL) {
            mob.setTarget(null);
            esquecerAlvo(mob);
        }
        if (lembrar) mob.getPersistentData().putString(TAG, tipo.name());
    }

    /** Volta ao comportamento original do jogo. */
    public static void normal(Mob mob) {
        restaurarMetas(mob);
        mob.getPersistentData().remove(TAG);
    }

    private static void restaurarMetas(Mob mob) {
        Mudancas m = MUDANCAS.remove(mob);
        if (m == null) return;
        GoalSelector alvos = seletor(mob, true);
        GoalSelector acoes = seletor(mob, false);
        if (alvos == null || acoes == null) return;
        for (Goal g : m.postosAlvo()) alvos.removeGoal(g);
        for (Goal g : m.postosAcao()) acoes.removeGoal(g);
        for (WrappedGoal w : m.tiradosAlvo()) alvos.addGoal(w.getPriority(), w.getGoal());
        mob.setTarget(null);
    }

    /** Mobs que não são monstros (ovelha, vaca, aldeão, golem...) ganham um ataque corpo a corpo. */
    private static boolean precisaDeAtaque(Mob mob) {
        return !(mob instanceof Enemy);
    }

    /** Usado pelo controle: garante que o mob consiga atacar o alvo que você mandar. */
    public static void garantirAtaque(Mob mob) {
        if (!precisaDeAtaque(mob) || ATAQUE_EXTRA.containsKey(mob)) return;
        Mudancas m = MUDANCAS.get(mob);
        if (m != null && !m.postosAcao().isEmpty()) return;
        GoalSelector acoes = seletor(mob, false);
        if (acoes == null) return;
        Goal ataque = new AtacarGoal(mob);
        acoes.addGoal(0, ataque);
        ATAQUE_EXTRA.put(mob, ataque);
    }

    public static void tirarAtaqueExtra(Mob mob) {
        Goal g = ATAQUE_EXTRA.remove(mob);
        GoalSelector acoes = seletor(mob, false);
        if (g != null && acoes != null) acoes.removeGoal(g);
    }

    private static void esquecerAlvo(Mob mob) {
        mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
        mob.getBrain().eraseMemory(MemoryModuleType.ANGRY_AT);
    }

    /** Espécie inteira: salva a regra e muda todas as que já estão carregadas. tipo null = volta ao normal. */
    public static int aplicarEspecie(MinecraftServer server, EntityType<?> tipo, Tipo novo) {
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(tipo).toString();
        MundoOnipotente mundo = MundoOnipotente.get(server);
        if (novo == null) mundo.comportamentos.remove(id);
        else mundo.comportamentos.put(id, novo.name());
        mundo.setDirty();
        int n = 0;
        for (ServerLevel nivel : server.getAllLevels()) {
            List<Mob> mobs = new ArrayList<>();
            for (Entity e : nivel.getAllEntities()) {
                if (e.getType() == tipo && e instanceof Mob m && m.isAlive()) mobs.add(m);
            }
            for (Mob m : mobs) {
                if (novo == null) normal(m);
                else definir(m, novo, false);
                n++;
            }
        }
        return n;
    }

    /** Tira todas as regras de espécie. */
    public static int limparEspecies(MinecraftServer server) {
        MundoOnipotente mundo = MundoOnipotente.get(server);
        int n = mundo.comportamentos.size();
        mundo.comportamentos.clear();
        mundo.setDirty();
        for (Mob m : new ArrayList<>(MUDANCAS.keySet())) {
            if (m != null && !m.getPersistentData().contains(TAG)) restaurarMetas(m);
        }
        return n;
    }

    public static double danoDe(Mob mob) {
        AttributeInstance a = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (a != null) return Math.max(1.0, a.getValue());
        return 2.0 + mob.getMaxHealth() / 5.0;
    }

    // =====================================================================
    // Ataque simples para quem não sabe atacar (ovelha hostil, vaca neutra...)
    // =====================================================================

    public static class AtacarGoal extends Goal {
        private final Mob mob;
        private int espera;
        private int recalcular;

        public AtacarGoal(Mob mob) {
            this.mob = mob;
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity alvo = mob.getTarget();
            if (alvo == null || !alvo.isAlive()) return false;
            return !(alvo instanceof Player pl && (pl.isCreative() || pl.isSpectator()));
        }

        @Override
        public boolean canContinueToUse() {
            LivingEntity alvo = mob.getTarget();
            return canUse() && alvo != null && mob.distanceToSqr(alvo) < 64.0 * 64.0;
        }

        @Override
        public void start() {
            espera = 0;
            recalcular = 0;
        }

        @Override
        public void stop() {
            mob.getNavigation().stop();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            LivingEntity alvo = mob.getTarget();
            if (alvo == null) return;
            mob.getLookControl().setLookAt(alvo, 30.0F, 30.0F);
            if (--recalcular <= 0) {
                recalcular = 8;
                mob.getNavigation().moveTo(alvo, 1.25);
            }
            if (espera > 0) espera--;
            if (espera <= 0 && mob.isWithinMeleeAttackRange(alvo) && mob.getSensing().hasLineOfSight(alvo)) {
                espera = 20;
                mob.swing(InteractionHand.MAIN_HAND);
                alvo.hurt(mob.damageSources().mobAttack(mob), (float) danoDe(mob));
            }
        }
    }

    // =====================================================================
    // Eventos
    // =====================================================================

    /** Reaplica ao carregar: o comportamento salvo no mob, ou a regra da espécie. */
    @SubscribeEvent
    public static void aoEntrar(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Mob mob)) return;
        Tipo tipo = ler(mob.getPersistentData().getString(TAG));
        if (tipo == null) {
            MinecraftServer server = mob.getServer();
            if (server == null) return;
            String regra = MundoOnipotente.get(server).comportamentos.get(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString());
            tipo = ler(regra);
        }
        if (tipo != null) definir(mob, tipo, false);
    }

    /** Pacíficos esquecem qualquer alvo (inclusive os de mobs com "cérebro", como piglins e warden). */
    @SubscribeEvent
    public static void aoTick(ServerTickEvent.Post event) {
        if (MUDANCAS.isEmpty()) return;
        for (Map.Entry<Mob, Mudancas> e : new ArrayList<>(MUDANCAS.entrySet())) {
            Mob mob = e.getKey();
            if (mob == null) continue;
            if (mob.isRemoved()) {
                MUDANCAS.remove(mob);
                continue;
            }
            if (e.getValue().tipo() == Tipo.PACIFICO) {
                if (mob.getTarget() != null) mob.setTarget(null);
                esquecerAlvo(mob);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void aoDano(LivingIncomingDamageEvent event) {
        Entity atacante = event.getSource().getEntity();
        if (atacante instanceof Mob m && tipoDe(m) == Tipo.PACIFICO) {
            event.setCanceled(true);
            return;
        }
        LivingEntity vitima = event.getEntity();
        if (vitima.level().isClientSide()) return;
        if (vitima instanceof Mob mv && tipoDe(mv) == Tipo.NEUTRO && atacante instanceof LivingEntity la && la != mv) {
            mv.setTarget(la);
            mv.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, la);
        }
    }

    @SubscribeEvent
    public static void aoExplodir(ExplosionEvent.Start event) {
        Entity fonte = event.getExplosion().getDirectSourceEntity();
        if (fonte instanceof Mob m && tipoDe(m) == Tipo.PACIFICO) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void aoDesligar(ServerStoppingEvent event) {
        MUDANCAS.clear();
        ATAQUE_EXTRA.clear();
    }
}
