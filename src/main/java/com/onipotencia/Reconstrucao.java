package com.onipotencia;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * "Reconstrua esses buracos": consertar o que as explosões (creeper, TNT...) destruíram.
 *
 * 1. Exato: toda explosão é anotada antes de destruir (qual bloco estava em cada lugar). Pedir para reconstruir põe de
 *    volta cada bloco do jeito que era: chão, paredes de casa, telhado (o que caiu no chão continua no chão).
 *    As anotações ficam salvas no mundo (as últimas 200 mil por dimensão).
 * 2. Buracos de antes (sem anotação): o chão em volta é lido e as crateras são tapadas até a borda, camada por camada,
 *    com o mesmo material da borda (grama em cima, terra embaixo, pedra mais fundo). Só buracos fechados, pequenos,
 *    secos e com borda de terreno natural (não tapa lago, rio, ravina, nem piscina de pedra/vidro).
 */
public final class Reconstrucao {
    private Reconstrucao() {}

    private static final int MAX_POR_MUNDO = 200_000;

    // =====================================================================
    // As anotações (salvas por dimensão)
    // =====================================================================

    static final class Dados extends SavedData {
        static final SavedData.Factory<Dados> FABRICA = new SavedData.Factory<>(Dados::new, Dados::carregar, null);
        final ArrayDeque<long[]> registros = new ArrayDeque<>(); // {posição, índice na paleta}
        final List<BlockState> paleta = new ArrayList<>();
        final Map<BlockState, Integer> indices = new HashMap<>();

        int indice(BlockState s) {
            Integer i = indices.get(s);
            if (i != null) return i;
            paleta.add(s);
            indices.put(s, paleta.size() - 1);
            return paleta.size() - 1;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registros) {
            ListTag pal = new ListTag();
            for (BlockState s : paleta) pal.add(NbtUtils.writeBlockState(s));
            tag.put("paleta", pal);
            long[] pos = new long[this.registros.size()];
            int[] idx = new int[this.registros.size()];
            int k = 0;
            for (long[] r : this.registros) {
                pos[k] = r[0];
                idx[k] = (int) r[1];
                k++;
            }
            tag.putLongArray("pos", pos);
            tag.putIntArray("idx", idx);
            return tag;
        }

        static Dados carregar(CompoundTag tag, HolderLookup.Provider registros) {
            Dados d = new Dados();
            ListTag pal = tag.getList("paleta", Tag.TAG_COMPOUND);
            for (int i = 0; i < pal.size(); i++) {
                BlockState s;
                try {
                    s = NbtUtils.readBlockState(registros.lookupOrThrow(Registries.BLOCK), pal.getCompound(i));
                } catch (Throwable t) {
                    s = Blocks.AIR.defaultBlockState();
                }
                d.paleta.add(s);
                d.indices.putIfAbsent(s, i);
            }
            long[] pos = tag.getLongArray("pos");
            int[] idx = tag.getIntArray("idx");
            for (int i = 0; i < Math.min(pos.length, idx.length); i++) d.registros.add(new long[]{pos[i], idx[i]});
            return d;
        }
    }

    private static final Map<ResourceKey<Level>, Dados> CACHE = new HashMap<>();

    private static Dados dados(ServerLevel nivel) {
        return CACHE.computeIfAbsent(nivel.dimension(), k -> nivel.getDataStorage().computeIfAbsent(Dados.FABRICA, "onipotencia_explosoes"));
    }

    @SubscribeEvent
    public static void aoParar(ServerStoppedEvent event) {
        CACHE.clear();
    }

    /** Antes de a explosão destruir: anota o que havia em cada lugar (por último, com a lista final de blocos). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void aoExplodir(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel nivel)) return;
        List<BlockPos> blocos = event.getAffectedBlocks();
        if (blocos.isEmpty()) return;
        Dados d = dados(nivel);
        for (BlockPos pos : blocos) {
            BlockState s = nivel.getBlockState(pos);
            if (s.isAir() || !s.getFluidState().isEmpty() && s.getBlock() == s.getFluidState().createLegacyBlock().getBlock()) continue;
            d.registros.add(new long[]{pos.asLong(), d.indice(s)});
        }
        while (d.registros.size() > MAX_POR_MUNDO) d.registros.pollFirst();
        d.setDirty();
    }

    // =====================================================================
    // O pedido
    // =====================================================================

    /** A frase pede para tapar/consertar buracos ou crateras (e não é um buraco negro)? */
    public static boolean pedido(String comEspacos) {
        String t = comEspacos;
        if (t.contains(" negro") || t.contains(" black") || t.contains(" minhoca") || t.contains(" worm") || t.contains(" gusano")) return false;
        boolean coisa = t.contains(" buraco") || t.contains(" cratera") || t.contains(" explos") || t.contains(" hole")
                || t.contains(" crater") || t.contains(" agujero") || t.contains(" hoyo") || t.contains(" crater")
                || t.contains(" estrago") || t.contains(" destruic") || t.contains(" damage ") || t.contains(" dano do creeper");
        if (!coisa) return false;
        return t.contains(" reconstr") || t.contains(" consert") || t.contains(" tap") || t.contains(" fech") || t.contains(" repar")
                || t.contains(" restaur") || t.contains(" arrum") || t.contains(" preench") || t.contains(" cobr") || t.contains(" desfaz")
                || t.contains(" fix") || t.contains(" fill") || t.contains(" rebuild") || t.contains(" repair") || t.contains(" restor")
                || t.contains(" undo") || t.contains(" patch") || t.contains(" arregl") || t.contains(" llen") || t.contains(" rellen")
                || t.contains(" cubr") || t.contains(" deshac") || t.contains(" recompo") || t.contains(" reconstru");
    }

    public static void comando(ServerPlayer p, Desejos.Pedido d) {
        ServerLevel nivel = p.serverLevel();
        int raio = (int) Mth.clamp(d.valor(40), 8, 160);
        BlockPos centro = p.blockPosition();
        int exatos = restaurar(nivel, centro, raio);
        int tapados = taparCrateras(nivel, centro, raio);
        if (exatos + tapados == 0) {
            Desejos.erro(p, "reconstruir_nada", raio);
            return;
        }
        nivel.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 1.2F);
        Desejos.ok(p, "reconstruido", exatos + tapados, exatos, tapados, raio);
    }

    /** Põe de volta o que as explosões anotadas destruíram perto daqui (só onde agora é ar ou líquido). */
    private static int restaurar(ServerLevel nivel, BlockPos centro, int raio) {
        Dados d = dados(nivel);
        if (d.registros.isEmpty()) return 0;
        long r2 = (long) raio * raio;
        int n = 0;
        Iterator<long[]> it = d.registros.descendingIterator(); // do mais novo para o mais velho (o estado mais antigo fica)
        List<long[]> usados = new ArrayList<>();
        Map<Long, BlockState> porLugar = new HashMap<>();
        while (it.hasNext()) {
            long[] r = it.next();
            BlockPos pos = BlockPos.of(r[0]);
            long dx = pos.getX() - centro.getX(), dy = pos.getY() - centro.getY(), dz = pos.getZ() - centro.getZ();
            if (dx * dx + dy * dy + dz * dz > r2) continue;
            usados.add(r);
            int i = (int) r[1];
            if (i >= 0 && i < d.paleta.size()) porLugar.put(r[0], d.paleta.get(i)); // o mais velho sobrescreve
        }
        // de baixo para cima (o que precisa de apoio vem depois do apoio)
        List<Map.Entry<Long, BlockState>> lista = new ArrayList<>(porLugar.entrySet());
        lista.sort((a, b) -> Integer.compare(BlockPos.getY(a.getKey()), BlockPos.getY(b.getKey())));
        for (Map.Entry<Long, BlockState> e : lista) {
            BlockPos pos = BlockPos.of(e.getKey());
            if (!nivel.isLoaded(pos)) continue;
            BlockState agora = nivel.getBlockState(pos);
            if (!agora.isAir() && !agora.canBeReplaced() && agora.getFluidState().isEmpty()) continue;
            nivel.setBlock(pos, e.getValue(), 2);
            n++;
        }
        d.registros.removeAll(usados);
        d.setDirty();
        return n;
    }

    // =====================================================================
    // Crateras sem anotação: tapar até a borda
    // =====================================================================

    private static final int FUNDO_MAX = 12, AREA_MAX = 700;

    private static int taparCrateras(ServerLevel nivel, BlockPos centro, int raio) {
        int lado = raio * 2 + 1, x0 = centro.getX() - raio, z0 = centro.getZ() - raio;
        int[] h = new int[lado * lado];
        boolean[] valido = new boolean[h.length];
        for (int i = 0; i < lado; i++) {
            for (int j = 0; j < lado; j++) {
                int x = x0 + i, z = z0 + j;
                if (!nivel.hasChunk(x >> 4, z >> 4)) continue;
                h[i * lado + j] = nivel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                valido[i * lado + j] = true;
            }
        }
        // inundação por prioridade: a partir da borda, o nível em que cada coluna "transbordaria" (o nível da borda da cratera)
        int[] cheio = new int[h.length];
        boolean[] visto = new boolean[h.length];
        PriorityQueue<int[]> fila = new PriorityQueue<>((a, b) -> Integer.compare(a[1], b[1]));
        for (int k = 0; k < h.length; k++) {
            if (!valido[k]) continue;
            int i = k / lado, j = k % lado;
            boolean borda = i == 0 || j == 0 || i == lado - 1 || j == lado - 1 || vizinhoInvalido(valido, lado, i, j);
            if (borda) {
                visto[k] = true;
                cheio[k] = h[k];
                fila.add(new int[]{k, h[k]});
            }
        }
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!fila.isEmpty()) {
            int[] c = fila.poll();
            int i = c[0] / lado, j = c[0] % lado;
            for (int[] dd : dirs) {
                int a = i + dd[0], b = j + dd[1];
                if (a < 0 || b < 0 || a >= lado || b >= lado) continue;
                int k = a * lado + b;
                if (visto[k] || !valido[k]) continue;
                visto[k] = true;
                cheio[k] = Math.max(h[k], c[1]);
                fila.add(new int[]{k, cheio[k]});
            }
        }
        // cada cratera (grupo de colunas abaixo do nível) é conferida antes de tapar
        boolean[] feito = new boolean[h.length];
        int total = 0;
        for (int k = 0; k < h.length; k++) {
            if (feito[k] || !valido[k] || cheio[k] - h[k] < 1) continue;
            List<Integer> grupo = new ArrayList<>();
            ArrayDeque<Integer> pilha = new ArrayDeque<>();
            pilha.add(k);
            feito[k] = true;
            boolean ok = true;
            while (!pilha.isEmpty()) {
                int q = pilha.poll();
                grupo.add(q);
                if (cheio[q] - h[q] > FUNDO_MAX) ok = false;
                int i = q / lado, j = q % lado;
                for (int[] dd : dirs) {
                    int a = i + dd[0], b = j + dd[1];
                    if (a < 0 || b < 0 || a >= lado || b >= lado) continue;
                    int v = a * lado + b;
                    if (feito[v] || !valido[v] || cheio[v] - h[v] < 1) continue;
                    feito[v] = true;
                    pilha.add(v);
                }
            }
            if (!ok || grupo.size() > AREA_MAX) continue;
            total += tapar(nivel, grupo, h, cheio, lado, x0, z0);
        }
        return total;
    }

    private static boolean vizinhoInvalido(boolean[] valido, int lado, int i, int j) {
        return (i > 0 && !valido[(i - 1) * lado + j]) || (i < lado - 1 && !valido[(i + 1) * lado + j])
                || (j > 0 && !valido[i * lado + j - 1]) || (j < lado - 1 && !valido[i * lado + j + 1]);
    }

    private static int tapar(ServerLevel nivel, List<Integer> grupo, int[] h, int[] cheio, int lado, int x0, int z0) {
        java.util.Set<Integer> dentro = new java.util.HashSet<>(grupo);
        // a borda: colunas vizinhas do grupo, fora dele
        List<int[]> borda = new ArrayList<>();
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int q : grupo) {
            int i = q / lado, j = q % lado;
            for (int[] dd : dirs) {
                int a = i + dd[0], b = j + dd[1];
                if (a < 0 || b < 0 || a >= lado || b >= lado) continue;
                int v = a * lado + b;
                if (!dentro.contains(v)) borda.add(new int[]{x0 + a, z0 + b, h[v]});
            }
        }
        if (borda.isEmpty()) return 0;
        // só cratera seca, com borda de terreno natural (não tapa lago, nem piscina construída)
        int naturais = 0;
        for (int[] bc : borda) {
            BlockState topo = nivel.getBlockState(new BlockPos(bc[0], bc[2], bc[1]));
            if (natural(topo)) naturais++;
        }
        if (naturais * 10 < borda.size() * 7) return 0;
        for (int q : grupo) {
            int x = x0 + q / lado, z = z0 + q % lado;
            BlockState fundo = nivel.getBlockState(new BlockPos(x, h[q], z));
            if (!fundo.getFluidState().isEmpty()) return 0;
        }
        int n = 0;
        for (int q : grupo) {
            int x = x0 + q / lado, z = z0 + q % lado;
            int[] ref = maisPerto(borda, x, z);
            for (int y = h[q] + 1; y <= cheio[q]; y++) {
                BlockPos pos = new BlockPos(x, y, z);
                BlockState agora = nivel.getBlockState(pos);
                if (!agora.isAir() && !agora.canBeReplaced()) continue;
                // o mesmo material que a borda tem nessa profundidade (grama em cima, terra, pedra...)
                int prof = cheio[q] - y;
                BlockState mat = nivel.getBlockState(new BlockPos(ref[0], ref[2] - prof, ref[1]));
                if (mat.isAir() || !mat.getFluidState().isEmpty() || !mat.isSolidRender(nivel, pos)) {
                    mat = prof == 0 ? Blocks.GRASS_BLOCK.defaultBlockState() : prof < 4 ? Blocks.DIRT.defaultBlockState() : Blocks.STONE.defaultBlockState();
                }
                // grama só em cima
                if (prof > 0 && (mat.is(Blocks.GRASS_BLOCK) || mat.is(Blocks.MYCELIUM) || mat.is(Blocks.PODZOL))) mat = Blocks.DIRT.defaultBlockState();
                nivel.setBlock(pos, mat, 2);
                n++;
            }
        }
        return n;
    }

    private static int[] maisPerto(List<int[]> borda, int x, int z) {
        int[] melhor = borda.get(0);
        long md = Long.MAX_VALUE;
        for (int[] b : borda) {
            long dx = b[0] - x, dz = b[1] - z, d = dx * dx + dz * dz;
            if (d < md) {
                md = d;
                melhor = b;
            }
        }
        return melhor;
    }

    private static boolean natural(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.BASE_STONE_NETHER)
                || s.is(Blocks.GRAVEL) || s.is(Blocks.SNOW) || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.CLAY) || s.is(Blocks.SANDSTONE)
                || s.is(Blocks.RED_SANDSTONE) || s.is(BlockTags.TERRACOTTA) || s.is(Blocks.SHORT_GRASS) || s.is(BlockTags.NYLIUM)
                || s.is(Blocks.SOUL_SAND) || s.is(Blocks.SOUL_SOIL) || s.is(Blocks.END_STONE) || s.is(Blocks.ICE) || s.is(Blocks.PACKED_ICE)
                || s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.MUD) || s.is(Blocks.DIRT_PATH) || s.is(Blocks.COARSE_DIRT);
    }
}
