package com.onipotencia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.onipotencia.entity.BuracoNegro;
import com.onipotencia.entity.Estrela;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Quaternionf;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Efeitos no cliente:
 * - Altura: o corpo é esticado (ou encolhido) só na vertical.
 * - Buraco negro: quem está perto é esticado na direção dele (espaguetificação), e a sua câmera distorce
 *   (o campo de visão puxa e a imagem gira) quanto mais perto você chega: o espaço-tempo dobrando.
 */
public final class EfeitosEspaco {
    private EfeitosEspaco() {}

    private static final List<BuracoNegro> BURACOS = new ArrayList<>();
    private static final List<Estrela> ESTRELAS = new ArrayList<>();
    private static final Deque<Boolean> PILHA = new ArrayDeque<>();

    public static List<BuracoNegro> buracos() {
        return BURACOS;
    }

    @SubscribeEvent
    public static void aoTick(ClientTickEvent.Post event) {
        BURACOS.clear();
        ESTRELAS.clear();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        saltos(mc);
        Transcendentes.aoTick(mc);
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof BuracoNegro b) BURACOS.add(b);
            else if (e instanceof Estrela st) ESTRELAS.add(st);
        }
        PILHA.clear();
    }

    private static int segurando = 0;

    /**
     * Velocidade imensurável: cada toque no W/A/S/D é um salto instantâneo (o servidor faz o salto).
     * Segurando a tecla, depois de um instante os saltos se repetem.
     */
    private static void saltos(Minecraft mc) {
        var o = mc.options;
        boolean pode = ClientHooks.imensuravel && mc.player != null && mc.screen == null;
        int frente = 0, lado = 0;
        while (o.keyUp.consumeClick()) frente = 1;
        while (o.keyDown.consumeClick()) frente = -1;
        while (o.keyLeft.consumeClick()) lado = 1;
        while (o.keyRight.consumeClick()) lado = -1;
        if (!pode) {
            segurando = 0;
            return;
        }
        int fSeg = (o.keyUp.isDown() ? 1 : 0) - (o.keyDown.isDown() ? 1 : 0);
        int lSeg = (o.keyLeft.isDown() ? 1 : 0) - (o.keyRight.isDown() ? 1 : 0);
        boolean apertou = frente != 0 || lado != 0;
        if (fSeg != 0 || lSeg != 0) segurando++;
        else segurando = 0;
        if (!apertou && segurando > 6 && segurando % 3 == 0) {
            frente = fSeg;
            lado = lSeg;
        } else if (apertou) {
            if (frente == 0) frente = fSeg;
            if (lado == 0) lado = lSeg;
        }
        if (frente != 0 || lado != 0) {
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.onipotencia.network.PiscarPayload(frente, lado));
        }
    }

    /** O buraco negro que mais puxa este ponto, e o quanto (0 = nada, 1 = no horizonte). */
    private static BuracoNegro maisForte(Vec3 p, double[] forca) {
        BuracoNegro melhor = null;
        double max = 0;
        for (BuracoNegro b : BURACOS) {
            if (b.isRemoved()) continue;
            double d = b.position().distanceTo(p);
            double alcance = b.alcance();
            if (d >= alcance) continue;
            double k = Mth.clamp((alcance - d) / Math.max(1.0, alcance - b.raio()), 0.0, 1.0);
            if (k > max) {
                max = k;
                melhor = b;
            }
        }
        forca[0] = max;
        return melhor;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void antes(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity e = event.getEntity();
        float altura = ClientHooks.altura(e.getId());
        double[] forca = new double[1];
        BuracoNegro b = BURACOS.isEmpty() ? null : maisForte(e.getPosition(event.getPartialTick()).add(0, e.getBbHeight() / 2, 0), forca);
        boolean esticar = b != null && forca[0] > 0.02;
        if (!esticar && Math.abs(altura - 1.0F) < 0.001F) {
            PILHA.push(false);
            return;
        }
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        PILHA.push(true);
        if (esticar) {
            Vec3 centro = e.getPosition(event.getPartialTick()).add(0, e.getBbHeight() / 2, 0);
            Vec3 dir = b.position().subtract(centro);
            if (dir.lengthSqr() > 1.0E-6) {
                dir = dir.normalize();
                double k = forca[0];
                float s = (float) (1.0 + 3.0 * k * k);       // até 4x mais comprido...
                float fino = (float) (1.0 / Math.sqrt(s));   // ...e mais fino
                Quaternionf q = new Quaternionf().rotationTo(0.0F, 1.0F, 0.0F, (float) dir.x, (float) dir.y, (float) dir.z);
                float meio = e.getBbHeight() / 2.0F;
                ps.translate(0, meio, 0);
                ps.mulPose(q);
                ps.scale(fino, s, fino);
                ps.mulPose(new Quaternionf(q).conjugate());
                ps.translate(0, -meio, 0);
            }
        }
        if (Math.abs(altura - 1.0F) >= 0.001F) ps.scale(1.0F, altura, 1.0F);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void depois(RenderLivingEvent.Post<?, ?> event) {
        if (!PILHA.isEmpty() && PILHA.pop()) event.getPoseStack().popPose();
    }

    // ---- Câmera: o espaço-tempo distorcendo perto do buraco negro ----

    private static double proximidade(Vec3 camera) {
        if (BURACOS.isEmpty()) return 0;
        double[] forca = new double[1];
        maisForte(camera, forca);
        return forca[0];
    }

    @SubscribeEvent
    public static void campoDeVisao(ViewportEvent.ComputeFov event) {
        double k = proximidade(event.getCamera().getPosition());
        if (k <= 0) return;
        double tempo = (Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime()) + event.getPartialTick();
        double pulso = 1.0 + 0.06 * k * Math.sin(tempo * 0.35);
        event.setFOV(event.getFOV() * (1.0 + 0.45 * k * k) * pulso);
    }

    @SubscribeEvent
    public static void angulos(ViewportEvent.ComputeCameraAngles event) {
        double tempo = (Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime()) + event.getPartialTick();
        double k = proximidade(event.getCamera().getPosition());
        if (k > 0) event.setRoll(event.getRoll() + (float) (k * k * 22.0 * Math.sin(tempo * 0.06)));
        // a onda da supernova sacode a tela
        double tremor = tremorSupernova(event.getCamera().getPosition());
        if (tremor > 0) {
            event.setYaw(event.getYaw() + (float) (tremor * 3.0 * Math.sin(tempo * 2.3)));
            event.setPitch(event.getPitch() + (float) (tremor * 2.5 * Math.sin(tempo * 3.1 + 1.0)));
            event.setRoll(event.getRoll() + (float) (tremor * 4.0 * Math.sin(tempo * 1.7 + 2.0)));
        }
    }

    private static double tremorSupernova(Vec3 camera) {
        double max = 0;
        for (Estrela e : ESTRELAS) {
            if (e.isRemoved() || e.fase() != Estrela.SUPERNOVA) continue;
            double d = e.position().distanceTo(camera);
            double onda = Estrela.raioDaOnda(e.explosao(), e.idade());
            // treme forte quando a onda passa por você, e um pouco no começo
            double perto = Math.max(0, 1.0 - Math.abs(d - onda) / 40.0);
            double comeco = Math.max(0, 1.0 - e.idade() / 40.0) * Math.max(0, 1.0 - d / (e.explosao() * 3.0));
            max = Math.max(max, Math.max(perto, comeco));
        }
        return max;
    }

    /** O clarão da supernova: a tela fica branca e vai voltando. */
    @SubscribeEvent
    public static void clarao(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || ESTRELAS.isEmpty()) return;
        float max = 0;
        for (Estrela e : ESTRELAS) {
            if (e.isRemoved() || e.fase() != Estrela.SUPERNOVA) continue;
            double d = e.position().distanceTo(mc.player.getEyePosition());
            double alcance = e.explosao() * 3.0;
            if (d > alcance) continue;
            float a = Mth.clamp(1.0F - e.idade() / 45.0F, 0, 1) * (float) Math.min(1.0, 1.3 - d / alcance);
            max = Math.max(max, a);
        }
        if (max <= 0.01F) return;
        int alfa = (int) (Mth.clamp(max, 0, 1) * 255);
        event.getGuiGraphics().fill(0, 0, event.getGuiGraphics().guiWidth(), event.getGuiGraphics().guiHeight(),
                (alfa << 24) | 0xFFF8F0);
    }
}
