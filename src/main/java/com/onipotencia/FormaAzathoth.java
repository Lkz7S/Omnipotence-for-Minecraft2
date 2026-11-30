package com.onipotencia;

import net.minecraft.world.phys.Vec3;

/**
 * A forma de Azathoth em números, igual no servidor e no cliente (os dois usam o mesmo relógio do mundo):
 * a massa borbulhante, as veias de luz, a névoa em volta e os tentáculos. O servidor só usa as pontas dos
 * tentáculos (é onde eles devoram); o cliente usa tudo para desenhar.
 */
public final class FormaAzathoth {
    private FormaAzathoth() {}

    public static final int TENTACULOS = 18;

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

    // ---------------- A massa ----------------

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

    // ---------------- Os tentáculos ----------------

    /** Grossura do tentáculo em s (0 = na massa, 1 = na ponta). */
    public static double grossura(double s, double raio) {
        return raio * 0.055 * (1.0 - 0.82 * s);
    }

    /**
     * Um ponto do tentáculo i, relativo ao centro de Azathoth (em blocos). Cada tentáculo nasce num ponto da massa,
     * se estende e volta devagar, e se curva sem parar.
     */
    public static Vec3 tentaculo(int i, double s, double t, int semente, double raio) {
        double y = 1.0 - 2.0 * (i + 0.5) / TENTACULOS;
        double anel = Math.sqrt(Math.max(0, 1 - y * y));
        double fi = i * 2.399963 + h(semente, i, 1) * 6.283 + t * 0.012;
        double dx = Math.cos(fi) * anel, dy = y, dz = Math.sin(fi) * anel;
        // base perpendicular ao tentáculo
        double rx = Math.abs(dy) > 0.9 ? 1 : 0, ry = Math.abs(dy) > 0.9 ? 0 : 1;
        double ux = dy * 0 - dz * ry, uy = dz * rx - dx * 0, uz = dx * ry - dy * rx;
        double ul = Math.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= ul;
        uy /= ul;
        uz /= ul;
        double wx = dy * uz - dz * uy, wy = dz * ux - dx * uz, wz = dx * uy - dy * ux;
        double fase = h(semente, i, 2) * 6.283;
        double estende = 0.3 + 0.7 * (0.5 + 0.5 * Math.sin(t * 0.17 + fase));
        double comp = raio * 0.95 * estende;
        double base = raio * deformacao(dx, dy, dz, t, semente) * 0.95;
        double curva = comp * 0.3 * s;
        double a = Math.sin(s * 3.1 + t * 0.5 + fase), b = Math.cos(s * 2.3 - t * 0.37 + fase * 1.7);
        double dist = base + comp * s;
        return new Vec3(dx * dist + (ux * a + wx * b) * curva, dy * dist + (uy * a + wy * b) * curva, dz * dist + (uz * a + wz * b) * curva);
    }
}
