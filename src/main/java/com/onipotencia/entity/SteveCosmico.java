package com.onipotencia.entity;

import com.onipotencia.Aniquilacao;
import com.onipotencia.ModEntities;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * O Steve Cósmico: o Steve com 50 blocos de altura, feito de espaço (a pele dele é a do Steve virada em cosmos, em 3D).
 * 585 octilhões de vida. O dano de cada ataque é a vida dele, e esse dano passa até pelo modo criativo (mata no criativo
 * sem precisar de /kill). Resiste ao /kill.
 * - Soco, Investida (três avanços seguidos, rapidíssimos, atropelando tudo no caminho), Chuva de Raios, Feixes de Luz
 *   (dos olhos; das mãos também nas fases finais), Explosões Cósmicas (estrelas que nascem e explodem em volta do alvo),
 *   Buraco Negro (10 s) e, a cada dois minutos, invoca dois Steves do tamanho de um jogador.
 * - Caça jogadores (inclusive no criativo) e mobs. Nenhum ataque quebra blocos.
 */
public class SteveCosmico extends ChefeCosmico {
    public static final float ESCALA = 50.0F / 1.8F;
    public static final float LARGURA = 0.6F * ESCALA, ALTURA = 1.8F * ESCALA;
    public static final BigDecimal VIDA_MAX = new BigDecimal("585e27").setScale(0, RoundingMode.UNNECESSARY);

    public static final int NADA = 0, SOCO = 1, INVESTIDA = 2, RAIOS = 3, FEIXES = 4, EXPLOSOES = 5, BURACO = 6, INVOCAR = 7;
    public static final int[] DURACAO = {1, 14, 48, 70, 50, 44, 24, 30};
    public static final String[] NOMES = {"", "soco", "investida", "raios", "feixes", "explosoes", "buraco", "invocar"};

    private final ParteChefe[] partes;
    private int espera = 40, esperaSoco = 0, esperaInvocar = 200, proximaBusca = 0, ultima = NADA;
    private double chaoY = Double.NaN, andado = 0;
    private Vec3 dirInvestida = Vec3.ZERO;
    private final Set<UUID> atropelados = new HashSet<>();
    private final EfeitoCosmico[] feixes = new EfeitoCosmico[4];

    public SteveCosmico(EntityType<? extends SteveCosmico> tipo, Level level) {
        super(tipo, level, BossEvent.BossBarColor.YELLOW);
        this.noPhysics = true;
        this.setNoGravity(true);
        float px = ESCALA / 16.0F;
        this.partes = new ParteChefe[]{
                new ParteChefe(this, 4 * px, 12 * px), new ParteChefe(this, 4 * px, 12 * px),
                new ParteChefe(this, 8 * px, 12 * px), new ParteChefe(this, 8 * px, 8 * px),
                new ParteChefe(this, 4 * px, 12 * px), new ParteChefe(this, 4 * px, 12 * px)};
        this.setId(ENTITY_COUNTER.getAndAdd(this.partes.length + 1) + 1);
        posicionarPartes();
    }

    public static AttributeSupplier.Builder atributos() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 1024.0)
                .add(Attributes.ATTACK_DAMAGE, 1000.0)
                .add(Attributes.MOVEMENT_SPEED, 0.5)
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
        return "onipotencia.chefe.barra.steve";
    }

    @Override
    protected boolean pegaCriativo() {
        return true;
    }

    /** Aniquilação cósmica: passa pelo criativo, pela armadura e pelas resistências. */
    @Override
    protected DamageSource fonteCosmica() {
        return Aniquilacao.fonte(this.level(), Aniquilacao.COSMICA, this, this);
    }

    public float faseDaAcao(float pt) {
        int a = acao();
        if (a <= NADA || a >= DURACAO.length) return 0;
        return Mth.clamp((this.tickCount - inicioAcao() + pt) / DURACAO[a], 0.0F, 1.0F);
    }

    // =====================================================================
    // Partes, tamanho, /kill
    // =====================================================================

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

    private void posicionarPartes() {
        if (partes == null) return;
        float px = ESCALA / 16.0F;
        float r = this.yBodyRot * Mth.DEG_TO_RAD;
        double fz = Mth.cos(r), lx = -fz, lz = -Mth.sin(r);
        double[][] onde = {{-2 * px, 0}, {2 * px, 0}, {0, 12 * px}, {0, 24 * px}, {-6 * px, 12 * px}, {6 * px, 12 * px}};
        for (int i = 0; i < partes.length; i++) {
            ParteChefe p = partes[i];
            p.xo = p.getX();
            p.yo = p.getY();
            p.zo = p.getZ();
            p.xOld = p.getX();
            p.yOld = p.getY();
            p.zOld = p.getZ();
            p.setPos(getX() - lx * onde[i][0], getY() + onde[i][1], getZ() - lz * onde[i][0]);
        }
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return this.getBoundingBox().inflate(20.0, 5.0, 20.0);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 768.0 * 768.0;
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

    @Override
    protected boolean updateInWaterStateAndDoFluidPushing() {
        return false;
    }

    /** Resiste ao /kill (o comando); o resto que chama kill() continua valendo. */
    @Override
    public void kill() {
        if (StackWalker.getInstance().walk(s -> s.anyMatch(f -> f.getClassName().endsWith("commands.KillCommand")))) {
            avisar(Component.translatable("onipotencia.steve.resiste_kill").withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC), false, 256);
            som(SoundEvents.TOTEM_USE, 8.0F, 0.5F);
            return;
        }
        super.kill();
    }

    @Override
    protected void mudouDeFase(int f) {
        avisar(Component.translatable("onipotencia.steve.fase" + f).withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC), false, 256);
        som(SoundEvents.LIGHTNING_BOLT_THUNDER, 20.0F, 0.5F);
        espera = 0;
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
        if (alvo != null && (!alvo.isAlive() || !atingivel(alvo) || alvo.distanceToSqr(this) > 260 * 260 || alvo.level() != nivel)) {
            this.setTarget(null);
            alvo = null;
        }
        if (--proximaBusca <= 0) {
            proximaBusca = 8;
            LivingEntity novo = procurar(160.0);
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
                fimDaAcao();
                parar();
            }
        }
        a = acao();
        if (a != INVESTIDA) andar(nivel, alvo, a);

        if (espera > 0) espera--;
        if (esperaSoco > 0) esperaSoco--;
        if (esperaInvocar > 0) esperaInvocar--;
        if (alvo != null && a == NADA) escolher(nivel, alvo);
    }

    private Vec3 frente() {
        float r = this.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(r), 0, Mth.cos(r));
    }

    private Vec3 olhos() {
        return this.position().add(0, ALTURA * 0.88, 0).add(frente().scale(ESCALA * 0.26));
    }

    private Vec3 noChao(ServerLevel n, Vec3 p) {
        int y = n.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(p.x), Mth.floor(p.z));
        return new Vec3(p.x, y, p.z);
    }

    private void olharPara(LivingEntity alvo, float max) {
        double dx = alvo.getX() - getX(), dz = alvo.getZ() - getZ();
        float alvoYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
        float yaw = Mth.approachDegrees(this.getYRot(), alvoYaw, max);
        this.setYRot(yaw);
        this.yBodyRot = yaw;
        this.getLookControl().setLookAt(alvo, 20.0F, 20.0F);
    }

    private void andar(ServerLevel n, LivingEntity alvo, int a) {
        double vx = 0, vz = 0;
        if (alvo != null) {
            olharPara(alvo, a == NADA ? 6.0F : 3.0F);
            double dx = alvo.getX() - getX(), dz = alvo.getZ() - getZ();
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (a == NADA && dist > 20.0) {
                double v = 0.7 + 0.2 * fase();
                Vec3 f = frente();
                vx = f.x * v;
                vz = f.z * v;
            }
        }
        mover(n, vx, vz);
    }

    private void mover(ServerLevel n, double vx, double vz) {
        double nx = getX() + vx, nz = getZ() + vz;
        int chao = n.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(nx), Mth.floor(nz));
        if (Double.isNaN(chaoY)) chaoY = chao;
        chaoY += Mth.clamp(chao - chaoY, -2.0, 2.0) * 0.3;
        this.setPos(nx, chaoY, nz);
        this.setDeltaMovement(vx, 0, vz);
        double passo = Math.sqrt(vx * vx + vz * vz);
        if (passo > 0.01) {
            andado += passo;
            if (andado > 8.0) {
                andado = 0;
                Vec3 pe = noChao(n, this.position());
                somEm(n, pe, SoundEvents.ANVIL_LAND, 4.0F, 0.3F);
                poeira(n, pe, 4.0, 40);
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

    private void poeira(ServerLevel n, Vec3 p, double r, int qt) {
        BlockState chao = n.getBlockState(BlockPos.containing(p.x, p.y - 0.5, p.z));
        if (chao.isAir()) chao = Blocks.STONE.defaultBlockState();
        part(n, new BlockParticleOption(ParticleTypes.BLOCK, chao), p.x, p.y + 0.5, p.z, qt, r * 0.4, 0.5, r * 0.4, 0.3);
    }

    private void escolher(ServerLevel n, LivingEntity alvo) {
        double d = Math.sqrt(alvo.distanceToSqr(getX(), alvo.getY(), getZ()));
        int f = fase();
        if (d < 16.0 && esperaSoco <= 0) {
            comecar(SOCO);
            esperaSoco = 10;
            return;
        }
        if (espera > 0) return;
        int escolha;
        if (esperaInvocar <= 0) {
            escolha = INVOCAR;
            esperaInvocar = 2400; // dois Steves a cada dois minutos
        } else {
            int[] op = {INVESTIDA, RAIOS, FEIXES, EXPLOSOES, BURACO, INVESTIDA, FEIXES, RAIOS, EXPLOSOES};
            escolha = op[this.random.nextInt(op.length)];
            if (escolha == ultima) escolha = op[this.random.nextInt(op.length)];
        }
        ultima = escolha;
        comecar(escolha);
        espera = DURACAO[escolha] + (f == 1 ? 10 + this.random.nextInt(12) : f == 2 ? 5 + this.random.nextInt(8) : 1 + this.random.nextInt(5));
        avisar(Component.translatable("onipotencia.steve.ataque." + NOMES[escolha]).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true, 256);
    }

    // =====================================================================
    // Os ataques
    // =====================================================================

    private void agir(ServerLevel n, int a, int t, LivingEntity alvo) {
        switch (a) {
            case SOCO -> {
                if (alvo != null) olharPara(alvo, 10.0F);
                if (t == 7) {
                    Vec3 p = this.position().add(frente().scale(ESCALA * 0.45)).add(0, ALTURA * 0.35, 0);
                    if (alvo != null && alvo.distanceToSqr(p) < 400) p = alvo.position().add(0, 1, 0);
                    somEm(n, p, SoundEvents.PLAYER_ATTACK_STRONG, 10.0F, 0.4F);
                    somEm(n, p, SoundEvents.GENERIC_EXPLODE.value(), 8.0F, 0.5F);
                    part(n, ParticleTypes.EXPLOSION_EMITTER, p.x, p.y, p.z, 1, 0, 0, 0, 0);
                    ferirEmVolta(n, p, 11.0, forca(), 3.0, fonteCosmica());
                    efeitos.add(new Clarao(n, p, 14.0, 1.6, 0xFFE070));
                }
            }
            case INVESTIDA -> investida(n, t, alvo);
            case RAIOS -> raios(n, t, alvo);
            case FEIXES -> feixesDeLuz(n, t, alvo);
            case EXPLOSOES -> {
                if (t == 0) som(SoundEvents.BEACON_ACTIVATE, 10.0F, 0.6F);
                if (t >= 4 && t <= 40 && t % 6 == 4) {
                    Vec3 base = alvo != null ? alvo.position() : this.position().add(frente().scale(30));
                    Vec3 p = base.add((this.random.nextDouble() - 0.5) * 18, 2 + this.random.nextDouble() * 4, (this.random.nextDouble() - 0.5) * 18);
                    if (t == 4 && alvo != null) p = alvo.position().add(0, 1.5, 0);
                    efeitos.add(new ExplosaoCosmica(n, p));
                }
            }
            case BURACO -> {
                if (t == 0) som(SoundEvents.BEACON_DEACTIVATE, 10.0F, 0.4F);
                if (t == 12) {
                    Vec3 base = alvo != null ? alvo.position() : this.position().add(frente().scale(30));
                    buracoNegro(n, base.add(0, 5, 0), 3.5F);
                }
            }
            case INVOCAR -> {
                if (t == 0) som(SoundEvents.EVOKER_PREPARE_SUMMON, 10.0F, 0.5F);
                if (t == 15) {
                    Vec3 base = alvo != null ? alvo.position() : this.position().add(frente().scale(20));
                    for (int i = 0; i < 2; i++) {
                        ServoHumano s = ModEntities.STEVE_NORMAL.get().create(n);
                        if (s == null) continue;
                        double ang = this.random.nextDouble() * Math.PI * 2;
                        Vec3 o = noChao(n, base.add(Math.cos(ang) * 6, 0, Math.sin(ang) * 6));
                        s.moveTo(o.x, o.y, o.z, this.random.nextFloat() * 360, 0);
                        novoServo(s, alvo);
                        n.addFreshEntity(s);
                        raio(n, o, false);
                    }
                    som(SoundEvents.EVOKER_CAST_SPELL, 10.0F, 0.6F);
                }
            }
            default -> {
            }
        }
    }

    private void fimDaAcao() {
        for (int k = 0; k < feixes.length; k++) {
            tirar(feixes[k]);
            feixes[k] = null;
        }
        atropelados.clear();
    }

    /** Três avanços seguidos, rapidíssimos, atropelando tudo no caminho. */
    private void investida(ServerLevel n, int t, LivingEntity alvo) {
        int k = t % 16;
        if (k == 0) {
            atropelados.clear();
            if (alvo != null) {
                Vec3 d = alvo.position().subtract(this.position()).multiply(1, 0, 1);
                dirInvestida = d.lengthSqr() < 1.0E-4 ? frente() : d.normalize();
                float yaw = (float) (Mth.atan2(dirInvestida.z, dirInvestida.x) * Mth.RAD_TO_DEG) - 90.0F;
                this.setYRot(yaw);
                this.yBodyRot = yaw;
            } else dirInvestida = frente();
            som(SoundEvents.TRIDENT_RIPTIDE_3.value(), 10.0F, 0.5F);
        }
        if (k >= 1 && k <= 10) {
            double v = 5.0 + fase();
            mover(n, dirInvestida.x * v, dirInvestida.z * v);
            Vec3 c = this.position().add(0, ALTURA * 0.5, 0);
            part(n, ParticleTypes.CLOUD, c.x, getY() + 2, c.z, 20, LARGURA * 0.3, 2, LARGURA * 0.3, 0.1);
            part(n, ParticleTypes.END_ROD, c.x, c.y, c.z, 30, LARGURA * 0.3, ALTURA * 0.3, LARGURA * 0.3, 0.2);
            AABB caixa = this.getBoundingBox().inflate(4.0);
            for (LivingEntity e : n.getEntitiesOfClass(LivingEntity.class, caixa, this::atingivel)) {
                if (!atropelados.add(e.getUUID())) continue;
                e.hurt(fonteCosmica(), forca());
                e.setDeltaMovement(dirInvestida.x * 4 + (e.getX() - getX()) * 0.05, 1.5, dirInvestida.z * 4 + (e.getZ() - getZ()) * 0.05);
                e.hurtMarked = true;
                somEm(n, e.position(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, 6.0F, 0.5F);
            }
        }
        if (k == 10) {
            Vec3 pe = noChao(n, this.position());
            efeitos.add(new Clarao(n, pe.add(0, 0.5, 0), 18.0, 2.0, 0x80F0FF));
            poeira(n, pe, 10.0, 120);
            somEm(n, pe, SoundEvents.GENERIC_EXPLODE.value(), 8.0F, 0.6F);
        }
    }

    /** A chuva de raios: dezenas de raios caindo em quem estiver em volta (sem pôr fogo no mundo). */
    private void raios(ServerLevel n, int t, LivingEntity alvo) {
        if (t == 0) som(SoundEvents.LIGHTNING_BOLT_THUNDER, 20.0F, 0.6F);
        if (t < 4 || t > 64 || t % 2 != 0) return;
        List<LivingEntity> vitimas = n.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(80.0), this::atingivel);
        Vec3 p;
        if (!vitimas.isEmpty() && this.random.nextInt(3) != 0) {
            LivingEntity v = vitimas.get(this.random.nextInt(vitimas.size()));
            p = v.position().add((this.random.nextDouble() - 0.5) * 4, 0, (this.random.nextDouble() - 0.5) * 4);
        } else {
            Vec3 base = alvo != null ? alvo.position() : this.position();
            p = base.add((this.random.nextDouble() - 0.5) * 40, 0, (this.random.nextDouble() - 0.5) * 40);
        }
        raio(n, noChao(n, p), true);
    }

    private void raio(ServerLevel n, Vec3 p, boolean fere) {
        LightningBolt r = EntityType.LIGHTNING_BOLT.create(n);
        if (r != null) {
            r.moveTo(p.x, p.y, p.z);
            r.setVisualOnly(true);
            n.addFreshEntity(r);
        }
        if (fere) {
            ferirEmVolta(n, p.add(0, 1, 0), 4.0, forca(), 0.6, fonteCosmica());
            part(n, ParticleTypes.ELECTRIC_SPARK, p.x, p.y + 1, p.z, 30, 1, 1, 1, 0.3);
        }
    }

    /** Feixes de luz: dos olhos (e das mãos, nas fases finais), seguindo o alvo. */
    private void feixesDeLuz(ServerLevel n, int t, LivingEntity alvo) {
        if (t == 0) {
            som(SoundEvents.BEACON_ACTIVATE, 10.0F, 1.8F);
            som(SoundEvents.GUARDIAN_ATTACK, 10.0F, 0.5F);
        }
        if (alvo != null) olharPara(alvo, 4.0F);
        Vec3 o = olhos();
        Vec3 l = new Vec3(-frente().z, 0, frente().x);
        Vec3[] origens = {o.add(l.scale(ESCALA * 0.12)), o.add(l.scale(-ESCALA * 0.12)),
                this.position().add(0, ALTURA * 0.4, 0).add(l.scale(ESCALA * 0.38)).add(frente().scale(ESCALA * 0.2)),
                this.position().add(0, ALTURA * 0.4, 0).add(l.scale(-ESCALA * 0.38)).add(frente().scale(ESCALA * 0.2))};
        int quantos = fase() >= 2 ? 4 : 2;
        if (t < 10) {
            for (int k = 0; k < quantos; k++) part(n, ParticleTypes.END_ROD, origens[k].x, origens[k].y, origens[k].z, 4, 0.5, 0.5, 0.5, 0.05);
            return;
        }
        if (t > 46) return;
        Vec3 mira = alvo != null ? alvo.position().add(0, alvo.getBbHeight() * 0.5, 0) : o.add(frente().scale(60).add(0, -20, 0));
        for (int k = 0; k < quantos; k++) {
            double giro = Math.sin(t * 0.25 + k * 1.7) * 3.0;
            Vec3 alvoK = mira.add(l.scale(giro)).add(0, Math.cos(t * 0.3 + k) * 1.5, 0);
            Vec3 d = alvoK.subtract(origens[k]).normalize();
            Vec3 fim = origens[k].add(d.scale(160));
            HitResult hr = n.clip(new ClipContext(origens[k], fim, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            if (hr.getType() != HitResult.Type.MISS) fim = hr.getLocation();
            if (feixes[k] == null) feixes[k] = visual(n, EfeitoCosmico.FEIXE, origens[k], 1.3F, k < 2 ? 0xFFF4C0 : 0x80E8FF);
            if (feixes[k] != null) feixes[k].mover(origens[k]).dir(d).comp((float) fim.distanceTo(origens[k])).forca(Math.min(1.0F, (t - 9) / 4.0F));
            if (t % 3 == 0) {
                part(n, ParticleTypes.EXPLOSION, fim.x, fim.y, fim.z, 1, 0.5, 0.5, 0.5, 0);
                AABB caixa = new AABB(origens[k], fim).inflate(2.5);
                for (LivingEntity e : n.getEntitiesOfClass(LivingEntity.class, caixa, this::atingivel)) {
                    if (e.getBoundingBox().inflate(1.2).clip(origens[k], fim).isEmpty()) continue;
                    e.hurt(fonteCosmica(), forca());
                    e.igniteForSeconds(6);
                }
            }
        }
    }

    /** Uma estrela nasce no ar, cresce e explode numa casca de luz. */
    private final class ExplosaoCosmica implements Efeito {
        private final Vec3 c;
        private final EfeitoCosmico estrela;
        private EfeitoCosmico casca;
        private final Set<UUID> atingidos = new HashSet<>();
        private int idade;

        ExplosaoCosmica(ServerLevel n, Vec3 c) {
            this.c = c;
            this.estrela = visual(n, EfeitoCosmico.ESTRELA, c, 0.3F, 0xFFD070);
            somEm(n, c, SoundEvents.BEACON_POWER_SELECT, 6.0F, 1.5F);
        }

        @Override
        public boolean tick(ServerLevel n) {
            idade++;
            if (idade <= 8) {
                if (estrela != null) estrela.raio(0.3F + 3.0F * idade / 8.0F).forca(idade / 8.0F);
                return true;
            }
            if (idade == 9) {
                tirar(estrela);
                casca = visual(n, EfeitoCosmico.CASCA, c, 0.5F, 0xFFC860);
                part(n, ParticleTypes.FLASH, c.x, c.y, c.z, 2, 0.5, 0.5, 0.5, 0);
                part(n, ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 1, 0, 0, 0, 0);
                part(n, ParticleTypes.END_ROD, c.x, c.y, c.z, 80, 0.2, 0.2, 0.2, 0.8);
                somEm(n, c, SoundEvents.GENERIC_EXPLODE.value(), 10.0F, 0.6F);
            }
            double r = (idade - 8) * 1.6;
            if (casca != null) casca.raio((float) r).forca((float) Math.max(0, 1 - r / 16.0));
            for (LivingEntity e : n.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(r + 1), SteveCosmico.this::atingivel)) {
                if (e.position().add(0, e.getBbHeight() * 0.5, 0).distanceTo(c) > r + 1 || !atingidos.add(e.getUUID())) continue;
                e.hurt(fonteCosmica(), forca());
                e.igniteForSeconds(6);
                empurrar(e, c, 2.5, 0.8);
            }
            return r < 16.0;
        }

        @Override
        public void fim() {
            tirar(estrela);
            tirar(casca);
        }
    }

    // =====================================================================
    // Cliente, morte, sons
    // =====================================================================

    private void auraNoCliente() {
        for (int i = 0; i < 3; i++) {
            this.level().addParticle(this.random.nextBoolean() ? ParticleTypes.END_ROD : ParticleTypes.ELECTRIC_SPARK,
                    getX() + (this.random.nextDouble() - 0.5) * LARGURA, getY() + this.random.nextDouble() * ALTURA,
                    getZ() + (this.random.nextDouble() - 0.5) * LARGURA, 0, 0.02, 0);
        }
        if (this.random.nextInt(2) == 0) {
            this.level().addParticle(poeira(this.random.nextInt(CORES.length), 3.0F), getX() + (this.random.nextDouble() - 0.5) * LARGURA * 1.4,
                    getY() + this.random.nextDouble() * ALTURA, getZ() + (this.random.nextDouble() - 0.5) * LARGURA * 1.4, 0, 0, 0);
        }
    }

    @Override
    protected void tickDeath() {
        super.tickDeath();
        if (!(this.level() instanceof ServerLevel n)) return;
        Vec3 c = this.position().add(0, ALTURA * 0.5, 0);
        for (int i = 0; i < 12; i++) {
            Vec3 o = aleatorioNaEsfera(30.0);
            part(n, ParticleTypes.END_ROD, c.x + o.x, c.y + o.y, c.z + o.z, 0, -o.x, -o.y, -o.z, 0.08);
        }
        if (this.deathTime == 19) {
            part(n, ParticleTypes.FLASH, c.x, c.y, c.z, 8, 4, 8, 4, 0);
            part(n, ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 8, 6, 15, 6, 0);
            som(SoundEvents.LIGHTNING_BOLT_THUNDER, 20.0F, 0.4F);
            som(SoundEvents.END_GATEWAY_SPAWN, 15.0F, 0.5F);
        }
    }

    @Override
    public void die(DamageSource fonte) {
        super.die(fonte);
        if (!this.level().isClientSide()) {
            avisar(Component.translatable("onipotencia.steve.morreu").withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC), false, 300);
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel nivelLoot, DamageSource fonte, boolean jogador) {
        super.dropCustomDeathLoot(nivelLoot, fonte, jogador);
        this.spawnAtLocation(new ItemStack(Items.NETHER_STAR, 24));
        this.spawnAtLocation(new ItemStack(Items.DIAMOND_BLOCK, 16));
        this.spawnAtLocation(new ItemStack(Items.NETHERITE_INGOT, 8));
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource fonte) {
        return SoundEvents.PLAYER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PLAYER_DEATH;
    }

    @Override
    protected float getSoundVolume() {
        return 10.0F;
    }

    @Override
    public float getVoicePitch() {
        return 0.35F;
    }
}
