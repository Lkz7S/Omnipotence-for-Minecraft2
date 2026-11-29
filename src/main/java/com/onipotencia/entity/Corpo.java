package com.onipotencia.entity;

import com.onipotencia.Controle;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;

/**
 * Um clone (corpo extra) do Onipotente. Tem a aparência do dono, segue, defende, ataca e pode ser trocado com ele.
 * O "corpo poderoso" é um clone com vida, força, armadura e tamanho muito maiores.
 */
public class Corpo extends PathfinderMob {
    private static final EntityDataAccessor<Optional<UUID>> DONO =
            SynchedEntityData.defineId(Corpo.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Boolean> PODEROSO =
            SynchedEntityData.defineId(Corpo.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> NUMERO =
            SynchedEntityData.defineId(Corpo.class, EntityDataSerializers.INT);

    public enum Modo { SEGUIR, PARADO, ATACAR, LIVRE }

    private Modo modo = Modo.SEGUIR;

    public Corpo(EntityType<? extends Corpo> tipo, Level level) {
        super(tipo, level);
        this.setPersistenceRequired();
        for (EquipmentSlot slot : EquipmentSlot.values()) this.setDropChance(slot, 0.0F);
    }

    public static AttributeSupplier.Builder atributos() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.MOVEMENT_SPEED, 0.32)
                .add(Attributes.FOLLOW_RANGE, 48.0)
                .add(Attributes.ARMOR, 2.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder construtor) {
        super.defineSynchedData(construtor);
        construtor.define(DONO, Optional.empty());
        construtor.define(PODEROSO, false);
        construtor.define(NUMERO, 0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.3, true));
        this.goalSelector.addGoal(2, new SeguirDonoGoal(this));
        this.goalSelector.addGoal(5, new PassearGoal(this));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this, Corpo.class));
        this.targetSelector.addGoal(2, new DefenderDonoGoal(this));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Mob.class, 10, true, false,
                e -> e instanceof Enemy && !(e instanceof Creeper) && this.cacando(e)));
    }

    private boolean cacando(LivingEntity e) {
        if (modo == Modo.ATACAR) return true;
        return modo == Modo.SEGUIR && e.distanceToSqr(this) < 12.0 * 12.0;
    }

    // ---------------- Dono, tipo, número, modo ----------------

    public UUID getDono() {
        return this.entityData.get(DONO).orElse(null);
    }

    public void definirDono(UUID dono) {
        this.entityData.set(DONO, Optional.ofNullable(dono));
    }

    public Player getDonoJogador() {
        UUID u = getDono();
        return u == null ? null : this.level().getPlayerByUUID(u);
    }

    public boolean ehDono(LivingEntity e) {
        UUID u = getDono();
        return u != null && e instanceof Player && u.equals(e.getUUID());
    }

    public boolean mesmoDono(Corpo outro) {
        UUID u = getDono();
        return u != null && u.equals(outro.getDono());
    }

    public boolean isPoderoso() {
        return this.entityData.get(PODEROSO);
    }

    public int getNumero() {
        return this.entityData.get(NUMERO);
    }

    public void setNumero(int n) {
        this.entityData.set(NUMERO, n);
    }

    public Modo getModo() {
        return modo;
    }

    public void setModo(Modo novo) {
        this.modo = novo;
        if (novo == Modo.PARADO) {
            this.setTarget(null);
            this.getNavigation().stop();
        }
    }

    /** Corpo poderoso: vida 1000, dano 500, armadura máxima, mais rápido e maior. */
    public void definirPoderoso(boolean sim) {
        this.entityData.set(PODEROSO, sim);
        base(Attributes.MAX_HEALTH, sim ? 1000.0 : 20.0);
        base(Attributes.ATTACK_DAMAGE, sim ? 500.0 : 4.0);
        base(Attributes.MOVEMENT_SPEED, sim ? 0.45 : 0.32);
        base(Attributes.ARMOR, sim ? 30.0 : 2.0);
        base(Attributes.ARMOR_TOUGHNESS, sim ? 20.0 : 0.0);
        base(Attributes.KNOCKBACK_RESISTANCE, sim ? 1.0 : 0.0);
        base(Attributes.SCALE, sim ? 1.25 : 1.0);
        base(Attributes.STEP_HEIGHT, sim ? 1.25 : 0.6);
        base(Attributes.SAFE_FALL_DISTANCE, sim ? 1000.0 : 3.0);
        base(Attributes.ATTACK_KNOCKBACK, sim ? 3.0 : 0.0);
        base(Attributes.FOLLOW_RANGE, sim ? 64.0 : 48.0);
        this.setHealth(this.getMaxHealth());
    }

    private void base(Holder<Attribute> atributo, double valor) {
        AttributeInstance a = this.getAttribute(atributo);
        if (a != null) a.setBaseValue(valor);
    }

    public void atualizarNome(String nomeDono) {
        Component nome = isPoderoso()
                ? Component.translatable("onipotencia.corpo.poderoso", nomeDono, getNumero()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                : Component.translatable("onipotencia.corpo.clone", nomeDono, getNumero()).withStyle(ChatFormatting.LIGHT_PURPLE);
        this.setCustomName(nome);
        this.setCustomNameVisible(true);
    }

    public void teleportarPerto(Player dono) {
        double ang = this.random.nextDouble() * Math.PI * 2.0;
        this.teleportTo(dono.getX() + Math.cos(ang) * 2.0, dono.getY(), dono.getZ() + Math.sin(ang) * 2.0);
        this.getNavigation().stop();
    }

    // ---------------- Regras ----------------

    /** Nunca ataca o dono nem os outros corpos dele; parado, não ataca ninguém (a não ser que você esteja controlando). */
    @Override
    public void setTarget(LivingEntity alvo) {
        if (alvo != null) {
            if (ehDono(alvo)) return;
            if (alvo instanceof Corpo c && mesmoDono(c)) return;
            if (modo == Modo.PARADO && !Controle.controlado(this)) return;
        }
        super.setTarget(alvo);
    }

    @Override
    public boolean removeWhenFarAway(double distancia) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        UUID dono = getDono();
        if (dono != null) tag.putUUID("Dono", dono);
        tag.putBoolean("Poderoso", isPoderoso());
        tag.putInt("Numero", getNumero());
        tag.putString("Modo", modo.name());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Dono")) definirDono(tag.getUUID("Dono"));
        this.entityData.set(PODEROSO, tag.getBoolean("Poderoso"));
        setNumero(tag.getInt("Numero"));
        try {
            this.modo = Modo.valueOf(tag.getString("Modo"));
        } catch (IllegalArgumentException e) {
            this.modo = Modo.SEGUIR;
        }
    }

    // ---------------- Metas ----------------

    /** Segue o dono; se ficar longe demais, aparece do lado dele. */
    static class SeguirDonoGoal extends Goal {
        private final Corpo corpo;
        private int recalcular;

        SeguirDonoGoal(Corpo corpo) {
            this.corpo = corpo;
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            Player dono = corpo.getDonoJogador();
            return corpo.modo == Modo.SEGUIR && dono != null && !dono.isSpectator()
                    && corpo.getTarget() == null && corpo.distanceToSqr(dono) > 25.0;
        }

        @Override
        public boolean canContinueToUse() {
            Player dono = corpo.getDonoJogador();
            return corpo.modo == Modo.SEGUIR && dono != null && corpo.getTarget() == null && corpo.distanceToSqr(dono) > 6.0;
        }

        @Override
        public void start() {
            recalcular = 0;
        }

        @Override
        public void stop() {
            corpo.getNavigation().stop();
        }

        @Override
        public void tick() {
            Player dono = corpo.getDonoJogador();
            if (dono == null) return;
            corpo.getLookControl().setLookAt(dono, 10.0F, (float) corpo.getMaxHeadXRot());
            if (--recalcular > 0) return;
            recalcular = 10;
            if (corpo.distanceToSqr(dono) > 32.0 * 32.0) {
                corpo.teleportarPerto(dono);
                return;
            }
            corpo.getNavigation().moveTo(dono, 1.25);
        }
    }

    /** No modo livre, passeia por aí. */
    static class PassearGoal extends WaterAvoidingRandomStrollGoal {
        private final Corpo corpo;

        PassearGoal(Corpo corpo) {
            super(corpo, 0.8);
            this.corpo = corpo;
        }

        @Override
        public boolean canUse() {
            return corpo.modo == Modo.LIVRE && super.canUse();
        }
    }

    /** Ataca quem machucou o dono, ou quem o dono atacou. */
    static class DefenderDonoGoal extends Goal {
        private final Corpo corpo;
        private LivingEntity alvo;

        DefenderDonoGoal(Corpo corpo) {
            this.corpo = corpo;
            this.setFlags(EnumSet.of(Goal.Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            if (corpo.modo == Modo.PARADO) return false;
            Player dono = corpo.getDonoJogador();
            if (dono == null) return false;
            LivingEntity a = dono.getLastHurtByMob();
            if (a != null && dono.tickCount - dono.getLastHurtByMobTimestamp() < 100 && valido(a)) {
                alvo = a;
                return true;
            }
            LivingEntity b = dono.getLastHurtMob();
            if (b != null && dono.tickCount - dono.getLastHurtMobTimestamp() < 100 && valido(b)) {
                alvo = b;
                return true;
            }
            return false;
        }

        private boolean valido(LivingEntity e) {
            return e.isAlive() && e != corpo && !corpo.ehDono(e) && !(e instanceof Corpo c && c.mesmoDono(corpo))
                    && e.level() == corpo.level();
        }

        @Override
        public void start() {
            corpo.setTarget(alvo);
        }

        @Override
        public boolean canContinueToUse() {
            return false;
        }
    }
}
