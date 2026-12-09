package com.onipotencia.entity;

import com.onipotencia.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * O que os chefes cósmicos põem no mundo para ser visto (não faz nada sozinho: quem cria é que move, cresce e tira).
 * Cada tipo tem o seu desenho (EfeitoCosmicoRenderer). Nunca é salvo no mundo.
 */
public class EfeitoCosmico extends Entity {
    public static final int METEORO = 1, BURACO_NEGRO = 2, FEIXE = 3, CASCA = 4, ESTRELA = 5, CONSTELACAO = 6, PORTAL = 7,
            NEBULOSA = 8, ESPINHO = 9, SONICO = 10,
            /** Os do Notch Cósmico: chuva de código, a jaula de código, a zona de glitch e uma linha de código no ar. */
            CODIGO = 11, JAULA = 12, GLITCH = 13, TEXTO = 14;

    private static final EntityDataAccessor<Integer> TIPO = SynchedEntityData.defineId(EfeitoCosmico.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> RAIO = SynchedEntityData.defineId(EfeitoCosmico.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> COMP = SynchedEntityData.defineId(EfeitoCosmico.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> FORCA = SynchedEntityData.defineId(EfeitoCosmico.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> COR = SynchedEntityData.defineId(EfeitoCosmico.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> DIR = SynchedEntityData.defineId(EfeitoCosmico.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<CompoundTag> DADOS = SynchedEntityData.defineId(EfeitoCosmico.class, EntityDataSerializers.COMPOUND_TAG);

    /** Segurança: se quem criou esquecer, some sozinho. */
    private int vidaMax = 1200;

    public EfeitoCosmico(EntityType<? extends EfeitoCosmico> tipo, Level level) {
        super(tipo, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    public static EfeitoCosmico criar(ServerLevel n, int tipo, Vec3 pos, float raio, int cor) {
        EfeitoCosmico e = ModEntities.EFEITO_COSMICO.get().create(n);
        if (e == null) return null;
        e.setPos(pos.x, pos.y, pos.z);
        e.entityData.set(TIPO, tipo);
        e.entityData.set(RAIO, raio);
        e.entityData.set(COR, cor);
        n.addFreshEntity(e);
        return e;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder construtor) {
        construtor.define(TIPO, 0);
        construtor.define(RAIO, 1.0F);
        construtor.define(COMP, 0.0F);
        construtor.define(FORCA, 1.0F);
        construtor.define(COR, 0xFFFFFF);
        construtor.define(DIR, new Vector3f(0, 1, 0));
        construtor.define(DADOS, new CompoundTag());
    }

    // ---- leitura ----
    public int tipo() { return this.entityData.get(TIPO); }
    public float raio() { return this.entityData.get(RAIO); }
    public float comp() { return this.entityData.get(COMP); }
    public float forca() { return this.entityData.get(FORCA); }
    public int cor() { return this.entityData.get(COR); }

    public Vec3 dir() {
        Vector3f v = this.entityData.get(DIR);
        return new Vec3(v.x, v.y, v.z);
    }

    /** Os pontos (relativos a esta entidade) e quantos estão visíveis; "fechado" liga o último ao primeiro. */
    public List<Vec3> pontos() {
        CompoundTag t = this.entityData.get(DADOS);
        int[] xs = t.getIntArray("x"), ys = t.getIntArray("y"), zs = t.getIntArray("z");
        List<Vec3> l = new ArrayList<>();
        for (int i = 0; i < Math.min(xs.length, Math.min(ys.length, zs.length)); i++) {
            l.add(new Vec3(Float.intBitsToFloat(xs[i]), Float.intBitsToFloat(ys[i]), Float.intBitsToFloat(zs[i])));
        }
        return l;
    }

    public int visiveis() { return this.entityData.get(DADOS).getInt("v"); }
    public String texto() { return this.entityData.get(DADOS).getString("t"); }
    public boolean fechado() { return this.entityData.get(DADOS).getBoolean("f"); }

    // ---- escrita (servidor) ----
    public EfeitoCosmico raio(float r) { if (r != raio()) this.entityData.set(RAIO, r); return this; }
    public EfeitoCosmico comp(float c) { if (c != comp()) this.entityData.set(COMP, c); return this; }
    public EfeitoCosmico forca(float f) { if (f != forca()) this.entityData.set(FORCA, f); return this; }
    public EfeitoCosmico cor(int c) { if (c != cor()) this.entityData.set(COR, c); return this; }
    public EfeitoCosmico vida(int ticks) { this.vidaMax = ticks; return this; }

    public EfeitoCosmico dir(Vec3 d) {
        Vector3f v = new Vector3f((float) d.x, (float) d.y, (float) d.z);
        if (!v.equals(this.entityData.get(DIR))) this.entityData.set(DIR, v);
        return this;
    }

    public EfeitoCosmico pontos(List<Vec3> l, int visiveis, boolean fechado) {
        int[] xs = new int[l.size()], ys = new int[l.size()], zs = new int[l.size()];
        for (int i = 0; i < l.size(); i++) {
            xs[i] = Float.floatToIntBits((float) l.get(i).x);
            ys[i] = Float.floatToIntBits((float) l.get(i).y);
            zs[i] = Float.floatToIntBits((float) l.get(i).z);
        }
        CompoundTag t = new CompoundTag();
        t.putIntArray("x", xs);
        t.putIntArray("y", ys);
        t.putIntArray("z", zs);
        t.putInt("v", visiveis);
        t.putBoolean("f", fechado);
        this.entityData.set(DADOS, t);
        return this;
    }

    public EfeitoCosmico texto(String t) {
        if (t.equals(texto())) return this;
        CompoundTag d = new CompoundTag();
        d.putString("t", t);
        this.entityData.set(DADOS, d);
        return this;
    }

    public EfeitoCosmico mover(Vec3 p) {
        this.setPos(p.x, p.y, p.z);
        return this;
    }

    @Override
    public void tick() {
        this.xo = this.getX();
        this.yo = this.getY();
        this.zo = this.getZ();
        super.tick();
        if (!this.level().isClientSide()) {
            if (this.tickCount > vidaMax) this.discard();
            return;
        }
        // rastros no cliente
        int t = tipo();
        if (t == METEORO) {
            boolean alma = cor() == 1;
            float r = raio();
            for (int i = 0; i < 3; i++) {
                this.level().addParticle(alma ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME,
                        getX() + (random.nextDouble() - 0.5) * r * 1.6, getY() + (random.nextDouble() - 0.5) * r * 1.6,
                        getZ() + (random.nextDouble() - 0.5) * r * 1.6, 0, 0.02, 0);
            }
            this.level().addParticle(ParticleTypes.LARGE_SMOKE, getX(), getY(), getZ(), 0, 0.05, 0);
            if (random.nextInt(3) == 0) this.level().addParticle(alma ? ParticleTypes.SCULK_SOUL : ParticleTypes.LAVA, getX(), getY(), getZ(), 0, 0, 0);
        } else if (t == BURACO_NEGRO && forca() > 0.1F) {
            float r = raio() * 6;
            for (int i = 0; i < 2; i++) {
                double ox = (random.nextDouble() - 0.5) * r * 2, oy = (random.nextDouble() - 0.5) * r * 0.6, oz = (random.nextDouble() - 0.5) * r * 2;
                this.level().addParticle(ParticleTypes.PORTAL, getX(), getY(), getZ(), ox, oy, oz);
            }
        } else if (t == NEBULOSA) {
            float r = raio();
            this.level().addParticle(ParticleTypes.END_ROD, getX() + (random.nextDouble() - 0.5) * r * 1.6,
                    getY() + (random.nextDouble() - 0.5) * r, getZ() + (random.nextDouble() - 0.5) * r * 1.6, 0, 0.01, 0);
        }
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        double r = Math.max(raio() * 8, comp()) + 4;
        return this.getBoundingBox().inflate(r);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 512.0 * 512.0;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
