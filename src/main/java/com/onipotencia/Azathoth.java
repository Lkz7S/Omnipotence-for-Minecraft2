package com.onipotencia;

import com.onipotencia.network.AzathothPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Azathoth, o deus cego no centro do caos, dormindo no céu.
 *
 * Não é uma criatura comum: é uma presença do mundo (o coração dele é uma entidade que nada acerta, nem /kill).
 * O corpo (FormaAzathoth) é o mesmo no servidor e no cliente: a cabeça é um buraco negro, preso a um corpo de carapaça
 * com oito patas articuladas (as da frente em arco por cima dele), a boca-olho no peito e dezenas de tentáculos pendurados.
 * O desenho é todo calculado no cliente (client/AzathothCliente). Aqui, no servidor, o que a presença faz:
 * - Loucura e medo: as criaturas fogem dele e esquecem quem atacavam; os jogadores perto ficam tontos,
 *   a vista escurece em ondas e ouvem coisas.
 * - Sem perceber, ele devora: o que o corpo, as patas e o buraco negro atravessam some, as pontas dos tentáculos
 *   (que pendem até o chão) abrem sulcos por onde ele passa, e o buraco negro puxa o que está perto.
 * - O Onipotente nunca é devorado nem enlouquece (nem os corpos/clones dele).
 * - O que ele devora deixa de existir de verdade (o Fim: atravessa a imortalidade e a Transcendência).
 * - O Onipotente pode controlá-lo, devorar ao acaso e acordá-lo (AzathothControle).
 */
public final class Azathoth {
    private Azathoth() {}

    /** O tamanho dele (do alto do buraco negro até a ponta dos tentáculos), em blocos. */
    public static final double DIAMETRO_PADRAO = 500;
    /** Quantos raios dá a altura toda (o raio é a escala do corpo: o pedido de "500 blocos" é a altura). */
    public static final double ALTURA = 1.75;
    /** A altura do coração acima do chão quando ele vaga sozinho (em raios): as pontas dos tentáculos mais compridos raspam no chão. */
    public static final double PAIRA = 1.0;

    public static final class Ser {
        public double x, y, z;
        public float raio;
        public int semente;
        public long nascimento;
        /** Para onde ele olha e vai (o peito, com a boca, vira para cá; a vertical inclina o corpo). */
        public double ax = 0, ay = -0.3, az = 0.95;
        /** O tique em que ele começou a acordar (-1 = dormindo). Não é salvo: se o mundo fechar no meio, ele volta a dormir. */
        public long despertar = -1;
        /** Quantos deixaram de existir neste despertar. */
        int apagados;
        /** Velocidade (vagando sozinho, ou quando o Onipotente o move). */
        double vx, vy, vz;
        /** O território: ele vaga em volta deste ponto (onde foi invocado). */
        public double casaX, casaZ;
        /** Vaga sozinho devorando (false = "Azathoth, pare"). */
        public boolean vagar = true;
        /** Para onde está indo agora, e quando escolhe outro lugar (não é salvo). */
        double alvoX, alvoZ;
        long trocaAlvo;
        /** Quando ele estica os tentáculos sozinho de novo. */
        long proximoGolpe;
        /** O coração dele (a entidade com a caixa de colisão pequena). */
        java.util.UUID coracao;

        public java.util.UUID coracaoId() {
            return coracao;
        }

        CompoundTag salvar() {
            CompoundTag t = new CompoundTag();
            t.putDouble("x", x);
            t.putDouble("y", y);
            t.putDouble("z", z);
            t.putFloat("raio", raio);
            t.putInt("semente", semente);
            t.putLong("nascimento", nascimento);
            t.putDouble("ax", ax);
            t.putDouble("ay", ay);
            t.putDouble("az", az);
            t.putDouble("casaX", casaX);
            t.putDouble("casaZ", casaZ);
            t.putBoolean("vagar", vagar);
            t.putInt("v", 2);
            return t;
        }

        static Ser ler(CompoundTag t) {
            Ser s = new Ser();
            s.x = t.getDouble("x");
            s.y = t.getDouble("y");
            s.z = t.getDouble("z");
            s.raio = Math.max(10.0F, t.getFloat("raio"));
            // antes da 1.17 o tamanho padrão era 1000 (agora é 500 de altura: o corpo novo)
            if (t.getInt("v") < 2 && Math.abs(s.raio - 500.0F) < 0.01F) s.raio = (float) (DIAMETRO_PADRAO / ALTURA);
            s.semente = t.getInt("semente");
            s.nascimento = t.getLong("nascimento");
            if (t.contains("ax")) {
                s.ax = t.getDouble("ax");
                s.ay = t.getDouble("ay");
                s.az = t.getDouble("az");
            }
            s.normalizarEixo();
            s.casaX = t.contains("casaX") ? t.getDouble("casaX") : s.x;
            s.casaZ = t.contains("casaZ") ? t.getDouble("casaZ") : s.z;
            s.vagar = !t.contains("vagar") || t.getBoolean("vagar");
            return s;
        }

        void normalizarEixo() {
            double l = Math.sqrt(ax * ax + ay * ay + az * az);
            if (l < 1.0E-6) {
                ax = 0;
                ay = -0.3;
                az = 0.95;
                l = Math.sqrt(ay * ay + az * az);
            }
            ax /= l;
            ay /= l;
            az /= l;
        }

        /** O corpo dele agora (como o servidor o vê: sem a fome, que é só do desenho). */
        FormaAzathoth.Corpo corpo(long tempo, double r) {
            double acorda = despertar < 0 ? 0 : Mth.clamp((tempo - despertar) / (FormaAzathoth.ABRIR * 0.75), 0.0, 1.0);
            return FormaAzathoth.corpo(tempo / 20.0, semente, r, ax, ay, az, vx, vy, vz, 0, acorda);
        }

        /** O raio de agora (ele vai surgindo do nada nos primeiros 10 segundos). */
        double raioAgora(long tempo) {
            double f = Mth.clamp((tempo - nascimento) / 200.0, 0.0, 1.0);
            return raio * f * f * (3 - 2 * f);
        }
    }

    public static final class Dados extends SavedData {
        public static final SavedData.Factory<Dados> FABRICA = new SavedData.Factory<>(Dados::new, Dados::carregar, null);
        final List<Ser> seres = new ArrayList<>();

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registros) {
            ListTag l = new ListTag();
            for (Ser s : seres) l.add(s.salvar());
            tag.put("seres", l);
            return tag;
        }

        public static Dados carregar(CompoundTag tag, HolderLookup.Provider registros) {
            Dados d = new Dados();
            ListTag l = tag.getList("seres", Tag.TAG_COMPOUND);
            for (int i = 0; i < l.size(); i++) d.seres.add(Ser.ler(l.getCompound(i)));
            return d;
        }
    }

    private static final Map<ResourceKey<Level>, Dados> CACHE = new HashMap<>();
    private static boolean algum = false;

    static Dados dados(ServerLevel nivel) {
        return CACHE.computeIfAbsent(nivel.dimension(), k -> nivel.getDataStorage().computeIfAbsent(Dados.FABRICA, "onipotencia_azathoth"));
    }

    @SubscribeEvent
    public static void aoIniciar(ServerStartedEvent event) {
        CACHE.clear();
        algum = false;
        for (ServerLevel nivel : event.getServer().getAllLevels()) {
            if (!dados(nivel).seres.isEmpty()) algum = true;
        }
    }

    @SubscribeEvent
    public static void aoParar(ServerStoppedEvent event) {
        CACHE.clear();
        algum = false;
    }

    @SubscribeEvent
    public static void aoEntrar(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) enviar(p);
    }

    @SubscribeEvent
    public static void aoMudarDeMundo(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) enviar(p);
    }

    // =====================================================================
    // Invocar e dispensar
    // =====================================================================

    /** O Azathoth deste mundo (um só), ou null. */
    public static Ser unico(ServerLevel nivel) {
        List<Ser> l = dados(nivel).seres;
        return l.isEmpty() ? null : l.get(0);
    }

    public static void comando(ServerPlayer p, Desejos.Pedido d) {
        ServerLevel nivel = p.serverLevel();
        Dados dd = dados(nivel);
        // acordar: o ataque supremo ("não acorde Azathoth" não faz nada)
        if (d.tem(" acord", " despert", " wake", " awaken", " despiert")) {
            if (d.ligar()) AzathothControle.acordarPorDesejo(p);
            else Desejos.ok(p, "azathoth_dorme");
            return;
        }
        // controlar (e soltar)
        boolean soltar = d.tem(" solt", " libert", " release", " stop control", " parar de control", " deixar de control",
                " dejar de control", " let go");
        if (soltar || d.tem(" control", " possu", " encarn", " comand", " pilot", " ser azathoth", " virar azathoth",
                " vire azathoth", " become azathoth", " be azathoth", " convert", " ser el azathoth")) {
            if (soltar || !d.ligar()) AzathothControle.soltar(p, true);
            else AzathothControle.controlar(p);
            return;
        }
        // vagar sozinho (ou ficar parado)
        boolean parar = d.tem(" pare", " parado", " parada", " fique", " fica ", " quieto", " stay", " stop", " detente", " quedate");
        if (parar || d.tem(" vag", " ande", " andar", " anda ", " wander", " roam", " deambul", " camin", " passe", " passear")) {
            Ser s = unico(nivel);
            if (s == null) {
                Desejos.erro(p, "azathoth_nenhum");
                return;
            }
            s.vagar = !parar && d.ligar();
            if (!s.vagar) {
                s.vx = 0;
                s.vy = 0;
                s.vz = 0;
            } else {
                s.casaX = p.getX();
                s.casaZ = p.getZ();
                s.trocaAlvo = 0;
            }
            dd.setDirty();
            Desejos.ok(p, s.vagar ? "azathoth_vagando" : "azathoth_parado");
            return;
        }
        // devorar ao acaso
        if (d.tem(" devor", " devour", " engol", " eat ", " comer", " traga", " tragar", " swallow")) {
            if (d.ligar()) AzathothControle.devorarPorDesejo(p);
            else Desejos.ok(p, "azathoth_dorme");
            return;
        }
        if (!d.ligar() || d.tem(" apag", " dispens", " embora", " sumir", " some ", " suma ", " remov", " desinvoc", " banir", " bana ",
                " expuls", " mande ele", " dismiss", " banish", " remove", " send away", " desterr", " desped", " devolv", " volte ao caos",
                " voltar ao caos")) {
            if (dd.seres.isEmpty()) {
                Desejos.erro(p, "azathoth_nenhum");
                return;
            }
            AzathothControle.aoSumir(nivel);
            dd.seres.clear();
            dd.setDirty();
            sincronizar(nivel);
            recontar(nivel.getServer());
            Desejos.ok(p, "azathoth_sumiu");
            return;
        }
        double diametro = DIAMETRO_PADRAO;
        List<Double> v = d.valores();
        if (!v.isEmpty()) diametro = v.get(0);
        diametro = Mth.clamp(diametro, 50.0, 20000.0);
        float raio = (float) (diametro / ALTURA);

        // um só por mundo: invocar de novo troca o antigo
        AzathothControle.aoSumir(nivel);
        dd.seres.clear();
        Vec3 olhar = p.getViewVector(1.0F);
        Vec3 dir = new Vec3(olhar.x, 0, olhar.z);
        dir = dir.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : dir.normalize();
        // perto: na sua frente, as patas da frente a uns 150 blocos de você (dá para vê-lo inteiro sem virar a cabeça)
        double dist = raio * 0.85 + 100;
        Ser s = new Ser();
        s.x = p.getX() + dir.x * dist;
        s.z = p.getZ() + dir.z * dist;
        int bx = Mth.floor(s.x), bz = Mth.floor(s.z);
        double chao = nivel.hasChunk(bx >> 4, bz >> 4) ? nivel.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz) : p.getY();
        s.y = Math.max(Math.max(chao, p.getY() - 20), nivel.getSeaLevel()) + raio * PAIRA;
        s.casaX = p.getX();
        s.casaZ = p.getZ();
        s.raio = raio;
        s.semente = nivel.random.nextInt();
        s.nascimento = nivel.getGameTime();
        // o peito (com a boca) vira para quem o chamou
        s.ax = p.getX() - s.x;
        s.ay = 0;
        s.az = p.getZ() - s.z;
        s.normalizarEixo();
        dd.seres.add(s);
        dd.setDirty();
        algum = true;
        sincronizar(nivel);
        nivel.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.END_PORTAL_SPAWN, SoundSource.AMBIENT, 4.0F, 0.3F);
        Desejos.ok(p, "azathoth_invocado", (int) dist, Desejos.formatar(diametro));
    }

    private static void recontar(MinecraftServer server) {
        algum = false;
        for (ServerLevel l : server.getAllLevels()) if (!dados(l).seres.isEmpty()) algum = true;
    }

    // =====================================================================
    // Para os clientes
    // =====================================================================

    private static AzathothPayload pacote(ServerLevel nivel) {
        List<Ser> l = dados(nivel).seres;
        double[] d = new double[l.size() * AzathothPayload.CAMPOS];
        for (int i = 0; i < l.size(); i++) {
            Ser s = l.get(i);
            int k = i * AzathothPayload.CAMPOS;
            d[k] = s.x;
            d[k + 1] = s.y;
            d[k + 2] = s.z;
            d[k + 3] = s.raio;
            d[k + 4] = s.semente;
            d[k + 5] = s.nascimento;
            d[k + 6] = s.ax;
            d[k + 7] = s.ay;
            d[k + 8] = s.az;
            d[k + 9] = s.despertar;
            d[k + 10] = s.vx;
            d[k + 11] = s.vy;
            d[k + 12] = s.vz;
        }
        return new AzathothPayload(d);
    }

    static void sincronizar(ServerLevel nivel) {
        AzathothPayload pc = pacote(nivel);
        for (ServerPlayer p : nivel.players()) PacketDistributor.sendToPlayer(p, pc);
    }

    private static void enviar(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, pacote(p.serverLevel()));
    }

    // =====================================================================
    // A presença
    // =====================================================================

    @SubscribeEvent
    public static void aoTick(ServerTickEvent.Post event) {
        if (!algum) return;
        MinecraftServer server = event.getServer();
        int tick = server.getTickCount();
        AzathothControle.tickGolpes(server);
        for (ServerLevel nivel : server.getAllLevels()) {
            Dados dd = CACHE.get(nivel.dimension());
            if (dd == null || dd.seres.isEmpty()) continue;
            boolean rapido = false;
            for (Ser s : new ArrayList<>(dd.seres)) {
                viver(nivel, s, tick);
                if (AzathothControle.agitado(nivel, s)) rapido = true;
            }
            // parado: a cada segundo; andando ou acordando: a cada 2 tiques (o cliente suaviza)
            if (tick % 20 == 0 || (rapido && tick % 2 == 0)) sincronizar(nivel);
        }
    }

    private static void viver(ServerLevel nivel, Ser s, int tick) {
        long tempo = nivel.getGameTime();
        double r = s.raioAgora(tempo);
        if (r < 1) return;
        AzathothControle.viver(nivel, s, r, tempo);
        FormaAzathoth.Corpo c = s.corpo(tempo, r);
        devorarTerreno(nivel, s, c);
        devorarComTentaculos(nivel, s, c, r);
        if (tick % 2 == 0) presenca(nivel, s, c, r, tick % 20 == 0);
    }

    /** Quem ele nunca devora nem enlouquece. */
    static boolean poupado(Entity e) {
        if ((e.isRemoved() && !Fim.noMundo(e)) || e.isSpectator()) return true;
        if (Fim.intocavel(e)) return true; // o Onipotente e os corpos dele
        if (e instanceof com.onipotencia.entity.AzathothCoracao) return true; // o coração dele mesmo
        if (e instanceof com.onipotencia.entity.FilhoAzathoth) return true; // nem o filho dele
        if (e.getFirstPassenger() != null && Hiperespaco.onipotente(e.getFirstPassenger())) return true;
        return false;
    }

    /**
     * O que o corpo atravessa some: pontos ao acaso dentro do buraco negro, do corpo e das patas; cada ponto que cai na
     * terra come um bloquinho de 3x3x3 em volta (sem travar o servidor: no máximo ~1500 blocos por tique).
     */
    private static void devorarTerreno(ServerLevel nivel, Ser s, FormaAzathoth.Corpo c) {
        RandomSource rnd = nivel.random;
        double alcance = c.alcance();
        int min = nivel.getMinBuildHeight(), max = nivel.getMaxBuildHeight() - 1;
        if (s.y - alcance > max || s.y + alcance < min) return;
        int orcamento = 1500;
        for (int i = 0; i < 220 && orcamento > 0; i++) {
            Vec3 p = c.pontoDentro(rnd.nextDouble(), rnd.nextDouble(), rnd.nextDouble(), rnd.nextDouble()).add(s.x, s.y, s.z);
            BlockPos b = BlockPos.containing(p);
            if (b.getY() < min || b.getY() > max || !nivel.hasChunkAt(b) || nivel.getBlockState(b).isAir()) continue;
            for (BlockPos q : BlockPos.betweenClosed(b.offset(-1, -1, -1), b.offset(1, 1, 1))) {
                if (q.getY() < min || q.getY() > max || !nivel.hasChunkAt(q)) continue;
                devorarBloco(nivel, q);
                orcamento--;
            }
        }
    }

    /** As pontas dos tentáculos comem o que tocam (pendurados até o chão, eles abrem sulcos por onde ele passa). */
    private static void devorarComTentaculos(ServerLevel nivel, Ser s, FormaAzathoth.Corpo c, double r) {
        RandomSource rnd = nivel.random;
        double raioPonta = Math.max(3.0, r * 0.014);
        int min = nivel.getMinBuildHeight(), max = nivel.getMaxBuildHeight() - 1;
        for (int i = 0; i < FormaAzathoth.TENTACULOS; i++) {
            Vec3 p = c.tentaculo(i, 1.0).add(s.x, s.y, s.z);
            if (p.y + raioPonta < min || p.y - raioPonta > max) continue;
            if (!nivel.hasChunk(Mth.floor(p.x) >> 4, Mth.floor(p.z) >> 4)) continue;
            for (int k = 0; k < 24; k++) {
                double ox = (rnd.nextDouble() * 2 - 1) * raioPonta, oy = (rnd.nextDouble() * 2 - 1) * raioPonta,
                        oz = (rnd.nextDouble() * 2 - 1) * raioPonta;
                if (ox * ox + oy * oy + oz * oz > raioPonta * raioPonta) continue;
                BlockPos b = BlockPos.containing(p.x + ox, p.y + oy, p.z + oz);
                if (b.getY() < min || b.getY() > max || !nivel.hasChunkAt(b)) continue;
                devorarBloco(nivel, b);
            }
        }
    }

    static void devorarBloco(ServerLevel nivel, BlockPos pos) {
        BlockState b = nivel.getBlockState(pos);
        if (b.isAir()) return;
        if (b.getDestroySpeed(nivel, pos) < 0 && !b.is(Blocks.BEDROCK)) return; // portais do End, blocos de comando...
        nivel.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
        if (nivel.random.nextInt(30) == 0) {
            nivel.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 3, 0.4, 0.4, 0.4, 0.05);
        }
    }

    /**
     * O que está perto: o que o corpo, as patas, o buraco negro ou a ponta de um tentáculo tocam some; o buraco negro puxa
     * o que está perto dele (dá para fugir, se for rápido); quem está longe foge ou enlouquece.
     */
    private static void presenca(ServerLevel nivel, Ser s, FormaAzathoth.Corpo corpo, double r, boolean medoAgora) {
        List<Entity> todas = new ArrayList<>();
        for (Entity e : nivel.getAllEntities()) todas.add(e);
        Vec3 c = new Vec3(s.x, s.y, s.z);
        Vec3 buraco = corpo.cabeca.add(c);
        Vec3[] pontas = new Vec3[FormaAzathoth.TENTACULOS];
        for (int i = 0; i < pontas.length; i++) pontas[i] = corpo.tentaculo(i, 1.0).add(c);
        double raioPonta = Math.max(3.0, r * 0.014) * 1.6;
        double puxa = r * 0.55;
        DamageSource fonte = null;
        for (Entity e : todas) {
            if (poupado(e)) continue;
            Vec3 pe = e.getBoundingBox().getCenter();
            double d = pe.distanceTo(c);
            boolean tocou = d < corpo.alcance() && corpo.dentro(pe.x - c.x, pe.y - c.y, pe.z - c.z, 0.97);
            if (!tocou && d < r * 2.2) {
                for (Vec3 ponta : pontas) {
                    if (ponta.distanceToSqr(pe) < raioPonta * raioPonta) {
                        tocou = true;
                        break;
                    }
                }
            }
            if (tocou) {
                if (fonte == null) fonte = Aniquilacao.fonteSemAtacante(nivel, Aniquilacao.AZATHOTH);
                devorar(nivel, e, fonte);
                continue;
            }
            double db = pe.distanceTo(buraco);
            if (db < puxa && db > 1.0E-3) {
                // a gravidade do buraco negro: mais forte quanto mais perto
                double f = 1.0 - db / puxa;
                Vec3 para = buraco.subtract(pe).scale(1.0 / db);
                e.setDeltaMovement(e.getDeltaMovement().add(para.scale(0.02 + 0.09 * f * f)));
                e.hurtMarked = true;
            }
            if (medoAgora && d < r * 3.0) assustar(nivel, e, c, d, r);
        }
    }

    /** O que ele devora deixa de existir (o Fim: nem a imortalidade nem a Transcendência seguram). */
    static void devorar(ServerLevel nivel, Entity e, DamageSource fonte) {
        Vec3 p = e.position();
        if (e instanceof LivingEntity) {
            Fim.acabar(e, fonte);
        } else {
            Fim.sair(e);
        }
        nivel.sendParticles(ParticleTypes.SQUID_INK, p.x, p.y + 0.5, p.z, 12, 0.4, 0.4, 0.4, 0.05);
    }

    private static void assustar(ServerLevel nivel, Entity e, Vec3 c, double d, double r) {
        if (e instanceof Mob m) {
            m.setTarget(null);
            m.setAggressive(false);
            if (m instanceof PathfinderMob pm) {
                Vec3 longe = pm.position().subtract(c);
                longe = new Vec3(longe.x, 0, longe.z);
                longe = longe.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : longe.normalize();
                Vec3 alvo = pm.position().add(longe.scale(24));
                pm.getNavigation().moveTo(alvo.x, alvo.y, alvo.z, 1.6);
            }
            return;
        }
        if (!(e instanceof ServerPlayer p) || p.isCreative()) return;
        RandomSource rnd = nivel.random;
        if (d < r * 2.0) p.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 160, 0, true, false, false));
        if (d < r * 1.6 && rnd.nextInt(3) == 0) p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 70, 0, true, false, false));
        if (rnd.nextInt(4) == 0) p.playNotifySound(SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 0.7F, 0.5F + rnd.nextFloat() * 0.3F);
        if (rnd.nextInt(8) == 0) {
            p.displayClientMessage(Desejos.msg("azathoth_sussurro_" + rnd.nextInt(4)).withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC), true);
        }
    }
}
