package com.onipotencia;

/**
 * Toda entidade ganha isto por mixin (EntityMixin): as coordenadas além das 3 dimensões, num campo (rápido de ler,
 * porque a colisão e o desenho perguntam isso o tempo todo). null = a entidade está só nas 3 dimensões.
 */
public interface Multidimensional {
    Coordenadas onipotencia$coordenadas();

    void onipotencia$definirCoordenadas(Coordenadas c);

    /** Efeito observador: (tick da última conferência << 1) | (1 se estava sendo observada). */
    long onipotencia$observacao();

    void onipotencia$definirObservacao(long v);
}
