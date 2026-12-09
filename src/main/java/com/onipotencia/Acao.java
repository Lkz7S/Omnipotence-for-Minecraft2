package com.onipotencia;

/**
 * Uma ação sem argumentos. É o mesmo que um Runnable, mas é nossa: o pig2mod (Pig2) esvazia, no carregamento, todo
 * método de outro mod que recebe um java.lang.Runnable; com esta interface o método continua inteiro.
 */
@FunctionalInterface
public interface Acao {
    void fazer();
}
