package com.onipotencia.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.onipotencia.FormaAzathoth;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * O desenho do Filho de Azathoth (a geometria, quadro a quadro, sem modelo nem textura), como no quadro:
 *
 * - Embaixo, no lugar das pernas, oito tentáculos enormes e anelados saindo de uma massa escura: descem, se arrastam
 *   pelo chão e erguem a ponta enrolada em gancho (andando, eles se levantam e pisam um de cada vez).
 * - O tronco magro, de pé, cintura fina e peito largo, escuro, com as costelas à mostra e brasas acesas na espinha.
 * - Quatro braços ossudos: os de cima erguidos (um de punho fechado), os de baixo abertos para os lados, de dedos
 *   compridos.
 * - A cabeça comprida, com a boca em fenda acesa na frente e uma coroa de tentáculos pequenos em volta, termina num
 *   tentáculo que sobe e se enrola lá em cima.
 * - Tentáculos grandes saindo das costas, em arco.
 * - A luz vem de cima e do fogo do chão (a parte de baixo fica alaranjada).
 *
 * Tudo em blocos, com os pés na origem e ele olhando para +z (a matriz já está no lugar e virada).
 */
public final class DesenhoFilho {
    private DesenhoFilho() {}

    /**
     * O que o desenho precisa neste quadro.
     *
     * @param t       segundos (o relógio dele)
     * @param passo   onde o andar está (WalkAnimationState.position)
     * @param andando 0 a 1: o quanto ele está andando
     * @param acao    o poder de agora (FilhoAzathoth.NADA, GOLPE, RAIO...)
     * @param fase    0 a 1: em que ponto do poder
     * @param alvo    para onde o poder vai (relativo aos pés, já virado), ou null
     * @param cam     a câmera (relativa aos pés, já virada)
     * @param claro   0 a 1: a luz do lugar
     * @param dano    0 a 1: acabou de levar dano (fica vermelho)
     * @param morte   0 a 1: morrendo
     * @param perto   detalhe alto
     */
    public record Estado(double t, double passo, double andando, int acao, double fase, Vec3 alvo, Vec3 cam, double claro, double dano,
                         double morte, boolean perto) {}

    public static final int GOLPE = 1, RAIO = 2, EXPLOSAO = 3, RUGIDO = 4, AGARRAR = 5, ESPINHOS = 6;

    private static final int PELE = 0x161416, PELE2 = 0x26221F, CRISTA = 0x55504A, OSSO = 0x4E4842, NERVO = 0x1E1A1B, UNHA = 0x8A8076,
            DENTE = 0xE6DED0, FENDA = 0x080404;

    // =====================================================================
    // A luz
    // =====================================================================

    private static final Vec3 SOL = new Vec3(0.35, 0.82, 0.45).normalize();

    private static int luz(Estado e, int cor, Vec3 p, Vec3 n) {
        double key = Math.max(0, n.dot(SOL));
        double vx = e.cam().x - p.x, vy = e.cam().y - p.y, vz = e.cam().z - p.z;
        double vl = Math.sqrt(vx * vx + vy * vy + vz * vz);
        double borda = vl < 1.0E-6 ? 0 : Math.pow(1.0 - Math.abs((n.x * vx + n.y * vy + n.z * vz) / vl), 3.0);
        // o fogo do chão: forte embaixo, acendendo o lado de baixo
        double fogo = Math.max(0, 0.45 - n.y * 0.55) * Math.exp(-Math.max(0, p.y) / 2.6) * (1.0 - e.morte());
        double k = (0.3 + 0.85 * key) * (0.35 + 0.65 * e.claro());
        int r = (int) (((cor >> 16) & 255) * k + borda * 30 + fogo * 175 + e.dano() * 110);
        int g = (int) (((cor >> 8) & 255) * k + borda * 38 + fogo * 62);
        int b = (int) ((cor & 255) * k + borda * 50 + fogo * 16);
        return (Mth.clamp(r, 0, 255) << 16) | (Mth.clamp(g, 0, 255) << 8) | Mth.clamp(b, 0, 255);
    }

    private static int misturar(int a, int b, double f) {
        f = Mth.clamp(f, 0.0, 1.0);
        int r = (int) Mth.lerp(f, (a >> 16) & 255, (b >> 16) & 255);
        int g = (int) Mth.lerp(f, (a >> 8) & 255, (b >> 8) & 255);
        int bb = (int) Mth.lerp(f, a & 255, b & 255);
        return (r << 16) | (g << 8) | bb;
    }

    private static double h(int a, int b) {
        return FormaAzathoth.h(0x5EED, a, b);
    }

    // =====================================================================
    // O corpo inteiro (passe sólido)
    // =====================================================================

    /** O esqueleto deste quadro (tudo o que os dois passes usam). */
    private static final class Pose {
        final Estado e;
        final double afunda;
        Vec3 ombroCima[] = new Vec3[2], ombroBaixo[] = new Vec3[2];
        Vec3[][] braco = new Vec3[4][3];
        double[] fecha = new double[4];
        Vec3 cabeca, nuca, boca;
        double inclinaCabeca;

        Pose(Estado e) {
            this.e = e;
            this.afunda = e.morte() * e.morte() * 7.0;
        }
    }

    public static void solido(Matrix4f m, VertexConsumer vc, Estado e) {
        Pose p = pose(e);
        massa(m, vc, p);
        for (int i = 0; i < 8; i++) tentaculoDeBaixo(m, vc, p, i);
        tronco(m, vc, p);
        costelas(m, vc, p);
        for (int i = 0; i < 4; i++) braco(m, vc, p, i);
        cabeca(m, vc, p);
        for (int i = 0; i < 12; i++) coroa(m, vc, p, i);
        for (int i = 0; i < 4; i++) tentaculoDasCostas(m, vc, p, i);
    }

    // ---------------- O esqueleto (onde ficam as mãos e a cabeça) ----------------

    private static Pose pose(Estado e) {
        Pose p = new Pose(e);
        double t = e.t(), f = e.fase();
        int a = e.acao();
        double respira = Math.sin(t * 1.1);
        double sobe = -p.afunda;
        // o rugido joga a cabeça para trás; os outros poderes, para a frente
        p.inclinaCabeca = a == RUGIDO ? -0.5 * sino(f, 0.15, 0.85) : 0.12 * Math.sin(t * 0.5);
        p.nuca = new Vec3(0, 10.3 + sobe + 0.05 * respira, 0.15);
        p.cabeca = p.nuca.add(0, 0.7, 0.2 + 0.4 * p.inclinaCabeca);
        p.ombroCima[0] = new Vec3(2.05, 9.35 + sobe + 0.06 * respira, 0.0);
        p.ombroCima[1] = new Vec3(-2.05, 9.35 + sobe + 0.06 * respira, 0.0);
        p.ombroBaixo[0] = new Vec3(1.65, 7.55 + sobe, 0.15);
        p.ombroBaixo[1] = new Vec3(-1.65, 7.55 + sobe, 0.15);
        // as mãos: paradas (como no quadro), e o que cada poder faz com elas
        double bal = Math.sin(t * 0.7), bal2 = Math.cos(t * 0.55);
        Vec3[] mao = {
                new Vec3(3.4 + 0.15 * bal, 13.1 + sobe + 0.2 * bal2, 0.6),   // de cima, punho erguido
                new Vec3(-3.9 - 0.2 * bal2, 11.6 + sobe + 0.25 * bal, 1.4),  // de cima, garra aberta
                new Vec3(4.6 + 0.2 * bal2, 7.4 + sobe + 0.2 * bal, 2.2),     // de baixo, aberta
                new Vec3(-4.6 - 0.2 * bal, 7.2 + sobe + 0.2 * bal2, 2.4)};   // de baixo, aberta
        double[] fecha = {1.0, 0.45, 0.25, 0.3};
        Vec3 alvo = e.alvo() == null ? new Vec3(0, 1, 12) : e.alvo();
        Vec3 paraAlvo = alvo.subtract(0, 8, 0).normalize();
        switch (a) {
            case RAIO -> {
                // os dois braços de cima sobem retos, as mãos se abrem (o raio sai delas)
                double k = sino(f, 0.2, 0.9);
                mao[0] = entre(mao[0], new Vec3(2.6, 14.8 + sobe, 0.6), k);
                mao[1] = entre(mao[1], new Vec3(-2.6, 14.8 + sobe, 0.6), k);
                fecha[0] = Mth.lerp(k, 1.0, 0.15);
                fecha[1] = Mth.lerp(k, 0.45, 0.15);
            }
            case EXPLOSAO -> {
                // os de baixo empurram para o alvo
                double k = sino(f, 0.25, 0.85);
                Vec3 frente = paraAlvo.scale(4.6);
                mao[2] = entre(mao[2], new Vec3(1.4, 7.8 + sobe, 0.4).add(frente), k);
                mao[3] = entre(mao[3], new Vec3(-1.4, 7.8 + sobe, 0.4).add(frente), k);
                fecha[2] = Mth.lerp(k, 0.25, 0.0);
                fecha[3] = Mth.lerp(k, 0.3, 0.0);
            }
            case RUGIDO -> {
                // todos os braços se abrem
                double k = sino(f, 0.15, 0.85);
                mao[0] = entre(mao[0], new Vec3(5.0, 12.0 + sobe, -0.5), k);
                mao[1] = entre(mao[1], new Vec3(-5.0, 12.0 + sobe, -0.5), k);
                mao[2] = entre(mao[2], new Vec3(5.2, 7.0 + sobe, -0.3), k);
                mao[3] = entre(mao[3], new Vec3(-5.2, 7.0 + sobe, -0.3), k);
                for (int i = 0; i < 4; i++) fecha[i] = Mth.lerp(k, fecha[i], 0.0);
            }
            case ESPINHOS -> {
                // os de cima sobem e descem no chão
                double sobeK = sino(f, 0.0, 0.5), desce = Mth.clamp((f - 0.4) / 0.2, 0, 1) * (1 - Mth.clamp((f - 0.8) / 0.2, 0, 1));
                Vec3 chao0 = new Vec3(2.2, 1.0, 4.2), chao1 = new Vec3(-2.2, 1.0, 4.2);
                mao[0] = entre(entre(mao[0], new Vec3(3.0, 15.0 + sobe, 0.5), sobeK), chao0, desce);
                mao[1] = entre(entre(mao[1], new Vec3(-3.0, 15.0 + sobe, 0.5), sobeK), chao1, desce);
                fecha[0] = 1.0;
                fecha[1] = 1.0;
            }
            case GOLPE -> {
                // o braço de baixo varre para a frente
                double k = sino(f, 0.2, 0.75);
                mao[2] = entre(mao[2], new Vec3(-1.0, 6.0 + sobe, 5.0), k);
                fecha[2] = Mth.lerp(k, 0.25, 0.9);
            }
            default -> {
            }
        }
        Vec3[] ombro = {p.ombroCima[0], p.ombroCima[1], p.ombroBaixo[0], p.ombroBaixo[1]};
        for (int i = 0; i < 4; i++) {
            double l1 = i < 2 ? 2.8 : 2.6, l2 = i < 2 ? 2.7 : 2.5;
            Vec3 lado = new Vec3(ombro[i].x > 0 ? 1 : -1, 0, 0);
            Vec3 polo = lado.scale(1.0).add(0, -0.6, -0.8);
            Vec3[] cp = ik(ombro[i], mao[i], l1, l2, polo);
            p.braco[i][0] = ombro[i];
            p.braco[i][1] = cp[0];
            p.braco[i][2] = cp[1];
            p.fecha[i] = fecha[i];
        }
        p.boca = p.cabeca.add(0, 0.25, 0.86);
        return p;
    }

    /** 0 subindo de a a b... um "sino": sobe até o meio e desce até o fim (suave). */
    private static double sino(double f, double a, double b) {
        if (f <= a || f >= b) return 0;
        double x = (f - a) / (b - a);
        return Math.sin(Math.PI * x) > 0 ? Math.min(1.0, Math.sin(Math.PI * x) * 1.6) : 0;
    }

    private static Vec3 entre(Vec3 a, Vec3 b, double f) {
        return new Vec3(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f, a.z + (b.z - a.z) * f);
    }

    // ---------------- A massa de baixo (onde os tentáculos nascem) ----------------

    private static void massa(Matrix4f m, VertexConsumer vc, Pose p) {
        Estado e = p.e;
        int lat = e.perto() ? 14 : 8, lon = lat * 2;
        Vec3 c = new Vec3(0, 2.6 - p.afunda, 0);
        Vec3[][] pt = new Vec3[lat + 1][lon + 1];
        int[][] cor = new int[lat + 1][lon + 1];
        for (int i = 0; i <= lat; i++) {
            double teta = Math.PI * i / lat, st = Math.sin(teta), ct = Math.cos(teta);
            for (int j = 0; j <= lon; j++) {
                double fi = 2 * Math.PI * j / lon;
                Vec3 n = new Vec3(st * Math.cos(fi), ct, st * Math.sin(fi));
                double ru = 1.0 + 0.16 * FormaAzathoth.perlin(n.x * 2.2, n.y * 2.2 + e.t() * 0.2, n.z * 2.2) + 0.06 * Math.sin(fi * 8);
                pt[i][j] = c.add(n.x * 2.3 * ru, n.y * 1.7 * ru, n.z * 2.1 * ru);
                cor[i][j] = luz(e, misturar(PELE, PELE2, 0.5 + 0.5 * Math.sin(fi * 8 + teta * 3)), pt[i][j], n);
            }
        }
        malha(m, vc, pt, cor);
    }

    // ---------------- Os tentáculos de baixo ----------------

    private static void tentaculoDeBaixo(Matrix4f m, VertexConsumer vc, Pose p, int i) {
        Estado e = p.e;
        double t = e.t();
        double ang = (i + 0.5) / 8.0 * Math.PI * 2 + 0.12 * Math.sin(t * 0.3 + i);
        Vec3 fora = new Vec3(Math.sin(ang), 0, Math.cos(ang));
        Vec3 raiz = new Vec3(0, 2.5 - p.afunda, 0).add(fora.scale(1.5));
        boolean grande = i % 2 == 0;
        double comp = (grande ? 12.5 : 10.0) * (0.92 + 0.16 * h(i, 1));
        double r0 = grande ? 1.25 : 0.95;
        int seg = e.perto() ? 40 : 22;
        // pisando: cada um se levanta na sua vez
        double pisa = e.andando() * Math.max(0, Math.sin(e.passo() * 0.6 + i * Math.PI / 4));
        // agarrar: o tentáculo da frente vai até o alvo
        boolean agarra = e.acao() == AGARRAR && i == 0 && e.alvo() != null;
        double estica = agarra ? sino(e.fase(), 0.1, 0.8) : 0;
        Vec3 eixo = fora.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 d = fora.scale(Math.cos(-0.75)).add(0, Math.sin(-0.75), 0);
        Vec3[] pts = new Vec3[seg + 1];
        double[] gr = new double[seg + 1];
        int[] cor = new int[seg + 1];
        Vec3 pos = raiz;
        double ds = comp / seg;
        for (int k = 0; k <= seg; k++) {
            double s = (double) k / seg;
            double r = r0 * (1.0 - 0.97 * Math.pow(s, 0.8)) + 0.02;
            // os anéis: um calombo a cada meio bloco
            double anel = Math.pow(Math.abs(Math.sin(s * comp * Math.PI / 0.55)), 6);
            gr[k] = r * (1.0 + 0.14 * anel);
            cor[k] = misturar(misturar(PELE, PELE2, 0.4 + 0.3 * Math.sin(s * 9 + i)), CRISTA, anel * 0.4);
            Vec3 q = pos;
            // levantado ao pisar (o meio do tentáculo)
            q = q.add(0, pisa * 1.6 * Math.sin(Math.PI * Mth.clamp((s - 0.15) / 0.6, 0, 1)), 0);
            if (estica > 0) {
                Vec3 reta = raiz.add(e.alvo().subtract(raiz).scale(s));
                q = entre(q, reta, estica * Math.min(1, s * 3));
            }
            // nunca abaixo do chão
            if (q.y < gr[k] - p.afunda * 0.3) q = new Vec3(q.x, gr[k] - p.afunda * 0.3, q.z);
            pts[k] = q;
            // a curvatura: desce e deita no chão, se arrasta, e a ponta sobe e enrola em gancho
            double kap = s < 0.18 ? 0.26 : (s < 0.42 ? 0.0 : 0.12 + 1.15 * Math.pow((s - 0.42) / 0.58, 1.3));
            kap *= 1.0 + 0.25 * Math.sin(t * 0.9 + i * 1.7);
            Vec3 ladoA = new Vec3(0, 1, 0);
            double serpente = 0.22 * Math.sin(s * 7.0 - t * 1.6 + i * 1.3) * (0.4 + s);
            d = girar(d, eixo, kap * ds);
            d = girar(d, ladoA, serpente * ds);
            eixo = girar(eixo, ladoA, serpente * ds);
            pos = pos.add(d.scale(ds));
        }
        tubo(m, vc, e, pts, gr, cor, e.perto() ? 14 : 8);
    }

    // ---------------- O tronco ----------------

    /** O tronco é uma pilha de anéis: a altura, a largura (x), a fundura (z) e o quanto vai para a frente. */
    private static final double[][] TRONCO = {
            {3.4, 1.7, 1.5, 0.0}, {4.4, 1.25, 1.05, 0.05}, {5.3, 1.05, 0.9, 0.1}, {6.2, 1.25, 0.95, 0.15}, {7.2, 1.6, 1.08, 0.2},
            {8.2, 1.85, 1.15, 0.2}, {9.0, 2.15, 1.12, 0.12}, {9.6, 1.95, 1.0, 0.08}, {10.1, 0.95, 0.75, 0.12}, {10.6, 0.6, 0.55, 0.18}};

    private static double[] troncoEm(double y) {
        if (y <= TRONCO[0][0]) return TRONCO[0];
        for (int i = 1; i < TRONCO.length; i++) {
            if (y <= TRONCO[i][0]) {
                double f = (y - TRONCO[i - 1][0]) / (TRONCO[i][0] - TRONCO[i - 1][0]);
                f = f * f * (3 - 2 * f);
                double[] a = TRONCO[i - 1], b = TRONCO[i];
                return new double[]{y, Mth.lerp(f, a[1], b[1]), Mth.lerp(f, a[2], b[2]), Mth.lerp(f, a[3], b[3])};
            }
        }
        return TRONCO[TRONCO.length - 1];
    }

    /** Um ponto da pele do tronco: a altura y (sem o afundar), o ângulo (0 = o lado esquerdo, π/2 = a frente). */
    private static Vec3 pele(Pose p, double y, double ang, double fora) {
        double[] s = troncoEm(y);
        double respira = 1.0 + 0.03 * Math.sin(p.e.t() * 1.1) * Mth.clamp((y - 6) / 3, 0, 1);
        double ru = 1.0 + 0.05 * Math.sin(ang * 9 + y * 1.7) + 0.04 * FormaAzathoth.perlin(ang * 2, y * 0.9, 3.3);
        return new Vec3(Math.cos(ang) * (s[1] * respira * ru + fora), y - p.afunda, s[3] + Math.sin(ang) * (s[2] * respira * ru + fora));
    }

    private static void tronco(Matrix4f m, VertexConsumer vc, Pose p) {
        Estado e = p.e;
        int aneis = e.perto() ? 40 : 18, volta = e.perto() ? 32 : 18;
        Vec3[][] pt = new Vec3[aneis + 1][volta + 1];
        int[][] cor = new int[aneis + 1][volta + 1];
        for (int i = 0; i <= aneis; i++) {
            double y = TRONCO[0][0] + (TRONCO[TRONCO.length - 1][0] - TRONCO[0][0]) * i / aneis;
            for (int j = 0; j <= volta; j++) {
                double ang = 2 * Math.PI * j / volta;
                pt[i][j] = pele(p, y, ang, 0);
            }
        }
        for (int i = 0; i <= aneis; i++) {
            for (int j = 0; j <= volta; j++) {
                Vec3 a = pt[Math.min(aneis, i + 1)][j].subtract(pt[Math.max(0, i - 1)][j]);
                Vec3 b = pt[i][(j + 1) % volta].subtract(pt[i][(j - 1 + volta) % volta]);
                Vec3 n = b.cross(a).normalize();
                double ang = 2 * Math.PI * j / volta;
                // fibras: listras escuras e claras na vertical (os músculos secos)
                double fibra = 0.5 + 0.5 * Math.sin(ang * 14 + Math.sin(i * 0.7) * 0.8);
                cor[i][j] = luz(e, misturar(PELE, PELE2, fibra * 0.8), pt[i][j], n);
            }
        }
        malha(m, vc, pt, cor);
    }

    /** As costelas: arcos finos de osso escuro do esterno até os lados, e a espinha de nós na frente. */
    private static void costelas(Matrix4f m, VertexConsumer vc, Pose p) {
        Estado e = p.e;
        int seg = e.perto() ? 12 : 6;
        for (int j = 0; j < 6; j++) {
            double y0 = 6.7 + j * 0.45;
            for (int lado = -1; lado <= 1; lado += 2) {
                Vec3[] pts = new Vec3[seg + 1];
                double[] gr = new double[seg + 1];
                int[] cor = new int[seg + 1];
                for (int k = 0; k <= seg; k++) {
                    double s = (double) k / seg;
                    double ang = Math.PI / 2 - lado * (0.16 + 1.25 * s);
                    double y = y0 - 0.55 * s * s;
                    pts[k] = pele(p, y, ang, 0.06);
                    gr[k] = 0.1 * (1.0 - 0.4 * s);
                    cor[k] = misturar(OSSO, NERVO, 0.2 + s * 0.6);
                }
                tubo(m, vc, e, pts, gr, cor, 6);
            }
        }
        // a espinha da frente: nós de osso no meio do peito
        for (int j = 0; j < 9; j++) {
            double y = 5.2 + j * 0.5;
            esfera(m, vc, e, pele(p, y, Math.PI / 2, 0.02), 0.17 - j * 0.008, e.perto() ? 5 : 3, NERVO);
        }
    }

    // ---------------- Os braços ----------------

    private static void braco(Matrix4f m, VertexConsumer vc, Pose p, int i) {
        Estado e = p.e;
        Vec3[] j = p.braco[i];
        double r0 = i < 2 ? 0.5 : 0.42;
        int seg = e.perto() ? 8 : 4, volta = e.perto() ? 10 : 6;
        double[][] grossura = {{r0 * 1.1, r0 * 0.75}, {r0 * 0.8, r0 * 0.55}};
        for (int o = 0; o < 2; o++) {
            Vec3[] pts = new Vec3[seg + 1];
            double[] gr = new double[seg + 1];
            int[] cor = new int[seg + 1];
            for (int k = 0; k <= seg; k++) {
                double s = (double) k / seg;
                pts[k] = entre(j[o], j[o + 1], s);
                // magro no meio, os nós grossos nas juntas
                double no = Math.pow(1 - s, 8) * 0.35 + Math.pow(s, 8) * 0.4;
                gr[k] = Mth.lerp(s, grossura[o][0], grossura[o][1]) * (0.82 + no);
                cor[k] = misturar(PELE2, OSSO, no * 0.9 + 0.12 * Math.sin(s * 11));
            }
            tubo(m, vc, e, pts, gr, cor, volta);
            // os tendões: dois fios por fora do osso (o braço é seco, só pele e tendão)
            if (e.perto()) {
                Vec3 eixo = j[o + 1].subtract(j[o]).normalize();
                Vec3 a = FormaAzathoth.perpendicular(eixo), b = eixo.cross(a);
                for (int t = 0; t < 2; t++) {
                    Vec3 off = (t == 0 ? a : b).scale(grossura[o][0] * 0.75);
                    Vec3[] tp = new Vec3[seg + 1];
                    double[] tg = new double[seg + 1];
                    int[] tc = new int[seg + 1];
                    for (int k = 0; k <= seg; k++) {
                        double s = (double) k / seg;
                        tp[k] = entre(j[o], j[o + 1], s).add(off.scale(Math.sin(Math.PI * s) * 1.1 + 0.2));
                        tg[k] = 0.09 * (1 - 0.3 * s);
                        tc[k] = NERVO;
                    }
                    tubo(m, vc, e, tp, tg, tc, 5);
                }
            }
        }
        mao(m, vc, p, i);
    }

    /** A mão: a palma e quatro dedos compridos de três ossos (mais o polegar), mais ou menos fechados. */
    private static void mao(Matrix4f m, VertexConsumer vc, Pose p, int i) {
        Estado e = p.e;
        Vec3 pulso = p.braco[i][2];
        Vec3 frente = pulso.subtract(p.braco[i][1]).normalize();
        Vec3 lado = FormaAzathoth.perpendicular(frente);
        Vec3 lado2 = frente.cross(lado).normalize();
        Vec3 palma = pulso.add(frente.scale(0.4));
        esfera(m, vc, e, palma, 0.38, e.perto() ? 6 : 3, PELE2);
        double fecha = p.fecha[i];
        int seg = e.perto() ? 3 : 2;
        for (int d = 0; d < 5; d++) {
            boolean polegar = d == 4;
            double abre = polegar ? -1.1 : (d - 1.5) * 0.28;
            Vec3 dir = frente.scale(Math.cos(abre)).add(lado.scale(Math.sin(abre))).normalize();
            Vec3 dobra = dir.cross(lado2).normalize();
            Vec3 pos = palma.add(dir.scale(0.3)).add(lado.scale(polegar ? -0.25 : 0));
            double comp = polegar ? 0.45 : 0.62 + 0.08 * (1.5 - Math.abs(d - 1.5));
            Vec3[] pts = new Vec3[seg * 3 + 1];
            double[] gr = new double[pts.length];
            int[] cor = new int[pts.length];
            int k = 0;
            pts[k] = pos;
            gr[k] = 0.12;
            cor[k++] = PELE2;
            for (int f = 0; f < 3; f++) {
                dir = girar(dir, dobra, (0.2 + 1.0 * fecha) * (polegar ? 0.6 : 1.0));
                for (int q = 1; q <= seg; q++) {
                    pos = pos.add(dir.scale(comp / seg));
                    double s = (f * seg + q) / (3.0 * seg);
                    pts[k] = pos;
                    gr[k] = 0.11 * (1.0 - 0.65 * s);
                    cor[k++] = misturar(PELE2, UNHA, s > 0.8 ? 1 : s * 0.4);
                }
            }
            tubo(m, vc, e, pts, gr, cor, 5);
        }
    }

    // ---------------- A cabeça, a boca e o tentáculo de cima ----------------

    private static void cabeca(Matrix4f m, VertexConsumer vc, Pose p) {
        Estado e = p.e;
        // a cabeça: comprida, mais larga na altura da boca, afinando para cima até virar o tentáculo
        int aneis = e.perto() ? 16 : 8, volta = e.perto() ? 20 : 12;
        double[][] perfil = {{0.0, 0.55}, {0.4, 0.78}, {0.95, 0.88}, {1.5, 0.74}, {2.1, 0.52}, {2.5, 0.42}};
        Vec3 base = p.nuca;
        Vec3 sobe = new Vec3(0, Math.cos(p.inclinaCabeca), Math.sin(p.inclinaCabeca)).normalize();
        Vec3[][] pt = new Vec3[aneis + 1][volta + 1];
        int[][] cor = new int[aneis + 1][volta + 1];
        for (int i = 0; i <= aneis; i++) {
            double h = 2.5 * i / aneis;
            double r = 0.5;
            for (int k = 1; k < perfil.length; k++) {
                if (h <= perfil[k][0]) {
                    double f = (h - perfil[k - 1][0]) / (perfil[k][0] - perfil[k - 1][0]);
                    r = Mth.lerp(f, perfil[k - 1][1], perfil[k][1]);
                    break;
                }
            }
            Vec3 c = base.add(sobe.scale(h)).add(0, 0, 0.12 * Math.sin(h * 1.2));
            for (int j = 0; j <= volta; j++) {
                double ang = 2 * Math.PI * j / volta;
                Vec3 n = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                double ru = 1.0 + 0.06 * Math.sin(ang * 6 + h * 4);
                pt[i][j] = c.add(n.scale(r * ru * (Math.sin(ang) > 0 ? 1.05 : 0.95)));
                cor[i][j] = luz(e, misturar(PELE, PELE2, 0.5 + 0.5 * Math.sin(ang * 6 + h * 4)), pt[i][j], n);
            }
        }
        malha(m, vc, pt, cor);
        // a boca: uma fenda funda e escura na frente, com dentes finos nas bordas
        Vec3 bc = base.add(sobe.scale(1.05)).add(0, 0, 0.86);
        double alto = 0.62 + (e.acao() == RUGIDO ? 0.35 * sino(e.fase(), 0.15, 0.85) : 0), largo = 0.16 + (e.acao() == RUGIDO ? 0.12 : 0);
        elipse(m, vc, bc, new Vec3(1, 0, 0), sobe, largo, alto, FENDA, 0x2A0E08);
        int dentes = e.perto() ? 7 : 3;
        for (int k = 0; k < dentes; k++) {
            double y = -alto * 0.8 + alto * 1.6 * (k + 0.5) / dentes;
            for (int lado = -1; lado <= 1; lado += 2) {
                double w = largo * Math.sqrt(Math.max(0, 1 - (y / alto) * (y / alto)));
                Vec3 b0 = bc.add(sobe.scale(y)).add(lado * w, 0, 0.02);
                dente(m, vc, e, b0, new Vec3(-lado, 0, 0.5).normalize(), w * 1.1 + 0.05, 0.035, OSSO, DENTE);
            }
        }
        // o tentáculo que sai do alto da cabeça, sobe e se enrola lá em cima
        Vec3 topo = base.add(sobe.scale(2.45));
        int seg = e.perto() ? 34 : 16;
        double comp = 9.5;
        Vec3 d = sobe;
        Vec3 eixo = new Vec3(-0.6, 0, 0.8).normalize();
        double t = e.t();
        Vec3[] pts = new Vec3[seg + 1];
        double[] gr = new double[seg + 1];
        int[] cor2 = new int[seg + 1];
        Vec3 pos = topo;
        for (int k = 0; k <= seg; k++) {
            double s = (double) k / seg;
            double anel = Math.pow(Math.abs(Math.sin(s * comp * Math.PI / 0.4)), 6);
            pts[k] = pos;
            gr[k] = (0.45 * (1.0 - 0.93 * s) + 0.02) * (1.0 + 0.1 * anel);
            cor2[k] = misturar(misturar(PELE, PELE2, 0.5), CRISTA, anel * 0.4);
            double kap = s < 0.45 ? 0.04 * Math.sin(t * 0.5) : 1.15 * Math.pow((s - 0.45) / 0.55, 1.1) * (1 + 0.15 * Math.sin(t * 0.7));
            d = girar(d, eixo, kap * comp / seg);
            d = girar(d, new Vec3(0, 1, 0), 0.25 * Math.sin(t * 0.4) * comp / seg);
            pos = pos.add(d.scale(comp / seg));
        }
        tubo(m, vc, e, pts, gr, cor2, e.perto() ? 10 : 6);
    }

    /** A coroa: tentáculos pequenos em volta da base da cabeça, abrindo para fora e enrolando a ponta para cima. */
    private static void coroa(Matrix4f m, VertexConsumer vc, Pose p, int i) {
        Estado e = p.e;
        double t = e.t();
        double ang = (i + 0.5) / 12.0 * Math.PI * 2;
        if (Math.abs(Math.sin(ang) - 1) < 0.12) return; // não tapa a boca
        Vec3 fora = new Vec3(Math.cos(ang), 0, Math.sin(ang));
        Vec3 raiz = p.nuca.add(0, 0.35, 0.15).add(fora.scale(0.65));
        double abre = e.acao() == RUGIDO ? 0.6 * sino(e.fase(), 0.15, 0.85) : 0;
        Vec3 d = fora.scale(0.75 + abre).add(0, 0.55 - abre * 0.5, 0).normalize();
        Vec3 eixo = new Vec3(0, 1, 0).cross(fora).normalize();
        double comp = 1.8 + 1.6 * h(i, 7);
        int seg = e.perto() ? 10 : 5;
        Vec3[] pts = new Vec3[seg + 1];
        double[] gr = new double[seg + 1];
        int[] cor = new int[seg + 1];
        Vec3 pos = raiz;
        for (int k = 0; k <= seg; k++) {
            double s = (double) k / seg;
            pts[k] = pos;
            gr[k] = 0.16 * (1 - 0.8 * s) + 0.02;
            cor[k] = misturar(PELE2, CRISTA, s * 0.3);
            double kap = (0.15 + 0.75 * s) * (1 + 0.3 * Math.sin(t * 1.3 + i));
            d = girar(d, eixo, kap * comp / seg);
            pos = pos.add(d.scale(comp / seg));
        }
        tubo(m, vc, e, pts, gr, cor, 5);
    }

    // ---------------- Os tentáculos das costas ----------------

    private static void tentaculoDasCostas(Matrix4f m, VertexConsumer vc, Pose p, int i) {
        Estado e = p.e;
        double t = e.t();
        double lado = i % 2 == 0 ? 1 : -1;
        boolean alto = i < 2;
        Vec3 raiz = new Vec3(lado * (alto ? 1.3 : 0.8), (alto ? 9.0 : 7.6) - p.afunda, -0.75);
        Vec3 d = new Vec3(lado * (alto ? 0.55 : 0.85), alto ? 0.8 : 0.35, -0.45).normalize();
        Vec3 eixo = new Vec3(0, 1, 0).cross(d).normalize();
        double comp = alto ? 11.5 : 9.0;
        double r0 = alto ? 0.62 : 0.5;
        // o golpe: o tentáculo de cima da direita se ergue e desce no alvo
        boolean golpe = e.acao() == GOLPE && i == 1;
        double ergue = golpe ? sino(e.fase(), 0.0, 0.55) : 0, desce = golpe ? sino(e.fase(), 0.45, 0.85) : 0;
        int seg = e.perto() ? 36 : 18;
        Vec3[] pts = new Vec3[seg + 1];
        double[] gr = new double[seg + 1];
        int[] cor = new int[seg + 1];
        Vec3 pos = raiz;
        double ds = comp / seg;
        Vec3 alvo = e.alvo() == null ? new Vec3(0, 0, 8) : e.alvo();
        for (int k = 0; k <= seg; k++) {
            double s = (double) k / seg;
            double anel = Math.pow(Math.abs(Math.sin(s * comp * Math.PI / 0.5)), 6);
            Vec3 q = pos;
            if (golpe) {
                // sobe por trás e desce reto no alvo
                Vec3 cima = raiz.add(0, 10 * s, -2 * s);
                Vec3 reta = raiz.add(alvo.subtract(raiz).scale(s)).add(0, 4 * Math.sin(Math.PI * s), 0);
                q = entre(entre(q, cima, ergue), reta, desce);
            }
            pts[k] = q;
            gr[k] = (r0 * (1.0 - 0.96 * Math.pow(s, 0.9)) + 0.02) * (1.0 + 0.13 * anel);
            cor[k] = misturar(misturar(PELE, PELE2, 0.5 + 0.3 * Math.sin(s * 8 + i)), CRISTA, anel * 0.35);
            double kap = (alto ? 0.1 : 0.16) + (alto ? 0.75 : 0.6) * Math.pow(s, 2.2);
            kap *= 1.0 + 0.3 * Math.sin(t * 0.6 + i * 2.1);
            d = girar(d, eixo, kap * ds);
            d = girar(d, new Vec3(0, 1, 0), 0.12 * Math.sin(s * 5 - t * 0.9 + i) * ds);
            pos = pos.add(d.scale(ds));
        }
        tubo(m, vc, e, pts, gr, cor, e.perto() ? 12 : 7);
    }

    // =====================================================================
    // O passe de luz (somada)
    // =====================================================================

    public static void brilho(Matrix4f m, VertexConsumer vc, Estado e, Vec3 esq, Vec3 cimaTela) {
        Pose p = pose(e);
        double vivo = 1.0 - e.morte();
        double pulso = 0.8 + 0.2 * Math.sin(e.t() * 2.3);
        // o fogo no chão, debaixo dele
        discoDeitado(m, vc, new Vec3(0, 0.08, 0), 7.5, 0xFF5010, (int) (95 * vivo * pulso));
        // as brasas da espinha e as rachaduras do peito
        for (int j = 0; j < 9; j++) {
            if (h(j, 31) < 0.3) continue;
            double y = 5.2 + j * 0.5 + 0.15 * h(j, 32);
            Vec3 c = pele(p, y, Math.PI / 2 + (h(j, 33) - 0.5) * 0.3, 0.12);
            double a = (0.5 + 0.5 * Math.sin(e.t() * 3 + j * 1.3)) * vivo * (0.5 + 0.5 * h(j, 34));
            disco(m, vc, c, esq, cimaTela, 0.45, 0xFF4A0C, (int) (190 * a));
            disco(m, vc, c, esq, cimaTela, 0.13, 0xFFA040, (int) (200 * a));
        }
        for (int j = 0; j < 5; j++) {
            for (int lado = -1; lado <= 1; lado += 2) {
                double y = 6.9 + j * 0.45;
                Vec3 c = pele(p, y - 0.1, Math.PI / 2 - lado * 0.55, 0.1);
                disco(m, vc, c, esq, cimaTela, 0.35, 0xFF4A10, (int) (120 * vivo * (0.6 + 0.4 * Math.sin(e.t() * 2 + j + lado))));
            }
        }
        // a boca acesa
        Vec3 sobe = new Vec3(0, Math.cos(p.inclinaCabeca), Math.sin(p.inclinaCabeca)).normalize();
        Vec3 bc = p.nuca.add(sobe.scale(1.05)).add(0, 0, 0.95);
        double ruge = e.acao() == RUGIDO ? sino(e.fase(), 0.15, 0.85) : 0;
        disco(m, vc, bc, esq, cimaTela, 1.2 + 1.5 * ruge, 0xFF7A30, (int) ((90 + 120 * ruge) * vivo));
        elipseLuz(m, vc, bc.add(0, 0, 0.02), new Vec3(1, 0, 0), sobe, 0.1 + 0.08 * ruge, 0.6 + 0.3 * ruge, 0xFFF2D8, (int) (230 * vivo));
        // as mãos acesas nos poderes
        int a = e.acao();
        if (a == RAIO || a == EXPLOSAO || a == ESPINHOS) {
            double k = sino(e.fase(), 0.15, 0.9);
            int cor = a == RAIO ? 0xB8D8FF : 0xFF6A20;
            int[] maos = a == EXPLOSAO ? new int[]{2, 3} : new int[]{0, 1};
            for (int i : maos) {
                Vec3 c = p.braco[i][2].add(p.braco[i][2].subtract(p.braco[i][1]).normalize().scale(0.6));
                disco(m, vc, c, esq, cimaTela, 1.6 * k + 0.3, cor, (int) (230 * k));
                disco(m, vc, c, esq, cimaTela, 0.5 * k + 0.1, 0xFFFFFF, (int) (240 * k));
            }
        }
    }

    // =====================================================================
    // Peças
    // =====================================================================

    /** Gira v em volta do eixo k (unitário) pelo ângulo a (Rodrigues). */
    private static Vec3 girar(Vec3 v, Vec3 k, double a) {
        double c = Math.cos(a), s = Math.sin(a);
        Vec3 kv = k.cross(v);
        return v.scale(c).add(kv.scale(s)).add(k.scale(k.dot(v) * (1 - c)));
    }

    /** Duas partes (l1, l2) de o até o alvo, com o cotovelo para o lado do polo: {cotovelo, pulso}. */
    private static Vec3[] ik(Vec3 o, Vec3 alvo, double l1, double l2, Vec3 polo) {
        Vec3 d = alvo.subtract(o);
        double dist = d.length();
        Vec3 dn = dist < 1.0E-6 ? new Vec3(0, 1, 0) : d.scale(1.0 / dist);
        dist = Mth.clamp(dist, Math.abs(l1 - l2) * 1.05 + 1.0E-3, (l1 + l2) * 0.995);
        double cosA = Mth.clamp((l1 * l1 + dist * dist - l2 * l2) / (2 * l1 * dist), -1, 1);
        double a = l1 * cosA, hh = l1 * Math.sqrt(Math.max(0, 1 - cosA * cosA));
        Vec3 pl = polo.subtract(dn.scale(polo.dot(dn)));
        pl = pl.lengthSqr() < 1.0E-9 ? FormaAzathoth.perpendicular(dn) : pl.normalize();
        return new Vec3[]{o.add(dn.scale(a)).add(pl.scale(hh)), o.add(dn.scale(dist))};
    }

    private static void malha(Matrix4f m, VertexConsumer vc, Vec3[][] p, int[][] cor) {
        for (int i = 0; i < p.length - 1; i++) {
            for (int j = 0; j < p[i].length - 1; j++) {
                v(m, vc, p[i][j], cor[i][j], 255);
                v(m, vc, p[i + 1][j], cor[i + 1][j], 255);
                v(m, vc, p[i + 1][j + 1], cor[i + 1][j + 1], 255);
                v(m, vc, p[i][j + 1], cor[i][j + 1], 255);
            }
        }
    }

    private static void tubo(Matrix4f m, VertexConsumer vc, Estado e, Vec3[] pt, double[] grossura, int[] cor, int volta) {
        int seg = pt.length - 1;
        Vec3[][] anel = new Vec3[seg + 1][volta + 1];
        int[][] cores = new int[seg + 1][volta + 1];
        Vec3 a = null;
        for (int k = 0; k <= seg; k++) {
            Vec3 tg = pt[Math.min(seg, k + 1)].subtract(pt[Math.max(0, k - 1)]);
            tg = tg.lengthSqr() < 1.0E-12 ? new Vec3(0, 1, 0) : tg.normalize();
            if (a == null) a = FormaAzathoth.perpendicular(tg);
            else {
                a = a.subtract(tg.scale(a.dot(tg)));
                a = a.lengthSqr() < 1.0E-9 ? FormaAzathoth.perpendicular(tg) : a.normalize();
            }
            Vec3 b = tg.cross(a);
            for (int i = 0; i <= volta; i++) {
                double ang = 2 * Math.PI * i / volta;
                Vec3 n = a.scale(Math.cos(ang)).add(b.scale(Math.sin(ang)));
                anel[k][i] = pt[k].add(n.scale(grossura[k]));
                cores[k][i] = luz(e, cor[k], anel[k][i], n);
            }
        }
        malha(m, vc, anel, cores);
    }

    private static void esfera(Matrix4f m, VertexConsumer vc, Estado e, Vec3 c, double raio, int lat, int cor) {
        int lon = lat * 2;
        Vec3[][] p = new Vec3[lat + 1][lon + 1];
        int[][] cores = new int[lat + 1][lon + 1];
        for (int i = 0; i <= lat; i++) {
            double teta = Math.PI * i / lat, st = Math.sin(teta), ct = Math.cos(teta);
            for (int j = 0; j <= lon; j++) {
                double fi = 2 * Math.PI * j / lon;
                Vec3 n = new Vec3(st * Math.cos(fi), ct, st * Math.sin(fi));
                p[i][j] = c.add(n.scale(raio));
                cores[i][j] = luz(e, cor, p[i][j], n);
            }
        }
        malha(m, vc, p, cores);
    }

    private static void dente(Matrix4f m, VertexConsumer vc, Estado e, Vec3 base, Vec3 dir, double comp, double largura, int raiz, int topo) {
        Vec3 e1 = FormaAzathoth.perpendicular(dir).scale(largura), e2 = dir.cross(e1.normalize()).scale(largura);
        Vec3 ponta = base.add(dir.scale(comp));
        Vec3[] pe = {base.add(e1), base.add(e2), base.subtract(e1), base.subtract(e2)};
        for (int k = 0; k < 4; k++) {
            Vec3 p0 = pe[k], p1 = pe[(k + 1) % 4];
            Vec3 n = p1.subtract(p0).cross(ponta.subtract(p0));
            n = n.lengthSqr() < 1.0E-12 ? dir : n.normalize();
            if (n.dot(p0.subtract(base)) < 0) n = n.scale(-1);
            int cr = luz(e, raiz, p0, n), ct = luz(e, topo, ponta, n);
            v(m, vc, p0, cr, 255);
            v(m, vc, p1, cr, 255);
            v(m, vc, ponta, ct, 255);
            v(m, vc, ponta, ct, 255);
        }
    }

    private static void elipse(Matrix4f m, VertexConsumer vc, Vec3 c, Vec3 u, Vec3 w, double a, double b, int corMeio, int corBorda) {
        int fatias = 20;
        for (int j = 0; j < fatias; j++) {
            double f0 = 2 * Math.PI * j / fatias, f1 = 2 * Math.PI * (j + 1) / fatias;
            Vec3 p0 = c.add(u.scale(Math.cos(f0) * a)).add(w.scale(Math.sin(f0) * b));
            Vec3 p1 = c.add(u.scale(Math.cos(f1) * a)).add(w.scale(Math.sin(f1) * b));
            v(m, vc, c, corMeio, 255);
            v(m, vc, p0, corBorda, 255);
            v(m, vc, p1, corBorda, 255);
            v(m, vc, c, corMeio, 255);
        }
    }

    /** Uma elipse de luz: forte na borda (a fenda acesa por dentro). */
    private static void elipseLuz(Matrix4f m, VertexConsumer vc, Vec3 c, Vec3 u, Vec3 w, double a, double b, int cor, int alfa) {
        int fatias = 24;
        for (int j = 0; j < fatias; j++) {
            double f0 = 2 * Math.PI * j / fatias, f1 = 2 * Math.PI * (j + 1) / fatias;
            Vec3 p0 = c.add(u.scale(Math.cos(f0) * a)).add(w.scale(Math.sin(f0) * b));
            Vec3 p1 = c.add(u.scale(Math.cos(f1) * a)).add(w.scale(Math.sin(f1) * b));
            Vec3 q0 = c.add(u.scale(Math.cos(f0) * a * 2.2)).add(w.scale(Math.sin(f0) * b * 1.25));
            Vec3 q1 = c.add(u.scale(Math.cos(f1) * a * 2.2)).add(w.scale(Math.sin(f1) * b * 1.25));
            v(m, vc, p0, cor, alfa);
            v(m, vc, q0, cor, 0);
            v(m, vc, q1, cor, 0);
            v(m, vc, p1, cor, alfa);
            v(m, vc, c, cor, alfa / 3);
            v(m, vc, p0, cor, alfa);
            v(m, vc, p1, cor, alfa);
            v(m, vc, c, cor, alfa / 3);
        }
    }

    private static void disco(Matrix4f m, VertexConsumer vc, Vec3 c, Vec3 u, Vec3 w, double raio, int cor, int alfa) {
        if (alfa <= 0) return;
        int fatias = 16;
        for (int j = 0; j < fatias; j++) {
            double f0 = 2 * Math.PI * j / fatias, f1 = 2 * Math.PI * (j + 1) / fatias;
            Vec3 p0 = c.add(u.scale(Math.cos(f0) * raio)).add(w.scale(Math.sin(f0) * raio));
            Vec3 p1 = c.add(u.scale(Math.cos(f1) * raio)).add(w.scale(Math.sin(f1) * raio));
            v(m, vc, c, cor, alfa);
            v(m, vc, p0, cor, 0);
            v(m, vc, p1, cor, 0);
            v(m, vc, c, cor, alfa);
        }
    }

    private static void discoDeitado(Matrix4f m, VertexConsumer vc, Vec3 c, double raio, int cor, int alfa) {
        disco(m, vc, c, new Vec3(1, 0, 0), new Vec3(0, 0, 1), raio, cor, alfa);
    }

    private static void v(Matrix4f m, VertexConsumer vc, Vec3 p, int cor, int alfa) {
        vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor((cor >> 16) & 255, (cor >> 8) & 255, cor & 255, Mth.clamp(alfa, 0, 255));
    }
}
