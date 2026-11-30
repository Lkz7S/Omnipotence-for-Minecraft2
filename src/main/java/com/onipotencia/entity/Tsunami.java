package com.onipotencia.entity;

import com.onipotencia.Catastrofes;
import com.onipotencia.ModAttachments;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.UUID;

/**
 * Tsunami: uma onda de verdade em 3D (desenhada no cliente, com a textura animada da água) que avança pelo terreno.
 * Ela não fica trocando milhares de blocos por água a cada tick (era isso que travava e deixava água para trás):
 * leva tudo o que pega, quebra o que é frágil e deixa uma inundação rasa que recua depois.
 */
public class Tsunami extends Entity {
    private static final EntityDataAccessor<Float> LARGURA =
            SynchedEntityData.defineId(Tsunami.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> ALTURA =
            SynchedEntityData.defineId(Tsunami.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Vector3f> DIRECAO =
            SynchedEntityData.defineId(Tsunami.class, EntityDataSerializers.VECTOR3);

    public static final double VELOCIDADE = 0.35;

    private double distancia = 150;
    private double percorrido = 0;
    private UUID dono;
    private final LongArrayList inundacao = new LongArrayList();
    private double ultimaInundacao = -10;

    public Tsunami(EntityType<? extends Tsunami> tipo, Level nivel) {
        super(tipo, nivel);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder construtor) {
        construtor.define(LARGURA, 48.0F);
        construtor.define(ALTURA, 14.0F);
        construtor.define(DIRECAO, new Vector3f(0, 0, 1));
    }

    public float largura() {
        return this.entityData.get(LARGURA);
    }

    public float altura() {
        return this.entityData.get(ALTURA);
    }

    public Vec3 direcao() {
        Vector3f d = this.entityData.get(DIRECAO);
        return new Vec3(d.x, 0, d.z);
    }

    public void configurar(double largura, double altura, double distancia, Vec3 direcao, UUID dono) {
        Vec3 d = new Vec3(direcao.x, 0, direcao.z);
        d = d.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : d.normalize();
        this.entityData.set(LARGURA, (float) Math.max(8, Math.min(largura, 1024)));
        this.entityData.set(ALTURA, (float) Math.max(3, Math.min(altura, 256)));
        this.entityData.set(DIRECAO, new Vector3f((float) d.x, 0, (float) d.z));
        this.distancia = distancia;
        this.dono = dono;
    }

    public UUID dono() {
        return dono;
    }

    /** Altura da onda num ponto da largura (as pontas são mais baixas). */
    public static double alturaNaLargura(double h, double w, double meia) {
        double f = Math.min(1.0, Math.abs(w) / meia);
        return h * Math.sqrt(Math.max(0, 1 - f * f * f * f));
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel nivel)) {
            espuma();
            return;
        }
        Vec3 d = direcao();
        double h = altura();
        double nx = getX() + d.x * VELOCIDADE, nz = getZ() + d.z * VELOCIDADE;
        // acompanha o terreno (ou a superfície do mar) logo à frente
        int fx = (int) Math.floor(nx + d.x * h * 0.3), fz = (int) Math.floor(nz + d.z * h * 0.3);
        double ny = getY();
        if (nivel.hasChunkAt(new BlockPos(fx, (int) getY(), fz))) {
            int chao = nivel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, fx, fz);
            ny += (chao - getY()) * 0.15;
        }
        this.setPos(nx, ny, nz);
        percorrido += VELOCIDADE;

        arrastar(nivel, d, h);
        quebrarFrageis(nivel, d, h);
        inundar(nivel, d, h);
        if (this.tickCount % 8 == 0) {
            nivel.playSound(null, getX(), getY() + h / 2, getZ(), SoundEvents.GENERIC_SPLASH, SoundSource.WEATHER,
                    (float) Math.min(16, 3 + h / 4), 0.5F);
        }
        if (percorrido >= distancia) {
            Catastrofes.recuar(nivel, inundacao);
            nivel.sendParticles(ParticleTypes.SPLASH, getX(), getY() + h / 2, getZ(), 200, largura() / 3, h / 3, largura() / 3, 0.3);
            this.discard();
        }
    }

    private boolean pega(Entity e) {
        if (e == this || e.isSpectator() || e instanceof Tsunami) return false;
        if (dono != null && e.getUUID().equals(dono)) return false;
        return !(e instanceof Player p && p.hasData(ModAttachments.ESTADO.get()) && ModAttachments.get(p).onipotente());
    }

    /** Leva junto tudo o que está na frente da onda. */
    private void arrastar(ServerLevel nivel, Vec3 d, double h) {
        double meia = largura() / 2.0;
        double px = -d.z, pz = d.x;
        AABB caixa = new AABB(getX(), getY(), getZ(), getX(), getY(), getZ())
                .inflate(Math.max(meia, h * 3) + 2, 2, Math.max(meia, h * 3) + 2).expandTowards(0, h + 2, 0);
        for (Entity e : nivel.getEntities(this, caixa, this::pega)) {
            double rx = e.getX() - getX(), rz = e.getZ() - getZ();
            double rel = rx * d.x + rz * d.z;
            double lado = rx * px + rz * pz;
            if (Math.abs(lado) > meia || rel < -h * 2.5 || rel > h * 0.8) continue;
            double hLocal = alturaNaLargura(h, lado, meia);
            if (e.getY() > getY() + hLocal + 1) continue;
            Vec3 alvo = new Vec3(d.x * VELOCIDADE * 1.5, e.getY() < getY() + hLocal * 0.7 ? 0.15 : 0.0, d.z * VELOCIDADE * 1.5);
            Vec3 v = e.getDeltaMovement();
            e.setDeltaMovement(v.add(alvo.subtract(v).scale(0.5)));
            e.hurtMarked = true;
            e.resetFallDistance();
            if (e.isOnFire()) e.clearFire();
            if (e instanceof LivingEntity vivo && this.tickCount % 20 == 0) vivo.hurt(nivel.damageSources().drown(), 2.0F);
        }
    }

    /** A frente da onda quebra o que é frágil (folhas, plantas, vidro, tochas, lã...). Os itens vão junto. */
    private void quebrarFrageis(ServerLevel nivel, Vec3 d, double h) {
        double meia = largura() / 2.0;
        double px = -d.z, pz = d.x;
        int passo = largura() > 256 ? 4 : (largura() > 96 ? 2 : 1);
        int orcamento = 1500;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        double fx = getX() + d.x * h * 0.35, fz = getZ() + d.z * h * 0.35;
        for (double w = -meia; w <= meia && orcamento > 0; w += passo) {
            double hl = alturaNaLargura(h, w, meia);
            int x = (int) Math.floor(fx + px * w), z = (int) Math.floor(fz + pz * w);
            for (int y = (int) Math.floor(getY()); y < getY() + hl && orcamento > 0; y++) {
                m.set(x, y, z);
                orcamento--;
                if (!nivel.hasChunkAt(m)) break;
                BlockState s = nivel.getBlockState(m);
                if (s.isAir() || !s.getFluidState().isEmpty()) continue;
                if (s.is(Blocks.FIRE) || s.is(Blocks.SOUL_FIRE)) {
                    nivel.setBlock(m, Blocks.AIR.defaultBlockState(), 3);
                    continue;
                }
                if (fragil(nivel, m, s)) nivel.destroyBlock(m, true);
            }
        }
    }

    private static boolean fragil(ServerLevel nivel, BlockPos pos, BlockState s) {
        float dureza = s.getDestroySpeed(nivel, pos);
        if (dureza < 0 || dureza > 0.9F) return false;
        return !s.is(BlockTags.DIRT) && !s.is(BlockTags.SAND) && !s.is(Blocks.GRAVEL) && !s.is(Blocks.CLAY)
                && !s.is(Blocks.SOUL_SAND) && !s.is(Blocks.NETHERRACK);
    }

    /** Atrás da onda fica uma inundação rasa (que recua uns segundos depois que a onda acaba). */
    private void inundar(ServerLevel nivel, Vec3 d, double h) {
        if (percorrido - ultimaInundacao < 3) return;
        ultimaInundacao = percorrido;
        double meia = largura() / 2.0;
        double px = -d.z, pz = d.x;
        double bx = getX() - d.x * h * 1.5, bz = getZ() - d.z * h * 1.5;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (double w = -meia * 0.9; w <= meia * 0.9; w += 3) {
            int x = (int) Math.floor(bx + px * w), z = (int) Math.floor(bz + pz * w);
            m.set(x, (int) getY(), z);
            if (!nivel.hasChunkAt(m)) continue;
            int y = nivel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            m.set(x, y, z);
            if (y >= nivel.getMaxBuildHeight() || !nivel.getBlockState(m).isAir()) continue;
            if (!nivel.getBlockState(m.below()).getFluidState().isEmpty()) continue; // já é água
            nivel.setBlock(m, Blocks.WATER.defaultBlockState(), 3);
            inundacao.add(m.asLong());
        }
    }

    /** Espuma e respingos na crista (só no cliente). */
    private void espuma() {
        Vec3 d = direcao();
        double h = altura(), meia = largura() / 2.0;
        double px = -d.z, pz = d.x;
        for (int i = 0; i < 14; i++) {
            double w = (this.random.nextDouble() * 2 - 1) * meia;
            double hl = alturaNaLargura(h, w, meia);
            double x = getX() + px * w + d.x * hl * 0.45, z = getZ() + pz * w + d.z * hl * 0.45;
            double y = getY() + hl * (0.85 + this.random.nextDouble() * 0.2);
            this.level().addParticle(i % 3 == 0 ? ParticleTypes.CLOUD : ParticleTypes.SPLASH, x, y, z,
                    d.x * 0.3, 0.05, d.z * 0.3);
            if (i % 4 == 0) {
                this.level().addParticle(ParticleTypes.FALLING_WATER, x + d.x * 1.5, y - hl * 0.3, z + d.z * 1.5, 0, 0, 0);
            }
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("Largura")) this.entityData.set(LARGURA, tag.getFloat("Largura"));
        if (tag.contains("Altura")) this.entityData.set(ALTURA, tag.getFloat("Altura"));
        if (tag.contains("DX")) this.entityData.set(DIRECAO, new Vector3f(tag.getFloat("DX"), 0, tag.getFloat("DZ")));
        distancia = tag.getDouble("Distancia");
        percorrido = tag.getDouble("Percorrido");
        if (tag.hasUUID("Dono")) dono = tag.getUUID("Dono");
        for (long l : tag.getLongArray("Inundacao")) inundacao.add(l);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putFloat("Largura", largura());
        tag.putFloat("Altura", altura());
        Vector3f d = this.entityData.get(DIRECAO);
        tag.putFloat("DX", d.x);
        tag.putFloat("DZ", d.z);
        tag.putDouble("Distancia", distancia);
        tag.putDouble("Percorrido", percorrido);
        if (dono != null) tag.putUUID("Dono", dono);
        tag.putLongArray("Inundacao", inundacao.toLongArray());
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
        double d = 256.0 + largura();
        return distancia2 < d * d;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        double r = Math.max(largura() / 2.0, altura() * 3.0) + 2;
        return new AABB(getX() - r, getY() - 1, getZ() - r, getX() + r, getY() + altura() + 2, getZ() + r);
    }
}
