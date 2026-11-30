package com.onipotencia.api;

import com.onipotencia.Coordenadas;
import com.onipotencia.Hiperespaco;
import com.onipotencia.Mundos;
import com.onipotencia.Possibilidades;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * A porta para outros mods: as dimensões espaciais 4 a 9 da Onipotência.
 *
 * As coordenadas também ficam no NBT de cada entidade (em "neoforge:attachments": onipotencia:w, onipotencia:v,
 * onipotencia:fase, onipotencia:profundidade, onipotencia:superposto, onipotencia:visao8, onipotencia:posto), e toda
 * mudança dispara MudancaDimensionalEvent.
 *
 * "posto" = quantas dimensões o corpo tem. Um corpo 3D (posto 3) é incompatível com as dimensões de cima:
 * fora das 3 dimensões ele sofre cisalhamento dimensional (de propósito).
 */
public final class EspacoSuperior {
    private EspacoSuperior() {}

    /** Cópia das coordenadas (todas 0 = só nas 3 dimensões). */
    public static Coordenadas coordenadas(Entity e) {
        return Hiperespaco.copiaDe(e);
    }

    /** Coordenada numa dimensão (4 = W, 5 = V, 6 = fase em radianos, 7 = profundidade, 8 e 9 = 0 ou 1). */
    public static double coordenada(Entity e, int dimensao) {
        Coordenadas c = Hiperespaco.de(e);
        if (c == null) return 0;
        return switch (dimensao) {
            case 4 -> c.w;
            case 5 -> c.v;
            case 6 -> c.faseNormal();
            case 7 -> c.prof;
            case 8 -> c.visao8 ? 1 : 0;
            case 9 -> c.superposto ? 1 : 0;
            default -> 0;
        };
    }

    /** Quantas dimensões o corpo tem (3 = comum). */
    public static int posto(Entity e) {
        return Hiperespaco.postoEfetivo(e);
    }

    /** As duas estão na mesma fatia de 4D/5D (podem se ver, se tocar e se acertar)? */
    public static boolean mesmaFatia(Entity a, Entity b) {
        return Coordenadas.mesmaFatia(Hiperespaco.de(a), Hiperespaco.de(b));
    }

    /** Muda as coordenadas (só no servidor). */
    public static void definir(Entity e, Coordenadas nova) {
        if (!e.level().isClientSide()) Hiperespaco.definir(e, nova);
    }

    /** O bloco que esta entidade vê neste lugar (pode ser diferente do bloco do mundo, se ela estiver noutra camada). */
    public static BlockState blocoVisto(Entity e, BlockPos pos) {
        return Hiperespaco.blocoVisto(e, pos);
    }

    public static void registrarProvedor(ProvedorDePossibilidades p) {
        Possibilidades.registrar(p);
    }

    public static List<BlockState> possibilidades(Level nivel, BlockPos pos) {
        return Possibilidades.de(nivel, pos, nivel.getBlockState(pos), 8);
    }

    /** O mundo de cada dimensão espacial (0, 1, 2 e 4 a 11; null para a 3ª, que é qualquer mundo comum). */
    public static net.minecraft.resources.ResourceKey<Level> mundoDaDimensao(int dimensao) {
        return dimensao == 3 ? null : Mundos.chave(dimensao);
    }

    /** Em que dimensão espacial a entidade está (3 = um mundo comum). */
    public static int dimensao(Entity e) {
        return Mundos.dimensao(e);
    }

    /** Leva a entidade para o mundo de uma dimensão (3 = de volta ao mundo comum de onde veio). Só no servidor. */
    public static boolean levar(Entity e, int dimensao) {
        return Mundos.ir(e, dimensao);
    }
}
