package com.onipotencia;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A 7ª dimensão: uma esfera minúscula em cada ponto do espaço. Mergulhando nela (profundidade 1, 2, 3...),
 * cada bloco aparece como um "parente" seu (mesma família: pedras viram outras pedras, madeiras outras madeiras,
 * folhas outras folhas, flores outras flores...). Cada profundidade é um arranjo diferente, sempre o mesmo.
 *
 * É uma função pura (mesmo resultado no cliente e no servidor, sem precisar mandar nada pela rede), e funciona
 * com blocos de qualquer mod (as famílias saem do próprio registro de blocos).
 */
public final class Reorganizacao {
    private Reorganizacao() {}

    public static final int MAXIMA = 12;

    private static volatile Map<Block, List<Block>> FAMILIAS;
    private static volatile List<Block> TODOS;
    private static final Map<Long, BlockState> CACHE = new ConcurrentHashMap<>();

    /** Esquece as famílias (depois de um hot-swap, blocos e tags podem ter mudado). */
    public static void limpar() {
        synchronized (Reorganizacao.class) {
            FAMILIAS = null;
            TODOS = null;
            CACHE.clear();
        }
    }

    private static Map<Block, List<Block>> familias() {
        Map<Block, List<Block>> f = FAMILIAS;
        if (f != null) return f;
        synchronized (Reorganizacao.class) {
            if (FAMILIAS != null) return FAMILIAS;
            Map<String, List<Block>> grupos = new HashMap<>();
            Map<Block, String> grupoDe = new IdentityHashMap<>();
            List<Block> todos = new ArrayList<>();
            boolean antes = Visao.entrar();
            try {
                for (Block b : BuiltInRegistries.BLOCK) {
                    String g = grupo(b);
                    if (g == null) continue;
                    grupos.computeIfAbsent(g, k -> new ArrayList<>()).add(b);
                    grupoDe.put(b, g);
                    if (!g.startsWith("~")) todos.add(b);
                }
            } finally {
                Visao.sair(antes);
            }
            Map<Block, List<Block>> out = new IdentityHashMap<>();
            for (Map.Entry<Block, String> e : grupoDe.entrySet()) {
                List<Block> l = grupos.get(e.getValue());
                if (l.size() > 1) out.put(e.getKey(), l);
            }
            TODOS = todos;
            FAMILIAS = out;
            return out;
        }
    }

    /** A família de um bloco: como ele soa + se é um cubo inteiro + se deixa a luz passar. null = não se reorganiza. */
    private static String grupo(Block b) {
        try {
            BlockState s = b.defaultBlockState();
            if (s.isAir() || s.hasBlockEntity() || s.getRenderShape() != RenderShape.MODEL) return null;
            if (s.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) < 0) return null; // bedrock, portais, comandos
            if (BuiltInRegistries.BLOCK.getKey(b).getNamespace().equals(Onipotencia.MODID)) return null;
            if (b instanceof LiquidBlock) return "~liquido";
            SoundType som = s.getSoundType();
            boolean cubo = s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            boolean opaco = s.canOcclude();
            return System.identityHashCode(som) + (cubo ? "C" : "p") + (opaco ? "O" : "t");
        } catch (Throwable t) {
            return null;
        }
    }

    private static long misturar(long x) {
        x ^= x >>> 33;
        x *= 0xff51afd7ed558ccdL;
        x ^= x >>> 33;
        x *= 0xc4ceb9fe1a85ec53L;
        x ^= x >>> 33;
        return x;
    }

    /** Como este bloco aparece na profundidade d da 7ª dimensão. */
    public static BlockState de(BlockState s, int d) {
        if (d <= 0 || s.isAir()) return s;
        long k = ((long) Block.getId(s) << 8) | (d & 0xFF);
        BlockState r = CACHE.get(k);
        if (r != null) return r;
        List<Block> fam = familias().get(s.getBlock());
        if (fam == null) {
            r = s;
        } else {
            int i = (int) Math.floorMod(misturar(BuiltInRegistries.BLOCK.getId(s.getBlock()) * 1_000_003L + d * 7919L), fam.size());
            Block alvo = fam.get(i);
            r = alvo == s.getBlock() ? fam.get((i + 1) % fam.size()).defaultBlockState() : alvo.defaultBlockState();
            r = copiar(s, r);
        }
        if (CACHE.size() < 200_000) CACHE.put(k, r);
        return r;
    }

    /** Um parente do bloco (para as representações e as possibilidades). */
    public static BlockState familiar(Block b, long h) {
        List<Block> fam = familias().get(b);
        if (fam == null || fam.isEmpty()) return null;
        Block alvo = fam.get((int) Math.floorMod(misturar(h), fam.size()));
        return alvo == b ? null : alvo.defaultBlockState();
    }

    /** Um bloco qualquer (que dá para desenhar). */
    public static BlockState qualquer(long h) {
        familias();
        List<Block> t = TODOS;
        if (t == null || t.isEmpty()) return null;
        return t.get((int) Math.floorMod(misturar(h), t.size())).defaultBlockState();
    }

    /** Copia as propriedades que os dois blocos têm em comum (direção, eixo, metade de cima/baixo...). */
    public static BlockState copiar(BlockState de, BlockState para) {
        BlockState r = para;
        for (Property<?> p : de.getProperties()) {
            if (r.hasProperty(p)) r = copiarUma(de, r, p);
        }
        return r;
    }

    private static <T extends Comparable<T>> BlockState copiarUma(BlockState de, BlockState para, Property<T> p) {
        try {
            return para.setValue(p, de.getValue(p));
        } catch (Throwable t) {
            return para;
        }
    }
}
