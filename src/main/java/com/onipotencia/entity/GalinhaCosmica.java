package com.onipotencia.entity;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * A Galinha Cósmica: uma galinha de uns 4 blocos feita de nebulosa e estrelas, com 1 octilhão de vida. Caça jogadores e
 * mobs e taca ovos cósmicos: se o ovo acerta, o dano é a vida dela; se erra (cai no chão), nasce ali uma Galinha
 * Corrompida, com mais vida, que sai bicando quem estiver perto. De perto, bica (com o mesmo dano). Também taca uma
 * chuva de ovos e um ovo que vira buraco negro (10 s).
 */
public class GalinhaCosmica extends ChefeCosmico {
    public static final float ESCALA = 6.0F;
    public static final BigDecimal VIDA_MAX = new BigDecimal("1e27").setScale(0, RoundingMode.UNNECESSARY);

    public static final int NADA = 0, BICAR = 1, OVOS = 2, CHUVA = 3, OVO_BURACO = 4;
    public static final int[] DURACAO = {1, 10, 20, 40, 20};
    public static final String[] NOMES = {"", "bicar", "ovos", "chuva", "buraco"};

    // as asas (no cliente)
    public float asa, velAsa, asaO, velAsaO, batendo = 1.0F;
    private int espera = 30, esperaBicar = 0, proximaBusca = 0;

    public GalinhaCosmica(EntityType<? extends GalinhaCosmica> tipo, Level level) {
        super(tipo, level, BossEvent.BossBarColor.PINK);
    }

    public static AttributeSupplier.Builder atributos() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 1024.0)
                .add(Attributes.ATTACK_DAMAGE, 100.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 96.0)
                .add(Attributes.ARMOR, 20.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    protected BigDecimal vidaMaxima() {
        return VIDA_MAX;
    }

    @Override
    protected String chaveBarra() {
        return "onipotencia.chefe.barra.galinha";
    }

    /** O dano dos ovos e das bicadas (a vida dela). */
    public float danoDoOvo() {
        return forca();
    }

    @Override
    protected void mudouDeFase(int f) {
        avisar(Component.translatable("onipotencia.galinha.fase" + f).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC), false, 128);
        som(SoundEvents.CHICKEN_HURT, 8.0F, 0.4F);
        espera = 0;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        // cai devagar, batendo as asas, como uma galinha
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
            if (acao() != NADA) asa += 0.8F;
            if (this.random.nextInt(3) == 0) {
                this.level().addParticle(poeira(this.random.nextInt(CORES.length), 1.5F), getX() + (random.nextDouble() - 0.5) * 3,
                        getY() + random.nextDouble() * 4, getZ() + (random.nextDouble() - 0.5) * 3, 0, 0, 0);
            }
            return;
        }
        ServerLevel nivel = (ServerLevel) this.level();
        if (this.isDeadOrDying()) return;
        atualizarBarra();
        tickEfeitos(nivel);

        LivingEntity alvo = this.getTarget();
        if (alvo != null && (!alvo.isAlive() || !atingivel(alvo) || alvo.distanceToSqr(this) > 96 * 96)) {
            this.setTarget(null);
            alvo = null;
        }
        if (--proximaBusca <= 0) {
            proximaBusca = 10;
            LivingEntity novo = procurar(48.0);
            if (novo != null && (alvo == null || novo.distanceToSqr(this) < alvo.distanceToSqr(this) * 0.5)) {
                this.setTarget(novo);
                alvo = novo;
            }
        }
        int a = acao();
        if (a != NADA) {
            int t = this.tickCount - inicioAcao();
            agir(nivel, a, t, alvo);
            if (t >= DURACAO[a]) parar();
        }
        if (alvo != null) {
            this.getLookControl().setLookAt(alvo, 30.0F, 30.0F);
            double d = alvo.distanceTo(this);
            if (d > 14 || (d > 3.5 && esperaBicar <= 0)) this.getNavigation().moveTo(alvo, d > 14 ? 1.3 : 1.6);
            else this.getNavigation().stop();
        }
        if (espera > 0) espera--;
        if (esperaBicar > 0) esperaBicar--;
        if (alvo != null && acao() == NADA) escolher(alvo);
    }

    private void escolher(LivingEntity alvo) {
        double d = alvo.distanceTo(this);
        if (d < 4.5 && esperaBicar <= 0) {
            comecar(BICAR);
            esperaBicar = 12;
            return;
        }
        if (espera > 0) return;
        int[] op = {OVOS, OVOS, CHUVA, OVOS, OVO_BURACO, CHUVA};
        int escolha = op[this.random.nextInt(op.length)];
        comecar(escolha);
        int f = fase();
        espera = DURACAO[escolha] + (f == 1 ? 15 + this.random.nextInt(15) : f == 2 ? 8 + this.random.nextInt(10) : 3 + this.random.nextInt(6));
        avisar(Component.translatable("onipotencia.galinha.ataque." + NOMES[escolha]).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), true, 64);
    }

    private Vec3 bico() {
        return this.getEyePosition().add(this.getLookAngle().scale(1.6));
    }

    private void agir(ServerLevel n, int a, int t, LivingEntity alvo) {
        switch (a) {
            case BICAR -> {
                if (t == 5 && alvo != null && alvo.distanceTo(this) < 6) {
                    alvo.hurt(this.damageSources().mobAttack(this), forca());
                    empurrar(alvo, this.position(), 1.2, 0.4);
                    somEm(n, alvo.position(), SoundEvents.CHICKEN_HURT, 3.0F, 0.5F);
                    part(n, ParticleTypes.CRIT, alvo.getX(), alvo.getY() + 1, alvo.getZ(), 20, 0.4, 0.4, 0.4, 0.3);
                }
            }
            case OVOS -> {
                if (alvo != null && (t == 4 || t == 10 || t == 16)) tacar(n, alvo.position().add(0, alvo.getBbHeight() * 0.5, 0), false, 1.7F, 2.0F);
                if (fase() >= 2 && alvo != null && (t == 7 || t == 13)) tacar(n, alvo.position().add(0, alvo.getBbHeight() * 0.5, 0), false, 1.7F, 5.0F);
            }
            case CHUVA -> {
                if (t == 0) som(SoundEvents.CHICKEN_AMBIENT, 8.0F, 0.4F);
                if (alvo != null && t >= 4 && t <= 36 && t % 2 == 0) {
                    double ang = this.random.nextDouble() * Math.PI * 2, r = this.random.nextDouble() * 9;
                    Vec3 cai = alvo.position().add(Math.cos(ang) * r, 0, Math.sin(ang) * r);
                    lancarEmArco(n, cai);
                }
            }
            case OVO_BURACO -> {
                if (t == 8 && alvo != null) tacar(n, alvo.position().add(0, alvo.getBbHeight() * 0.5, 0), true, 1.4F, 1.0F);
            }
            default -> {
            }
        }
    }

    private void tacar(ServerLevel n, Vec3 mira, boolean buraco, float vel, float erro) {
        OvoCosmico ovo = new OvoCosmico(n, this);
        Vec3 b = bico();
        ovo.setPos(b.x, b.y, b.z);
        ovo.setBuraco(buraco);
        Vec3 d = mira.subtract(b);
        double horiz = Math.sqrt(d.x * d.x + d.z * d.z);
        ovo.shoot(d.x, d.y + horiz * 0.12, d.z, vel, erro);
        n.addFreshEntity(ovo);
        somEm(n, b, SoundEvents.EGG_THROW, 3.0F, 0.5F);
    }

    /** Um ovo jogado para o alto que cai perto de "onde". */
    private void lancarEmArco(ServerLevel n, Vec3 onde) {
        OvoCosmico ovo = new OvoCosmico(n, this);
        Vec3 b = this.position().add(0, 4.5, 0);
        ovo.setPos(b.x, b.y, b.z);
        double g = 0.03, vy = 1.1;
        double h = b.y - onde.y;
        double tempo = (vy + Math.sqrt(Math.max(0, vy * vy + 2 * g * h))) / g;
        Vec3 d = onde.subtract(b);
        ovo.setDeltaMovement(d.x / tempo, vy, d.z / tempo);
        n.addFreshEntity(ovo);
    }

    /** O ovo-buraco-negro caiu: o buraco nasce ali. */
    public void buracoNoOvo(ServerLevel n, Vec3 onde) {
        buracoNegro(n, onde.add(0, 2.5, 0), 2.2F);
    }

    @Override
    protected void tickDeath() {
        super.tickDeath();
        if (!(this.level() instanceof ServerLevel n)) return;
        if (this.deathTime == 19) {
            part(n, ParticleTypes.FLASH, getX(), getY() + 2, getZ(), 2, 1, 1, 1, 0);
            part(n, ParticleTypes.END_ROD, getX(), getY() + 2, getZ(), 200, 0.3, 0.3, 0.3, 0.8);
            som(SoundEvents.END_GATEWAY_SPAWN, 6.0F, 1.2F);
        }
    }

    @Override
    public void die(DamageSource fonte) {
        super.die(fonte);
        if (!this.level().isClientSide()) {
            avisar(Component.translatable("onipotencia.galinha.morreu").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC), false, 128);
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel nivelLoot, DamageSource fonte, boolean jogador) {
        super.dropCustomDeathLoot(nivelLoot, fonte, jogador);
        this.spawnAtLocation(new ItemStack(Items.NETHER_STAR, 4));
        this.spawnAtLocation(new ItemStack(Items.EGG, 16));
        this.spawnAtLocation(new ItemStack(Items.COOKED_CHICKEN, 32));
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
    protected float getSoundVolume() {
        return 4.0F;
    }

    @Override
    public float getVoicePitch() {
        return 0.5F;
    }
}
