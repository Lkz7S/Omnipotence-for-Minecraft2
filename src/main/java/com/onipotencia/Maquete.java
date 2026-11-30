package com.onipotencia;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

/**
 * 11ª dimensão: fora do mundo, numa sala branca sem fim, fica a maquete do mundo de onde você saiu
 * (1 bloco da maquete = 4×4 blocos do mundo), em cima de uma mesa. Uma coluna vermelha marca onde você estava.
 */
public final class Maquete {
    private Maquete() {}

    public static final int ESCALA = 4, LADO = 32, MESA = 99, ALTURA_MAX = 40;
    private static final int MEIO = LADO / 2;

    /** Onde o observador chega: na beira da mesa, olhando para a maquete. */
    public static Vec3 chegada() {
        return new Vec3(0.5, MESA + 1, -MEIO - 3.5);
    }

    public static void construir(ServerLevel onze, ServerLevel origem, double ox, double oz) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        BlockState mesa = Blocks.WHITE_CONCRETE.defaultBlockState(), ar = Blocks.AIR.defaultBlockState();
        // a mesa
        for (int x = -MEIO - 6; x < MEIO + 6; x++) {
            for (int z = -MEIO - 6; z < MEIO + 6; z++) {
                if (onze.getBlockState(m.set(x, MESA, z)) != mesa) onze.setBlock(m, mesa, Block.UPDATE_CLIENTS);
            }
        }
        // a maquete de antes some
        for (int x = -MEIO; x < MEIO; x++) {
            for (int z = -MEIO; z < MEIO; z++) {
                for (int y = MESA + 1; y <= MESA + ALTURA_MAX + 5; y++) {
                    if (!onze.getBlockState(m.set(x, y, z)).isAir()) onze.setBlock(m, ar, Block.UPDATE_CLIENTS);
                }
            }
        }
        int bx = (int) Math.floor(ox), bz = (int) Math.floor(oz);
        int[][] alturas = new int[LADO][LADO];
        int menor = Integer.MAX_VALUE;
        for (int i = 0; i < LADO; i++) {
            for (int j = 0; j < LADO; j++) {
                int wx = bx + (i - MEIO) * ESCALA, wz = bz + (j - MEIO) * ESCALA;
                if (!origem.hasChunk(wx >> 4, wz >> 4)) {
                    alturas[i][j] = Integer.MIN_VALUE;
                    continue;
                }
                int y = origem.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, wx, wz);
                alturas[i][j] = y;
                menor = Math.min(menor, y);
            }
        }
        if (menor == Integer.MAX_VALUE) return;
        int base = menor - ESCALA;
        for (int i = 0; i < LADO; i++) {
            for (int j = 0; j < LADO; j++) {
                int y = alturas[i][j];
                int x = i - MEIO, z = j - MEIO;
                if (y == Integer.MIN_VALUE) {
                    // fora do que estava carregado: névoa
                    onze.setBlock(m.set(x, MESA + 1, z), Blocks.LIGHT_GRAY_STAINED_GLASS.defaultBlockState(), Block.UPDATE_CLIENTS);
                    continue;
                }
                int wx = bx + (i - MEIO) * ESCALA, wz = bz + (j - MEIO) * ESCALA;
                BlockPos real = new BlockPos(wx, y - 1, wz);
                BlockState topo = origem.getBlockState(real);
                FluidState liquido = origem.getFluidState(real);
                BlockState recheio;
                if (!liquido.isEmpty()) {
                    boolean lava = liquido.is(net.minecraft.tags.FluidTags.LAVA);
                    topo = (lava ? Blocks.ORANGE_STAINED_GLASS : Blocks.LIGHT_BLUE_STAINED_GLASS).defaultBlockState();
                    recheio = (lava ? Blocks.MAGMA_BLOCK : Blocks.BLUE_STAINED_GLASS).defaultBlockState();
                } else if (topo.is(BlockTags.DIRT) && !topo.is(Blocks.DIRT)) {
                    recheio = Blocks.DIRT.defaultBlockState();
                } else if (topo.is(BlockTags.LEAVES)) {
                    if (topo.hasProperty(LeavesBlock.PERSISTENT)) topo = topo.setValue(LeavesBlock.PERSISTENT, true);
                    recheio = Blocks.OAK_LOG.defaultBlockState();
                } else if (topo.is(Blocks.SNOW)) {
                    topo = Blocks.SNOW_BLOCK.defaultBlockState();
                    recheio = Blocks.STONE.defaultBlockState();
                } else if (topo.isCollisionShapeFullBlock(origem, real) && !topo.hasBlockEntity()) {
                    recheio = topo;
                } else {
                    topo = Blocks.STONE.defaultBlockState();
                    recheio = topo;
                }
                int h = Math.max(1, Math.min(ALTURA_MAX, (y - base) / ESCALA));
                for (int k = 0; k < h; k++) {
                    onze.setBlock(m.set(x, MESA + 1 + k, z), k == h - 1 ? topo : recheio, Block.UPDATE_CLIENTS);
                }
                if (i == MEIO && j == MEIO) {
                    // você estava aqui
                    for (int k = 0; k < 3; k++) onze.setBlock(m.set(x, MESA + 1 + h + k, z), Blocks.RED_CONCRETE.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
    }
}
