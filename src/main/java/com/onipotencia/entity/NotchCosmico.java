package com.onipotencia.entity;

import com.onipotencia.Aniquilacao;
import com.onipotencia.Numeros;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * O Notch Cósmico: o criador, feito de espaço e de código (pele original: vazio com nebulosa verde, linhas de código
 * descendo pelo corpo, "{ }" aceso no peito, olhos verdes). O dobro do tamanho de um jogador, flutuando.
 * - Vida infinita (∞): nada finito tira dela, e nem um golpe só infinito (∞ − ∞ continua ∞). Só o que está além do
 *   infinito (o golpe ℵ transfinito ou Ω absoluto do Onipotente) o derruba. O /kill não chega ao fim dela.
 * - Todo ataque dele é dano infinito (o ∞ do mod: passa pelo criativo, armadura, encantamentos, efeitos e totem).
 * - Ritmo: cada coisa que ele faz leva no máximo 1 segundo; assim que acaba, ele já pode fazer de novo.
 * Os poderes (de programador):
 * - Golpe: o "M1" dele, um soco de dano infinito em quem estiver perto, uma vez por segundo;
 * - /tp: some e aparece atrás do alvo, e já emenda o golpe;
 * - Chuva de Código: colunas de caracteres caem em volta do alvo por 4 s; quem continua dentro depois de 1 s é apagado;
 * - Jaula de Código: barras de código prendem o alvo; em 2 s a jaula "compila" e quem está dentro é apagado;
 * - delete(): escreve "delete(alvo);" em cima do alvo, e meio segundo depois ele deixa de existir;
 * - Feixe de Dados: um raio verde de dados das mãos até o alvo, apagando o que estiver no caminho;
 * - Zona de Glitch: uma área com defeito por 5 s (quem está dentro é jogado de um lado para o outro, fica cego e tonto);
 *   quando ela "trava", quem ainda está dentro é apagado;
 * - void: o buraco negro dos cósmicos (dano finito, 10 s).
 * Caça jogadores (até no criativo) e mobs. Nenhum ataque quebra blocos.
 */
public class NotchCosmico extends ChefeCosmico {
    public static final float LARGURA = 1.2F, ALTURA = 3.6F, ESCALA = 2.0F;

    public static final int NADA = 0, GOLPE = 1, TELEPORTE = 2, CHUVA = 3, JAULA = 4, DELETAR = 5, FEIXE = 6, GLITCH = 7, VOID = 8;
    /** Nenhuma ação passa de 1 segundo (20 tiques). */
    public static final int[] DURACAO = {1, 6, 6, 16, 14, 12, 20, 14, 14};
    public static final String[] NOMES = {"", "golpe", "teleporte", "chuva", "jaula", "deletar", "feixe", "glitch", "void"};
    /** Depois de usar um poder, em 1 segundo ele pode usar o mesmo de novo. */
    private static final int RECARGA = 20;
    private static final int VERDE = 0x40FF80;

    private final int[] pronto = new int[NOMES.length];
    private int proximaBusca = 0, ultima = NADA, avisoInfinito = 0;
    private double angOrbita;
    private Vec3 ancora;
    private EfeitoCosmico feixe;
    /** Passou um golpe além do infinito: a vida infinita acabou. */
    private boolean alemDoInfinito = false;

    public NotchCosmico(EntityType<? extends NotchCosmico> tipo, Level level) {
        super(tipo, level, BossEvent.BossBarColor.GREEN);
        this.setNoGravity(true);
        this.angOrbita = this.random.nextDouble() * Math.PI * 2;
        this.xpReward = 5000;
    }

    public static AttributeSupplier.Builder atributos() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 1024.0)
                .add(Attributes.ATTACK_DAMAGE, 1000.0)
                .add(Attributes.MOVEMENT_SPEED, 0.5)
                .add(Attributes.FLYING_SPEED, 1.0)
                .add(Attributes.FOLLOW_RANGE, 160.0)
                .add(Attributes.ARMOR, 30.0)
                .add(Attributes.ARMOR_TOUGHNESS, 20.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    protected BigDecimal vidaMaxima() {
        return BigDecimal.ONE; // só um marcador: a vida dele é infinita
    }

    @Override
    protected boolean vidaInfinita() {
        return !alemDoInfinito;
    }

    @Override
    protected String chaveBarra() {
        return "onipotencia.chefe.barra.notch";
    }

    @Override
    protected boolean pegaCriativo() {
        return true;
    }

    @Override
    protected DamageSource fonteCosmica() {
        return Aniquilacao.fonte(this.level(), Aniquilacao.COSMICA, this, this);
    }

    /** O dano infinito (o mesmo ∞ do golpe do Onipotente). */
    private void infinito(LivingEntity e) {
        if (!atingivel(e)) return;
        e.invulnerableTime = 0;
        e.hurt(Aniquilacao.fonte(this.level(), Aniquilacao.INFINITO, this, this), Float.MAX_VALUE);
    }

    public float faseDaAcao(float pt) {
        int a = acao();
        if (a <= NADA || a >= DURACAO.length) return 0;
        return Mth.clamp((this.tickCount - inicioAcao() + pt) / DURACAO[a], 0.0F, 1.0F);
    }

    @Override
    protected void mudouDeFase(int f) {
        // a vida não muda: não há fases
    }

    // =====================================================================
    // A vida infinita
    // =====================================================================

    @Override
    public boolean hurt(DamageSource fonte, float dano) {
        if (this.level().isClientSide()) return false;
        int nivel = Aniquilacao.nivelDaFonte(fonte);
        if (nivel >= Numeros.TRANSFINITO && (fonte.getEntity() == null || !aliado(fonte.getEntity()))) {
            // além do infinito: alcança até a vida infinita
            alemDoInfinito = true;
            this.invulnerableTime = 0;
            if (this.level() instanceof ServerLevel n) {
                Vec3 c = this.position().add(0, ALTURA * 0.5, 0);
                part(n, ParticleTypes.FLASH, c.x, c.y, c.z, 3, 0.5, 0.5, 0.5, 0);
                efeitos.add(new Clarao(n, c, 20.0, 1.5, 0xFFFFFF));
            }
        }
        boolean r = super.hurt(fonte, dano);
        if (!alemDoInfinito && fonte.getEntity() instanceof ServerPlayer p && avisoInfinito <= 0) {
            avisoInfinito = 40;
            p.displayClientMessage(Component.translatable(nivel >= Numeros.INFINITO ? "onipotencia.notch.infinito_menos_infinito"
                    : "onipotencia.notch.vida_infinita").withStyle(ChatFormatting.GREEN), true);
        }
        return r;
    }

    /** O /kill (e o resto que chama kill()) não chega ao fim de uma vida infinita. */
    @Override
    public void kill() {
        if (alemDoInfinito) {
            super.kill();
            return;
        }
        avisar(Component.translatable("onipotencia.notch.resiste_kill").withStyle(ChatFormatting.GREEN, ChatFormatting.ITALIC), false, 256);
        som(SoundEvents.TOTEM_USE, 6.0F, 0.6F);
    }

    // =====================================================================
    // O tique
    // =====================================================================

    @Override
    protected void registerGoals() {
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return this.getBoundingBox().inflate(4.0);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 256.0 * 256.0;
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
        if (avisoInfinito > 0) avisoInfinito--;

        LivingEntity alvo = this.getTarget();
        if (alvo != null && (!alvo.isAlive() || !atingivel(alvo) || alvo.distanceToSqr(this) > 200 * 200 || alvo.level() != nivel)) {
            this.setTarget(null);
            alvo = null;
        }
        if (--proximaBusca <= 0) {
            proximaBusca = 6;
            LivingEntity novo = procurar(128.0);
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
        voar(alvo, a);
        if (alvo != null && a == NADA) escolher(alvo);
        if (this.tickCount % 100 == 0) som(SoundEvents.BEACON_AMBIENT, 2.0F, 1.6F);
    }

    private boolean podeUsar(int a) {
        return this.tickCount >= pronto[a];
    }

    private void escolher(LivingEntity alvo) {
        double d = alvo.distanceTo(this);
        if (d < 5.5 && podeUsar(GOLPE)) {
            comecar(GOLPE);
            pronto[GOLPE] = this.tickCount + RECARGA;
            return;
        }
        int escolha = NADA;
        if (d > 22 && podeUsar(TELEPORTE) && this.random.nextInt(3) != 0) escolha = TELEPORTE;
        if (escolha == NADA) {
            int[] op = d < 5.5 ? new int[]{JAULA, DELETAR, GLITCH, CHUVA, TELEPORTE}
                    : new int[]{CHUVA, JAULA, DELETAR, FEIXE, GLITCH, VOID, TELEPORTE, DELETAR, FEIXE, CHUVA};
            for (int tentativa = 0; tentativa < 6 && escolha == NADA; tentativa++) {
                int c = op[this.random.nextInt(op.length)];
                if (podeUsar(c) && (c != ultima || tentativa >= 4)) escolha = c;
            }
        }
        if (escolha == NADA) return;
        ultima = escolha;
        comecar(escolha);
        pronto[escolha] = this.tickCount + RECARGA; // 1 segundo depois de começar, pode de novo
        avisar(Component.translatable("onipotencia.notch.ataque." + NOMES[escolha]).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true, 128);
    }

    private void voar(LivingEntity alvo, int a) {
        Vec3 destino;
        if (alvo != null) {
            angOrbita += 0.03;
            if (a == GOLPE || d2(alvo) < 49) {
                Vec3 fora = this.position().subtract(alvo.position()).multiply(1, 0, 1);
                fora = fora.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : fora.normalize();
                destino = alvo.position().add(fora.scale(2.2)).add(0, 0.3, 0);
            } else {
                destino = alvo.position().add(Math.cos(angOrbita) * 5.0, 2.5 + Math.sin(this.tickCount * 0.09) * 1.0, Math.sin(angOrbita) * 5.0);
            }
            this.getLookControl().setLookAt(alvo, 90.0F, 90.0F);
            double dx = alvo.getX() - getX(), dz = alvo.getZ() - getZ();
            float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
            this.setYRot(yaw);
            this.yBodyRot = yaw;
            this.yHeadRot = yaw;
        } else {
            if (ancora == null) ancora = this.position();
            destino = ancora.add(0, Math.sin(this.tickCount * 0.05) * 0.6, 0);
        }
        Vec3 v = this.getDeltaMovement();
        Vec3 d = destino.subtract(this.position());
        double dist = d.length();
        if (dist > 0.3) v = v.add(d.scale(Math.min(0.16, dist * 0.06) / dist));
        if (this.horizontalCollision) v = v.add(0, 0.2, 0);
        this.setDeltaMovement(v);
    }

    private double d2(LivingEntity e) {
        return e.distanceToSqr(this);
    }

    @Override
    public void travel(Vec3 entrada) {
        if (this.isControlledByLocalInstance()) {
            this.move(MoverType.SELF, this.getDeltaMovement());
            this.setDeltaMovement(this.getDeltaMovement().scale(0.85));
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

    private Vec3 maos() {
        return this.getEyePosition().add(this.getLookAngle().scale(1.4)).add(0, -0.9, 0);
    }

    private Vec3 noChao(ServerLevel n, Vec3 p) {
        int y = n.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(p.x), Mth.floor(p.z));
        // se estiver numa caverna (o alvo abaixo da superfície), fica na altura dele
        return y > p.y + 3 ? p : new Vec3(p.x, y, p.z);
    }

    private static final DustParticleOptions PO_VERDE = new DustParticleOptions(new Vector3f(0.25F, 1.0F, 0.5F), 1.6F);

    // =====================================================================
    // Os poderes (nenhum passa de 1 segundo)
    // =====================================================================

    private void agir(ServerLevel n, int a, int t, LivingEntity alvo) {
        Vec3 p = alvo != null ? alvo.position() : this.position().add(this.getLookAngle().scale(8));
        switch (a) {
            case GOLPE -> {
                if (t == 2 && alvo != null && alvo.distanceTo(this) < 6.5) {
                    infinito(alvo);
                    empurrar(alvo, this.position(), 1.5, 0.5);
                    Vec3 q = alvo.position().add(0, alvo.getBbHeight() * 0.5, 0);
                    efeitos.add(new Clarao(n, q, 4.0, 0.8, VERDE));
                    part(n, ParticleTypes.FLASH, q.x, q.y, q.z, 1, 0, 0, 0, 0);
                    part(n, PO_VERDE, q.x, q.y, q.z, 40, 0.4, 0.4, 0.4, 0.3);
                    somEm(n, q, SoundEvents.PLAYER_ATTACK_CRIT, 3.0F, 0.6F);
                    somEm(n, q, SoundEvents.AMETHYST_BLOCK_BREAK, 3.0F, 1.6F);
                }
            }
            case TELEPORTE -> {
                if (t == 0 && alvo != null) {
                    Vec3 de = this.position();
                    Vec3 olhar = alvo.getLookAngle().multiply(1, 0, 1);
                    olhar = olhar.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : olhar.normalize();
                    Vec3 atras = alvo.position().subtract(olhar.scale(2.2));
                    rastro(n, de);
                    texto(n, de.add(0, ALTURA + 0.5, 0), "/tp @s " + alvo.getName().getString(), 0.5F, 20);
                    this.teleportTo(atras.x, atras.y, atras.z);
                    this.setDeltaMovement(Vec3.ZERO);
                    rastro(n, atras);
                    somEm(n, de, SoundEvents.ENDERMAN_TELEPORT, 3.0F, 0.7F);
                    somEm(n, atras, SoundEvents.ENDERMAN_TELEPORT, 3.0F, 1.3F);
                    pronto[GOLPE] = 0; // o golpe vem logo depois
                }
            }
            case CHUVA -> {
                if (t == 0) som(SoundEvents.BEACON_ACTIVATE, 4.0F, 1.6F);
                if (t == 8) efeitos.add(new ChuvaDeCodigo(n, noChao(n, p)));
            }
            case JAULA -> {
                if (t == 0) som(SoundEvents.IRON_DOOR_CLOSE, 4.0F, 0.6F);
                if (t == 6 && alvo != null) efeitos.add(new JaulaDeCodigo(n, alvo.position()));
            }
            case DELETAR -> {
                if (t == 0 && alvo != null) efeitos.add(new Deletar(n, alvo));
            }
            case FEIXE -> feixeDeDados(n, t, alvo);
            case GLITCH -> {
                if (t == 0) som(SoundEvents.ELDER_GUARDIAN_CURSE, 3.0F, 1.8F);
                if (t == 6) efeitos.add(new ZonaDeGlitch(n, noChao(n, p)));
            }
            case VOID -> {
                if (t == 0) {
                    texto(n, this.position().add(0, ALTURA + 0.6, 0), "void();", 0.6F, 30);
                    som(SoundEvents.BEACON_DEACTIVATE, 4.0F, 0.6F);
                }
                if (t == 8) buracoNegro(n, p.add(0, 2.0, 0), 2.4F);
            }
            default -> {
            }
        }
    }

    private void fimDaAcao() {
        tirar(feixe);
        feixe = null;
    }

    private void rastro(ServerLevel n, Vec3 p) {
        part(n, PO_VERDE, p.x, p.y + ALTURA * 0.5, p.z, 60, 0.5, ALTURA * 0.3, 0.5, 0.1);
        part(n, ParticleTypes.REVERSE_PORTAL, p.x, p.y + ALTURA * 0.5, p.z, 40, 0.4, ALTURA * 0.3, 0.4, 0.2);
    }

    /** Uma linha de código no ar, que some sozinha. */
    private void texto(ServerLevel n, Vec3 onde, String t, float tamanho, int duracao) {
        EfeitoCosmico e = visual(n, EfeitoCosmico.TEXTO, onde, tamanho, VERDE);
        if (e != null) e.texto(t).vida(duracao);
    }

    /** O feixe de dados: das mãos até o alvo; apaga o que estiver no caminho. */
    private void feixeDeDados(ServerLevel n, int t, LivingEntity alvo) {
        if (t == 0) {
            som(SoundEvents.BEACON_POWER_SELECT, 4.0F, 1.8F);
            som(SoundEvents.GUARDIAN_ATTACK, 3.0F, 1.4F);
        }
        Vec3 o = maos();
        if (t < 4) {
            part(n, PO_VERDE, o.x, o.y, o.z, 6, 0.2, 0.2, 0.2, 0.05);
            return;
        }
        Vec3 mira = alvo != null ? alvo.position().add(0, alvo.getBbHeight() * 0.5, 0) : o.add(this.getLookAngle().scale(40));
        Vec3 d = mira.subtract(o);
        if (d.lengthSqr() < 1.0E-4) return;
        d = d.normalize();
        Vec3 fim = o.add(d.scale(96));
        HitResult hr = n.clip(new ClipContext(o, fim, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (hr.getType() != HitResult.Type.MISS) fim = hr.getLocation();
        if (feixe == null) feixe = visual(n, EfeitoCosmico.FEIXE, o, 0.7F, VERDE);
        if (feixe != null) feixe.mover(o).dir(d).comp((float) fim.distanceTo(o)).forca(Math.min(1.0F, (t - 3) / 3.0F));
        if (t % 2 == 0) {
            part(n, PO_VERDE, fim.x, fim.y, fim.z, 12, 0.4, 0.4, 0.4, 0.2);
            AABB caixa = new AABB(o, fim).inflate(1.5);
            for (LivingEntity e : n.getEntitiesOfClass(LivingEntity.class, caixa, this::atingivel)) {
                if (e.getBoundingBox().inflate(0.8).clip(o, fim).isEmpty()) continue;
                infinito(e);
            }
        }
    }

    // =====================================================================
    // Os efeitos que ficam
    // =====================================================================

    /** A chuva de código: 4 s; quem continua dentro depois do primeiro segundo é apagado. */
    private final class ChuvaDeCodigo implements Efeito {
        private static final float R = 6.0F, H = 14.0F;
        private final Vec3 c;
        private final EfeitoCosmico ver;
        private int idade;

        ChuvaDeCodigo(ServerLevel n, Vec3 c) {
            this.c = c;
            this.ver = visual(n, EfeitoCosmico.CODIGO, c, R, VERDE);
            if (ver != null) ver.comp(H).forca(0.0F);
        }

        @Override
        public boolean tick(ServerLevel n) {
            idade++;
            if (ver != null) ver.forca(Math.min(1.0F, Math.min(idade / 10.0F, (80 - idade) / 10.0F)));
            if (idade % 5 == 0) somEm(n, c, SoundEvents.NOTE_BLOCK_HAT.value(), 1.5F, 1.4F + NotchCosmico.this.random.nextFloat() * 0.6F);
            if (idade >= 20 && idade % 5 == 0) {
                for (LivingEntity e : n.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(R, H, R), NotchCosmico.this::atingivel)) {
                    double dx = e.getX() - c.x, dz = e.getZ() - c.z;
                    if (dx * dx + dz * dz > R * R || e.getY() < c.y - 1 || e.getY() > c.y + H) continue;
                    part(n, PO_VERDE, e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ(), 30, 0.3, 0.5, 0.3, 0.1);
                    infinito(e);
                }
            }
            return idade < 80;
        }

        @Override
        public void fim() {
            tirar(ver);
        }
    }

    /** A jaula de código: prende quem está dentro; em 2 s ela compila e quem está dentro é apagado. */
    private final class JaulaDeCodigo implements Efeito {
        private static final float R = 1.8F, H = 4.0F;
        private final Vec3 c;
        private final EfeitoCosmico ver, rotulo;
        private int idade;

        JaulaDeCodigo(ServerLevel n, Vec3 c) {
            this.c = c;
            this.ver = visual(n, EfeitoCosmico.JAULA, c, R, VERDE);
            if (ver != null) ver.comp(H).forca(0.0F);
            this.rotulo = visual(n, EfeitoCosmico.TEXTO, c.add(0, H + 0.6, 0), 0.5F, VERDE);
            if (rotulo != null) rotulo.texto("while (true) { }");
            somEm(n, c, SoundEvents.IRON_DOOR_CLOSE, 3.0F, 0.5F);
            somEm(n, c, SoundEvents.CHAIN_PLACE, 3.0F, 0.6F);
        }

        @Override
        public boolean tick(ServerLevel n) {
            idade++;
            if (ver != null) ver.forca(Math.min(1.0F, idade / 5.0F));
            List<LivingEntity> dentro = n.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(R + 1.5, H, R + 1.5), NotchCosmico.this::atingivel);
            for (LivingEntity e : dentro) {
                Vec3 rel = e.position().subtract(c).multiply(1, 0, 1);
                if (rel.length() > R + 1.2 || e.getY() < c.y - 1.5 || e.getY() > c.y + H) continue;
                if (rel.length() > R - 0.4) {
                    Vec3 volta = c.add(rel.normalize().scale(R - 0.5));
                    e.teleportTo(volta.x, e.getY(), volta.z);
                }
                e.setDeltaMovement(0, Math.min(0, e.getDeltaMovement().y), 0);
                e.hurtMarked = true;
            }
            if (idade == 30 && rotulo != null) rotulo.texto("compile();");
            if (idade == 40) {
                part(n, ParticleTypes.FLASH, c.x, c.y + H * 0.5, c.z, 2, 0.3, 0.3, 0.3, 0);
                part(n, PO_VERDE, c.x, c.y + H * 0.5, c.z, 120, R * 0.5, H * 0.4, R * 0.5, 0.3);
                somEm(n, c, SoundEvents.GENERIC_EXPLODE.value(), 3.0F, 1.4F);
                somEm(n, c, SoundEvents.ANVIL_LAND, 3.0F, 1.8F);
                for (LivingEntity e : dentro) {
                    Vec3 rel = e.position().subtract(c).multiply(1, 0, 1);
                    if (rel.length() <= R + 1.2 && e.getY() >= c.y - 1.5 && e.getY() <= c.y + H) infinito(e);
                }
                efeitos.add(new Clarao(n, c.add(0, H * 0.5, 0), 6.0, 0.8, VERDE));
            }
            return idade < 46;
        }

        @Override
        public void fim() {
            tirar(ver);
            tirar(rotulo);
        }
    }

    /** "delete(alvo);" em cima do alvo; meio segundo depois ele deixa de existir. */
    private final class Deletar implements Efeito {
        private final UUID quem;
        private final EfeitoCosmico rotulo;
        private int idade;

        Deletar(ServerLevel n, LivingEntity alvo) {
            this.quem = alvo.getUUID();
            this.rotulo = visual(n, EfeitoCosmico.TEXTO, alvo.position().add(0, alvo.getBbHeight() + 0.8, 0), 0.6F, VERDE);
            if (rotulo != null) rotulo.texto("delete(" + alvo.getName().getString() + ");");
            somEm(n, alvo.position(), SoundEvents.UI_BUTTON_CLICK.value(), 3.0F, 1.6F);
        }

        @Override
        public boolean tick(ServerLevel n) {
            idade++;
            if (!(n.getEntity(quem) instanceof LivingEntity alvo) || !alvo.isAlive()) return idade < 12;
            Vec3 topo = alvo.position().add(0, alvo.getBbHeight() + 0.8, 0);
            if (rotulo != null) rotulo.mover(topo).cor(idade >= 10 ? 0xFF5050 : VERDE);
            if (idade % 3 == 0) somEm(n, alvo.position(), SoundEvents.UI_BUTTON_CLICK.value(), 1.0F, 1.9F);
            if (idade == 10) {
                Vec3 q = alvo.position().add(0, alvo.getBbHeight() * 0.5, 0);
                part(n, PO_VERDE, q.x, q.y, q.z, 80, alvo.getBbWidth() * 0.5, alvo.getBbHeight() * 0.4, alvo.getBbWidth() * 0.5, 0.15);
                part(n, ParticleTypes.REVERSE_PORTAL, q.x, q.y, q.z, 60, 0.3, 0.6, 0.3, 0.3);
                somEm(n, q, SoundEvents.ILLUSIONER_MIRROR_MOVE, 3.0F, 1.4F);
                infinito(alvo);
            }
            return idade < 16;
        }

        @Override
        public void fim() {
            tirar(rotulo);
        }
    }

    /** A zona de glitch: 5 s jogando quem está dentro de um lado para o outro; quando trava, apaga quem ficou. */
    private final class ZonaDeGlitch implements Efeito {
        private static final float R = 6.5F;
        private final Vec3 c;
        private final EfeitoCosmico ver;
        private final Map<UUID, Integer> pulos = new HashMap<>();
        private int idade;

        ZonaDeGlitch(ServerLevel n, Vec3 c) {
            this.c = c;
            this.ver = visual(n, EfeitoCosmico.GLITCH, c, R, 0xFF40C0);
            if (ver != null) ver.forca(0.0F);
        }

        private boolean dentro(LivingEntity e) {
            double dx = e.getX() - c.x, dz = e.getZ() - c.z;
            return dx * dx + dz * dz <= R * R && e.getY() >= c.y - 2 && e.getY() <= c.y + R * 1.5;
        }

        @Override
        public boolean tick(ServerLevel n) {
            idade++;
            if (ver != null) ver.forca(Math.min(1.0F, Math.min(idade / 6.0F, (100 - idade) / 4.0F + 0.2F)));
            if (idade % 4 == 0) somEm(n, c, SoundEvents.NOTE_BLOCK_BIT.value(), 1.5F, 0.5F + NotchCosmico.this.random.nextFloat() * 1.5F);
            List<LivingEntity> l = n.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(R, R * 1.5, R), NotchCosmico.this::atingivel);
            for (LivingEntity e : l) {
                if (!dentro(e)) continue;
                int k = pulos.merge(e.getUUID(), 1, Integer::sum);
                if (k % 12 == 1) {
                    // um "pulo" de imagem quebrada: aparece um pouco para o lado
                    double ang = NotchCosmico.this.random.nextDouble() * Math.PI * 2, dist = 1.5 + NotchCosmico.this.random.nextDouble() * 2.5;
                    Vec3 novo = new Vec3(e.getX() + Math.cos(ang) * dist, e.getY(), e.getZ() + Math.sin(ang) * dist);
                    Vec3 rel = novo.subtract(c).multiply(1, 0, 1);
                    if (rel.length() > R - 0.5) novo = c.add(rel.normalize().scale(R - 1.0)).add(0, e.getY() - c.y, 0);
                    if (n.noCollision(e, e.getBoundingBox().move(novo.subtract(e.position())))) e.teleportTo(novo.x, novo.y, novo.z);
                    e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0));
                    e.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 120, 0));
                    part(n, PO_VERDE, e.getX(), e.getY() + 1, e.getZ(), 20, 0.3, 0.5, 0.3, 0.1);
                }
            }
            if (idade == 100) {
                // travou
                part(n, ParticleTypes.FLASH, c.x, c.y + 2, c.z, 3, 1, 1, 1, 0);
                somEm(n, c, SoundEvents.GENERIC_EXPLODE.value(), 4.0F, 1.6F);
                somEm(n, c, SoundEvents.WARDEN_SONIC_BOOM, 3.0F, 1.8F);
                for (LivingEntity e : l) if (dentro(e)) infinito(e);
                efeitos.add(new Clarao(n, c.add(0, 1, 0), R * 1.6, 1.2, 0xFF40C0));
            }
            return idade < 102;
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
        for (int i = 0; i < 2; i++) {
            this.level().addParticle(PO_VERDE, getX() + (this.random.nextDouble() - 0.5) * LARGURA * 2.5,
                    getY() + this.random.nextDouble() * ALTURA, getZ() + (this.random.nextDouble() - 0.5) * LARGURA * 2.5, 0, -0.05, 0);
        }
        if (this.random.nextInt(3) == 0) {
            this.level().addParticle(ParticleTypes.END_ROD, getX() + (this.random.nextDouble() - 0.5) * LARGURA * 2,
                    getY() + this.random.nextDouble() * ALTURA, getZ() + (this.random.nextDouble() - 0.5) * LARGURA * 2, 0, 0.01, 0);
        }
    }

    @Override
    protected void tickDeath() {
        super.tickDeath();
        if (!(this.level() instanceof ServerLevel n)) return;
        Vec3 c = this.position().add(0, ALTURA * 0.5, 0);
        for (int i = 0; i < 6; i++) {
            Vec3 o = aleatorioNaEsfera(8.0);
            part(n, PO_VERDE, c.x + o.x, c.y + o.y, c.z + o.z, 0, -o.x, -o.y, -o.z, 0.1);
        }
        if (this.deathTime == 19) {
            part(n, ParticleTypes.FLASH, c.x, c.y, c.z, 6, 1, 2, 1, 0);
            som(SoundEvents.END_GATEWAY_SPAWN, 8.0F, 1.2F);
            som(SoundEvents.BEACON_DEACTIVATE, 8.0F, 0.5F);
        }
    }

    @Override
    public void die(DamageSource fonte) {
        super.die(fonte);
        if (!this.level().isClientSide()) {
            avisar(Component.translatable("onipotencia.notch.morreu").withStyle(ChatFormatting.GREEN, ChatFormatting.ITALIC), false, 300);
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel nivelLoot, DamageSource fonte, boolean jogador) {
        super.dropCustomDeathLoot(nivelLoot, fonte, jogador);
        this.spawnAtLocation(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 16));
        this.spawnAtLocation(new ItemStack(Items.NETHER_STAR, 32));
        this.spawnAtLocation(new ItemStack(Items.COMMAND_BLOCK, 1));
    }

    @Override
    public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("AlemDoInfinito", alemDoInfinito);
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        alemDoInfinito = tag.getBoolean("AlemDoInfinito");
        super.readAdditionalSaveData(tag);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource fonte) {
        return SoundEvents.AMETHYST_BLOCK_HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.BEACON_DEACTIVATE;
    }

    @Override
    protected float getSoundVolume() {
        return 3.0F;
    }

    @Override
    public float getVoicePitch() {
        return 0.8F;
    }
}
