package com.onipotencia;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * A 8ª dimensão: a dimensão da representação. Não muda o que o bloco É, muda como ele é DESCRITO:
 * com que aparência é desenhado, que som faz, se tem colisão, o que solta ao quebrar.
 *
 * Cada bloco tem 50 representações possíveis (geradas sempre iguais a partir do bloco e do número) e mais
 * as que o Onipotente descreve ("a pedra parece vidro, soa como lã e solta diamante"). Vale para um tipo de bloco
 * inteiro ou só para um bloco. Fica salvo no mundo e é mandado para todos os jogadores.
 */
public final class Representacoes {
    private Representacoes() {}

    public static final int NORMAL = 0, SEM_COLISAO = 1, SOLIDA = 2;
    public static final int QUANTAS = 50;

    /** Uma representação. null nos campos = igual ao original. */
    public record Rep(BlockState aparencia, Block som, int colisao, Item drop, int indice) {
        public boolean vazia() {
            return aparencia == null && som == null && colisao == NORMAL && drop == null;
        }

        public Rep comAparencia(BlockState a) {
            return new Rep(a, som, colisao, drop, 0);
        }

        public Rep comSom(Block s) {
            return new Rep(aparencia, s, colisao, drop, 0);
        }

        public Rep comColisao(int c) {
            return new Rep(aparencia, som, c, drop, 0);
        }

        public Rep comDrop(Item d) {
            return new Rep(aparencia, som, colisao, d, 0);
        }

        public CompoundTag salvar() {
            CompoundTag t = new CompoundTag();
            if (aparencia != null) t.put("aparencia", NbtUtils.writeBlockState(aparencia));
            if (som != null) t.putString("som", BuiltInRegistries.BLOCK.getKey(som).toString());
            t.putInt("colisao", colisao);
            if (drop != null) t.putString("drop", BuiltInRegistries.ITEM.getKey(drop).toString());
            t.putInt("indice", indice);
            return t;
        }

        public static Rep carregar(CompoundTag t) {
            try {
                BlockState a = t.contains("aparencia") ? NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), t.getCompound("aparencia")) : null;
                Block s = t.contains("som") ? Camadas.blocoDe(ResourceLocation.tryParse(t.getString("som"))) : null;
                Item d = null;
                if (t.contains("drop")) {
                    ResourceLocation rl = ResourceLocation.tryParse(t.getString("drop"));
                    if (rl != null && BuiltInRegistries.ITEM.containsKey(rl)) d = BuiltInRegistries.ITEM.get(rl);
                }
                return new Rep(a, s, t.getInt("colisao"), d, t.getInt("indice"));
            } catch (Throwable e) {
                return null;
            }
        }

        /** Para a rede: 5 números. */
        public int[] numeros() {
            return new int[]{aparencia == null ? -1 : Block.getId(aparencia), som == null ? -1 : BuiltInRegistries.BLOCK.getId(som),
                    colisao, drop == null ? -1 : BuiltInRegistries.ITEM.getId(drop), indice};
        }

        public static Rep deNumeros(int[] n, int i) {
            BlockState a = n[i] < 0 ? null : Block.stateById(n[i]);
            Block s = n[i + 1] < 0 ? null : BuiltInRegistries.BLOCK.byId(n[i + 1]);
            Item d = n[i + 3] < 0 ? null : BuiltInRegistries.ITEM.byId(n[i + 3]);
            return new Rep(a, s, n[i + 2], d, n[i + 4]);
        }
    }

    public static final Rep NENHUMA = new Rep(null, null, NORMAL, null, 0);

    // A tabela por tipo de bloco é a mesma no servidor e no cliente (o servidor manda).
    private static volatile Map<Block, Rep> TIPOS = new IdentityHashMap<>();

    public static Map<Block, Rep> tipos() {
        return TIPOS;
    }

    public static void definirTipos(Map<Block, Rep> novos) {
        TIPOS = new IdentityHashMap<>(novos);
        if (!novos.isEmpty()) Hiperespaco.ATIVO = true;
    }

    public static boolean algumaAtiva() {
        return !TIPOS.isEmpty();
    }

    /** A representação que vale para este bloco (a do lugar, senão a do tipo). */
    public static Rep de(BlockState s, long pos, Long2ObjectMap<Rep> doLugar) {
        if (doLugar != null && !doLugar.isEmpty()) {
            Rep r = doLugar.get(pos);
            if (r != null) return r;
        }
        Map<Block, Rep> t = TIPOS;
        return t.isEmpty() ? null : t.get(s.getBlock());
    }

    /** Aparência (para desenhar), mantendo direção, eixo, etc. */
    public static BlockState aparencia(BlockState s, Rep r) {
        if (r == null || r.aparencia() == null) return s;
        return Reorganizacao.copiar(s, r.aparencia());
    }

    private static final ThreadLocal<int[]> NO_SOM = ThreadLocal.withInitial(() -> new int[1]);

    /** Som (chamado pelo mixin de BlockState#getSoundType). null = o de sempre. */
    public static SoundType som(BlockState s) {
        Map<Block, Rep> t = TIPOS;
        if (t.isEmpty()) return null;
        Rep r = t.get(s.getBlock());
        if (r == null || r.som() == null || r.som() == s.getBlock() || Visao.dentro()) return null;
        int[] g = NO_SOM.get();
        if (g[0] > 0) return null; // A soa como B que soa como A: para na primeira
        g[0]++;
        try {
            return r.som().defaultBlockState().getSoundType();
        } finally {
            g[0]--;
        }
    }

    // ---------------- As 50 representações de cada bloco ----------------

    private static volatile List<BlockState> CORES;
    private static Block[] SONS;

    private static List<BlockState> cores() {
        List<BlockState> c = CORES;
        if (c != null) return c;
        List<BlockState> out = new ArrayList<>();
        for (Block b : BuiltInRegistries.BLOCK) {
            ResourceLocation rl = BuiltInRegistries.BLOCK.getKey(b);
            if (!rl.getNamespace().equals("minecraft")) continue;
            String p = rl.getPath();
            if (p.endsWith("_wool") || p.endsWith("_concrete") || p.endsWith("_stained_glass") || p.endsWith("_terracotta")
                    && !p.contains("glazed")) {
                out.add(b.defaultBlockState());
            }
        }
        if (out.isEmpty()) out.add(Blocks.WHITE_WOOL.defaultBlockState());
        CORES = out;
        return out;
    }

    private static Block[] sons() {
        if (SONS == null) {
            SONS = new Block[]{Blocks.STONE, Blocks.OAK_PLANKS, Blocks.GRAVEL, Blocks.GRASS_BLOCK, Blocks.IRON_BLOCK, Blocks.GLASS,
                    Blocks.WHITE_WOOL, Blocks.SAND, Blocks.SNOW_BLOCK, Blocks.SLIME_BLOCK, Blocks.HONEY_BLOCK, Blocks.AMETHYST_BLOCK,
                    Blocks.BONE_BLOCK, Blocks.NETHERITE_BLOCK, Blocks.MUD, Blocks.MOSS_BLOCK, Blocks.DEEPSLATE, Blocks.COPPER_BLOCK,
                    Blocks.SCULK, Blocks.CHERRY_PLANKS, Blocks.BAMBOO_PLANKS, Blocks.SOUL_SAND, Blocks.NETHERRACK, Blocks.BASALT};
        }
        return SONS;
    }

    private static long misturar(long x) {
        x ^= x >>> 31;
        x *= 0x9E3779B97F4A7C15L;
        x ^= x >>> 29;
        x *= 0xBF58476D1CE4E5B9L;
        x ^= x >>> 32;
        return x;
    }

    /** A representação número n (1 a 50) de um bloco. Sempre a mesma para o mesmo bloco e número. */
    public static Rep gerar(Block b, int n) {
        if (n <= 0) return null;
        long h = misturar(BuiltInRegistries.BLOCK.getId(b) * 6364136223846793005L + n * 1442695040888963407L);
        BlockState ap = switch (n % 4) {
            case 1 -> Reorganizacao.familiar(b, h);
            case 2 -> {
                List<BlockState> c = cores();
                yield c.get((int) Math.floorMod(h, c.size()));
            }
            case 3 -> Reorganizacao.qualquer(h >>> 3);
            default -> null;
        };
        if (ap != null && ap.getBlock() == b) ap = null;
        Block[] s = sons();
        Block som = s[(int) Math.floorMod(h >>> 11, s.length)];
        int col = n % 10 == 7 ? SEM_COLISAO : (n % 10 == 9 ? SOLIDA : NORMAL);
        Item drop = null;
        if (n % 3 == 0) {
            drop = ap != null ? ap.getBlock().asItem() : null;
            if (drop == null || drop == Items.AIR) {
                BlockState q = Reorganizacao.qualquer(h >>> 17);
                drop = q == null ? Items.DIAMOND : q.getBlock().asItem();
            }
            if (drop == Items.AIR) drop = Items.DIAMOND;
        }
        return new Rep(ap, som, col, drop, n);
    }

    /** Um nome curto do que a representação faz (para o chat e a visão da 8ª dimensão). */
    public static String descrever(Block original, Rep r) {
        if (r == null) return original.getName().getString();
        StringBuilder sb = new StringBuilder();
        sb.append(r.aparencia() == null ? original.getName().getString()
                : (r.aparencia().isAir() ? "∅" : r.aparencia().getBlock().getName().getString()));
        if (r.som() != null) sb.append(" · ♪ ").append(r.som().getName().getString());
        if (r.colisao() == SEM_COLISAO) sb.append(" · ⇢");
        if (r.colisao() == SOLIDA) sb.append(" · ■");
        if (r.drop() != null) sb.append(" · ⇩ ").append(r.drop().getDescription().getString());
        if (r.indice() > 0) sb.append(" · #").append(r.indice());
        return sb.toString();
    }
}
