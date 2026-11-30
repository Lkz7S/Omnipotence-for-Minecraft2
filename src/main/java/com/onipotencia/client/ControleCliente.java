package com.onipotencia.client;

import com.onipotencia.AzathothControle;
import com.onipotencia.network.AzathothAcaoPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Virar Azathoth, do lado de quem joga.
 *
 * - Z: você vira ele (a tela pisca preta e abre nos olhos dele); Z de novo: volta à forma humana, do lado dele.
 * - O seu corpo fica no coração dele, e a câmera é a dele. F5 troca: de dentro (do coração), de trás, de frente.
 * - WASD, espaço e shift: movem Azathoth para onde você olha (Ctrl: mais rápido). A boca dele aponta para onde você olha.
 * - Clique esquerdo: devorar ao acaso. Segurar o clique direito por 3 segundos: ACORDAR.
 * - B: fechar os olhos dele (tela toda preta: ele é cego). B de novo abre.
 */
public final class ControleCliente {
    private ControleCliente() {}

    public static final KeyMapping TECLA =
            new KeyMapping("key.onipotencia.azathoth", GLFW.GLFW_KEY_Z, "key.categories.onipotencia");
    public static final KeyMapping OLHOS =
            new KeyMapping("key.onipotencia.olhos", GLFW.GLFW_KEY_B, "key.categories.onipotencia");

    /** Tiques segurando o clique direito para acordá-lo. */
    private static final int CARGA = 60;

    private static boolean ativo, olhosFechados;
    private static float escuro, escuroAntes;
    /** Tiques da passagem (a tela pisca preta enquanto o corpo vai para o coração dele). */
    private static int passagem;
    private static int carga, desdeInicio, recargaDevorar, envio, batida;
    private static boolean acordou;
    private static boolean frente, tras, esquerda, direita, sobe, desce;
    private static float ultFrente, ultLado, ultSubir;
    private static boolean ultCorrer;

    public static void definir(boolean v) {
        if (v && !ativo) {
            desdeInicio = 0;
            passagem = 12;
        }
        if (!v && ativo) passagem = 8;
        ativo = v;
        carga = 0;
        acordou = false;
    }

    public static boolean ativo() {
        return ativo;
    }

    /** A tela está toda preta: os olhos dele fechados (o mundo nem precisa ser desenhado). */
    public static boolean cego() {
        return ativo && olhosFechados && escuro >= 0.999F;
    }

    public static void esquecer() {
        ativo = false;
        escuro = 0;
        escuroAntes = 0;
        carga = 0;
        passagem = 0;
    }

    private static void enviar(AzathothAcaoPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() != null) PacketDistributor.sendToServer(p);
    }

    // =====================================================================
    // Tique
    // =====================================================================

    @SubscribeEvent
    public static void aoTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (TECLA.consumeClick()) {
            if (mc.player != null && mc.screen == null) enviar(AzathothAcaoPayload.so(AzathothControle.CONTROLAR));
        }
        while (OLHOS.consumeClick()) {
            if (ativo && mc.screen == null) {
                olhosFechados = !olhosFechados;
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WARDEN_HEARTBEAT, olhosFechados ? 0.5F : 0.8F, 0.6F));
            }
        }
        if (mc.player == null || mc.level == null) {
            esquecer();
            return;
        }
        escuroAntes = escuro;
        if (passagem > 0) passagem--;
        boolean preto = passagem > 0 || (ativo && olhosFechados);
        escuro = preto ? Math.min(1.0F, escuro + 0.25F) : Math.max(0.0F, escuro - 0.06F);
        if (!ativo) {
            carga = 0;
            return;
        }
        desdeInicio++;
        if (recargaDevorar > 0) recargaDevorar--;

        // o movimento vai para ele
        float f = (frente ? 1 : 0) - (tras ? 1 : 0), l = (esquerda ? 1 : 0) - (direita ? 1 : 0), s = (sobe ? 1 : 0) - (desce ? 1 : 0);
        boolean correr = mc.options.keySprint.isDown();
        envio++;
        if (f != ultFrente || l != ultLado || s != ultSubir || correr != ultCorrer || envio >= 10) {
            enviar(new AzathothAcaoPayload(AzathothControle.MOVER, f, l, s, correr));
            ultFrente = f;
            ultLado = l;
            ultSubir = s;
            ultCorrer = correr;
            envio = 0;
        }

        // acordar: segurar o botão de usar
        boolean segurando = mc.screen == null && mc.options.keyUse.isDown();
        if (segurando && !acordou) {
            carga++;
            float c = (float) carga / CARGA;
            if (--batida <= 0) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WARDEN_HEARTBEAT, 0.5F + 0.4F * c, 0.6F + 0.4F * c));
                batida = Math.max(4, 18 - (int) (14 * c));
            }
            if (carga >= CARGA) {
                enviar(AzathothAcaoPayload.so(AzathothControle.ACORDAR));
                acordou = true;
            }
        } else if (!segurando) {
            carga = Math.max(0, carga - 3);
            batida = 0;
            if (carga == 0) acordou = false;
        }
    }

    /** O seu corpo fica no coração dele (suave, a cada tique; o servidor só corrige se ficar longe demais). */
    @SubscribeEvent
    public static void noCoracao(PlayerTickEvent.Pre event) {
        posicionar(event.getEntity());
    }

    @SubscribeEvent
    public static void noCoracaoDepois(PlayerTickEvent.Post event) {
        posicionar(event.getEntity());
    }

    private static void posicionar(net.minecraft.world.entity.player.Player p) {
        if (!ativo || !(p instanceof LocalPlayer eu) || eu != Minecraft.getInstance().player) return;
        double[] c = AzathothCliente.controlado(1.0F);
        if (c == null) return;
        eu.noPhysics = true;
        eu.setDeltaMovement(Vec3.ZERO);
        eu.resetFallDistance();
        eu.setPos(c[0], c[1] - eu.getEyeHeight(), c[2]);
    }

    /** As teclas de andar movem Azathoth; o seu corpo não anda sozinho. */
    @SubscribeEvent
    public static void aoMover(MovementInputUpdateEvent event) {
        if (!ativo) return;
        Input in = event.getInput();
        frente = in.up;
        tras = in.down;
        esquerda = in.left;
        direita = in.right;
        sobe = in.jumping;
        desce = in.shiftKeyDown;
        in.forwardImpulse = 0;
        in.leftImpulse = 0;
        in.up = false;
        in.down = false;
        in.left = false;
        in.right = false;
        in.jumping = false;
        in.shiftKeyDown = false;
    }

    /** Clique esquerdo devora; o direito (segurado) acorda. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void aoClicar(InputEvent.InteractionKeyMappingTriggered event) {
        if (!ativo) return;
        event.setSwingHand(false);
        event.setCanceled(true);
        if (event.isAttack() && recargaDevorar == 0) {
            enviar(AzathothAcaoPayload.so(AzathothControle.DEVORAR));
            recargaDevorar = 8;
        }
    }

    /** Ele não tem mãos humanas. */
    @SubscribeEvent
    public static void semMao(RenderHandEvent event) {
        if (ativo) event.setCanceled(true);
    }

    // =====================================================================
    // A tela
    // =====================================================================

    /** Olhos fechados: tudo preto (só o chat aparece, se você abrir). */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void aoDesenharTela(RenderGuiEvent.Pre event) {
        if (!cego()) return;
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        g.fill(0, 0, w, h, 0xFF000000);
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (carga > 0) olho(g, w, h, Mth.clamp((carga + pt) / CARGA, 0.0F, 1.0F), 1.0F);
        dicas(g, w, h);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void camada(RenderGuiLayerEvent.Pre event) {
        if (!cego()) return;
        if (event.getName().equals(VanillaGuiLayers.CHAT) && Minecraft.getInstance().screen instanceof ChatScreen) return;
        event.setCanceled(true);
    }

    /** Olhos abertos: as dicas, e o escuro crescendo com o olho abrindo enquanto você segura para acordá-lo. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void aoDesenharPorCima(RenderGuiEvent.Post event) {
        if (cego()) return;
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float a = Mth.lerp(pt, escuroAntes, escuro);
        if (a > 0.004F) g.fill(0, 0, w, h, ((int) (Mth.clamp(a, 0.0F, 1.0F) * 255) << 24));
        if (!ativo) return;
        if (carga > 0) {
            float c = Mth.clamp((carga + pt) / CARGA, 0.0F, 1.0F);
            g.fill(0, 0, w, h, ((int) (c * 0.8F * 255) << 24));
            olho(g, w, h, c, c);
        }
        dicas(g, w, h);
    }

    private static void dicas(GuiGraphics g, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        float a = Mth.clamp((260 - desdeInicio) / 60.0F, 0.0F, 1.0F) * 0.85F;
        if (a > 0.03F) {
            int cor = ((int) (a * 255) << 24) | 0xC8B8D8;
            int y = 8;
            g.drawCenteredString(mc.font, Component.translatable("onipotencia.msg.azathoth_dica_1"), w / 2, y, cor);
            g.drawCenteredString(mc.font, Component.translatable("onipotencia.msg.azathoth_dica_2"), w / 2, y + 12, cor);
            g.drawCenteredString(mc.font, Component.translatable("onipotencia.msg.azathoth_dica_3", TECLA.getTranslatedKeyMessage(),
                    OLHOS.getTranslatedKeyMessage()), w / 2, y + 24, cor);
        }
        if (carga > 0) {
            int cor = ((int) (Mth.clamp(carga / 20.0F, 0.0F, 1.0F) * 200 + 20) << 24) | 0xB04030;
            g.drawCenteredString(mc.font, Component.translatable("onipotencia.msg.azathoth_acordando").withStyle(ChatFormatting.ITALIC),
                    w / 2, h / 2 + 28, cor);
        }
    }

    /** Um olho se abrindo no meio da tela enquanto você segura para acordá-lo. */
    private static void olho(GuiGraphics g, int w, int h, float c, float opaco) {
        int cx = w / 2, cy = h / 2;
        float meiaLargura = w * 0.22F;
        int meiaAltura = Math.max(1, (int) (c * h * 0.07F));
        int r = (int) Mth.lerp(c, 90, 255), gg = (int) Mth.lerp(c, 10, 200), b = (int) Mth.lerp(c, 10, 140);
        int alfa = (int) (Mth.clamp(opaco, 0.05F, 1.0F) * 255) << 24;
        int esclera = alfa | (r << 16) | (gg << 8) | b;
        for (int dy = -meiaAltura; dy <= meiaAltura; dy++) {
            double k = (double) dy / (meiaAltura + 0.5);
            int meia = (int) (meiaLargura * Math.sqrt(Math.max(0.0, 1.0 - k * k)));
            if (meia > 0) g.fill(cx - meia, cy + dy, cx + meia, cy + dy + 1, esclera);
        }
        if (c > 0.45F) {
            int pa = (int) ((c - 0.45F) / 0.55F * meiaAltura);
            int pl = Math.max(1, (int) (meiaAltura * 0.25F));
            g.fill(cx - pl, cy - pa, cx + pl, cy + pa + 1, alfa | 0x050005);
        }
    }
}
