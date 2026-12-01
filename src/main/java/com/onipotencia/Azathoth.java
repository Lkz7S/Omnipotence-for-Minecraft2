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
 * Não é uma criatura comum: é uma presença do mundo (sem caixa de colisão; nada o acerta, nem /kill).
 * O desenho é todo calculado no cliente (client/AzathothCliente). Aqui, no servidor, o que a presença faz:
 * - Loucura e medo: as criaturas fogem dele e esquecem quem atacavam; os jogadores perto ficam tontos,
 *   a vista escurece em ondas e ouvem coisas.
 * - Sem perceber, ele devora: o terreno dentro da massa vai sumindo (de cima para baixo, como se afundasse nele),
 *   as pontas dos tentáculos comem o que tocam, e o que entra nele deixa de existir.
 * - O Onipotente nunca é devorado nem enlouquece (nem os corpos/clones dele).
 * - O que ele devora deixa de existir de verdade (o Fim: atravessa a imortalidade e a Transcendência).
 * - O Onipotente pode controlá-lo, devorar ao acaso e acordá-lo (AzathothControle).
 */
public final class Azathoth {
    private Azathoth() {}

    public static final double DIAMETRO_PADRAO = 1000;

    public static final class Ser {
        public double x, y, z;
        public float raio;
        public int semente;
        public long nascimento;
        /** Para onde a boca aponta (forma B): para quem o invocou, no momento em que foi invocado. */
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
            return t;
        }

        static Ser ler(CompoundTag t) {
            Ser s = new Ser();
            s.x = t.getDouble("x");
            s.y = t.getDouble("y");
            s.z = t.getDouble("z");
            s.raio = Math.max(10.0F, t.getFloat("raio"));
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

        /** As formas de agora {A, B, C, D, E}. */
        double[] pesos(long tempo) {
            return FormaAzathoth.pesos((tempo - nascimento) / 20.0, semente);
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
        float raio = (float) (diametro / 2.0);

        // um só por mundo: invocar de novo troca o antigo
        AzathothControle.aoSumir(nivel);
        dd.seres.clear();
        Vec3 olhar = p.getViewVector(1.0F);
        Vec3 dir = new Vec3(olhar.x, 0, olhar.z);
        dir = dir.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : dir.normalize();
        // perto: a frente dele fica a ~150 blocos, raspando no chão (dá para ver ele comendo o terreno na sua frente)
        double dist = raio * 0.95 + 150;
        Ser s = new Ser();
        s.x = p.getX() + dir.x * dist;
        s.z = p.getZ() + dir.z * dist;
        int bx = Mth.floor(s.x), bz = Mth.floor(s.z);
        double chao = nivel.hasChunk(bx >> 4, bz >> 4) ? nivel.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz) : p.getY();
        s.y = Math.max(Math.max(chao, p.getY() - 20), nivel.getSeaLevel()) + raio * 0.5;
        s.casaX = p.getX();
        s.casaZ = p.getZ();
        s.raio = raio;
        s.semente = nivel.random.nextInt();
        s.nascimento = nivel.getGameTime();
        // a boca (quando ele virar a boca) aponta para quem o chamou
        s.ax = p.getX() - s.x;
        s.ay = p.getEyeY() - s.y;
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
        devorarTerreno(nivel, s, r);
        devorarComTentaculos(nivel, s, r, tempo);
        if (tick % 2 == 0) presenca(nivel, s, r, tempo, tick % 20 == 0);
    }

    /** Quem ele nunca devora nem enlouquece. */
    static boolean poupado(Entity e) {
        if (e.isRemoved() || e.isSpectator()) return true;
        if (Fim.intocavel(e)) return true; // o Onipotente e os corpos dele
        if (e instanceof com.onipotencia.entity.AzathothCoracao) return true; // o coração dele mesmo
        if (e.getFirstPassenger() != null && Hiperespaco.onipotente(e.getFirstPassenger())) return true;
        return false;
    }

    /** Um ponto está dentro da forma de agora dele? (folga: 1 = a superfície) */
    static boolean dentro(Ser s, double r, double[] pesos, double t, double x, double y, double z, double folga) {
        double dx = x - s.x, dy = y - s.y, dz = z - s.z;
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (d < r * 0.6) return true;
        if (d > r * 1.75 * folga) return false;
        double f = FormaAzathoth.forma(dx / d, dy / d, dz / d, t, s.semente, s.ax, s.ay, s.az, pesos);
        return d <= r * f * folga;
    }

    /** O terreno dentro da massa vai sumindo, de cima para baixo (como se afundasse nele). A massa tem a forma de agora. */
    private static void devorarTerreno(ServerLevel nivel, Ser s, double r) {
        RandomSource rnd = nivel.random;
        double alcance = r * 1.75;
        int min = nivel.getMinBuildHeight(), max = nivel.getMaxBuildHeight() - 1;
        if (s.y - alcance > max || s.y + alcance < min) return;
        long tempo = nivel.getGameTime();
        double[] pesos = s.pesos(tempo);
        double t = tempo / 20.0;
        for (int i = 0; i < 260; i++) {
            double ang = rnd.nextDouble() * Math.PI * 2, rr = alcance * Math.sqrt(rnd.nextDouble());
            int x = Mth.floor(s.x + Math.cos(ang) * rr), z = Mth.floor(s.z + Math.sin(ang) * rr);
            if (!nivel.hasChunk(x >> 4, z >> 4)) continue;
            int y = Math.min(max, nivel.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1);
            for (int k = 0; k < 3 && y - k >= min; k++) {
                if (!dentro(s, r, pesos, t, x + 0.5, y - k + 0.5, z + 0.5, 1.02)) break;
                devorarBloco(nivel, new BlockPos(x, y - k, z));
            }
        }
    }

    /** As pontas dos tentáculos comem o que tocam. */
    private static void devorarComTentaculos(ServerLevel nivel, Ser s, double r, long tempo) {
        RandomSource rnd = nivel.random;
        double t = tempo / 20.0;
        double[] pesos = s.pesos(tempo);
        double raioPonta = Math.max(3.0, r * 0.014);
        int min = nivel.getMinBuildHeight(), max = nivel.getMaxBuildHeight() - 1;
        for (int i = 0; i < FormaAzathoth.TENTACULOS; i++) {
            Vec3 p = FormaAzathoth.tentaculo(i, 1.0, t, s.semente, r, s.ax, s.ay, s.az, pesos).add(s.x, s.y, s.z);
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

    /** O que está perto: o que entra nele some, o que está na beira é puxado devagar, e quem está longe foge ou enlouquece. */
    private static void presenca(ServerLevel nivel, Ser s, double r, long tempo, boolean medoAgora) {
        List<Entity> todas = new ArrayList<>();
        for (Entity e : nivel.getAllEntities()) todas.add(e);
        Vec3 c = new Vec3(s.x, s.y, s.z);
        double t = tempo / 20.0;
        double[] pesos = s.pesos(tempo);
        Vec3[] pontas = new Vec3[FormaAzathoth.TENTACULOS];
        for (int i = 0; i < pontas.length; i++) pontas[i] = FormaAzathoth.tentaculo(i, 1.0, t, s.semente, r, s.ax, s.ay, s.az, pesos).add(c);
        double raioPonta = Math.max(3.0, r * 0.014) * 1.6;
        DamageSource fonte = null;
        for (Entity e : todas) {
            if (poupado(e)) continue;
            Vec3 pe = e.getBoundingBox().getCenter();
            double d = pe.distanceTo(c);
            boolean tocou = d < r * 1.75 && dentro(s, r, pesos, t, pe.x, pe.y, pe.z, 0.97);
            if (!tocou && d < r * 2.6) {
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
            if (d < r * 1.35) {
                // a beira: puxado devagar (dá para fugir)
                Vec3 para = c.subtract(pe).normalize();
                e.setDeltaMovement(e.getDeltaMovement().add(para.scale(0.035)));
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
