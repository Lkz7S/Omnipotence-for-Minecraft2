package com.onipotencia.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.onipotencia.FormaAzathoth;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.List;

/**
 * O desenho de Azathoth (a geometria, quadro a quadro, sem modelo nem textura), como no quadro:
 *
 * - A cabeça é um buraco negro: a sombra (uma esfera preta, que engole o pescoço), o anel de fótons, o brilho da luz
 *   desviada passando por cima e por baixo da sombra, e o disco de acreção girando, mais claro do lado que vem na sua
 *   direção. É ele que ilumina o corpo (a luz quente vem de cima).
 * - O corpo: carapaça escura, cor de ferrugem, em placas que se sobrepõem (cada uma com a borda saliente), espinhos nas
 *   costas e nos lados, o pescoço anelado entrando no buraco negro.
 * - Oito patas cor de osso, articuladas, com nós nas juntas, espinhos e garras curvas: as de cima seguram o buraco negro.
 * - A boca-olho vermelha no peito: lábios de carne, duas fileiras de dentes e o fundo aceso.
 * - Dezenas de tentáculos e fios escuros pendendo do abdômen, ondulando e se arrastando atrás dele.
 * - As rochas do que ele devorou girando num redemoinho e caindo no buraco negro.
 * - Olhos fechados ao longo do corpo, que só se abrem quando ele acorda.
 *
 * Tudo relativo ao coração dele (a matriz já está no lugar). Passe SOLIDO (esconde o que está atrás) e passe BRILHO
 * (luz somada).
 */
public final class DesenhoAzathoth {
    private DesenhoAzathoth() {}

    /** Um tentáculo que saiu atrás de comida: o alvo (relativo ao coração), o quanto já saiu (0 a 1) e um número dele. */
    public record Golpe(Vec3 alvo, double sai, double raio, int n) {}

    /**
     * O que o desenho precisa neste quadro.
     *
     * @param cam      a câmera, relativa ao coração
     * @param esq      a esquerda da câmera
     * @param cimaTela o alto da câmera
     * @param aparente o tamanho aparente (raio / distância): menos detalhe de longe
     */
    public record Quadro(FormaAzathoth.Corpo c, Vec3 cam, Vec3 esq, Vec3 cimaTela, double aparente, List<Golpe> golpes) {}

    // =====================================================================
    // As cores (tiradas do quadro)
    // =====================================================================

    private static final int CARAPACA = 0x4E2618, CARAPACA_BORDA = 0x8A5236, FENDA = 0x1C0C08, BARRIGA = 0x6E2E1E,
            PESCOCO = 0x3C2018, OSSO = 0xA6927A, OSSO_JUNTA = 0x5A4636, GARRA = 0xCFC0A2, GARRA_PONTA = 0x3A2A22,
            TENTACULO = 0x4A322C, TENTACULO_PONTA = 0x2A1C1C, FIO = 0x3A2826, LABIO = 0x7E2418, DENTE = 0xE8DCBE,
            DENTE_RAIZ = 0x8C6A4E;
    private static final int[] ROCHAS = {0x8C8274, 0xA89C8A, 0x6E665C, 0xB8AA96, 0x7C6E60, 0x5E5650};

    // =====================================================================
    // A luz: o disco de acreção lá em cima (quente) e o brilho frio do espaço na beirada
    // =====================================================================

    private static int luz(Quadro q, int cor, Vec3 p, Vec3 n) {
        FormaAzathoth.Corpo c = q.c();
        double lx = c.cabeca.x - p.x, ly = c.cabeca.y - p.y, lz = c.cabeca.z - p.z;
        double ll = Math.sqrt(lx * lx + ly * ly + lz * lz);
        double dif = 0, perto = 1;
        if (ll > 1.0E-6) {
            dif = Math.max(0, (n.x * lx + n.y * ly + n.z * lz) / ll);
            double rel = ll / (c.raio * 0.9);
            perto = 1.0 / (1.0 + rel * rel);
        }
        // um pouco de luz do céu, de cima
        double ceu = Math.max(0, n.y) * 0.12;
        double vx = q.cam().x - p.x, vy = q.cam().y - p.y, vz = q.cam().z - p.z;
        double vl = Math.sqrt(vx * vx + vy * vy + vz * vz);
        double borda = vl < 1.0E-6 ? 0 : Math.pow(1.0 - Math.abs((n.x * vx + n.y * vy + n.z * vz) / vl), 2.5);
        double k = 0.2 + ceu + (1.1 + 0.8 * c.acorda) * dif * perto;
        int r = (int) (((cor >> 16) & 255) * k * 1.08 + borda * 40);
        int g = (int) (((cor >> 8) & 255) * k * 0.93 + borda * 26);
        int b = (int) ((cor & 255) * k * 0.76 + borda * 66);
        return (Mth.clamp(r, 0, 255) << 16) | (Mth.clamp(g, 0, 255) << 8) | Mth.clamp(b, 0, 255);
    }

    private static int misturar(int a, int b, double f) {
        f = Mth.clamp(f, 0.0, 1.0);
        int r = (int) Mth.lerp(f, (a >> 16) & 255, (b >> 16) & 255);
        int g = (int) Mth.lerp(f, (a >> 8) & 255, (b >> 8) & 255);
        int bb = (int) Mth.lerp(f, a & 255, b & 255);
        return (r << 16) | (g << 8) | bb;
    }

    private static int escurecer(int cor, double f) {
        int r = (int) Mth.clamp(((cor >> 16) & 255) * f, 0, 255), g = (int) Mth.clamp(((cor >> 8) & 255) * f, 0, 255),
                b = (int) Mth.clamp((cor & 255) * f, 0, 255);
        return (r << 16) | (g << 8) | b;
    }

    // =====================================================================
    // O passe sólido
    // =====================================================================

    public static void solido(Matrix4f m, VertexConsumer vc, Quadro q) {
        FormaAzathoth.Corpo c = q.c();
        boolean naCabeca = q.cam().distanceTo(c.cabeca) < c.horizonte * 2.5;
        if (!naCabeca) sombra(m, vc, c);
        corpo(m, vc, q);
        espinhos(m, vc, q);
        for (int i = 0; i < FormaAzathoth.MEMBROS; i++) pata(m, vc, q, i);
        boca(m, vc, q);
        olhos(m, vc, q);
        tentaculos(m, vc, q);
        golpes(m, vc, q);
        rochas(m, vc, q);
    }

    // ---------------- A sombra do buraco negro ----------------

    private static void sombra(Matrix4f m, VertexConsumer vc, FormaAzathoth.Corpo c) {
        esferaSimples(m, vc, c.cabeca, c.horizonte, 18, 0x000000, 255);
    }

    // ---------------- O corpo (a carapaça em placas) ----------------

    private static void corpo(Matrix4f m, VertexConsumer vc, Quadro q) {
        FormaAzathoth.Corpo c = q.c();
        int aneis = q.aparente() > 0.25 ? 150 : (q.aparente() > 0.08 ? 96 : 56);
        int volta = q.aparente() > 0.25 ? 28 : 18;
        int sem = c.semente;
        double comp = 0;
        for (int k = 0; k < FormaAzathoth.ESPINHA; k++) comp += c.espinha[k].distanceTo(c.espinha[k + 1]);
        double ds = 1.0 / aneis;
        Vec3[][] p = new Vec3[aneis + 1][volta + 1];
        int[][] cor = new int[aneis + 1][volta + 1];
        for (int i = 0; i <= aneis; i++) {
            double s = (double) i / aneis;
            Vec3 e = c.eixo(s);
            Vec3[] sec = c.secao(s);
            double g = c.grossuraEm(s) * FormaAzathoth.placa(s);
            double g0 = c.grossuraEm(Math.max(0, s - ds)) * FormaAzathoth.placa(Math.max(0, s - ds)),
                    g1 = c.grossuraEm(Math.min(1, s + ds)) * FormaAzathoth.placa(Math.min(1, s + ds));
            // a inclinação da superfície ao longo do corpo (é ela que acende a borda de cada placa)
            double incl = Mth.clamp((g1 - g0) / (2 * ds * comp), -3.0, 3.0);
            double naPlaca = FormaAzathoth.naPlaca(s);
            for (int j = 0; j <= volta; j++) {
                double ang = 2 * Math.PI * j / volta;
                double el = FormaAzathoth.Corpo.elipse(ang);
                double ca = Math.cos(ang), sa = Math.sin(ang);
                double calombo = FormaAzathoth.perlin(s * 26 + sem * 0.001, ca * 2.2, sa * 2.2);
                double rugas = 1.0 + 0.08 * FormaAzathoth.perlin(s * 9 + sem * 0.001, ca * 1.3, sa * 1.3)
                        + 0.10 * Math.max(0, calombo) * Math.max(0, calombo) * 4
                        + 0.03 * FormaAzathoth.perlin(s * 70, ca * 3.1 + 7, sa * 3.1);
                Vec3 rad = FormaAzathoth.Corpo.radial(sec, ang);
                p[i][j] = e.add(rad.scale(g * el * rugas));
                Vec3 n = rad.subtract(sec[2].scale(incl)).normalize();
                int base;
                if (s < 0.1) {
                    base = misturar(PESCOCO, CARAPACA_BORDA, 0.5 + 0.5 * Math.sin(s * 150));
                } else {
                    base = naPlaca < 0.08 ? FENDA : misturar(CARAPACA, CARAPACA_BORDA, Math.pow(naPlaca, 1.6));
                    // a barriga (na frente) é mais vermelha
                    if (sa > 0.25) base = misturar(base, BARRIGA, (sa - 0.25) * 0.8);
                }
                double mancha = 0.85 + 0.3 * FormaAzathoth.perlin(s * 40 + 3, ca * 2, sa * 2 + sem * 0.0007);
                cor[i][j] = luz(q, escurecer(base, mancha), p[i][j], n);
            }
        }
        malha(m, vc, p, cor);
        // as pontas fechadas: o pescoço (dentro do buraco negro, mas quem vê de lá de dentro vê o próprio pescoço) e a cauda
        tampa(m, vc, q, p[0], c.eixo(0).subtract(c.secao(0)[2].scale(c.grossuraEm(0) * 0.7)), PESCOCO);
        tampa(m, vc, q, p[aneis], c.eixo(1).add(c.secao(1)[2].scale(c.grossuraEm(1) * 0.9)), FENDA);
    }

    /** Fecha um anel do corpo com uma cúpula até o ponto "ponta". */
    private static void tampa(Matrix4f m, VertexConsumer vc, Quadro q, Vec3[] anel, Vec3 ponta, int cor) {
        Vec3 meio = Vec3.ZERO;
        for (Vec3 p : anel) meio = meio.add(p);
        meio = meio.scale(1.0 / anel.length);
        Vec3 eixo = ponta.subtract(meio);
        Vec3 en = eixo.lengthSqr() < 1.0E-9 ? new Vec3(0, 1, 0) : eixo.normalize();
        int cp = luz(q, cor, ponta, en);
        for (int j = 0; j < anel.length - 1; j++) {
            Vec3 a = anel[j], b = anel[j + 1];
            Vec3 na = a.subtract(meio).normalize().add(en).normalize(), nb = b.subtract(meio).normalize().add(en).normalize();
            v(m, vc, a, luz(q, cor, a, na), 255);
            v(m, vc, b, luz(q, cor, b, nb), 255);
            v(m, vc, ponta, cp, 255);
            v(m, vc, ponta, cp, 255);
        }
    }

    /** Espinhos nas costas e nos lados, na borda de cada placa, apontando para fora e para a cauda. */
    private static void espinhos(Matrix4f m, VertexConsumer vc, Quadro q) {
        if (q.aparente() < 0.03) return;
        FormaAzathoth.Corpo c = q.c();
        double[] angs = {-Math.PI / 2, -Math.PI / 2 - 0.75, -Math.PI / 2 + 0.75, 0.15, Math.PI - 0.15};
        for (int j = 0; j < FormaAzathoth.PLACAS; j++) {
            double s = 0.1 + (j + 0.95) / FormaAzathoth.PLACAS * 0.9;
            if (s > 0.97) continue;
            Vec3 e = c.eixo(s);
            Vec3[] sec = c.secao(s);
            double g = c.grossuraEm(s) * FormaAzathoth.placa(s);
            for (int a = 0; a < angs.length; a++) {
                double hh = FormaAzathoth.h(c.semente, j * 10 + a, 71);
                if (a >= 3 && hh < 0.4) continue;
                double ang = angs[a] + (hh - 0.5) * 0.2;
                Vec3 rad = FormaAzathoth.Corpo.radial(sec, ang);
                Vec3 base = e.add(rad.scale(g * FormaAzathoth.Corpo.elipse(ang) * 0.97));
                Vec3 dir = rad.add(sec[2].scale(0.5)).normalize();
                double comp = c.raio * (a == 0 ? 0.045 : 0.03) * (0.7 + 0.6 * hh) * (1.25 - 0.7 * s);
                dente(m, vc, q, base, dir, comp, comp * 0.26, 0x5A3426, 0xC8B49A);
            }
        }
    }

    // ---------------- As patas ----------------

    private static void pata(Matrix4f m, VertexConsumer vc, Quadro q, int i) {
        FormaAzathoth.Corpo c = q.c();
        Vec3[] j = c.membro[i];
        double[] g = c.grossMembro[i];
        boolean perto = q.aparente() > 0.15;
        int volta = perto ? 10 : 6, seg = perto ? 10 : 5;
        Vec3 meioDoCorpo = c.eixo(0.3);
        // coxa, fêmur e tíbia: ossos compridos, um pouco curvos para fora, com o nó da junta na ponta de cada um
        for (int o = 0; o < 3; o++) {
            Vec3 eixo = j[o + 1].subtract(j[o]);
            double comp = eixo.length();
            if (comp < 1.0E-6) continue;
            Vec3 en = eixo.scale(1.0 / comp);
            Vec3 fora = j[o].add(j[o + 1]).scale(0.5).subtract(meioDoCorpo);
            fora = fora.subtract(en.scale(fora.dot(en)));
            fora = fora.lengthSqr() < 1.0E-6 ? FormaAzathoth.perpendicular(en) : fora.normalize();
            double curva = comp * (o == 0 ? 0.02 : 0.055);
            Vec3[] pt = new Vec3[seg + 1];
            double[] gr = new double[seg + 1];
            int[] cor = new int[seg + 1];
            for (int k = 0; k <= seg; k++) {
                double f = (double) k / seg;
                pt[k] = j[o].add(eixo.scale(f)).add(fora.scale(Math.sin(Math.PI * f) * curva));
                // o osso afina no meio e engrossa nas juntas (o nó)
                double no = Math.pow(1 - f, 8) * 0.35 + Math.pow(f, 10) * 0.45;
                gr[k] = Mth.lerp(f, g[o], g[o + 1]) * (0.85 + no + 0.04 * Math.sin(f * 17 + o * 3));
                double junta = Math.max(Math.pow(1 - f, 6), Math.pow(f, 6));
                cor[k] = misturar(OSSO, OSSO_JUNTA, junta * 0.85 + 0.1 * Math.sin(f * 23 + o));
            }
            tubo(m, vc, q, pt, gr, cor, volta);
            // espinhos pequenos no fêmur e na tíbia, virados para fora
            if (o > 0 && perto) {
                for (int e = 1; e <= 3; e++) {
                    double f = e / 4.0;
                    Vec3 b0 = j[o].add(eixo.scale(f)).add(fora.scale(Math.sin(Math.PI * f) * curva));
                    double gg = Mth.lerp(f, g[o], g[o + 1]);
                    double cp = gg * 2.4;
                    dente(m, vc, q, b0.add(fora.scale(gg * 0.75)), fora.add(en.scale(0.7)).normalize(), cp, cp * 0.2, OSSO_JUNTA, GARRA);
                }
            }
        }
        // a garra: um gancho curvo, afinando até a ponta escura
        Vec3 a = j[3], b = j[4];
        Vec3 d = b.subtract(a);
        double l = d.length();
        if (l < 1.0E-6) return;
        Vec3 dn = d.scale(1.0 / l);
        Vec3 curva = c.cabeca.subtract(a);
        curva = curva.subtract(dn.scale(curva.dot(dn)));
        curva = curva.lengthSqr() < 1.0E-6 ? FormaAzathoth.perpendicular(dn) : curva.normalize();
        Vec3 controle = a.add(d.scale(0.5)).subtract(curva.scale(l * 0.25));
        int sg = perto ? 8 : 4;
        Vec3[] pt = new Vec3[sg + 1];
        double[] gr = new double[sg + 1];
        int[] cor = new int[sg + 1];
        for (int k = 0; k <= sg; k++) {
            double f = (double) k / sg, u = 1 - f;
            pt[k] = a.scale(u * u).add(controle.scale(2 * u * f)).add(b.scale(f * f));
            gr[k] = Math.max(0.1, g[3] * 0.95 * (1 - f * 0.9));
            cor[k] = misturar(GARRA, GARRA_PONTA, Math.pow(f, 2.0));
        }
        tubo(m, vc, q, pt, gr, cor, volta);
    }

    // ---------------- A boca-olho no peito ----------------

    /**
     * Um ponto perto do peito levado para a pele (a carapaça curva), mais "sobe" para fora. Assim a borda da boca acompanha
     * o corpo em vez de ficar num plano saindo dele.
     */
    private static Vec3 naPele(FormaAzathoth.Corpo c, Vec3 p, double comp, double sobe) {
        Vec3[] sec0 = c.secao(FormaAzathoth.PEITO);
        double s = FormaAzathoth.PEITO + p.subtract(c.eixo(FormaAzathoth.PEITO)).dot(sec0[2]) / Math.max(1.0, comp);
        s = Mth.clamp(s, 0.0, 1.0);
        Vec3 e = c.eixo(s);
        Vec3[] sec = c.secao(s);
        Vec3 d = p.subtract(e);
        double ang = Math.atan2(d.dot(sec[0]), d.dot(sec[1]));
        Vec3 rad = FormaAzathoth.Corpo.radial(sec, ang);
        double g = c.grossuraEm(s) * FormaAzathoth.placa(s) * FormaAzathoth.Corpo.elipse(ang);
        return e.add(rad.scale(g + sobe));
    }

    /**
     * A boca-olho, como no quadro: uma esfera vermelha acesa por dentro, metida no peito (só a metade de fora aparece), com
     * raios escuros saindo do meio; em volta, a borda de carne enrugada, presa à pele, e uma coroa de dentes curvos virados
     * para o meio. Acordando, o meio vira uma pupila em fenda.
     */
    private static void boca(Matrix4f m, VertexConsumer vc, Quadro q) {
        FormaAzathoth.Corpo c = q.c();
        Vec3 n = c.bocaN;
        Vec3[] sec = c.secao(FormaAzathoth.PEITO);
        Vec3 u = sec[1], w = n.cross(u).normalize();
        double rb = c.raioBoca, ab = c.abertura, t = c.t;
        double comp = 0;
        for (int k = 0; k < FormaAzathoth.ESPINHA; k++) comp += c.espinha[k].distanceTo(c.espinha[k + 1]);
        boolean perto = q.aparente() > 0.15;
        // a esfera: o centro um pouco para dentro da pele, para que só a calota de fora apareça
        Vec3 pele = naPele(c, c.boca, comp, 0);
        Vec3 o = pele.subtract(n.scale(rb * 0.45));
        double ro = rb * (0.98 + 0.04 * Math.sin(t * 2.2));
        int lat = perto ? 14 : 8, lon = perto ? 64 : 32;
        Vec3[][] p = new Vec3[lat + 1][lon + 1];
        int[][] cor = new int[lat + 1][lon + 1];
        double brilho = 0.85 + 0.15 * Math.sin(t * 2.2) + 0.2 * c.fome;
        for (int i = 0; i <= lat; i++) {
            double teta = (Math.PI * 0.62) * i / lat; // da ponta (0) até um pouco além do equador
            double st = Math.sin(teta), ct = Math.cos(teta);
            for (int j = 0; j <= lon; j++) {
                double fi = 2 * Math.PI * j / lon;
                Vec3 dir = n.scale(ct).add(u.scale(st * Math.cos(fi))).add(w.scale(st * Math.sin(fi)));
                p[i][j] = o.add(dir.scale(ro));
                double r01 = teta / (Math.PI * 0.62);
                int base = r01 < 0.25 ? misturar(0xFFF0C0, 0xFFA040, r01 / 0.25)
                        : (r01 < 0.65 ? misturar(0xFFA040, 0xE0300C, (r01 - 0.25) / 0.4) : misturar(0xE0300C, 0x3A0604, (r01 - 0.65) / 0.35));
                // os raios escuros, do meio para a borda, tremendo devagar
                double raio = Math.abs(Math.sin(fi * 9 + 0.6 * Math.sin(teta * 5 + t * 0.7) + FormaAzathoth.h(c.semente, 1, 83) * 6));
                double veia = r01 < 0.12 ? 1.0 : 0.62 + 0.38 * Math.pow(raio, 0.35);
                cor[i][j] = escurecer(base, veia * brilho);
            }
        }
        malha(m, vc, p, cor);
        // acordando: a pupila em fenda, preta, no meio
        if (c.acorda > 0.05) {
            Vec3 topo = o.add(n.scale(ro * 1.003));
            elipse(m, vc, topo, w, u, ro * 0.1 * (0.4 + 0.6 * c.acorda), ro * 0.55, 0x050000, 0x1A0200);
        }
        // a borda de carne: um anel enrugado, preso à pele em volta da esfera
        int volta = perto ? 48 : 24, tubo = perto ? 8 : 5;
        double rAnel = ro * (0.86 + 0.12 * ab), rt = rb * (0.2 - 0.06 * ab);
        Vec3[][] a = new Vec3[volta + 1][tubo + 1];
        int[][] ca = new int[volta + 1][tubo + 1];
        for (int i = 0; i <= volta; i++) {
            double fi = 2 * Math.PI * i / volta;
            Vec3 rad = u.scale(Math.cos(fi)).add(w.scale(Math.sin(fi)));
            double ruga = 1.0 + 0.18 * Math.sin(fi * 11 + t * 0.4) + 0.1 * FormaAzathoth.perlin(fi * 3, t * 0.2, 1.7);
            Vec3 centroTubo = naPele(c, pele.add(rad.scale(rAnel)), comp, rt * 0.35);
            Vec3 normal = centroTubo.subtract(naPele(c, centroTubo, comp, -1.0)).normalize();
            Vec3 radT = rad.subtract(normal.scale(rad.dot(normal))).normalize();
            for (int k = 0; k <= tubo; k++) {
                double be = 2 * Math.PI * k / tubo;
                Vec3 nn = radT.scale(Math.cos(be)).add(normal.scale(Math.sin(be)));
                a[i][k] = centroTubo.add(nn.scale(rt * ruga));
                ca[i][k] = luz(q, misturar(LABIO, 0x2A0806, 0.45 - 0.45 * Math.sin(be)), a[i][k], nn);
            }
        }
        malha(m, vc, a, ca);
        // a coroa de dentes, saindo da borda e curvando para o meio
        int quantos = q.aparente() > 0.08 ? 26 : 14;
        for (int k = 0; k < quantos; k++) {
            double fi = 2 * Math.PI * (k + 0.5) / quantos;
            Vec3 rad = u.scale(Math.cos(fi)).add(w.scale(Math.sin(fi)));
            double hh = FormaAzathoth.h(c.semente, k, 81);
            Vec3 base = naPele(c, pele.add(rad.scale(rAnel * 0.98)), comp, rt * 0.5);
            Vec3 dir = rad.scale(-0.75).add(n.scale(0.65)).normalize();
            double cd = rb * (0.24 + 0.12 * hh) * (0.8 + 0.5 * ab);
            dente(m, vc, q, base, dir, cd, cd * 0.22, DENTE_RAIZ, DENTE);
        }
    }

    // ---------------- Os olhos ao longo do corpo (fechados; acordando, se abrem) ----------------

    private static final int OLHOS = 22;

    private record Olho(Vec3 centro, Vec3 n, Vec3 u, Vec3 w, double tam) {}

    private static Olho olho(FormaAzathoth.Corpo c, int i) {
        double h1 = FormaAzathoth.h(c.semente, i, 91), h2 = FormaAzathoth.h(c.semente, i, 92), h3 = FormaAzathoth.h(c.semente, i, 93);
        double s = 0.14 + 0.76 * h1;
        double ang = (h2 < 0.5 ? 1 : -1) * (0.1 + 1.2 * ((h2 * 2) % 1.0));
        if (Math.abs(s - FormaAzathoth.PEITO) < 0.09 && Math.abs(ang - Math.PI / 2) < 0.9) return null; // a boca está aí
        Vec3[] sec = c.secao(s);
        Vec3 rad = FormaAzathoth.Corpo.radial(sec, ang);
        double g = c.grossuraEm(s) * FormaAzathoth.placa(s) * FormaAzathoth.Corpo.elipse(ang);
        Vec3 centro = c.eixo(s).add(rad.scale(g * 1.01));
        Vec3 u = sec[2].cross(rad).normalize(), w = rad.cross(u).normalize();
        return new Olho(centro, rad, u, w, c.raio * (0.010 + 0.012 * h3));
    }

    private static void olhos(Matrix4f m, VertexConsumer vc, Quadro q) {
        FormaAzathoth.Corpo c = q.c();
        if (q.aparente() < 0.04 && c.acorda <= 0) return;
        double ac = c.acorda;
        for (int i = 0; i < OLHOS; i++) {
            Olho o = olho(c, i);
            if (o == null) continue;
            double abre = Mth.clamp(ac * 1.4 - FormaAzathoth.h(c.semente, i, 94) * 0.4, 0.0, 1.0);
            double tam = o.tam() * (1 + 0.5 * ac);
            if (abre < 0.04) {
                // uma fenda fechada (ele é cego)
                elipse(m, vc, o.centro(), o.u(), o.w(), tam, tam * 0.08, 0x120604, 0x241008);
                continue;
            }
            elipse(m, vc, o.centro(), o.u(), o.w(), tam * 1.1, tam * 0.7 * abre * 1.1, 0x4A140C, 0x2A0806);
            Vec3 f = o.centro().add(o.n().scale(tam * 0.02));
            elipse(m, vc, f, o.u(), o.w(), tam, tam * 0.66 * abre, 0xF0DCB0, 0xB08A60);
            Vec3 para = q.cam().subtract(o.centro());
            double pu = para.dot(o.u()), pw = para.dot(o.w()), l = Math.sqrt(pu * pu + pw * pw);
            Vec3 olhar = l < 1.0E-6 ? Vec3.ZERO : o.u().scale(pu / l * 0.3 * tam).add(o.w().scale(pw / l * 0.18 * tam * abre));
            Vec3 iris = f.add(o.n().scale(tam * 0.02)).add(olhar);
            elipse(m, vc, iris, o.u(), o.w(), tam * 0.36, tam * 0.36 * abre, 0xFFB040, 0xC02810);
            elipse(m, vc, iris.add(o.n().scale(tam * 0.02)), o.u(), o.w(), tam * 0.06, tam * 0.3 * abre, 0x080000, 0x140000);
        }
    }

    // ---------------- Tentáculos e fios ----------------

    private static void tentaculos(Matrix4f m, VertexConsumer vc, Quadro q) {
        FormaAzathoth.Corpo c = q.c();
        double ap = q.aparente();
        int seg = ap > 0.25 ? 22 : (ap > 0.08 ? 16 : 10), volta = ap > 0.25 ? 8 : 6;
        for (int i = 0; i < FormaAzathoth.TENTACULOS; i++) {
            Vec3[] pt = new Vec3[seg + 1];
            double[] gr = new double[seg + 1];
            int[] cor = new int[seg + 1];
            for (int k = 0; k <= seg; k++) {
                double s = (double) k / seg;
                pt[k] = c.tentaculo(i, s);
                gr[k] = c.grossTentaculo(i, s);
                double faixa = 0.5 + 0.5 * Math.sin(s * 34 - c.t * 0.8 + i);
                cor[k] = misturar(misturar(TENTACULO, 0x56403A, faixa * 0.35 * (1 - s)), TENTACULO_PONTA, s);
            }
            tubo(m, vc, q, pt, gr, cor, volta);
        }
        if (ap < 0.025) return;
        int fios = ap > 0.08 ? FormaAzathoth.FIOS : FormaAzathoth.FIOS / 2;
        int sf = ap > 0.25 ? 16 : 10;
        for (int i = 0; i < fios; i++) {
            Vec3[] pt = new Vec3[sf + 1];
            double[] gr = new double[sf + 1];
            int[] cor = new int[sf + 1];
            for (int k = 0; k <= sf; k++) {
                double s = (double) k / sf;
                pt[k] = c.fio(i, s);
                gr[k] = c.grossFio(i, s);
                cor[k] = misturar(FIO, TENTACULO_PONTA, s);
            }
            tubo(m, vc, q, pt, gr, cor, 5);
        }
    }

    // ---------------- Os tentáculos que saem atrás de comida ----------------

    /** O caminho do golpe: sai do abdômen, faz um arco e chega no alvo (só a parte que já saiu). */
    private static Vec3[] caminhoDoGolpe(FormaAzathoth.Corpo c, Golpe g, int seg) {
        double s = 0.55 + 0.3 * FormaAzathoth.h(c.semente, g.n(), 61);
        Vec3 e = c.eixo(s);
        Vec3[] sec = c.secao(s);
        Vec3 para = g.alvo().subtract(e);
        Vec3 plano = para.subtract(sec[2].scale(para.dot(sec[2])));
        plano = plano.lengthSqr() < 1.0E-9 ? sec[0] : plano.normalize();
        Vec3 base = e.add(plano.scale(c.grossuraEm(s) * 0.9));
        Vec3 vao = g.alvo().subtract(base);
        double comp = vao.length();
        Vec3 lado = FormaAzathoth.perpendicular(vao.scale(1.0 / Math.max(1.0E-6, comp)));
        Vec3 controle = base.add(vao.scale(0.5)).add(0, comp * 0.22, 0)
                .add(lado.scale(Math.sin(c.t * 1.7 + g.n() * 2.3) * comp * 0.12)).add(plano.scale(comp * 0.15));
        Vec3[] pt = new Vec3[seg + 1];
        for (int k = 0; k <= seg; k++) {
            double sk = g.sai() * k / seg, a = 1 - sk;
            Vec3 b = base.scale(a * a).add(controle.scale(2 * a * sk)).add(g.alvo().scale(sk * sk));
            pt[k] = b.add(lado.scale(Math.sin(sk * 9 - c.t * 4 + g.n()) * comp * 0.015 * sk));
        }
        return pt;
    }

    private static void golpes(Matrix4f m, VertexConsumer vc, Quadro q) {
        FormaAzathoth.Corpo c = q.c();
        int seg = 28;
        for (Golpe g : q.golpes()) {
            if (g.sai() <= 0.01) continue;
            Vec3[] pt = caminhoDoGolpe(c, g, seg);
            double g0 = Math.max(1.2, c.raio * 0.028), g1 = Math.max(0.6, Math.min(g.raio() * 0.35, c.raio * 0.01));
            double[] gr = new double[seg + 1];
            int[] cor = new int[seg + 1];
            for (int k = 0; k <= seg; k++) {
                double sk = (double) k / seg;
                gr[k] = Mth.lerp(sk, g0, g1);
                double faixa = 0.5 + 0.5 * Math.sin(sk * 30 - c.t * 5 + g.n());
                cor[k] = misturar(misturar(TENTACULO, 0x6A4038, faixa * 0.5), 0xB02A14, sk > 0.85 ? (sk - 0.85) / 0.15 : 0);
            }
            tubo(m, vc, q, pt, gr, cor, 8);
        }
    }

    // ---------------- As rochas do redemoinho ----------------

    private static void rochas(Matrix4f m, VertexConsumer vc, Quadro q) {
        FormaAzathoth.Corpo c = q.c();
        double ap = q.aparente();
        if (ap < 0.02) return;
        int n = ap > 0.2 ? 150 : (ap > 0.06 ? 100 : 60), lat = ap > 0.2 ? 5 : 3;
        Vec3 N = c.disco, d1 = FormaAzathoth.perpendicular(N), d2 = N.cross(d1).normalize();
        double R = c.raio, t = c.t;
        for (int i = 0; i < n; i++) {
            Vec3 p = rocha(c, i, N, d1, d2);
            if (p == null) continue;
            double h6 = FormaAzathoth.h(c.semente, i, 46);
            double fi = fase(c, i);
            double tam = R * (0.008 + 0.035 * Math.pow(h6, 2.5)) * (1 - Math.pow(fi, 4)) * Math.min(1.0, fi / 0.03);
            if (tam < 0.25) continue;
            int cor = ROCHAS[(int) (FormaAzathoth.h(c.semente, i, 47) * ROCHAS.length) % ROCHAS.length];
            pedra(m, vc, q, p, tam, lat, i * 31 + c.semente % 1000, t * (0.1 + 0.3 * h6), cor);
        }
    }

    /** Em que ponto da queda a rocha i está (0 = longe, entrando no redemoinho; 1 = caindo no buraco negro). */
    private static double fase(FormaAzathoth.Corpo c, int i) {
        double h1 = FormaAzathoth.h(c.semente, i, 41), h2 = FormaAzathoth.h(c.semente, i, 42);
        double f = h1 + c.t / (150.0 + 150.0 * h2);
        return f - Math.floor(f);
    }

    private static Vec3 rocha(FormaAzathoth.Corpo c, int i, Vec3 N, Vec3 d1, Vec3 d2) {
        double R = c.raio;
        double h3 = FormaAzathoth.h(c.semente, i, 43), h4 = FormaAzathoth.h(c.semente, i, 44), h5 = FormaAzathoth.h(c.semente, i, 45);
        double fi = fase(c, i);
        double rho = R * (0.36 + 1.5 * Math.pow(1 - fi, 1.3));
        // gira mais rápido quanto mais perto do buraco negro
        double th = h3 * Math.PI * 2 + 22.5 * fi / Math.pow(1.12 - fi, 0.8);
        double z = R * (-1.3 + 1.6 * h4) * Math.pow(1 - fi, 1.5) + R * 0.04 * Math.sin(th * 2 + h5 * 6) * (1 - fi);
        return c.cabeca.add(d1.scale(Math.cos(th) * rho)).add(d2.scale(Math.sin(th) * rho)).add(N.scale(z));
    }

    /** Uma rocha: uma esfera amassada pelo ruído, girando devagar, com luz e sombra. */
    private static void pedra(Matrix4f m, VertexConsumer vc, Quadro q, Vec3 c, double tam, int lat, int sem, double giro, int cor) {
        int lon = lat * 2;
        Vec3[][] p = new Vec3[lat + 1][lon + 1];
        int[][] cores = new int[lat + 1][lon + 1];
        double cg = Math.cos(giro), sg = Math.sin(giro), o = (sem % 97) * 1.37;
        for (int i = 0; i <= lat; i++) {
            double teta = Math.PI * i / lat, st = Math.sin(teta), ct = Math.cos(teta);
            for (int j = 0; j <= lon; j++) {
                double fi = 2 * Math.PI * j / lon;
                double nx = st * Math.cos(fi), ny = ct, nz = st * Math.sin(fi);
                double amassa = 1.0 + 0.38 * FormaAzathoth.perlin(nx * 1.4 + o, ny * 1.4, nz * 1.4 - o)
                        + 0.12 * FormaAzathoth.perlin(nx * 3.7 - o, ny * 3.7 + o, nz * 3.7);
                double rx = nx * cg - nz * sg, rz = nx * sg + nz * cg;
                Vec3 n = new Vec3(rx, ny, rz);
                p[i][j] = c.add(n.scale(tam * amassa));
                cores[i][j] = luz(q, cor, p[i][j], n);
            }
        }
        malha(m, vc, p, cores);
    }

    // =====================================================================
    // O véu: o disco de acreção também misturado (não só somado), para aparecer de dia contra o céu claro
    // =====================================================================

    public static void veu(Matrix4f m, VertexConsumer vc, Quadro q) {
        FormaAzathoth.Corpo c = q.c();
        if (q.cam().distanceTo(c.cabeca) < c.horizonte * 2.5) return;
        Vec3 o = c.cabeca;
        double rh = c.horizonte;
        Vec3 N = c.disco, d1 = FormaAzathoth.perpendicular(N), d2 = N.cross(d1).normalize();
        int fatias = q.aparente() > 0.05 ? 96 : 48;
        double[] raios = {1.3, 1.9, 2.6, 3.6};
        int[] cores = {0xFFE6B0, 0xFFA050, 0xD04A14, 0x6A1A08};
        int[] alfas = {150, 120, 70, 0};
        for (int a = 0; a < raios.length - 1; a++) {
            for (int j = 0; j < fatias; j++) {
                double f0 = 2 * Math.PI * j / fatias, f1 = 2 * Math.PI * (j + 1) / fatias;
                double b0 = 0.8 + 0.2 * Math.sin(f0 * 3 + c.t * 0.9), b1 = 0.8 + 0.2 * Math.sin(f1 * 3 + c.t * 0.9);
                v(m, vc, discoPonto(o, d1, d2, f0, raios[a] * rh), cores[a], (int) (alfas[a] * b0));
                v(m, vc, discoPonto(o, d1, d2, f0, raios[a + 1] * rh), cores[a + 1], (int) (alfas[a + 1] * b0));
                v(m, vc, discoPonto(o, d1, d2, f1, raios[a + 1] * rh), cores[a + 1], (int) (alfas[a + 1] * b1));
                v(m, vc, discoPonto(o, d1, d2, f1, raios[a] * rh), cores[a], (int) (alfas[a] * b1));
            }
        }
    }

    // =====================================================================
    // O passe de luz
    // =====================================================================

    public static void brilho(Matrix4f m, VertexConsumer vc, Quadro q) {
        FormaAzathoth.Corpo c = q.c();
        boolean naCabeca = q.cam().distanceTo(c.cabeca) < c.horizonte * 2.5;
        if (!naCabeca) buracoNegro(m, vc, q);
        brilhoDaBoca(m, vc, q);
        olhosAcesos(m, vc, q);
        pontasDosGolpes(m, vc, q);
    }

    // ---------------- O buraco negro ----------------

    private static void buracoNegro(Matrix4f m, VertexConsumer vc, Quadro q) {
        FormaAzathoth.Corpo c = q.c();
        Vec3 o = c.cabeca, l = q.esq(), u = q.cimaTela();
        double rh = c.horizonte, ac = c.acorda, t = c.t;
        double forte = 1.0 + 1.2 * ac;
        Vec3 N = c.disco, d1 = FormaAzathoth.perpendicular(N), d2 = N.cross(d1).normalize();
        Vec3 ver = q.cam().subtract(o);
        double dv = ver.length();
        ver = dv < 1.0E-6 ? N : ver.scale(1.0 / dv);
        // o disco de acreção: branco no meio, laranja, vermelho e sumindo; mais claro do lado que vem para você
        int fatias = q.aparente() > 0.05 ? 120 : 64;
        double[] raios = {1.3, 1.55, 1.9, 2.4, 3.0, 3.6};
        for (int a = 0; a < raios.length - 1; a++) {
            for (int j = 0; j < fatias; j++) {
                double f0 = 2 * Math.PI * j / fatias, f1 = 2 * Math.PI * (j + 1) / fatias;
                Vec3 p00 = discoPonto(o, d1, d2, f0, raios[a] * rh), p01 = discoPonto(o, d1, d2, f1, raios[a] * rh),
                        p10 = discoPonto(o, d1, d2, f0, raios[a + 1] * rh), p11 = discoPonto(o, d1, d2, f1, raios[a + 1] * rh);
                vDisco(m, vc, p00, f0, raios[a], d1, d2, ver, t, forte);
                vDisco(m, vc, p10, f0, raios[a + 1], d1, d2, ver, t, forte);
                vDisco(m, vc, p11, f1, raios[a + 1], d1, d2, ver, t, forte);
                vDisco(m, vc, p01, f1, raios[a], d1, d2, ver, t, forte);
            }
        }
        // a luz do disco de trás, desviada por cima e por baixo da sombra (mais forte onde o disco não está)
        double deFrente = Math.abs(N.dot(ver));
        double nl = N.dot(l), nu = N.dot(u), nn = Math.sqrt(nl * nl + nu * nu);
        if (nn < 1.0E-6) {
            nl = 0;
            nu = 1;
            nn = 1;
        }
        nl /= nn;
        nu /= nn;
        int fat = 96;
        for (int j = 0; j < fat; j++) {
            double f0 = 2 * Math.PI * j / fat, f1 = 2 * Math.PI * (j + 1) / fat;
            double a0 = arco(f0, nl, nu, deFrente) * forte, a1 = arco(f1, nl, nu, deFrente) * forte;
            Vec3 r0 = l.scale(Math.cos(f0)).add(u.scale(Math.sin(f0))), r1 = l.scale(Math.cos(f1)).add(u.scale(Math.sin(f1)));
            // o anel de fótons, fino e branco
            quad(m, vc, o.add(r0.scale(rh * 1.0)), o.add(r0.scale(rh * 1.06)), o.add(r1.scale(rh * 1.06)), o.add(r1.scale(rh * 1.0)),
                    0xFFFAF0, (int) Mth.clamp(255 * forte, 0, 255), 0xFFC070, 60);
            // o arco desviado
            quad(m, vc, o.add(r0.scale(rh * 1.05)), o.add(r0.scale(rh * 1.6)), o.add(r1.scale(rh * 1.6)), o.add(r1.scale(rh * 1.05)),
                    0xFFE0B0, (int) Mth.clamp(230 * a0, 0, 255), 0xFF6A20, 0, (int) Mth.clamp(230 * a1, 0, 255));
            // a névoa quente em volta (é ela que ilumina o corpo)
            quad(m, vc, o.add(r0.scale(rh * 1.0)), o.add(r0.scale(rh * 5.0)), o.add(r1.scale(rh * 5.0)), o.add(r1.scale(rh * 1.0)),
                    0xFF8A40, (int) Mth.clamp(34 * forte, 0, 255), 0x601808, 0);
        }
    }

    /** O brilho do arco desviado no ângulo f da tela: forte em cima e embaixo (onde o disco de trás aparece). */
    private static double arco(double f, double nl, double nu, double deFrente) {
        double d = Math.abs(Math.cos(f) * nl + Math.sin(f) * nu);
        return 0.12 + 0.88 * (deFrente + (1 - deFrente) * Math.pow(d, 2.0));
    }

    private static Vec3 discoPonto(Vec3 o, Vec3 d1, Vec3 d2, double f, double r) {
        return o.add(d1.scale(Math.cos(f) * r)).add(d2.scale(Math.sin(f) * r));
    }

    private static void vDisco(Matrix4f m, VertexConsumer vc, Vec3 p, double f, double rr, Vec3 d1, Vec3 d2, Vec3 ver, double t,
                               double forte) {
        // a temperatura: mais quente perto da sombra
        double quente = Mth.clamp((3.6 - rr) / 2.3, 0.0, 1.0);
        int cor = quente > 0.6 ? misturar(0xFFB050, 0xFFF4DC, (quente - 0.6) / 0.4) : misturar(0x8A1A08, 0xFFB050, quente / 0.6);
        // o gás gira: braços em espiral passando
        double espiral = 0.62 + 0.38 * Math.sin(f * 3 - Math.log(rr) * 9 + t * (2.4 / rr)) + 0.15 * Math.sin(f * 11 + t * 1.3 / rr)
                + 0.1 * Math.sin(rr * 23 + f * 2);
        // o lado que vem na sua direção brilha mais (Doppler)
        Vec3 vel = d2.scale(Math.cos(f)).subtract(d1.scale(Math.sin(f)));
        double doppler = 1.0 + 0.6 * vel.dot(ver);
        double borda = rr > 3.3 ? (3.6 - rr) / 0.3 : (rr < 1.4 ? 0.6 : 1.0);
        int a = (int) Mth.clamp(255 * espiral * doppler * borda * forte * (0.5 + 0.6 * quente), 0, 255);
        v(m, vc, p, cor, a);
    }

    // ---------------- A luz da boca, dos olhos e das pontas dos golpes ----------------

    private static void brilhoDaBoca(Matrix4f m, VertexConsumer vc, Quadro q) {
        FormaAzathoth.Corpo c = q.c();
        double pulso = 0.75 + 0.25 * Math.sin(c.t * 2.2);
        double forca = pulso * (0.85 + 0.5 * c.fome + 0.9 * c.acorda);
        Vec3 o = c.boca.add(c.bocaN.scale(c.raioBoca * 0.5));
        disco(m, vc, o, q.esq(), q.cimaTela(), c.raioBoca * (3.4 + c.acorda), 0xFF3010, (int) Mth.clamp(170 * forca, 0, 255));
        disco(m, vc, o, q.esq(), q.cimaTela(), c.raioBoca * 1.3, 0xFF8040, (int) Mth.clamp(160 * forca, 0, 255));
        disco(m, vc, o, q.esq(), q.cimaTela(), c.raioBoca * 0.5, 0xFFE0B0, (int) Mth.clamp(150 * forca, 0, 255));
    }

    private static void olhosAcesos(Matrix4f m, VertexConsumer vc, Quadro q) {
        FormaAzathoth.Corpo c = q.c();
        if (c.acorda <= 0.05) return;
        for (int i = 0; i < OLHOS; i++) {
            Olho o = olho(c, i);
            if (o == null) continue;
            double abre = Mth.clamp(c.acorda * 1.4 - FormaAzathoth.h(c.semente, i, 94) * 0.4, 0.0, 1.0);
            if (abre < 0.1) continue;
            disco(m, vc, o.centro().add(o.n().scale(o.tam() * 0.1)), o.u(), o.w(), o.tam() * 2.2, 0xFFA040, (int) (170 * abre));
        }
    }

    private static void pontasDosGolpes(Matrix4f m, VertexConsumer vc, Quadro q) {
        FormaAzathoth.Corpo c = q.c();
        for (Golpe g : q.golpes()) {
            if (g.sai() <= 0.01) continue;
            Vec3[] pt = caminhoDoGolpe(c, g, 28);
            double g1 = Math.max(0.6, Math.min(g.raio() * 0.35, c.raio * 0.01));
            disco(m, vc, pt[pt.length - 1], q.esq(), q.cimaTela(), g1 * 4.0, 0xFF5020, (int) (130 * g.sai()));
        }
    }

    // ---------------- A onda do despertar ----------------

    /** Uma casca de luz branca saindo dele (vista de fora; a borda brilha mais). */
    public static void ondaDoFim(Matrix4f m, VertexConsumer vc, double raio, Vec3 cam, double t) {
        int lat = 28, lon = lat * 2;
        Vec3[][] p = new Vec3[lat + 1][lon + 1];
        int[][] cor = new int[lat + 1][lon + 1];
        int[][] alfa = new int[lat + 1][lon + 1];
        double pulso = 0.85 + 0.15 * Math.sin(t * 0.9);
        for (int i = 0; i <= lat; i++) {
            double teta = Math.PI * i / lat, st = Math.sin(teta), ct = Math.cos(teta);
            for (int j = 0; j <= lon; j++) {
                double fi = 2 * Math.PI * j / lon;
                double nx = st * Math.cos(fi), ny = ct, nz = st * Math.sin(fi);
                p[i][j] = new Vec3(nx * raio, ny * raio, nz * raio);
                double vx = p[i][j].x - cam.x, vy = p[i][j].y - cam.y, vz = p[i][j].z - cam.z;
                double vl = Math.sqrt(vx * vx + vy * vy + vz * vz);
                double de = vl < 1.0E-6 ? 0 : Math.abs(nx * vx + ny * vy + nz * vz) / vl;
                double borda = Math.pow(1.0 - de, 2.0);
                alfa[i][j] = (int) Mth.clamp((30 + 200 * borda) * pulso, 0, 255);
                cor[i][j] = borda > 0.6 ? 0xFFFFFF : 0xE6D6FF;
            }
        }
        for (int i = 0; i < lat; i++) {
            for (int j = 0; j < lon; j++) {
                v(m, vc, p[i][j], cor[i][j], alfa[i][j]);
                v(m, vc, p[i + 1][j], cor[i + 1][j], alfa[i + 1][j]);
                v(m, vc, p[i + 1][j + 1], cor[i + 1][j + 1], alfa[i + 1][j + 1]);
                v(m, vc, p[i][j + 1], cor[i][j + 1], alfa[i][j + 1]);
            }
        }
    }

    // =====================================================================
    // Peças
    // =====================================================================

    /** Uma malha de quadradinhos (grade de pontos), opaca. */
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

    /** Um tubo pelos pontos, com a grossura e a cor de cada ponto, iluminado. */
    private static void tubo(Matrix4f m, VertexConsumer vc, Quadro q, Vec3[] pt, double[] grossura, int[] cor, int volta) {
        int seg = pt.length - 1;
        Vec3[][] anel = new Vec3[seg + 1][volta + 1];
        int[][] cores = new int[seg + 1][volta + 1];
        Vec3 a = null;
        for (int k = 0; k <= seg; k++) {
            Vec3 tg = pt[Math.min(seg, k + 1)].subtract(pt[Math.max(0, k - 1)]);
            tg = tg.lengthSqr() < 1.0E-12 ? new Vec3(0, 1, 0) : tg.normalize();
            // o anel gira junto com o tubo (sem torcer de repente)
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
                cores[k][i] = luz(q, cor[k], anel[k][i], n);
            }
        }
        malha(m, vc, anel, cores);
    }

    /** Uma esfera iluminada. */
    private static void esferaSombreada(Matrix4f m, VertexConsumer vc, Quadro q, Vec3 c, double raio, int lat, int cor) {
        int lon = lat * 2;
        Vec3[][] p = new Vec3[lat + 1][lon + 1];
        int[][] cores = new int[lat + 1][lon + 1];
        for (int i = 0; i <= lat; i++) {
            double teta = Math.PI * i / lat, st = Math.sin(teta), ct = Math.cos(teta);
            for (int j = 0; j <= lon; j++) {
                double fi = 2 * Math.PI * j / lon;
                Vec3 n = new Vec3(st * Math.cos(fi), ct, st * Math.sin(fi));
                p[i][j] = c.add(n.scale(raio));
                cores[i][j] = luz(q, cor, p[i][j], n);
            }
        }
        malha(m, vc, p, cores);
    }

    /** Um dente (ou espinho, ou garra pequena): uma pirâmide de quatro lados, clara na ponta. */
    private static void dente(Matrix4f m, VertexConsumer vc, Quadro q, Vec3 base, Vec3 dir, double comp, double largura, int raiz, int topo) {
        Vec3 e1 = FormaAzathoth.perpendicular(dir).scale(largura), e2 = dir.cross(e1.normalize()).scale(largura);
        Vec3 ponta = base.add(dir.scale(comp));
        Vec3[] pe = {base.add(e1), base.add(e2), base.subtract(e1), base.subtract(e2)};
        for (int k = 0; k < 4; k++) {
            Vec3 p0 = pe[k], p1 = pe[(k + 1) % 4];
            Vec3 n = p1.subtract(p0).cross(ponta.subtract(p0));
            n = n.lengthSqr() < 1.0E-12 ? dir : n.normalize();
            if (n.dot(p0.subtract(base)) < 0) n = n.scale(-1);
            int cr = luz(q, raiz, p0, n), ct = luz(q, topo, ponta, n);
            v(m, vc, p0, cr, 255);
            v(m, vc, p1, cr, 255);
            v(m, vc, ponta, ct, 255);
            v(m, vc, ponta, ct, 255);
        }
    }

    private static void elipse(Matrix4f m, VertexConsumer vc, Vec3 c, Vec3 u, Vec3 w, double a, double b, int corMeio, int corBorda) {
        int fatias = 24;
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

    /** Um disco de luz: forte no meio, sumindo na borda. */
    private static void disco(Matrix4f m, VertexConsumer vc, Vec3 c, Vec3 u, Vec3 w, double raio, int cor, int alfa) {
        int fatias = 24;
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

    private static void quad(Matrix4f m, VertexConsumer vc, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int c0, int a0, int c1, int a1) {
        quad(m, vc, a, b, c, d, c0, a0, c1, a1, a0);
    }

    /** Um quadrilátero de luz (dentro: a, d; fora: b, c), com o alfa de dentro podendo mudar de a para d. */
    private static void quad(Matrix4f m, VertexConsumer vc, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int c0, int a0, int c1, int a1, int a0d) {
        v(m, vc, a, c0, a0);
        v(m, vc, b, c1, a1);
        v(m, vc, c, c1, a1);
        v(m, vc, d, c0, a0d);
    }

    private static void esferaSimples(Matrix4f m, VertexConsumer vc, Vec3 c, double raio, int lat, int cor, int alfa) {
        int lon = lat * 2;
        for (int i = 0; i < lat; i++) {
            double t0 = Math.PI * i / lat, t1 = Math.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                double p0 = 2 * Math.PI * j / lon, p1 = 2 * Math.PI * (j + 1) / lon;
                v(m, vc, esfera(c, raio, t0, p0), cor, alfa);
                v(m, vc, esfera(c, raio, t1, p0), cor, alfa);
                v(m, vc, esfera(c, raio, t1, p1), cor, alfa);
                v(m, vc, esfera(c, raio, t0, p1), cor, alfa);
            }
        }
    }

    private static Vec3 esfera(Vec3 c, double r, double teta, double fi) {
        return new Vec3(c.x + r * Math.sin(teta) * Math.cos(fi), c.y + r * Math.cos(teta), c.z + r * Math.sin(teta) * Math.sin(fi));
    }

    private static void v(Matrix4f m, VertexConsumer vc, Vec3 p, int cor, int alfa) {
        vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor((cor >> 16) & 255, (cor >> 8) & 255, cor & 255, alfa);
    }
}
