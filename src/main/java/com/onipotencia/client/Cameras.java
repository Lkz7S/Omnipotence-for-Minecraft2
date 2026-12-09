package com.onipotencia.client;

import com.onipotencia.Axiomas;
import com.onipotencia.Coordenadas;
import com.onipotencia.Hiperespaco;
import com.onipotencia.Mundos;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.joml.Matrix4f;

import java.util.Set;

/**
 * A câmera de cada dimensão:
 *
 *  0ª  não há o que ver: tela preta e um único pixel (você é um ponto)
 *  1ª  de lado, sem perspectiva (side-scroller puro): a câmera não vira, só a linha passa
 *  2ª  de cima, sem perspectiva (top-down); F5 mostra o plano "de lado", como um ser do plano o veria
 *  4ª  balança devagar pelo eixo W, com o campo de visão mais aberto (você vê "mais" espaço)
 *  5ª  sobe e desce de leve, entre as fatias, ainda mais aberto
 *  6ª  gira junto com o círculo do tempo (o ângulo da fase vira inclinação da câmera)
 *  7ª  fecha conforme você mergulha (dentro da esfera)
 *  8ª  o campo de visão pulsa (as representações trocando)
 *  9ª  treme entre possibilidades
 * 10ª  tomba para o lado da gravidade
 * 11ª  sempre de fora: a câmera fica longe, atrás de você (você observa)
 */
public final class Cameras {
    private Cameras() {}

    public static final ResourceLocation EFEITO_VAZIO = ResourceLocation.fromNamespaceAndPath(com.onipotencia.Onipotencia.MODID, "vazio");

    /** Céu nenhum (o fundo é a cor da névoa) e sem nuvens: para o ponto, a linha, o plano, a 4ª e o lado de fora. */
    public static class EfeitoVazio extends DimensionSpecialEffects {
        public EfeitoVazio() {
            super(Float.NaN, false, DimensionSpecialEffects.SkyType.NONE, false, false);
        }

        @Override
        public Vec3 getBrightnessDependentFogColor(Vec3 cor, float brilho) {
            return cor;
        }

        @Override
        public boolean isFoggyAt(int x, int y) {
            return false;
        }
    }

    private static int dimensao() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? 3 : Mundos.dimensao(mc.player);
    }

    /** 0ª dimensão: o mundo não é desenhado (mixin em GameRenderer#renderLevel). */
    public static boolean ponto() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && Mundos.ehPonto(mc.level);
    }

    private static boolean ortografica() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && (Mundos.ehLinha(mc.level) || Mundos.ehPlano(mc.level));
    }

    private static boolean deCima() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && Mundos.ehPlano(mc.level) && mc.options.getCameraType() == CameraType.FIRST_PERSON;
    }

    // ---------------- Onde a câmera fica (mixin no fim de Camera#setup) ----------------

    public record Pose(double x, double y, double z, float yaw, float pitch, float roll, boolean destacada) {}

    public static Pose pose(Entity foco, float parcial, boolean destacada) {
        Minecraft mc = Minecraft.getInstance();
        if (foco == null || mc.level == null || foco != mc.player) return null;
        if (ControleCliente.ativo()) {
            Pose p = azathoth(foco, parcial);
            if (p != null) return p;
        }
        double x = Mth.lerp(parcial, foco.xo, foco.getX());
        double y = Mth.lerp(parcial, foco.yo, foco.getY());
        double z = Mth.lerp(parcial, foco.zo, foco.getZ());
        float yaw = foco.getViewYRot(parcial);
        if (Mundos.ehPlano(mc.level)) {
            if (deCima()) return new Pose(x, Mundos.PLANO + 18, z, yaw, 90.0F, 0.0F, true);
            // "de lado": olhando o plano pela beirada, como um ser do plano o vê
            double r = Math.toRadians(yaw);
            return new Pose(x - Math.cos(r) * 16, Mundos.PLANO + 1.2, z - Math.sin(r) * 16, yaw - 90.0F, 0.0F, 0.0F, true);
        }
        if (Mundos.ehLinha(mc.level)) {
            // de lado, olhando para o norte: a linha corre da esquerda (oeste) para a direita (leste)
            return new Pose(x, Mundos.PLANO + 1.0, 0.5 + 16, 180.0F, 0.0F, 0.0F, true);
        }
        if (Mundos.ehOnze(mc.level) && !destacada) {
            // de fora: longe, atrás e acima de você
            float pitch = foco.getViewXRot(parcial);
            Vec3 olhar = Vec3.directionFromRotation(pitch, yaw);
            double ey = y + foco.getEyeHeight();
            return new Pose(x - olhar.x * 9, ey - olhar.y * 9 + 2.5, z - olhar.z * 9, yaw, pitch, 0.0F, true);
        }
        return null;
    }

    /**
     * Quem virou Azathoth vê com os olhos dele (F5 troca):
     * primeira pessoa = do buraco negro (a cabeça dele); atrás = de trás e de cima dele; frente = de frente, vendo o peito.
     * A câmera não se afasta mais que o alcance da visão (longe disso o jogo não desenha o chão em volta dele).
     */
    private static Pose azathoth(Entity foco, float parcial) {
        Minecraft mc = Minecraft.getInstance();
        double[] c = AzathothCliente.controlado(parcial);
        if (c == null) return null;
        float yaw = foco.getViewYRot(parcial), pitch = foco.getViewXRot(parcial);
        CameraType tipo = mc.options.getCameraType();
        if (tipo == CameraType.FIRST_PERSON) {
            // ele não tem cabeça: vê do buraco negro, olhando por cima do próprio corpo
            double[] cab = AzathothCliente.cabeca(parcial);
            if (cab != null) return new Pose(cab[0], cab[1], cab[2], yaw, pitch, 0.0F, false);
            return new Pose(c[0], c[1], c[2], yaw, pitch, 0.0F, false);
        }
        double visao = mc.options.getEffectiveRenderDistance() * 16.0;
        double dist = Mth.clamp(visao * 0.7, 24.0, c[3] * 2.4 + 24.0);
        Vec3 olhar = Vec3.directionFromRotation(pitch, yaw);
        if (tipo == CameraType.THIRD_PERSON_BACK) {
            return new Pose(c[0] - olhar.x * dist, c[1] - olhar.y * dist + dist * 0.15, c[2] - olhar.z * dist, yaw, pitch, 0.0F, true);
        }
        return new Pose(c[0] + olhar.x * dist, c[1] + olhar.y * dist, c[2] + olhar.z * dist, yaw + 180.0F, -pitch, 0.0F, true);
    }

    // ---------------- Projeção sem perspectiva (mixin em GameRenderer#getProjectionMatrix) ----------------

    public static Matrix4f projecao(Matrix4f normal) {
        if (!ortografica()) return normal;
        Minecraft mc = Minecraft.getInstance();
        float aspecto = (float) mc.getWindow().getWidth() / Math.max(1.0F, (float) mc.getWindow().getHeight());
        float h = Mundos.ehLinha(mc.level) ? 7.0F : deCima() ? 16.0F : 9.0F;
        return new Matrix4f().setOrtho(-h * aspecto, h * aspecto, -h, h, 0.05F, 400.0F);
    }

    // ---------------- Campo de visão e ângulos (4ª a 10ª) ----------------

    private static double fovAtual = 1.0;
    private static float yawExtra, pitchExtra, rollExtra;

    /** O giro (roll) da câmera das dimensões, posto pelo CameraMixin a cada quadro (0 = nenhum). */
    public static float rollPose;
    private static float tremYaw, tremPitch, tremRoll;
    private static long proximoTremor;

    private static double fovAlvo(int d, Coordenadas c, double t) {
        return switch (d) {
            case 4 -> 1.12;
            case 5 -> 1.18;
            case 6 -> 1.05 + Math.sin(t * 0.7) * 0.02;
            case 7 -> Math.max(0.62, 1.0 - 0.035 * (c == null ? 0 : c.prof)) - 0.05;
            case 8 -> 1.0 + Math.sin(t * 1.6) * 0.05;
            case 9 -> 1.07;
            case 11 -> 1.1;
            default -> 1.0;
        };
    }

    @SubscribeEvent
    public static void campoDeVisao(ViewportEvent.ComputeFov event) {
        if (!event.usedConfiguredFov()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        double t = (mc.level.getGameTime() + event.getPartialTick()) / 20.0;
        double alvo = fovAlvo(dimensao(), mc.player == null ? null : Hiperespaco.de(mc.player), t);
        fovAtual += (alvo - fovAtual) * 0.05;
        if (Math.abs(fovAtual - 1.0) > 0.001) event.setFOV(event.getFOV() * fovAtual);
    }

    @SubscribeEvent
    public static void angulos(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        int d = dimensao();
        Coordenadas c = Hiperespaco.de(mc.player);
        double t = (mc.level.getGameTime() + event.getPartialTick()) / 20.0;
        float ay = 0, ap = 0, ar = 0;
        switch (d) {
            case 4 -> {
                float forca = c != null && c.fw() != 0 ? 2.0F : 1.0F;
                ar = (float) Math.sin(t * 0.6) * 2.5F * forca;
                ay = (float) Math.sin(t * 0.35) * 1.2F * forca;
            }
            case 5 -> {
                ap = (float) Math.sin(t * 0.8) * 1.5F;
                ar = (float) Math.sin(t * 0.4) * 1.5F;
            }
            case 6 -> {
                double fase = c == null ? 0 : c.faseNormal();
                ar = (float) (Math.sin(fase) * 12.0);
                ay = (float) Math.cos(t * 0.9) * 0.8F;
                ap = (float) Math.sin(t * 0.9) * 0.8F;
            }
            case 7 -> {
                ap = (float) Math.sin(t * 0.5) * 1.2F;
                ar = (float) Math.sin(t * 0.3) * 1.0F;
            }
            case 9 -> {
                long agora = mc.level.getGameTime();
                if (agora >= proximoTremor) {
                    proximoTremor = agora + 4 + mc.level.random.nextInt(6);
                    tremYaw = (mc.level.random.nextFloat() - 0.5F) * 2.4F;
                    tremPitch = (mc.level.random.nextFloat() - 0.5F) * 1.6F;
                    tremRoll = (mc.level.random.nextFloat() - 0.5F) * 3.0F;
                }
                ay = tremYaw;
                ap = tremPitch;
                ar = tremRoll;
            }
            case 10 -> {
                int s = Axiomas.sentido;
                if (s >= Axiomas.NORTE && s <= Axiomas.OESTE) {
                    Vec3 gv = Axiomas.vetorAtual();
                    double yaw = Math.toRadians(event.getYaw());
                    ar = (float) ((gv.x * -Math.cos(yaw) + gv.z * -Math.sin(yaw)) * 25.0);
                } else if (s == Axiomas.CIMA) {
                    ar = (float) Math.sin(t * 1.0) * 6.0F;
                }
            }
            default -> {
            }
        }
        yawExtra += (ay - yawExtra) * 0.15F;
        pitchExtra += (ap - pitchExtra) * 0.15F;
        rollExtra += (ar - rollExtra) * 0.08F;
        if (Math.abs(yawExtra) > 0.01F) event.setYaw(event.getYaw() + yawExtra);
        if (Math.abs(pitchExtra) > 0.01F) event.setPitch(event.getPitch() + pitchExtra);
        if (Math.abs(rollExtra) > 0.01F) event.setRoll(event.getRoll() + rollExtra);
        if (rollPose != 0.0F) event.setRoll(event.getRoll() + rollPose);
    }

    // ---------------- A mão, a mira e o ponto ----------------

    @SubscribeEvent
    public static void mao(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (Mundos.ehBaixo(mc.level) || (Mundos.ehOnze(mc.level) && mc.options.getCameraType() == CameraType.FIRST_PERSON)) {
            event.setCanceled(true); // a câmera não está nos seus olhos
        }
    }

    private static final Set<ResourceLocation> NO_PONTO = Set.of(VanillaGuiLayers.CHAT, VanillaGuiLayers.TITLE,
            VanillaGuiLayers.SUBTITLE_OVERLAY, VanillaGuiLayers.OVERLAY_MESSAGE, VanillaGuiLayers.TAB_LIST, VanillaGuiLayers.SAVING_INDICATOR);

    @SubscribeEvent
    public static void camadaDaTela(RenderGuiLayerEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (Mundos.ehPonto(mc.level)) {
            if (!NO_PONTO.contains(event.getName())) Hud.esconder(event);
        } else if (ortografica() && event.getName().equals(VanillaGuiLayers.CROSSHAIR)) {
            Hud.esconder(event); // a mira do meio da tela não faz sentido vista de cima ou de lado
        }
    }

    /** 0ª dimensão: tudo preto, e você é um único pixel no meio. */
    @SubscribeEvent
    public static void desenharPonto(RenderGuiEvent.Pre event) {
        if (!ponto()) return;
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = event.getGuiGraphics();
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0xFF000000);
        double escala = mc.getWindow().getGuiScale();
        g.pose().pushPose();
        g.pose().scale((float) (1.0 / escala), (float) (1.0 / escala), 1.0F);
        int px = mc.getWindow().getWidth() / 2, py = mc.getWindow().getHeight() / 2;
        g.fill(px, py, px + 1, py + 1, 0xFFFFFFFF);
        g.pose().popPose();
    }
}
