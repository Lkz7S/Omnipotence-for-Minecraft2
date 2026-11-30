package com.onipotencia;

import com.onipotencia.entity.Corpo;
import com.onipotencia.entity.Tsunami;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Catástrofes: dilúvio (a água sobe), tsunami (uma onda gigante anda pelo mundo),
 * tempestade de raios que segue o cursor e uma aura de raios que sai do seu corpo.
 */
public final class Catastrofes {

    private Catastrofes() {}

    // =====================================================================
    // Dilúvio
    // =====================================================================

    /** Colunas por tick (o dilúvio de 500 blocos sobe mais devagar, mas não trava o jogo). */
    private static final int ORCAMENTO_DILUVIO = 16384;
    public static final int RAIO_MAXIMO_DILUVIO = 512;

    private static final class Diluvio {
        final ResourceKey<Level> dim;
        final BlockPos centro;
        final int raio;
        final int base;
        final int topo;
        final int lado;
        int nivel;
        boolean secando;
        int cursor;
        int espera;
        BitSet atual;
        /** Uma camada por altura: quais colunas viraram água (para secar só o que o dilúvio pôs). */
        final List<BitSet> camadas = new ArrayList<>();

        Diluvio(ResourceKey<Level> dim, BlockPos centro, int raio, int base, int topo) {
            this.dim = dim;
            this.centro = centro;
            this.raio = raio;
            this.base = base;
            this.topo = topo;
            this.nivel = base;
            this.lado = 2 * raio + 1;
        }
    }

    private static final List<Diluvio> DILUVIOS = new ArrayList<>();

    /**
     * "crie um dilúvio" · "dilúvio 200" (raio/área de 200 blocos) · "dilúvio raio 300 altura 40" · "dilúvio gigante" · "secar".
     */
    public static void diluvio(ServerPlayer p, Desejos.Pedido d) {
        if (!d.ligar() || d.tem(" sec", " drena", " parar", " pare ", " acab", " stop", " dry", " drain", " termin", " fim ")) {
            secar(p);
            return;
        }
        boolean gigante = d.tem(" gigante", " giant", " enorme", " huge", " mundial", " global", " universal");
        Double pedidoRaio = Numeros.depois(d.texto(), "raio", "area", "tamanho", "largura", "radius", "size", "width",
                "radio", "tamano", "ancho", "diametro");
        Double pedidoAltura = Numeros.depois(d.texto(), "altura", "alto", "nivel", "height", "high", "profundidade",
                "depth", "profundidad", "sobe", "subir");
        // número solto (sem dizer o quê) = a área
        if (pedidoRaio == null && !d.valores().isEmpty()) {
            for (Double v : d.valores()) {
                if (pedidoAltura == null || !v.equals(pedidoAltura)) {
                    pedidoRaio = v;
                    break;
                }
            }
        }
        int raio = (int) Math.max(4, Math.min(pedidoRaio != null ? pedidoRaio : (gigante ? 128 : 48), RAIO_MAXIMO_DILUVIO));
        int altura = (int) Math.max(2, Math.min(pedidoAltura != null ? pedidoAltura : (gigante ? 48 : 24), 128));
        BlockPos centro = p.blockPosition();
        ServerLevel nivel = p.serverLevel();
        DILUVIOS.add(new Diluvio(nivel.dimension(), centro, raio, centro.getY() - 6, centro.getY() + altura));
        nivel.setWeatherParameters(0, 12000, true, true);
        nivel.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 2.0F, 0.6F);
        Desejos.ok(p, "diluvio_comecou", raio, altura);
    }

    private static void secar(ServerPlayer p) {
        int n = 0;
        for (Diluvio dl : DILUVIOS) {
            if (dl.dim == p.level().dimension() && !dl.secando) {
                dl.secando = true;
                if (dl.atual != null) {
                    dl.camadas.add(dl.atual);
                    dl.atual = null;
                    dl.nivel++;
                }
                dl.cursor = 0;
                n++;
            }
        }
        if (n == 0) Desejos.erro(p, "diluvio_nenhum");
        else Desejos.ok(p, "diluvio_secando");
    }

    private static void tickDiluvios(MinecraftServer server) {
        for (Diluvio dl : new ArrayList<>(DILUVIOS)) {
            ServerLevel nivel = server.getLevel(dl.dim);
            if (nivel == null) {
                DILUVIOS.remove(dl);
                continue;
            }
            if (dl.espera > 0) {
                dl.espera--;
                continue;
            }
            if (!dl.secando) {
                if (dl.nivel > dl.topo) continue;
                if (dl.atual == null) dl.atual = new BitSet();
                if (encher(nivel, dl)) {
                    dl.camadas.add(dl.atual);
                    dl.atual = null;
                    dl.nivel++;
                    dl.cursor = 0;
                    dl.espera = 3; // dá para ver a água subindo
                }
            } else {
                if (dl.camadas.isEmpty()) {
                    DILUVIOS.remove(dl);
                    continue;
                }
                if (esvaziar(nivel, dl, dl.camadas.get(dl.camadas.size() - 1), dl.nivel - 1)) {
                    dl.camadas.remove(dl.camadas.size() - 1);
                    dl.nivel--;
                    dl.cursor = 0;
                    dl.espera = 2;
                }
            }
        }
    }

    /** Enche a camada atual aos poucos. true = terminou a camada. */
    private static boolean encher(ServerLevel nivel, Diluvio dl) {
        int y = dl.nivel;
        if (y < nivel.getMinBuildHeight() || y >= nivel.getMaxBuildHeight()) return true;
        BlockState agua = Blocks.WATER.defaultBlockState();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        long r2 = (long) dl.raio * dl.raio;
        int total = dl.lado * dl.lado;
        int orcamento = ORCAMENTO_DILUVIO;
        while (dl.cursor < total && orcamento-- > 0) {
            int i = dl.cursor++;
            int dx = i / dl.lado - dl.raio, dz = i % dl.lado - dl.raio;
            if ((long) dx * dx + (long) dz * dz > r2) continue;
            m.set(dl.centro.getX() + dx, y, dl.centro.getZ() + dz);
            if (!nivel.hasChunkAt(m)) continue;
            BlockState s = nivel.getBlockState(m);
            if (s.isAir() || (s.canBeReplaced() && s.getFluidState().isEmpty())) {
                nivel.setBlock(m, agua, Block.UPDATE_CLIENTS);
                dl.atual.set(i);
            }
        }
        return dl.cursor >= total;
    }

    /** Tira a água que o dilúvio pôs numa camada, aos poucos. true = terminou. */
    private static boolean esvaziar(ServerLevel nivel, Diluvio dl, BitSet camada, int y) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int orcamento = ORCAMENTO_DILUVIO;
        int i = camada.nextSetBit(dl.cursor);
        while (i >= 0 && orcamento-- > 0) {
            int dx = i / dl.lado - dl.raio, dz = i % dl.lado - dl.raio;
            m.set(dl.centro.getX() + dx, y, dl.centro.getZ() + dz);
            if (nivel.hasChunkAt(m) && nivel.getBlockState(m).is(Blocks.WATER)) {
                nivel.setBlock(m, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            dl.cursor = i + 1;
            i = camada.nextSetBit(dl.cursor);
        }
        return i < 0;
    }

    // =====================================================================
    // Tsunami (uma onda 3D de verdade: entity/Tsunami + client/TsunamiRenderer)
    // =====================================================================

    /** "crie um tsunami" · "tsunami gigante" · "tsunami 300" (distância) · "tsunami altura 40 largura 200" · "parar o tsunami". */
    public static void tsunami(ServerPlayer p, Desejos.Pedido d) {
        ServerLevel nivel = p.serverLevel();
        if (!d.ligar() || d.tem(" parar", " pare ", " stop", " acab", " termin", " sumir", " some ")) {
            int n = 0;
            for (Tsunami t : nivel.getEntities(ModEntities.TSUNAMI.get(), e -> true)) {
                if (t.dono() == null || t.dono().equals(p.getUUID())) {
                    t.discard();
                    n++;
                }
            }
            if (n == 0) Desejos.erro(p, "tsunami_nenhum");
            else Desejos.ok(p, "tsunami_parou");
            return;
        }
        boolean gigante = d.tem(" gigante", " giant", " enorme", " huge", " colossal", " mega");
        Double altura = Numeros.depois(d.texto(), "altura", "alto", "height", "tall", "alta");
        Double largura = Numeros.depois(d.texto(), "largura", "largo", "width", "wide", "ancho", "tamanho", "size", "tamano");
        Double distancia = Numeros.depois(d.texto(), "distancia", "distance", "longe", "far", "lejos", "blocos", "blocks", "bloques");
        if (distancia == null) {
            for (Double v : d.valores()) {
                if ((altura == null || !v.equals(altura)) && (largura == null || !v.equals(largura))) {
                    distancia = v;
                    break;
                }
            }
        }
        Vec3 olhar = p.getViewVector(1.0F);
        Vec3 dir = new Vec3(olhar.x, 0, olhar.z);
        if (dir.lengthSqr() < 1.0E-4) dir = new Vec3(0, 0, 1);
        dir = dir.normalize();
        double h = altura != null ? altura : (gigante ? 80 : 40);
        double w = largura != null ? largura : (gigante ? 360 : 180);
        double dist = Math.max(32, Math.min(distancia != null ? distancia : 250, 2000));
        Tsunami onda = ModEntities.TSUNAMI.get().create(nivel);
        if (onda == null) return;
        onda.configurar(w, h, dist, dir, p.getUUID());
        onda.moveTo(p.getX() + dir.x * (h * 0.5 + 8), p.getY() - 1, p.getZ() + dir.z * (h * 0.5 + 8), 0, 0);
        nivel.addFreshEntity(onda);
        nivel.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.WEATHER, 1.5F, 0.5F);
        Desejos.ok(p, "tsunami_comecou", (int) dist);
    }

    /** A água que a onda deixou recua depois de 30 segundos. */
    private static final class Recuo {
        final ResourceKey<Level> dim;
        final LongArrayList posicoes;
        int espera = 600;
        int indice = 0;

        Recuo(ResourceKey<Level> dim, LongArrayList posicoes) {
            this.dim = dim;
            this.posicoes = posicoes;
        }
    }

    private static final List<Recuo> RECUOS = new ArrayList<>();

    public static void recuar(ServerLevel nivel, LongArrayList posicoes) {
        if (posicoes.isEmpty()) return;
        RECUOS.add(new Recuo(nivel.dimension(), new LongArrayList(posicoes)));
    }

    private static void tickRecuos(MinecraftServer server) {
        for (Recuo r : new ArrayList<>(RECUOS)) {
            if (r.espera-- > 0) continue;
            ServerLevel nivel = server.getLevel(r.dim);
            if (nivel == null) {
                RECUOS.remove(r);
                continue;
            }
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int n = 0; n < 200 && r.indice < r.posicoes.size(); n++, r.indice++) {
                m.set(r.posicoes.getLong(r.indice));
                if (nivel.hasChunkAt(m) && nivel.getBlockState(m).is(Blocks.WATER)) {
                    nivel.setBlock(m, Blocks.AIR.defaultBlockState(), 3);
                }
            }
            if (r.indice >= r.posicoes.size()) RECUOS.remove(r);
        }
    }

    // =====================================================================
    // Tempestade de raios que segue o cursor
    // =====================================================================

    private static final Map<UUID, Integer> TEMPESTADES = new HashMap<>();

    public static void tempestade(ServerPlayer p, Desejos.Pedido d) {
        if (!d.ligar()) {
            pararRaios(p);
            return;
        }
        int porTick = 1;
        if (d.tem(" muit", " intens", " forte", " many", " lots", " much", " furios", " insan", " infinit", " monte")) porTick = 3;
        if (!d.valores().isEmpty()) {
            double v = d.valor(1);
            porTick = (int) Math.max(1, Math.min(10, v <= 10 ? v : Math.ceil(v / 20.0)));
        }
        TEMPESTADES.put(p.getUUID(), porTick);
        p.serverLevel().setWeatherParameters(0, 6000, true, true);
        Desejos.ok(p, "tempestade_raios", porTick * 20);
    }

    public static void pararRaios(ServerPlayer p) {
        boolean tinha = TEMPESTADES.remove(p.getUUID()) != null;
        tinha |= AURAS.remove(p.getUUID()) != null;
        if (tinha) Desejos.ok(p, "raios_pararam");
        else Desejos.erro(p, "raios_nenhum");
    }

    private static void raio(ServerLevel nivel, Vec3 ponto, ServerPlayer causa, boolean soVisual) {
        LightningBolt raio = EntityType.LIGHTNING_BOLT.create(nivel);
        if (raio == null) return;
        raio.moveTo(ponto);
        raio.setVisualOnly(soVisual);
        if (causa != null) raio.setCause(causa);
        nivel.addFreshEntity(raio);
    }

    private static void tickTempestades(MinecraftServer server) {
        if (TEMPESTADES.isEmpty()) return;
        for (Map.Entry<UUID, Integer> e : new ArrayList<>(TEMPESTADES.entrySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p == null || !ModAttachments.get(p).onipotente()) {
                TEMPESTADES.remove(e.getKey());
                continue;
            }
            ServerLevel nivel = p.serverLevel();
            HitResult hit = p.pick(256.0, 0.0F, false);
            Vec3 alvo = hit.getType() == HitResult.Type.MISS ? p.getEyePosition().add(p.getViewVector(1.0F).scale(64.0)) : hit.getLocation();
            RandomSource r = nivel.getRandom();
            for (int i = 0; i < e.getValue(); i++) {
                int x = (int) Math.floor(alvo.x + r.nextGaussian() * 5.0);
                int z = (int) Math.floor(alvo.z + r.nextGaussian() * 5.0);
                BlockPos b = new BlockPos(x, (int) alvo.y, z);
                if (!nivel.hasChunkAt(b)) continue;
                int y = nivel.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                raio(nivel, new Vec3(x + 0.5, y, z + 0.5), p, false);
            }
            if (nivel.getGameTime() % 200 == 0) nivel.setWeatherParameters(0, 6000, true, true);
        }
    }

    // =====================================================================
    // Aura de raios: raios saem do seu corpo e acertam quem está por perto
    // =====================================================================

    private record Aura(double dano, boolean todos) {}

    private static final Map<UUID, Aura> AURAS = new HashMap<>();

    public static void aura(ServerPlayer p, Desejos.Pedido d) {
        if (!d.ligar()) {
            pararRaios(p);
            return;
        }
        boolean todos = d.tem(" todos", " tudo", " qualquer", " everyone", " everything", " todo ", " jogadores", " players",
                " jugadores", " player");
        double dano = Math.max(1.0, d.valor(8.0));
        AURAS.put(p.getUUID(), new Aura(dano, todos));
        Desejos.ok(p, todos ? "aura_todos" : "aura_ligada", Desejos.formatar(dano));
    }

    private static boolean alvoDaAura(ServerPlayer p, LivingEntity e, boolean todos) {
        if (e == p || !e.isAlive() || e.isSpectator() || e instanceof ArmorStand) return false;
        if (e instanceof Corpo c && p.getUUID().equals(c.getDono())) return false;
        if (Controle.controlado(e)) return false;
        if (e instanceof TamableAnimal t && t.isOwnedBy(p)) return false;
        if (e instanceof Player outro && (ModAttachments.get(outro).onipotente() || outro.isCreative())) return false;
        if (e instanceof Enemy) return true;
        if (e instanceof Mob m && m.getTarget() == p) return true;
        if (e == p.getLastHurtByMob()) return true;
        return todos;
    }

    private static void tickAuras(MinecraftServer server) {
        if (AURAS.isEmpty()) return;
        for (Map.Entry<UUID, Aura> e : new ArrayList<>(AURAS.entrySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p == null || !ModAttachments.get(p).onipotente()) {
                AURAS.remove(e.getKey());
                continue;
            }
            if ((p.tickCount + p.getId()) % 8 != 0) continue;
            ServerLevel nivel = p.serverLevel();
            Aura aura = e.getValue();
            List<LivingEntity> alvos = nivel.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(16.0),
                    x -> alvoDaAura(p, x, aura.todos()) && p.hasLineOfSight(x));
            alvos.sort(Comparator.comparingDouble(x -> x.distanceToSqr(p)));
            int n = 0;
            for (LivingEntity alvo : alvos) {
                if (n++ >= 4) break;
                arco(nivel, p, alvo);
                alvo.hurt(nivel.damageSources().lightningBolt(), (float) Math.min(aura.dano(), Float.MAX_VALUE));
                if (nivel.getRandom().nextInt(3) == 0) raio(nivel, alvo.position(), null, true);
            }
            if (n > 0) {
                nivel.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.6F, 1.6F);
            }
        }
    }

    /** Um arco elétrico em zigue-zague do peito do jogador até o alvo. */
    private static void arco(ServerLevel nivel, ServerPlayer p, LivingEntity alvo) {
        Vec3 de = p.position().add(0, p.getBbHeight() * 0.6, 0);
        Vec3 para = alvo.position().add(0, alvo.getBbHeight() * 0.5, 0);
        Vec3 falta = para.subtract(de);
        int passos = (int) Math.max(4, falta.length() * 3);
        RandomSource r = nivel.getRandom();
        for (int i = 0; i <= passos; i++) {
            Vec3 ponto = de.add(falta.scale(i / (double) passos));
            double j = (i == 0 || i == passos) ? 0 : 0.25;
            nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK, ponto.x + (r.nextDouble() - 0.5) * j,
                    ponto.y + (r.nextDouble() - 0.5) * j, ponto.z + (r.nextDouble() - 0.5) * j, 1, 0, 0, 0, 0);
        }
    }

    // =====================================================================
    // Eventos
    // =====================================================================

    @SubscribeEvent
    public static void aoTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (!DILUVIOS.isEmpty()) tickDiluvios(server);
        if (!RECUOS.isEmpty()) tickRecuos(server);
        tickTempestades(server);
        tickAuras(server);
    }

    @SubscribeEvent
    public static void aoSair(PlayerEvent.PlayerLoggedOutEvent event) {
        TEMPESTADES.remove(event.getEntity().getUUID());
        AURAS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void aoDesligar(ServerStoppingEvent event) {
        DILUVIOS.clear();
        RECUOS.clear();
        TEMPESTADES.clear();
        AURAS.clear();
    }
}
