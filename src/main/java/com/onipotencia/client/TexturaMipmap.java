package com.onipotencia.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.InputStream;

/**
 * Textura com mipmaps de verdade (o SimpleTexture do jogo só tem o nível 0). Sem isso, a textura do Yog-Sothoth,
 * vista de muito longe, cintila e fica granulada; com os mipmaps e o filtro trilinear ela fica limpa.
 */
public class TexturaMipmap extends AbstractTexture {
    private final ResourceLocation local;
    private final int niveis;
    private final boolean presa;

    /** presa = coordenadas presas na borda (atlas); senão a textura se repete (pele dos tentáculos). */
    public TexturaMipmap(ResourceLocation local, int niveis, boolean presa) {
        this.local = local;
        this.niveis = niveis;
        this.presa = presa;
    }

    @Override
    public void load(ResourceManager recursos) throws IOException {
        NativeImage base;
        try (InputStream in = recursos.open(local)) {
            base = NativeImage.read(in);
        }
        int w = base.getWidth(), h = base.getHeight();
        int max = 0;
        while (max < niveis && (w >> (max + 1)) >= 1 && (h >> (max + 1)) >= 1) max++;
        NativeImage[] nivel = new NativeImage[max + 1];
        nivel[0] = base;
        for (int l = 1; l <= max; l++) nivel[l] = metade(nivel[l - 1]);
        TextureUtil.prepareImage(getId(), max, w, h);
        for (int l = 0; l <= max; l++) {
            nivel[l].upload(l, 0, 0, 0, 0, nivel[l].getWidth(), nivel[l].getHeight(), true, presa, max > 0, true);
        }
    }

    /** Média de cada bloco 2x2 (canal por canal). */
    private static NativeImage metade(NativeImage a) {
        int w = Math.max(1, a.getWidth() / 2), h = Math.max(1, a.getHeight() / 2);
        NativeImage b = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int x0 = Math.min(a.getWidth() - 1, x * 2), x1 = Math.min(a.getWidth() - 1, x * 2 + 1);
                int y0 = Math.min(a.getHeight() - 1, y * 2), y1 = Math.min(a.getHeight() - 1, y * 2 + 1);
                int p0 = a.getPixelRGBA(x0, y0), p1 = a.getPixelRGBA(x1, y0), p2 = a.getPixelRGBA(x0, y1), p3 = a.getPixelRGBA(x1, y1);
                int r = 0;
                for (int s = 0; s < 32; s += 8) {
                    int c = (((p0 >>> s) & 255) + ((p1 >>> s) & 255) + ((p2 >>> s) & 255) + ((p3 >>> s) & 255) + 2) >> 2;
                    r |= c << s;
                }
                b.setPixelRGBA(x, y, r);
            }
        }
        return b;
    }
}
