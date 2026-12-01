package com.onipotencia.entity;

import com.onipotencia.Fim;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

import java.util.List;

/**
 * O Filho de Azathoth: a praga que o deus cego sonhou. Maior que uma casa: um tronco magro e escuro de costelas à mostra,
 * com brasas acesas na espinha, quatro braços, a cabeça comprida que termina num tentáculo enrolado, com uma boca em
 * fenda e uma coroa de tentáculos, e embaixo, no lugar das pernas, tentáculos enormes e anelados que se arrastam e se
 * enrolam no chão (o desenho é client/DesenhoFilho).
 *
 * - Ataca tudo e todos, menos o Onipotente (e os corpos dele, e o próprio Azathoth, e outros filhos).
 * - Passa por cima das construções: quebra o que não é chão (madeira, tijolo, vidro, lã...), mas nunca a terra, a pedra,
 *   a areia, os minérios.
 * - Poderes: o golpe de tentáculo (de perto: esmaga e abre o que está em volta), raios (três, um atrás do outro),
 *   explosão (no alvo, quebrando as construções e não o chão), o rugido (uma onda que derruba tudo em volta e
 *   escurece a vista), agarrar (um tentáculo puxa o alvo até ele) e espinhos (o chão se abre em espinhos debaixo do alvo).
 * - Barra de chefe, 1200 de vida, armadura pesada; os próprios raios e explosões não o ferem.
 */
public class FilhoAzathoth extends PathfinderMob implements Enemy {
    public static final float LARGURA = 6.0F, ALTURA = 13.0F;

    public static final int NADA = 0, GOLPE = 1, RAIO = 2, EXPLOSAO = 3, RUGIDO = 4, AGARRAR = 5, ESPINHOS = 6;
    /** Quanto dura cada ação (tiques). */
    public static final int[] DURACAO = {1, 22, 34, 32, 38, 26, 30};
    /** Em que tique da ação o golpe acontece. */
    private static final int[] IMPACTO = {0, 12, 18, 20, 22, 12, 16};

    private static final EntityDataAccessor<Integer> ACAO = SynchedEntityData.defineId(FilhoAzathoth.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> INICIO = SynchedEntityData.defineId(FilhoAzathoth.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ALVO = SynchedEntityData.defineId(FilhoAzathoth.class, EntityDataSerializers.INT);

    private final ServerBossEvent barra = new ServerBossEvent(this.getDisplayName(), BossEvent.BossBarColor.RED,
            BossEvent.BossBarOverlay.NOTCHED_10);
    private int espera = 40, esperaGolpe = 0, proximaBusca = 0, trocaPasseio = 0;
    private Vec3 passeio;
    private Vec3 alvoDoPoder;

    public FilhoAzathoth(EntityType<? extends FilhoAzathoth> tipo, Level level) {
        super(tipo, level);
        this.setPersistenceRequired();
        this.xpReward = 500;
    }

    public static AttributeSupplier.Builder atributos() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 1200.0)
                .add(Attributes.ATTACK_DAMAGE, 30.0)
                .add(Attributes.MOVEMENT_SPEED, 0.32)
                .add(Attributes.FOLLOW_RANGE, 64.0)
                .add(Attributes.ARMOR, 20.0)
                .add(Attributes.ARMOR_TOUGHNESS, 12.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.STEP_HEIGHT, 3.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder construtor) {
        super.defineSynchedData(construtor);
        construtor.define(ACAO, NADA);
        construtor.define(INICIO, 0);
        construtor.define(ALVO, -1);
    }

    // ---------------- O que o desenho lê ----------------

    public int acao() {
        return this.entityData.get(ACAO);
    }

    /** 0 a 1: em que ponto da ação ele está (com o partialTick). */
    public float faseDaAcao(float pt) {
        int a = acao();
        if (a <= NADA || a >= DURACAO.length) return 0;
        float f = (this.tickCount - this.entityData.get(INICIO) + pt) / DURACAO[a];
        return Mth.clamp(f, 0.0F, 1.0F);
    }

    public Entity alvoVisto() {
        int id = this.entityData.get(ALVO);
        return id < 0 ? null : this.level().getEntity(id);
    }

    private void comecar(int a, LivingEntity alvo) {
        this.entityData.set(ACAO, a);
        this.entityData.set(INICIO, this.tickCount);
        this.entityData.set(ALVO, alvo == null ? -1 : alvo.getId());
        this.alvoDoPoder = alvo == null ? null : alvo.position();
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        // os tentáculos e os braços vão muito além da caixa
        return this.getBoundingBox().inflate(12.0, 9.0, 12.0);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 256.0 * 256.0;
    }

    // ---------------- Quem ele ataca ----------------

    private boolean presa(LivingEntity e) {
        if (e == this || !e.isAlive() || e instanceof FilhoAzathoth || e instanceof ArmorStand) return false;
        if (Fim.intocavel(e)) return false; // o Onipotente, os corpos dele, o coração de Azathoth, espectadores
        if (e instanceof Player p && (p.isCreative() || p.isSpectator())) return false;
        return true;
    }

    private LivingEntity procurar(double raio) {
        List<LivingEntity> l = this.level().getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(raio), this::presa);
        LivingEntity melhor = null;
        double md = Double.MAX_VALUE;
        for (LivingEntity e : l) {
            double d = e.distanceToSqr(this);
            // jogadores primeiro, depois quem estiver mais perto
            if (e instanceof Player) d *= 0.5;
            if (d < md) {
                md = d;
                melhor = e;
            }
        }
        return melhor;
    }

    // ---------------- A vida ----------------

    @Override
    protected void registerGoals() {
        // tudo é feito no tique (ele é grande demais para os caminhos normais do jogo)
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (this.level().isClientSide()) {
            brasasNoCliente();
            return;
        }
        ServerLevel nivel = (ServerLevel) this.level();
        if (this.isDeadOrDying()) return;
        barra.setProgress(this.getHealth() / this.getMaxHealth());

        // a ação de agora (o golpe acontece no meio dela)
        int a = acao();
        if (a != NADA) {
            int t = this.tickCount - this.entityData.get(INICIO);
            if (t == IMPACTO[a]) agir(nivel, a);
            if (t >= DURACAO[a]) this.entityData.set(ACAO, NADA);
        }

        LivingEntity alvo = this.getTarget();
        if (alvo != null && (!alvo.isAlive() || !presa(alvo) || alvo.distanceToSqr(this) > 72 * 72 || alvo.level() != nivel)) {
            this.setTarget(null);
            alvo = null;
        }
        if (--proximaBusca <= 0) {
            proximaBusca = 10;
            LivingEntity novo = procurar(48.0);
            if (novo != null && (alvo == null || novo.distanceToSqr(this) < alvo.distanceToSqr(this) * 0.6)) {
                this.setTarget(novo);
                alvo = novo;
            }
        }

        // andar: direto no alvo (ou passear), passando por cima do que for construção
        Vec3 destino = null;
        if (alvo != null) {
            destino = alvo.position();
            this.getLookControl().setLookAt(alvo, 30.0F, 30.0F);
        } else {
            if (passeio == null || --trocaPasseio <= 0 || passeio.distanceToSqr(this.position()) < 9) {
                double ang = this.random.nextDouble() * Math.PI * 2, d = 10 + this.random.nextDouble() * 22;
                passeio = this.position().add(Math.cos(ang) * d, 0, Math.sin(ang) * d);
                trocaPasseio = 160 + this.random.nextInt(200);
            }
            destino = passeio;
        }
        boolean parado = a == RAIO || a == EXPLOSAO || a == RUGIDO || a == ESPINHOS;
        double dist = destino.distanceTo(this.position());
        if (!parado && dist > (alvo != null ? 6.5 : 2.0)) {
            this.getMoveControl().setWantedPosition(destino.x, destino.y, destino.z, alvo != null ? 1.0 : 0.6);
            // um muro de chão (morro) mais alto que o passo: ele pula
            if (this.horizontalCollision && this.onGround()) {
                Vec3 v = this.getDeltaMovement();
                this.setDeltaMovement(v.x, 0.75, v.z);
            }
        } else {
            this.getNavigation().stop();
            this.setZza(0.0F);
        }
        if (this.tickCount % 4 == 0) derrubar(nivel, this.getBoundingBox().inflate(1.2, 0.0, 1.2), 90);
        if (this.tickCount % 18 == 0 && this.walkAnimation.speed() > 0.1F) {
            nivel.playSound(null, getX(), getY(), getZ(), SoundEvents.RAVAGER_STEP, SoundSource.HOSTILE, 2.5F, 0.45F);
        }

        // escolher um poder
        if (esperaGolpe > 0) esperaGolpe--;
        if (espera > 0) espera--;
        if (alvo != null && a == NADA) {
            double d = alvo.distanceTo(this);
            if (d < 9.0 && esperaGolpe <= 0) {
                comecar(GOLPE, alvo);
                esperaGolpe = 26;
            } else if (espera <= 0 && d < 40.0) {
                int qtsPerto = this.level().getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(16.0), this::presa).size();
                int escolha;
                if (qtsPerto >= 3 && this.random.nextInt(2) == 0) escolha = RUGIDO;
                else {
                    int[] opcoes = {RAIO, EXPLOSAO, AGARRAR, ESPINHOS, RAIO, ESPINHOS};
                    escolha = opcoes[this.random.nextInt(opcoes.length)];
                    if (escolha == AGARRAR && d < 10) escolha = ESPINHOS;
                }
                comecar(escolha, alvo);
                espera = 70 + this.random.nextInt(60);
                nivel.playSound(null, getX(), getY() + 10, getZ(), escolha == RUGIDO ? SoundEvents.WARDEN_ROAR : SoundEvents.EVOKER_PREPARE_ATTACK,
                        SoundSource.HOSTILE, 4.0F, escolha == RUGIDO ? 0.5F : 0.4F);
            }
        }
        if (this.tickCount % 200 == 0 && this.random.nextInt(2) == 0) {
            nivel.playSound(null, getX(), getY() + 10, getZ(), SoundEvents.WARDEN_AMBIENT, SoundSource.HOSTILE, 4.0F, 0.35F);
        }
    }

    private void brasasNoCliente() {
        if (this.random.nextInt(2) != 0) return;
        double ang = this.random.nextDouble() * Math.PI * 2, r = 1 + this.random.nextDouble() * 6;
        this.level().addParticle(this.random.nextInt(3) == 0 ? ParticleTypes.SMALL_FLAME : ParticleTypes.ASH, getX() + Math.cos(ang) * r,
                getY() + this.random.nextDouble() * 9, getZ() + Math.sin(ang) * r, 0, 0.03, 0);
    }

    // ---------------- Os poderes ----------------

    private Vec3 ondeAcertar() {
        LivingEntity alvo = this.getTarget();
        if (alvo != null && alvo.isAlive()) return alvo.position();
        return alvoDoPoder != null ? alvoDoPoder : this.position().add(this.getLookAngle().scale(8));
    }

    private void agir(ServerLevel nivel, int a) {
        Vec3 p = ondeAcertar();
        LivingEntity alvo = this.getTarget();
        float forca = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
        switch (a) {
            case GOLPE -> {
                // o tentáculo desce: esmaga quem está no ponto e abre o que está em volta (menos o chão)
                Vec3 onde = alvo != null && alvo.distanceTo(this) < 11 ? alvo.position()
                        : this.position().add(this.getLookAngle().multiply(1, 0, 1).normalize().scale(6));
                ferirEmVolta(nivel, onde, 4.0, forca, 1.6, 0.6);
                derrubar(nivel, new AABB(onde.x - 3, onde.y, onde.z - 3, onde.x + 3, onde.y + 5, onde.z + 3), 200);
                nivel.sendParticles(ParticleTypes.EXPLOSION, onde.x, onde.y + 0.5, onde.z, 3, 1.2, 0.3, 1.2, 0.0);
                poeira(nivel, onde, 40);
                nivel.playSound(null, onde.x, onde.y, onde.z, SoundEvents.WARDEN_ATTACK_IMPACT, SoundSource.HOSTILE, 3.0F, 0.5F);
                nivel.playSound(null, onde.x, onde.y, onde.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.5F, 0.6F);
            }
            case RAIO -> {
                // três raios, um atrás do outro, em volta do alvo
                for (int i = 0; i < 3; i++) {
                    LightningBolt b = EntityType.LIGHTNING_BOLT.create(nivel);
                    if (b == null) continue;
                    double ox = i == 0 ? 0 : (this.random.nextDouble() - 0.5) * 6, oz = i == 0 ? 0 : (this.random.nextDouble() - 0.5) * 6;
                    BlockPos chao = nivel.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                            BlockPos.containing(p.x + ox, p.y, p.z + oz));
                    b.moveTo(Vec3.atBottomCenterOf(chao));
                    nivel.addFreshEntity(b);
                }
                ferirEmVolta(nivel, p, 3.0, forca * 0.6F, 0.3, 0.2);
            }
            case EXPLOSAO -> {
                nivel.explode(this, p.x, p.y + 0.5, p.z, 4.5F, false, Level.ExplosionInteraction.NONE);
                derrubar(nivel, new AABB(p.x - 5, p.y - 1, p.z - 5, p.x + 5, p.y + 7, p.z + 5), 400);
                nivel.sendParticles(ParticleTypes.EXPLOSION_EMITTER, p.x, p.y + 1, p.z, 1, 0, 0, 0, 0);
                nivel.sendParticles(ParticleTypes.LARGE_SMOKE, p.x, p.y + 1, p.z, 40, 2, 2, 2, 0.05);
            }
            case RUGIDO -> {
                // a onda: derruba tudo em volta, escurece a vista e abre as construções perto dele
                Vec3 c = this.position();
                for (LivingEntity e : nivel.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(18.0), this::presa)) {
                    double d = Math.max(1.0, e.distanceTo(this));
                    float dano = (float) (forca * 0.9 * (1.0 - Math.min(0.8, d / 22.0)));
                    e.hurt(this.damageSources().mobAttack(this), dano);
                    Vec3 fora = e.position().subtract(c).multiply(1, 0, 1).normalize();
                    e.push(fora.x * 2.4, 0.9, fora.z * 2.4);
                    e.hurtMarked = true;
                    e.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 160, 0));
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 2));
                }
                derrubar(nivel, this.getBoundingBox().inflate(9.0, 2.0, 9.0), 500);
                for (int i = 0; i < 48; i++) {
                    double ang = Math.PI * 2 * i / 48;
                    nivel.sendParticles(ParticleTypes.SONIC_BOOM, c.x + Math.cos(ang) * 7, c.y + 1.5, c.z + Math.sin(ang) * 7, 1, 0, 0, 0, 0);
                }
                nivel.playSound(null, c.x, c.y, c.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 5.0F, 0.5F);
            }
            case AGARRAR -> {
                // um tentáculo chicoteia, pega o alvo e o arrasta até ele
                if (alvo != null && alvo.distanceTo(this) < 32) {
                    Vec3 puxa = this.position().add(0, 2, 0).subtract(alvo.position());
                    double d = puxa.length();
                    alvo.setDeltaMovement(puxa.scale(Math.min(2.6, d * 0.12) / Math.max(1.0, d)).add(0, 0.6, 0));
                    alvo.hurtMarked = true;
                    alvo.hurt(this.damageSources().mobAttack(this), forca * 0.5F);
                    alvo.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 4));
                    nivel.sendParticles(ParticleTypes.SQUID_INK, alvo.getX(), alvo.getY() + 1, alvo.getZ(), 30, 0.6, 0.8, 0.6, 0.1);
                    nivel.playSound(null, alvo.getX(), alvo.getY(), alvo.getZ(), SoundEvents.ELDER_GUARDIAN_HURT, SoundSource.HOSTILE, 2.0F, 0.5F);
                }
            }
            case ESPINHOS -> {
                // o chão se abre em espinhos de sombra debaixo do alvo e em volta
                for (int i = 0; i < 9; i++) {
                    double ang = Math.PI * 2 * i / 9, r = i == 0 ? 0 : 2.5;
                    Vec3 q = p.add(Math.cos(ang) * r, 0, Math.sin(ang) * r);
                    nivel.sendParticles(ParticleTypes.SCULK_SOUL, q.x, q.y + 0.3, q.z, 6, 0.3, 1.2, 0.3, 0.05);
                    nivel.sendParticles(ParticleTypes.LAVA, q.x, q.y + 0.3, q.z, 3, 0.3, 0.2, 0.3, 0.0);
                    poeira(nivel, q, 8);
                }
                for (LivingEntity e : nivel.getEntitiesOfClass(LivingEntity.class, new AABB(p.x - 4, p.y - 1, p.z - 4, p.x + 4, p.y + 4, p.z + 4),
                        this::presa)) {
                    e.hurt(this.damageSources().mobAttack(this), forca * 0.8F);
                    e.setDeltaMovement(e.getDeltaMovement().add(0, 1.3, 0));
                    e.hurtMarked = true;
                }
                derrubar(nivel, new AABB(p.x - 3, p.y, p.z - 3, p.x + 3, p.y + 4, p.z + 3), 150);
                nivel.playSound(null, p.x, p.y, p.z, SoundEvents.EVOKER_FANGS_ATTACK, SoundSource.HOSTILE, 3.0F, 0.5F);
                nivel.playSound(null, p.x, p.y, p.z, SoundEvents.WARDEN_EMERGE, SoundSource.HOSTILE, 2.0F, 0.8F);
            }
            default -> {
            }
        }
    }

    private void ferirEmVolta(ServerLevel nivel, Vec3 onde, double raio, float dano, double empurra, double sobe) {
        for (LivingEntity e : nivel.getEntitiesOfClass(LivingEntity.class, new AABB(onde, onde).inflate(raio, raio + 2, raio), this::presa)) {
            e.hurt(this.damageSources().mobAttack(this), dano);
            Vec3 fora = e.position().subtract(this.position()).multiply(1, 0, 1);
            fora = fora.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : fora.normalize();
            e.push(fora.x * empurra, sobe, fora.z * empurra);
            e.hurtMarked = true;
        }
    }

    private void poeira(ServerLevel nivel, Vec3 onde, int n) {
        BlockState b = nivel.getBlockState(BlockPos.containing(onde.x, onde.y - 0.5, onde.z));
        if (b.isAir()) b = Blocks.DIRT.defaultBlockState();
        nivel.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, b), onde.x, onde.y + 0.2, onde.z, n, 1.5, 0.3, 1.5, 0.2);
    }

    // ---------------- Quebrar construções (nunca o chão) ----------------

    /** É chão (terreno natural): terra, pedra, areia, cascalho, argila, minérios, gelo, neve, bedrock, terracota, nether, end... */
    public static boolean chao(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.BASE_STONE_NETHER) || s.is(BlockTags.SAND)
                || s.is(Tags.Blocks.ORES) || s.is(BlockTags.TERRACOTTA) || s.is(BlockTags.SNOW) || s.is(BlockTags.ICE)
                || s.is(BlockTags.NYLIUM) || s.is(Blocks.GRAVEL) || s.is(Blocks.CLAY) || s.is(Blocks.BEDROCK) || s.is(Blocks.SANDSTONE)
                || s.is(Blocks.RED_SANDSTONE) || s.is(Blocks.END_STONE) || s.is(Blocks.SOUL_SAND) || s.is(Blocks.SOUL_SOIL)
                || s.is(Blocks.MAGMA_BLOCK) || s.is(Blocks.CALCITE) || s.is(Blocks.DRIPSTONE_BLOCK) || s.is(Blocks.FARMLAND)
                || s.is(Blocks.DIRT_PATH) || s.is(Blocks.OBSIDIAN) || s.is(Blocks.SMOOTH_BASALT) || s.is(Blocks.AMETHYST_BLOCK)
                || s.is(Blocks.BUDDING_AMETHYST) || s.is(Blocks.POWDER_SNOW);
    }

    /** Quebra o que não é chão dentro da caixa (só do pé dele para cima: ele não cava). */
    private void derrubar(ServerLevel nivel, AABB caixa, int orcamento) {
        int pe = Mth.floor(this.getY());
        int x0 = Mth.floor(caixa.minX), x1 = Mth.floor(caixa.maxX), y0 = Math.max(Mth.floor(caixa.minY), pe), y1 = Mth.floor(caixa.maxY);
        int z0 = Mth.floor(caixa.minZ), z1 = Mth.floor(caixa.maxZ);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int y = y1; y >= y0 && orcamento > 0; y--) {
            for (int x = x0; x <= x1 && orcamento > 0; x++) {
                for (int z = z0; z <= z1 && orcamento > 0; z++) {
                    m.set(x, y, z);
                    if (!nivel.isLoaded(m)) continue;
                    BlockState s = nivel.getBlockState(m);
                    if (s.isAir() || !s.getFluidState().isEmpty() || chao(s) || s.getDestroySpeed(nivel, m) < 0) continue;
                    nivel.destroyBlock(m, false, this);
                    orcamento--;
                }
            }
        }
    }

    // ---------------- Dano, chefe, salvar ----------------

    @Override
    public boolean hurt(DamageSource fonte, float dano) {
        // os próprios raios e explosões não o ferem; nem cair, nem sufocar, nem afogar
        if (fonte.is(DamageTypeTags.IS_LIGHTNING) || fonte.is(DamageTypes.IN_WALL) || fonte.is(DamageTypes.FALL)
                || fonte.is(DamageTypes.DROWN) || fonte.is(DamageTypes.CRAMMING)) return false;
        if (fonte.is(DamageTypeTags.IS_EXPLOSION) && fonte.getEntity() == this) return false;
        if (fonte.getEntity() instanceof FilhoAzathoth) return false;
        boolean r = super.hurt(fonte, dano);
        if (r && fonte.getEntity() instanceof LivingEntity quem && presa(quem) && this.getTarget() == null) this.setTarget(quem);
        return r;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    @Override
    public boolean removeWhenFarAway(double d) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.WARDEN_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource fonte) {
        return SoundEvents.WARDEN_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WITHER_DEATH;
    }

    @Override
    protected float getSoundVolume() {
        return 4.0F;
    }

    @Override
    public float getVoicePitch() {
        return 0.45F;
    }

    @Override
    public void startSeenByPlayer(ServerPlayer p) {
        super.startSeenByPlayer(p);
        barra.addPlayer(p);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer p) {
        super.stopSeenByPlayer(p);
        barra.removePlayer(p);
    }

    @Override
    public void setCustomName(net.minecraft.network.chat.Component nome) {
        super.setCustomName(nome);
        barra.setName(this.getDisplayName());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (this.hasCustomName()) barra.setName(this.getDisplayName());
    }
}
