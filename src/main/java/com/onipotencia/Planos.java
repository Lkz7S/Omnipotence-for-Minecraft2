package com.onipotencia;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * As dimensões de baixo:
 *
 * 0ª  um ponto. Quem está lá não está em lugar nenhum: x, y e z ficam travados, não há movimento, nem mundo, nem colisão.
 * 1ª  uma linha (o eixo x, em z = 0). Só dá para ir para frente e para trás; ninguém passa por ninguém.
 * 2ª  um plano (x e z). Não há cima nem baixo: ninguém cai, sobe ou pula.
 *
 * Na 1ª e na 2ª, cada "célula" do plano tem a altura de uma criatura (dois blocos iguais, um sobre o outro):
 * quebrar ou pôr um bloco muda a célula inteira. O chão é visível (na linha, uma faixa de quartzo com uma luz a cada 16
 * blocos; no plano, grama, areia debaixo dos lagos e pedra debaixo das rochas) e não quebra; o teto e as paredes do tubo
 * da linha são bordas invisíveis.
 */
public final class Planos {
    private Planos() {}

    public static final int P = Mundos.PLANO;

    // =====================================================================
    // Geração (chamada pelo GeradorDimensional, em várias threads: só funções puras aqui)
    // =====================================================================

    private static long misturar(long k) {
        k ^= k >>> 33;
        k *= 0xff51afd7ed558ccdL;
        k ^= k >>> 33;
        k *= 0xc4ceb9fe1a85ec53L;
        k ^= k >>> 33;
        return k;
    }

    private static double h(long s, int x, int z) {
        long k = misturar(s ^ (x * 0x9E3779B97F4A7C15L) ^ (z * 0xC2B2AE3D27D4EB4FL));
        return (k >>> 11) * 0x1.0p-53;
    }

    private static double valor(long s, double x, double z) {
        int x0 = Mth.floor(x), z0 = Mth.floor(z);
        double fx = x - x0, fz = z - z0;
        double sx = fx * fx * (3 - 2 * fx), sz = fz * fz * (3 - 2 * fz);
        double a = h(s, x0, z0), b = h(s, x0 + 1, z0), c = h(s, x0, z0 + 1), d = h(s, x0 + 1, z0 + 1);
        return Mth.lerp(sz, Mth.lerp(sx, a, b), Mth.lerp(sx, c, d));
    }

    private static double fractal(long s, double x, double z) {
        return valor(s, x, z) * 0.6 + valor(s + 101, x * 2.7, z * 2.7) * 0.3 + valor(s + 202, x * 7.1, z * 7.1) * 0.1;
    }

    private static BlockState minerio(long s, int x, int z) {
        double r = h(s + 5, x, z);
        if (r < 0.014) return Blocks.COAL_ORE.defaultBlockState();
        if (r < 0.022) return Blocks.IRON_ORE.defaultBlockState();
        if (r < 0.027) return Blocks.COPPER_ORE.defaultBlockState();
        if (r < 0.029) return Blocks.GOLD_ORE.defaultBlockState();
        if (r < 0.031) return Blocks.REDSTONE_ORE.defaultBlockState();
        if (r < 0.0325) return Blocks.LAPIS_ORE.defaultBlockState();
        if (r < 0.0333) return Blocks.DIAMOND_ORE.defaultBlockState();
        if (r < 0.0336) return Blocks.EMERALD_ORE.defaultBlockState();
        return Blocks.STONE.defaultBlockState();
    }

    private static BlockState folhas(Block b) {
        BlockState s = b.defaultBlockState();
        return s.hasProperty(LeavesBlock.PERSISTENT) ? s.setValue(LeavesBlock.PERSISTENT, true) : s;
    }

    /** O terreno do plano (sem as árvores). null = vazio. */
    private static BlockState terreno2D(long s, int x, int z) {
        double montanha = fractal(s, x / 56.0, z / 56.0);
        if (montanha > 0.8) return h(s + 6, x, z) < 0.03 ? Blocks.DEEPSLATE_DIAMOND_ORE.defaultBlockState() : Blocks.DEEPSLATE.defaultBlockState();
        if (montanha > 0.67) return minerio(s, x, z);
        if (montanha > 0.645) return Blocks.COBBLESTONE.defaultBlockState();
        double agua = fractal(s + 1, x / 44.0, z / 44.0);
        if (agua > 0.71) return Blocks.WATER.defaultBlockState();
        if (agua > 0.675) return Blocks.SAND.defaultBlockState();
        return null;
    }

    /** O que existe na célula (x, z) do plano. null = vazio. */
    public static BlockState celula2D(long s, int x, int z) {
        BlockState t = terreno2D(s, x, z);
        if (t != null) return t;
        // árvores: num corte plano, um tronco e uma coroa de folhas em volta
        int gx = Math.floorDiv(x, 7), gz = Math.floorDiv(z, 7);
        for (int ox = -1; ox <= 1; ox++) {
            for (int oz = -1; oz <= 1; oz++) {
                int ax = gx + ox, az = gz + oz;
                double floresta = fractal(s + 2, ax * 7 / 64.0, az * 7 / 64.0);
                if (h(s + 3, ax, az) > (floresta > 0.55 ? 0.6 : 0.14)) continue;
                int cx = ax * 7 + 1 + (int) (h(s + 4, ax, az) * 5), cz = az * 7 + 1 + (int) (h(s + 8, ax, az) * 5);
                if (terreno2D(s, cx, cz) != null) continue;
                int dx = x - cx, dz = z - cz, d2 = dx * dx + dz * dz;
                if (d2 > 5) continue;
                double esp = h(s + 9, ax, az);
                Block tronco = esp < 0.5 ? Blocks.OAK_LOG : esp < 0.8 ? Blocks.BIRCH_LOG : Blocks.SPRUCE_LOG;
                Block folha = esp < 0.5 ? Blocks.OAK_LEAVES : esp < 0.8 ? Blocks.BIRCH_LEAVES : Blocks.SPRUCE_LEAVES;
                return d2 == 0 ? tronco.defaultBlockState() : folhas(folha);
            }
        }
        double r = h(s + 7, x, z);
        if (r < 0.0015) return Blocks.PUMPKIN.defaultBlockState();
        if (r < 0.003) return Blocks.MELON.defaultBlockState();
        if (r < 0.009) return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        if (r < 0.011) return Blocks.HAY_BLOCK.defaultBlockState();
        return null;
    }

    /** O que existe no ponto x da linha. null = vazio. */
    public static BlockState celula1D(long s, int x) {
        double rocha = fractal(s, x / 34.0, 0.5);
        if (rocha > 0.74) return minerio(s, x, 0);
        double r = h(s + 9, x, 0);
        if (r < 0.006) return Blocks.OAK_LOG.defaultBlockState();
        if (r < 0.010) return folhas(Blocks.OAK_LEAVES);
        if (r < 0.014) return Blocks.DIRT.defaultBlockState();
        if (r < 0.017) return Blocks.SAND.defaultBlockState();
        if (r < 0.019) return Blocks.COAL_ORE.defaultBlockState();
        if (r < 0.0205) return Blocks.IRON_ORE.defaultBlockState();
        if (r < 0.021) return Blocks.GOLD_ORE.defaultBlockState();
        if (r < 0.0213) return Blocks.DIAMOND_ORE.defaultBlockState();
        if (r < 0.0225) return Blocks.PUMPKIN.defaultBlockState();
        if (r < 0.024) return Blocks.HAY_BLOCK.defaultBlockState();
        return null;
    }

    /** O chão visível debaixo da linha (no lugar da borda invisível). */
    public static BlockState chao1D(int x) {
        return Math.floorMod(x, 16) == 0 ? Blocks.SEA_LANTERN.defaultBlockState() : Blocks.SMOOTH_QUARTZ.defaultBlockState();
    }

    /** O chão visível debaixo do plano: grama, areia debaixo da água e da areia, pedra debaixo das rochas. */
    public static BlockState chao2D(long s, int x, int z) {
        BlockState t = terreno2D(s, x, z);
        if (t == null) return Blocks.GRASS_BLOCK.defaultBlockState();
        if (t.is(Blocks.WATER) || t.is(Blocks.SAND)) return Blocks.SAND.defaultBlockState();
        return Blocks.STONE.defaultBlockState();
    }

    /** Põe o conteúdo do plano/linha num pedaço novo do mundo. */
    public static void gerar(ChunkAccess chunk, long semente, int dimensoes) {
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        BlockState borda = Blocks.BARRIER.defaultBlockState();
        if (dimensoes == 2) {
            for (int dx = 0; dx < 16; dx++) {
                for (int dz = 0; dz < 16; dz++) {
                    chunk.setBlockState(m.set(x0 + dx, P - 1, z0 + dz), chao2D(semente, x0 + dx, z0 + dz), false);
                    BlockState c = celula2D(semente, x0 + dx, z0 + dz);
                    if (c == null) continue;
                    chunk.setBlockState(m.set(x0 + dx, P, z0 + dz), c, false);
                    chunk.setBlockState(m.set(x0 + dx, P + 1, z0 + dz), c, false);
                }
            }
        } else if (dimensoes == 1) {
            for (int dx = 0; dx < 16; dx++) {
                int x = x0 + dx;
                if (z0 <= 0 && 0 <= z0 + 15) chunk.setBlockState(m.set(x, P - 1, 0), chao1D(x), false);
                for (int z : new int[]{-1, 0, 1}) {
                    if (z < z0 || z > z0 + 15) continue;
                    BlockState c = z == 0 ? celula1D(semente, x) : borda;
                    if (c == null) continue;
                    chunk.setBlockState(m.set(x, P, z), c, false);
                    chunk.setBlockState(m.set(x, P + 1, z), c, false);
                }
            }
        }
    }

    // =====================================================================
    // Onde chegar
    // =====================================================================

    private static boolean livre(ServerLevel nivel, int x, int z) {
        return nivel.getBlockState(new BlockPos(x, P, z)).isAir() && nivel.getBlockState(new BlockPos(x, P + 1, z)).isAir();
    }

    public static Vec3 vagaNaLinha(ServerLevel nivel, int x) {
        for (int d = 0; d < 200; d++) {
            for (int s = 1; s >= -1; s -= 2) {
                int px = x + d * s;
                if (livre(nivel, px, 0)) return new Vec3(px + 0.5, P, 0.5);
            }
        }
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        nivel.setBlock(m.set(x, P, 0), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        nivel.setBlock(m.set(x, P + 1, 0), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        return new Vec3(x + 0.5, P, 0.5);
    }

    public static Vec3 vagaNoPlano(ServerLevel nivel, int x, int z) {
        for (int r = 0; r <= 40; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    if (livre(nivel, x + dx, z + dz)) return new Vec3(x + dx + 0.5, P, z + dz + 0.5);
                }
            }
        }
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        nivel.setBlock(m.set(x, P, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        nivel.setBlock(m.set(x, P + 1, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        return new Vec3(x + 0.5, P, z + 0.5);
    }

    // =====================================================================
    // Travas (mixins em Entity#move, Entity#tick e Entity#turn)
    // =====================================================================

    /** O movimento que sobra: nenhum num ponto; só em x numa linha. */
    public static Vec3 movimento(Entity e, Vec3 v) {
        Level l = e.level();
        if (Mundos.ehPonto(l)) return Vec3.ZERO;
        if (Mundos.ehLinha(l) && v.z != 0) return new Vec3(v.x, v.y, 0);
        return v;
    }

    /** No fim de cada tick: trava x, y e z no que a dimensão permite. */
    public static void travar(Entity e) {
        Level l = e.level();
        if (!Mundos.ehBaixo(l)) return;
        // no cliente só o seu jogador (o resto vem do servidor); no servidor, todos menos os jogadores (que mandam no próprio movimento)
        boolean meu = l.isClientSide() ? Hiperespaco.cliente.ehLocal(e) : !(e instanceof Player);
        if (Mundos.ehPonto(l)) {
            e.setDeltaMovement(Vec3.ZERO);
            e.noPhysics = true;
            e.resetFallDistance();
            if (meu && (e.getX() != 0.5 || e.getY() != P || e.getZ() != 0.5)) e.setPos(0.5, P, 0.5);
            if (!l.isClientSide() && e instanceof ServerPlayer p && e.distanceToSqr(0.5, P, 0.5) > 1.0) {
                p.connection.teleport(0.5, P, 0.5, p.getYRot(), p.getXRot());
            }
            return;
        }
        Vec3 d = e.getDeltaMovement();
        if (Mundos.ehLinha(l)) {
            if (d.z != 0) e.setDeltaMovement(d.x, d.y, 0);
            if (meu && Math.abs(e.getZ() - 0.5) > 0.02) e.setPos(e.getX(), e.getY(), 0.5);
        }
        if (meu && (e.getY() < P - 0.6 || e.getY() > P + 1.2)) {
            e.setPos(e.getX(), P, e.getZ());
            e.setDeltaMovement(e.getDeltaMovement().x, 0, e.getDeltaMovement().z);
        }
        e.resetFallDistance();
    }

    private static double acumulado = 0;

    /** O mouse girou (só o seu jogador). true = já resolvi aqui (o giro normal não acontece). */
    public static boolean virar(Entity e, double dy, double dx) {
        Level l = e.level();
        if (Mundos.ehPonto(l)) return true; // um ponto não tem para onde olhar
        if (Mundos.ehLinha(l)) {
            // a câmera não vira: o ser da linha só olha para frente (leste) ou para trás (oeste)
            acumulado = Mth.clamp(acumulado + dy, -200, 200);
            float yaw = e.getYRot();
            if (acumulado > 120) {
                yaw = -90;
                acumulado = 0;
            } else if (acumulado < -120) {
                yaw = 90;
                acumulado = 0;
            }
            if (Math.abs(yaw - 90) > 1 && Math.abs(yaw + 90) > 1) yaw = -90;
            e.setYRot(yaw);
            e.yRotO = yaw;
            e.setXRot(0);
            e.xRotO = 0;
            return true;
        }
        return false;
    }

    /** No plano não há para cima nem para baixo: o olhar fica na horizontal. */
    public static void aposVirar(Entity e) {
        if (Mundos.ehPlano(e.level())) {
            e.setXRot(0);
            e.xRotO = 0;
        }
    }

    // =====================================================================
    // Blocos: só no plano/linha, e a célula inteira de uma vez
    // =====================================================================

    private static boolean dentro(int n, BlockPos pos) {
        return (pos.getY() == P || pos.getY() == P + 1) && (n == 2 || pos.getZ() == 0);
    }

    private static BlockPos gemeo(BlockPos pos) {
        return pos.getY() == P ? pos.above() : pos.below();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void aoColocar(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel nivel)) return;
        int n = Mundos.numero(nivel);
        if (n > 2) return;
        BlockPos pos = event.getPos();
        if (n == 0 || !dentro(n, pos)) {
            event.setCanceled(true);
            return;
        }
        BlockPos g = gemeo(pos);
        BlockState s = event.getPlacedBlock();
        if (nivel.getBlockState(g).isAir() && s.canSurvive(nivel, g)) nivel.setBlock(g, s, Block.UPDATE_ALL);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void aoQuebrarBorda(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof Level nivel) || !Mundos.ehBaixo(nivel)) return;
        if (event.getState().is(Blocks.BARRIER)) event.setCanceled(true); // as bordas do universo não quebram
        if (event.getPos().getY() == P - 1) event.setCanceled(true); // nem o chão
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void aoQuebrar(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel nivel)) return;
        int n = Mundos.numero(nivel);
        if (n != 1 && n != 2) return;
        BlockPos pos = event.getPos();
        if (!dentro(n, pos)) return;
        BlockPos g = gemeo(pos);
        if (nivel.getBlockState(g).is(event.getState().getBlock())) nivel.destroyBlock(g, false);
    }

    @SubscribeEvent
    public static void aoExplodir(ExplosionEvent.Detonate event) {
        Level l = event.getLevel();
        int n = Mundos.numero(l);
        if (n != 1 && n != 2) return;
        List<BlockPos> lista = event.getAffectedBlocks();
        lista.removeIf(p -> l.getBlockState(p).is(Blocks.BARRIER) || p.getY() == P - 1);
        Set<BlockPos> ja = new HashSet<>(lista);
        List<BlockPos> extra = new ArrayList<>();
        for (BlockPos p : lista) {
            if (!dentro(n, p)) continue;
            BlockPos g = gemeo(p);
            if (ja.add(g) && !l.getBlockState(g).isAir()) extra.add(g);
        }
        lista.addAll(extra);
    }

    /** Ninguém sufoca nas bordas (elas são o fim do universo, não uma parede). */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void aoSufocar(LivingIncomingDamageEvent event) {
        if (!Mundos.ehBaixo(event.getEntity().level())) return;
        if (event.getSource().is(net.minecraft.world.damagesource.DamageTypes.IN_WALL)
                || event.getSource().is(net.minecraft.world.damagesource.DamageTypes.FALL)) event.setCanceled(true);
    }

    // =====================================================================
    // Criaturas da linha e do plano
    // =====================================================================

    private static final List<EntityType<? extends Mob>> PACIFICAS = List.of(EntityType.COW, EntityType.PIG, EntityType.SHEEP,
            EntityType.CHICKEN);
    private static final List<EntityType<? extends Mob>> HOSTIS = List.of(EntityType.ZOMBIE, EntityType.SKELETON, EntityType.CREEPER);

    /**
     * Os mundos criados antes do chão visível: em volta de quem está na linha ou no plano, a borda invisível de baixo vira
     * o chão (aos poucos, sem pesar).
     */
    private static void consertarChao(MinecraftServer server) {
        for (int n = 1; n <= 2; n++) {
            ServerLevel nivel = server.getLevel(Mundos.chave(n));
            if (nivel == null || nivel.players().isEmpty()) continue;
            long sem = nivel.getSeed();
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (ServerPlayer p : nivel.players()) {
                int px = Mth.floor(p.getX()), pz = Mth.floor(p.getZ());
                if (n == 1) {
                    for (int x = px - 64; x <= px + 64; x++) {
                        if (!nivel.hasChunk(x >> 4, 0)) continue;
                        if (nivel.getBlockState(m.set(x, P - 1, 0)).is(Blocks.BARRIER)) nivel.setBlock(m, chao1D(x), Block.UPDATE_CLIENTS);
                    }
                } else {
                    for (int x = px - 40; x <= px + 40; x++) {
                        for (int z = pz - 40; z <= pz + 40; z++) {
                            if (!nivel.hasChunk(x >> 4, z >> 4)) continue;
                            if (nivel.getBlockState(m.set(x, P - 1, z)).is(Blocks.BARRIER)) {
                                nivel.setBlock(m, chao2D(sem, x, z), Block.UPDATE_CLIENTS);
                            }
                        }
                    }
                }
            }
        }
    }

    public static void aoTickServidor(MinecraftServer server, int tick) {
        if (tick % 20 == 7) consertarChao(server);
        if (tick % 200 != 0) return;
        for (int n = 1; n <= 2; n++) {
            ServerLevel nivel = server.getLevel(Mundos.chave(n));
            if (nivel == null || nivel.players().isEmpty()) continue;
            for (ServerPlayer p : nivel.players()) {
                AABB perto = p.getBoundingBox().inflate(48, 4, n == 1 ? 1 : 48);
                if (nivel.getEntitiesOfClass(Mob.class, perto).size() >= 8) continue;
                var r = nivel.random;
                boolean hostil = nivel.getDifficulty() != Difficulty.PEACEFUL && r.nextInt(3) == 0;
                EntityType<? extends Mob> tipo = hostil ? HOSTIS.get(r.nextInt(HOSTIS.size())) : PACIFICAS.get(r.nextInt(PACIFICAS.size()));
                int dist = 14 + r.nextInt(16);
                int x, z;
                if (n == 1) {
                    x = Mth.floor(p.getX()) + (r.nextBoolean() ? dist : -dist);
                    z = 0;
                } else {
                    double a = r.nextDouble() * Math.PI * 2;
                    x = Mth.floor(p.getX() + Math.cos(a) * dist);
                    z = Mth.floor(p.getZ() + Math.sin(a) * dist);
                }
                if (!nivel.hasChunk(x >> 4, z >> 4) || !livre(nivel, x, z)) continue;
                tipo.spawn(nivel, new BlockPos(x, P, z), MobSpawnType.NATURAL);
            }
        }
    }
}
