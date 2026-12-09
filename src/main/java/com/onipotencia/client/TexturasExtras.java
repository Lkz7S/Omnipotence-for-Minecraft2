package com.onipotencia.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.onipotencia.Onipotencia;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.io.InputStream;

/**
 * Peles feitas na hora a partir das texturas do próprio jogo (nada copiado para o mod):
 * - o Steve Cósmico em alta (512x512, PeleCosmica): cada parte do Steve vira um pedaço de espaço (camisa de nebulosa
 *   ciano, calça de galáxia índigo, rosto de nebulosa magenta-violeta, cabelo de vazio estrelado, galáxia em espiral no
 *   peito, olhos acesos) e o relevo dele para a camada 3D;
 * - o Notch Cósmico (pele original, feita do zero: vazio com nebulosa verde e código descendo) e o relevo dele;
 * - o Herobrine normal (o Steve com os olhos brancos) e a camada só dos olhos, que brilha;
 * - a Galinha Cósmica (penas de nebulosa com estrelas, crista magenta, bico dourado, olhos acesos);
 * - a Galinha Corrompida (vermelho-escuro e preto, olhos vermelhos acesos).
 * Se algo der errado, usa as texturas normais.
 */
final class TexturasExtras {
    static final ResourceLocation STEVE = ResourceLocation.parse("textures/entity/player/wide/steve.png");
    static final ResourceLocation GALINHA = ResourceLocation.parse("textures/entity/chicken.png");
    static final ResourceLocation STEVE_COSMICO = rl("steve_cosmico"), HEROBRINE = rl("herobrine"), HEROBRINE_OLHOS = rl("herobrine_olhos"),
            NOTCH_COSMICO = rl("notch_cosmico"), GALINHA_COSMICA = rl("galinha_cosmica"), GALINHA_CORROMPIDA = rl("galinha_corrompida"), CORROMPIDA_OLHOS = rl("galinha_corrompida_olhos");
    private static boolean feito, ok;
    private static int[][] relevoSteve, relevoNotch;
    private static Voxels3D voxelsSteve, voxelsNotch;

    private TexturasExtras() {}

    private static ResourceLocation rl(String n) {
        return ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "dinamica/" + n);
    }

    static ResourceLocation steveCosmico() { garantir(); return ok ? STEVE_COSMICO : STEVE; }
    static ResourceLocation notchCosmico() { garantir(); return relevoNotch != null ? NOTCH_COSMICO : STEVE; }
    static ResourceLocation herobrine() { garantir(); return ok ? HEROBRINE : STEVE; }
    static ResourceLocation herobrineOlhos() { garantir(); return ok ? HEROBRINE_OLHOS : null; }
    static ResourceLocation galinhaCosmica() { garantir(); return ok ? GALINHA_COSMICA : GALINHA; }
    static ResourceLocation galinhaCorrompida() { garantir(); return ok ? GALINHA_CORROMPIDA : GALINHA; }
    static ResourceLocation corrompidaOlhos() { garantir(); return ok ? CORROMPIDA_OLHOS : null; }

    static Voxels3D voxelsSteve() {
        garantir();
        if (voxelsSteve == null && relevoSteve != null) voxelsSteve = Voxels3D.de(relevoSteve);
        return voxelsSteve;
    }

    static Voxels3D voxelsNotch() {
        garantir();
        if (voxelsNotch == null && relevoNotch != null) voxelsNotch = Voxels3D.de(relevoNotch);
        return voxelsNotch;
    }

    private static void garantir() {
        if (feito) return;
        feito = true;
        // o Notch não depende de nada do jogo: sai sempre
        try {
            relevoNotch = new int[64][64];
            registrar(NOTCH_COSMICO, deArgb(PeleCosmica.notch(relevoNotch), PeleCosmica.T));
        } catch (Exception ex) {
            relevoNotch = null;
            com.mojang.logging.LogUtils.getLogger().warn("[Onipotência] Pele do Notch Cósmico: {}", ex.toString());
        }
        try {
            NativeImage steve = ler(STEVE);
            int w = steve.getWidth(), h = steve.getHeight();
            int[] base = new int[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int c = steve.getPixelRGBA(x, y); // ABGR
                    base[y * w + x] = (c & 0xFF00FF00) | ((c & 0xFF) << 16) | ((c >> 16) & 0xFF);
                }
            }
            relevoSteve = new int[64][64];
            registrar(STEVE_COSMICO, deArgb(PeleCosmica.steve(base, w, h, relevoSteve), PeleCosmica.T));
            NativeImage hero = copia(steve);
            NativeImage olhos = new NativeImage(steve.getWidth(), steve.getHeight(), true);
            int[][] olho = {{9, 12}, {10, 12}, {13, 12}, {14, 12}};
            for (int[] p : olho) {
                hero.setPixelRGBA(p[0], p[1], 0xFFFFFFFF);
                olhos.setPixelRGBA(p[0], p[1], 0xFFFFFFFF);
            }
            registrar(HEROBRINE, hero);
            registrar(HEROBRINE_OLHOS, olhos);
            steve.close();

            NativeImage galinha = ler(GALINHA);
            NativeImage gc = copia(galinha), gr = copia(galinha);
            NativeImage gro = new NativeImage(galinha.getWidth(), galinha.getHeight(), true);
            galinhas(galinha, gc, gr, gro);
            registrar(GALINHA_COSMICA, gc);
            registrar(GALINHA_CORROMPIDA, gr);
            registrar(CORROMPIDA_OLHOS, gro);
            galinha.close();
            ok = true;
        } catch (Exception ex) {
            com.mojang.logging.LogUtils.getLogger().warn("[Onipotência] Peles cósmicas: usando as normais ({})", ex.toString());
        }
    }

    private static NativeImage ler(ResourceLocation rl) throws Exception {
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(rl)) {
            return NativeImage.read(in);
        }
    }

    /** ARGB (quadrado, lado t) para a imagem do jogo (que guarda ABGR). */
    private static NativeImage deArgb(int[] px, int t) {
        NativeImage img = new NativeImage(t, t, true);
        for (int y = 0; y < t; y++) {
            for (int x = 0; x < t; x++) {
                int c = px[y * t + x];
                img.setPixelRGBA(x, y, (c & 0xFF00FF00) | ((c & 0xFF) << 16) | ((c >> 16) & 0xFF));
            }
        }
        return img;
    }

    private static NativeImage copia(NativeImage a) {
        NativeImage b = new NativeImage(a.getWidth(), a.getHeight(), true);
        b.copyFrom(a);
        return b;
    }

    private static void registrar(ResourceLocation rl, NativeImage img) {
        Minecraft.getInstance().getTextureManager().register(rl, new DynamicTexture(img));
    }

    private static int sorte(int x, int y, int j) {
        long h = (x * 73856093L) ^ (y * 19349663L) ^ (j * 83492791L);
        h = (h ^ (h >>> 13)) * 0x5bd1e995L;
        return (int) Math.floorMod(h ^ (h >>> 15), 1000L);
    }

    /** {h (0-360), s, v} */
    private static float[] hsv(int r, int g, int b) {
        float max = Math.max(r, Math.max(g, b)) / 255.0F, min = Math.min(r, Math.min(g, b)) / 255.0F, d = max - min;
        float h = 0;
        if (d > 1.0E-4F) {
            float rf = r / 255.0F, gf = g / 255.0F, bf = b / 255.0F;
            if (max == rf) h = 60 * (((gf - bf) / d) % 6);
            else if (max == gf) h = 60 * ((bf - rf) / d + 2);
            else h = 60 * ((rf - gf) / d + 4);
            if (h < 0) h += 360;
        }
        return new float[]{h, max <= 0 ? 0 : d / max, max};
    }

    private static int[] grad(float t, int[] a, int[] b) {
        t = Mth.clamp(t, 0, 1);
        return new int[]{(int) Mth.lerp(t, a[0], b[0]), (int) Mth.lerp(t, a[1], b[1]), (int) Mth.lerp(t, a[2], b[2])};
    }

    private static int abgr(int a, int[] c) {
        return (a << 24) | (Mth.clamp(c[2], 0, 255) << 16) | (Mth.clamp(c[1], 0, 255) << 8) | Mth.clamp(c[0], 0, 255);
    }

    private static void galinhas(NativeImage orig, NativeImage cosmica, NativeImage corrompida, NativeImage olhosCorr) {
        for (int y = 0; y < orig.getHeight(); y++) {
            for (int x = 0; x < orig.getWidth(); x++) {
                int c = orig.getPixelRGBA(x, y);
                int a = (c >>> 24) & 255;
                if (a == 0) continue;
                int r = c & 255, g = (c >> 8) & 255, b = (c >> 16) & 255;
                float[] k = hsv(r, g, b);
                float neb = 0.5F + 0.5F * Mth.sin(x * 0.5F + y * 0.31F) * Mth.cos(x * 0.19F - y * 0.43F);
                int s = sorte(x, y, 11);
                int[] cc, cr;
                if (k[2] < 0.22F) { // olhos
                    cc = new int[]{235, 245, 255};
                    cr = new int[]{255, 40, 40};
                    olhosCorr.setPixelRGBA(x, y, abgr(255, cr));
                } else if ((k[0] < 20 || k[0] > 335) && k[1] > 0.45F) { // crista
                    cc = new int[]{255, 70, 210};
                    cr = new int[]{255, 25, 25};
                } else if (k[0] >= 25 && k[0] < 65 && k[1] > 0.4F) { // bico e pés
                    cc = new int[]{255, 205, 90};
                    cr = new int[]{150, 55, 10};
                } else { // penas
                    cc = grad(neb, new int[]{150, 120, 255}, new int[]{255, 185, 235});
                    cc = grad(1 - k[2], cc, new int[]{60, 40, 140});
                    if (s < 45) cc = new int[]{255, 255, 255};
                    else if (s < 62) cc = new int[]{140, 230, 255};
                    cr = grad(neb, new int[]{70, 4, 10}, new int[]{18, 0, 2});
                    if (s < 25) cr = new int[]{200, 20, 20};
                    else if (s < 50) cr = new int[]{5, 5, 5};
                }
                cosmica.setPixelRGBA(x, y, abgr(a, cc));
                corrompida.setPixelRGBA(x, y, abgr(a, cr));
            }
        }
    }
}
