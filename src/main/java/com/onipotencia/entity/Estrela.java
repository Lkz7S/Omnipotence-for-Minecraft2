package com.onipotencia.entity;

import com.onipotencia.Aniquilacao;
import com.onipotencia.Meteoros;
import com.onipotencia.ModAttachments;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Uma estrela de verdade no céu: nasce, brilha, (se for supernova) incha virando gigante vermelha, colapsa e explode.
 * A onda da supernova se espalha pela área pedida e quem ela pega toma o dano (2500 se não disser) e pega fogo;
 * o chão embaixo queima em anel. No centro sobra um pulsar girando.
 */
public class Estrela extends Entity {
    private static final EntityDataAccessor<Float> RAIO =
            SynchedEntityData.defineId(Estrela.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> EXPLOSAO =
            SynchedEntityData.defineId(Estrela.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> FASE =
            SynchedEntityData.defineId(Estrela.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> IDADE =
            SynchedEntityData.defineId(Estrela.class, EntityDataSerializers.INT);

    public static final int NASCENDO = 0, ESTAVEL = 1, INSTAVEL = 2, COLAPSO = 3, SUPERNOVA = 4;
    public static final int T_NASCENDO = 60, T_ESTAVEL_AUTO = 40, T_INSTAVEL = 140, T_COLAPSO = 24, T_SUPERNOVA = 160;
    /** Ticks que a onda leva para chegar até o fim da área. */
    public static final int T_ONDA = 60;

    private boolean automatica = false;
    private float dano = 2500.0F;
    private UUID dono;
    private double ondaAnterior = 0;
    private final Set<UUID> atingidos = new HashSet<>();

    public Estrela(EntityType<? extends Estrela> tipo, Level nivel) {
        super(tipo, nivel);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder construtor) {
        construtor.define(RAIO, 64.0F);
        construtor.define(EXPLOSAO, 320.0F);
        construtor.define(FASE, NASCENDO);
        construtor.define(IDADE, 0);
    }

    public float raio() {
        return this.entityData.get(RAIO);
    }

    public float explosao() {
        return this.entityData.get(EXPLOSAO);
    }

    public int fase() {
        return this.entityData.get(FASE);
    }

    public int idade() {
        return this.entityData.get(IDADE);
    }

    public void configurar(double raio, double explosao, float dano, boolean automatica, UUID dono) {
        this.entityData.set(RAIO, (float) Math.max(2, Math.min(raio, 400)));
        this.entityData.set(EXPLOSAO, (float) Math.max(raio * 1.5, Math.min(explosao, 3000)));
        this.dano = dano;
        this.automatica = automatica;
        this.dono = dono;
    }

    /** Começa o fim: incha, colapsa e explode. */
    public void explodir(double explosao, Float novoDano) {
        if (fase() >= INSTAVEL) return;
        if (explosao > 0) this.entityData.set(EXPLOSAO, (float) Math.max(raio() * 1.5, Math.min(explosao, 3000)));
        if (novoDano != null) this.dano = novoDano;
        mudarFase(INSTAVEL);
    }

    private void mudarFase(int fase) {
        this.entityData.set(FASE, fase);
        this.entityData.set(IDADE, 0);
    }

    /** Raio da onda da supernova num momento (sobe rápido e depois devagar). */
    public static double raioDaOnda(double area, double idade) {
        double t = Math.min(1.0, idade / T_ONDA);
        return area * (1.0 - Math.pow(1.0 - t, 3));
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel nivel)) return;
        int idade = idade() + 1;
        this.entityData.set(IDADE, idade);
        switch (fase()) {
            case NASCENDO -> {
                if (idade >= T_NASCENDO) mudarFase(ESTAVEL);
            }
            case ESTAVEL -> {
                calor(nivel, 1.0);
                if (automatica && idade >= T_ESTAVEL_AUTO) mudarFase(INSTAVEL);
            }
            case INSTAVEL -> {
                calor(nivel, 1.25);
                if (idade % 20 == 0) {
                    nivel.playSound(null, getX(), getY(), getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.AMBIENT, 24.0F,
                            0.5F + idade / (float) T_INSTAVEL);
                }
                if (idade >= T_INSTAVEL) {
                    mudarFase(COLAPSO);
                    nivel.playSound(null, getX(), getY(), getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.AMBIENT, 24.0F, 0.5F);
                }
            }
            case COLAPSO -> {
                if (idade >= T_COLAPSO) {
                    mudarFase(SUPERNOVA);
                    comecarSupernova(nivel);
                }
            }
            case SUPERNOVA -> {
                if (idade <= T_ONDA + 1) onda(nivel, idade);
                if (idade >= T_SUPERNOVA) this.discard();
            }
            default -> {
            }
        }
    }

    /** Perto demais da estrela, tudo pega fogo. */
    private void calor(ServerLevel nivel, double fator) {
        if (this.tickCount % 10 != 0) return;
        double r = raio() * 1.4 * fator;
        for (Entity e : nivel.getEntities(this, getBoundingBox().inflate(r), x -> x instanceof LivingEntity && x.isAlive())) {
            if (isOnipotente(e)) continue;
            if (e.position().distanceTo(position()) > r) continue;
            e.igniteForSeconds(8);
            e.hurt(nivel.damageSources().inFire(), 6.0F);
        }
    }

    private static boolean isOnipotente(Entity e) {
        return e instanceof Player p && p.hasData(ModAttachments.ESTADO.get()) && ModAttachments.get(p).onipotente();
    }

    private void comecarSupernova(ServerLevel nivel) {
        float volume = Math.min(64.0F, 8.0F + explosao() / 16.0F);
        nivel.playSound(null, getX(), getY(), getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.AMBIENT, volume, 0.35F);
        nivel.playSound(null, getX(), getY(), getZ(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.AMBIENT, volume, 0.4F);
        nivel.playSound(null, getX(), getY(), getZ(), SoundEvents.WITHER_DEATH, SoundSource.AMBIENT, volume, 0.5F);
        nivel.sendParticles(ParticleTypes.EXPLOSION_EMITTER, getX(), getY(), getZ(), 60, raio(), raio(), raio(), 0);
        nivel.sendParticles(ParticleTypes.FLASH, getX(), getY(), getZ(), 20, raio() / 2, raio() / 2, raio() / 2, 0);
        // o chão embaixo queima em anel até o fim da área (onde a onda alcança o chão)
        int chao = nivel.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(getX()), (int) Math.floor(getZ()));
        double altura = Math.max(0, getY() - chao);
        double alcanceNoChao = Math.sqrt(Math.max(0, explosao() * explosao() - altura * altura));
        if (alcanceNoChao > 4) Meteoros.incendiar(nivel, getX(), getZ(), 2, Math.min(alcanceNoChao, Meteoros.AREA_MAXIMA));
    }

    /** A onda: tudo o que ela alcança toma o dano (uma vez), pega fogo e é jogado para longe. */
    private void onda(ServerLevel nivel, int idade) {
        double area = explosao();
        double agora = raioDaOnda(area, idade);
        Vec3 c = position();
        List<Entity> lista = nivel.getEntities(this, new AABB(c, c).inflate(agora + 2), x -> !x.isSpectator() && x.isAlive());
        DamageSource fonte = Aniquilacao.fonte(nivel, Aniquilacao.SUPERNOVA, this, dono == null ? null : nivel.getPlayerByUUID(dono));
        for (Entity e : lista) {
            if (atingidos.contains(e.getUUID()) || isOnipotente(e)) continue;
            double d = e.position().distanceTo(c);
            if (d > agora) continue;
            atingidos.add(e.getUUID());
            if (e instanceof LivingEntity vivo) {
                vivo.invulnerableTime = 0;
                vivo.hurt(fonte, dano);
                vivo.igniteForSeconds(30);
            }
            Vec3 fora = e.position().subtract(c);
            fora = fora.lengthSqr() < 1.0E-4 ? new Vec3(0, 1, 0) : fora.normalize();
            double k = 1.0 - d / Math.max(1, area);
            e.setDeltaMovement(e.getDeltaMovement().add(fora.scale(1.5 + 4.0 * k)).add(0, 0.5, 0));
            e.hurtMarked = true;
        }
        ondaAnterior = agora;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("Raio")) this.entityData.set(RAIO, tag.getFloat("Raio"));
        if (tag.contains("Explosao")) this.entityData.set(EXPLOSAO, tag.getFloat("Explosao"));
        this.entityData.set(FASE, tag.getInt("Fase"));
        this.entityData.set(IDADE, tag.getInt("Idade"));
        automatica = tag.getBoolean("Auto");
        if (tag.contains("Dano")) dano = tag.getFloat("Dano");
        if (tag.hasUUID("Dono")) dono = tag.getUUID("Dono");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putFloat("Raio", raio());
        tag.putFloat("Explosao", explosao());
        tag.putInt("Fase", fase());
        tag.putInt("Idade", idade());
        tag.putBoolean("Auto", automatica);
        tag.putFloat("Dano", dano);
        if (dono != null) tag.putUUID("Dono", dono);
    }

    @Override
    public boolean hurt(DamageSource fonte, float quanto) {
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
        double d = 1024.0 + explosao();
        return distancia2 < d * d;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        double r = fase() == SUPERNOVA ? explosao() : raio() * 3.0;
        return getBoundingBox().inflate(r);
    }
}
