package com.onipotencia;

/**
 * Toda criatura (LivingEntity) ganha isto por mixin: um campo com o que ela transcendeu (bits de Transcendencia).
 * É lido direto do campo (rápido), porque o jogo pergunta a vida de todo mundo o tempo todo.
 */
public interface Transcendivel {
    int onipotencia$leis();

    void onipotencia$definirLeis(int leis);
}
