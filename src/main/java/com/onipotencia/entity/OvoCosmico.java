package com.onipotencia.entity;

import com.onipotencia.ModEntities;
import com.onipotencia.ModItems;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * O ovo cósmico da Galinha Cósmica: se acerta alguém, o dano é a vida da galinha; se erra (bate no chão ou numa parede),
 * nasce ali uma Galinha Corrompida. O ovo-buraco vira um buraco negro onde cair.
 */
public class OvoCosmico extends ThrowableItemProjectile {
    private static final EntityDataAccessor<Boolean> BURACO = SynchedEntityData.defineId(OvoCosmico.class, EntityDataSerializers.BOOLEAN);
    private boolean acertou = false;

    public OvoCosmico(EntityType<? extends OvoCosmico> tipo, Level level) {
        super(tipo, level);
    }

    public OvoCosmico(Level level, LivingEntity dono) {
        super(ModEntities.OVO_COSMICO.get(), dono, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder construtor) {
        super.defineSynchedData(construtor);
        construtor.define(BURACO, false);
    }

    public void setBuraco(boolean b) {
        this.entityData.set(BURACO, b);
    }

    public boolean buraco() {
        return this.entityData.get(BURACO);
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.OVO_COSMICO.get();
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            this.level().addParticle(buraco() ? ParticleTypes.SQUID_INK : ParticleTypes.END_ROD, getX(), getY(), getZ(), 0, 0, 0);
            if (this.random.nextBoolean()) this.level().addParticle(ParticleTypes.PORTAL, getX(), getY(), getZ(), 0, 0, 0);
        } else if (this.tickCount > 400) {
            this.discard();
        }
    }

    @Override
    protected boolean canHitEntity(Entity e) {
        return super.canHitEntity(e) && e != this.getOwner() && !ChefeCosmico.aliado(e);
    }

    @Override
    protected void onHitEntity(EntityHitResult r) {
        super.onHitEntity(r);
        Entity e = r.getEntity();
        Entity dono = this.getOwner();
        float dano = dono instanceof GalinhaCosmica g ? g.danoDoOvo() : 1.0E27F;
        e.hurt(this.damageSources().thrown(this, dono), dano);
        acertou = true;
    }

    @Override
    protected void onHit(HitResult r) {
        super.onHit(r);
        if (!(this.level() instanceof ServerLevel n) || this.isRemoved()) return;
        Vec3 p = r.getLocation();
        n.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 30, 0.3, 0.3, 0.3, 0.25);
        n.sendParticles(ParticleTypes.FLASH, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        n.playSound(null, p.x, p.y, p.z, SoundEvents.TURTLE_EGG_BREAK, SoundSource.HOSTILE, 1.5F, 0.6F);
        if (buraco()) {
            if (this.getOwner() instanceof GalinhaCosmica g && g.isAlive()) g.buracoNoOvo(n, p);
        } else if (!acertou && r.getType() == HitResult.Type.BLOCK) {
            int perto = n.getEntitiesOfClass(GalinhaCorrompida.class, this.getBoundingBox().inflate(64.0)).size();
            if (perto < 16) {
                GalinhaCorrompida c = ModEntities.GALINHA_CORROMPIDA.get().create(n);
                if (c != null) {
                    c.moveTo(p.x, p.y + 0.1, p.z, this.random.nextFloat() * 360, 0);
                    n.addFreshEntity(c);
                    n.sendParticles(ParticleTypes.SMOKE, p.x, p.y + 0.3, p.z, 20, 0.3, 0.3, 0.3, 0.02);
                    n.playSound(null, p.x, p.y, p.z, SoundEvents.CHICKEN_EGG, SoundSource.HOSTILE, 1.5F, 0.4F);
                }
            }
        }
        this.discard();
    }
}
