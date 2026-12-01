package com.onipotencia;

import net.minecraft.world.phys.Vec3;

/**
 * O corpo de Azathoth em números, igual no servidor e no cliente (os dois usam o mesmo relógio do mundo).
 *
 * A forma verdadeira do Onipotente. Ele não tem cabeça: a cabeça é um buraco negro, com o disco de acreção girando em
 * volta. Preso a ele pelo pescoço pende um corpo comprido de carapaça escura, em placas com espinhos, inclinado para
 * onde ele vai. Oito patas compridas e articuladas, cor de osso, saem do tórax como as de uma aranha, e nenhuma toca o
 * buraco negro: o primeiro par faz um arco por cima dele, as garras viradas para fora; o segundo sobe para os lados; os
 * dois de baixo ficam abertos, remando devagar (e se esticam para a frente quando ele caça). No peito, a boca-olho vermelha, acesa por dentro, com
 * fileiras de dentes. Da metade de baixo saem dezenas de tentáculos e fios, que pendem e se arrastam atrás dele.
 *
 * Tudo em blocos, relativo ao coração (o ponto onde ele está, atrás da boca do peito). O tamanho todo, do alto do
 * buraco negro até a ponta dos tentáculos, é ~1,75 raio (Azathoth.ALTURA).
 *
 * O servidor usa a espinha, as patas, o buraco negro e as pontas dos tentáculos (é com eles que ele devora);
 * o cliente usa tudo para desenhar (client/DesenhoAzathoth).
 */
public final class FormaAzathoth {
    private FormaAzathoth() {}

    /** Patas (4 de cada lado). */
    public static final int MEMBROS = 8;
    /** Tentáculos grossos (o servidor usa as pontas). */
    public static final int TENTACULOS = 34;
    /** Fios finos (só desenho). */
    public static final int FIOS = 24;
    /** Pontos ao longo da espinha. */
    public static final int ESPINHA = 40;

    /** Proporções, em raios: o centro do buraco negro acima do coração, o raio da sombra, a ponta do pescoço e a boca. */
    public static final double CABECA = 0.50, HORIZONTE = 0.085, TOPO = 0.42, PEITO = 0.45;
    /** O raio de fora do disco de acreção (em raios do horizonte). */
    public static final double DISCO = 3.6;
    /** O quanto a espinha desce do pescoço à cauda (a boca fica na altura do coração). */
    private static final double QUEDA = TOPO / PEITO;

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

    private static double liso(double x) {
        x = x < 0 ? 0 : (x > 1 ? 1 : x);
        return x * x * (3 - 2 * x);
    }

    private static double limitar(double v, double min, double max) {
        return v < min ? min : (v > max ? max : v);
    }

    private static Vec3 entre(Vec3 a, Vec3 b, double f) {
        return new Vec3(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f, a.z + (b.z - a.z) * f);
    }

    /** Um vetor qualquer perpendicular a d (unitário). */
    public static Vec3 perpendicular(Vec3 d) {
        Vec3 ref = Math.abs(d.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        return d.cross(ref).normalize();
    }

    // ---------------- A grossura do corpo ----------------

    private static final double[] GS = {0.0, 0.06, 0.14, 0.24, 0.34, 0.45, 0.55, 0.65, 0.75, 0.85, 0.93, 1.0};
    private static final double[] GV = {0.040, 0.050, 0.092, 0.135, 0.158, 0.163, 0.168, 0.160, 0.136, 0.102, 0.064, 0.022};

    /**
     * Grossura do corpo (em raios) em s: 0 = a ponta do pescoço (entrando no buraco negro), 1 = a ponta da cauda.
     * Pescoço fino, tórax largo (onde saem as patas e fica a boca), abdômen afinando até a cauda.
     */
    public static double grossuraBase(double s) {
        if (s <= 0) return GV[0];
        for (int i = 1; i < GS.length; i++) {
            if (s <= GS[i]) return GV[i - 1] + (GV[i] - GV[i - 1]) * liso((s - GS[i - 1]) / (GS[i] - GS[i - 1]));
        }
        return GV[GV.length - 1];
    }

    /** Quantas placas a carapaça tem, do tórax até a cauda. */
    public static final int PLACAS = 14;

    /**
     * As placas da carapaça: cada uma alarga até a borda de baixo e cai na seguinte, como as de um inseto ou de uma
     * lagosta (o pescoço tem anéis finos). Multiplica a grossura.
     */
    public static double placa(double s) {
        if (s < 0.1) return 1.0 + 0.05 * Math.sin(s * 150);
        double q = (s - 0.1) / 0.9 * PLACAS;
        q -= Math.floor(q);
        return 0.9 + 0.15 * Math.pow(q, 0.7);
    }

    /** Onde fica (0 a 1) a posição s dentro da placa dela (0 = o começo, 1 = a borda saliente). */
    public static double naPlaca(double s) {
        if (s < 0.1) return 0.5;
        double q = (s - 0.1) / 0.9 * PLACAS;
        return q - Math.floor(q);
    }

    // ---------------- O corpo num instante ----------------

    /**
     * Monta o corpo inteiro neste instante.
     *
     * @param t         segundos do relógio do mundo
     * @param raio      o raio dele agora (o tamanho todo é ~2 raios)
     * @param ax        para onde ele olha/vai (não precisa ser unitário); a vertical inclina o corpo
     * @param vx        velocidade (blocos por tique): os tentáculos e a cauda se arrastam para trás
     * @param fome      0 a 1: caçando (os tentáculos saíram atrás de comida)
     * @param acorda    0 a 1: acordando
     */
    public static Corpo corpo(double t, int semente, double raio, double ax, double ay, double az, double vx, double vy, double vz,
                              double fome, double acorda) {
        return new Corpo(t, semente, raio, ax, ay, az, vx, vy, vz, fome, acorda);
    }

    public static final class Corpo {
        public final double raio, t, acorda, fome, arrasto;
        public final int semente;
        /** O alto do corpo (da cauda para o buraco negro), a frente (para onde o peito olha) e o lado. */
        public final Vec3 cima, frente, lado;
        /** Para onde ele está indo (unitário; zero = parado). */
        public final Vec3 indo;
        /** O centro do buraco negro e o raio da sombra. */
        public final Vec3 cabeca;
        public final double horizonte;
        /** A normal do disco de acreção (um pouco inclinado para a frente). */
        public final Vec3 disco;
        /** A espinha, do pescoço (0) à cauda (ESPINHA): pontos, grossura (blocos), direção, e a seção (frente e lado). */
        public final Vec3[] espinha = new Vec3[ESPINHA + 1], tangente = new Vec3[ESPINHA + 1], secF = new Vec3[ESPINHA + 1],
                secL = new Vec3[ESPINHA + 1];
        public final double[] grossura = new double[ESPINHA + 1];
        /** As patas: raiz (no corpo), ombro, cotovelo, pulso e a ponta da garra. */
        public final Vec3[][] membro = new Vec3[MEMBROS][5];
        public final double[][] grossMembro = new double[MEMBROS][5];
        /** A boca-olho no peito: o centro, para onde ela olha, o raio e o quanto está aberta (0 a 1). */
        public final Vec3 boca, bocaN;
        public final double raioBoca, abertura;

        private Pendente[] tentaculos, fios;

        Corpo(double t, int semente, double raio, double ax, double ay, double az, double vx, double vy, double vz, double fome, double acorda) {
            this.t = t;
            this.semente = semente;
            this.raio = raio;
            this.fome = limitar(fome, 0, 1);
            this.acorda = limitar(acorda, 0, 1);
            double R = raio;

            // ---- o quadro: a frente (no chão) e a inclinação do corpo ----
            double hl = Math.sqrt(ax * ax + az * az);
            double hx = hl < 1.0E-4 ? 0 : ax / hl, hz = hl < 1.0E-4 ? 1 : az / hl;
            double al = Math.sqrt(ax * ax + ay * ay + az * az);
            double sobe = al < 1.0E-6 ? 0 : limitar(ay / al, -1, 1);
            // olhando para baixo ele mergulha (o buraco negro na frente); para cima, fica de pé
            double inc = limitar(0.62 - 0.5 * sobe, 0.15, 1.1);
            inc += 0.05 * Math.sin(t * 0.29 + h(semente, 0, 9) * 6.283); // balança devagar, respirando
            inc += (0.06 - inc) * this.acorda; // acordando, ele se ergue
            double ci = Math.cos(inc), si = Math.sin(inc);
            cima = new Vec3(hx * si, ci, hz * si);
            frente = new Vec3(hx * ci, -si, hz * ci);
            lado = cima.cross(frente).normalize();

            double vl = Math.sqrt(vx * vx + vy * vy + vz * vz);
            indo = vl < 1.0E-4 ? new Vec3(0, 0, 0) : new Vec3(vx / vl, vy / vl, vz / vl);
            arrasto = limitar(vl / (0.5 + R * 0.004), 0, 1);

            // ---- a espinha ----
            double f1 = h(semente, 0, 21) * 6.283, f2 = h(semente, 0, 22) * 6.283;
            for (int k = 0; k <= ESPINHA; k++) {
                double s = (double) k / ESPINHA;
                double y = R * (TOPO - QUEDA * s);
                // um S suave: o meio um pouco para trás, a cauda se curvando para a frente
                double curva = R * (0.10 * s * s - 0.035 * Math.sin(Math.PI * s));
                double amp = Math.pow(s, 1.3);
                // uma onda lenta desce pelo corpo (ele está vivo)
                double ondaL = R * 0.045 * amp * Math.sin(t * 0.45 - s * 5.0 + f1);
                double ondaF = R * 0.03 * amp * Math.sin(t * 0.33 - s * 4.0 + f2);
                double atras = -R * 0.12 * arrasto * s * s;
                espinha[k] = cima.scale(y).add(frente.scale(curva + ondaF)).add(lado.scale(ondaL)).add(indo.scale(atras));
                grossura[k] = R * grossuraBase(s) * (1.0 + 0.035 * Math.sin(t * 0.8 - s * 6.0));
            }
            for (int k = 0; k <= ESPINHA; k++) {
                Vec3 tg = espinha[Math.min(ESPINHA, k + 1)].subtract(espinha[Math.max(0, k - 1)]);
                tg = tg.lengthSqr() < 1.0E-12 ? cima.scale(-1) : tg.normalize();
                tangente[k] = tg;
                Vec3 f = frente.subtract(tg.scale(frente.dot(tg)));
                f = f.lengthSqr() < 1.0E-9 ? perpendicular(tg) : f.normalize();
                secF[k] = f;
                secL[k] = f.cross(tg).normalize();
            }

            // ---- o buraco negro (a cabeça) ----
            horizonte = R * HORIZONTE * (1.0 + 0.5 * this.acorda);
            cabeca = cima.scale(R * CABECA).add(frente.scale(R * 0.02));
            disco = cima.scale(0.75).add(frente.scale(0.66)).normalize();

            // ---- as patas ----
            // Saem do tórax como as de uma aranha, e nenhuma toca o buraco negro (ele engoliria a pata). O primeiro par se
            // ergue e faz um arco por cima dele, um de cada lado, com as garras viradas para fora e para baixo (como no
            // quadro); o segundo sobe para os lados; os dois de baixo ficam abertos, remando devagar, e se esticam para a
            // frente quando ele caça. Acordando, todas se abrem.
            double[] sOmbro = {0.12, 0.18, 0.27, 0.35};
            double rDisco = horizonte * DISCO;
            for (int i = 0; i < MEMBROS; i++) {
                int par = i / 2;
                double ld = (i % 2 == 0) ? 1 : -1;
                int k = (int) Math.round(sOmbro[par] * ESPINHA);
                Vec3 raiz = espinha[k].add(secL[k].scale(ld * 0.8).add(secF[k].scale(-0.25)).normalize().scale(grossura[k] * 0.9));
                double lc = R * 0.08, l1 = R * (par == 0 ? 0.30 : 0.32), l2 = R * (par == 0 ? 0.28 : 0.30), lg = R * 0.12;
                double fase = h(semente, i, 3) * 6.283;
                double rema = Math.sin(t * 0.33 + fase), rema2 = Math.cos(t * 0.33 + fase);
                Vec3 coxa, pulsoAlvo, gancho, polo;
                if (par == 0) {
                    coxa = lado.scale(ld * 0.75).add(cima.scale(0.6)).add(frente.scale(-0.1)).normalize();
                    // erguidas em V dos lados do buraco negro, acima dele e longe do disco, as garras curvadas para a frente
                    pulsoAlvo = cabeca.add(cima.scale(horizonte * (2.3 + 0.25 * rema))).add(frente.scale(horizonte * (0.9 + 0.3 * rema2)))
                            .add(lado.scale(ld * horizonte * (3.1 + 0.2 * rema)));
                    gancho = frente.scale(0.75).add(cima.scale(-0.55)).add(lado.scale(-ld * 0.15)).normalize();
                    polo = lado.scale(ld * 0.9).add(cima.scale(-0.2)).add(frente.scale(-0.4));
                } else if (par == 1) {
                    coxa = lado.scale(ld * 0.85).add(cima.scale(0.45)).add(frente.scale(-0.15)).normalize();
                    Vec3 d = lado.scale(ld * 0.85).add(cima.scale(0.5 + 0.08 * rema)).add(frente.scale(0.12 + 0.12 * rema2)).normalize();
                    pulsoAlvo = raiz.add(coxa.scale(lc)).add(d.scale((l1 + l2) * 0.84));
                    gancho = d.scale(0.4).add(cima.scale(-0.75)).add(lado.scale(ld * 0.3)).normalize();
                    polo = cima.scale(0.85).add(frente.scale(-0.3));
                } else {
                    coxa = lado.scale(ld * 0.9).add(cima.scale(-0.15)).add(frente.scale(0.05)).normalize();
                    Vec3 r1 = frente.scale(0.35 * rema).add(cima.scale(0.2 * rema2));
                    Vec3 solta = lado.scale(ld * 0.8).add(cima.scale(par == 2 ? -0.35 : -0.6)).add(frente.scale(par == 2 ? 0.35 : 0.1)).add(r1)
                            .normalize();
                    Vec3 caca = frente.scale(0.9).add(lado.scale(ld * 0.45)).add(cima.scale(0.05)).normalize();
                    Vec3 d = entre(solta, caca, this.fome).normalize();
                    pulsoAlvo = raiz.add(coxa.scale(lc)).add(d.scale((l1 + l2) * (0.8 + 0.12 * this.fome)));
                    gancho = d.scale(0.5).add(cima.scale(-0.6)).add(frente.scale(0.2)).normalize();
                    polo = lado.scale(ld * 0.8).add(cima.scale(0.6));
                }
                Vec3 ombro = raiz.add(coxa.scale(lc));
                if (this.acorda > 0) {
                    // acordando, ele abre todas as patas, como quem se estica depois de um sono de eras
                    Vec3 abre = lado.scale(ld).add(cima.scale(0.7 - 0.35 * par)).add(frente.scale(-0.1)).normalize();
                    Vec3 longe = ombro.add(abre.scale((l1 + l2) * 0.95));
                    pulsoAlvo = entre(pulsoAlvo, longe, this.acorda);
                    gancho = entre(gancho, abre.add(cima.scale(-0.3)).normalize(), this.acorda).normalize();
                }
                Vec3[] cp = ik(ombro, pulsoAlvo, l1, l2, polo);
                Vec3 pulso = cp[1];
                Vec3 ponta = pulso.add(gancho.scale(lg));
                // nunca dentro do buraco negro nem do disco: se chegar perto, a garra se afasta
                Vec3 db = ponta.subtract(cabeca);
                double dbl = db.length(), minimo = Math.max(horizonte * 2.2, rDisco * 0.9 * Math.sqrt(1 - Math.pow(db.normalize().dot(disco), 2)));
                if (dbl < minimo && dbl > 1.0E-6) ponta = cabeca.add(db.scale(minimo / dbl));
                membro[i][0] = raiz;
                membro[i][1] = ombro;
                membro[i][2] = cp[0];
                membro[i][3] = pulso;
                membro[i][4] = ponta;
                grossMembro[i][0] = R * 0.030;
                grossMembro[i][1] = R * 0.022;
                grossMembro[i][2] = R * 0.016;
                grossMembro[i][3] = R * 0.010;
                grossMembro[i][4] = R * 0.002;
            }

            // ---- a boca-olho no peito ----
            int kb = (int) Math.round(PEITO * ESPINHA);
            bocaN = secF[kb];
            boca = espinha[kb].add(bocaN.scale(grossura[kb] * 0.8));
            raioBoca = R * 0.088 * (1.0 + 0.2 * this.fome + 0.4 * this.acorda);
            abertura = limitar(0.35 + 0.08 * Math.sin(t * 0.6) + 0.45 * this.fome + 0.5 * this.acorda, 0, 1);
        }

        // ---------------- pontos do corpo (interpolados) ----------------

        /** O ponto da espinha em s (0 a 1), suave (Catmull-Rom). */
        public Vec3 eixo(double s) {
            double u = limitar(s, 0, 1) * ESPINHA;
            int k = Math.min((int) u, ESPINHA - 1);
            double f = u - k;
            Vec3 p0 = espinha[Math.max(0, k - 1)], p1 = espinha[k], p2 = espinha[k + 1], p3 = espinha[Math.min(ESPINHA, k + 2)];
            double f2 = f * f, f3 = f2 * f;
            double a = -0.5 * f3 + f2 - 0.5 * f, b = 1.5 * f3 - 2.5 * f2 + 1, c = -1.5 * f3 + 2 * f2 + 0.5 * f, d = 0.5 * f3 - 0.5 * f2;
            return new Vec3(p0.x * a + p1.x * b + p2.x * c + p3.x * d, p0.y * a + p1.y * b + p2.y * c + p3.y * d,
                    p0.z * a + p1.z * b + p2.z * c + p3.z * d);
        }

        /** A grossura (blocos, sem as placas) em s. */
        public double grossuraEm(double s) {
            double u = limitar(s, 0, 1) * ESPINHA;
            int k = Math.min((int) u, ESPINHA - 1);
            double f = u - k;
            return grossura[k] + (grossura[k + 1] - grossura[k]) * f;
        }

        /** A seção do corpo em s: {frente, lado, direção da espinha}. */
        public Vec3[] secao(double s) {
            double u = limitar(s, 0, 1) * ESPINHA;
            int k = Math.min((int) u, ESPINHA - 1);
            double f = u - k;
            Vec3 tg = entre(tangente[k], tangente[k + 1], f).normalize();
            Vec3 sf = entre(secF[k], secF[k + 1], f);
            sf = sf.subtract(tg.scale(sf.dot(tg)));
            sf = sf.lengthSqr() < 1.0E-9 ? perpendicular(tg) : sf.normalize();
            return new Vec3[]{sf, sf.cross(tg).normalize(), tg};
        }

        /** A direção para fora do corpo no ângulo "ang" da seção (0 = o lado, π/2 = a frente, -π/2 = as costas). */
        public static Vec3 radial(Vec3[] sec, double ang) {
            return sec[1].scale(Math.cos(ang)).add(sec[0].scale(Math.sin(ang)));
        }

        /** A seção é um pouco achatada (mais larga do que funda). */
        public static double elipse(double ang) {
            double c = Math.cos(ang), sn = Math.sin(ang) / 0.82;
            return 1.0 / Math.sqrt(c * c + sn * sn);
        }

        // ---------------- tentáculos e fios ----------------

        private Pendente pendente(int i, boolean fio) {
            Pendente[] l = fio ? fios : tentaculos;
            if (l == null) {
                l = new Pendente[fio ? FIOS : TENTACULOS];
                if (fio) fios = l;
                else tentaculos = l;
            }
            if (l[i] == null) l[i] = new Pendente(this, i, fio);
            return l[i];
        }

        /** Um ponto do tentáculo grosso i (s: 0 no corpo, 1 na ponta). */
        public Vec3 tentaculo(int i, double s) {
            return pendente(i, false).ponto(s);
        }

        public double grossTentaculo(int i, double s) {
            return pendente(i, false).grossura(s);
        }

        /** Um ponto do fio fino i. */
        public Vec3 fio(int i, double s) {
            return pendente(i, true).ponto(s);
        }

        public double grossFio(int i, double s) {
            return pendente(i, true).grossura(s);
        }

        /** Onde o tentáculo (ou fio) nasce no corpo (s da espinha). */
        public double nasce(int i, boolean fio) {
            return pendente(i, fio).sa;
        }

        // ---------------- para o servidor: o que ele toca ----------------

        /** Até onde (blocos, a partir do coração) vai o corpo com as patas e os tentáculos. */
        public double alcance() {
            return raio * 1.45;
        }

        /**
         * Um ponto (relativo ao coração) está dentro dele? O buraco negro (e a beira de dentro do disco), o corpo e as patas.
         * folga: 1 = a superfície.
         */
        public boolean dentro(double x, double y, double z, double folga) {
            double bx = x - cabeca.x, by = y - cabeca.y, bz = z - cabeca.z, rb = horizonte * 1.6 * folga;
            if (bx * bx + by * by + bz * bz < rb * rb) return true;
            if (x * x + y * y + z * z > raio * raio * 1.3) return false;
            for (int k = 0; k < ESPINHA; k++) {
                double g = Math.max(grossura[k], grossura[k + 1]) * folga;
                if (dist2(x, y, z, espinha[k], espinha[k + 1]) < g * g) return true;
            }
            for (int i = 0; i < MEMBROS; i++) {
                for (int j = 0; j < 4; j++) {
                    double g = Math.max(1.2, grossMembro[i][j] * 1.3) * folga;
                    if (dist2(x, y, z, membro[i][j], membro[i][j + 1]) < g * g) return true;
                }
            }
            return false;
        }

        /** Um ponto ao acaso dentro do corpo, das patas ou do buraco negro (u1 a u4 de 0 a 1). Relativo ao coração. */
        public Vec3 pontoDentro(double u1, double u2, double u3, double u4) {
            if (u4 < 0.12) {
                // no buraco negro
                double th = Math.acos(1 - 2 * u1), fi = u2 * Math.PI * 2, rr = horizonte * 1.5 * Math.cbrt(u3);
                return cabeca.add(new Vec3(Math.sin(th) * Math.cos(fi), Math.cos(th), Math.sin(th) * Math.sin(fi)).scale(rr));
            }
            if (u4 < 0.3) {
                // numa pata
                int i = Math.min(MEMBROS - 1, (int) (u1 * MEMBROS));
                int j = Math.min(3, (int) (u2 * 4));
                double f = (u2 * 4) - j;
                Vec3 p = entre(membro[i][j], membro[i][j + 1], f);
                double g = Math.max(1.0, grossMembro[i][j]);
                return p.add(new Vec3(u3 - 0.5, u1 * 7 % 1 - 0.5, u2 * 13 % 1 - 0.5).scale(g * 2));
            }
            double s = u1;
            Vec3[] sec = secao(s);
            double ang = u2 * Math.PI * 2;
            return eixo(s).add(radial(sec, ang).scale(grossuraEm(s) * elipse(ang) * Math.sqrt(u3)));
        }
    }

    /** Distância ao quadrado do ponto ao segmento [a, b]. */
    private static double dist2(double x, double y, double z, Vec3 a, Vec3 b) {
        double abx = b.x - a.x, aby = b.y - a.y, abz = b.z - a.z;
        double apx = x - a.x, apy = y - a.y, apz = z - a.z;
        double l2 = abx * abx + aby * aby + abz * abz;
        double f = l2 < 1.0E-12 ? 0 : limitar((apx * abx + apy * aby + apz * abz) / l2, 0, 1);
        double dx = apx - abx * f, dy = apy - aby * f, dz = apz - abz * f;
        return dx * dx + dy * dy + dz * dz;
    }

    /** Duas partes (l1, l2) de o até o alvo, com o cotovelo para o lado do polo: {cotovelo, pulso}. */
    private static Vec3[] ik(Vec3 o, Vec3 alvo, double l1, double l2, Vec3 polo) {
        Vec3 d = alvo.subtract(o);
        double dist = d.length();
        Vec3 dn = dist < 1.0E-6 ? polo.normalize() : d.scale(1.0 / dist);
        dist = limitar(dist, Math.abs(l1 - l2) * 1.05 + 1.0E-3, (l1 + l2) * 0.995);
        double cosA = limitar((l1 * l1 + dist * dist - l2 * l2) / (2 * l1 * dist), -1, 1);
        double a = l1 * cosA, hh = l1 * Math.sqrt(Math.max(0, 1 - cosA * cosA));
        Vec3 p = polo.subtract(dn.scale(polo.dot(dn)));
        p = p.lengthSqr() < 1.0E-9 ? perpendicular(dn) : p.normalize();
        return new Vec3[]{o.add(dn.scale(a)).add(p.scale(hh)), o.add(dn.scale(dist))};
    }

    /**
     * Um tentáculo (ou fio) pendurado: nasce no abdômen, sai para fora e cai (o peso, o corpo e o arrasto),
     * ondulando devagar, a ponta enrolando.
     */
    private static final class Pendente {
        final double sa, L, g0, fase, sentido, w1, w2, ondas, enrolar;
        final Vec3 p0, p1, p2, e1, e2, hd;
        final double t, fome;

        Pendente(Corpo c, int i, boolean fio) {
            int sal = fio ? 300 : 100, sem = c.semente;
            double h1 = h(sem, i, sal + 1), h2 = h(sem, i, sal + 2), h3 = h(sem, i, sal + 3), h4 = h(sem, i, sal + 4),
                    h5 = h(sem, i, sal + 5), h6 = h(sem, i, sal + 6), h7 = h(sem, i, sal + 7);
            double R = c.raio;
            // do abdômen para baixo (nada pendurado na frente da boca)
            sa = fio ? 0.62 + 0.38 * h1 : 0.58 + 0.42 * Math.sqrt(h1);
            Vec3[] sec = c.secao(sa);
            double ang = h2 * Math.PI * 2;
            Vec3 rad = Corpo.radial(sec, ang);
            p0 = c.eixo(sa).add(rad.scale(c.grossuraEm(sa) * Corpo.elipse(ang) * 0.8));
            L = R * (fio ? 0.30 + 0.36 * h3 : 0.30 + 0.38 * h3) * (0.8 + 0.4 * sa);
            g0 = R * (fio ? 0.006 + 0.004 * h7 : 0.019 + 0.016 * h7);
            Vec3 desce = new Vec3(0, -0.75, 0).subtract(c.cima.scale(0.5)).subtract(c.indo.scale(c.arrasto * (fio ? 1.5 : 1.1)))
                    .add(rad.scale((fio ? 0.6 : 0.5) + 0.5 * h4));
            hd = desce.lengthSqr() < 1.0E-9 ? new Vec3(0, -1, 0) : desce.normalize();
            Vec3 a = hd.cross(rad);
            e1 = a.lengthSqr() < 1.0E-9 ? perpendicular(hd) : a.normalize();
            e2 = hd.cross(e1).normalize();
            fase = h5 * Math.PI * 2;
            sentido = h6 < 0.5 ? 1 : -1;
            w1 = fio ? 1.7 : 1.25;
            w2 = fio ? 1.3 : 0.95;
            // o tentáculo inteiro balança devagar, como um pêndulo (cada um no seu ritmo), e se recolhe um pouco e solta
            double bal1 = Math.sin(c.t * (0.45 + 0.2 * h3) + fase), bal2 = Math.cos(c.t * (0.37 + 0.15 * h4) + fase * 1.3);
            Vec3 balanco = e1.scale(bal1 * L * 0.2).add(e2.scale(bal2 * L * 0.16));
            double recolhe = 1.0 - 0.08 * (0.5 + 0.5 * Math.sin(c.t * 0.6 + fase * 2.1));
            Vec3 d0 = rad.scale(0.85).add(hd.scale(0.35)).normalize();
            p1 = p0.add(d0.scale(L * 0.32)).add(balanco.scale(0.35));
            p2 = p0.add(d0.scale(L * 0.12)).add(hd.scale(L * 0.92 * recolhe)).add(balanco);
            ondas = L * (fio ? 0.15 : 0.12) * (1.0 + 0.6 * c.fome);
            enrolar = fio ? 6.5 : 4.5;
            t = c.t;
            fome = c.fome;
        }

        Vec3 ponto(double s) {
            double a = 1 - s;
            double b0 = a * a, b1 = 2 * a * s, b2 = s * s;
            double x = p0.x * b0 + p1.x * b1 + p2.x * b2, y = p0.y * b0 + p1.y * b1 + p2.y * b2, z = p0.z * b0 + p1.z * b1 + p2.z * b2;
            double amp = ondas * Math.pow(s, 1.2);
            // curvas em S que descem pelo tentáculo (ele está vivo)
            double o1 = Math.sin(s * 5.2 - t * w1 + fase) * amp, o2 = Math.cos(s * 3.7 - t * w2 + fase * 1.7) * amp * 0.85;
            x += e1.x * o1 + e2.x * o2;
            y += e1.y * o1 + e2.y * o2;
            z += e1.z * o1 + e2.z * o2;
            if (s > 0.72) {
                // a ponta enrola
                double q = (s - 0.72) / 0.28, ang = q * enrolar * sentido * (0.75 + 0.35 * Math.sin(t * 0.9 + fase)) + Math.sin(t * 1.3 + fase) * 0.9;
                double rr = L * 0.085 * q, c1 = (Math.cos(ang) - 1) * rr, c2 = Math.sin(ang) * rr, sobe = -L * 0.08 * q * q;
                x += e1.x * c1 + e2.x * c2 + hd.x * sobe;
                y += e1.y * c1 + e2.y * c2 + hd.y * sobe;
                z += e1.z * c1 + e2.z * c2 + hd.z * sobe;
            }
            return new Vec3(x, y, z);
        }

        double grossura(double s) {
            // grosso na raiz, afinando depressa e depois devagar até a ponta (como um tentáculo de verdade)
            // e uma onda de engrossar desce por ele (peristaltismo: parece que engole)
            return Math.max(0.12, g0 * (0.1 + 0.9 * Math.pow(1.0 - s, 1.4)) * (1.0 + 0.13 * Math.sin(s * 14 - t * 2.6 + fase)));
        }
    }
}
