package com.onipotencia.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.onipotencia.Onipotencia;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.io.InputStream;

/**
 * A pele do Warden Cósmico, feita na hora a partir das texturas do próprio Warden do jogo (nada copiado para o mod):
 * a pele vira espaço (azul-noite, violeta, nebulosas e estrelas) e as partes acesas (veias, coração, pintas) viram
 * ciano e violeta. Se algo der errado, usa as texturas normais do Warden.
 */
final class TexturasWarden {
    static final ResourceLocation BASE = ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "dinamica/warden_cosmico");
    static final ResourceLocation VEIAS = ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "dinamica/warden_cosmico_veias");
    static final ResourceLocation CORACAO = ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "dinamica/warden_cosmico_coracao");
    static final ResourceLocation PINTAS = ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "dinamica/warden_cosmico_pintas");
    private static final String W = "textures/entity/warden/";
    private static boolean feito = false;
    private static boolean ok = false;

    private TexturasWarden() {}

    static ResourceLocation base() {
        garantir();
        return ok ? BASE : ResourceLocation.parse(W + "warden.png");
    }

    static ResourceLocation veias() {
        garantir();
        return ok ? VEIAS : ResourceLocation.parse(W + "warden_bioluminescent_layer.png");
    }

    static ResourceLocation coracao() {
        garantir();
        return ok ? CORACAO : ResourceLocation.parse(W + "warden_heart.png");
    }

    static ResourceLocation pintas() {
        garantir();
        return ok ? PINTAS : ResourceLocation.parse(W + "warden_pulsating_spots_1.png");
    }

    private static void garantir() {
        if (feito) return;
        feito = true;
        try {
            gerar(W + "warden.png", BASE, 0);
            gerar(W + "warden_bioluminescent_layer.png", VEIAS, 1);
            gerar(W + "warden_heart.png", CORACAO, 2);
            gerar(W + "warden_pulsating_spots_1.png", PINTAS, 3);
            ok = true;
        } catch (Exception ex) {
            com.mojang.logging.LogUtils.getLogger().warn("[Onipotência] Pele do Warden Cósmico: usando a normal ({})", ex.toString());
        }
    }

    private static void gerar(String origem, ResourceLocation destino, int jeito) throws Exception {
        NativeImage img;
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(ResourceLocation.parse(origem))) {
            img = NativeImage.read(in);
        }
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                int c = img.getPixelRGBA(x, y);
                int a = (c >>> 24) & 255;
                if (a == 0) continue;
                int r = c & 255, g = (c >> 8) & 255, b = (c >> 16) & 255;
                float l = (0.3F * r + 0.59F * g + 0.11F * b) / 255.0F;
                float neb = 0.5F + 0.5F * Mth.sin(x * 0.21F + y * 0.13F) * Mth.cos(x * 0.07F - y * 0.17F);
                long h = (x * 73856093L) ^ (y * 19349663L) ^ (jeito * 83492791L);
                h = (h ^ (h >>> 13)) * 0x5bd1e995L;
                int sorte = (int) Math.floorMod(h ^ (h >>> 15), 1000L);
                float[] cor;
                if (jeito == 0) {
                    cor = gradiente(l);
                    cor = mistura(cor, new float[]{150, 45, 200}, neb * 0.35F * (1 - l));
                    if (l < 0.6F && sorte < 28) cor = new float[]{230, 235, 255};
                    else if (l < 0.6F && sorte < 36) cor = new float[]{200, 150, 255};
                } else if (jeito == 2) {
                    float k = Math.max(l, 0.6F);
                    cor = new float[]{255 * k, 190 * k, 255 * k};
                } else {
                    float k = 0.55F + 0.45F * l;
                    cor = mistura(new float[]{90, 240, 255}, new float[]{205, 140, 255}, neb);
                    cor = new float[]{cor[0] * k, cor[1] * k, cor[2] * k};
                }
                int nr = (int) Mth.clamp(cor[0], 0, 255), ng = (int) Mth.clamp(cor[1], 0, 255), nb = (int) Mth.clamp(cor[2], 0, 255);
                img.setPixelRGBA(x, y, (a << 24) | (nb << 16) | (ng << 8) | nr);
            }
        }
        Minecraft.getInstance().getTextureManager().register(destino, new DynamicTexture(img));
    }

    private static float[] gradiente(float l) {
        float[][] p = {{0.0F, 4, 6, 20}, {0.25F, 14, 16, 58}, {0.5F, 38, 36, 118}, {0.72F, 58, 118, 205}, {1.0F, 150, 225, 255}};
        for (int i = 0; i < p.length - 1; i++) {
            if (l <= p[i + 1][0]) {
                float t = (l - p[i][0]) / (p[i + 1][0] - p[i][0]);
                return new float[]{Mth.lerp(t, p[i][1], p[i + 1][1]), Mth.lerp(t, p[i][2], p[i + 1][2]), Mth.lerp(t, p[i][3], p[i + 1][3])};
            }
        }
        return new float[]{150, 225, 255};
    }

    private static float[] mistura(float[] a, float[] b, float t) {
        return new float[]{Mth.lerp(t, a[0], b[0]), Mth.lerp(t, a[1], b[1]), Mth.lerp(t, a[2], b[2])};
    }
}
