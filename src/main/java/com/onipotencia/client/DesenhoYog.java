package com.onipotencia.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.Comparator;
import java.util.Random;

/**
 * O desenho do Yog-Sothoth (como na imagem): uma massa escura cheia de bolhas de borda laranja, dezenas de tentáculos
 * enormes com ventosas acesas, e na frente uma esfera de vidro escuro com estrelas e uma galáxia dentro. A luz vem de
 * baixo e da frente, como fogo. Tudo em blocos de verdade: o corpo tem ~350 blocos de largura.
 *
 * Coordenadas locais: a origem é o centro dele (Abismo.CX/CY/CZ) e +Z aponta para onde o onipotente aparece.
 * Ele não sai do lugar: só os tentáculos ondulam devagar e as bolhas pulsam.
 *
 * Também os universos do céu do domínio (a imagem do universo, de vários tamanhos, em todas as direções).
 */
final class DesenhoYog {
    private DesenhoYog() {}

    // cores
    private static final int CORPO = 0x1e0504, BOLHA = 0x140303, TENTACULO = 0x2a0705, VERMELHO = 0x7a1a0c, FOGO = 0xff5a12, BRASA = 0xffa040;
    // luz do fogo: vem de baixo e da frente (vetor que aponta da superfície para a luz)
    private static final double LX, LY, LZ;

    static {
        double x = -0.25, y = -0.75, z = 0.6, l = Math.sqrt(x * x + y * y + z * z);
        LX = x / l;
        LY = y / l;
        LZ = z / l;
    }

    // o corpo
    private static final double BX = 0, BY = 75, BZ = -40, RA = 215, RB = 125, RC = 105;
    private static final int CL = 28, CJ = 44;
    private static final double[][] CPX = new double[CL + 1][CJ + 1], CPY = new double[CL + 1][CJ + 1], CPZ = new double[CL + 1][CJ + 1];
    private static final double[][] CNX = new double[CL + 1][CJ + 1], CNY = new double[CL + 1][CJ + 1], CNZ = new double[CL + 1][CJ + 1];

    // as bolhas redondas e as ventosas (anel aceso, centro fundo e escuro)
    private static final int NB = 290, BL = 6, BJ = 10, VM = 12;
    private static final double[] BOX, BOY, BOZ, BOR, BNX, BNY, BNZ;
    private static final boolean[] VENTOSA;
    private static int nBolhas;
    /** O perfil de uma ventosa (raio, altura), da base até o fundo do centro. */
    private static final double[][] PERFIL = {{1.0, 0.0}, {1.0, 0.2}, {0.86, 0.38}, {0.66, 0.36}, {0.5, 0.16}, {0.28, 0.02}, {0.0, -0.02}};
    private static final double[][] ESX = new double[BL + 1][BJ + 1], ESY = new double[BL + 1][BJ + 1], ESZ = new double[BL + 1][BJ + 1];

    // a esfera de vidro
    private static final double OX = 0, OY = -48, OZ = 72, OR = 80;

    // os tentáculos
    private static final int NT = 14, TS = 40, TM = 10;
    private static final double[][] TP = new double[NT][]; // raiz xyz, direção xyz, eixo xyz, comprimento, raio, curva, ponta, torção, fase
    // o modelo 3D: tamanho (blocos por unidade do modelo) e lugar (relativo ao centro do domínio)
    // longe e grande (pouca perspectiva, como na imagem): ~1100 blocos de largura, a ~800 blocos de quem chega, na altura
    // dos olhos; a profundidade é achatada (de frente ninguém vê, e o tentáculo da frente não fica desproporcional)
    static final float ESCALA = 560.0F, MX = 0.0F, MY = 40.0F, MZ = -500.0F, ACHATAR = 0.6F;
    private static final int NTM = 16;
    private static final double[][] TPM;

    // os universos
    private static final int NU = 460, NE = 1300, NN = 22;
    private static final double[][] UNI; // dir xyz, distância, raio angular, giro, fase, brilho, r, g, b
    private static final double[][] NEBULOSAS; // dir xyz, raio angular, cor
    private static final double[][] POEIRA; // dir xyz, tamanho angular, fase, azul

    static {
        // corpo: elipsoide um pouco irregular
        for (int i = 0; i <= CL; i++) {
            double th = Math.PI * i / CL;
            for (int j = 0; j <= CJ; j++) {
                double ph = 2 * Math.PI * j / CJ;
                double ux = Math.sin(th) * Math.cos(ph), uy = Math.cos(th), uz = Math.sin(th) * Math.sin(ph);
                double k = 1.0 + 0.06 * Math.sin(3 * ph + 1.3) * Math.sin(4 * th) + 0.04 * Math.sin(7 * ph) * Math.sin(5 * th + 0.5);
                CPX[i][j] = BX + RA * ux * k;
                CPY[i][j] = BY + RB * uy * k;
                CPZ[i][j] = BZ + RC * uz * k;
                double nx = ux / RA, ny = uy / RB, nz = uz / RC, nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
                CNX[i][j] = nx / nl;
                CNY[i][j] = ny / nl;
                CNZ[i][j] = nz / nl;
            }
        }
        // esfera unitária para as bolhas
        for (int i = 0; i <= BL; i++) {
            double th = Math.PI * i / BL;
            for (int j = 0; j <= BJ; j++) {
                double ph = 2 * Math.PI * j / BJ;
                ESX[i][j] = Math.sin(th) * Math.cos(ph);
                ESY[i][j] = Math.cos(th);
                ESZ[i][j] = Math.sin(th) * Math.sin(ph);
            }
        }
        // bolhas espalhadas na superfície (mais na frente e nos lados)
        Random r = new Random(1928);
        double[] bx = new double[NB], by = new double[NB], bz = new double[NB], br = new double[NB];
        double[] bnx = new double[NB], bny = new double[NB], bnz = new double[NB];
        boolean[] ven = new boolean[NB];
        int n = 0;
        double ouro = Math.PI * (3 - Math.sqrt(5));
        for (int i = 0; i < NB * 2 && n < NB; i++) {
            double y = 1 - 2.0 * (i + 0.5) / (NB * 2);
            double rr = Math.sqrt(1 - y * y), a = ouro * i;
            double ux = Math.cos(a) * rr, uy = y, uz = Math.sin(a) * rr;
            if (uz < -0.3) continue;
            double nx = ux / RA, ny = uy / RB, nz = uz / RC, nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
            nx /= nl;
            ny /= nl;
            nz /= nl;
            boolean ventosa = r.nextDouble() < 0.72;
            double raio = ventosa ? 9 + 17 * r.nextDouble() : 6 + 12 * r.nextDouble();
            double sobe = ventosa ? -raio * 0.05 : raio * 0.35;
            bx[n] = BX + RA * ux + nx * sobe;
            by[n] = BY + RB * uy + ny * sobe;
            bz[n] = BZ + RC * uz + nz * sobe;
            br[n] = raio;
            bnx[n] = nx;
            bny[n] = ny;
            bnz[n] = nz;
            ven[n] = ventosa;
            n++;
        }
        nBolhas = n;
        BOX = bx;
        BOY = by;
        BOZ = bz;
        BOR = br;
        BNX = bnx;
        BNY = bny;
        BNZ = bnz;
        VENTOSA = ven;
        // tentáculos: saem de um anel em volta da esfera de vidro, para fora e para a frente, e se enrolam
        double[][] tp = gerarTentaculos(r, NT, BX, BY, BZ, RA, RB, RC, 0.22, 280, 220, 17, 11);
        System.arraycopy(tp, 0, TP, 0, NT);
        // com o modelo 3D: mais tentáculos, saindo de trás da massa do corpo e abrindo em volta dele (sem tampar a frente)
        double f = ESCALA / 230.0;
        TPM = gerarTentaculos(new Random(77), NTM, MX + 4 * f, MY - 28 * f, MZ - 60 * f, 82 * f, 65 * f, 82 * f, -0.35, 320 * f, 240 * f, 15 * f, 11 * f);
        // universos
        Random u = new Random(4242);
        // aglomerados: o multiverso parece uma espuma de universos, com nuvens fracas onde eles se juntam
        NEBULOSAS = new double[NN][];
        int[] cores = {0x3a4a9a, 0x5a2f8a, 0x2f6a8a, 0x8a3a5a, 0x4a3a8a, 0x8a5a2f};
        for (int i = 0; i < NN; i++) {
            double[] d = direcao(u);
            NEBULOSAS[i] = new double[]{d[0], d[1], d[2], Math.toRadians(8 + 16 * u.nextDouble()), cores[u.nextInt(cores.length)]};
        }
        double[][] tons = {{1, 1, 1}, {0.8, 0.92, 1.15}, {1.15, 0.9, 0.78}, {0.9, 1.1, 0.95}, {1.1, 0.85, 1.12}, {0.85, 0.85, 1.2}};
        UNI = new double[NU][];
        for (int i = 0; i < NU; i++) {
            double[] d;
            if (u.nextDouble() < 0.62) {
                double[] c = NEBULOSAS[u.nextInt(NN)];
                double esp = c[3] * 0.8;
                d = new double[]{c[0] + u.nextGaussian() * esp, c[1] + u.nextGaussian() * esp, c[2] + u.nextGaussian() * esp};
                double l = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
                d[0] /= l;
                d[1] /= l;
                d[2] /= l;
            } else {
                d = direcao(u);
            }
            double q = u.nextDouble();
            double raioAng = q < 0.8 ? Math.exp(Math.log(0.18) + (Math.log(2.2) - Math.log(0.18)) * u.nextDouble())
                    : q < 0.975 ? 2.2 + 5.0 * u.nextDouble() : 9.0 + 13.0 * u.nextDouble();
            double[] tom = tons[u.nextInt(tons.length)];
            // a direção dele (de quem chega, olhando para o norte): ali o céu fica mais discreto
            double atras = d[2] * -1.0;
            if (atras > 0.8) raioAng = Math.min(raioAng, 1.6) * 0.6;
            UNI[i] = new double[]{d[0], d[1], d[2], 2400 + 1100 * u.nextDouble(), Math.toRadians(raioAng),
                    (u.nextDouble() - 0.5) * 0.06, u.nextDouble() * Math.PI * 2, 0.4 + 0.35 * u.nextDouble(), tom[0], tom[1], tom[2]};
        }
        Arrays.sort(UNI, Comparator.comparingDouble((double[] e) -> -e[3])); // de trás para a frente
        POEIRA = new double[NE][];
        for (int i = 0; i < NE; i++) {
            double z = u.nextDouble() * 2 - 1, a = u.nextDouble() * Math.PI * 2, s = Math.sqrt(1 - z * z);
            POEIRA[i] = new double[]{Math.cos(a) * s, Math.sin(a) * s, z, Math.toRadians(0.03 + 0.06 * u.nextDouble()),
                    u.nextDouble() * Math.PI * 2, u.nextDouble()};
        }
    }

    // =====================================================================
    // Ajudantes
    // =====================================================================

    /** Tentáculos saindo de um elipsoide (centro, raios), para fora no plano da frente e com "frente" de Z. */
    private static double[][] gerarTentaculos(Random r, int n, double bx, double by, double bz, double ra, double rb, double rc,
                                              double frente, double comp, double compVar, double raio, double raioVar) {
        double[][] tp = new double[n][];
        for (int k = 0; k < n; k++) {
            double ang = 2 * Math.PI * k / n + (r.nextDouble() - 0.5) * 0.35;
            double ux = Math.cos(ang) * 0.97, uy = Math.sin(ang) * 0.85 - 0.15, uz = Math.abs(frente);
            double ul = Math.sqrt(ux * ux + uy * uy + uz * uz);
            ux /= ul;
            uy /= ul;
            uz /= ul;
            double rx = bx + ra * ux * 0.9, ry = by + rb * uy * 0.9, rz = bz + rc * uz * 0.9 * Math.signum(frente);
            double dx = ux, dy = uy - 0.15, dz = frente;
            double dl = Math.sqrt(dx * dx + dy * dy + dz * dz);
            dx /= dl;
            dy /= dl;
            dz /= dl;
            // eixo de enrolar: quase o eixo Z (de frente para você), então a espiral aparece inteira, de lado
            double sinal = r.nextBoolean() ? 1 : -1;
            double ax = (r.nextDouble() - 0.5) * 0.3, ay = (r.nextDouble() - 0.5) * 0.3, az = sinal;
            double pd = ax * dx + ay * dy + az * dz;
            ax -= pd * dx;
            ay -= pd * dy;
            az -= pd * dz;
            double al = Math.sqrt(ax * ax + ay * ay + az * az);
            ax /= al;
            ay /= al;
            az /= al;
            tp[k] = new double[]{rx, ry, rz, dx, dy, dz, ax, ay, az,
                    comp + compVar * r.nextDouble(),        // comprimento
                    raio + raioVar * r.nextDouble(),        // raio na raiz
                    0.002 + 0.0035 * r.nextDouble(),       // curva
                    0.022 + 0.022 * r.nextDouble(),        // curva da ponta (espiral)
                    (r.nextDouble() - 0.5) * 0.004,        // torção
                    r.nextDouble() * Math.PI * 2};         // fase
        }
        return tp;
    }

    private static double[] direcao(Random u) {
        double z = u.nextDouble() * 2 - 1, a = u.nextDouble() * Math.PI * 2, s = Math.sqrt(1 - z * z);
        return new double[]{Math.cos(a) * s, Math.sin(a) * s, z};
    }

    private static void v(VertexConsumer vc, Matrix4f m, double x, double y, double z, int cor, int a) {
        vc.addVertex(m, (float) x, (float) y, (float) z).setColor((cor >> 16) & 255, (cor >> 8) & 255, cor & 255, a);
    }

    private static void vt(VertexConsumer vc, Matrix4f m, double x, double y, double z, int cor, int a, float u, float w) {
        vc.addVertex(m, (float) x, (float) y, (float) z).setColor((cor >> 16) & 255, (cor >> 8) & 255, cor & 255, a).setUv(u, w);
    }

    private static int mix(int a, int b, double t) {
        t = t < 0 ? 0 : (t > 1 ? 1 : t);
        int r = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return (r << 16) | (g << 8) | bl;
    }

    /** A cor de um ponto: escuro em cima, aceso pelo fogo embaixo, e a borda (de lado para você) em brasa. */
    private static int luz(double nx, double ny, double nz, double px, double py, double pz, double cx, double cy, double cz,
                           int base, double extra) {
        double vx = cx - px, vy = cy - py, vz = cz - pz, vl = Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (vl < 1e-6) vl = 1;
        double borda = 1 - Math.abs((nx * vx + ny * vy + nz * vz) / vl);
        borda = borda * borda * borda * borda;
        double l = Math.max(0, nx * LX + ny * LY + nz * LZ);
        // o lado aceso pelo fogo fica vermelho; só a borda (de lado para você) acende em laranja e brasa
        int c = mix(base, VERMELHO, Math.pow(l, 1.8) * 0.85 + extra);
        c = mix(c, FOGO, borda * 0.85 + Math.pow(l, 6) * 0.2);
        if (borda > 0.6) c = mix(c, BRASA, (borda - 0.6) * 2.2);
        return c;
    }

    private static double h(int i, int s) {
        long x = (i * 0x9E3779B97F4A7C15L) ^ (s * 0xC2B2AE3D27D4EB4FL);
        x ^= x >>> 31;
        x *= 0xBF58476D1CE4E5B9L;
        x ^= x >>> 29;
        return (x >>> 11) * 0x1.0p-53;
    }

    /** Disco suave virado para a câmera (centro aceso, borda transparente), para brilhos somados. */
    private static void brilhoRedondo(VertexConsumer vc, Matrix4f m, double x, double y, double z, double raio, int cor, int alfa,
                                      Vector3f esq, Vector3f cima) {
        int seg = 24;
        for (int i = 0; i < seg; i++) {
            double a0 = 2 * Math.PI * i / seg, a1 = 2 * Math.PI * (i + 1) / seg;
            double e0 = Math.cos(a0) * raio, c0 = Math.sin(a0) * raio, e1 = Math.cos(a1) * raio, c1 = Math.sin(a1) * raio;
            v(vc, m, x, y, z, cor, alfa);
            v(vc, m, x, y, z, cor, alfa);
            v(vc, m, x + esq.x() * e1 + cima.x() * c1, y + esq.y() * e1 + cima.y() * c1, z + esq.z() * e1 + cima.z() * c1, cor, 0);
            v(vc, m, x + esq.x() * e0 + cima.x() * c0, y + esq.y() * e0 + cima.y() * c0, z + esq.z() * e0 + cima.z() * c0, cor, 0);
        }
    }

    // =====================================================================
    // O céu: universos e poeira de estrelas (posições relativas à câmera, longe de tudo)
    // =====================================================================

    static void universos(Matrix4f m, MultiBufferSource.BufferSource buf, Vector3f esq, Vector3f cima, double tempo) {
        VertexConsumer pts = buf.getBuffer(TiposDesenho.BRILHO);
        for (double[] p : POEIRA) {
            double d = 3600, s = d * Math.tan(p[3]);
            double x = p[0] * d, y = p[1] * d, z = p[2] * d;
            int a = (int) (70 + 120 * (0.5 + 0.5 * Math.sin(tempo * 0.7 + p[4])));
            int cor = p[5] > 0.7 ? 0xa8c4ff : (p[5] > 0.55 ? 0xffd8b0 : 0xffffff);
            v(pts, m, x - esq.x() * s - cima.x() * s, y - esq.y() * s - cima.y() * s, z - esq.z() * s - cima.z() * s, cor, a);
            v(pts, m, x + esq.x() * s - cima.x() * s, y + esq.y() * s - cima.y() * s, z + esq.z() * s - cima.z() * s, cor, a);
            v(pts, m, x + esq.x() * s + cima.x() * s, y + esq.y() * s + cima.y() * s, z + esq.z() * s + cima.z() * s, cor, a);
            v(pts, m, x - esq.x() * s + cima.x() * s, y - esq.y() * s + cima.y() * s, z - esq.z() * s + cima.z() * s, cor, a);
        }
        // as nuvens fracas onde os universos se juntam
        for (double[] p : NEBULOSAS) {
            double d = 3800, s = d * Math.tan(p[3]);
            brilhoRedondo(pts, m, p[0] * d, p[1] * d, p[2] * d, s, (int) p[4], 34, esq, cima);
        }
        // um brilho fraco em volta de cada universo grande
        for (double[] p : UNI) {
            if (p[4] < Math.toRadians(2.0)) continue;
            double d = p[3], s = d * Math.tan(p[4]) * 1.5;
            brilhoRedondo(pts, m, p[0] * d, p[1] * d, p[2] * d, s, 0x6a80c0, (int) (40 * p[7]), esq, cima);
        }
        buf.endBatch(TiposDesenho.BRILHO);

        RenderType tipo = TiposDesenho.texturaTranslucida(AbismoCliente.UNIVERSO);
        VertexConsumer vc = buf.getBuffer(tipo);
        for (double[] p : UNI) {
            double d = p[3], s = d * Math.tan(p[4]);
            double x = p[0] * d, y = p[1] * d, z = p[2] * d;
            double giro = p[6] + tempo * p[5];
            double co = Math.cos(giro) * s, si = Math.sin(giro) * s;
            // eixos do quadrado: esquerda/cima da câmera girados
            double ex = esq.x() * co + cima.x() * si, ey = esq.y() * co + cima.y() * si, ez = esq.z() * co + cima.z() * si;
            double cx = cima.x() * co - esq.x() * si, cy = cima.y() * co - esq.y() * si, cz = cima.z() * co - esq.z() * si;
            int cr = (int) Math.min(255, 255 * p[7] * p[8]), cg = (int) Math.min(255, 255 * p[7] * p[9]), cb = (int) Math.min(255, 255 * p[7] * p[10]);
            int cor = (cr << 16) | (cg << 8) | cb;
            vt(vc, m, x - ex - cx, y - ey - cy, z - ez - cz, cor, 255, 0, 1);
            vt(vc, m, x + ex - cx, y + ey - cy, z + ez - cz, cor, 255, 1, 1);
            vt(vc, m, x + ex + cx, y + ey + cy, z + ez + cz, cor, 255, 1, 0);
            vt(vc, m, x - ex + cx, y - ey + cy, z - ez + cz, cor, 255, 0, 0);
        }
        buf.endBatch(tipo);
    }

    // =====================================================================
    // Ele
    // =====================================================================

    /** m já está no centro dele; (cx, cy, cz) é a câmera em coordenadas locais. */
    static void ser(Matrix4f m, MultiBufferSource.BufferSource buf, double cx, double cy, double cz, Vector3f esq, Vector3f cima,
                    double tempo) {
        ModeloYog modelo = AbismoCliente.modelo();
        AbismoCliente.texturas();
        // brilho de fogo atrás do corpo (somado no céu escuro)
        VertexConsumer brilho = buf.getBuffer(TiposDesenho.BRILHO);
        brilhoRedondo(brilho, m, BX, BY, BZ - 90, 620, 0xff4a10, 26, esq, cima);
        brilhoRedondo(brilho, m, BX - 40, BY - 60, BZ - 60, 360, 0xff6a20, 20, esq, cima);
        buf.endBatch(TiposDesenho.BRILHO);

        // com o modelo, ele olha para quem está no domínio (o modelo e os tentáculos a mais vão juntos)
        // (os tentáculos a mais só giram junto; a inclinação do olho é só do modelo)
        Matrix4f mm = m, mt = m;
        double tx = cx, ty = cy, tz = cz;
        if (modelo != null) {
            Matrix4f mira = olhar(cx, cy, cz, tempo);
            Matrix4f local = new Matrix4f(mira).translate(MX, MY, MZ).scale(1.0F, 1.0F, ACHATAR).rotateX(INCLINAR).translate(-MX, -MY, -MZ);
            mm = new Matrix4f(m).mul(local);
            mt = new Matrix4f(m).mul(mira);
            Vector3f c = mira.invert(new Matrix4f()).transformPosition(new Vector3f((float) cx, (float) cy, (float) cz));
            tx = c.x;
            ty = c.y;
            tz = c.z;
        }

        double[][] params = modelo != null ? TPM : TP;
        double[][][] tent = tentaculos(params, tempo);
        if (modelo == null) {
            VertexConsumer solido = buf.getBuffer(TiposDesenho.SOLIDO);
            corpo(m, solido, cx, cy, cz);
            bolhas(m, solido, cx, cy, cz, tempo);
            for (int k = 0; k < params.length; k++) tubo(m, solido, tent[k], params[k], cx, cy, cz, TENTACULO);
            buf.endBatch(TiposDesenho.SOLIDO);
        } else {
            // os tentáculos a mais, com a pele do modelo (faixa acesa e ventosas sempre do lado de dentro da curva)
            RenderType pele = TiposDesenho.texturaSolida(AbismoCliente.TEX_TENTACULO);
            VertexConsumer vt = buf.getBuffer(pele);
            for (int k = 0; k < params.length; k++) tuboComPele(mt, vt, tent[k], params[k], tx, ty, tz);
            buf.endBatch(pele);
        }

        if (modelo != null) {
            RenderType tipo = TiposDesenho.texturaSolida(AbismoCliente.TEXTURA_YOG);
            VertexConsumer vc = buf.getBuffer(tipo);
            modelo.desenhar(mm, vc, tempo, ESCALA, 1.0F, MX, MY, MZ, 0xffffff);
            buf.endBatch(tipo);
        }

        // ventosas acesas (com o modelo, elas já estão na pele)
        if (modelo == null) {
            brilho = buf.getBuffer(TiposDesenho.BRILHO);
            for (int k = 0; k < params.length; k++) ventosas(m, brilho, tent[k], params[k], tempo, k);
            buf.endBatch(TiposDesenho.BRILHO);
        }

        if (modelo == null) esfera(m, buf, cx, cy, cz, esq, cima, tempo);

        // fogo embaixo, por cima de tudo (como o clarão da imagem)
        brilho = buf.getBuffer(TiposDesenho.BRILHO);
        brilhoRedondo(brilho, m, -170, -240, 150, 320, 0xff9a3c, modelo != null ? 40 : 55, esq, cima);
        brilhoRedondo(brilho, m, 120, -260, 120, 220, 0xff6a20, 28, esq, cima);
        buf.endBatch(TiposDesenho.BRILHO);
    }

    // ---------------------------------------------------------------------
    // Para onde ele olha. O "rosto" do modelo é a esfera de vidro (o olho), e ela apontava 42° para baixo: ele
    // parecia olhar para o chão na frente de quem chega. Então o modelo é inclinado até a esfera ficar de frente e
    // depois virado para a câmera, girando em volta do próprio olho (se você andar, ele te acompanha devagar).
    // ---------------------------------------------------------------------
    static final float INCLINAR = (float) Math.toRadians(-42.2);
    static final float OLHO_X = 0.042F, OLHO_Y = -0.361F, OLHO_Z = 0.076F; // frente da esfera, no modelo
    private static double olharYaw = Double.NaN, olharPitch, olharTempo;

    private static Matrix4f olhar(double cx, double cy, double cz, double tempo) {
        float ci = (float) Math.cos(INCLINAR), si = (float) Math.sin(INCLINAR);
        float oy = OLHO_Y * ci - OLHO_Z * si, oz = OLHO_Y * si + OLHO_Z * ci;
        float px = MX + OLHO_X * ESCALA, py = MY + oy * ESCALA, pz = MZ + oz * ESCALA * ACHATAR;
        double dx = cx - px, dy = cy - py, dz = cz - pz;
        double yaw = Math.atan2(dx, dz), pitch = -Math.atan2(dy, Math.sqrt(dx * dx + dz * dz));
        if (Double.isNaN(olharYaw) || Math.abs(tempo - olharTempo) > 5) {
            olharYaw = yaw;
            olharPitch = pitch;
        } else {
            double k = 1 - Math.exp(-Math.max(0, tempo - olharTempo) * 1.2);
            double dYaw = yaw - olharYaw;
            while (dYaw > Math.PI) dYaw -= 2 * Math.PI;
            while (dYaw < -Math.PI) dYaw += 2 * Math.PI;
            olharYaw += dYaw * k;
            olharPitch += (pitch - olharPitch) * k;
        }
        olharTempo = tempo;
        return new Matrix4f().translate(px, py, pz).rotateY((float) olharYaw).rotateX((float) olharPitch).translate(-px, -py, -pz);
    }

    private static void corpo(Matrix4f m, VertexConsumer vc, double cx, double cy, double cz) {
        int[][] cor = new int[CL + 1][CJ + 1];
        for (int i = 0; i <= CL; i++) {
            for (int j = 0; j <= CJ; j++) {
                cor[i][j] = luz(CNX[i][j], CNY[i][j], CNZ[i][j], CPX[i][j], CPY[i][j], CPZ[i][j], cx, cy, cz, CORPO, 0);
            }
        }
        for (int i = 0; i < CL; i++) {
            for (int j = 0; j < CJ; j++) {
                v(vc, m, CPX[i][j], CPY[i][j], CPZ[i][j], cor[i][j], 255);
                v(vc, m, CPX[i + 1][j], CPY[i + 1][j], CPZ[i + 1][j], cor[i + 1][j], 255);
                v(vc, m, CPX[i + 1][j + 1], CPY[i + 1][j + 1], CPZ[i + 1][j + 1], cor[i + 1][j + 1], 255);
                v(vc, m, CPX[i][j + 1], CPY[i][j + 1], CPZ[i][j + 1], cor[i][j + 1], 255);
            }
        }
    }

    private static void bolhas(Matrix4f m, VertexConsumer vc, double cx, double cy, double cz, double tempo) {
        int[][] cor = new int[BL + 1][BJ + 1];
        int np = PERFIL.length;
        double[][] px = new double[np][VM + 1], py = new double[np][VM + 1], pz = new double[np][VM + 1];
        int[][] pc = new int[np][VM + 1];
        for (int b = 0; b < nBolhas; b++) {
            double ox = BOX[b], oy = BOY[b], oz = BOZ[b], r = BOR[b];
            double pulso = 0.07 * Math.sin(tempo * 0.9 + b * 1.7);
            if (!VENTOSA[b]) {
                for (int i = 0; i <= BL; i++) {
                    for (int j = 0; j <= BJ; j++) {
                        cor[i][j] = luz(ESX[i][j], ESY[i][j], ESZ[i][j], ox + ESX[i][j] * r, oy + ESY[i][j] * r, oz + ESZ[i][j] * r,
                                cx, cy, cz, BOLHA, pulso);
                    }
                }
                for (int i = 0; i < BL; i++) {
                    for (int j = 0; j < BJ; j++) {
                        v(vc, m, ox + ESX[i][j] * r, oy + ESY[i][j] * r, oz + ESZ[i][j] * r, cor[i][j], 255);
                        v(vc, m, ox + ESX[i + 1][j] * r, oy + ESY[i + 1][j] * r, oz + ESZ[i + 1][j] * r, cor[i + 1][j], 255);
                        v(vc, m, ox + ESX[i + 1][j + 1] * r, oy + ESY[i + 1][j + 1] * r, oz + ESZ[i + 1][j + 1] * r, cor[i + 1][j + 1], 255);
                        v(vc, m, ox + ESX[i][j + 1] * r, oy + ESY[i][j + 1] * r, oz + ESZ[i][j + 1] * r, cor[i][j + 1], 255);
                    }
                }
                continue;
            }
            // ventosa: o perfil girado em volta da normal da superfície
            double nx = BNX[b], ny = BNY[b], nz = BNZ[b];
            double ax = Math.abs(ny) < 0.9 ? 0 : 1, ay = Math.abs(ny) < 0.9 ? 1 : 0;
            double t1x = ay * nz, t1y = -ax * nz, t1z = ax * ny - ay * nx; // a × n
            double tl = Math.sqrt(t1x * t1x + t1y * t1y + t1z * t1z);
            t1x /= tl;
            t1y /= tl;
            t1z /= tl;
            double t2x = ny * t1z - nz * t1y, t2y = nz * t1x - nx * t1z, t2z = nx * t1y - ny * t1x;
            for (int k = 0; k < np; k++) {
                double pr = PERFIL[k][0] * r, ph = PERFIL[k][1] * r;
                // a normal do perfil: média dos dois trechos vizinhos
                int k0 = Math.max(0, k - 1), k1 = Math.min(np - 1, k + 1);
                double dr = PERFIL[k1][0] - PERFIL[k0][0], dh = PERFIL[k1][1] - PERFIL[k0][1];
                double qr = -dh, qh = dr; // perpendicular ao trecho (apontando para fora/cima)
                if (k == np - 1) {
                    qr = 0;
                    qh = 1;
                }
                double ql = Math.sqrt(qr * qr + qh * qh);
                qr /= ql;
                qh /= ql;
                for (int j = 0; j <= VM; j++) {
                    double a = 2 * Math.PI * j / VM, co = Math.cos(a), si = Math.sin(a);
                    double rx = t1x * co + t2x * si, ry = t1y * co + t2y * si, rz = t1z * co + t2z * si;
                    px[k][j] = ox + rx * pr + nx * ph;
                    py[k][j] = oy + ry * pr + ny * ph;
                    pz[k][j] = oz + rz * pr + nz * ph;
                    double vnx = -rx * qr + nx * qh, vny = -ry * qr + ny * qh, vnz = -rz * qr + nz * qh;
                    if (k <= 2) {
                        vnx = rx * Math.abs(qr) + nx * qh;
                        vny = ry * Math.abs(qr) + ny * qh;
                        vnz = rz * Math.abs(qr) + nz * qh;
                    }
                    int c = luz(vnx, vny, vnz, px[k][j], py[k][j], pz[k][j], cx, cy, cz, BOLHA, pulso);
                    // a borda de cima acende; o fundo do centro é escuro
                    if (k == 2 || k == 3) c = mix(c, FOGO, 0.35 + pulso);
                    if (k >= np - 2) c = mix(c, 0x070101, 0.7);
                    pc[k][j] = c;
                }
            }
            for (int k = 0; k < np - 1; k++) {
                for (int j = 0; j < VM; j++) {
                    v(vc, m, px[k][j], py[k][j], pz[k][j], pc[k][j], 255);
                    v(vc, m, px[k + 1][j], py[k + 1][j], pz[k + 1][j], pc[k + 1][j], 255);
                    v(vc, m, px[k + 1][j + 1], py[k + 1][j + 1], pz[k + 1][j + 1], pc[k + 1][j + 1], 255);
                    v(vc, m, px[k][j + 1], py[k][j + 1], pz[k][j + 1], pc[k][j + 1], 255);
                }
            }
        }
    }

    /**
     * O caminho de cada tentáculo: [segmento] -> {x, y, z, dx, dy, dz, nx, ny, nz (normal), ix, iy, iz (lado de dentro), raio}.
     */
    private static double[][][] tentaculos(double[][] params, double tempo) {
        int nt = params.length;
        double[][][] r = new double[nt][TS + 1][13];
        for (int k = 0; k < nt; k++) {
            double[] t = params[k];
            double px = t[0], py = t[1], pz = t[2], dx = t[3], dy = t[4], dz = t[5], ax = t[6], ay = t[7], az = t[8];
            double comp = t[9], r0 = t[10], curva = t[11], ponta = t[12], torcao = t[13], fase = t[14];
            double ds = comp / TS;
            // normal inicial: perpendicular à direção
            double nx = ay * dz - az * dy, ny = az * dx - ax * dz, nz = ax * dy - ay * dx;
            double nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (nl < 1e-6) {
                nx = 0;
                ny = 1;
                nz = 0;
                nl = 1;
            }
            nx /= nl;
            ny /= nl;
            nz /= nl;
            for (int s = 0; s <= TS; s++) {
                double f = (double) s / TS;
                double raio = r0 * Math.pow(1 - f, 0.85) + 0.8;
                // lado de dentro da curva: eixo × direção
                double ix = ay * dz - az * dy, iy = az * dx - ax * dz, iz = ax * dy - ay * dx;
                double il = Math.sqrt(ix * ix + iy * iy + iz * iz);
                if (il < 1e-6) il = 1;
                double[] q = r[k][s];
                q[0] = px;
                q[1] = py;
                q[2] = pz;
                q[3] = dx;
                q[4] = dy;
                q[5] = dz;
                q[6] = nx;
                q[7] = ny;
                q[8] = nz;
                q[9] = ix / il;
                q[10] = iy / il;
                q[11] = iz / il;
                q[12] = raio;
                if (s == TS) break;
                // ondular devagar (ele não sai do lugar; só os tentáculos se mexem)
                double onda = 0.009 * Math.sin(tempo * 0.4 + fase + s * 0.25) + 0.004 * Math.sin(tempo * 0.23 + fase * 1.7 + s * 0.11);
                double ang = (curva + ponta * f * f) * ds + onda;
                double[] d2 = girar(dx, dy, dz, ax, ay, az, ang);
                // a curva vai torcendo (o eixo gira em volta da direção): vira espiral
                double[] a2 = girar(ax, ay, az, d2[0], d2[1], d2[2], torcao * ds + 0.004 * Math.sin(tempo * 0.27 + fase));
                dx = d2[0];
                dy = d2[1];
                dz = d2[2];
                ax = a2[0];
                ay = a2[1];
                az = a2[2];
                // transporte paralelo da normal
                double pr = nx * dx + ny * dy + nz * dz;
                nx -= pr * dx;
                ny -= pr * dy;
                nz -= pr * dz;
                nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (nl > 1e-6) {
                    nx /= nl;
                    ny /= nl;
                    nz /= nl;
                }
                px += dx * ds;
                py += dy * ds;
                pz += dz * ds;
            }
        }
        return r;
    }

    /** Gira (x, y, z) em volta do eixo unitário (ax, ay, az) por ang (Rodrigues). */
    private static double[] girar(double x, double y, double z, double ax, double ay, double az, double ang) {
        double c = Math.cos(ang), s = Math.sin(ang), d = ax * x + ay * y + az * z;
        double cx = ay * z - az * y, cy = az * x - ax * z, cz = ax * y - ay * x;
        double rx = x * c + cx * s + ax * d * (1 - c), ry = y * c + cy * s + ay * d * (1 - c), rz = z * c + cz * s + az * d * (1 - c);
        double l = Math.sqrt(rx * rx + ry * ry + rz * rz);
        return new double[]{rx / l, ry / l, rz / l};
    }

    private static void tubo(Matrix4f m, VertexConsumer vc, double[][] cam, double[] t, double cx, double cy, double cz, int base) {
        double[][] x = new double[TS + 1][TM + 1], y = new double[TS + 1][TM + 1], z = new double[TS + 1][TM + 1];
        int[][] cor = new int[TS + 1][TM + 1];
        for (int s = 0; s <= TS; s++) {
            double[] q = cam[s];
            double dx = q[3], dy = q[4], dz = q[5], nx = q[6], ny = q[7], nz = q[8];
            double bx = dy * nz - dz * ny, by = dz * nx - dx * nz, bz = dx * ny - dy * nx;
            for (int j = 0; j <= TM; j++) {
                double a = 2 * Math.PI * j / TM, co = Math.cos(a), si = Math.sin(a);
                double ox = nx * co + bx * si, oy = ny * co + by * si, oz = nz * co + bz * si;
                x[s][j] = q[0] + ox * q[12];
                y[s][j] = q[1] + oy * q[12];
                z[s][j] = q[2] + oz * q[12];
                cor[s][j] = luz(ox, oy, oz, x[s][j], y[s][j], z[s][j], cx, cy, cz, base, 0);
            }
        }
        for (int s = 0; s < TS; s++) {
            for (int j = 0; j < TM; j++) {
                v(vc, m, x[s][j], y[s][j], z[s][j], cor[s][j], 255);
                v(vc, m, x[s + 1][j], y[s + 1][j], z[s + 1][j], cor[s + 1][j], 255);
                v(vc, m, x[s + 1][j + 1], y[s + 1][j + 1], z[s + 1][j + 1], cor[s + 1][j + 1], 255);
                v(vc, m, x[s][j + 1], y[s][j + 1], z[s][j + 1], cor[s][j + 1], 255);
            }
        }
    }

    /** Um tentáculo com textura (triângulos): u dá a volta (0.5 = lado de dentro), v anda ao longo (ventosas redondas). */
    private static void tuboComPele(Matrix4f m, VertexConsumer vc, double[][] cam, double[] t, double cx, double cy, double cz) {
        double ds = t[9] / TS;
        double[][] x = new double[TS + 1][TM + 1], y = new double[TS + 1][TM + 1], z = new double[TS + 1][TM + 1];
        float[][] u = new float[TS + 1][TM + 1];
        float[] w = new float[TS + 1];
        int[][] cor = new int[TS + 1][TM + 1];
        double vAcum = 0, aiAntes = 0;
        for (int s = 0; s <= TS; s++) {
            double[] q = cam[s];
            double dx = q[3], dy = q[4], dz = q[5], nx = q[6], ny = q[7], nz = q[8];
            double bx = dy * nz - dz * ny, by = dz * nx - dx * nz, bz = dx * ny - dy * nx;
            // onde está o lado de dentro neste anel (sem saltos de uma volta inteira entre anéis)
            double ai = Math.atan2(q[9] * bx + q[10] * by + q[11] * bz, q[9] * nx + q[10] * ny + q[11] * nz);
            if (s > 0) {
                while (ai - aiAntes > Math.PI) ai -= 2 * Math.PI;
                while (ai - aiAntes < -Math.PI) ai += 2 * Math.PI;
                double rm = Math.max(1.0, (cam[s - 1][12] + q[12]) / 2);
                vAcum += ds / (4 * Math.PI * rm);
            }
            aiAntes = ai;
            w[s] = (float) vAcum;
            for (int j = 0; j <= TM; j++) {
                double a = 2 * Math.PI * j / TM, co = Math.cos(a), si = Math.sin(a);
                double ox = nx * co + bx * si, oy = ny * co + by * si, oz = nz * co + bz * si;
                x[s][j] = q[0] + ox * q[12];
                y[s][j] = q[1] + oy * q[12];
                z[s][j] = q[2] + oz * q[12];
                u[s][j] = (float) ((a - ai) / (2 * Math.PI) + 0.5);
                double vx = cx - x[s][j], vy = cy - y[s][j], vz = cz - z[s][j], vl = Math.sqrt(vx * vx + vy * vy + vz * vz);
                double borda = 1 - Math.abs((ox * vx + oy * vy + oz * vz) / Math.max(vl, 1e-6));
                borda = borda * borda * borda;
                double l = Math.max(0, ox * LX + oy * LY + oz * LZ);
                int c = mix(0x8a8a8a, 0xffffff, Math.pow(l, 1.5) * 0.6);
                cor[s][j] = mix(c, 0xffc890, borda * 0.8);
            }
        }
        for (int s = 0; s < TS; s++) {
            for (int j = 0; j < TM; j++) {
                vt(vc, m, x[s][j], y[s][j], z[s][j], cor[s][j], 255, u[s][j], w[s]);
                vt(vc, m, x[s + 1][j], y[s + 1][j], z[s + 1][j], cor[s + 1][j], 255, u[s + 1][j], w[s + 1]);
                vt(vc, m, x[s + 1][j + 1], y[s + 1][j + 1], z[s + 1][j + 1], cor[s + 1][j + 1], 255, u[s + 1][j + 1], w[s + 1]);
                vt(vc, m, x[s][j], y[s][j], z[s][j], cor[s][j], 255, u[s][j], w[s]);
                vt(vc, m, x[s + 1][j + 1], y[s + 1][j + 1], z[s + 1][j + 1], cor[s + 1][j + 1], 255, u[s + 1][j + 1], w[s + 1]);
                vt(vc, m, x[s][j + 1], y[s][j + 1], z[s][j + 1], cor[s][j + 1], 255, u[s][j + 1], w[s]);
            }
        }
    }

    /** Anéis acesos no lado de dentro da curva de cada tentáculo. */
    private static void ventosas(Matrix4f m, VertexConsumer vc, double[][] cam, double[] t, double tempo, int k) {
        for (int s = 2; s < TS - 2; s += 2) {
            double[] q = cam[s];
            double r = q[12];
            if (r < 2.5) continue;
            double ix = q[9], iy = q[10], iz = q[11], dx = q[3], dy = q[4], dz = q[5];
            double ux = iy * dz - iz * dy, uy = iz * dx - ix * dz, uz = ix * dy - iy * dx;
            double ox = q[0] + ix * r * 1.03, oy = q[1] + iy * r * 1.03, oz = q[2] + iz * r * 1.03;
            double fora = r * 0.5, dentro = fora * 0.5;
            int a = (int) (150 + 80 * Math.sin(tempo * 1.3 + s * 0.7 + k));
            int seg = 10;
            for (int i = 0; i < seg; i++) {
                double a0 = 2 * Math.PI * i / seg, a1 = 2 * Math.PI * (i + 1) / seg;
                double c0 = Math.cos(a0), s0 = Math.sin(a0), c1 = Math.cos(a1), s1 = Math.sin(a1);
                v(vc, m, ox + (dx * c0 + ux * s0) * dentro, oy + (dy * c0 + uy * s0) * dentro, oz + (dz * c0 + uz * s0) * dentro, FOGO, a / 3);
                v(vc, m, ox + (dx * c0 + ux * s0) * fora, oy + (dy * c0 + uy * s0) * fora, oz + (dz * c0 + uz * s0) * fora, BRASA, a);
                v(vc, m, ox + (dx * c1 + ux * s1) * fora, oy + (dy * c1 + uy * s1) * fora, oz + (dz * c1 + uz * s1) * fora, BRASA, a);
                v(vc, m, ox + (dx * c1 + ux * s1) * dentro, oy + (dy * c1 + uy * s1) * dentro, oz + (dz * c1 + uz * s1) * dentro, FOGO, a / 3);
            }
        }
    }

    // =====================================================================
    // A esfera de vidro: escura, com estrelas e uma galáxia dentro, borda acesa
    // =====================================================================

    private static final int GL = 20, GJ = 36;

    private static void esfera(Matrix4f m, MultiBufferSource.BufferSource buf, double cx, double cy, double cz, Vector3f esq,
                               Vector3f cima, double tempo) {
        // a borda de cada ponto (o quanto está de lado para você)
        double[][] borda = new double[GL + 1][GJ + 1];
        double[][] ux = new double[GL + 1][GJ + 1], uy = new double[GL + 1][GJ + 1], uz = new double[GL + 1][GJ + 1];
        for (int i = 0; i <= GL; i++) {
            double th = Math.PI * i / GL;
            for (int j = 0; j <= GJ; j++) {
                double ph = 2 * Math.PI * j / GJ;
                double nx = Math.sin(th) * Math.cos(ph), ny = Math.cos(th), nz = Math.sin(th) * Math.sin(ph);
                ux[i][j] = nx;
                uy[i][j] = ny;
                uz[i][j] = nz;
                double vx = cx - (OX + nx * OR), vy = cy - (OY + ny * OR), vz = cz - (OZ + nz * OR);
                double vl = Math.sqrt(vx * vx + vy * vy + vz * vz);
                borda[i][j] = 1 - Math.abs((nx * vx + ny * vy + nz * vz) / Math.max(vl, 1e-6));
            }
        }
        // 1) o vidro escuro (escurece o corpo atrás dele)
        VertexConsumer vc = buf.getBuffer(TiposDesenho.ESCURO);
        for (int i = 0; i < GL; i++) {
            for (int j = 0; j < GJ; j++) {
                int[][] ij = {{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j + 1}};
                for (int[] p : ij) {
                    int a = (int) (205 + 45 * borda[p[0]][p[1]]);
                    v(vc, m, OX + ux[p[0]][p[1]] * OR, OY + uy[p[0]][p[1]] * OR, OZ + uz[p[0]][p[1]] * OR, 0x020108, Math.min(a, 250));
                }
            }
        }
        buf.endBatch(TiposDesenho.ESCURO);

        // 2) a galáxia lá dentro
        RenderType gal = TiposDesenho.texturaBrilho(AbismoCliente.GALAXIA);
        vc = buf.getBuffer(gal);
        double s = OR * 0.5, giro = tempo * 0.03;
        double co = Math.cos(giro) * s, si = Math.sin(giro) * s;
        double ex = esq.x() * co + cima.x() * si, ey = esq.y() * co + cima.y() * si, ez = esq.z() * co + cima.z() * si;
        double kx = cima.x() * co - esq.x() * si, ky = cima.y() * co - esq.y() * si, kz = cima.z() * co - esq.z() * si;
        vt(vc, m, OX - ex - kx, OY - ey - ky, OZ - ez - kz, 0xffffff, 175, 0, 1);
        vt(vc, m, OX + ex - kx, OY + ey - ky, OZ + ez - kz, 0xffffff, 175, 1, 1);
        vt(vc, m, OX + ex + kx, OY + ey + ky, OZ + ez + kz, 0xffffff, 175, 1, 0);
        vt(vc, m, OX - ex + kx, OY - ey + ky, OZ - ez + kz, 0xffffff, 175, 0, 0);
        buf.endBatch(gal);

        // 3) duas camadas de estrelas girando em sentidos contrários (dá a profundidade de "dentro")
        RenderType est = TiposDesenho.texturaBrilho(AbismoCliente.ESTRELAS);
        vc = buf.getBuffer(est);
        estrelas(vc, m, ux, uy, uz, borda, OR * 0.995, tempo * 0.004, 1.0F, 0xffffff, 190);
        estrelas(vc, m, ux, uy, uz, borda, OR * 0.97, -tempo * 0.0025 + 0.37, 2.0F, 0x8aa0ff, 80);
        buf.endBatch(est);

        // 4) a borda acesa e o reflexo
        vc = buf.getBuffer(TiposDesenho.BRILHO);
        for (int i = 0; i < GL; i++) {
            for (int j = 0; j < GJ; j++) {
                int[][] ij = {{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j + 1}};
                for (int[] p : ij) {
                    double b = borda[p[0]][p[1]];
                    double baixo = Math.max(0, -uy[p[0]][p[1]]) * 0.35; // a parte de baixo pega mais o fogo
                    int a = (int) (255 * Math.min(1, Math.pow(b, 3.2) * 0.9 + Math.pow(b, 1.5) * baixo));
                    v(vc, m, OX + ux[p[0]][p[1]] * OR * 1.003, OY + uy[p[0]][p[1]] * OR * 1.003, OZ + uz[p[0]][p[1]] * OR * 1.003,
                            mix(FOGO, BRASA, b), a);
                }
            }
        }
        double rl = Math.sqrt(0.35 * 0.35 + 0.55 * 0.55 + 0.75 * 0.75);
        brilhoRedondo(vc, m, OX + 0.35 / rl * OR * 0.86, OY + 0.55 / rl * OR * 0.86, OZ + 0.75 / rl * OR * 0.86, OR * 0.11,
                0xfff2e0, 90, esq, cima);
        buf.endBatch(TiposDesenho.BRILHO);
    }

    private static void estrelas(VertexConsumer vc, Matrix4f m, double[][] ux, double[][] uy, double[][] uz, double[][] borda,
                                 double raio, double desloc, float rep, int cor, int alfa) {
        for (int i = 0; i < GL; i++) {
            for (int j = 0; j < GJ; j++) {
                int[][] ij = {{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j + 1}};
                for (int[] p : ij) {
                    float u = (float) ((p[1] / (double) GJ + desloc) * rep);
                    float w = (float) (p[0] / (double) GL);
                    int a = (int) (alfa * (0.3 + 0.7 * (1 - borda[p[0]][p[1]])));
                    vt(vc, m, OX + ux[p[0]][p[1]] * raio, OY + uy[p[0]][p[1]] * raio, OZ + uz[p[0]][p[1]] * raio, cor, a, u, w);
                }
            }
        }
    }
}
