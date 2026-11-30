package com.onipotencia;

import net.minecraft.world.phys.Vec3;

/**
 * A forma de Azathoth em números, igual no servidor e no cliente (os dois usam o mesmo relógio do mundo).
 *
 * Ele não para de mudar de forma. Surge sempre na forma A e, a cada ~40 segundos, vira outra, sorteada
 * (a ordem nunca é a mesma; servidor e cliente sorteiam igual, pela semente dele):
 *  A  o aglomerado: uma massa larga e achatada feita de centenas de bolhas de todos os tamanhos, umas com olhos, outras
 *     com bocas, e tentáculos finos e enrolados saindo de todo lado (é a forma em que ele mais fica);
 *  B  a boca: um anel de carne cheio de dobras em volta de uma boca imensa com fileiras de dentes,
 *     os tentáculos saindo da borda e se enrolando nas pontas;
 *  C  o caos: a massa se rasga em espinhos e lobos, os tentáculos esticados ao máximo;
 *  D  o vórtice: ele achata num disco que gira, com braços de nebulosa em espiral e, no meio, uma boca funda em espiral,
 *     com anéis de dentes descendo até um olho aceso;
 *  E  a fera: o corpo se alonga, com membros que terminam em garras, um núcleo vermelho aceso no peito,
 *     dezenas de tentáculos arrastando para trás e um buraco negro atrás dele.
 *
 * O servidor só usa as pontas dos tentáculos (é onde eles devoram); o cliente usa tudo para desenhar.
 */
public final class FormaAzathoth {
    private FormaAzathoth() {}

    public static final int TENTACULOS = 40;
    /** Quantas formas existem: A névoa, B boca, C caos, D vórtice, E fera. */
    public static final int FORMAS = 5;
    public static final int NEVOA = 0, BOCA = 1, CAOS = 2, VORTICE = 3, FERA = 4;
    /** Na forma da fera, os primeiros tentáculos são membros (com garras). */
    public static final int MEMBROS = 8;
    /** Quanto tempo ele fica numa forma (segundos), quanto dura a troca, e quanto fica na primeira (a névoa). */
    public static final double FASE = 38.0, TROCA = 10.0, PRIMEIRA = 30.0;

    /** O despertar: quantos tiques os olhos levam para abrir, e quanto dura a onda que atravessa o mundo. */
    public static final int ABRIR = 80, ONDA = 100;

    /** Até onde a onda do despertar já chegou (blocos, a partir do centro), tantos tiques depois de sair. */
    public static double frente(double raio, double tiques) {
        if (tiques <= 0) return raio;
        return raio + 30.0 * tiques + 4.0 * tiques * tiques;
    }

    // ---------------- Ruído de Perlin (3D) ----------------

    private static final int[] P = new int[512];

    static {
        int[] p = new int[256];
        for (int i = 0; i < 256; i++) p[i] = i;
        java.util.Random r = new java.util.Random(0xA2A7807L);
        for (int i = 255; i > 0; i--) {
            int j = r.nextInt(i + 1);
            int t = p[i];
            p[i] = p[j];
            p[j] = t;
        }
        for (int i = 0; i < 512; i++) P[i] = p[i & 255];
    }

    private static double suave(double t) {
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    private static double grad(int h, double x, double y, double z) {
        int k = h & 15;
        double u = k < 8 ? x : y;
        double v = k < 4 ? y : (k == 12 || k == 14 ? x : z);
        return ((k & 1) == 0 ? u : -u) + ((k & 2) == 0 ? v : -v);
    }

    private static double mistura(double t, double a, double b) {
        return a + t * (b - a);
    }

    /** Ruído de -1 a 1. */
    public static double perlin(double x, double y, double z) {
        double fx = Math.floor(x), fy = Math.floor(y), fz = Math.floor(z);
        int X = (int) fx & 255, Y = (int) fy & 255, Z = (int) fz & 255;
        x -= fx;
        y -= fy;
        z -= fz;
        double u = suave(x), v = suave(y), w = suave(z);
        int A = P[X] + Y, AA = P[A] + Z, AB = P[A + 1] + Z, B = P[X + 1] + Y, BA = P[B] + Z, BB = P[B + 1] + Z;
        return mistura(w,
                mistura(v, mistura(u, grad(P[AA], x, y, z), grad(P[BA], x - 1, y, z)),
                        mistura(u, grad(P[AB], x, y - 1, z), grad(P[BB], x - 1, y - 1, z))),
                mistura(v, mistura(u, grad(P[AA + 1], x, y, z - 1), grad(P[BA + 1], x - 1, y, z - 1)),
                        mistura(u, grad(P[AB + 1], x, y - 1, z - 1), grad(P[BB + 1], x - 1, y - 1, z - 1))));
    }

    public static double fbm(double x, double y, double z, int oitavas) {
        double soma = 0, amp = 0.5, freq = 1, norma = 0;
        for (int i = 0; i < oitavas; i++) {
            soma += amp * perlin(x * freq, y * freq, z * freq);
            norma += amp;
            amp *= 0.5;
            freq *= 2.03;
        }
        return soma / norma;
    }

    /** Número "aleatório" fixo de 0 a 1 para (semente, a, b). */
    public static double h(int semente, int a, int b) {
        long k = semente * 0x9E3779B97F4A7C15L ^ (a * 0xC2B2AE3D27D4EB4FL) ^ (b * 0x165667B19E3779F9L);
        k ^= k >>> 33;
        k *= 0xff51afd7ed558ccdL;
        k ^= k >>> 33;
        k *= 0xc4ceb9fe1a85ec53L;
        k ^= k >>> 33;
        return (k >>> 11) * 0x1.0p-53;
    }

    private static double ox(int s) {
        return (s & 1023) * 0.731;
    }

    private static double oy(int s) {
        return ((s >> 10) & 1023) * 0.517;
    }

    private static double oz(int s) {
        return ((s >> 20) & 1023) * 0.613;
    }

    private static double liso(double x) {
        x = x < 0 ? 0 : (x > 1 ? 1 : x);
        return x * x * (3 - 2 * x);
    }

    // ---------------- O ciclo das formas ----------------

    /** A forma da fase k (a primeira, k = -1, é a névoa). Sorteada pela semente: servidor e cliente chegam na mesma. */
    public static int formaDaFase(int semente, long k) {
        if (k < 0) return NEVOA;
        // anda as últimas fases para nunca repetir a forma anterior (as cadeias se encontram em poucos passos)
        long j = Math.max(-1, k - 8);
        int f = j < 0 ? NEVOA : sorteio(semente, j);
        for (j = j + 1; j <= k; j++) {
            int g = sorteio(semente, j);
            f = g != f ? g : (g + 1 + (int) (h(semente, (int) j, 77) * (FORMAS - 1))) % FORMAS;
        }
        return f;
    }

    /** O aglomerado de bolhas sai mais (30%); as outras quatro dividem o resto. */
    private static int sorteio(int semente, long k) {
        double u = h(semente, (int) k, 71);
        if (u < 0.3) return NEVOA;
        return 1 + Math.min(FORMAS - 2, (int) ((u - 0.3) / 0.7 * (FORMAS - 1)));
    }

    /** Quanto de cada forma {A, B, C, D, E} ele tem, "idade" segundos depois de surgir (sempre soma 1). */
    public static double[] pesos(double idade, int semente) {
        double[] p = new double[FORMAS];
        if (idade < PRIMEIRA) {
            p[NEVOA] = 1;
            return p;
        }
        long k = (long) Math.floor((idade - PRIMEIRA) / FASE);
        double u = idade - PRIMEIRA - k * FASE;
        int agora = formaDaFase(semente, k);
        if (u >= TROCA) {
            p[agora] = 1;
            return p;
        }
        int antes = formaDaFase(semente, k - 1);
        double f = liso(u / TROCA);
        p[antes] += 1 - f;
        p[agora] += f;
        return p;
    }

    /** A forma que mais aparece agora (0 a 4). */
    public static int principal(double[] p) {
        int m = 0;
        for (int i = 1; i < p.length; i++) if (p[i] > p[m]) m = i;
        return m;
    }

    /** O quanto a boca está aberta (ângulo, em radianos, a partir do eixo da boca); ela respira devagar. */
    public static double abertura(double t) {
        return 0.62 + 0.05 * Math.sin(t * 0.35);
    }

    // ---------------- Forma A: a massa de névoa ----------------

    /** Quanto a superfície está para fora (1 = o raio) na direção (nx, ny, nz): bolhas lentas e borbulhas rápidas. */
    public static double deformacao(double nx, double ny, double nz, double t, int s) {
        double grande = fbm(nx * 1.4 + ox(s) + t * 0.045, ny * 1.4 + oy(s) - t * 0.035, nz * 1.4 + oz(s) + t * 0.03, 3);
        double bolhas = perlin(nx * 4.3 + oz(s) - t * 0.16, ny * 4.3 + ox(s) + t * 0.12, nz * 4.3 + oy(s) + t * 0.09);
        return 1.0 + 0.24 * grande + 0.07 * bolhas;
    }

    /** As veias de luz (o caos aparecendo por dentro): 1 em cima da veia, 0 longe dela. */
    public static double veia(double nx, double ny, double nz, double t, int s) {
        double v = perlin(nx * 5.5 + oy(s) + t * 0.07, ny * 5.5 + oz(s) - t * 0.05, nz * 5.5 + ox(s) + t * 0.06);
        double a = Math.abs(v);
        return a >= 0.07 ? 0.0 : 1.0 - a / 0.07;
    }

    /** A névoa viva em volta (0 = nada, 1 = densa). */
    public static double nevoa(double nx, double ny, double nz, double t, int s, int camada) {
        double k = camada * 7.3;
        double v = fbm(nx * 2.2 + k + ox(s) - t * 0.06, ny * 2.2 + oy(s) + t * 0.05, nz * 2.2 - k + oz(s), 2);
        double a = (v + 0.12) * 2.2;
        return a < 0 ? 0 : (a > 1 ? 1 : a);
    }

    // ---------------- Forma B: a boca ----------------

    /** Ângulo (radianos) entre a direção e o eixo da boca. */
    public static double anguloDaBoca(double nx, double ny, double nz, double ax, double ay, double az) {
        double c = nx * ax + ny * ay + nz * az;
        return Math.acos(c < -1 ? -1 : (c > 1 ? 1 : c));
    }

    public static double boca(double nx, double ny, double nz, double t, int s, double ax, double ay, double az) {
        double ang = anguloDaBoca(nx, ny, nz, ax, ay, az);
        double ab = abertura(t);
        double carne = 1.0 + 0.11 * fbm(nx * 1.9 + oz(s) + t * 0.03, ny * 1.9 + ox(s), nz * 1.9 + oy(s) - t * 0.02, 2);
        double fundo = ang < ab ? 0.26 + 0.74 * Math.pow(ang / ab, 2.4) : 1.0;
        double d = (ang - ab * 1.08) / 0.17;
        double labio = 0.15 * Math.exp(-d * d);
        double dobras = 0.03 * Math.sin(ang * 28 + 4 * perlin(nx * 3 + t * 0.1, ny * 3, nz * 3))
                + 0.025 * perlin(nx * 10 + ox(s), ny * 10 - t * 0.05, nz * 10 + oy(s));
        return carne * fundo + labio + dobras * (ang < ab * 1.7 ? 1.0 : 0.5);
    }

    // ---------------- Forma C: o caos ----------------

    public static double caos(double nx, double ny, double nz, double t, int s) {
        double crista = 1 - Math.abs(perlin(nx * 2.6 + oy(s) + t * 0.08, ny * 2.6 + oz(s) - t * 0.06, nz * 2.6 + ox(s)));
        crista = crista * crista * crista * crista;
        double espinhos = perlin(nx * 7 - t * 0.3 + ox(s), ny * 7 + oy(s), nz * 7 + t * 0.2 + oz(s));
        return 0.9 + 0.42 * crista + 0.06 * espinhos;
    }

    // ---------------- Uma base em volta do eixo da boca ----------------

    /** Dois vetores perpendiculares ao eixo (u e w), sempre os mesmos para o mesmo eixo: {ux, uy, uz, wx, wy, wz}. */
    public static double[] base(double ax, double ay, double az) {
        double rx = Math.abs(ay) > 0.9 ? 1 : 0, ry = Math.abs(ay) > 0.9 ? 0 : 1;
        // u = a x ref
        double ux = ay * 0 - az * ry, uy = az * rx - ax * 0, uz = ax * ry - ay * rx;
        double ul = Math.sqrt(ux * ux + uy * uy + uz * uz);
        if (ul < 1.0E-9) {
            ux = 1;
            uy = 0;
            uz = 0;
            ul = 1;
        }
        ux /= ul;
        uy /= ul;
        uz /= ul;
        double wx = ay * uz - az * uy, wy = az * ux - ax * uz, wz = ax * uy - ay * ux;
        return new double[]{ux, uy, uz, wx, wy, wz};
    }

    /** A "coluna" da fera: o "para cima" do mundo, deitado no plano perpendicular ao eixo. */
    public static double[] coluna(double ax, double ay, double az) {
        double ex = -ax * ay, ey = 1 - ay * ay, ez = -az * ay;
        double l = Math.sqrt(ex * ex + ey * ey + ez * ez);
        if (l < 1.0E-6) {
            double[] b = base(ax, ay, az);
            return new double[]{b[0], b[1], b[2]};
        }
        return new double[]{ex / l, ey / l, ez / l};
    }

    // ---------------- Forma A: o aglomerado de bolhas ----------------

    /** A frente (horizontal, para onde a boca olha), o lado (horizontal) e o alto: {fx, fz, sx, sz}. */
    public static double[] quadro(double ax, double ay, double az) {
        double l = Math.sqrt(ax * ax + az * az);
        double fx = l < 1.0E-4 ? 1 : ax / l, fz = l < 1.0E-4 ? 0 : az / l;
        return new double[]{fx, fz, -fz, fx};
    }

    /** Larga (de lado), achatada (de cima a baixo), com as bolhas fazendo calombos. */
    public static double aglomerado(double nx, double ny, double nz, double t, int s, double ax, double ay, double az) {
        double[] q = quadro(ax, ay, az);
        double cf = nx * q[0] + nz * q[1], cs = nx * q[2] + nz * q[3];
        double r = 1.0 / Math.sqrt((cf / 0.95) * (cf / 0.95) + (cs / 1.55) * (cs / 1.55) + (ny / 0.72) * (ny / 0.72));
        double calombo = 1 - Math.abs(perlin(nx * 3.2 + ox(s) + t * 0.04, ny * 3.2 + oy(s), nz * 3.2 + oz(s) - t * 0.03));
        double miudo = 1 - Math.abs(perlin(nx * 8 + oz(s), ny * 8 - t * 0.05, nz * 8 + ox(s)));
        return r * (0.94 + 0.1 * calombo * calombo + 0.04 * miudo * miudo);
    }

    // ---------------- Forma D: o vórtice ----------------

    /** O quanto a boca do vórtice está aberta (ângulo a partir do eixo). */
    public static double aberturaVortice(double t) {
        return 0.8 + 0.04 * Math.sin(t * 0.3);
    }

    /** O ângulo em volta do eixo (0 a 2π), na base dele. */
    public static double anguloEmVolta(double nx, double ny, double nz, double[] b) {
        return Math.atan2(nx * b[3] + ny * b[4] + nz * b[5], nx * b[0] + ny * b[1] + nz * b[2]);
    }

    /** Os braços em espiral (0 = entre os braços, 1 = em cima de um braço). */
    public static double braco(double nx, double ny, double nz, double t, double ax, double ay, double az, double[] b) {
        double c = nx * ax + ny * ay + nz * az;
        double sen = Math.sqrt(Math.max(0, 1 - c * c));
        double fi = anguloEmVolta(nx, ny, nz, b);
        double v = Math.cos(3 * fi - 5.5 * sen + t * 0.22);
        return Math.pow(0.5 + 0.5 * v, 2.2);
    }

    public static double vortice(double nx, double ny, double nz, double t, int s, double ax, double ay, double az) {
        double[] b = base(ax, ay, az);
        double c = nx * ax + ny * ay + nz * az;
        double sen = Math.sqrt(Math.max(0, 1 - c * c));
        // achatado num disco grosso, perpendicular ao eixo
        double disco = 1.0 / Math.sqrt((c / 0.42) * (c / 0.42) + (sen / 1.2) * (sen / 1.2));
        double r = disco * (1.0 + 0.14 * braco(nx, ny, nz, t, ax, ay, az, b) * sen)
                + 0.05 * perlin(nx * 3.5 + ox(s) + t * 0.05, ny * 3.5 + oy(s), nz * 3.5 + oz(s) - t * 0.04);
        // a boca em espiral, funda, do lado do eixo
        double ang = Math.acos(c < -1 ? -1 : (c > 1 ? 1 : c));
        double ab = aberturaVortice(t);
        if (ang < ab) r *= 0.12 + 0.88 * Math.pow(ang / ab, 1.7);
        return r;
    }

    // ---------------- Forma E: a fera ----------------

    public static double fera(double nx, double ny, double nz, double t, int s, double ax, double ay, double az) {
        double[] e = coluna(ax, ay, az);
        double lx = ay * e[2] - az * e[1], ly = az * e[0] - ax * e[2], lz = ax * e[1] - ay * e[0];
        double ca = nx * ax + ny * ay + nz * az, ce = nx * e[0] + ny * e[1] + nz * e[2], cl = nx * lx + ny * ly + nz * lz;
        // corpo alongado na coluna, estreito dos lados
        double r = 1.0 / Math.sqrt((ca / 0.72) * (ca / 0.72) + (ce / 1.3) * (ce / 1.3) + (cl / 0.66) * (cl / 0.66));
        // placas e espinhos nas costas
        double costas = Math.max(0, -ca);
        double espinho = Math.pow(Math.max(0, Math.sin(ce * 16 + perlin(nx * 4 + ox(s), ny * 4, nz * 4) * 2)), 8);
        r += 0.22 * espinho * costas;
        // costelas e carne
        r += 0.05 * Math.sin(ce * 22 + t * 0.4) * (1 - Math.abs(ce)) + 0.06 * perlin(nx * 5 + oy(s) + t * 0.06, ny * 5, nz * 5 + oz(s));
        // o núcleo no peito, fundo
        double ang = Math.acos(ca < -1 ? -1 : (ca > 1 ? 1 : ca));
        if (ang < 0.36) r *= 0.55 + 0.45 * (ang / 0.36) * (ang / 0.36);
        return r;
    }

    // ---------------- A forma de agora (a mistura) ----------------

    /** O raio (1 = o raio dele) na direção (nx, ny, nz) agora, misturando as formas pelos pesos. */
    public static double forma(double nx, double ny, double nz, double t, int s, double ax, double ay, double az, double[] p) {
        double r = 0;
        if (p[NEVOA] > 0) r += p[NEVOA] * aglomerado(nx, ny, nz, t, s, ax, ay, az);
        if (p[BOCA] > 0) r += p[BOCA] * boca(nx, ny, nz, t, s, ax, ay, az);
        if (p[CAOS] > 0) r += p[CAOS] * caos(nx, ny, nz, t, s);
        if (p[VORTICE] > 0) r += p[VORTICE] * vortice(nx, ny, nz, t, s, ax, ay, az);
        if (p[FERA] > 0) r += p[FERA] * fera(nx, ny, nz, t, s, ax, ay, az);
        return r;
    }

    // ---------------- Os tentáculos ----------------

    /** Grossura do tentáculo i em s (0 = na massa, 1 = na ponta). Na fera, os membros são grossos e o resto, fino. */
    public static double grossura(int i, double s, double raio, double[] p) {
        // no aglomerado eles são finos
        double normal = raio * 0.05 * (1.0 + 0.45 * p[BOCA] - 0.45 * p[NEVOA]) * (1.0 - 0.84 * s);
        if (p[FERA] <= 0) return normal;
        double fera = i < MEMBROS ? raio * 0.075 * (1.0 - 0.8 * s) : raio * 0.026 * (1.0 - 0.85 * s);
        return normal + (fera - normal) * p[FERA];
    }

    /**
     * Um ponto do tentáculo i, relativo ao centro de Azathoth (em blocos). Cada tentáculo nasce na massa (na forma da boca,
     * da borda da boca para fora), se estende e volta devagar, e se curva sem parar; na forma da boca as pontas se enrolam.
     */
    public static Vec3 tentaculo(int i, double s, double t, int semente, double raio, double ax, double ay, double az, double[] p) {
        double y = 1.0 - 2.0 * (i + 0.5) / TENTACULOS;
        double anel = Math.sqrt(Math.max(0, 1 - y * y));
        double fi = i * 2.399963 + h(semente, i, 1) * 6.283 + t * 0.012;
        double dx = Math.cos(fi) * anel, dy = y, dz = Math.sin(fi) * anel;
        // na forma da boca, ninguém nasce lá dentro: os que cairiam na boca vão para a borda dela
        if (p[1] > 0) {
            double c = dx * ax + dy * ay + dz * az;
            double borda = abertura(t) * 1.25, cb = Math.cos(borda), sb = Math.sin(borda);
            if (c > cb) {
                double px = dx - ax * c, py = dy - ay * c, pz = dz - az * c;
                double pl = Math.sqrt(px * px + py * py + pz * pz);
                if (pl < 1.0E-6) {
                    px = Math.abs(ay) > 0.9 ? 1 : 0;
                    py = Math.abs(ay) > 0.9 ? 0 : 1;
                    pz = 0;
                    pl = 1;
                }
                px /= pl;
                py /= pl;
                pz /= pl;
                double bx = px * sb + ax * cb, by = py * sb + ay * cb, bz = pz * sb + az * cb;
                dx += (bx - dx) * p[1];
                dy += (by - dy) * p[1];
                dz += (bz - dz) * p[1];
                double dl = Math.sqrt(dx * dx + dy * dy + dz * dz);
                dx /= dl;
                dy /= dl;
                dz /= dl;
            }
        }
        // no vórtice, deitam no disco; na fera, viram membros (para a frente) ou se arrastam para trás
        double[] bs = null;
        if (p[VORTICE] > 0 || p[FERA] > 0) {
            bs = base(ax, ay, az);
            double qx = dx, qy = dy, qz = dz;
            if (p[VORTICE] > 0) {
                double c = dx * ax + dy * ay + dz * az;
                double px = dx - ax * c, py = dy - ay * c, pz = dz - az * c;
                double pl = Math.sqrt(px * px + py * py + pz * pz);
                if (pl < 1.0E-6) {
                    px = bs[0];
                    py = bs[1];
                    pz = bs[2];
                    pl = 1;
                }
                double k = p[VORTICE];
                qx += (px / pl - qx) * k;
                qy += (py / pl - qy) * k;
                qz += (pz / pl - qz) * k;
            }
            if (p[FERA] > 0) {
                double fi2 = i < MEMBROS ? (i + 0.5) * Math.PI * 2 / MEMBROS : i * 2.399963 + h(semente, i, 5) * 6.283;
                double cu = Math.cos(fi2), sw = Math.sin(fi2);
                double fx, fy, fz;
                if (i < MEMBROS) {
                    // membros: para os lados e um pouco para a frente
                    fx = bs[0] * cu + bs[3] * sw + ax * 0.45;
                    fy = bs[1] * cu + bs[4] * sw + ay * 0.45;
                    fz = bs[2] * cu + bs[5] * sw + az * 0.45;
                } else {
                    // os outros se arrastam para trás
                    fx = -ax + (bs[0] * cu + bs[3] * sw) * 0.5;
                    fy = -ay + (bs[1] * cu + bs[4] * sw) * 0.5;
                    fz = -az + (bs[2] * cu + bs[5] * sw) * 0.5;
                }
                double fl = Math.sqrt(fx * fx + fy * fy + fz * fz);
                double k = p[FERA];
                qx += (fx / fl - qx) * k;
                qy += (fy / fl - qy) * k;
                qz += (fz / fl - qz) * k;
            }
            double ql = Math.sqrt(qx * qx + qy * qy + qz * qz);
            if (ql > 1.0E-6) {
                dx = qx / ql;
                dy = qy / ql;
                dz = qz / ql;
            }
        }
        // base perpendicular ao tentáculo
        double rx = Math.abs(dy) > 0.9 ? 1 : 0, ry = Math.abs(dy) > 0.9 ? 0 : 1;
        double ux = -dz * ry, uy = dz * rx, uz = dx * ry - dy * rx;
        double ul = Math.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= ul;
        uy /= ul;
        uz /= ul;
        double wx = dy * uz - dz * uy, wy = dz * ux - dx * uz, wz = dx * uy - dy * ux;
        double fase = h(semente, i, 2) * 6.283;
        double estende = 0.3 + 0.7 * (0.5 + 0.5 * Math.sin(t * 0.17 + fase));
        estende += (0.92 + 0.08 * Math.sin(t * 0.5 + fase) - estende) * Math.min(1.0, p[CAOS] + p[FERA]); // esticados
        boolean membro = i < MEMBROS;
        double comp = raio * (0.95 + 0.35 * p[BOCA] + 0.25 * p[CAOS] + 0.6 * p[VORTICE] + (membro ? 0.3 : 0.95) * p[FERA]) * estende;
        double base = raio * forma(dx, dy, dz, t, semente, ax, ay, az, p) * 0.95;
        // na boca as pontas se enrolam; no aglomerado se enrolam em ganchos
        double enrola = (p[BOCA] + 1.3 * p[NEVOA]) * s * s * 4.0;
        double rigido = membro ? 1.0 - 0.8 * p[FERA] : 1.0 + 0.6 * p[FERA];
        double curva = comp * (0.3 * s + (0.22 * p[BOCA] + 0.3 * p[NEVOA]) * s * s * s) * rigido;
        double a = Math.sin(s * 3.1 + t * 0.5 + fase + enrola), b = Math.cos(s * 2.3 - t * 0.37 + fase * 1.7 + enrola);
        double dist = base + comp * s;
        double x = dx * dist + (ux * a + wx * b) * curva, y2 = dy * dist + (uy * a + wy * b) * curva, z = dz * dist + (uz * a + wz * b) * curva;
        if (bs != null && p[VORTICE] > 0) {
            // no vórtice, todos giram juntos em volta do eixo (braços de uma galáxia)
            double tx = ay * dz - az * dy, ty = az * dx - ax * dz, tz = ax * dy - ay * dx;
            double giro = comp * 0.45 * s * s * p[VORTICE];
            x += tx * giro;
            y2 += ty * giro;
            z += tz * giro;
        }
        if (membro && p[FERA] > 0) {
            // o cotovelo: depois do meio, o membro dobra para a frente (garras para a presa)
            double cot = Math.max(0, s - 0.5) * 2 * comp * 0.35 * p[FERA];
            x += ax * cot;
            y2 += ay * cot;
            z += az * cot;
        }
        return new Vec3(x, y2, z);
    }
}
