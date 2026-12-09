package com.onipotencia.entity;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * O Herobrine Cósmico: a skin de galáxia (em alta, com a camada de fora em 3D), o dobro do tamanho de um jogador,
 * flutuando e caçando sem parar. 87 octilhões de vida. Super agressivo: quase não descansa entre um poder e outro,
 * repete os poderes em sequência (dois, três buracos de minhoca seguidos...) e, na última fase, solta meteoros junto
 * com cada poder. Os poderes deixam coisas no mundo de verdade (rochas em brasa, um buraco negro com disco de acreção,
 * feixes, cascas de luz, constelações, portais, nebulosas), e nenhum quebra blocos.
 */
public class HerobrineCosmico extends ChefeCosmico {
    public static final float LARGURA = 1.2F, ALTURA = 3.6F, ESCALA = 2.0F;
    public static final BigDecimal VIDA_MAX = new BigDecimal("87e27").setScale(0, RoundingMode.UNNECESSARY);

    public static final int NADA = 0, GOLPE = 1, METEOROS = 2, SINGULARIDADE = 3, SUPERNOVA = 4, CONSTELACAO = 5, QUASAR = 6,
            GRAVIDADE = 7, MINHOCA = 8, NEBULOSA = 9, BIG_BANG = 10, INVOCAR = 11;
    public static final int[] DURACAO = {1, 10, 40, 30, 50, 40, 46, 50, 18, 20, 110, 24};
    public static final String[] NOMES = {"", "golpe", "meteoros", "singularidade", "supernova", "constelacao", "quasar",
            "gravidade", "minhoca", "nebulosa", "big_bang", "invocar"};

    private int espera = 40, esperaGolpe = 0, esperaBigBang = 200, esperaInvocar = 100, proximaBusca = 0, ultima = NADA, repetir = 0;
    private Vec3 ancora, destinoMinhoca;
    private double angOrbita;
    private final double[] yawQuasar = new double[2];
    private double pitchQuasar;
    private EfeitoCosmico feixe1, feixe2, estrela, portalA, portalB, casca;
    private final List<UUID> levantados = new ArrayList<>();

    public HerobrineCosmico(EntityType<? extends HerobrineCosmico> tipo, Level level) {
        super(tipo, level, BossEvent.BossBarColor.PURPLE);
        this.setNoGravity(true);
        this.angOrbita = this.random.nextDouble() * Math.PI * 2;
    }

    public static AttributeSupplier.Builder atributos() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 1024.0)
                .add(Attributes.ATTACK_DAMAGE, 300.0)
                .add(Attributes.MOVEMENT_SPEED, 0.4)
                .add(Attributes.FLYING_SPEED, 0.8)
                .add(Attributes.FOLLOW_RANGE, 128.0)
                .add(Attributes.ARMOR, 30.0)
                .add(Attributes.ARMOR_TOUGHNESS, 20.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    protected BigDecimal vidaMaxima() {
        return VIDA_MAX;
    }

    @Override
    protected String chaveBarra() {
        return "onipotencia.chefe.barra.herobrine";
    }

    /** 0 a 1: em que ponto da ação ele está. */
    public float faseDaAcao(float pt) {
        int a = acao();
        if (a <= NADA || a >= DURACAO.length) return 0;
        return Mth.clamp((this.tickCount - inicioAcao() + pt) / DURACAO[a], 0.0F, 1.0F);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return this.getBoundingBox().inflate(3.0);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 256.0 * 256.0;
    }

    @Override
    protected void mudouDeFase(int f) {
        avisar(Component.translatable("onipotencia.herobrine.fase" + f).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC), false, 128);
        som(SoundEvents.ENDER_DRAGON_GROWL, 8.0F, 0.5F);
        if (this.level() instanceof ServerLevel n) {
            Vec3 c = centro();
            part(n, ParticleTypes.FLASH, c.x, c.y, c.z, 3, 1, 1, 1, 0);
            part(n, ParticleTypes.END_ROD, c.x, c.y, c.z, 200, 0.5, 0.5, 0.5, 0.8);
            Onda o = new Onda(n, c, 24.0, 2.0, forca(), 0xC080FF, 0);
            efeitos.add(o);
        }
        esperaBigBang = 0;
    }

    // =====================================================================
    // O tique
    // =====================================================================

    @Override
    protected void registerGoals() {
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (this.level().isClientSide()) {
            auraNoCliente();
            return;
        }
        ServerLevel nivel = (ServerLevel) this.level();
        if (this.isDeadOrDying()) return;
        atualizarBarra();
        tickEfeitos(nivel);

        LivingEntity alvo = this.getTarget();
        if (alvo != null && (!alvo.isAlive() || !atingivel(alvo) || alvo.distanceToSqr(this) > 160 * 160 || alvo.level() != nivel)) {
            this.setTarget(null);
            alvo = null;
        }
        if (--proximaBusca <= 0) {
            proximaBusca = 8;
            LivingEntity novo = procurar(96.0);
            if (novo != null && (alvo == null || novo.distanceToSqr(this) < alvo.distanceToSqr(this) * 0.5)) {
                this.setTarget(novo);
                alvo = novo;
            }
        }

        int a = acao();
        if (a != NADA) {
            int t = this.tickCount - inicioAcao();
            agir(nivel, a, t, alvo);
            if (t >= DURACAO[a]) {
                fimDaAcao(a);
                parar();
                if (repetir > 0 && alvo != null && a != GOLPE && a != BIG_BANG) {
                    repetir--;
                    comecar(a); // de novo, sem descanso
                }
            }
        }
        a = acao();
        voar(alvo, a);

        if (esperaGolpe > 0) esperaGolpe--;
        if (espera > 0) espera--;
        if (esperaBigBang > 0) esperaBigBang--;
        if (esperaInvocar > 0) esperaInvocar--;
        if (alvo != null && a == NADA) escolher(nivel, alvo);
        if (this.tickCount % 120 == 0) som(SoundEvents.BEACON_AMBIENT, 3.0F, 0.5F);
    }

    private void voar(LivingEntity alvo, int a) {
        Vec3 destino;
        if (alvo != null) {
            angOrbita += 0.015 + 0.01 * fase();
            if (a == GOLPE || a == MINHOCA) {
                Vec3 fora = this.position().subtract(alvo.position()).multiply(1, 0, 1);
                fora = fora.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : fora.normalize();
                destino = alvo.position().add(fora.scale(2.0)).add(0, 0.4, 0);
            } else {
                double r = 7.0 - fase();
                destino = alvo.position().add(Math.cos(angOrbita) * r, 4.0 + Math.sin(this.tickCount * 0.07) * 1.5, Math.sin(angOrbita) * r);
            }
            this.getLookControl().setLookAt(alvo, 60.0F, 60.0F);
            if (a != QUASAR) {
                double dx = alvo.getX() - getX(), dz = alvo.getZ() - getZ();
                float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
                this.setYRot(yaw);
                this.yBodyRot = yaw;
                this.yHeadRot = yaw;
            }
        } else {
            if (ancora == null) ancora = this.position();
            destino = ancora.add(0, Math.sin(this.tickCount * 0.04) * 0.8, 0);
        }
        boolean parado = a == SUPERNOVA || a == QUASAR || a == BIG_BANG;
        Vec3 v = this.getDeltaMovement();
        if (!parado) {
            Vec3 d = destino.subtract(this.position());
            double dist = d.length();
            if (dist > 0.3) v = v.add(d.scale(Math.min(0.08 + 0.035 * fase(), dist * 0.04) / dist));
        } else {
            v = v.scale(0.6);
            if (a == BIG_BANG && this.tickCount - inicioAcao() < 60) v = v.add(0, 0.05, 0);
        }
        if (this.horizontalCollision) v = v.add(0, 0.15, 0);
        this.setDeltaMovement(v);
    }

    @Override
    public void travel(Vec3 entrada) {
        if (this.isControlledByLocalInstance()) {
            this.move(MoverType.SELF, this.getDeltaMovement());
            this.setDeltaMovement(this.getDeltaMovement().scale(0.88));
        }
        this.calculateEntityAnimation(false);
    }

    @Override
    public boolean causeFallDamage(float distancia, float mult, DamageSource fonte) {
        return false;
    }

    @Override
    protected void checkFallDamage(double y, boolean chao, BlockState estado, BlockPos pos) {
    }

    @Override
    public boolean onClimbable() {
        return false;
    }

    private void escolher(ServerLevel n, LivingEntity alvo) {
        double d = alvo.distanceTo(this);
        int f = fase();
        if (d < 6.0 && esperaGolpe <= 0) {
            comecar(GOLPE);
            esperaGolpe = 8;
            return;
        }
        if (espera > 0) return;
        int escolha;
        if (f >= 2 && esperaBigBang <= 0) {
            escolha = BIG_BANG;
            esperaBigBang = f >= 3 ? 260 : 420;
            repetir = 0;
        } else if (esperaInvocar <= 0 && servosVivos(n) < 3) {
            escolha = INVOCAR;
            esperaInvocar = 600;
            repetir = 0;
        } else {
            int[] op = d > 30 ? new int[]{MINHOCA, METEOROS, QUASAR, MINHOCA, CONSTELACAO}
                    : new int[]{METEOROS, SINGULARIDADE, SUPERNOVA, CONSTELACAO, QUASAR, GRAVIDADE, MINHOCA, NEBULOSA, METEOROS, QUASAR};
            escolha = op[this.random.nextInt(op.length)];
            if (escolha == ultima) escolha = op[this.random.nextInt(op.length)];
            // usa o mesmo poder várias vezes seguidas
            repetir = escolha == MINHOCA ? 2 + this.random.nextInt(2) : this.random.nextInt(f + 1);
        }
        ultima = escolha;
        comecar(escolha);
        espera = DURACAO[escolha] * (repetir + 1) + (f == 1 ? 6 + this.random.nextInt(10) : f == 2 ? 3 + this.random.nextInt(7) : this.random.nextInt(5));
        anunciar("onipotencia.cosmico.ataque." + NOMES[escolha], 96);
        // última fase: junto com cada poder, uma leva de meteoros
        if (f >= 3 && escolha != METEOROS) for (int i = 0; i < 6; i++) meteoro(n, alvo.position(), 10.0);
    }

    private Vec3 centro() {
        return this.position().add(0, ALTURA * 0.55, 0);
    }

    private Vec3 maos() {
        return this.getEyePosition().add(this.getLookAngle().scale(1.6)).add(0, -0.8, 0);
    }

    // =====================================================================
    // Os poderes
    // =====================================================================

    private void agir(ServerLevel n, int a, int t, LivingEntity alvo) {
        Vec3 p = alvo != null ? alvo.position() : this.position().add(this.getLookAngle().scale(8));
        switch (a) {
            case GOLPE -> {
                if (t == 5 && alvo != null && alvo.distanceTo(this) < 7.5) {
                    alvo.hurt(this.damageSources().mobAttack(this), forca());
                    alvo.hurt(magia(), forca());
                    empurrar(alvo, this.position(), 3.0, 0.7);
                    Vec3 q = alvo.position().add(0, 1, 0);
                    efeitos.add(new Onda(n, q, 5.0, 0.9, 0, 0xD0A0FF, 0));
                    part(n, ParticleTypes.FLASH, q.x, q.y, q.z, 1, 0, 0, 0, 0);
                    part(n, ParticleTypes.END_ROD, q.x, q.y, q.z, 40, 0.3, 0.3, 0.3, 0.5);
                    somEm(n, q, SoundEvents.PLAYER_ATTACK_STRONG, 3.0F, 0.5F);
                    somEm(n, q, SoundEvents.AMETHYST_BLOCK_BREAK, 4.0F, 0.5F);
                }
            }
            case METEOROS -> {
                if (t == 0) som(SoundEvents.BEACON_ACTIVATE, 5.0F, 0.5F);
                if (t >= 2 && t <= 36 && t % 2 == 0 && alvo != null) {
                    Vec3 previsto = p.add(alvo.getDeltaMovement().multiply(1, 0, 1).scale(14));
                    meteoro(n, previsto, 9.0);
                }
            }
            case SINGULARIDADE -> {
                if (t == 0) {
                    som(SoundEvents.BEACON_DEACTIVATE, 5.0F, 0.5F);
                    som(SoundEvents.PORTAL_TRIGGER, 4.0F, 0.6F);
                }
                if (t == 8) buracoNegro(n, p.add(0, 2.0, 0), 2.4F);
            }
            case SUPERNOVA -> supernova(n, t);
            case CONSTELACAO -> {
                if (t == 0) {
                    efeitos.add(new Constelacao(n, p));
                    if (fase() >= 2) {
                        Vec3 outro = p.add((this.random.nextDouble() - 0.5) * 16, 0, (this.random.nextDouble() - 0.5) * 16);
                        efeitos.add(new Constelacao(n, outro));
                    }
                }
            }
            case QUASAR -> quasar(n, t, alvo);
            case GRAVIDADE -> gravidade(n, t);
            case MINHOCA -> minhoca(n, t, alvo);
            case NEBULOSA -> {
                if (t == 0) som(SoundEvents.AMETHYST_BLOCK_RESONATE, 5.0F, 0.5F);
                if (t == 4) efeitos.add(new Nebulosa(n, p.add(0, 1.5, 0), 11.0F, 140));
            }
            case BIG_BANG -> bigBang(n, t);
            case INVOCAR -> {
                if (t == 0) som(SoundEvents.EVOKER_PREPARE_SUMMON, 5.0F, 0.5F);
                if (t == 14) {
                    int qtd = fase() >= 2 ? 2 : 1;
                    for (int i = 0; i < qtd; i++) {
                        ServoHumano h = com.onipotencia.ModEntities.HEROBRINE_NORMAL.get().create(n);
                        if (h == null) continue;
                        Vec3 o = p.add((this.random.nextDouble() - 0.5) * 8, 0, (this.random.nextDouble() - 0.5) * 8);
                        int y = n.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(o.x), Mth.floor(o.z));
                        h.moveTo(o.x, y, o.z, this.random.nextFloat() * 360, 0);
                        novoServo(h, alvo);
                        n.addFreshEntity(h);
                        net.minecraft.world.entity.LightningBolt raio = net.minecraft.world.entity.EntityType.LIGHTNING_BOLT.create(n);
                        if (raio != null) {
                            raio.moveTo(o.x, y, o.z);
                            raio.setVisualOnly(true);
                            n.addFreshEntity(raio);
                        }
                        part(n, ParticleTypes.LARGE_SMOKE, o.x, y + 1, o.z, 40, 0.4, 1.0, 0.4, 0.02);
                    }
                    som(SoundEvents.EVOKER_CAST_SPELL, 5.0F, 0.5F);
                }
            }
            default -> {
            }
        }
    }

    private void fimDaAcao(int a) {
        if (a == QUASAR) {
            tirar(feixe1);
            tirar(feixe2);
            feixe1 = feixe2 = null;
        }
        if (a == SUPERNOVA || a == BIG_BANG) {
            tirar(estrela);
            estrela = null;
        }
        if (a == MINHOCA) {
            tirar(portalA);
            tirar(portalB);
            portalA = portalB = null;
        }
    }

    private void meteoro(ServerLevel n, Vec3 em, double espalhar) {
        double ang = this.random.nextDouble() * Math.PI * 2, r = this.random.nextDouble() * espalhar;
        Vec3 chao = em.add(Math.cos(ang) * r, 0, Math.sin(ang) * r);
        Vec3 de = chao.add((this.random.nextDouble() - 0.5) * 30, 45 + this.random.nextDouble() * 15, (this.random.nextDouble() - 0.5) * 30);
        efeitos.add(new Meteoro(n, de, chao.subtract(de).normalize().scale(1.8), 1.0F + this.random.nextFloat() * 0.8F));
    }

    private void supernova(ServerLevel n, int t) {
        Vec3 c = centro();
        if (t == 0) estrela = visual(n, EfeitoCosmico.ESTRELA, c, 0.6F, 0x9FB8FF);
        if (t < 36) {
            if (estrela != null) {
                float k = t / 36.0F;
                estrela.mover(c).raio(0.6F + 3.4F * k * k * (1 + 0.08F * Mth.sin(t * 1.7F))).forca(k * 1.5F).cor(t > 24 ? 0xFF8050 : 0x9FB8FF);
            }
            for (int i = 0; i < 6; i++) {
                Vec3 o = aleatorioNaEsfera(14.0);
                part(n, ParticleTypes.END_ROD, c.x + o.x, c.y + o.y, c.z + o.z, 0, -o.x, -o.y, -o.z, 0.08);
            }
            if (t % 6 == 0) som(SoundEvents.BEACON_POWER_SELECT, 5.0F, 0.5F + t / 36.0F);
            return;
        }
        if (t != 36) return;
        tirar(estrela);
        estrela = null;
        part(n, ParticleTypes.FLASH, c.x, c.y, c.z, 6, 2, 2, 2, 0);
        part(n, ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 3, 2, 2, 2, 0);
        part(n, ParticleTypes.END_ROD, c.x, c.y, c.z, 250, 0.3, 0.3, 0.3, 1.3);
        part(n, ParticleTypes.FLAME, c.x, c.y, c.z, 150, 0.3, 0.3, 0.3, 1.0);
        som(SoundEvents.GENERIC_EXPLODE.value(), 8.0F, 0.5F);
        som(SoundEvents.LIGHTNING_BOLT_THUNDER, 8.0F, 0.6F);
        for (LivingEntity e : n.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(32.0), this::atingivel)) {
            e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0));
        }
        efeitos.add(new Onda(n, c, 32.0, 2.0, forca(), 0xFFFFFF, c.y - this.getY() + 0.1));
        efeitos.add(new Onda(n, c, 26.0, 1.5, 0, 0xFF7040, c.y - this.getY() + 0.1));
    }

    private void quasar(ServerLevel n, int t, LivingEntity alvo) {
        Vec3 mao = maos();
        int feixes = fase() >= 2 ? 2 : 1;
        if (t == 0) {
            som(SoundEvents.BEACON_ACTIVATE, 5.0F, 2.0F);
            som(SoundEvents.GUARDIAN_ATTACK, 5.0F, 0.5F);
        }
        if (t < 10) {
            for (int i = 0; i < 4; i++) {
                Vec3 o = aleatorioNaEsfera(3.0);
                part(n, ParticleTypes.END_ROD, mao.x + o.x, mao.y + o.y, mao.z + o.z, 0, -o.x, -o.y, -o.z, 0.12);
            }
            if (t == 9) {
                Vec3 mira = alvo != null ? alvo.position().add(0, alvo.getBbHeight() * 0.5, 0) : mao.add(this.getLookAngle().scale(10));
                Vec3 d = mira.subtract(mao);
                yawQuasar[0] = Math.atan2(d.z, d.x);
                yawQuasar[1] = yawQuasar[0];
                pitchQuasar = Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z));
                feixe1 = visual(n, EfeitoCosmico.FEIXE, mao, 0.9F, 0x66E0FF);
                if (feixes > 1) feixe2 = visual(n, EfeitoCosmico.FEIXE, mao, 0.9F, 0xB070FF);
            }
            return;
        }
        if (t > 44) return;
        float s = (t - 10) / 34.0F;
        for (int k = 0; k < feixes; k++) {
            EfeitoCosmico fx = k == 0 ? feixe1 : feixe2;
            double yaw = yawQuasar[k] + (k == 0 ? 1 : -1) * (-0.55 + 1.1 * s);
            Vec3 dir = new Vec3(Math.cos(yaw) * Math.cos(pitchQuasar), Math.sin(pitchQuasar), Math.sin(yaw) * Math.cos(pitchQuasar));
            if (k == 0) {
                this.setYRot((float) (yaw * Mth.RAD_TO_DEG) - 90.0F);
                this.yBodyRot = this.getYRot();
                this.yHeadRot = this.getYRot();
            }
            Vec3 fim = mao.add(dir.scale(64));
            HitResult hr = n.clip(new ClipContext(mao, fim, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            if (hr.getType() != HitResult.Type.MISS) fim = hr.getLocation();
            double comp = fim.distanceTo(mao);
            if (fx != null) fx.mover(mao).dir(dir).comp((float) comp).forca(Math.min(1.0F, (t - 9) / 4.0F));
            if (t % 2 == 0) {
                part(n, ParticleTypes.EXPLOSION, fim.x, fim.y, fim.z, 1, 0.4, 0.4, 0.4, 0);
                part(n, ParticleTypes.LAVA, fim.x, fim.y, fim.z, 3, 0.4, 0.4, 0.4, 0);
            }
            if (t % 10 == 2) somEm(n, fim, SoundEvents.BEACON_AMBIENT, 4.0F, 2.0F);
            if (t % 3 != 0) continue;
            AABB caixa = new AABB(mao, fim).inflate(2.0);
            for (LivingEntity e : n.getEntitiesOfClass(LivingEntity.class, caixa, this::atingivel)) {
                if (e.getBoundingBox().inflate(0.9).clip(mao, fim).isEmpty()) continue;
                e.hurt(magia(), forca());
                e.igniteForSeconds(5);
            }
        }
    }

    private void gravidade(ServerLevel n, int t) {
        if (t == 0) {
            levantados.clear();
            som(SoundEvents.ELDER_GUARDIAN_CURSE, 5.0F, 0.6F);
            efeitos.add(new Onda(n, this.position().add(0, 0.2, 0), 28.0, 2.5, 0, 0x8060FF, 0.1));
            for (LivingEntity e : n.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(28.0), this::atingivel)) {
                if (e.distanceTo(this) > 28.0) continue;
                levantados.add(e.getUUID());
                Vec3 v = e.getDeltaMovement();
                e.setDeltaMovement(v.x * 0.2, 1.6, v.z * 0.2);
                e.hurtMarked = true;
                e.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 28, 3));
                part(n, ParticleTypes.REVERSE_PORTAL, e.getX(), e.getY() + 1, e.getZ(), 40, 0.4, 1.5, 0.4, 0.05);
            }
            return;
        }
        if (t < 30) {
            if (t % 2 == 0) for (UUID u : levantados) {
                if (n.getEntity(u) instanceof LivingEntity e) part(n, ParticleTypes.REVERSE_PORTAL, e.getX(), e.getY(), e.getZ(), 5, 0.4, 0.2, 0.4, 0.02);
            }
            return;
        }
        if (t != 30) return;
        som(SoundEvents.WARDEN_SONIC_BOOM, 6.0F, 0.6F);
        for (UUID u : levantados) {
            if (!(n.getEntity(u) instanceof LivingEntity e) || !e.isAlive() || e.distanceTo(this) > 64) continue;
            e.removeEffect(MobEffects.LEVITATION);
            e.setDeltaMovement(0, -4.0, 0);
            e.hurtMarked = true;
            e.hurt(magia(), forca());
            efeitos.add(new Onda(n, e.position(), 6.0, 1.2, 0, 0xA080FF, 0));
        }
        levantados.clear();
    }

    private void minhoca(ServerLevel n, int t, LivingEntity alvo) {
        if (t == 0) {
            Vec3 olhar = alvo != null ? alvo.getLookAngle().multiply(1, 0, 1) : this.getLookAngle().multiply(1, 0, 1);
            olhar = olhar.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : olhar.normalize();
            Vec3 base = alvo != null ? alvo.position() : this.position();
            destinoMinhoca = base.subtract(olhar.scale(3.0)).add(0, 0.5, 0);
            if (!n.noCollision(this, this.getBoundingBox().move(destinoMinhoca.subtract(this.position())))) destinoMinhoca = base.add(0, 3.0, 0);
            Vec3 a = centro(), b = destinoMinhoca.add(0, ALTURA * 0.55, 0);
            Vec3 ab = b.subtract(a);
            Vec3 dirA = ab.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : ab.normalize();
            tirar(portalA);
            tirar(portalB);
            portalA = visual(n, EfeitoCosmico.PORTAL, a, 2.6F, 0xA050FF).dir(dirA).forca(0.0F);
            portalB = visual(n, EfeitoCosmico.PORTAL, b, 2.6F, 0x5080FF).dir(dirA.scale(-1)).forca(0.0F);
            som(SoundEvents.ENDERMAN_TELEPORT, 5.0F, 0.5F);
            somEm(n, b, SoundEvents.ENDERMAN_TELEPORT, 5.0F, 0.5F);
            return;
        }
        if (t <= 6) {
            float f = t / 6.0F;
            if (portalA != null) portalA.forca(f);
            if (portalB != null) portalB.forca(f);
            if (t < 6) return;
        }
        if (t == 6 && destinoMinhoca != null) {
            this.teleportTo(destinoMinhoca.x, destinoMinhoca.y, destinoMinhoca.z);
            this.setDeltaMovement(Vec3.ZERO);
            part(n, ParticleTypes.REVERSE_PORTAL, getX(), getY() + 1.8, getZ(), 120, 0.6, 1.4, 0.6, 0.3);
            return;
        }
        if (t > 10) {
            float f = Math.max(0, 1 - (t - 10) / 8.0F);
            if (portalA != null) portalA.forca(f);
            if (portalB != null) portalB.forca(f);
        }
        if (t != 9 || alvo == null || alvo.distanceTo(this) > 7.5) return;
        alvo.hurt(this.damageSources().mobAttack(this), forca());
        alvo.hurt(magia(), forca());
        alvo.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 100, 0));
        empurrar(alvo, this.position(), 2.2, 0.6);
        somEm(n, alvo.position(), SoundEvents.PLAYER_ATTACK_CRIT, 3.0F, 0.6F);
        somEm(n, alvo.position(), SoundEvents.ENDERMAN_SCREAM, 3.0F, 0.5F);
    }

    private void bigBang(ServerLevel n, int t) {
        Vec3 c = centro();
        if (t == 0) {
            som(SoundEvents.BEACON_DEACTIVATE, 8.0F, 0.5F);
            som(SoundEvents.ENDER_DRAGON_GROWL, 8.0F, 0.5F);
            for (Player q : n.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(96.0), this::atingivel)) {
                q.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 160, 0));
            }
            estrela = visual(n, EfeitoCosmico.ESTRELA, c, 5.0F, 0xC0A0FF);
        }
        if (t < 60) {
            float k = t / 60.0F;
            if (estrela != null) estrela.mover(c).raio(Math.max(0.15F, 5.0F * (1 - k * k))).forca(0.5F + k);
            for (int i = 0; i < 12; i++) {
                Vec3 o = aleatorioNaEsfera(40.0);
                part(n, ParticleTypes.END_ROD, c.x + o.x, c.y + o.y, c.z + o.z, 0, -o.x, -o.y, -o.z, 0.05);
            }
            if (t % 15 == 0) som(SoundEvents.WARDEN_HEARTBEAT, 8.0F, 0.5F);
            return;
        }
        if (t < 70) {
            if (estrela != null) estrela.mover(c).raio(0.15F).forca(2.0F);
            return;
        }
        if (t != 70) return;
        tirar(estrela);
        estrela = null;
        part(n, ParticleTypes.FLASH, c.x, c.y, c.z, 10, 3, 3, 3, 0);
        part(n, ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 6, 4, 4, 4, 0);
        part(n, ParticleTypes.END_ROD, c.x, c.y, c.z, 400, 0.5, 0.5, 0.5, 1.8);
        som(SoundEvents.GENERIC_EXPLODE.value(), 12.0F, 0.3F);
        som(SoundEvents.LIGHTNING_BOLT_THUNDER, 12.0F, 0.4F);
        som(SoundEvents.WITHER_SPAWN, 8.0F, 0.6F);
        efeitos.add(new Onda(n, c, 70.0, 2.4, forca(), 0xFFFFFF, c.y - this.getY() + 0.1));
        efeitos.add(new Onda(n, c, 55.0, 1.8, 0, 0xB070FF, c.y - this.getY() + 0.1));
        efeitos.add(new Nebulosa(n, c, 26.0F, 120, false));
    }

    // =====================================================================
    // Efeitos que duram
    // =====================================================================

    /** Uma rocha em brasa que cai, e explode ao tocar o chão (ou alguém), sem quebrar nada. */
    private final class Meteoro implements Efeito {
        private Vec3 pos, vel;
        private final float raio;
        private final EfeitoCosmico ver;
        private int idade;

        Meteoro(ServerLevel n, Vec3 pos, Vec3 vel, float raio) {
            this.pos = pos;
            this.vel = vel;
            this.raio = raio;
            this.ver = visual(n, EfeitoCosmico.METEORO, pos, raio, 0).dir(vel);
        }

        @Override
        public boolean tick(ServerLevel n) {
            idade++;
            Vec3 prox = pos.add(vel);
            HitResult hr = n.clip(new ClipContext(pos, prox, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, HerobrineCosmico.this));
            boolean bateu = hr.getType() != HitResult.Type.MISS;
            if (bateu) prox = hr.getLocation();
            if (!bateu) bateu = !n.getEntitiesOfClass(LivingEntity.class, new AABB(prox, prox).inflate(raio + 0.6), HerobrineCosmico.this::atingivel).isEmpty();
            pos = prox;
            if (vel.length() < 3.6) vel = vel.scale(1.06);
            if (ver != null) ver.mover(pos).dir(vel);
            if (!bateu && idade < 100) return true;
            n.explode(HerobrineCosmico.this, pos.x, pos.y + 0.3, pos.z, 3.5F, false, Level.ExplosionInteraction.NONE);
            ferirEmVolta(n, pos, 4.5, forca(), 0.8, explosao());
            efeitos.add(new Onda(n, pos.add(0, 0.3, 0), 7.0, 0.9, 0, 0xFF8030, 0.2));
            part(n, ParticleTypes.LAVA, pos.x, pos.y + 0.5, pos.z, 14, 0.8, 0.4, 0.8, 0);
            part(n, ParticleTypes.LARGE_SMOKE, pos.x, pos.y + 0.5, pos.z, 12, 0.8, 0.6, 0.8, 0.05);
            return false;
        }

        @Override
        public void fim() {
            tirar(ver);
        }
    }

    /** Sete estrelas em volta do alvo; as linhas acendem e prendem quem está dentro. */
    private final class Constelacao implements Efeito {
        private final Vec3 base;
        private final List<Vec3> rel = new ArrayList<>();
        private final Vec3[] estrelas;
        private final double y0, y1;
        private final EfeitoCosmico ver;
        private int idade;

        Constelacao(ServerLevel n, Vec3 alvo) {
            int k = 7;
            estrelas = new Vec3[k];
            double ang0 = HerobrineCosmico.this.random.nextDouble() * Math.PI * 2;
            double mn = Double.MAX_VALUE, mx = -Double.MAX_VALUE;
            for (int i = 0; i < k; i++) {
                double a = ang0 + i * Math.PI * 2 / k + (HerobrineCosmico.this.random.nextDouble() - 0.5) * 0.5;
                double r = 5.0 + HerobrineCosmico.this.random.nextDouble() * 3.0;
                estrelas[i] = alvo.add(Math.cos(a) * r, 0.5 + HerobrineCosmico.this.random.nextDouble() * 3.0, Math.sin(a) * r);
                mn = Math.min(mn, estrelas[i].y);
                mx = Math.max(mx, estrelas[i].y);
            }
            y0 = mn - 2.0;
            y1 = mx + 2.5;
            base = alvo;
            for (Vec3 s : estrelas) rel.add(s.subtract(base));
            ver = visual(n, EfeitoCosmico.CONSTELACAO, base, 1.0F, 0xA0C0FF).forca(0.0F);
            if (ver != null) ver.pontos(rel, 1, true);
        }

        @Override
        public boolean tick(ServerLevel n) {
            idade++;
            int vis = Math.min(estrelas.length, idade / 3 + 1);
            if (ver != null) {
                ver.pontos(rel, vis, true);
                ver.forca(idade < 24 ? 0.0F : idade <= 40 ? 1.0F : Math.max(0, 1 - (idade - 40) / 15.0F));
            }
            if (idade <= estrelas.length * 3 && idade % 3 == 1) {
                Vec3 s = estrelas[Math.min(estrelas.length - 1, idade / 3)];
                somEm(n, s, SoundEvents.AMETHYST_BLOCK_CHIME, 4.0F, 0.8F + idade * 0.03F);
            }
            if (idade == 24) {
                for (Vec3 s : estrelas) part(n, ParticleTypes.FLASH, s.x, s.y, s.z, 1, 0, 0, 0, 0);
                somEm(n, base, SoundEvents.BEACON_ACTIVATE, 5.0F, 1.6F);
                somEm(n, base, SoundEvents.EVOKER_CAST_SPELL, 5.0F, 0.6F);
                for (LivingEntity e : n.getEntitiesOfClass(LivingEntity.class, new AABB(base, base).inflate(12.0, 7.0, 12.0), HerobrineCosmico.this::atingivel)) {
                    boolean dentro = e.getY() >= y0 && e.getY() <= y1 && dentro(e.getX(), e.getZ());
                    boolean naLinha = false;
                    Vec3 meio = e.position().add(0, e.getBbHeight() * 0.5, 0);
                    for (int i = 0; i < estrelas.length && !naLinha; i++) {
                        naLinha = distanciaAoSegmento(meio, estrelas[i], estrelas[(i + 1) % estrelas.length]) < 1.6;
                    }
                    if (!dentro && !naLinha) continue;
                    e.hurt(magia(), forca());
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 4));
                    if (dentro) e.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 25, 1));
                }
            }
            return idade < 56;
        }

        private boolean dentro(double x, double z) {
            boolean d = false;
            for (int i = 0, j = estrelas.length - 1; i < estrelas.length; j = i++) {
                Vec3 a = estrelas[i], b = estrelas[j];
                if ((a.z > z) != (b.z > z) && x < (b.x - a.x) * (z - a.z) / (b.z - a.z) + a.x) d = !d;
            }
            return d;
        }

        @Override
        public void fim() {
            tirar(ver);
        }
    }

    /** A nebulosa: nuvem colorida que cega, enfraquece e corrói (ou só o brilho que sobra do Big Bang). */
    private final class Nebulosa implements Efeito {
        private final Vec3 c;
        private final float raio;
        private final int vida;
        private final boolean fere;
        private final EfeitoCosmico ver;
        private int idade;

        Nebulosa(ServerLevel n, Vec3 c, float raio, int vida) {
            this(n, c, raio, vida, true);
        }

        Nebulosa(ServerLevel n, Vec3 c, float raio, int vida, boolean fere) {
            this.c = c;
            this.raio = raio;
            this.vida = vida;
            this.fere = fere;
            this.ver = visual(n, EfeitoCosmico.NEBULOSA, c, raio, 0).forca(0.0F);
        }

        @Override
        public boolean tick(ServerLevel n) {
            idade++;
            if (ver != null) ver.forca(Math.min(1.0F, Math.min(idade / 15.0F, (vida - idade) / 20.0F)));
            if (fere && idade % 15 == 0) {
                somEm(n, c, SoundEvents.AMETHYST_BLOCK_RESONATE, 4.0F, 0.5F);
                for (LivingEntity e : n.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(raio), HerobrineCosmico.this::atingivel)) {
                    if (e.position().distanceTo(c) > raio + 1) continue;
                    e.hurt(magia(), forca());
                    e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 50, 0));
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 2));
                    e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 50, 2));
                    e.addEffect(new MobEffectInstance(MobEffects.WITHER, 50, 1));
                }
            }
            return idade < vida;
        }

        @Override
        public void fim() {
            tirar(ver);
        }
    }

    /** A casca de luz que cresce (supernova, Big Bang, impactos): fere uma vez quem ela atravessa. */
    private final class Onda implements Efeito {
        private final Vec3 c;
        private final double max, passo;
        private final float dano;
        private final Set<UUID> atingidos = new HashSet<>();
        private final EfeitoCosmico ver;
        private double r = 0;

        Onda(ServerLevel n, Vec3 c, double max, double passo, float dano, int cor, double alturaDoChao) {
            this.c = c;
            this.max = max;
            this.passo = passo;
            this.dano = dano;
            this.ver = visual(n, EfeitoCosmico.CASCA, c, 0.5F, cor);
            if (ver != null) ver.comp((float) alturaDoChao);
        }

        @Override
        public boolean tick(ServerLevel n) {
            r += passo;
            if (ver != null) ver.raio((float) r).forca((float) Math.max(0, 1 - r / max));
            if (dano > 0) {
                for (LivingEntity e : n.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(r + 2), HerobrineCosmico.this::atingivel)) {
                    double d = e.position().add(0, e.getBbHeight() * 0.5, 0).distanceTo(c);
                    if (d > r + 1 || d < r - passo - 2 || !atingidos.add(e.getUUID())) continue;
                    e.hurt(explosao(), dano);
                    e.hurt(magia(), dano * 0.25F);
                    e.igniteForSeconds(8);
                    empurrar(e, c, 3.5, 1.0);
                }
            }
            return r < max;
        }

        @Override
        public void fim() {
            tirar(ver);
        }
    }

    private static double distanciaAoSegmento(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double t = Mth.clamp(p.subtract(a).dot(ab) / Math.max(1.0E-6, ab.lengthSqr()), 0.0, 1.0);
        return p.distanceTo(a.add(ab.scale(t)));
    }

    // =====================================================================
    // Cliente, morte, sons
    // =====================================================================

    private void auraNoCliente() {
        int a = acao();
        for (int i = 0; i < 2; i++) {
            this.level().addParticle(poeira(this.random.nextInt(CORES.length), 1.0F + this.random.nextFloat() * 0.8F),
                    getX() + (this.random.nextDouble() - 0.5) * LARGURA * 2, getY() + this.random.nextDouble() * ALTURA,
                    getZ() + (this.random.nextDouble() - 0.5) * LARGURA * 2, 0, 0, 0);
        }
        if (this.random.nextInt(3) == 0) {
            this.level().addParticle(ParticleTypes.END_ROD, getX() + (this.random.nextDouble() - 0.5) * 2.4,
                    getY() + this.random.nextDouble() * ALTURA, getZ() + (this.random.nextDouble() - 0.5) * 2.4, 0, 0.02, 0);
        }
        for (int k = 0; k < 2; k++) {
            double ang = this.tickCount * 0.15 + k * Math.PI;
            this.level().addParticle(poeira(k, 1.2F), getX() + Math.cos(ang) * 1.8, getY() + ALTURA * 0.5, getZ() + Math.sin(ang) * 1.8, 0, 0, 0);
        }
        if (a != NADA && a != GOLPE) {
            for (int i = 0; i < 3; i++) {
                double ox = (this.random.nextDouble() - 0.5) * 6, oy = this.random.nextDouble() * 5, oz = (this.random.nextDouble() - 0.5) * 6;
                this.level().addParticle(ParticleTypes.PORTAL, getX(), getY() + ALTURA * 0.9, getZ(), ox, oy - 2, oz);
            }
        }
    }

    @Override
    protected void tickDeath() {
        super.tickDeath();
        if (!(this.level() instanceof ServerLevel n)) return;
        Vec3 c = centro();
        for (int i = 0; i < 12; i++) {
            Vec3 o = aleatorioNaEsfera(6.0);
            part(n, ParticleTypes.END_ROD, c.x + o.x, c.y + o.y, c.z + o.z, 0, -o.x, -o.y, -o.z, 0.15);
        }
        if (this.deathTime == 19) {
            part(n, ParticleTypes.FLASH, c.x, c.y, c.z, 4, 1, 1, 1, 0);
            part(n, ParticleTypes.END_ROD, c.x, c.y, c.z, 300, 0.3, 0.3, 0.3, 1.2);
            som(SoundEvents.END_GATEWAY_SPAWN, 8.0F, 0.5F);
        }
    }

    @Override
    public void die(DamageSource fonte) {
        super.die(fonte);
        if (!this.level().isClientSide()) {
            avisar(Component.translatable("onipotencia.herobrine.morreu").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC), false, 160);
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel nivelLoot, DamageSource fonte, boolean jogador) {
        super.dropCustomDeathLoot(nivelLoot, fonte, jogador);
        this.spawnAtLocation(new ItemStack(Items.NETHER_STAR, 8));
        this.spawnAtLocation(new ItemStack(Items.END_CRYSTAL, 4));
        this.spawnAtLocation(new ItemStack(Items.AMETHYST_SHARD, 32));
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.AMETHYST_BLOCK_RESONATE;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource fonte) {
        return SoundEvents.AMETHYST_BLOCK_HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WITHER_DEATH;
    }

    @Override
    protected float getSoundVolume() {
        return 3.0F;
    }

    @Override
    public float getVoicePitch() {
        return 0.5F;
    }
}
