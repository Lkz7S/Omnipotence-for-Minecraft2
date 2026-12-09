package com.onipotencia.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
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
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A Galinha Corrompida: nasce dos ovos cósmicos que erram. Vermelho-escuro e preto, olhos vermelhos acesos, com bem mais
 * vida que uma galinha (60), rápida, e sai bicando o jogador.
 */
public class GalinhaCorrompida extends Monster implements AliadoCosmico {
    public float asa, velAsa, asaO, velAsaO, batendo = 1.0F;

    public GalinhaCorrompida(EntityType<? extends GalinhaCorrompida> tipo, Level level) {
        super(tipo, level);
        this.xpReward = 5;
    }

    public static AttributeSupplier.Builder atributos() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 60.0)
                .add(Attributes.ATTACK_DAMAGE, 6.0)
                .add(Attributes.MOVEMENT_SPEED, 0.34)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.4, true));
        this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 1.0));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 2, true, false,
                e -> !ChefeCosmico.aliado(e) && !((Player) e).isCreative() && !e.isSpectator()));
    }

    @Override
    public void setTarget(LivingEntity alvo) {
        if (alvo != null && ChefeCosmico.aliado(alvo)) return;
        super.setTarget(alvo);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        Vec3 v = this.getDeltaMovement();
        if (!this.onGround() && v.y < 0.0) this.setDeltaMovement(v.multiply(1.0, 0.6, 1.0));
        if (this.level().isClientSide()) {
            asaO = asa;
            velAsaO = velAsa;
            velAsa += (this.onGround() ? -1.0F : 4.0F) * 0.3F;
            velAsa = Mth.clamp(velAsa, 0.0F, 1.0F);
            if (!this.onGround() && batendo < 1.0F) batendo = 1.0F;
            batendo *= 0.9F;
            asa += batendo * 2.0F;
            if (this.random.nextInt(6) == 0) {
                this.level().addParticle(ParticleTypes.SMOKE, getX(), getY() + 0.5, getZ(), 0, 0.02, 0);
            }
        }
    }

    @Override
    public boolean hurt(DamageSource fonte, float dano) {
        if (fonte.getEntity() != null && ChefeCosmico.aliado(fonte.getEntity())) return false;
        return super.hurt(fonte, dano);
    }

    @Override
    public boolean causeFallDamage(float d, float m, DamageSource f) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.CHICKEN_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource fonte) {
        return SoundEvents.CHICKEN_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.CHICKEN_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 0.6F;
    }
}
