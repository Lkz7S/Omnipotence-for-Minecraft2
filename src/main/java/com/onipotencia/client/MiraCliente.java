package com.onipotencia.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.onipotencia.network.MiraPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

import java.util.Locale;

/**
 * A mira do meteoro e do buraco negro. Enquanto ela está aberta:
 * - o ponto para onde você olha é o alvo (até 1024 blocos, no que estiver carregado);
 * - no chão aparecem o anel da cratera (o raio de destruição, vermelho) e o anel do fogo (amarelo), com uma coluna de luz
 *   no centro; no buraco negro, a esfera do tamanho dele e o anel do alcance da gravidade (roxo);
 * - a roda do mouse muda o tamanho; Shift + roda, a destruição (ou o alcance da gravidade); Ctrl + roda, o fogo (ou, na
 *   chuva, quantos meteoros);
 * - clique esquerdo lança; clique direito cancela.
 */
public final class MiraCliente {
    private MiraCliente() {}

    public static final int METEORO = 0, CHUVA = 1, BURACO = 2;

    private static boolean ativa = false;
    private static int tipo;
    private static double tamanho, destruicao, area;
    private static int quantidade;
    /** O alvo deste quadro (null = mirando o céu, sem chão). */
    private static Vec3 alvo;
    private static String aviso = null;
    private static int avisoTempo = 0;

    public static boolean ativa() {
        return ativa;
    }

    /** "tipo;tamanho;destruicao;area;quantidade" (vem do servidor, depois do desejo). */
    public static void iniciar(String dados) {
        try {
            String[] p = dados.split(";");
            tipo = Integer.parseInt(p[0]);
            tamanho = Double.parseDouble(p[1]);
            destruicao = Double.parseDouble(p[2]);
            area = Double.parseDouble(p[3]);
            quantidade = Integer.parseInt(p[4]);
            ativa = true;
            alvo = null;
        } catch (RuntimeException e) {
            ativa = false;
        }
    }

    public static void esquecer() {
        ativa = false;
        alvo = null;
    }

    // =====================================================================
    // O alvo
    // =====================================================================

    private static void mirar(float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            alvo = null;
            return;
        }
        Vec3 olho = mc.player.getEyePosition(pt);
        Vec3 dir = mc.player.getViewVector(pt);
        BlockHitResult hit = mc.level.clip(new ClipContext(olho, olho.add(dir.scale(1024.0)), ClipContext.Block.OUTLINE,
                ClipContext.Fluid.ANY, mc.player));
        if (hit.getType() == HitResult.Type.BLOCK) {
            Vec3 p = hit.getLocation();
            if (tipo == BURACO) {
                // fora da parede ou do chão em que bateu: a esfera inteira para o lado de fora, e acima do chão
                Direction lado = hit.getDirection();
                double sai = tamanho * 1.3 + 2;
                p = p.add(lado.getStepX() * sai, lado.getStepY() * sai, lado.getStepZ() * sai);
                if (lado != Direction.UP) p = p.add(0, tamanho * 0.5, 0);
            }
            alvo = p;
        } else if (tipo == BURACO) {
            // no céu: a uma distância que deixa ver o buraco inteiro
            alvo = olho.add(dir.scale(Math.max(40, tamanho * 5)));
        } else {
            alvo = null;
        }
    }

    // =====================================================================
    // Desenho: os anéis no chão, a coluna de luz, a esfera
    // =====================================================================

    @SubscribeEvent
    public static void aoDesenhar(RenderLevelStageEvent event) {
        if (!ativa || event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || event.getPoseStack() == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        mirar(pt);
        if (alvo == null) return;
        Vec3 cam = event.getCamera().getPosition();
        Matrix4f m = event.getPoseStack().last().pose();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        double dist = alvo.distanceTo(cam);
        double largura = Math.max(0.25, dist * 0.005);
        double t = (mc.level.getGameTime() + pt) / 20.0;
        double pulso = 0.75 + 0.25 * Math.sin(t * 5);
        if (tipo == BURACO) {
            // a esfera escura do tamanho do horizonte
            VertexConsumer escuro = buf.getBuffer(TiposDesenho.ESCURO);
            esfera(m, escuro, alvo.subtract(cam), tamanho, 0x000000, 150);
            buf.endBatch(TiposDesenho.ESCURO);
            VertexConsumer luz = buf.getBuffer(TiposDesenho.BRILHO);
            anelPlano(m, luz, alvo.subtract(cam), tamanho * 1.05, largura * 0.8, 0xB070FF, (int) (220 * pulso));
            anelPlano(m, luz, alvo.subtract(cam), destruicao, largura * 1.4, 0x8040FF, (int) (170 * pulso));
            coluna(m, luz, alvo.subtract(cam), cam, -Math.max(4, alvo.y - chao(alvo.x, alvo.z, alvo.y)), largura * 1.5, 0x9060FF, 140);
            buf.endBatch(TiposDesenho.BRILHO);
            return;
        }
        VertexConsumer luz = buf.getBuffer(TiposDesenho.BRILHO);
        // o fogo (até onde ele vai), a cratera (o raio de destruição) e o meteoro (o tamanho dele)
        if (tipo == CHUVA) anelNoChao(m, luz, cam, Math.max(24, destruicao * 2.5), largura, 0xFFB040, (int) (120 * pulso));
        anelNoChao(m, luz, cam, area, largura * 1.2, 0xFFD050, (int) (110 * pulso));
        anelNoChao(m, luz, cam, destruicao, largura * 1.6, 0xFF3010, (int) (230 * pulso));
        anelNoChao(m, luz, cam, Math.max(0.5, tamanho / 2.0), largura, 0xFFFFFF, (int) (160 * pulso));
        coluna(m, luz, alvo.subtract(cam), cam, 90, largura * 2.0, 0xFF5020, 170);
        buf.endBatch(TiposDesenho.BRILHO);
    }

    /** A altura do chão (no que está carregado); senão, a do alvo. */
    private static double chao(double x, double z, double padrao) {
        Minecraft mc = Minecraft.getInstance();
        int bx = Mth.floor(x), bz = Mth.floor(z);
        if (mc.level == null || !mc.level.hasChunk(bx >> 4, bz >> 4)) return padrao;
        return mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz);
    }

    /** Um anel que segue o chão (sobe e desce com o terreno). */
    private static void anelNoChao(Matrix4f m, VertexConsumer vc, Vec3 cam, double raio, double largura, int cor, int alfa) {
        int n = (int) Mth.clamp(raio * 2.5, 48, 360);
        Vec3[] dentro = new Vec3[n + 1], fora = new Vec3[n + 1];
        for (int k = 0; k <= n; k++) {
            double a = 2 * Math.PI * k / n, c = Math.cos(a), s = Math.sin(a);
            double x0 = alvo.x + c * (raio - largura), z0 = alvo.z + s * (raio - largura);
            double x1 = alvo.x + c * (raio + largura), z1 = alvo.z + s * (raio + largura);
            double y = chao(alvo.x + c * raio, alvo.z + s * raio, alvo.y) + 0.15;
            if (Math.abs(y - alvo.y) > raio * 1.5 + 40) y = alvo.y + 0.15;
            dentro[k] = new Vec3(x0 - cam.x, y - cam.y, z0 - cam.z);
            fora[k] = new Vec3(x1 - cam.x, y - cam.y, z1 - cam.z);
        }
        for (int k = 0; k < n; k++) {
            v(m, vc, dentro[k], cor, alfa);
            v(m, vc, fora[k], cor, alfa / 3);
            v(m, vc, fora[k + 1], cor, alfa / 3);
            v(m, vc, dentro[k + 1], cor, alfa);
        }
    }

    /** Um anel deitado, na altura do centro (o alcance da gravidade). */
    private static void anelPlano(Matrix4f m, VertexConsumer vc, Vec3 c, double raio, double largura, int cor, int alfa) {
        int n = (int) Mth.clamp(raio * 2.5, 48, 360);
        for (int k = 0; k < n; k++) {
            double a0 = 2 * Math.PI * k / n, a1 = 2 * Math.PI * (k + 1) / n;
            v(m, vc, c.add(Math.cos(a0) * (raio - largura), 0, Math.sin(a0) * (raio - largura)), cor, alfa);
            v(m, vc, c.add(Math.cos(a0) * (raio + largura), 0, Math.sin(a0) * (raio + largura)), cor, alfa / 3);
            v(m, vc, c.add(Math.cos(a1) * (raio + largura), 0, Math.sin(a1) * (raio + largura)), cor, alfa / 3);
            v(m, vc, c.add(Math.cos(a1) * (raio - largura), 0, Math.sin(a1) * (raio - largura)), cor, alfa);
        }
    }

    /** Uma coluna de luz subindo do alvo (virada para a câmera). Altura negativa: desce. */
    private static void coluna(Matrix4f m, VertexConsumer vc, Vec3 base, Vec3 cam, double altura, double largura, int cor, int alfa) {
        Vec3 olhar = base.normalize();
        Vec3 lado = new Vec3(-olhar.z, 0, olhar.x);
        lado = lado.lengthSqr() < 1.0E-6 ? new Vec3(1, 0, 0) : lado.normalize().scale(largura);
        Vec3 topo = base.add(0, altura, 0);
        v(m, vc, base.subtract(lado), cor, alfa);
        v(m, vc, base.add(lado), cor, alfa);
        v(m, vc, topo.add(lado), cor, 0);
        v(m, vc, topo.subtract(lado), cor, 0);
    }

    private static void esfera(Matrix4f m, VertexConsumer vc, Vec3 c, double r, int cor, int alfa) {
        int lat = 16, lon = 32;
        for (int i = 0; i < lat; i++) {
            double t0 = Math.PI * i / lat, t1 = Math.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                double f0 = 2 * Math.PI * j / lon, f1 = 2 * Math.PI * (j + 1) / lon;
                v(m, vc, c.add(ponto(r, t0, f0)), cor, alfa);
                v(m, vc, c.add(ponto(r, t1, f0)), cor, alfa);
                v(m, vc, c.add(ponto(r, t1, f1)), cor, alfa);
                v(m, vc, c.add(ponto(r, t0, f1)), cor, alfa);
            }
        }
    }

    private static Vec3 ponto(double r, double teta, double fi) {
        return new Vec3(r * Math.sin(teta) * Math.cos(fi), r * Math.cos(teta), r * Math.sin(teta) * Math.sin(fi));
    }

    private static void v(Matrix4f m, VertexConsumer vc, Vec3 p, int cor, int alfa) {
        vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor((cor >> 16) & 255, (cor >> 8) & 255, cor & 255,
                Mth.clamp(alfa, 0, 255));
    }

    // =====================================================================
    // A tela: o que está mirando e os controles
    // =====================================================================

    @SubscribeEvent
    public static void aoDesenharTela(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        if (avisoTempo > 0 && aviso != null) {
            g.drawCenteredString(mc.font, Component.translatable(aviso), w / 2, h - 92, 0xFFFF8060);
        }
        if (!ativa || mc.player == null) return;
        String n = (tipo == BURACO) ? "mira.buraco" : (tipo == CHUVA ? "mira.chuva" : "mira.meteoro");
        Component linha1 = switch (tipo) {
            case BURACO -> Component.translatable("onipotencia." + n, num(tamanho), num(destruicao));
            case CHUVA -> Component.translatable("onipotencia." + n, quantidade, num(tamanho), num(destruicao));
            default -> Component.translatable("onipotencia." + n, num(tamanho), num(destruicao), num(area));
        };
        Component linha2 = Component.translatable("onipotencia." + n + ".controles");
        g.drawCenteredString(mc.font, linha1, w / 2, h - 80, tipo == BURACO ? 0xFFD0A0FF : 0xFFFFB060);
        g.drawCenteredString(mc.font, linha2, w / 2, h - 68, 0xFFC0C0C0);
        if (alvo == null) {
            g.drawCenteredString(mc.font, Component.translatable("onipotencia.mira.sem_alvo"), w / 2, h - 104, 0xFFFF6040);
        } else if (tipo == BURACO && mc.player.position().distanceTo(alvo) < destruicao) {
            g.drawCenteredString(mc.font, Component.translatable("onipotencia.mira.dentro"), w / 2, h - 104, 0xFFFFE040);
        }
    }

    private static String num(double v) {
        return v >= 100 || Math.abs(v - Math.rint(v)) < 0.05 ? String.valueOf(Math.round(v)) : String.format(Locale.ROOT, "%.1f", v);
    }

    @SubscribeEvent
    public static void aoTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        if (avisoTempo > 0) avisoTempo--;
        Minecraft mc = Minecraft.getInstance();
        if (ativa && (mc.player == null || !mc.player.isAlive())) esquecer();
    }

    // =====================================================================
    // Controles: a roda muda, o clique lança ou cancela
    // =====================================================================

    @SubscribeEvent
    public static void aoRolar(InputEvent.MouseScrollingEvent event) {
        if (!ativa || Minecraft.getInstance().screen != null) return;
        double d = event.getScrollDeltaY();
        if (d == 0) return;
        event.setCanceled(true);
        double f = d > 0 ? 1.12 : 1.0 / 1.12;
        boolean shift = Screen.hasShiftDown(), ctrl = Screen.hasControlDown();
        if (tipo == BURACO) {
            if (shift) destruicao = Mth.clamp(destruicao * f, tamanho * 1.5, 2000);
            else {
                double antes = tamanho;
                tamanho = Mth.clamp(tamanho * f, 0.5, 100);
                destruicao = Mth.clamp(destruicao * tamanho / antes, tamanho * 1.5, 2000);
            }
            return;
        }
        if (ctrl) {
            if (tipo == CHUVA) quantidade = (int) Mth.clamp(Math.round(quantidade * f + (d > 0 ? 1 : -1)), 1, 60);
            else area = Mth.clamp(area * f, 8, 1000);
        } else if (shift) {
            destruicao = Mth.clamp(destruicao * f, 3, 200);
        } else {
            // o tamanho, e a destruição junto (na mesma proporção)
            double antes = tamanho;
            tamanho = Mth.clamp(tamanho * f, 1, 200);
            destruicao = Mth.clamp(destruicao * tamanho / antes, 3, 200);
        }
    }

    @SubscribeEvent
    public static void aoClicar(InputEvent.InteractionKeyMappingTriggered event) {
        if (!ativa) return;
        Minecraft mc = Minecraft.getInstance();
        if (event.isAttack()) {
            event.setSwingHand(false);
            event.setCanceled(true);
            if (alvo == null) {
                aviso("onipotencia.mira.sem_alvo");
                return;
            }
            PacketDistributor.sendToServer(new MiraPayload(tipo, alvo.x, alvo.y, alvo.z, tamanho, destruicao, area, quantidade));
            if (mc.player != null) mc.player.playSound(SoundEvents.EVOKER_CAST_SPELL, 1.0F, tipo == BURACO ? 0.5F : 0.8F);
            ativa = false;
        } else if (event.isUseItem()) {
            event.setSwingHand(false);
            event.setCanceled(true);
            ativa = false;
            aviso("onipotencia.mira.cancelada");
        }
    }

    private static void aviso(String chave) {
        aviso = chave;
        avisoTempo = 50;
    }
}
