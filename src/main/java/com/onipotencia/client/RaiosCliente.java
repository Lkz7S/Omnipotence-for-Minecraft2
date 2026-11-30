package com.onipotencia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.onipotencia.item.CetroItem;
import com.onipotencia.network.CetroModoPayload;
import com.onipotencia.network.RaioPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Os raios do Cetro, desenhados como raios de verdade (sem modelo nem textura):
 * - O canal é fractal: o caminho entre o céu e o chão é quebrado ao meio várias vezes, cada metade desviada ao acaso
 *   (cada vez menos), o que dá o zigue-zague de um raio real. Do canal saem ramos, e dos ramos, ramos menores.
 * - O "líder" desce do céu em uma fração de segundo; depois o canal pisca: o primeiro golpe e mais 1 a 3 golpes de
 *   volta pelo mesmo caminho (os ramos quase só aparecem no primeiro).
 * - Três camadas de luz somada: o núcleo branco, o brilho azulado e uma névoa violeta em volta. A largura nunca fica
 *   menor que um pixel, então o raio aparece de longe.
 * - O céu clareia a cada golpe; perto, a tela inteira pisca.
 * - O som: o estalo é na hora, mas o trovão anda a 343 m/s (17 blocos por tique): quanto mais longe, mais ele demora e
 *   mais grave e baixo ele chega.
 */
public final class RaiosCliente {
    private RaiosCliente() {}

    public static final KeyMapping TECLA_MODO =
            new KeyMapping("key.onipotencia.raio_modo", GLFW.GLFW_KEY_V, "key.categories.onipotencia");

    private static final double SOM_POR_TIQUE = 343.0 / 20.0;

    private record Seg(Vec3 a, Vec3 b, float largura, float brilho, float ordem, boolean ramo) {}

    private static final class Raio {
        final List<Seg> segs;
        final int estilo;
        final double nasce;
        final int vida;
        final Vec3 de, para;
        final double[] golpes; // tique de cada golpe (o primeiro é 0)
        final double[] forcas;
        final long semente;

        Raio(List<Seg> segs, int estilo, double nasce, Vec3 de, Vec3 para, long semente) {
            this.segs = segs;
            this.estilo = estilo;
            this.nasce = nasce;
            this.de = de;
            this.para = para;
            this.semente = semente;
            Random r = new Random(semente * 31 + 7);
            if (estilo == RaioPayload.CEU) {
                int n = 2 + r.nextInt(3);
                golpes = new double[n];
                forcas = new double[n];
                double t = 0;
                for (int i = 0; i < n; i++) {
                    golpes[i] = t;
                    forcas[i] = i == 0 ? 1.0 : 0.55 + r.nextDouble() * 0.4;
                    t += 1.6 + r.nextDouble() * 1.8;
                }
                vida = (int) Math.ceil(t + 7);
            } else {
                golpes = new double[]{0};
                forcas = new double[]{1};
                vida = estilo == RaioPayload.ARCO ? 6 : 3;
            }
        }

        /** O brilho agora (0 a 1). */
        float intensidade(double idade) {
            if (idade < 0 || idade > vida) return 0;
            if (estilo == RaioPayload.CEU) {
                double v = 0;
                for (int i = 0; i < golpes.length; i++) {
                    if (idade < golpes[i]) continue;
                    v = Math.max(v, forcas[i] * Math.exp(-(idade - golpes[i]) * 2.4));
                }
                v = Math.max(v, 0.14 * Math.exp(-idade * 0.25)); // o canal ainda quente
                double fim = Mth.clamp((vida - idade) / 3.0, 0.0, 1.0);
                return (float) (v * fim);
            }
            double pisca = 0.55 + 0.45 * ruido(semente, (int) idade);
            return (float) (pisca * (1.0 - idade / vida) * (idade < 1 ? 1.0 : 0.9));
        }

        /** Os ramos aparecem quase só no primeiro golpe. */
        float ramos(double idade) {
            if (estilo != RaioPayload.CEU) return 1;
            return idade < 1.4 ? 1.0F : 0.22F;
        }
    }

    private record Som(double quando, SoundEvent som, SoundSource fonte, double x, double y, double z, float vol, float tom) {}

    private static final List<Raio> RAIOS = new ArrayList<>();
    private static final List<Som> SONS = new ArrayList<>();
    private static Level mundo;
    private static float clarao, claraoAntes;
    private static int quantosDescarga;

    public static void esquecer() {
        RAIOS.clear();
        SONS.clear();
        mundo = null;
        clarao = 0;
        claraoAntes = 0;
    }

    private static double ruido(long semente, int i) {
        long h = semente * 6364136223846793005L + i * 1442695040888963407L;
        h ^= (h >>> 29);
        h *= 0xBF58476D1CE4E5B9L;
        h ^= (h >>> 32);
        return (h & 0xFFFFFF) / (double) 0xFFFFFF;
    }

    // =====================================================================
    // Chegou um raio
    // =====================================================================

    public static void receber(RaioPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (mundo != mc.level) {
            RAIOS.clear();
            SONS.clear();
            mundo = mc.level;
        }
        double agora = mc.level.getGameTime();
        double[] d = p.dados();
        int n = RaioPayload.CAMPOS;
        for (int i = 0; i + n - 1 < d.length; i += n) {
            Vec3 de = new Vec3(d[i], d[i + 1], d[i + 2]), para = new Vec3(d[i + 3], d[i + 4], d[i + 5]);
            long semente = (long) d[i + 6];
            int estilo = (int) d[i + 7];
            float esp = (float) Mth.clamp(d[i + 8], 0.1, 4.0);
            if (de.distanceToSqr(para) > 1024 * 1024) continue;
            RAIOS.add(new Raio(gerar(de, para, semente, estilo, esp), estilo, agora, de, para, semente));
            sons(mc, de, para, estilo, semente, agora);
            if (estilo == RaioPayload.CEU) mc.level.setSkyFlashTime(2);
        }
        while (RAIOS.size() > 96) RAIOS.remove(0);
    }

    private static void sons(Minecraft mc, Vec3 de, Vec3 para, int estilo, long semente, double agora) {
        Vec3 olho = mc.player.getEyePosition();
        Random r = new Random(semente);
        if (estilo == RaioPayload.CEU) {
            double dist = olho.distanceTo(para);
            if (dist < 48) tocar(mc, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.WEATHER, para, 2.0F, 0.5F + r.nextFloat() * 0.2F);
            if (dist < 64) tocar(mc, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, perto(olho, para), 0.9F, 1.5F + r.nextFloat() * 0.2F);
            // o trovão chega atrasado: o som anda 17 blocos por tique
            double atraso = dist / SOM_POR_TIQUE;
            float vol = dist < 64 ? 1.6F : (float) Mth.clamp(1.4 - dist / 900.0, 0.25, 1.3);
            float tom = dist < 64 ? 0.9F + r.nextFloat() * 0.2F : (float) Mth.clamp(0.85 - dist / 1600.0, 0.5, 0.85) + r.nextFloat() * 0.1F;
            SONS.add(new Som(agora + atraso, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, para.x, para.y, para.z, vol, tom));
        } else if (estilo == RaioPayload.ARCO) {
            Vec3 meio = de.add(para).scale(0.5);
            tocar(mc, SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.PLAYERS, meio, 1.2F, 1.7F + r.nextFloat() * 0.3F);
            tocar(mc, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, para, 0.5F, 1.8F);
        } else {
            if (++quantosDescarga % 2 == 0) tocar(mc, SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.PLAYERS, de, 0.6F, 1.8F + r.nextFloat() * 0.2F);
            if (quantosDescarga % 6 == 0) tocar(mc, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, para, 0.35F, 2.0F);
        }
    }

    /** Um ponto perto de você, na direção do som (ele não some com a distância como os sons comuns). */
    private static Vec3 perto(Vec3 olho, Vec3 onde) {
        Vec3 dir = onde.subtract(olho);
        if (dir.lengthSqr() < 1.0E-6) return onde;
        return olho.add(dir.normalize().scale(Math.min(8.0, dir.length())));
    }

    private static void tocar(Minecraft mc, SoundEvent som, SoundSource fonte, Vec3 p, float vol, float tom) {
        mc.getSoundManager().play(new SimpleSoundInstance(som, fonte, vol, tom, mc.level.random, p.x, p.y, p.z));
    }

    // =====================================================================
    // O raio de verdade: canal fractal com ramos
    // =====================================================================

    private static List<Seg> gerar(Vec3 a, Vec3 b, long semente, int estilo, float esp) {
        Random rnd = new Random(semente);
        List<Seg> segs = new ArrayList<>();
        double rug = estilo == RaioPayload.CEU ? 0.2 : estilo == RaioPayload.ARCO ? 0.16 : 0.11;
        double chance = estilo == RaioPayload.CEU ? 0.1 : estilo == RaioPayload.ARCO ? 0.05 : 0.035;
        float largura = (estilo == RaioPayload.CEU ? 0.16F : 0.09F) * esp;
        Vec3 rumo = b.subtract(a);
        rumo = rumo.lengthSqr() < 1.0E-9 ? new Vec3(0, -1, 0) : rumo.normalize();
        double comp = a.distanceTo(b);
        canal(segs, rnd, a, b, largura, 1.0F, 0, 0.0F, 1.0F, rug, chance, rumo, comp);
        return segs;
    }

    private static void canal(List<Seg> segs, Random rnd, Vec3 a, Vec3 b, float largura, float brilho, int prof, float ordem0, float ordem1,
                              double rug, double chance, Vec3 rumo, double compTotal) {
        double comp = a.distanceTo(b);
        if (comp < 1.0E-3) return;
        List<Vec3> pts = new ArrayList<>();
        pts.add(a);
        pts.add(b);
        int passos = Mth.clamp((int) Math.ceil(Math.log(comp / 0.5) / Math.log(2)), 2, prof == 0 ? 8 : 6);
        double desvio = comp * rug;
        for (int it = 0; it < passos; it++) {
            List<Vec3> novo = new ArrayList<>(pts.size() * 2);
            for (int i = 0; i < pts.size() - 1; i++) {
                Vec3 p0 = pts.get(i), p1 = pts.get(i + 1);
                Vec3 meio = p0.add(p1).scale(0.5);
                Vec3 perp = perpendicular(p1.subtract(p0), rnd);
                // gaussiano: quase sempre pouco, às vezes uma dobra forte (como um raio de verdade)
                double g = Mth.clamp(rnd.nextGaussian(), -2.5, 2.5) * 0.6;
                novo.add(p0);
                novo.add(meio.add(perp.scale(g * desvio)));
            }
            novo.add(pts.get(pts.size() - 1));
            pts = novo;
            desvio *= 0.5;
        }
        int n = pts.size() - 1;
        for (int i = 0; i < n; i++) {
            float f = (float) i / n;
            float o = ordem0 + (ordem1 - ordem0) * f;
            float l = prof == 0 ? largura : largura * (1.0F - 0.65F * f);
            float bri = prof == 0 ? brilho : brilho * (1.0F - 0.55F * f);
            segs.add(new Seg(pts.get(i), pts.get(i + 1), l, bri, o, prof > 0));
            if (prof < 2 && i > 1 && i < n - 2 && rnd.nextDouble() < chance * (prof == 0 ? 1.0 : 0.6)) {
                Vec3 d = pts.get(i + 1).subtract(pts.get(i));
                d = d.lengthSqr() < 1.0E-9 ? rumo : d.normalize();
                double ang = 0.35 + rnd.nextDouble() * 0.6;
                Vec3 dirRamo = d.scale(Math.cos(ang)).add(perpendicular(d, rnd).scale(Math.sin(ang)));
                dirRamo = dirRamo.scale(0.7).add(rumo.scale(0.3)).normalize();
                double resto = comp * (1.0 - f);
                double lr = resto * (0.12 + rnd.nextDouble() * 0.33) / (prof + 1);
                if (lr < 0.6) continue;
                Vec3 ini = pts.get(i);
                float ofim = o + (float) (lr / Math.max(1.0, compTotal)) * (ordem1 - ordem0) * 1.2F;
                canal(segs, rnd, ini, ini.add(dirRamo.scale(lr)), largura * 0.5F, brilho * 0.6F, prof + 1, o, ofim, rug * 1.15, chance, rumo,
                        compTotal);
            }
        }
    }

    private static Vec3 perpendicular(Vec3 d, Random rnd) {
        Vec3 dn = d.lengthSqr() < 1.0E-12 ? new Vec3(0, 1, 0) : d.normalize();
        for (int k = 0; k < 4; k++) {
            Vec3 r = new Vec3(rnd.nextDouble() * 2 - 1, rnd.nextDouble() * 2 - 1, rnd.nextDouble() * 2 - 1);
            Vec3 p = r.subtract(dn.scale(r.dot(dn)));
            if (p.lengthSqr() > 1.0E-6) return p.normalize();
        }
        Vec3 ref = Math.abs(dn.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        return dn.cross(ref).normalize();
    }

    // =====================================================================
    // Tique: sons atrasados, clarão, a tecla do cetro
    // =====================================================================

    @SubscribeEvent
    public static void aoTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (TECLA_MODO.consumeClick()) {
            if (mc.player != null && mc.screen == null && segurandoCetro(mc.player) && mc.getConnection() != null) {
                PacketDistributor.sendToServer(CetroModoPayload.INSTANCE);
            }
        }
        claraoAntes = clarao;
        if (mc.level == null || mc.player == null || mc.level != mundo) {
            if (mc.level != mundo) esquecer();
            return;
        }
        double agora = mc.level.getGameTime();
        // o trovão que já chegou até você
        for (int i = SONS.size() - 1; i >= 0; i--) {
            Som s = SONS.get(i);
            if (agora < s.quando()) continue;
            SONS.remove(i);
            Vec3 olho = mc.player.getEyePosition();
            tocar(mc, s.som(), s.fonte(), perto(olho, new Vec3(s.x(), s.y(), s.z())), s.vol(), s.tom());
        }
        // o clarão de quem está perto (e o céu a cada golpe de volta)
        float alvo = 0;
        Vec3 olho = mc.player.getEyePosition();
        for (Raio r : RAIOS) {
            if (r.estilo != RaioPayload.CEU) continue;
            double idade = agora - r.nasce;
            for (int i = 1; i < r.golpes.length; i++) {
                if (idade >= r.golpes[i] && idade - 1 < r.golpes[i]) mc.level.setSkyFlashTime(2);
            }
            double dist = olho.distanceTo(r.para);
            float perto = (float) Mth.clamp(1.0 - dist / 160.0, 0.0, 1.0);
            alvo = Math.max(alvo, r.intensidade(idade) * perto * 0.5F);
        }
        clarao = Math.max(alvo, clarao * 0.5F);
        RAIOS.removeIf(r -> agora - r.nasce > r.vida + 1);
    }

    private static boolean segurandoCetro(Player p) {
        return p.getMainHandItem().getItem() instanceof CetroItem || p.getOffhandItem().getItem() instanceof CetroItem;
    }

    @SubscribeEvent
    public static void aoDesenharClarao(RenderGuiEvent.Post event) {
        float a = Mth.lerp(event.getPartialTick().getGameTimeDeltaPartialTick(false), claraoAntes, clarao);
        if (a <= 0.01F) return;
        GuiGraphics g = event.getGuiGraphics();
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), ((int) (Mth.clamp(a, 0.0F, 0.6F) * 255) << 24) | 0xE8EEFF);
    }

    // =====================================================================
    // O desenho
    // =====================================================================

    @SubscribeEvent
    public static void aoDesenhar(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        Minecraft mc = Minecraft.getInstance();
        if (RAIOS.isEmpty() || mc.level == null || mc.level != mundo || event.getPoseStack() == null) return;
        Vec3 cam = event.getCamera().getPosition();
        double agora = mc.level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        PoseStack ps = event.getPoseStack();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buf.getBuffer(TiposDesenho.BRILHO);
        Matrix4f m = ps.last().pose();
        for (Raio r : RAIOS) {
            double idade = agora - r.nasce;
            float i = r.intensidade(idade);
            if (i <= 0.01F) continue;
            // o líder descendo (a primeira fração de segundo)
            float revelado = (float) Mth.clamp(idade / (r.estilo == RaioPayload.CEU ? 0.8 : 0.3), 0.0, 1.0);
            float ramos = r.ramos(idade);
            for (Seg s : r.segs) {
                if (s.ordem() > revelado) continue;
                float b = i * s.brilho() * (s.ramo() ? ramos : 1.0F);
                if (b <= 0.01F) continue;
                segmento(m, vc, cam, s, b);
            }
        }
        buf.endBatch(TiposDesenho.BRILHO);
    }

    private static void segmento(Matrix4f m, VertexConsumer vc, Vec3 cam, Seg s, float b) {
        Vec3 a = s.a().subtract(cam), c = s.b().subtract(cam);
        Vec3 meio = a.add(c).scale(0.5);
        double dist = meio.length();
        Vec3 dir = c.subtract(a);
        Vec3 lado = dir.cross(meio);
        if (lado.lengthSqr() < 1.0E-12) return;
        lado = lado.normalize();
        // nunca mais fino que um pixel (de longe o raio continua aparecendo)
        float w = (float) Math.max(s.largura(), dist * (s.ramo() ? 0.0011 : 0.0017));
        quad(m, vc, a, c, lado, w, 235, 240, 255, (int) (255 * Math.min(1.0F, b)));
        quad(m, vc, a, c, lado, w * 5.0F, 130, 150, 255, (int) (85 * b));
        if (!s.ramo()) quad(m, vc, a, c, lado, w * 16.0F, 95, 80, 255, (int) (24 * b));
    }

    private static void quad(Matrix4f m, VertexConsumer vc, Vec3 a, Vec3 c, Vec3 lado, float largura, int r, int g, int b, int alfa) {
        if (alfa <= 0) return;
        double h = largura * 0.5;
        Vec3 o = lado.scale(h);
        vc.addVertex(m, (float) (a.x - o.x), (float) (a.y - o.y), (float) (a.z - o.z)).setColor(r, g, b, alfa);
        vc.addVertex(m, (float) (a.x + o.x), (float) (a.y + o.y), (float) (a.z + o.z)).setColor(r, g, b, alfa);
        vc.addVertex(m, (float) (c.x + o.x), (float) (c.y + o.y), (float) (c.z + o.z)).setColor(r, g, b, alfa);
        vc.addVertex(m, (float) (c.x - o.x), (float) (c.y - o.y), (float) (c.z - o.z)).setColor(r, g, b, alfa);
    }
}
