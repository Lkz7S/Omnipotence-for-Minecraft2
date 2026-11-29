package com.onipotencia;

import com.onipotencia.entity.Corpo;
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

    private static final class Diluvio {
        final ResourceKey<Level> dim;
        final BlockPos centro;
        final int raio;
        final int base;
        final int topo;
        int nivel;
        boolean secando;
        final List<LongArrayList> camadas = new ArrayList<>();

        Diluvio(ResourceKey<Level> dim, BlockPos centro, int raio, int base, int topo) {
            this.dim = dim;
            this.centro = centro;
            this.raio = raio;
            this.base = base;
            this.topo = topo;
            this.nivel = base;
        }
    }

    private static final List<Diluvio> DILUVIOS = new ArrayList<>();

    public static void diluvio(ServerPlayer p, Desejos.Pedido d) {
        if (!d.ligar() || d.tem(" sec", " drena", " parar", " pare ", " acab", " stop", " dry", " drain", " termin", " fim ")) {
            secar(p);
            return;
        }
        boolean gigante = d.tem(" gigante", " giant", " enorme", " huge", " mundial", " global", " universal");
        int raio = gigante ? 96 : 48;
        int altura = (int) Math.max(4, Math.min(d.valor(24), gigante ? 64 : 96));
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
            if (nivel.getGameTime() % 6 != 0) continue;
            if (!dl.secando) {
                if (dl.nivel <= dl.topo) {
                    dl.camadas.add(encher(nivel, dl, dl.nivel));
                    dl.nivel++;
                }
            } else {
                if (dl.camadas.isEmpty()) {
                    DILUVIOS.remove(dl);
                    continue;
                }
                LongArrayList camada = dl.camadas.remove(dl.camadas.size() - 1);
                BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
                for (int i = 0; i < camada.size(); i++) {
                    m.set(camada.getLong(i));
                    if (nivel.getBlockState(m).is(Blocks.WATER)) nivel.setBlock(m, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                dl.nivel--;
            }
        }
    }

    private static LongArrayList encher(ServerLevel nivel, Diluvio dl, int y) {
        LongArrayList postos = new LongArrayList();
        if (y < nivel.getMinBuildHeight() || y >= nivel.getMaxBuildHeight()) return postos;
        BlockState agua = Blocks.WATER.defaultBlockState();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int r2 = dl.raio * dl.raio;
        for (int dx = -dl.raio; dx <= dl.raio; dx++) {
            for (int dz = -dl.raio; dz <= dl.raio; dz++) {
                if (dx * dx + dz * dz > r2) continue;
                m.set(dl.centro.getX() + dx, y, dl.centro.getZ() + dz);
                if (!nivel.hasChunkAt(m)) continue;
                BlockState s = nivel.getBlockState(m);
                if (s.isAir() || (s.canBeReplaced() && s.getFluidState().isEmpty())) {
                    nivel.setBlock(m, agua, Block.UPDATE_CLIENTS);
                    postos.add(m.asLong());
                }
            }
        }
        return postos;
    }

    // =====================================================================
    // Tsunami
    // =====================================================================

    private static final class Onda {
        final ResourceKey<Level> dim;
        final UUID dono;
        final double ox, oz, dx, dz;
        final int largura, altura, distancia;
        int passo;
        final LongArrayList agua = new LongArrayList();

        Onda(ResourceKey<Level> dim, UUID dono, double ox, double oz, double dx, double dz, int largura, int altura, int distancia) {
            this.dim = dim;
            this.dono = dono;
            this.ox = ox;
            this.oz = oz;
            this.dx = dx;
            this.dz = dz;
            this.largura = largura;
            this.altura = altura;
            this.distancia = distancia;
        }
    }

    private static final List<Onda> ONDAS = new ArrayList<>();

    public static void tsunami(ServerPlayer p, Desejos.Pedido d) {
        if (!d.ligar()) {
            int n = 0;
            MinecraftServer server = p.getServer();
            for (Onda o : new ArrayList<>(ONDAS)) {
                if (!o.dono.equals(p.getUUID()) || server == null) continue;
                ServerLevel nivel = server.getLevel(o.dim);
                if (nivel != null) limparOnda(nivel, o);
                ONDAS.remove(o);
                n++;
            }
            if (n == 0) Desejos.erro(p, "tsunami_nenhum");
            else Desejos.ok(p, "tsunami_parou");
            return;
        }
        boolean gigante = d.tem(" gigante", " giant", " enorme", " huge", " colossal", " mega");
        Vec3 olhar = p.getViewVector(1.0F);
        Vec3 dir = new Vec3(olhar.x, 0, olhar.z);
        if (dir.lengthSqr() < 1.0E-4) dir = new Vec3(0, 0, 1);
        dir = dir.normalize();
        int distancia = (int) Math.max(32, Math.min(d.valor(150), 500));
        ONDAS.add(new Onda(p.level().dimension(), p.getUUID(), p.getX() + dir.x * 6, p.getZ() + dir.z * 6, dir.x, dir.z,
                gigante ? 96 : 48, gigante ? 28 : 14, distancia));
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.WEATHER, 1.5F, 0.5F);
        Desejos.ok(p, "tsunami_comecou", distancia);
    }

    private static void limparOnda(ServerLevel nivel, Onda o) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int i = 0; i < o.agua.size(); i++) {
            m.set(o.agua.getLong(i));
            if (nivel.getBlockState(m).is(Blocks.WATER)) nivel.setBlock(m, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        o.agua.clear();
    }

    /** Folhas, plantas, vidro, tochas, lã...: a onda leva embora. Terra, pedra e areia ficam. */
    private static boolean fragil(ServerLevel nivel, BlockPos pos, BlockState s) {
        float dureza = s.getDestroySpeed(nivel, pos);
        if (dureza < 0 || dureza > 0.9F) return false;
        return !s.is(BlockTags.DIRT) && !s.is(BlockTags.SAND) && !s.is(Blocks.GRAVEL) && !s.is(Blocks.CLAY)
                && !s.is(Blocks.SOUL_SAND) && !s.is(Blocks.NETHERRACK);
    }

    private static void tickOndas(MinecraftServer server) {
        for (Onda o : new ArrayList<>(ONDAS)) {
            ServerLevel nivel = server.getLevel(o.dim);
            if (nivel == null) {
                ONDAS.remove(o);
                continue;
            }
            limparOnda(nivel, o);
            o.passo++;
            if (o.passo > o.distancia) {
                ONDAS.remove(o);
                continue;
            }
            double cx = o.ox + o.dx * o.passo;
            double cz = o.oz + o.dz * o.passo;
            double px = -o.dz, pz = o.dx;
            int meio = o.largura / 2;
            BlockState agua = Blocks.WATER.defaultBlockState();
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            double topoMedio = 0;
            int colunas = 0;
            for (int w = -meio; w <= meio; w++) {
                double frac = Math.abs(w) / (double) meio;
                int h = (int) Math.round(o.altura * (1.0 - Math.pow(frac, 4)));
                if (h <= 0) continue;
                for (int fileira = 0; fileira < 3; fileira++) {
                    int hf = fileira == 0 ? h : (fileira == 1 ? (int) (h * 0.75) : (int) (h * 0.4));
                    int x = (int) Math.floor(cx + px * w - o.dx * fileira);
                    int z = (int) Math.floor(cz + pz * w - o.dz * fileira);
                    m.set(x, 0, z);
                    if (!nivel.hasChunkAt(m)) continue;
                    int chao = nivel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                    if (fileira == 0) {
                        topoMedio += chao + hf;
                        colunas++;
                    }
                    for (int y = chao; y < chao + hf && y < nivel.getMaxBuildHeight(); y++) {
                        m.set(x, y, z);
                        BlockState s = nivel.getBlockState(m);
                        boolean livre = s.isAir() || (s.canBeReplaced() && s.getFluidState().isEmpty());
                        if (livre || fragil(nivel, m, s)) {
                            nivel.setBlock(m, agua, Block.UPDATE_CLIENTS);
                            o.agua.add(m.asLong());
                        }
                    }
                }
            }
            if (colunas == 0) continue;
            double topo = topoMedio / colunas;
            // empurra tudo o que a onda pega
            AABB faixa = new AABB(cx - meio - 2, topo - o.altura - 4, cz - meio - 2, cx + meio + 2, topo + 2, cz + meio + 2);
            for (Entity e : nivel.getEntities((Entity) null, faixa, x -> !x.isSpectator())) {
                if (e.getUUID().equals(o.dono)) continue;
                double rel = (e.getX() - cx) * o.dx + (e.getZ() - cz) * o.dz;
                double lado = (e.getX() - cx) * px + (e.getZ() - cz) * pz;
                if (rel < -3 || rel > 2 || Math.abs(lado) > meio) continue;
                e.setDeltaMovement(e.getDeltaMovement().add(o.dx * 1.1, 0.35, o.dz * 1.1));
                e.hurtMarked = true;
                if (e instanceof LivingEntity vivo && o.passo % 10 == 0) vivo.hurt(nivel.damageSources().drown(), 3.0F);
            }
            RandomSource r = nivel.getRandom();
            for (int i = 0; i < 12; i++) {
                double w = (r.nextDouble() * 2 - 1) * meio;
                nivel.sendParticles(ParticleTypes.SPLASH, cx + px * w, topo + 0.5, cz + pz * w, 6, 0.5, 0.3, 0.5, 0.2);
                nivel.sendParticles(ParticleTypes.CLOUD, cx + px * w, topo + 0.5, cz + pz * w, 1, 0.3, 0.2, 0.3, 0.02);
            }
            if (o.passo % 8 == 0) {
                nivel.playSound(null, cx, topo, cz, SoundEvents.GENERIC_SPLASH, SoundSource.WEATHER, 3.0F, 0.5F);
            }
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
        if (!ONDAS.isEmpty()) tickOndas(server);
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
        MinecraftServer server = event.getServer();
        for (Onda o : ONDAS) {
            ServerLevel nivel = server.getLevel(o.dim);
            if (nivel != null) limparOnda(nivel, o);
        }
        ONDAS.clear();
        DILUVIOS.clear();
        TEMPESTADES.clear();
        AURAS.clear();
    }
}
