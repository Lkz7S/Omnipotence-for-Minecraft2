package com.onipotencia.entity;

import com.onipotencia.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Os servos humanos dos cósmicos (do tamanho de um jogador):
 * - o Herobrine normal (que o Herobrine Cósmico invoca): olhos brancos acesos, rápido, forte, e de vez em quando some
 *   e aparece atrás do alvo;
 * - o Steve (que o Steve Cósmico invoca, dois a cada dois minutos).
 * Caçam jogadores e mobs, e nunca atacam os cósmicos nem os outros servos.
 */
public class ServoHumano extends Monster implements AliadoCosmico {
    private int proximoSalto = 80;

    public ServoHumano(EntityType<? extends ServoHumano> tipo, Level level) {
        super(tipo, level);
        this.xpReward = 20;
    }

    public boolean herobrine() {
        return this.getType() == ModEntities.HEROBRINE_NORMAL.get();
    }

    public static AttributeSupplier.Builder atributosHerobrine() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 300.0)
                .add(Attributes.ATTACK_DAMAGE, 30.0)
                .add(Attributes.MOVEMENT_SPEED, 0.38)
                .add(Attributes.FOLLOW_RANGE, 64.0)
                .add(Attributes.ARMOR, 12.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.6);
    }

    public static AttributeSupplier.Builder atributosSteve() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 120.0)
                .add(Attributes.ATTACK_DAMAGE, 14.0)
                .add(Attributes.MOVEMENT_SPEED, 0.32)
                .add(Attributes.FOLLOW_RANGE, 48.0)
                .add(Attributes.ARMOR, 6.0);
    }

    private boolean alvoValido(LivingEntity e) {
        if (ChefeCosmico.aliado(e) || e instanceof ArmorStand) return false;
        return !(e instanceof Player p) || (!p.isCreative() && !p.isSpectator());
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.25, true));
        this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.9));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this).setAlertOthers());
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 5, true, false, this::alvoValido));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false, this::alvoValido));
    }

    @Override
    public void setTarget(LivingEntity alvo) {
        if (alvo != null && !alvoValido(alvo)) return;
        super.setTarget(alvo);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (this.level().isClientSide()) {
            if (herobrine() && this.random.nextInt(4) == 0) {
                this.level().addParticle(ParticleTypes.END_ROD, getX() + (random.nextDouble() - 0.5), getEyeY(), getZ() + (random.nextDouble() - 0.5), 0, 0.01, 0);
            }
            return;
        }
        if (!herobrine() || !(this.level() instanceof ServerLevel n)) return;
        LivingEntity alvo = this.getTarget();
        if (alvo != null && --proximoSalto <= 0) {
            proximoSalto = 60 + this.random.nextInt(60);
            if (alvo.distanceTo(this) > 4) {
                Vec3 atras = alvo.position().subtract(alvo.getLookAngle().multiply(1, 0, 1).normalize().scale(2.0));
                n.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1, getZ(), 30, 0.3, 0.8, 0.3, 0.02);
                if (this.randomTeleport(atras.x, alvo.getY(), atras.z, false)) {
                    this.playSound(SoundEvents.ENDERMAN_TELEPORT, 1.0F, 0.5F);
                    n.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1, getZ(), 30, 0.3, 0.8, 0.3, 0.02);
                }
            }
        }
    }

    @Override
    public boolean hurt(DamageSource fonte, float dano) {
        if (fonte.getEntity() != null && ChefeCosmico.aliado(fonte.getEntity())) return false;
        return super.hurt(fonte, dano);
    }

    @Override
    public boolean fireImmune() {
        return herobrine();
    }

    @Override
    protected boolean isSunBurnTick() {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return herobrine() ? null : SoundEvents.PLAYER_BREATH;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource fonte) {
        return SoundEvents.PLAYER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PLAYER_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return herobrine() ? 0.6F : 1.0F;
    }
}
