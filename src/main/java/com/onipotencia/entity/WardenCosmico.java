package com.onipotencia.entity;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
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
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * O Warden Cósmico: o corpo do Warden, mas com uns 140 blocos de altura e a pele de espaço (estrelas, nebulosa, o coração e
 * as veias acesos em ciano e violeta). 55 octilhões de vida. Sai do chão quando chega, anda passando por cima de tudo (cada
 * passo treme o chão) e usa os golpes do Warden em tamanho gigante, mais os dele:
 * - Esmagar (os braços descem e o chão explode), Estrondo Sônico (um feixe de anéis que atravessa tudo; três de uma vez nas
 *   últimas fases), Rugido (ondas que derrubam e escurecem tudo), Pisão (a onda corre pelo chão e joga tudo para cima),
 *   Chuva de Almas (rochas de fogo de alma caindo do céu), Espinhos de Sculk (saem do chão em fila até o alvo e embaixo
 *   dele), Fome do Vazio (as costelas se abrem e um buraco negro no peito puxa tudo), Agarrar (pega o alvo na mão, aperta e
 *   arremessa longe) e, da metade da vida para baixo, o coração bate e cada batida escurece e fere em volta.
 * Nenhum ataque quebra blocos.
 */
public class WardenCosmico extends ChefeCosmico {
    public static final float ESCALA = 48.0F;
    public static final float LARGURA = 0.9F * ESCALA * 0.8F, ALTURA = 2.9F * ESCALA;
    public static final BigDecimal VIDA_MAX = new BigDecimal("55e27").setScale(0, RoundingMode.UNNECESSARY);

    public static final int NADA = 0, EMERGIR = 1, ESMAGAR = 2, SONICO = 3, RUGIDO = 4, PISAO = 5, ALMAS = 6, ESPINHOS = 7, FOME = 8,
            AGARRAR = 9, FAREJAR = 10, BURACO = 11, INVOCAR = 12;
    public static final int[] DURACAO = {1, 134, 34, 64, 84, 40, 56, 44, 110, 70, 83, 36, 84};
    public static final String[] NOMES = {"", "emergir", "esmagar", "sonico", "rugido", "pisao", "almas", "espinhos", "fome", "agarrar",
            "farejar", "buraco", "invocar"};

    // as animações do Warden (no cliente)
    public final AnimationState animEmergir = new AnimationState();
    public final AnimationState animAtaque = new AnimationState();
    public final AnimationState animSonico = new AnimationState();
    public final AnimationState animRugido = new AnimationState();
    public final AnimationState animFarejar = new AnimationState();
    private int acaoVista = -1, inicioVisto = -1;

    private int espera = 60, proximaBusca = 0, ultima = NADA, batida = 60, esperaInvocar = 200;
    private double andado = 0, chaoY = Double.NaN;
    private boolean pePassoDireito = false;
    private UUID agarrado;
    private EfeitoCosmico fome;
    private final EfeitoCosmico[] sonicos = new EfeitoCosmico[3];
    private final Vec3[] dirSonico = new Vec3[3];

    /** Pernas, corpo, cabeça e braços (para os golpes acharem o gigante em qualquer lugar do corpo). */
    private final ParteChefe[] partes;

    public WardenCosmico(EntityType<? extends WardenCosmico> tipo, Level level) {
        super(tipo, level, BossEvent.BossBarColor.BLUE);
        this.noPhysics = true;
        this.setNoGravity(true);
        float px = ESCALA / 16.0F;
        this.partes = new ParteChefe[]{
                new ParteChefe(this, 6 * px, 13 * px), new ParteChefe(this, 6 * px, 13 * px),
                new ParteChefe(this, 15 * px, 21 * px), new ParteChefe(this, 14 * px, 16 * px),
                new ParteChefe(this, 7 * px, 28 * px), new ParteChefe(this, 7 * px, 28 * px)};
        this.setId(ENTITY_COUNTER.getAndAdd(this.partes.length + 1) + 1);
        posicionarPartes();
    }

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public net.neoforged.neoforge.entity.PartEntity<?>[] getParts() {
        return partes;
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        if (partes != null) for (int i = 0; i < partes.length; i++) partes[i].setId(id + i + 1);
    }

    /** Onde cada parte fica (segue a direção do corpo). */
    private void posicionarPartes() {
        if (partes == null) return;
        float px = ESCALA / 16.0F;
        float r = this.yBodyRot * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(r), fz = Mth.cos(r), lx = -fz, lz = fx;
        double[][] onde = {
                {-5.9 * px, 0}, {5.9 * px, 0}, {0, 13 * px}, {0, 34 * px}, {-13 * px, 6 * px}, {13 * px, 6 * px}};
        for (int i = 0; i < partes.length; i++) {
            ParteChefe p = partes[i];
            double x = getX() - lx * onde[i][0], z = getZ() - lz * onde[i][0];
            p.xo = p.getX();
            p.yo = p.getY();
            p.zo = p.getZ();
            p.xOld = p.getX();
            p.yOld = p.getY();
            p.zOld = p.getZ();
            p.setPos(x + fx * px, getY() + onde[i][1], z + fz * px);
        }
    }

    public static AttributeSupplier.Builder atributos() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 1024.0)
                .add(Attributes.ATTACK_DAMAGE, 600.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 256.0)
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
        return "onipotencia.chefe.barra.warden";
    }

    public float faseDaAcao(float pt) {
        int a = acao();
        if (a <= NADA || a >= DURACAO.length) return 0;
        return Mth.clamp((this.tickCount - inicioAcao() + pt) / DURACAO[a], 0.0F, 1.0F);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return this.getBoundingBox().inflate(40.0, 10.0, 40.0);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 1024.0 * 1024.0;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void pushEntities() {
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    /** Com 35x139x35 blocos, procurar água e lava dentro dele seriam ~170 mil blocos por tique: ele não nada nem queima. */
    @Override
    protected boolean updateInWaterStateAndDoFluidPushing() {
        return false;
    }

    @Override
    protected void mudouDeFase(int f) {
        avisar(Component.translatable("onipotencia.warden.fase" + f).withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC), false, 256);
        som(SoundEvents.WARDEN_ROAR, 20.0F, 0.4F);
        espera = 0;
    }

    /** Quando nasce: sai do chão (o Warden emergindo, em tamanho gigante). */
    public void emergir() {
        comecar(EMERGIR);
        espera = DURACAO[EMERGIR] + 20;
    }

    @Override
    public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor nivel,
                                                                  net.minecraft.world.DifficultyInstance dificuldade,
                                                                  net.minecraft.world.entity.MobSpawnType tipo,
                                                                  net.minecraft.world.entity.SpawnGroupData dados) {
        emergir();
        return super.finalizeSpawn(nivel, dificuldade, tipo, dados);
    }

    // =====================================================================
    // O tique
    // =====================================================================

    @Override
    protected void registerGoals() {
    }

    @Override
    public void tick() {
        super.tick();
        posicionarPartes();
        if (this.level().isClientSide()) animacoes();
    }

    private void animacoes() {
        int a = acao(), ini = inicioAcao();
        if (a == acaoVista && ini == inicioVisto) return;
        acaoVista = a;
        inicioVisto = ini;
        animEmergir.stop();
        animAtaque.stop();
        animSonico.stop();
        animRugido.stop();
        animFarejar.stop();
        switch (a) {
            case EMERGIR -> animEmergir.start(ini);
            case ESMAGAR, ESPINHOS -> animAtaque.start(ini);
            case SONICO -> animSonico.start(ini);
            case RUGIDO, INVOCAR -> animRugido.start(ini);
            case FAREJAR -> animFarejar.start(ini);
            default -> {
            }
        }
    }

    @Override
    public boolean isInvulnerableTo(DamageSource fonte) {
        return acao() == EMERGIR || super.isInvulnerableTo(fonte);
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
        if (alvo != null && (!alvo.isAlive() || !atingivel(alvo) || alvo.distanceToSqr(this) > 300 * 300 || alvo.level() != nivel)) {
            this.setTarget(null);
            alvo = null;
        }
        if (--proximaBusca <= 0) {
            proximaBusca = 10;
            LivingEntity novo = procurar(200.0);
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
            }
        }
        a = acao();
        andar(nivel, alvo, a);

        if (espera > 0) espera--;
        if (esperaInvocar > 0) esperaInvocar--;
        if (a == NADA) {
            if (alvo != null) escolher(nivel, alvo);
            else if (this.tickCount % 240 == 0) {
                comecar(FAREJAR);
                som(SoundEvents.WARDEN_SNIFF, 12.0F, 0.4F);
            }
        }
        if (fase() >= 2 && a != EMERGIR && --batida <= 0) {
            batida = fase() >= 3 ? 40 : 60;
            batimento(nivel);
        }
        if (this.tickCount % 90 == 0 && a != EMERGIR) som(SoundEvents.WARDEN_AMBIENT, 12.0F, 0.4F);
    }

    /** Anda até o alvo, sem colidir (por cima de tudo), com o pé no chão; cada passo treme. */
    private void andar(ServerLevel n, LivingEntity alvo, int a) {
        boolean anda = a == NADA || a == FAREJAR;
        double vx = 0, vz = 0;
        if (alvo != null) {
            double dx = alvo.getX() - getX(), dz = alvo.getZ() - getZ();
            float alvoYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
            float yaw = Mth.approachDegrees(this.getYRot(), alvoYaw, a == NADA ? 3.0F : 1.2F);
            this.setYRot(yaw);
            this.yBodyRot = yaw;
            this.getLookControl().setLookAt(alvo, 10.0F, 10.0F);
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (anda && dist > 34.0) {
                double v = 0.45 + 0.15 * fase();
                float r = yaw * Mth.DEG_TO_RAD;
                vx = -Mth.sin(r) * v;
                vz = Mth.cos(r) * v;
            }
        }
        double nx = getX() + vx, nz = getZ() + vz;
        int chao = n.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(nx), Mth.floor(nz));
        if (Double.isNaN(chaoY)) chaoY = chao;
        chaoY += Mth.clamp(chao - chaoY, -1.5, 1.5) * 0.25;
        this.setPos(nx, chaoY, nz);
        this.setDeltaMovement(vx, 0, vz);
        double passo = Math.sqrt(vx * vx + vz * vz);
        if (passo > 0.01) {
            andado += passo;
            if (andado > 12.0) {
                andado = 0;
                pePassoDireito = !pePassoDireito;
                pisada(n, pePassoDireito);
            }
        }
    }

    @Override
    public void travel(Vec3 entrada) {
        this.calculateEntityAnimation(false);
    }

    @Override
    public boolean causeFallDamage(float distancia, float mult, DamageSource fonte) {
        return false;
    }

    @Override
    protected void checkFallDamage(double y, boolean chao, BlockState estado, BlockPos pos) {
    }

    private Vec3 frente() {
        float r = this.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(r), 0, Mth.cos(r));
    }

    private Vec3 lado() {
        Vec3 f = frente();
        return new Vec3(-f.z, 0, f.x);
    }

    private Vec3 peito() {
        return this.position().add(0, ALTURA * 0.6, 0).add(frente().scale(ESCALA * 0.15));
    }

    private Vec3 boca() {
        return this.position().add(0, ALTURA * 0.82, 0).add(frente().scale(ESCALA * 0.15));
    }

    private Vec3 noChao(ServerLevel n, Vec3 p) {
        int y = n.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(p.x), Mth.floor(p.z));
        return new Vec3(p.x, y, p.z);
    }

    private void pisada(ServerLevel n, boolean direito) {
        Vec3 pe = noChao(n, this.position().add(lado().scale(direito ? -ESCALA * 0.2 : ESCALA * 0.2)).add(frente().scale(ESCALA * 0.1)));
        somEm(n, pe, SoundEvents.WARDEN_STEP, 10.0F, 0.3F);
        somEm(n, pe, SoundEvents.GENERIC_EXPLODE.value(), 4.0F, 0.3F);
        poeiraDoChao(n, pe, 8.0, 120);
        efeitos.add(new Onda(n, pe.add(0, 0.3, 0), 14.0, 1.4, forca(), 0x40E0E0, 0.3, true));
    }

    private void poeiraDoChao(ServerLevel n, Vec3 p, double r, int qt) {
        BlockState chao = n.getBlockState(BlockPos.containing(p.x, p.y - 0.5, p.z));
        if (chao.isAir()) chao = Blocks.DEEPSLATE.defaultBlockState();
        part(n, new BlockParticleOption(ParticleTypes.BLOCK, chao), p.x, p.y + 0.5, p.z, qt, r * 0.4, 0.6, r * 0.4, 0.3);
        part(n, ParticleTypes.CAMPFIRE_COSY_SMOKE, p.x, p.y + 1, p.z, qt / 6, r * 0.4, 0.5, r * 0.4, 0.02);
    }

    private void escolher(ServerLevel n, LivingEntity alvo) {
        if (espera > 0) return;
        double d = Math.sqrt(alvo.distanceToSqr(getX(), alvo.getY(), getZ()));
        int f = fase();
        int[] op = d < 48 ? new int[]{ESMAGAR, PISAO, AGARRAR, RUGIDO, ESPINHOS, SONICO, FOME, ALMAS, ESMAGAR, PISAO}
                : new int[]{SONICO, ALMAS, ESPINHOS, RUGIDO, FOME, SONICO};
        int escolha = op[this.random.nextInt(op.length)];
        if (escolha == ultima) escolha = op[this.random.nextInt(op.length)];
        if (this.random.nextInt(5) == 0) escolha = BURACO;
        if (esperaInvocar <= 0 && servosVivos(n) < 4) {
            escolha = INVOCAR;
            esperaInvocar = 800;
        }
        ultima = escolha;
        comecar(escolha);
        espera = DURACAO[escolha] + (f == 1 ? 20 + this.random.nextInt(20) : f == 2 ? 10 + this.random.nextInt(15) : 4 + this.random.nextInt(8));
        avisar(Component.translatable("onipotencia.warden.ataque." + NOMES[escolha]).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), true, 256);
    }

    // =====================================================================
    // Os ataques
    // =====================================================================

    private void agir(ServerLevel n, int a, int t, LivingEntity alvo) {
        switch (a) {
            case EMERGIR -> {
                if (t == 0) {
                    som(SoundEvents.WARDEN_EMERGE, 20.0F, 0.4F);
                    for (Player p : n.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(160.0), this::atingivel)) {
                        p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 200, 0));
                    }
                }
                if (t % 4 == 0 && t < 110) poeiraDoChao(n, noChao(n, this.position()), ESCALA * 0.5, 160);
                if (t % 20 == 0) som(SoundEvents.WARDEN_DIG, 15.0F, 0.4F);
            }
            case ESMAGAR -> esmagar(n, t, alvo);
            case SONICO -> sonico(n, t, alvo);
            case RUGIDO -> rugido(n, t);
            case PISAO -> {
                if (t == 2) som(SoundEvents.WARDEN_ANGRY, 15.0F, 0.4F);
                if (t == 24) {
                    Vec3 pe = noChao(n, this.position().add(frente().scale(ESCALA * 0.2)));
                    somEm(n, pe, SoundEvents.WARDEN_ATTACK_IMPACT, 20.0F, 0.3F);
                    somEm(n, pe, SoundEvents.GENERIC_EXPLODE.value(), 15.0F, 0.3F);
                    poeiraDoChao(n, pe, 20.0, 400);
                    efeitos.add(new Onda(n, pe.add(0, 0.3, 0), 60.0, 2.2, forca(), 0x30FFE0, 0.3, true));
                    efeitos.add(new Onda(n, pe.add(0, 0.3, 0), 40.0, 1.5, 0, 0x8060FF, 0.3, true));
                }
            }
            case ALMAS -> {
                if (t == 0) som(SoundEvents.WARDEN_SONIC_CHARGE, 15.0F, 0.4F);
                if (t >= 6 && t <= 50 && t % 2 == 0) {
                    Vec3 base = alvo != null ? alvo.position() : this.position().add(frente().scale(40));
                    double ang = this.random.nextDouble() * Math.PI * 2, r = this.random.nextDouble() * 22;
                    Vec3 chao = noChao(n, base.add(Math.cos(ang) * r, 0, Math.sin(ang) * r));
                    Vec3 de = chao.add((this.random.nextDouble() - 0.5) * 40, 80 + this.random.nextDouble() * 30, (this.random.nextDouble() - 0.5) * 40);
                    efeitos.add(new Meteoro(n, de, chao.subtract(de).normalize().scale(2.2), 2.0F + this.random.nextFloat() * 1.5F));
                }
            }
            case ESPINHOS -> espinhos(n, t, alvo);
            case FOME -> fomeDoVazio(n, t);
            case AGARRAR -> agarrar(n, t, alvo);
            case BURACO -> {
                if (t == 0) som(SoundEvents.WARDEN_SONIC_CHARGE, 15.0F, 0.3F);
                if (t == 20) {
                    Vec3 base = alvo != null ? alvo.position() : this.position().add(frente().scale(60));
                    Vec3 meio = this.position().add(base.subtract(this.position()).scale(0.75));
                    buracoNegro(n, new Vec3(meio.x, Math.max(base.y, meio.y) + 12, meio.z), 6.0F);
                }
            }
            case INVOCAR -> {
                if (t == 8) som(SoundEvents.WARDEN_ROAR, 25.0F, 0.5F);
                if (t == 30) {
                    int qtd = 2 + (fase() >= 2 ? 1 : 0);
                    Vec3 base = alvo != null ? alvo.position() : this.position().add(frente().scale(40));
                    for (int i = 0; i < qtd; i++) {
                        double ang = this.random.nextDouble() * Math.PI * 2;
                        Vec3 o = noChao(n, base.add(Math.cos(ang) * 10, 0, Math.sin(ang) * 10));
                        net.minecraft.world.entity.monster.warden.Warden w = EntityType.WARDEN.create(n);
                        if (w == null) continue;
                        w.moveTo(o.x, o.y, o.z, this.random.nextFloat() * 360, 0);
                        w.finalizeSpawn(n, n.getCurrentDifficultyAt(w.blockPosition()), net.minecraft.world.entity.MobSpawnType.TRIGGERED, null);
                        novoServo(w, null);
                        n.addFreshEntity(w);
                        if (alvo != null) w.increaseAngerAt(alvo, 150, false);
                        poeiraDoChao(n, o, 4.0, 80);
                    }
                }
            }
            default -> {
            }
        }
    }

    private void fimDaAcao(int a) {
        if (a == FOME) {
            tirar(fome);
            fome = null;
        }
        if (a == AGARRAR) agarrado = null;
    }

    private void esmagar(ServerLevel n, int t, LivingEntity alvo) {
        if (t == 0) som(SoundEvents.WARDEN_ANGRY, 15.0F, 0.4F);
        if (t != 18) return;
        Vec3 p;
        if (alvo != null && Math.sqrt(alvo.distanceToSqr(getX(), alvo.getY(), getZ())) < 60) p = noChao(n, alvo.position());
        else p = noChao(n, this.position().add(frente().scale(ESCALA * 0.55)));
        somEm(n, p, SoundEvents.WARDEN_ATTACK_IMPACT, 20.0F, 0.3F);
        somEm(n, p, SoundEvents.GENERIC_EXPLODE.value(), 15.0F, 0.4F);
        part(n, ParticleTypes.EXPLOSION_EMITTER, p.x, p.y + 1, p.z, 4, 6, 1, 6, 0);
        poeiraDoChao(n, p, 18.0, 400);
        ferirEmVolta(n, p.add(0, 2, 0), 16.0, forca(), 3.0, this.damageSources().mobAttack(this));
        ferirEmVolta(n, p.add(0, 2, 0), 16.0, forca(), 0, magia());
        efeitos.add(new Onda(n, p.add(0, 0.3, 0), 30.0, 2.0, 0, 0x30FFE0, 0.3, true));
    }

    private void sonico(ServerLevel n, int t, LivingEntity alvo) {
        Vec3 o = peito();
        int feixes = fase() >= 2 ? 3 : 1;
        if (t == 0) som(SoundEvents.WARDEN_SONIC_CHARGE, 20.0F, 0.4F);
        if (t < 34) {
            for (int i = 0; i < 8; i++) {
                Vec3 v = aleatorioNaEsfera(30.0);
                part(n, ParticleTypes.SCULK_SOUL, o.x + v.x, o.y + v.y, o.z + v.z, 0, -v.x, -v.y, -v.z, 0.06);
            }
            if (t == 33) {
                Vec3 mira = alvo != null ? alvo.position().add(0, alvo.getBbHeight() * 0.5, 0) : o.add(frente().scale(100));
                Vec3 d0 = mira.subtract(o).normalize();
                for (int k = 0; k < feixes; k++) {
                    double giro = (k - (feixes - 1) / 2.0) * 0.22;
                    double c = Math.cos(giro), s = Math.sin(giro);
                    dirSonico[k] = new Vec3(d0.x * c - d0.z * s, d0.y, d0.x * s + d0.z * c).normalize();
                }
            }
            return;
        }
        if (t == 34) {
            som(SoundEvents.WARDEN_SONIC_BOOM, 25.0F, 0.4F);
            for (int k = 0; k < feixes; k++) {
                Vec3 d = dirSonico[k] != null ? dirSonico[k] : frente();
                Vec3 fim = o.add(d.scale(240));
                HitResult hr = n.clip(new ClipContext(o, fim, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
                if (hr.getType() != HitResult.Type.MISS) fim = hr.getLocation();
                double comp = fim.distanceTo(o);
                sonicos[k] = visual(n, EfeitoCosmico.SONICO, o, 7.0F, 0x40F0FF);
                if (sonicos[k] != null) sonicos[k].dir(d).comp((float) comp).forca(1.0F);
                AABB caixa = new AABB(o, fim).inflate(7.0);
                for (LivingEntity e : n.getEntitiesOfClass(LivingEntity.class, caixa, this::atingivel)) {
                    if (e.getBoundingBox().inflate(6.0).clip(o, fim).isEmpty()) continue;
                    e.hurt(this.damageSources().sonicBoom(this), forca());
                    e.setDeltaMovement(e.getDeltaMovement().add(d.x * 4.0, 1.0 + d.y * 2, d.z * 4.0));
                    e.hurtMarked = true;
                }
                part(n, ParticleTypes.EXPLOSION_EMITTER, fim.x, fim.y, fim.z, 2, 2, 2, 2, 0);
                for (double s = 6; s < comp; s += 10) {
                    Vec3 q = o.add(d.scale(s));
                    part(n, ParticleTypes.SONIC_BOOM, q.x, q.y, q.z, 1, 0, 0, 0, 0);
                }
            }
            return;
        }
        float f = Math.max(0, 1 - (t - 34) / 26.0F);
        for (int k = 0; k < 3; k++) {
            if (sonicos[k] == null) continue;
            if (f <= 0) {
                tirar(sonicos[k]);
                sonicos[k] = null;
            } else sonicos[k].forca(f).raio(7.0F + (1 - f) * 6.0F);
        }
    }

    private void rugido(ServerLevel n, int t) {
        if (t == 8) {
            som(SoundEvents.WARDEN_ROAR, 25.0F, 0.4F);
            for (Player p : n.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(160.0), this::atingivel)) {
                p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 240, 0));
            }
        }
        if (t >= 16 && t <= 56 && t % 10 == 6) {
            Vec3 b = boca();
            efeitos.add(new Onda(n, b, 70.0, 2.6, forca(), 0x60FFF0, b.y - this.getY(), false));
            for (int i = 0; i < 6; i++) {
                Vec3 q = b.add(frente().scale(10 + this.random.nextDouble() * 40)).add((this.random.nextDouble() - 0.5) * 30, -this.random.nextDouble() * 40, (this.random.nextDouble() - 0.5) * 30);
                part(n, ParticleTypes.SONIC_BOOM, q.x, q.y, q.z, 1, 0, 0, 0, 0);
            }
        }
    }

    private void espinhos(ServerLevel n, int t, LivingEntity alvo) {
        if (t == 0) som(SoundEvents.WARDEN_ANGRY, 15.0F, 0.5F);
        if (t != 16) return;
        Vec3 maos = noChao(n, this.position().add(frente().scale(ESCALA * 0.4)));
        somEm(n, maos, SoundEvents.WARDEN_ATTACK_IMPACT, 20.0F, 0.4F);
        poeiraDoChao(n, maos, 12.0, 250);
        for (Player p : n.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(120.0), this::atingivel)) {
            Vec3 alvoP = noChao(n, p.position());
            Vec3 d = alvoP.subtract(maos);
            double comp = Math.sqrt(d.x * d.x + d.z * d.z);
            int qtd = (int) Math.min(12, comp / 7);
            for (int i = 1; i <= qtd; i++) {
                Vec3 q = noChao(n, maos.add(d.scale(i / (double) (qtd + 1))));
                efeitos.add(new Espinho(n, q, i * 2, 2.2F + this.random.nextFloat(), 9.0F + this.random.nextFloat() * 5, forca()));
            }
            efeitos.add(new Espinho(n, alvoP, qtd * 2 + 2, 4.0F, 22.0F, forca()));
        }
    }

    private void fomeDoVazio(ServerLevel n, int t) {
        Vec3 c = peito().add(frente().scale(6));
        if (t == 0) {
            som(SoundEvents.WARDEN_SONIC_CHARGE, 15.0F, 0.3F);
            som(SoundEvents.BEACON_DEACTIVATE, 15.0F, 0.4F);
        }
        if (t == 12) fome = visual(n, EfeitoCosmico.BURACO_NEGRO, c, 6.0F, 0).forca(0.0F);
        if (t < 12) return;
        if (fome != null) fome.mover(c).forca(Math.min(1.0F, (t - 12) / 25.0F));
        if (t < 100) {
            for (LivingEntity e : n.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(90.0), this::atingivel)) {
                Vec3 d = c.subtract(e.position().add(0, e.getBbHeight() * 0.5, 0));
                double dist = d.length();
                if (dist > 90.0 || dist < 1.0E-3) continue;
                e.setDeltaMovement(e.getDeltaMovement().scale(0.9).add(d.scale((0.12 + 0.35 * (1.0 - dist / 90.0)) / dist)));
                e.hurtMarked = true;
                e.fallDistance = 0;
                if (dist < 10 && t % 5 == 0) {
                    e.hurt(magia(), forca());
                    e.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 2));
                    e.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0));
                }
            }
            if (t % 20 == 0) somEm(n, c, SoundEvents.PORTAL_AMBIENT, 10.0F, 0.4F);
            return;
        }
        if (t == 100) {
            tirar(fome);
            fome = null;
            somEm(n, c, SoundEvents.WARDEN_SONIC_BOOM, 20.0F, 0.5F);
            somEm(n, c, SoundEvents.GENERIC_EXPLODE.value(), 15.0F, 0.4F);
            part(n, ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 4, 4, 4, 4, 0);
            efeitos.add(new Onda(n, c, 40.0, 2.0, forca(), 0xFFB060, c.y - this.getY(), false));
        }
    }

    private void agarrar(ServerLevel n, int t, LivingEntity alvo) {
        if (t == 0) som(SoundEvents.WARDEN_ANGRY, 15.0F, 0.5F);
        Vec3 mao = this.position().add(frente().scale(ESCALA * 0.35)).add(lado().scale(-ESCALA * 0.15)).add(0, ALTURA * (t < 22 ? 0.12 : 0.55), 0);
        if (t == 22) {
            if (alvo != null && Math.sqrt(alvo.distanceToSqr(getX(), alvo.getY(), getZ())) < 60) {
                agarrado = alvo.getUUID();
                somEm(n, alvo.position(), SoundEvents.WARDEN_ATTACK_IMPACT, 10.0F, 0.6F);
            }
        }
        if (agarrado == null || t < 22) return;
        Entity e = n.getEntity(agarrado);
        if (!(e instanceof LivingEntity vivo) || !vivo.isAlive()) {
            agarrado = null;
            return;
        }
        if (t < 52) {
            vivo.teleportTo(mao.x, mao.y, mao.z);
            vivo.setDeltaMovement(Vec3.ZERO);
            vivo.hurtMarked = true;
            vivo.fallDistance = 0;
            if (t % 10 == 2) {
                vivo.hurt(this.damageSources().mobAttack(this), forca());
                part(n, ParticleTypes.SCULK_SOUL, mao.x, mao.y, mao.z, 10, 1, 1, 1, 0.05);
            }
            return;
        }
        if (t == 52) {
            Vec3 f = frente();
            vivo.setDeltaMovement(f.x * 5.0, 1.8, f.z * 5.0);
            vivo.hurtMarked = true;
            vivo.hurt(this.damageSources().mobAttack(this), forca());
            som(SoundEvents.WARDEN_ROAR, 15.0F, 0.6F);
            agarrado = null;
        }
    }

    private void batimento(ServerLevel n) {
        Vec3 c = peito();
        som(SoundEvents.WARDEN_HEARTBEAT, 20.0F, 0.5F);
        for (Player p : n.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(160.0), this::atingivel)) {
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 70, 0));
        }
        efeitos.add(new Onda(n, c, 50.0, 2.5, forca(), 0x2090A0, c.y - this.getY(), false));
    }

    // =====================================================================
    // Efeitos que duram
    // =====================================================================

    /** Rocha de fogo de alma caindo. */
    private final class Meteoro implements Efeito {
        private Vec3 pos, vel;
        private final float raio;
        private final EfeitoCosmico ver;
        private int idade;

        Meteoro(ServerLevel n, Vec3 pos, Vec3 vel, float raio) {
            this.pos = pos;
            this.vel = vel;
            this.raio = raio;
            this.ver = visual(n, EfeitoCosmico.METEORO, pos, raio, 1).dir(vel);
        }

        @Override
        public boolean tick(ServerLevel n) {
            idade++;
            Vec3 prox = pos.add(vel);
            HitResult hr = n.clip(new ClipContext(pos, prox, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, WardenCosmico.this));
            boolean bateu = hr.getType() != HitResult.Type.MISS;
            if (bateu) prox = hr.getLocation();
            if (!bateu) bateu = !n.getEntitiesOfClass(LivingEntity.class, new AABB(prox, prox).inflate(raio + 0.8), WardenCosmico.this::atingivel).isEmpty();
            pos = prox;
            if (vel.length() < 4.0) vel = vel.scale(1.06);
            if (ver != null) ver.mover(pos).dir(vel);
            if (!bateu && idade < 120) return true;
            n.explode(WardenCosmico.this, pos.x, pos.y + 0.3, pos.z, 4.5F, false, Level.ExplosionInteraction.NONE);
            ferirEmVolta(n, pos, 6.0, forca(), 1.0, explosao());
            efeitos.add(new Onda(n, pos.add(0, 0.3, 0), 9.0, 1.0, 0, 0x40E0FF, 0.2, false));
            part(n, ParticleTypes.SCULK_SOUL, pos.x, pos.y + 0.5, pos.z, 20, 1.0, 0.5, 1.0, 0.05);
            part(n, ParticleTypes.SOUL_FIRE_FLAME, pos.x, pos.y + 0.5, pos.z, 30, 1.0, 0.5, 1.0, 0.1);
            return false;
        }

        @Override
        public void fim() {
            tirar(ver);
        }
    }

    /** Um espinho de sculk que sai do chão (depois de "espera" tiques), joga para cima quem está em cima e volta. */
    private final class Espinho implements Efeito {
        private final Vec3 p;
        private final int espera;
        private final float raio, altura, dano;
        private EfeitoCosmico ver;
        private int idade;
        private boolean feriu;

        Espinho(ServerLevel n, Vec3 p, int espera, float raio, float altura, float dano) {
            this.p = p;
            this.espera = espera;
            this.raio = raio;
            this.altura = altura;
            this.dano = dano;
        }

        @Override
        public boolean tick(ServerLevel n) {
            idade++;
            int t = idade - espera;
            if (t < 0) return true;
            if (t == 0) {
                ver = visual(n, EfeitoCosmico.ESPINHO, p.add(0, -1.0, 0), raio, 0x40F0FF);
                somEm(n, p, SoundEvents.SCULK_SHRIEKER_SHRIEK, 6.0F, 0.5F);
                poeiraDoChao(n, p, raio * 2, 60);
            }
            float h = t < 5 ? altura * t / 5.0F : t < 25 ? altura : Math.max(0, altura * (1 - (t - 25) / 10.0F));
            if (ver != null) ver.comp(h + 1.0F);
            if (!feriu && t >= 2) {
                feriu = true;
                for (LivingEntity e : n.getEntitiesOfClass(LivingEntity.class, new AABB(p, p).inflate(raio + 1.5, altura, raio + 1.5), WardenCosmico.this::atingivel)) {
                    double dx = e.getX() - p.x, dz = e.getZ() - p.z;
                    if (dx * dx + dz * dz > (raio + 1.5) * (raio + 1.5)) continue;
                    e.hurt(magia(), dano);
                    e.setDeltaMovement(e.getDeltaMovement().add(0, 2.0, 0));
                    e.hurtMarked = true;
                }
            }
            return t < 36;
        }

        @Override
        public void fim() {
            tirar(ver);
        }
    }

    /** Onda que cresce: pelo chão (só pega quem está perto do chão) ou no ar (uma casca). */
    private final class Onda implements Efeito {
        private final Vec3 c;
        private final double max, passo;
        private final float dano;
        private final boolean chao;
        private final Set<UUID> atingidos = new HashSet<>();
        private final EfeitoCosmico ver;
        private double r = 0;

        Onda(ServerLevel n, Vec3 c, double max, double passo, float dano, int cor, double alturaDoChao, boolean chao) {
            this.c = c;
            this.max = max;
            this.passo = passo;
            this.dano = dano;
            this.chao = chao;
            this.ver = visual(n, EfeitoCosmico.CASCA, c, 0.5F, cor);
            if (ver != null) ver.comp((float) alturaDoChao);
        }

        @Override
        public boolean tick(ServerLevel n) {
            r += passo;
            if (ver != null) ver.raio((float) r).forca((float) Math.max(0, 1 - r / max) * (chao ? 0.6F : 1.0F));
            if (chao && ((int) (r / passo)) % 3 == 0) {
                for (int i = 0; i < 10; i++) {
                    double a = WardenCosmico.this.random.nextDouble() * Math.PI * 2;
                    Vec3 q = noChao(n, c.add(Math.cos(a) * r, 0, Math.sin(a) * r));
                    BlockState b = n.getBlockState(BlockPos.containing(q.x, q.y - 0.5, q.z));
                    if (!b.isAir()) part(n, new BlockParticleOption(ParticleTypes.BLOCK, b), q.x, q.y + 0.3, q.z, 6, 0.5, 0.3, 0.5, 0.2);
                }
            }
            if (dano > 0) {
                for (LivingEntity e : n.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(r + 2, chao ? 6 : r + 2, r + 2), WardenCosmico.this::atingivel)) {
                    Vec3 q = e.position().add(0, e.getBbHeight() * 0.5, 0);
                    double d = chao ? Math.sqrt((q.x - c.x) * (q.x - c.x) + (q.z - c.z) * (q.z - c.z)) : q.distanceTo(c);
                    if (d > r + 1.5 || d < r - passo - 2 || !atingidos.add(e.getUUID())) continue;
                    if (chao && Math.abs(e.getY() - c.y) > 5) continue;
                    e.hurt(chao ? WardenCosmico.this.damageSources().mobAttack(WardenCosmico.this) : magia(), dano);
                    empurrar(e, c, chao ? 1.5 : 3.0, chao ? 1.8 : 0.8);
                }
            }
            return r < max;
        }

        @Override
        public void fim() {
            tirar(ver);
        }
    }

    // =====================================================================
    // Cliente, morte, sons
    // =====================================================================

    private void auraNoCliente() {
        for (int i = 0; i < 4; i++) {
            double h = this.random.nextDouble() * ALTURA;
            double r = ESCALA * 0.35;
            this.level().addParticle(this.random.nextBoolean() ? ParticleTypes.SCULK_SOUL : ParticleTypes.END_ROD,
                    getX() + (this.random.nextDouble() - 0.5) * r * 2, getY() + h, getZ() + (this.random.nextDouble() - 0.5) * r * 2, 0, 0.03, 0);
        }
        if (this.random.nextInt(2) == 0) {
            this.level().addParticle(poeira(this.random.nextInt(CORES.length), 4.0F), getX() + (this.random.nextDouble() - 0.5) * ESCALA * 0.8,
                    getY() + this.random.nextDouble() * ALTURA, getZ() + (this.random.nextDouble() - 0.5) * ESCALA * 0.8, 0, 0, 0);
        }
    }

    @Override
    protected void tickDeath() {
        super.tickDeath();
        if (!(this.level() instanceof ServerLevel n)) return;
        Vec3 c = peito();
        for (int i = 0; i < 20; i++) {
            Vec3 o = aleatorioNaEsfera(60.0);
            part(n, ParticleTypes.SCULK_SOUL, c.x + o.x, c.y + o.y, c.z + o.z, 0, -o.x, -o.y, -o.z, 0.05);
        }
        if (this.deathTime == 19) {
            part(n, ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 10, 20, 30, 20, 0);
            part(n, ParticleTypes.END_ROD, c.x, c.y, c.z, 400, 0.5, 0.5, 0.5, 3.0);
            som(SoundEvents.WARDEN_DEATH, 25.0F, 0.4F);
            som(SoundEvents.END_GATEWAY_SPAWN, 15.0F, 0.4F);
        }
    }

    @Override
    public void die(DamageSource fonte) {
        super.die(fonte);
        if (!this.level().isClientSide()) {
            avisar(Component.translatable("onipotencia.warden.morreu").withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC), false, 300);
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel nivelLoot, DamageSource fonte, boolean jogador) {
        super.dropCustomDeathLoot(nivelLoot, fonte, jogador);
        this.spawnAtLocation(new ItemStack(Items.NETHER_STAR, 16));
        this.spawnAtLocation(new ItemStack(Items.ECHO_SHARD, 32));
        this.spawnAtLocation(new ItemStack(Items.SCULK_CATALYST, 4));
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource fonte) {
        return SoundEvents.WARDEN_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WARDEN_DEATH;
    }

    @Override
    protected float getSoundVolume() {
        return 12.0F;
    }

    @Override
    public float getVoicePitch() {
        return 0.4F;
    }
}
