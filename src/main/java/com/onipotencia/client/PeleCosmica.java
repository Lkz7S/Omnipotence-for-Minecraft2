package com.onipotencia.client;

/**
 * Peles cósmicas em alta (512x512, 8x a grade de 64), feitas na hora (Java puro, sem nada do jogo, para servir também
 * na prévia):
 * - steve(): a partir da textura do Steve do jogo (só para saber onde é camisa, calça, pele, cabelo, olhos), cada parte
 *   vira um pedaço de espaço: nebulosas em várias camadas, faixas de poeira escura, estrelas finas e estrelas grandes
 *   com brilho em cruz, uma galáxia em espiral no peito e os olhos acesos; o desenho do Steve continua dando para ver
 *   pelas cores de cada parte (camisa ciano, calça índigo, rosto magenta-violeta, cabelo de vazio);
 * - notch(): uma pele original, do zero: o "programador do cosmos": tudo de espaço escuro com nebulosa verde-azulada,
 *   linhas de código verde descendo pelo corpo, "{ }" aceso no peito e olhos verdes acesos.
 * As duas também dão o relevo (64x64, 0..255) para a camada 3D.
 */
public final class PeleCosmica {
    public static final int S = 8, T = 64 * S;

    private PeleCosmica() {}

    // =====================================================================
    // Ruído
    // =====================================================================

    private static float hash(int x, int y, int s) {
        int h = x * 374761393 + y * 668265263 + s * 1442695041;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / (float) 0xFFFFFF;
    }

    private static float ruido(float x, float y, int s) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
        float fx = x - xi, fy = y - yi;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        float a = hash(xi, yi, s), b = hash(xi + 1, yi, s), c = hash(xi, yi + 1, s), d = hash(xi + 1, yi + 1, s);
        return (a + (b - a) * fx) + ((c + (d - c) * fx) - (a + (b - a) * fx)) * fy;
    }

    private static float fbm(float x, float y, int s) {
        float soma = 0, amp = 0.5F, f = 1, total = 0;
        for (int o = 0; o < 5; o++) {
            soma += ruido(x * f, y * f, s + o * 17) * amp;
            total += amp;
            amp *= 0.5F;
            f *= 2.03F;
        }
        return soma / total;
    }

    private static float suave(float a, float b, float x) {
        float t = Math.max(0, Math.min(1, (x - a) / (b - a)));
        return t * t * (3 - 2 * t);
    }

    private static int argb(float r, float g, float b) {
        return 0xFF000000 | (lim(r) << 16) | (lim(g) << 8) | lim(b);
    }

    private static int lim(float v) {
        return Math.max(0, Math.min(255, Math.round(v)));
    }

    /** O espaço: fundo, duas nebulosas, poeira escura e estrelas. */
    private static float[] espaco(int X, int Y, float[] fundo, float[] a, float[] b, int semente, float estrelas) {
        float n1 = fbm(X / 42.0F, Y / 42.0F, semente), n2 = fbm(X / 17.0F + 50, Y / 17.0F, semente + 3), n3 = fbm(X / 85.0F, Y / 85.0F, semente + 7);
        float t1 = suave(0.42F, 0.82F, n1), t2 = suave(0.55F, 0.9F, n2);
        float[] c = {fundo[0] + a[0] * t1 * 0.95F + b[0] * t2 * 0.55F, fundo[1] + a[1] * t1 * 0.95F + b[1] * t2 * 0.55F,
                fundo[2] + a[2] * t1 * 0.95F + b[2] * t2 * 0.55F};
        float poeira = 0.7F + 0.3F * suave(0.3F, 0.7F, n3);
        for (int k = 0; k < 3; k++) c[k] *= poeira;
        // estrelas finas
        float h = hash(X, Y, semente + 11);
        if (h > 1 - 0.012F * estrelas) {
            float br = 0.65F + 0.35F * hash(X, Y, semente + 13);
            float azul = hash(X, Y, semente + 17);
            c = mix(c, new float[]{230 - 40 * azul, 235, 255}, br);
        }
        // estrelas grandes com brilho em cruz (uma por célula de 16, às vezes)
        int cx = Math.floorDiv(X, 16), cy = Math.floorDiv(Y, 16);
        if (hash(cx, cy, semente + 19) < 0.33F * estrelas) {
            int sx = cx * 16 + 3 + (int) (hash(cx, cy, semente + 23) * 10), sy = cy * 16 + 3 + (int) (hash(cx, cy, semente + 29) * 10);
            int dx = Math.abs(X - sx), dy = Math.abs(Y - sy);
            if (dx == 0 && dy == 0) c = new float[]{255, 255, 255};
            else if ((dx == 0 && dy <= 2) || (dy == 0 && dx <= 2)) c = mix(c, new float[]{220, 240, 255}, dx + dy == 1 ? 0.8F : 0.45F);
            else if (dx == 1 && dy == 1) c = mix(c, new float[]{200, 220, 255}, 0.25F);
        }
        return c;
    }

    private static float[] mix(float[] a, float[] b, float t) {
        return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }

    private static float[] bisel(float[] c, int i, int j) {
        float k = 1;
        if (i == 0 || j == 0) k = 1.07F;
        if (i == S - 1 || j == S - 1) k = 0.9F;
        return new float[]{c[0] * k, c[1] * k, c[2] * k};
    }

    // =====================================================================
    // Steve Cósmico
    // =====================================================================

    private static final int CAMISA = 0, CALCA = 1, PELE = 2, CABELO = 3, OUTRO = 4, BOCA = 5, OLHO = 6, PUPILA = 7;
    private static final float[][][] PALETA = {
            {{3, 18, 34}, {40, 210, 235}, {120, 90, 255}},
            {{6, 4, 30}, {110, 80, 240}, {60, 150, 255}},
            {{24, 6, 36}, {235, 95, 200}, {120, 90, 255}},
            {{4, 2, 10}, {90, 40, 170}, {30, 60, 140}},
            {{8, 8, 20}, {80, 80, 150}, {50, 40, 110}},
            {{12, 2, 20}, {150, 45, 140}, {80, 50, 190}}};

    private static int classe(int argb, int x, int y) {
        int r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
        float max = Math.max(r, Math.max(g, b)) / 255.0F, min = Math.min(r, Math.min(g, b)) / 255.0F, d = max - min;
        float s = max <= 0 ? 0 : d / max, v = max, h = 0;
        if (d > 1.0E-4F) {
            float rf = r / 255.0F, gf = g / 255.0F, bf = b / 255.0F;
            if (max == rf) h = 60 * (((gf - bf) / d) % 6);
            else if (max == gf) h = 60 * ((bf - rf) / d + 2);
            else h = 60 * ((rf - gf) / d + 4);
            if (h < 0) h += 360;
        }
        if (v > 0.85F && s < 0.2F) return OLHO;
        // as pupilas: na linha dos olhos do rosto, os pixels azulados
        if (y == 12 && x >= 8 && x < 16 && h >= 200 && h < 290 && s > 0.2F) return PUPILA;
        if (h >= 150 && h < 205 && s > 0.25F) return CAMISA;
        if (h >= 205 && h < 280 && s > 0.25F) return CALCA;
        if (h < 50 && s > 0.2F) {
            if (v > 0.45F) return PELE;
            if (v >= 0.33F) return BOCA; // a boca e a barba (a pele mais escura)
        }
        if (v < 0.35F) return CABELO;
        return OUTRO;
    }

    /** base = ARGB 64x64 (a textura do Steve do jogo). */
    public static int[] steve(int[] base, int w, int h, int[][] relevo) {
        int[] out = new int[T * T];
        for (int y = 0; y < Math.min(64, h); y++) {
            for (int x = 0; x < Math.min(64, w); x++) {
                int p = base[y * w + x];
                if (((p >>> 24) & 255) == 0) continue;
                int cl = classe(p, x, y);
                float soma = 0;
                for (int j = 0; j < S; j++) {
                    for (int i = 0; i < S; i++) {
                        int X = x * S + i, Y = y * S + j;
                        float[] c;
                        if (cl == OLHO) c = mix(new float[]{180, 245, 255}, new float[]{255, 255, 255}, 1 - (Math.abs(i - 3.5F) + Math.abs(j - 3.5F)) / 7);
                        else if (cl == PUPILA) c = mix(new float[]{40, 200, 255}, new float[]{200, 250, 255}, 1 - (Math.abs(i - 3.5F) + Math.abs(j - 3.5F)) / 7);
                        else {
                            float[][] pal = PALETA[cl];
                            c = espaco(X, Y, pal[0], pal[1], pal[2], 101 + cl * 31, cl == CABELO ? 1.4F : 1.0F);
                            c = galaxia(X, Y, c);
                        }
                        c = bisel(c, i, j);
                        out[Y * T + X] = argb(c[0], c[1], c[2]);
                        soma += 0.3F * c[0] + 0.59F * c[1] + 0.11F * c[2];
                    }
                }
                if (relevo != null) relevo[y][x] = lim(soma / (S * S) * 1.25F);
            }
        }
        return out;
    }

    /** A galáxia em espiral no peito (frente do tronco: x 20..28, y 20..32 da grade). */
    private static float[] galaxia(int X, int Y, float[] c) {
        float cx = 24 * S, cy = 25.5F * S;
        if (X < 20 * S || X >= 28 * S || Y < 20 * S || Y >= 32 * S) return c;
        float dx = X - cx, dy = (Y - cy) * 1.15F;
        float r = (float) Math.sqrt(dx * dx + dy * dy);
        if (r > 34) return c;
        float th = (float) Math.atan2(dy, dx);
        float braco = (float) Math.cos(2 * th - 3.2F * Math.log(r + 1.5));
        float brilho = (float) Math.exp(-r / 11.0F) * (0.35F + 0.65F * (float) Math.pow(Math.max(0, braco), 3)) * 1.6F;
        float nucleo = (float) Math.exp(-r * r / 18.0F);
        float[] cor = mix(new float[]{90, 200, 255}, new float[]{190, 120, 255}, Math.min(1, r / 30));
        float[] o = {c[0] + cor[0] * brilho + 255 * nucleo, c[1] + cor[1] * brilho + 250 * nucleo, c[2] + cor[2] * brilho + 255 * nucleo};
        return o;
    }

    // =====================================================================
    // Notch Cósmico (pele original)
    // =====================================================================

    /** As caixas do corpo de jogador: u, v, largura, altura, profundidade (na grade de 64). */
    private static final int[][] CAIXAS = {{0, 0, 8, 8, 8}, {16, 16, 8, 12, 4}, {40, 16, 4, 12, 4}, {32, 48, 4, 12, 4}, {0, 16, 4, 12, 4}, {16, 48, 4, 12, 4}};

    public static int[] notch(int[][] relevo) {
        int[] out = new int[T * T];
        float[][] lum = new float[64][64];
        for (int parte = 0; parte < CAIXAS.length; parte++) {
            int u = CAIXAS[parte][0], v = CAIXAS[parte][1], W = CAIXAS[parte][2], H = CAIXAS[parte][3], D = CAIXAS[parte][4];
            // faces: [x0, y0, largura, altura, qual] (0 cima, 1 baixo, 2 direita, 3 frente, 4 esquerda, 5 costas)
            int[][] faces = {{u + D, v, W, D, 0}, {u + D + W, v, W, D, 1}, {u, v + D, D, H, 2}, {u + D, v + D, W, H, 3},
                    {u + D + W, v + D, D, H, 4}, {u + 2 * D + W, v + D, W, H, 5}};
            for (int[] f : faces) {
                for (int Y = f[1] * S; Y < (f[1] + f[3]) * S; Y++) {
                    for (int X = f[0] * S; X < (f[0] + f[2]) * S; X++) {
                        float lu = (X - f[0] * S + 0.5F) / (f[2] * S), lv = (Y - f[1] * S + 0.5F) / (f[3] * S);
                        float[] c = notchTexel(parte, f[4], X, Y, lu, lv, f[2], f[3]);
                        c = bisel(c, Math.floorMod(X, S), Math.floorMod(Y, S));
                        out[Y * T + X] = argb(c[0], c[1], c[2]);
                        int gx = X / S, gy = Y / S;
                        lum[gy][gx] += (0.3F * c[0] + 0.59F * c[1] + 0.11F * c[2]) / (S * S);
                    }
                }
            }
        }
        if (relevo != null) for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) relevo[y][x] = lim(lum[y][x] * 1.25F);
        return out;
    }

    private static float[] notchTexel(int parte, int face, int X, int Y, float lu, float lv, int fw, int fh) {
        boolean cabeca = parte == 0;
        float[] c;
        if (cabeca && face == 3) c = espaco(X, Y, new float[]{12, 5, 22}, new float[]{70, 40, 140}, new float[]{20, 120, 90}, 777, 0.6F);
        else c = espaco(X, Y, new float[]{2, 8, 6}, new float[]{20, 150, 85}, new float[]{40, 80, 200}, 555, 0.9F);
        // linhas de código descendo (não no rosto, nem no topo e embaixo)
        if (!(cabeca && face == 3) && face != 0 && face != 1) {
            int col = X / 3;
            if (X % 3 != 2 && hash(col, parte, 41) > 0.62F) {
                float L = 36 + hash(col, 0, 43) * 30;
                float fase = hash(col, 0, 47) * L;
                float fr = ((Y + fase) % L) / L;
                float rastro = (float) Math.pow(1 - fr, 2.5);
                if (Y % 4 != 3 && hash(X, Y / 4, 53) > 0.25F) {
                    float[] verde = {70, 255, 130};
                    c = new float[]{c[0] + verde[0] * rastro * 0.9F, c[1] + verde[1] * rastro * 0.9F, c[2] + verde[2] * rastro * 0.9F};
                    if (fr < 0.04F) c = new float[]{220, 255, 230};
                }
            }
        }
        // os olhos verdes acesos (frente da cabeça, linha 4 da face: colunas 1-2 e 5-6)
        if (cabeca && face == 3) {
            int ox = (int) (lu * 8), oy = (int) (lv * 8);
            if (oy == 4 && (ox == 1 || ox == 2 || ox == 5 || ox == 6)) {
                float i = (X % S) - 3.5F, j = (Y % S) - 3.5F;
                float centro = 1 - Math.min(1, (Math.abs(i) + Math.abs(j)) / 6);
                c = mix(new float[]{40, 230, 110}, new float[]{240, 255, 240}, centro);
            }
        }
        // "{ }" aceso no peito (frente do tronco)
        if (parte == 1 && face == 3) {
            int px = (int) (lu * fw * S), py = (int) (lv * fh * S); // 64 x 96 texels
            if (chave(px - 10, py - 26) || chave(53 - px, py - 26)) c = new float[]{200, 255, 215};
        }
        // mãos (embaixo dos braços) e pés escuros
        if ((parte == 2 || parte == 3) && face == 1) c = new float[]{30, 14, 40};
        return c;
    }

    /** Uma chave "{" de 16x44 texels (o lado direito é espelhado). */
    private static boolean chave(int x, int y) {
        if (y < 0 || y >= 44 || x < 0 || x >= 16) return false;
        int meio = 22;
        int alvo;
        if (y < 4) alvo = 9 + (4 - y);
        else if (y < meio - 4) alvo = 8;
        else if (y < meio) alvo = 8 - (y - (meio - 4)) * 2;
        else if (y < meio + 4) alvo = (y - meio) * 2;
        else if (y < 40) alvo = 8;
        else alvo = 9 + (y - 40);
        return x >= alvo - 2 && x <= alvo + 2 && !(y < 4 && x < alvo - 1) ;
    }
}
