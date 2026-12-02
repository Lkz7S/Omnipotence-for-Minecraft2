package com.onipotencia.entity;

import com.onipotencia.Meteoros;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.UUID;

/**
 * Meteoro: uma rocha incandescente que cai do céu com rastro de fogo.
 * Ao tocar o chão: cratera, núcleo de rocha derretida e um incêndio que se espalha pela área escolhida.
 */
public class Meteoro extends Entity {
    private static final EntityDataAccessor<Float> RAIO =
            SynchedEntityData.defineId(Meteoro.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Vector3f> VEL =
            SynchedEntityData.defineId(Meteoro.class, EntityDataSerializers.VECTOR3);

    private double area = 200;
    /** O raio da cratera (0 = o padrão para o tamanho). */
    private double destruicao = 0;
    private UUID dono;

    public Meteoro(EntityType<? extends Meteoro> tipo, Level nivel) {
        super(tipo, nivel);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder construtor) {
        construtor.define(RAIO, 6.0F);
        construtor.define(VEL, new Vector3f(0, -2, 0));
    }

    public float raio() {
        return this.entityData.get(RAIO);
    }

    public Vec3 velocidade() {
        Vector3f v = this.entityData.get(VEL);
        return new Vec3(v.x, v.y, v.z);
    }

    public void configurar(double raio, double area, double destruicao, Vec3 velocidade, UUID dono) {
        this.entityData.set(RAIO, (float) Math.max(0.5, Math.min(raio, 100.0)));
        this.destruicao = destruicao;
        this.entityData.set(VEL, new Vector3f((float) velocidade.x, (float) velocidade.y, (float) velocidade.z));
        this.area = area;
        this.dono = dono;
    }

    public double area() {
        return area;
    }

    public double destruicao() {
        return destruicao;
    }

    public UUID dono() {
        return dono;
    }

    @Override
    public void tick() {
        super.tick();
        Vec3 v = velocidade();
        if (this.level() instanceof ServerLevel nivel) {
            Vec3 batida = procurarChao(nivel, v);
            if (batida != null) {
                Meteoros.impacto(nivel, this, batida);
                this.discard();
                return;
            }
            // acelera caindo (até ~90 blocos por segundo)
            double vel = v.length();
            if (vel < 4.5) {
                v = v.scale(1.015);
                this.entityData.set(VEL, new Vector3f((float) v.x, (float) v.y, (float) v.z));
            }
            if (this.tickCount % 12 == 0) {
                nivel.playSound(null, getX(), getY(), getZ(), SoundEvents.FIRECHARGE_USE, SoundSource.HOSTILE,
                        Math.min(16.0F, 3.0F + raio()), 0.35F);
            }
            if (this.tickCount > 1200) this.discard(); // perdido no céu
            this.setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
        } else {
            rastro(v);
        }
    }

    /** Olha o caminho deste tick: se encostar em algum bloco (ou água), é ali que bate. */
    private Vec3 procurarChao(ServerLevel nivel, Vec3 v) {
        double passo = v.length();
        if (passo < 1.0E-4) return null;
        Vec3 dir = v.scale(1.0 / passo);
        double r = raio();
        Vec3 frente = position().add(dir.scale(r * 0.85));
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (double t = 0; t <= passo + 0.5; t += 0.75) {
            Vec3 p = frente.add(dir.scale(t));
            if (p.y < nivel.getMinBuildHeight()) return new Vec3(p.x, nivel.getMinBuildHeight(), p.z);
            m.set(p.x, p.y, p.z);
            if (!nivel.hasChunkAt(m)) continue;
            BlockState s = nivel.getBlockState(m);
            if (!s.isAir()) return p;
        }
        return null;
    }

    /** Fogo, lava e fumaça saindo de trás (só no cliente). */
    private void rastro(Vec3 v) {
        float r = raio();
        Vec3 tras = v.lengthSqr() > 1.0E-6 ? v.normalize().scale(-1) : new Vec3(0, 1, 0);
        int n = (int) Math.min(30, 6 + r * 1.5);
        for (int i = 0; i < n; i++) {
            double ox = (this.random.nextDouble() - 0.5) * r * 1.6;
            double oy = (this.random.nextDouble() - 0.5) * r * 1.6;
            double oz = (this.random.nextDouble() - 0.5) * r * 1.6;
            double atras = this.random.nextDouble() * r * 2.5;
            double x = getX() + ox + tras.x * atras, y = getY() + oy + tras.y * atras, z = getZ() + oz + tras.z * atras;
            switch (i % 5) {
                case 0 -> this.level().addParticle(ParticleTypes.LAVA, x, y, z, 0, 0, 0);
                case 1, 2 -> this.level().addParticle(ParticleTypes.FLAME, x, y, z, tras.x * 0.2, tras.y * 0.2, tras.z * 0.2);
                case 3 -> this.level().addParticle(ParticleTypes.LARGE_SMOKE, x, y, z, tras.x * 0.1, tras.y * 0.1, tras.z * 0.1);
                default -> this.level().addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, x, y, z, tras.x * 0.05, 0.02, tras.z * 0.05);
            }
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("Raio")) this.entityData.set(RAIO, tag.getFloat("Raio"));
        if (tag.contains("VX")) this.entityData.set(VEL, new Vector3f(tag.getFloat("VX"), tag.getFloat("VY"), tag.getFloat("VZ")));
        if (tag.contains("Area")) area = tag.getDouble("Area");
        if (tag.contains("Destruicao")) destruicao = tag.getDouble("Destruicao");
        if (tag.hasUUID("Dono")) dono = tag.getUUID("Dono");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putFloat("Raio", raio());
        Vector3f v = this.entityData.get(VEL);
        tag.putFloat("VX", v.x);
        tag.putFloat("VY", v.y);
        tag.putFloat("VZ", v.z);
        tag.putDouble("Area", area);
        tag.putDouble("Destruicao", destruicao);
        if (dono != null) tag.putUUID("Dono", dono);
    }

    @Override
    public boolean hurt(DamageSource fonte, float dano) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public PushReaction getPistonPushReaction() {
        return PushReaction.IGNORE;
    }

    @Override
    public boolean displayFireAnimation() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distancia2) {
        double d = 384.0;
        return distancia2 < d * d;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(raio() * 8.0);
    }
}
