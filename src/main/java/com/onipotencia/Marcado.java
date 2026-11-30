package com.onipotencia;

/**
 * A marca do Fim, gravada na própria entidade (um campo que o mixin em Entity acrescenta).
 * Marcada, ela deixou de existir: o jogo passa a responder que está morta, e nada a protege.
 */
public interface Marcado {
    boolean onipotencia$fim();

    void onipotencia$marcarFim();
}
