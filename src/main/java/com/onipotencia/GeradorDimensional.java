package com.onipotencia;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;

/**
 * Gerador da 1ª e da 2ª dimensão: as camadas planas do jogo (as bordas invisíveis do universo) e, por cima,
 * o conteúdo da linha ou do plano (árvores vistas em corte, lagos, rochas com minérios...).
 */
public class GeradorDimensional extends FlatLevelSource {
    public static final MapCodec<GeradorDimensional> CODEC = RecordCodecBuilder.<GeradorDimensional>mapCodec(i -> i.group(
            FlatLevelGeneratorSettings.CODEC.fieldOf("settings").forGetter((GeradorDimensional g) -> g.settings()),
            Codec.INT.fieldOf("dimensoes").forGetter((GeradorDimensional g) -> g.dimensoes)
    ).apply(i, GeradorDimensional::new));

    private final int dimensoes;

    public GeradorDimensional(FlatLevelGeneratorSettings configuracao, Integer dimensoes) {
        super(configuracao);
        this.dimensoes = dimensoes;
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    @Override
    public void buildSurface(WorldGenRegion regiao, StructureManager estruturas, RandomState aleatorio, ChunkAccess chunk) {
        super.buildSurface(regiao, estruturas, aleatorio, chunk);
        Planos.gerar(chunk, regiao.getSeed(), dimensoes);
    }
}
