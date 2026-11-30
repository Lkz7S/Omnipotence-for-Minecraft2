package com.onipotencia;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * As "camadas ativas" de uma dimensão do jogo, salvas no mundo:
 *
 * - fatias de 4D/5D: em cada fatia (W, V) diferente de (0, 0), os blocos que lá são diferentes do mundo de sempre
 *   (o mundo de sempre é a fatia 0,0; uma fatia só guarda o que mudou nela: copiar-ao-escrever);
 * - superposições de 7D: o estado de um bloco em cada profundidade da esfera;
 * - representações de 8D de blocos específicos;
 * - a história de 6D: cada bloco que mudou (o que era, o que virou, quando), para girar no círculo e rever.
 */
public final class Camadas extends SavedData {
    public static final SavedData.Factory<Camadas> FABRICA = new SavedData.Factory<>(Camadas::new, Camadas::carregar, null);

    // ---------------- Chaves das camadas ----------------
    public static final int FATIA = 1, PROFUNDIDADE = 2;

    public static long fatia(int w, int v) {
        return ((long) FATIA << 40) | ((long) (w & 0xFFFF) << 16) | (v & 0xFFFF);
    }

    public static long profundidade(int d) {
        return ((long) PROFUNDIDADE << 40) | (d & 0xFFFF);
    }

    public static int tipo(long chave) {
        return (int) (chave >>> 40);
    }

    public static int w(long chave) {
        return (short) ((chave >>> 16) & 0xFFFF);
    }

    public static int v(long chave) {
        return (short) (chave & 0xFFFF);
    }

    public static int d(long chave) {
        return (short) (chave & 0xFFFF);
    }

    // ---------------- Dados ----------------
    public final Long2ObjectOpenHashMap<Long2ObjectOpenHashMap<BlockState>> camadas = new Long2ObjectOpenHashMap<>();
    public final LongOpenHashSet inativas = new LongOpenHashSet();
    public final Long2ObjectOpenHashMap<Representacoes.Rep> repPos = new Long2ObjectOpenHashMap<>();

    // ---------------- História (6D) ----------------
    public static final int HISTORIA = 40000;
    private final long[] hPos = new long[HISTORIA];
    private final BlockState[] hVelho = new BlockState[HISTORIA];
    private final BlockState[] hNovo = new BlockState[HISTORIA];
    private final long[] hTick = new long[HISTORIA];
    private int hFim = 0, hTam = 0;
    /** Enquanto o próprio mod restaura o passado, não grava (senão a história se apaga). */
    public static boolean gravar = true;

    // ---------------- Onde está cada uma ----------------
    private static final Map<ResourceKey<Level>, Camadas> CACHE = new IdentityHashMap<>();

    public static Camadas de(ServerLevel nivel) {
        Camadas c = CACHE.get(nivel.dimension());
        if (c == null) {
            c = nivel.getDataStorage().computeIfAbsent(FABRICA, "onipotencia_camadas");
            CACHE.put(nivel.dimension(), c);
        }
        return c;
    }

    /** Só se já foi carregada (para os mixins: nunca carrega nada no meio de uma colisão). */
    public static Camadas seCarregada(Level nivel) {
        return nivel == null || nivel.isClientSide() ? null : CACHE.get(nivel.dimension());
    }

    public static void esquecer() {
        CACHE.clear();
    }

    public BlockState override(long chave, long pos) {
        Long2ObjectOpenHashMap<BlockState> m = camadas.get(chave);
        if (m == null || inativas.contains(chave)) return null;
        return m.get(pos);
    }

    /** null = tirar a diferença (o lugar volta a ser igual ao mundo de sempre). */
    public void escrever(long chave, long pos, BlockState estado) {
        Long2ObjectOpenHashMap<BlockState> m = camadas.get(chave);
        if (estado == null) {
            if (m != null) {
                m.remove(pos);
                if (m.isEmpty()) camadas.remove(chave);
            }
        } else {
            if (m == null) {
                m = new Long2ObjectOpenHashMap<>();
                camadas.put(chave, m);
            }
            m.put(pos, estado);
        }
        setDirty();
    }

    // ---------------- História ----------------

    /** Só mudanças de bloco (não de estado do mesmo bloco) e sem a água/lava escorrendo. */
    public void registrar(BlockPos pos, BlockState velho, BlockState novo, long tick) {
        if (!gravar || velho == novo || velho.getBlock() == novo.getBlock()) return;
        boolean fluidoV = velho.getBlock() instanceof LiquidBlock, fluidoN = novo.getBlock() instanceof LiquidBlock;
        if ((fluidoV || velho.isAir()) && (fluidoN || novo.isAir()) && (fluidoV || fluidoN)) return;
        hPos[hFim] = pos.asLong();
        hVelho[hFim] = velho;
        hNovo[hFim] = novo;
        hTick[hFim] = tick;
        hFim = (hFim + 1) % HISTORIA;
        if (hTam < HISTORIA) hTam++;
        setDirty();
    }

    public int tamanhoHistoria() {
        return hTam;
    }

    /** Tick da mudança mais antiga guardada. */
    public long inicioHistoria(long agora) {
        if (hTam == 0) return agora;
        int i = (hFim - hTam + HISTORIA) % HISTORIA;
        return hTick[i];
    }

    /**
     * Como o lugar era no tick t: para cada bloco que mudou depois de t (num raio), o estado que ele tinha antes.
     * Percorre do mais novo para o mais velho; a última escrita é a mudança mais antiga depois de t.
     */
    public Long2ObjectOpenHashMap<BlockState> passado(long t, BlockPos centro, int raio, int limite) {
        Long2ObjectOpenHashMap<BlockState> out = new Long2ObjectOpenHashMap<>();
        long r2 = (long) raio * raio;
        for (int k = 0; k < hTam; k++) {
            int i = (hFim - 1 - k + HISTORIA * 2) % HISTORIA;
            if (hTick[i] <= t) break;
            long p = hPos[i];
            long dx = BlockPos.getX(p) - centro.getX(), dz = BlockPos.getZ(p) - centro.getZ();
            if (dx * dx + dz * dz > r2) continue;
            out.put(p, hVelho[i]);
            if (out.size() >= limite) break;
        }
        return out;
    }

    /** Os estados que um bloco já teve (para a 9ª dimensão: o que ele "poderia" ser). */
    public List<BlockState> historiaDe(long pos, int max) {
        List<BlockState> out = new ArrayList<>();
        for (int k = 0; k < hTam && out.size() < max; k++) {
            int i = (hFim - 1 - k + HISTORIA * 2) % HISTORIA;
            if (hPos[i] == pos && !out.contains(hVelho[i])) out.add(hVelho[i]);
        }
        return out;
    }

    // ---------------- Salvar ----------------

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registros) {
        List<BlockState> paleta = new ArrayList<>();
        Map<BlockState, Integer> indice = new IdentityHashMap<>();
        CompoundTag tc = new CompoundTag();
        for (Long2ObjectMap.Entry<Long2ObjectOpenHashMap<BlockState>> e : camadas.long2ObjectEntrySet()) {
            Long2ObjectOpenHashMap<BlockState> m = e.getValue();
            long[] pos = new long[m.size()];
            int[] est = new int[m.size()];
            int i = 0;
            for (Long2ObjectMap.Entry<BlockState> b : m.long2ObjectEntrySet()) {
                pos[i] = b.getLongKey();
                est[i] = indiceDe(b.getValue(), paleta, indice);
                i++;
            }
            CompoundTag c = new CompoundTag();
            c.putLongArray("pos", pos);
            c.putIntArray("est", est);
            tc.put(Long.toString(e.getLongKey()), c);
        }
        tag.put("camadas", tc);
        tag.putLongArray("inativas", inativas.toLongArray());

        ListTag reps = new ListTag();
        for (Long2ObjectMap.Entry<Representacoes.Rep> e : repPos.long2ObjectEntrySet()) {
            CompoundTag r = e.getValue().salvar();
            r.putLong("pos", e.getLongKey());
            reps.add(r);
        }
        tag.put("rep_pos", reps);

        long[] hp = new long[hTam], ht = new long[hTam];
        int[] hv = new int[hTam], hn = new int[hTam];
        for (int k = 0; k < hTam; k++) {
            int i = (hFim - hTam + k + HISTORIA) % HISTORIA;
            hp[k] = hPos[i];
            ht[k] = hTick[i];
            hv[k] = indiceDe(hVelho[i], paleta, indice);
            hn[k] = indiceDe(hNovo[i], paleta, indice);
        }
        tag.putLongArray("h_pos", hp);
        tag.putLongArray("h_tick", ht);
        tag.putIntArray("h_velho", hv);
        tag.putIntArray("h_novo", hn);

        ListTag pt = new ListTag();
        for (BlockState s : paleta) pt.add(NbtUtils.writeBlockState(s));
        tag.put("paleta", pt);
        return tag;
    }

    private static int indiceDe(BlockState s, List<BlockState> paleta, Map<BlockState, Integer> indice) {
        Integer i = indice.get(s);
        if (i == null) {
            i = paleta.size();
            paleta.add(s);
            indice.put(s, i);
        }
        return i;
    }

    public static Camadas carregar(CompoundTag tag, HolderLookup.Provider registros) {
        Camadas c = new Camadas();
        ListTag pt = tag.getList("paleta", Tag.TAG_COMPOUND);
        BlockState[] paleta = new BlockState[pt.size()];
        for (int i = 0; i < pt.size(); i++) {
            try {
                paleta[i] = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), pt.getCompound(i));
            } catch (Throwable t) {
                paleta[i] = Blocks.AIR.defaultBlockState();
            }
        }
        CompoundTag tc = tag.getCompound("camadas");
        for (String k : tc.getAllKeys()) {
            try {
                long chave = Long.parseLong(k);
                CompoundTag ct = tc.getCompound(k);
                long[] pos = ct.getLongArray("pos");
                int[] est = ct.getIntArray("est");
                Long2ObjectOpenHashMap<BlockState> m = new Long2ObjectOpenHashMap<>();
                for (int i = 0; i < Math.min(pos.length, est.length); i++) {
                    if (est[i] >= 0 && est[i] < paleta.length) m.put(pos[i], paleta[est[i]]);
                }
                if (!m.isEmpty()) c.camadas.put(chave, m);
            } catch (NumberFormatException ignored) {
                // chave estranha: ignora
            }
        }
        for (long l : tag.getLongArray("inativas")) c.inativas.add(l);
        ListTag reps = tag.getList("rep_pos", Tag.TAG_COMPOUND);
        for (int i = 0; i < reps.size(); i++) {
            CompoundTag r = reps.getCompound(i);
            Representacoes.Rep rep = Representacoes.Rep.carregar(r);
            if (rep != null) c.repPos.put(r.getLong("pos"), rep);
        }
        long[] hp = tag.getLongArray("h_pos"), ht = tag.getLongArray("h_tick");
        int[] hv = tag.getIntArray("h_velho"), hn = tag.getIntArray("h_novo");
        int n = Math.min(Math.min(hp.length, ht.length), Math.min(hv.length, hn.length));
        for (int k = Math.max(0, n - HISTORIA); k < n; k++) {
            if (hv[k] < 0 || hv[k] >= paleta.length || hn[k] < 0 || hn[k] >= paleta.length) continue;
            c.hPos[c.hFim] = hp[k];
            c.hTick[c.hFim] = ht[k];
            c.hVelho[c.hFim] = paleta[hv[k]];
            c.hNovo[c.hFim] = paleta[hn[k]];
            c.hFim = (c.hFim + 1) % HISTORIA;
            if (c.hTam < HISTORIA) c.hTam++;
        }
        if (!c.camadas.isEmpty() || !c.repPos.isEmpty()) Hiperespaco.ATIVO = true;
        return c;
    }

    /** Um nome legível de uma camada ("W 2 · V 0", "profundidade 3"). */
    public static String nome(long chave) {
        return tipo(chave) == FATIA ? "W " + w(chave) + " · V " + v(chave) : "↓" + d(chave);
    }

    public static Block blocoDe(ResourceLocation id) {
        return id == null || !BuiltInRegistries.BLOCK.containsKey(id) ? null : BuiltInRegistries.BLOCK.get(id);
    }
}
