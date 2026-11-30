package com.onipotencia;

/**
 * Onde uma entidade está além das 3 dimensões de sempre.
 *
 * 4D: W (um eixo inteiro, como X/Y/Z: cada número é uma "fatia" do mundo).
 * 5D: V (outro eixo inteiro, perpendicular ao W).
 * 6D: fase (um círculo minúsculo em cada ponto: girar nele percorre a história do lugar; 360° volta ao presente).
 * 7D: profundidade (uma esfera minúscula em cada ponto: mergulhar nela reorganiza o mundo).
 * 8D: visão das representações (como as coisas são descritas).
 * 9D: superposição (todas as possibilidades ao mesmo tempo).
 * 10D: os axiomas (as regras que dizem o que é um bloco e como a física funciona).
 * 11D: fora do mundo, olhando de fora (observador).
 *
 * posto = quantas dimensões o corpo tem (3 = um ser comum; um corpo 3D não aguenta existir fora das 3 dimensões).
 */
public final class Coordenadas {
    public static final double VOLTA = Math.PI * 2;

    public double w, v, fase;
    public int prof;
    public boolean superposto, visao8, dez, onze;
    public int posto = 3;

    /** Tempo não linear (10D): por onde a entidade passou nos últimos 3 segundos (não é salvo). */
    public transient double[] rastro;
    public transient int rastroIndice;

    public int fw() {
        return (int) Math.max(-64, Math.min(64, Math.round(w)));
    }

    public int fv() {
        return (int) Math.max(-64, Math.min(64, Math.round(v)));
    }

    /** A fase entre 0 e 2π. */
    public double faseNormal() {
        double f = fase % VOLTA;
        return f < 0 ? f + VOLTA : f;
    }

    public boolean temFase() {
        double f = faseNormal();
        return f > 1.0E-3 && f < VOLTA - 1.0E-3;
    }

    public boolean naFatiaBase() {
        return fw() == 0 && fv() == 0;
    }

    /** Os blocos que ela vê são os do mundo de sempre? */
    public boolean vistaBase() {
        return naFatiaBase() && !temFase() && prof == 0 && !dez;
    }

    /** O que ela quebra e coloca vai para o mundo de sempre (fatia 0,0, presente, profundidade 0)? */
    public boolean escreveNoMundo() {
        return naFatiaBase() && !temFase() && prof == 0;
    }

    /** Totalmente nas 3 dimensões (nada a guardar). */
    public boolean ehBase() {
        return vistaBase() && !superposto && !visao8 && !dez && !onze && posto <= 3;
    }

    /** A maior dimensão que ela ocupa agora (3 = nenhuma além das normais). */
    public int dimensaoOcupada() {
        if (onze) return 11;
        if (dez) return 10;
        if (superposto) return 9;
        if (visao8) return 8;
        if (prof != 0) return 7;
        if (temFase()) return 6;
        if (fv() != 0) return 5;
        if (fw() != 0) return 4;
        return 3;
    }

    public long chaveFatia() {
        return Camadas.fatia(fw(), fv());
    }

    /** Mesmas coordenadas? (null = tudo na base) */
    public boolean igual(Coordenadas o) {
        if (o == null) return ehBase() && posto == 3;
        return w == o.w && v == o.v && fase == o.fase && prof == o.prof && superposto == o.superposto && visao8 == o.visao8
                && dez == o.dez && onze == o.onze && posto == o.posto;
    }

    public Coordenadas copia() {
        Coordenadas c = new Coordenadas();
        c.w = w;
        c.v = v;
        c.fase = fase;
        c.prof = prof;
        c.superposto = superposto;
        c.visao8 = visao8;
        c.dez = dez;
        c.onze = onze;
        c.posto = posto;
        return c;
    }

    /** Mesma fatia de 4D/5D (é o que decide quem vê, toca e acerta quem). */
    public static boolean mesmaFatia(Coordenadas a, Coordenadas b) {
        int aw = a == null ? 0 : a.fw(), av = a == null ? 0 : a.fv();
        int bw = b == null ? 0 : b.fw(), bv = b == null ? 0 : b.fv();
        return aw == bw && av == bv;
    }

    /** Distância entre fatias (0 = a mesma, 1 = vizinhas, que aparecem transparentes). */
    public static int distanciaFatias(Coordenadas a, Coordenadas b) {
        int aw = a == null ? 0 : a.fw(), av = a == null ? 0 : a.fv();
        int bw = b == null ? 0 : b.fw(), bv = b == null ? 0 : b.fv();
        return Math.abs(aw - bw) + Math.abs(av - bv);
    }
}
