package com.onipotencia;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * O que cada um vê e toca de verdade. Quem está noutra fatia (4D/5D), noutra fase (6D) ou noutra profundidade (7D)
 * vê outros blocos no mesmo lugar: a colisão e o contorno de seleção de cada entidade usam o que ELA vê
 * (por isso um bloco pode existir em W=0 e não em W=1). A representação (8D) muda a colisão para todos.
 *
 * Chamado pelo mixin de BlockState#getCollisionShape / #getShape: tem de ser rápido e nunca dar erro.
 */
public final class Visao {
    private Visao() {}

    private static final ThreadLocal<int[]> GUARDA = ThreadLocal.withInitial(() -> new int[1]);

    /** Desliga os mixins nesta thread (para o próprio mod perguntar a forma "de verdade" de um bloco). */
    public static boolean entrar() {
        int[] g = GUARDA.get();
        g[0]++;
        return true;
    }

    public static void sair(boolean entrou) {
        if (entrou) GUARDA.get()[0]--;
    }

    /** O próprio mod está perguntando o bloco "de verdade" nesta thread. */
    public static boolean dentro() {
        return GUARDA.get()[0] > 0;
    }

    /** O bloco que uma entidade vê neste lugar. */
    public static BlockState paraEntidade(Entity e, Coordenadas co, long pos, BlockState real) {
        Level l = e.level();
        if (l.isClientSide()) return Hiperespaco.cliente.visivel(e, co, pos, real);
        BlockState s = real;
        Camadas c = Camadas.seCarregada(l);
        if (c != null && !co.naFatiaBase()) {
            BlockState o = c.override(co.chaveFatia(), pos);
            if (o != null) s = o;
        }
        if (co.temFase() && e instanceof ServerPlayer p) {
            Long2ObjectOpenHashMap<BlockState> pas = Hiperespaco.passadoDe(p);
            if (pas != null) {
                BlockState o = pas.get(pos);
                if (o != null) s = o;
            }
        }
        if (co.prof > 0) {
            BlockState o = c == null ? null : c.override(Camadas.profundidade(co.prof), pos);
            s = o != null ? o : Reorganizacao.de(s, co.prof);
        }
        // 10ª dimensão: o bloco só existe se os axiomas deixarem
        if ((co.dez || Mundos.ehDez(e.level())) && !s.isAir() && !Axiomas.existe(s)) s = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        return s;
    }

    /** As representações de blocos específicos da dimensão onde isso está. */
    private static Long2ObjectMap<Representacoes.Rep> doLugar(Entity e, BlockGetter g) {
        Level l = e != null ? e.level() : (g instanceof Level lv ? lv : (g instanceof LevelChunk ch ? ch.getLevel() : null));
        if (l == null) return null;
        if (l.isClientSide()) return Hiperespaco.cliente.repDoLugar();
        Camadas c = Camadas.seCarregada(l);
        return c == null ? null : c.repPos;
    }

    /**
     * A forma (colisão ou contorno) deste bloco para quem está perguntando. null = a de sempre.
     */
    public static VoxelShape forma(BlockState eu, BlockGetter g, BlockPos pos, CollisionContext ctx, boolean contorno) {
        int[] guarda = GUARDA.get();
        if (guarda[0] > 0) return null;
        guarda[0]++;
        try {
            Entity e = ctx instanceof EntityCollisionContext ec ? ec.getEntity() : null;
            long lp = pos.asLong();
            BlockState vis = eu;
            if (e != null) {
                Coordenadas co = Hiperespaco.de(e);
                boolean dez = Mundos.ehDez(e.level()) || (co != null && co.dez);
                // 10ª dimensão: o que os axiomas apagaram não segura ninguém
                if (dez && !contorno && Axiomas.temExistencia() && !eu.isAir() && !Axiomas.existe(eu)) return Shapes.empty();
                if (co != null && !co.vistaBase()) vis = paraEntidade(e, co, lp, eu);
                // axioma "a matéria não colide": só o chão (no sentido da gravidade) segura
                if (dez && !contorno && Axiomas.materiaNaoColide() && !Axiomas.ehChao(e, pos)) return Shapes.empty();
            }
            Representacoes.Rep r = Representacoes.de(vis, lp, doLugar(e, g));
            int col = r == null ? Representacoes.NORMAL : r.colisao();
            if (vis == eu && col == Representacoes.NORMAL) return null;
            if (col == Representacoes.SEM_COLISAO && !contorno) return Shapes.empty();
            if (col == Representacoes.SOLIDA) return Shapes.block();
            if (vis == eu) return null;
            return contorno ? vis.getShape(g, pos, ctx) : vis.getCollisionShape(g, pos, ctx);
        } catch (Throwable t) {
            return null;
        } finally {
            guarda[0]--;
        }
    }
}
