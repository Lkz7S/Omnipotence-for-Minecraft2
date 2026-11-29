package com.onipotencia.entity;

import com.onipotencia.Aniquilacao;
import com.onipotencia.ModAttachments;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/**
 * Buraco negro.
 * - Raio = horizonte de eventos: o que entra não sai (nem a luz). Lá dentro: 66576776 de dano a cada tick.
 * - Singularidade (o centro): dano infinito a cada tick.
 * - Alcance: até onde a gravidade puxa. Perto do buraco tudo é esticado (espaguetificação) e gira junto com o disco.
 * - Os blocos dentro do horizonte são engolidos (de dentro para fora) e os de perto são arrancados e sugados.
 */
public class BuracoNegro extends Entity {
    private static final EntityDataAccessor<Float> RAIO =
            SynchedEntityData.defineId(BuracoNegro.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> ALCANCE =
            SynchedEntityData.defineId(BuracoNegro.class, EntityDataSerializers.FLOAT);

    public static final float DANO_HORIZONTE = 66576776.0F;
    public static final float RAIO_MAXIMO = 100.0F;

    private UUID dono;
    // varredura dos blocos engolidos: casca (raio) atual e posição dentro dela
    private int casca = 0;
    private long cursor = 0;

    public BuracoNegro(EntityType<? extends BuracoNegro> tipo, Level nivel) {
        super(tipo, nivel);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder construtor) {
        construtor.define(RAIO, 6.0F);
        construtor.define(ALCANCE, 48.0F);
    }

    public float raio() {
        return this.entityData.get(RAIO);
    }

    public float alcance() {
        return this.entityData.get(ALCANCE);
    }

    public float singularidade() {
        return Math.max(0.4F, raio() * 0.12F);
    }

    public void definir(double raio, double alcance) {
        float r = (float) Mth.clamp(raio, 0.5, RAIO_MAXIMO);
        float a = (float) Math.max(r * 1.5, Math.min(alcance, 2000.0));
        this.entityData.set(RAIO, r);
        this.entityData.set(ALCANCE, a);
        this.casca = 0;
        this.cursor = 0;
    }

    public void setDono(UUID dono) {
        this.dono = dono;
    }

    public UUID dono() {
        return dono;
    }

    // =====================================================================
    // Tick
    // =====================================================================

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel nivel)) {
            particulasDoDisco();
            return;
        }
        puxar(nivel);
        engolirBlocos(nivel);
        arrancarBlocos(nivel);
        if (this.tickCount % 300 == 0 && this.casca > raio()) {
            this.casca = 0; // passa de novo (água, blocos colocados depois...)
            this.cursor = 0;
        }
        if (this.tickCount % 60 == 0) {
            nivel.playSound(null, getX(), getY(), getZ(), SoundEvents.PORTAL_AMBIENT, SoundSource.AMBIENT,
                    Math.min(16.0F, 2.0F + raio() / 4.0F), 0.3F);
        }
    }

    private boolean afeta(Entity e) {
        if (e == this || e instanceof BuracoNegro || e.isSpectator() || e.isRemoved()) return false;
        // deuses não se ferem entre si (e o seu próprio buraco negro não te engole)
        return !(e instanceof Player p && p.hasData(ModAttachments.ESTADO.get()) && ModAttachments.get(p).onipotente());
    }

    private void puxar(ServerLevel nivel) {
        double r = raio(), alcance = alcance(), rs = singularidade();
        Vec3 c = position();
        List<Entity> lista = nivel.getEntities(this, new AABB(c, c).inflate(alcance), this::afeta);
        DamageSource horizonte = null, singular = null;
        for (Entity e : lista) {
            Vec3 centro = e.getBoundingBox().getCenter();
            Vec3 dv = c.subtract(centro);
            double d = dv.length();
            if (d > alcance) continue;
            dv = d < 1.0E-3 ? new Vec3(0, -1, 0) : dv.scale(1.0 / d);

            if (d <= rs + e.getBbWidth() * 0.5) {
                // a singularidade: dano infinito constante
                if (e instanceof LivingEntity vivo) {
                    if (singular == null) singular = Aniquilacao.fonteSemAtacante(nivel, Aniquilacao.SINGULARIDADE);
                    vivo.invulnerableTime = 0;
                    vivo.hurt(singular, Float.MAX_VALUE);
                } else {
                    e.discard();
                    continue;
                }
            } else if (d <= r) {
                // horizonte de eventos: nada sai
                if (e instanceof LivingEntity vivo) {
                    if (horizonte == null) horizonte = Aniquilacao.fonteSemAtacante(nivel, Aniquilacao.BURACO_NEGRO);
                    vivo.invulnerableTime = 0;
                    vivo.hurt(horizonte, DANO_HORIZONTE);
                } else {
                    e.discard();
                    continue;
                }
            }

            // gravidade (cai com o quadrado da distância) + o giro do disco
            double a = Math.min(2.5, 0.12 * r * r / Math.max(d * d, 0.25));
            Vec3 giro = new Vec3(-dv.z, 0, dv.x).scale(a * 0.35);
            Vec3 v = e.getDeltaMovement().add(dv.scale(a)).add(giro);
            if (d <= r) v = dv.scale(Math.max(v.length(), 0.6)); // dentro do horizonte só existe "para o centro"
            double max = 6.0;
            if (v.lengthSqr() > max * max) v = v.normalize().scale(max);
            e.setDeltaMovement(v);
            e.hurtMarked = true;
            e.resetFallDistance();
        }
    }

    /** Engole os blocos dentro do horizonte, casca por casca, de dentro para fora. */
    private void engolirBlocos(ServerLevel nivel) {
        int alvo = (int) Math.ceil(raio());
        int orcamento = 8000;
        BlockPos c = blockPosition();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        while (orcamento > 0 && casca <= alvo) {
            int r = casca;
            int lado = 2 * r + 1;
            long total = (long) lado * lado;
            while (cursor < total && orcamento > 0) {
                int x = (int) (cursor / lado) - r;
                int z = (int) (cursor % lado) - r;
                cursor++;
                orcamento--;
                int d2 = x * x + z * z;
                if (d2 > r * r) continue;
                int yMax = (int) Math.floor(Math.sqrt(r * r - d2));
                int dentro = (r - 1) * (r - 1) - d2;
                int yMin = r == 0 || dentro < 0 ? 0 : (int) Math.floor(Math.sqrt(dentro)) + 1;
                for (int y = yMin; y <= yMax; y++) {
                    engolir(nivel, m.set(c.getX() + x, c.getY() + y, c.getZ() + z));
                    if (y != 0) engolir(nivel, m.set(c.getX() + x, c.getY() - y, c.getZ() + z));
                    orcamento -= 2;
                }
            }
            if (cursor >= total) {
                casca++;
                cursor = 0;
            }
        }
    }

    private void engolir(ServerLevel nivel, BlockPos pos) {
        if (pos.getY() < nivel.getMinBuildHeight() || pos.getY() >= nivel.getMaxBuildHeight()) return;
        if (!nivel.hasChunkAt(pos)) return;
        BlockState s = nivel.getBlockState(pos);
        if (s.isAir()) return;
        if (s.getDestroySpeed(nivel, pos) < 0 && !s.is(Blocks.BEDROCK)) return; // portais do End, blocos de comando...
        nivel.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
        if (this.random.nextInt(40) == 0) {
            nivel.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 3, 0.3, 0.3, 0.3, 0.05);
        }
    }

    /** A maré gravitacional arranca blocos perto do buraco e eles caem para dentro dele. */
    private void arrancarBlocos(ServerLevel nivel) {
        double r = raio();
        double limite = Math.max(r + 2, alcance() * 0.45);
        int tentativas = (int) Math.min(20, 2 + r / 3);
        RandomSource rnd = this.random;
        Vec3 c = position();
        for (int i = 0; i < tentativas; i++) {
            Vec3 dir = new Vec3(rnd.nextGaussian(), rnd.nextGaussian(), rnd.nextGaussian());
            if (dir.lengthSqr() < 1.0E-6) continue;
            double dist = r + rnd.nextDouble() * (limite - r);
            BlockPos pos = BlockPos.containing(c.add(dir.normalize().scale(dist)));
            if (pos.getY() < nivel.getMinBuildHeight() || pos.getY() >= nivel.getMaxBuildHeight() || !nivel.hasChunkAt(pos)) continue;
            BlockState s = nivel.getBlockState(pos);
            if (s.isAir() || s.getDestroySpeed(nivel, pos) < 0) continue;
            if (rnd.nextDouble() > Math.pow(r / dist, 1.2)) continue;
            if (!s.getFluidState().isEmpty()) {
                nivel.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                continue;
            }
            if (s.getRenderShape() != RenderShape.MODEL) continue;
            FallingBlockEntity bloco = FallingBlockEntity.fall(nivel, pos, s);
            bloco.setNoGravity(true);
            bloco.dropItem = false;
            Vec3 para = c.subtract(bloco.position()).normalize();
            bloco.setDeltaMovement(para.scale(0.2).add(-para.z * 0.15, 0.05, para.x * 0.15));
        }
    }

    /** Faíscas girando no disco (só no cliente). */
    private void particulasDoDisco() {
        float r = raio();
        int n = (int) Math.min(12, 2 + r / 2);
        for (int i = 0; i < n; i++) {
            double ang = this.random.nextDouble() * Math.PI * 2;
            double dist = r * (1.6 + this.random.nextDouble() * 3.0);
            double x = getX() + Math.cos(ang) * dist, z = getZ() + Math.sin(ang) * dist;
            double y = getY() + (this.random.nextDouble() - 0.5) * r * 0.08;
            double v = 0.35 / Math.sqrt(dist / r);
            this.level().addParticle(i % 3 == 0 ? ParticleTypes.FLAME : ParticleTypes.SMALL_FLAME, x, y, z,
                    -Math.sin(ang) * v - Math.cos(ang) * 0.05, 0, Math.cos(ang) * v - Math.sin(ang) * 0.05);
        }
    }

    // =====================================================================
    // Resto
    // =====================================================================

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        definir(tag.contains("Raio") ? tag.getFloat("Raio") : 6.0F, tag.contains("Alcance") ? tag.getFloat("Alcance") : 48.0F);
        if (tag.hasUUID("Dono")) dono = tag.getUUID("Dono");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putFloat("Raio", raio());
        tag.putFloat("Alcance", alcance());
        if (dono != null) tag.putUUID("Dono", dono);
    }

    @Override
    public boolean hurt(DamageSource fonte, float dano) {
        return false; // nada fere um buraco negro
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
        double d = 256.0 + raio() * 12.0;
        return distancia2 < d * d;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(raio() * 6.0);
    }
}
