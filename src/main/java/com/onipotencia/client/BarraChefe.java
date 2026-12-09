package com.onipotencia.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.onipotencia.entity.ChefeCosmico;
import com.onipotencia.entity.HerobrineCosmico;
import com.onipotencia.entity.WardenCosmico;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.bus.api.SubscribeEvent;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * As barras de vida dos chefes cósmicos, desenhadas do nosso jeito (a barra normal do jogo some só para eles):
 * - raios de luz girando atrás, o nome em negrito com as cores correndo letra por letra;
 * - a barra larga com moldura, o preenchimento em degradê com estrelas e um brilho que passa, e o rastro branco do dano
 *   (o pedaço que acabou de ser tirado vai sumindo devagar);
 * - em cima da barra, a vida exata ("86,99 octilhões / 87,00 octilhões"), e embaixo a fase e o título.
 * O Herobrine Cósmico em violeta e azul; o Warden Cósmico em ciano, com a barra pulsando no ritmo do coração; o Notch
 * Cósmico em verde de terminal, com zeros e uns correndo dentro da barra e a vida "∞ / ∞".
 */
public final class BarraChefe {
    private static final int LARGURA = 240;
    private static final int[][] CORES = {
            {0xC9A0FF, 0x8A63FF, 0x5AA8FF, 0xFFFFFF, 0xE58CFF},
            {0x3FF2DD, 0x1FA7B8, 0x9AF6FF, 0xFFFFFF, 0xA58CFF},
            {0xFFE680, 0x7FF0FF, 0x4A9CFF, 0xFFFFFF, 0xFFB84D},
            {0xFFB0E8, 0xC98CFF, 0xFFFFFF, 0xFFE07A, 0xFF6FC0},
            {0x50FF90, 0x1FD06A, 0xC8FFD8, 0xFFFFFF, 0x7AFFB8}};
    private static final int[][] PREENCHE = {{0x7A2CFF, 0x3A8BFF}, {0x0E6A7E, 0x2FE8D6}, {0x2A6BFF, 0xFFD24A}, {0xB04CFF, 0xFF7AD0}, {0x0B5A2A, 0x40FF80}};
    private static final int[] FUNDO = {0xFF0B0620, 0xFF03161A, 0xFF0A0F24, 0xFF1A0820, 0xFF010A05};
    private static final String[] SUB = {"herobrine", "warden", "steve", "galinha", "notch"};
    private static final Map<UUID, Float> RASTRO = new HashMap<>();

    private BarraChefe() {}

    @SubscribeEvent
    public static void aoDesenharBarra(CustomizeGuiOverlayEvent.BossEventProgress event) {
        LerpingBossEvent b = event.getBossEvent();
        if (!(b.getName().getContents() instanceof TranslatableContents tc)) return;
        int estilo = switch (tc.getKey()) {
            case "onipotencia.chefe.barra.herobrine" -> 0;
            case "onipotencia.chefe.barra.warden" -> 1;
            case "onipotencia.chefe.barra.steve" -> 2;
            case "onipotencia.chefe.barra.galinha" -> 3;
            case "onipotencia.chefe.barra.notch" -> 4;
            default -> -1;
        };
        if (estilo < 0) return;
        event.setCanceled(true);
        event.setIncrement(48);
        try {
            desenhar(event.getGuiGraphics(), event.getY(), b, tc, estilo, event.getPartialTick().getGameTimeDeltaPartialTick(false));
        } catch (RuntimeException ignored) {
            // nunca derrubar a tela por causa da barra
        }
    }

    private static void desenhar(GuiGraphics g, int y, LerpingBossEvent b, TranslatableContents tc, int estilo, float pt) {
        Minecraft mc = Minecraft.getInstance();
        Font fonte = mc.font;
        int sw = g.guiWidth();
        float tempo = (mc.level != null ? mc.level.getGameTime() : 0) + pt;
        int[] cores = CORES[estilo];
        Object[] args = tc.getArgs();
        Component nome = args.length > 0 && args[0] instanceof Component c ? c : Component.literal(args.length > 0 ? String.valueOf(args[0]) : "?");
        Component vida = args.length > 1 && args[1] instanceof Component c2 ? c2 : Component.literal(args.length > 1 ? String.valueOf(args[1]) : "?");
        boolean infinita = estilo == 4;
        Component max = infinita ? Component.literal("∞") : ChefeCosmico.vidaTexto(switch (estilo) {
            case 0 -> HerobrineCosmico.VIDA_MAX;
            case 1 -> WardenCosmico.VIDA_MAX;
            case 2 -> com.onipotencia.entity.SteveCosmico.VIDA_MAX;
            default -> com.onipotencia.entity.GalinhaCosmica.VIDA_MAX;
        });
        float prog = Mth.clamp(b.getProgress(), 0.0F, 1.0F);
        int fase = prog > 0.5F ? 1 : prog > 0.15F ? 2 : 3;
        // o coração do Warden: a barra pulsa a cada batida
        float pulso = 0.0F;
        if (estilo == 1) {
            int ritmo = fase >= 3 ? 40 : 60;
            pulso = (float) Math.exp(-((tempo % ritmo) / ritmo) * 9.0F);
        }

        int x0 = sw / 2 - LARGURA / 2, x1 = x0 + LARGURA;
        int yb = y + 12, alturaBarra = 10;
        float cx = sw / 2.0F, cy = yb + alturaBarra / 2.0F;

        g.flush();
        raios(g, cx, cy, tempo, cores, estilo, pulso);

        // nome
        MutableComponent titulo = colorido("✦ " + nome.getString().toUpperCase(java.util.Locale.ROOT) + " ✦", cores, tempo, true);
        g.drawString(fonte, titulo, (int) (cx - fonte.width(titulo) / 2.0F), y, 0xFFFFFF, true);

        // moldura e fundo
        int moldura = misturar(cores[0], 0xFFFFFF, 0.3F + 0.3F * (0.5F + 0.5F * Mth.sin(tempo * 0.1F)) + pulso * 0.4F);
        g.fill(x0 - 2, yb - 2, x1 + 2, yb + alturaBarra + 2, 0xFF000000 | escurecer(moldura, 0.35F));
        g.fill(x0 - 1, yb - 1, x1 + 1, yb + alturaBarra + 1, 0xFF000000 | moldura);
        g.fill(x0, yb, x1, yb + alturaBarra, FUNDO[estilo]);
        g.flush();

        // rastro do dano
        UUID id = b.getId();
        float rastro = RASTRO.getOrDefault(id, prog);
        rastro = prog > rastro ? prog : Math.max(prog, rastro - 0.0035F);
        RASTRO.put(id, rastro);
        int xp = x0 + Math.round(LARGURA * prog), xr = x0 + Math.round(LARGURA * rastro);
        if (xr > xp) g.fill(xp, yb, xr, yb + alturaBarra, 0xE0FFFFFF);

        // preenchimento: degradê, estrelas e o brilho que passa
        if (xp > x0) {
            int ce = PREENCHE[estilo][0], cd = PREENCHE[estilo][1];
            ce = misturar(ce, 0xFFFFFF, pulso * 0.35F);
            cd = misturar(cd, 0xFFFFFF, pulso * 0.35F);
            float frac = (xp - x0) / (float) LARGURA;
            quadH(g, x0, yb, xp, yb + alturaBarra, 0xFF000000 | ce, 0xFF000000 | misturar(ce, cd, frac), false);
            quadH(g, x0, yb, xp, yb + 3, 0x50FFFFFF, 0x50FFFFFF, true);
            float passa = (tempo * 2.2F) % (LARGURA + 60) - 30;
            int s0 = (int) Math.max(x0, x0 + passa - 24), s1 = (int) Math.min(xp, x0 + passa), s2 = (int) Math.min(xp, x0 + passa + 24);
            if (s1 > s0) quadH(g, s0, yb, s1, yb + alturaBarra, 0x00FFFFFF, 0x90FFFFFF, true);
            if (s2 > s1 && s1 >= x0) quadH(g, s1, yb, s2, yb + alturaBarra, 0x90FFFFFF, 0x00FFFFFF, true);
            if (infinita) codigoNaBarra(g, x0, yb, xp, alturaBarra, tempo);
            for (int i = 0; i < 26; i++) {
                int sx = x0 + (int) ((i * 97.13F + Mth.sin(i * 3.1F) * 13) % LARGURA);
                if (sx >= xp - 1) continue;
                int sy = yb + 1 + (i * 37) % (alturaBarra - 2);
                float brilho = 0.5F + 0.5F * Mth.sin(tempo * 0.25F + i * 1.9F);
                if (brilho > 0.55F) g.fill(sx, sy, sx + 1, sy + 1, ((int) (255 * brilho) << 24) | 0xFFFFFF);
            }
        }
        g.flush();

        // vida exata em cima da barra
        MutableComponent texto = colorido(vida.getString() + " / " + max.getString(), new int[]{0xFFFFFF, cores[2], 0xFFFFFF, cores[0]}, tempo * 0.6F, true);
        float escala = Math.min(1.0F, (LARGURA - 8) / (float) fonte.width(texto));
        g.pose().pushPose();
        g.pose().translate(cx, yb + 1.5F, 0);
        g.pose().scale(escala, escala, 1.0F);
        g.drawString(fonte, texto, -fonte.width(texto) / 2, 0, 0xFFFFFF, true);
        g.pose().popPose();

        // fase e título
        Component sub = Component.translatable("onipotencia.chefe.fase", infinita ? "∞" : romano(fase)).append(" · ")
                .append(Component.translatable("onipotencia.chefe.sub." + SUB[estilo]));
        MutableComponent subC = colorido(sub.getString(), new int[]{cores[1], cores[0], cores[2]}, tempo * 0.3F, false);
        subC = subC.withStyle(subC.getStyle().withItalic(true));
        g.pose().pushPose();
        g.pose().translate(cx, yb + alturaBarra + 4, 0);
        g.pose().scale(0.75F, 0.75F, 1.0F);
        g.drawString(fonte, subC, -fonte.width(subC) / 2, 0, 0xFFFFFF, true);
        g.pose().popPose();
    }

    /** O Notch: zeros e uns correndo dentro da barra (bem pequenos, como um terminal). */
    private static void codigoNaBarra(GuiGraphics g, int x0, int yb, int xp, int altura, float tempo) {
        Font f = Minecraft.getInstance().font;
        g.pose().pushPose();
        g.pose().translate(0, yb + 1.5F, 0);
        g.pose().scale(0.5F, 0.5F, 1.0F);
        float desliza = (tempo * 0.8F) % 6.0F;
        for (int i = 0; ; i++) {
            float x = x0 + i * 3.0F - desliza;
            if (x >= xp - 3) break;
            if (x < x0) continue;
            int troca = (int) (tempo / 3.0F) + i * 7;
            String d = ((troca * 2654435761L) >>> 16 & 1) == 0 ? "0" : "1";
            int alfa = 90 + (int) (80 * (0.5F + 0.5F * Mth.sin(tempo * 0.3F + i)));
            g.drawString(f, d, (int) (x * 2), 0, (alfa << 24) | 0xC8FFD8, false);
            g.drawString(f, ((troca * 40503L) >>> 8 & 1) == 0 ? "1" : "0", (int) (x * 2), 9, (alfa / 2 << 24) | 0x80FFB0, false);
        }
        g.pose().popPose();
    }

    private static String romano(int f) {
        return f == 1 ? "I" : f == 2 ? "II" : "III";
    }

    /** Cada letra numa cor, e as cores correm com o tempo. */
    private static MutableComponent colorido(String s, int[] cores, float tempo, boolean negrito) {
        MutableComponent c = Component.empty();
        int n = cores.length;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            float pos = (i * 0.35F - tempo * 0.12F) % n;
            if (pos < 0) pos += n;
            int a = (int) pos, bb = (a + 1) % n;
            int cor = misturar(cores[a], cores[bb], pos - a);
            c.append(Component.literal(new String(Character.toChars(cp))).withStyle(Style.EMPTY.withBold(negrito).withColor(TextColor.fromRgb(cor))));
            i += Character.charCount(cp);
        }
        return c;
    }

    /** Os raios de luz atrás do nome e da barra, girando. */
    private static void raios(GuiGraphics g, float cx, float cy, float tempo, int[] cores, int estilo, float pulso) {
        Matrix4f m = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        int n = 18;
        float giro = tempo * (estilo == 0 ? 0.012F : 0.006F);
        float r = 64.0F + pulso * 18.0F;
        for (int i = 0; i < n; i++) {
            float a0 = giro + i * Mth.TWO_PI / n, a1 = a0 + Mth.TWO_PI / n * 0.45F;
            int cor = cores[i % cores.length];
            int alfa = (int) (70 + 50 * Mth.sin(tempo * 0.07F + i) + pulso * 80);
            alfa = Mth.clamp(alfa, 0, 255);
            float rr = r * (0.75F + 0.25F * Mth.sin(i * 2.3F + tempo * 0.05F));
            bb.addVertex(m, cx, cy, 0).setColor((cor >> 16) & 255, (cor >> 8) & 255, cor & 255, alfa);
            bb.addVertex(m, cx + Mth.cos(a0) * rr * 2.4F, cy + Mth.sin(a0) * rr * 0.55F, 0).setColor((cor >> 16) & 255, (cor >> 8) & 255, cor & 255, 0);
            bb.addVertex(m, cx + Mth.cos(a1) * rr * 2.4F, cy + Mth.sin(a1) * rr * 0.55F, 0).setColor((cor >> 16) & 255, (cor >> 8) & 255, cor & 255, 0);
        }
        BufferUploader.drawWithShader(bb.buildOrThrow());
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    /** Retângulo com degradê da esquerda para a direita (ARGB); somar = brilho somado. */
    private static void quadH(GuiGraphics g, float x0, float y0, float x1, float y1, int ce, int cd, boolean somar) {
        Matrix4f m = g.pose().last().pose();
        RenderSystem.enableBlend();
        if (somar) RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        else RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        bb.addVertex(m, x0, y0, 0).setColor((ce >> 16) & 255, (ce >> 8) & 255, ce & 255, (ce >>> 24) & 255);
        bb.addVertex(m, x0, y1, 0).setColor((ce >> 16) & 255, (ce >> 8) & 255, ce & 255, (ce >>> 24) & 255);
        bb.addVertex(m, x1, y1, 0).setColor((cd >> 16) & 255, (cd >> 8) & 255, cd & 255, (cd >>> 24) & 255);
        bb.addVertex(m, x1, y0, 0).setColor((cd >> 16) & 255, (cd >> 8) & 255, cd & 255, (cd >>> 24) & 255);
        BufferUploader.drawWithShader(bb.buildOrThrow());
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static int misturar(int a, int b, float t) {
        t = Mth.clamp(t, 0, 1);
        int r = (int) Mth.lerp(t, (a >> 16) & 255, (b >> 16) & 255);
        int gg = (int) Mth.lerp(t, (a >> 8) & 255, (b >> 8) & 255);
        int bl = (int) Mth.lerp(t, a & 255, b & 255);
        return (r << 16) | (gg << 8) | bl;
    }

    private static int escurecer(int c, float k) {
        return misturar(0, c, k);
    }
}
