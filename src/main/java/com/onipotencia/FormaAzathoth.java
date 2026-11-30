package com.onipotencia;

import net.minecraft.world.phys.Vec3;

/**
 * A forma de Azathoth em números, igual no servidor e no cliente (os dois usam o mesmo relógio do mundo).
 *
 * Ele não para de mudar de forma. Surge sempre na forma A e depois passa, sem parar, por um ciclo:
 *  A  a massa de névoa: bolhas lentas, veias de luz, olhos cegos;
 *  B  a boca: um anel de carne cheio de dobras em volta de uma boca imensa com fileiras de dentes,
 *     os tentáculos saindo da borda e se enrolando nas pontas;
 *  C  o caos: a massa se rasga em espinhos e lobos, os tentáculos esticados ao máximo.
 *
 * O servidor só usa as pontas dos tentáculos (é onde eles devoram); o cliente usa tudo para desenhar.
 */
public final class FormaAzathoth {
    private FormaAzathoth() {}

    public static final int TENTACULOS = 40;
    /** Quanto dura uma volta inteira pelas formas (segundos). */
    public static final double CICLO = 150.0;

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

    /** Quanto de cada forma {A, B, C} ele tem, "idade" segundos depois de surgir (sempre soma 1). */
    public static double[] pesos(double idade) {
        double c = idade <= 0 ? 0 : idade % CICLO;
        double f;
        if (c < 35) return new double[]{1, 0, 0};
        if (c < 50) {
            f = liso((c - 35) / 15);
            return new double[]{1 - f, f, 0};
        }
        if (c < 95) return new double[]{0, 1, 0};
        if (c < 108) {
            f = liso((c - 95) / 13);
            return new double[]{0, 1 - f, f};
        }
        if (c < 128) return new double[]{0, 0, 1};
        if (c < 141) {
            f = liso((c - 128) / 13);
            return new double[]{f, 0, 1 - f};
        }
        return new double[]{1, 0, 0};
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

    // ---------------- A forma de agora (a mistura) ----------------

    /** O raio (1 = o raio dele) na direção (nx, ny, nz) agora, misturando as formas pelos pesos. */
    public static double forma(double nx, double ny, double nz, double t, int s, double ax, double ay, double az, double[] p) {
        double r = 0;
        if (p[0] > 0) r += p[0] * deformacao(nx, ny, nz, t, s);
        if (p[1] > 0) r += p[1] * boca(nx, ny, nz, t, s, ax, ay, az);
        if (p[2] > 0) r += p[2] * caos(nx, ny, nz, t, s);
        return r;
    }

    // ---------------- Os tentáculos ----------------

    /** Grossura do tentáculo em s (0 = na massa, 1 = na ponta). */
    public static double grossura(double s, double raio, double[] p) {
        return raio * 0.05 * (1.0 + 0.45 * p[1]) * (1.0 - 0.84 * s);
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
        estende += (0.92 + 0.08 * Math.sin(t * 0.5 + fase) - estende) * p[2]; // no caos, esticados
        double comp = raio * (0.95 + 0.35 * p[1] + 0.25 * p[2]) * estende;
        double base = raio * forma(dx, dy, dz, t, semente, ax, ay, az, p) * 0.95;
        double enrola = p[1] * s * s * 4.0;
        double curva = comp * (0.3 * s + 0.22 * p[1] * s * s * s);
        double a = Math.sin(s * 3.1 + t * 0.5 + fase + enrola), b = Math.cos(s * 2.3 - t * 0.37 + fase * 1.7 + enrola);
        double dist = base + comp * s;
        return new Vec3(dx * dist + (ux * a + wx * b) * curva, dy * dist + (uy * a + wy * b) * curva, dz * dist + (uz * a + wz * b) * curva);
    }
}
