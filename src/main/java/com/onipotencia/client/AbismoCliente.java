package com.onipotencia.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.logging.LogUtils;
import com.onipotencia.Abismo;
import com.onipotencia.MorteContinua;
import com.onipotencia.Onipotencia;
import com.onipotencia.network.AbismoPayload;
import net.neoforged.neoforge.network.PacketDistributor;
import com.onipotencia.network.TelaDeMortePayload;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.slf4j.Logger;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * O lado do cliente do Ultimate Abyss: o céu escuro cheio de universos, o Yog-Sothoth gigante no centro, e a tela de
 * morte (fecha quando ele te chama; não abre mais quando quem tenta abrir é uma linha que ele apagou).
 */
public final class AbismoCliente {
    private AbismoCliente() {}

    private static final Logger LOGGER = LogUtils.getLogger();

    public static final ResourceLocation EFEITO = ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "abismo");
    static final ResourceLocation UNIVERSO = ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "textures/environment/universo.png");
    static final ResourceLocation ESTRELAS = ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "textures/environment/estrelas.png");
    static final ResourceLocation GALAXIA = ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "textures/environment/galaxia.png");
    static final ResourceLocation TEXTURA_YOG = ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "textures/entity/yog_sothoth.png");
    static final ResourceLocation TEX_TENTACULO = ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "textures/entity/yog_tentaculo.png");
    private static final ResourceLocation MODELO = ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "modelos/yog_sothoth.bin");
    private static ModeloYog modelo;
    private static boolean tentouModelo = false;

    /** As texturas do Yog-Sothoth com mipmaps (registradas antes do primeiro uso; o F3+T recarrega pela própria classe). */
    static void texturas() {
        try {
            net.minecraft.client.renderer.texture.TextureManager tm = Minecraft.getInstance().getTextureManager();
            if (!(tm.getTexture(TEXTURA_YOG, null) instanceof TexturaMipmap)) tm.register(TEXTURA_YOG, new TexturaMipmap(TEXTURA_YOG, 4, true));
            if (!(tm.getTexture(TEX_TENTACULO, null) instanceof TexturaMipmap)) tm.register(TEX_TENTACULO, new TexturaMipmap(TEX_TENTACULO, 4, false));
        } catch (Throwable t) {
            LOGGER.warn("[Onipotência] Texturas do Yog-Sothoth sem mipmaps: {}", t.toString());
        }
    }

    /** O modelo 3D do Yog-Sothoth (lido uma vez); null se não deu para ler (aí ele é desenhado sem o modelo). */
    static ModeloYog modelo() {
        if (!tentouModelo) {
            tentouModelo = true;
            try (java.io.InputStream in = Minecraft.getInstance().getResourceManager().open(MODELO)) {
                modelo = ModeloYog.ler(in);
                LOGGER.info("[Onipotência] Modelo do Yog-Sothoth: {} vértices, {} triângulos.", modelo.nv, modelo.nt);
            } catch (Throwable t) {
                LOGGER.warn("[Onipotência] Não deu para ler o modelo do Yog-Sothoth: {}", t.toString());
            }
        }
        return modelo;
    }

    /** Sem céu do jogo, sem nuvens, sem sol: o fundo é preto (os universos são desenhados por nós). */
    public static class EfeitoAbismo extends DimensionSpecialEffects {
        public EfeitoAbismo() {
            super(Float.NaN, false, DimensionSpecialEffects.SkyType.NONE, false, false);
        }

        @Override
        public Vec3 getBrightnessDependentFogColor(Vec3 cor, float brilho) {
            return Vec3.ZERO;
        }

        @Override
        public boolean isFoggyAt(int x, int y) {
            return false;
        }

        @Override
        public float[] getSunriseColor(float tempo, float parcial) {
            return null;
        }
    }

    static boolean noAbismo() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && Abismo.noDominio(mc.level);
    }

    @SubscribeEvent
    public static void corDaNevoa(ViewportEvent.ComputeFogColor event) {
        if (!noAbismo()) return;
        event.setRed(0.0F);
        event.setGreen(0.0F);
        event.setBlue(0.0F);
    }

    // =====================================================================
    // O desenho (logo depois do céu, com uma câmera que enxerga longe)
    // =====================================================================

    private static boolean avisou = false;

    @SubscribeEvent
    public static void aoDesenhar(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY || !noAbismo() || event.getPoseStack() == null) return;
        try {
            passe(event);
        } catch (Throwable t) {
            if (!avisou) {
                avisou = true;
                LOGGER.warn("[Onipotência] Não deu para desenhar o domínio do Yog-Sothoth: {}", t.toString());
            }
        }
    }

    private static void passe(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        Matrix4f proj = event.getProjectionMatrix();
        if (Math.abs(proj.m23() + 1.0F) > 1.0E-3F) return; // sem perspectiva
        float a = proj.m22(), b = proj.m32();
        float n = b / (a - 1.0F), fv = b / (a + 1.0F);
        if (!(n > 0) || !(fv > n)) return;
        // até onde precisa enxergar: os universos estão a ~3400 blocos
        float f = 4500.0F;
        float a2 = (f + n) / (n - f), b2 = 2.0F * f * n / (n - f);
        Matrix4f ajuste = new Matrix4f();
        ajuste.m22(b2 / b);
        ajuste.m32(b2 * a / b - a2);
        Matrix4f longe = new Matrix4f(ajuste).mul(proj);

        Matrix4f projAntes = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting ordemAntes = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(longe, VertexSorting.DISTANCE_TO_ORIGIN);
        org.joml.Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.identity();
        RenderSystem.applyModelViewMatrix();
        try {
            PoseStack ps = new PoseStack();
            ps.mulPose(event.getModelViewMatrix()); // a rotação da câmera
            MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
            Camera camera = event.getCamera();
            Vec3 c = camera.getPosition();
            Vector3f esq = camera.getLeftVector(), cima = camera.getUpVector();
            double tempo = (mc.level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false)) / 20.0;
            DesenhoYog.universos(ps.last().pose(), buf, esq, cima, tempo);
            ps.pushPose();
            ps.translate(Abismo.CX - c.x, Abismo.CY - c.y, Abismo.CZ - c.z);
            DesenhoYog.ser(ps.last().pose(), buf, c.x - Abismo.CX, c.y - Abismo.CY, c.z - Abismo.CZ, esq, cima, tempo);
            ps.popPose();
            buf.endBatch();
        } finally {
            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(projAntes, ordemAntes);
        }
        // a profundidade dele é de outra câmera: some, e o resto do mundo (você, a sua mão) se desenha por cima
        RenderSystem.clear(256, Minecraft.ON_OSX);
    }

    // =====================================================================
    // A tela de morte
    // =====================================================================

    /** O que o Yog-Sothoth apagou ("dano:...", "codigo:classe", "mod:nome"). */
    private static final Set<String> APAGADAS = ConcurrentHashMap.newKeySet();
    /** Tiques em que a tela de morte não abre (o resgate está acontecendo). */
    private static int resgate = 0;
    /** A classe@mod de outro mod que abriu a tela de morte que está aberta agora (null se foi o jogo). */
    private static String forcada = null;
    private static int tiquesForcada = 0;
    /** Quantas vezes seguidas a tela de morte foi segurada esperando o servidor confirmar a morte. */
    private static int segurada = 0;
    private static int vivoNaTela = 0, mortoNaTela = 0;

    /** O nível da Resistência do Abismo (vem do servidor junto com as marcas). */
    private static int nivel = 0;

    public static void apagadas(List<String> lista) {
        APAGADAS.clear();
        int n = 0;
        for (String s : lista) {
            if (s.startsWith("nivel:")) {
                try {
                    n = Integer.parseInt(s.substring(6));
                } catch (NumberFormatException ignored) {
                    // nada
                }
            } else {
                APAGADAS.add(s);
            }
        }
        nivel = n;
    }

    public static void receber(AbismoPayload p) {
        Minecraft mc = Minecraft.getInstance();
        resgate = p.acao() == AbismoPayload.RENASCER ? 200 : p.acao() == AbismoPayload.FECHAR ? 20 : 60;
        forcada = null;
        segurada = 0;
        if (mc.screen instanceof DeathScreen || mc.screen instanceof DeathScreen.TitleConfirmScreen) mc.setScreen(null);
        if (p.acao() == AbismoPayload.RENASCER && mc.player != null) mc.player.respawn();
    }

    private static boolean vivo(Minecraft mc) {
        return mc.player != null && mc.player.getHealth() > 0.0F && !mc.player.isDeadOrDying();
    }

    /** A tela de morte veio do pacote de morte do servidor (morte de verdade)? */
    private static boolean doServidor() {
        try {
            return STACK.walk(s -> s.anyMatch(f -> f.getClassName().equals("net.minecraft.client.multiplayer.ClientPacketListener")));
        } catch (Throwable t) {
            return true;
        }
    }

    private static final StackWalker STACK = StackWalker.getInstance();

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void aoAbrirTela(ScreenEvent.Opening event) {
        if (!(event.getNewScreen() instanceof DeathScreen)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (resgate > 0 || noAbismo()) {
            event.setCanceled(true);
            return;
        }
        if (!APAGADAS.isEmpty() && MorteContinua.codigoNaPilha(APAGADAS)) {
            event.setCanceled(true); // uma linha apagada tentando abrir a tela de morte: não vale mais
            return;
        }
        boolean servidor = doServidor();
        if (!servidor && !APAGADAS.isEmpty() && segurada < 40) {
            // a vida zerou só aqui no cliente (o servidor não mandou morrer): antes de mostrar, pergunta ao servidor
            if (segurada % 20 == 0) net.neoforged.neoforge.network.PacketDistributor.sendToServer(new TelaDeMortePayload(""));
            segurada++;
            event.setCanceled(true);
            return;
        }
        MorteContinua.Origem o = MorteContinua.origem();
        if (o == null || servidor) return; // o próprio jogo abriu (morte de verdade): o servidor já conta
        if (nivel >= 4) {
            event.setCanceled(true); // nível 4 da Resistência do Abismo: tela de morte aberta por outro mod não aparece
            return;
        }
        forcada = o.classe() + "@" + (o.modulo() == null ? "" : o.modulo());
        tiquesForcada = 0;
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(new TelaDeMortePayload(forcada));
    }

    @SubscribeEvent
    public static void aoTick(ClientTickEvent.Post event) {
        if (resgate > 0) resgate--;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            forcada = null;
            return;
        }
        boolean vivo = vivo(mc);
        if (vivo) segurada = 0;
        if (!(mc.screen instanceof DeathScreen)) {
            forcada = null;
            vivoNaTela = 0;
            mortoNaTela = 0;
            return;
        }
        if (vivo) {
            mortoNaTela = 0;
            // tela de morte com você vivo nunca é de verdade (o jogo fecha ela ao renascer): fecha
            if (++vivoNaTela >= 10) {
                vivoNaTela = 0;
                mc.setScreen(null);
                return;
            }
            // e se foi outro mod que abriu, conta (presa na tela é morrer de novo e de novo)
            if (forcada != null && ++tiquesForcada % 160 == 0) net.neoforged.neoforge.network.PacketDistributor.sendToServer(new TelaDeMortePayload(forcada));
        } else {
            vivoNaTela = 0;
            // morto aqui e o botão de renascer não resolve? a cada 3 s o servidor confere se você está vivo lá
            if (++mortoNaTela % 60 == 0) net.neoforged.neoforge.network.PacketDistributor.sendToServer(new TelaDeMortePayload(""));
        }
    }

    @SubscribeEvent
    public static void aoSair(ClientPlayerNetworkEvent.LoggingOut event) {
        APAGADAS.clear();
        nivel = 0;
        resgate = 0;
        forcada = null;
        segurada = 0;
    }
}
