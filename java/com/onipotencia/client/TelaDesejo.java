package com.onipotencia.client;

import com.onipotencia.ModItems;
import com.onipotencia.Onipotencia;
import com.onipotencia.network.DesejoPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * A tela do Infinito: um chat separado. O que você escreve acontece, e as respostas aparecem aqui.
 * Enter = desejar · Esc = fechar · ↑↓ = histórico · roda do mouse = rolar.
 */
public class TelaDesejo extends Screen {
    private static final List<Component> LOG = new ArrayList<>();
    private static final List<String> HISTORICO = new ArrayList<>();
    private static final int COR_TITULO = 0xFFD54F;
    private static final int COR_DICA = 0xB0B0C0;
    private static final int ALTURA_LINHA = 10;

    private EditBox caixa;
    private int posHistorico = -1;
    private int rolagem = 0;

    public TelaDesejo() {
        super(Component.translatable("tela.onipotencia.titulo"));
    }

    public static void abrir() {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof TelaDesejo)) mc.setScreen(new TelaDesejo());
    }

    /** Guarda uma linha no histórico da conversa (mesmo com a tela fechada). */
    public static void registrar(Component c) {
        LOG.add(c);
        while (LOG.size() > 300) LOG.remove(0);
    }

    public void adicionar(Component c) {
        registrar(c);
        rolagem = 0;
    }

    private int larguraCaixa() {
        return Math.min(380, this.width - 40);
    }

    @Override
    protected void init() {
        int largura = larguraCaixa();
        caixa = new EditBox(this.font, (this.width - largura) / 2, this.height - 36, largura, 20,
                Component.translatable("tela.onipotencia.titulo"));
        caixa.setMaxLength(500);
        caixa.setHint(Component.translatable("tela.onipotencia.exemplo"));
        addRenderableWidget(caixa);
        setInitialFocus(caixa);

        if (LOG.isEmpty()) {
            registrar(Component.translatable("tela.onipotencia.boasvindas1").withStyle(ChatFormatting.GOLD));
            registrar(Component.translatable("tela.onipotencia.boasvindas2").withStyle(ChatFormatting.GRAY));
            registrar(Component.translatable("tela.onipotencia.boasvindas3").withStyle(ChatFormatting.GRAY));
        }
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            desejar();
            return true;
        }
        if (key == GLFW.GLFW_KEY_UP && !HISTORICO.isEmpty()) {
            posHistorico = Math.min(posHistorico + 1, HISTORICO.size() - 1);
            caixa.setValue(HISTORICO.get(HISTORICO.size() - 1 - posHistorico));
            return true;
        }
        if (key == GLFW.GLFW_KEY_DOWN && posHistorico >= 0) {
            posHistorico--;
            caixa.setValue(posHistorico < 0 ? "" : HISTORICO.get(HISTORICO.size() - 1 - posHistorico));
            return true;
        }
        if (key == GLFW.GLFW_KEY_PAGE_UP) { rolagem += 5; return true; }
        if (key == GLFW.GLFW_KEY_PAGE_DOWN) { rolagem = Math.max(0, rolagem - 5); return true; }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY > 0) rolagem += 2;
        else if (scrollY < 0) rolagem = Math.max(0, rolagem - 2);
        return true;
    }

    private void desejar() {
        String texto = caixa.getValue().trim();
        if (texto.isEmpty()) return;

        HISTORICO.remove(texto);
        HISTORICO.add(texto);
        if (HISTORICO.size() > 50) HISTORICO.remove(0);
        posHistorico = -1;

        adicionar(Component.literal("» " + texto).withStyle(ChatFormatting.WHITE));
        String idioma = Minecraft.getInstance().getLanguageManager().getSelected();
        for (String desejo : Interpretador.converter(texto)) {
            PacketDistributor.sendToServer(new DesejoPayload(desejo, idioma));
        }
        caixa.setValue("");
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        int centro = this.width / 2;

        // Símbolo do infinito (animado) no topo
        g.pose().pushPose();
        float escala = 3.0F;
        g.pose().translate(centro - 8 * escala, 6, 0);
        g.pose().scale(escala, escala, 1.0F);
        g.renderItem(new ItemStack(ModItems.INFINITO.get()), 0, 0);
        g.pose().popPose();

        g.drawCenteredString(this.font, this.title, centro, 58, COR_TITULO);
        g.drawString(this.font, "v" + Onipotencia.VERSAO, this.width - this.font.width("v" + Onipotencia.VERSAO) - 6, 6, 0x606070);
        g.drawCenteredString(this.font, Component.translatable("tela.onipotencia.dica"), centro, 70, COR_DICA);

        // Conversa
        int largura = larguraCaixa();
        int x = (this.width - largura) / 2;
        int topo = 86;
        int base = this.height - 44;
        g.fill(x - 4, topo - 3, x + largura + 4, base + 3, 0x88000000);

        List<FormattedCharSequence> linhas = new ArrayList<>();
        for (Component c : LOG) linhas.addAll(this.font.split(c, largura));
        int visiveis = Math.max(1, (base - topo) / ALTURA_LINHA);
        int maxRolagem = Math.max(0, linhas.size() - visiveis);
        if (rolagem > maxRolagem) rolagem = maxRolagem;
        int fim = linhas.size() - rolagem;
        int inicio = Math.max(0, fim - visiveis);
        int y = base - (fim - inicio) * ALTURA_LINHA;
        for (int i = inicio; i < fim; i++) {
            g.drawString(this.font, linhas.get(i), x, y, 0xFFFFFF);
            y += ALTURA_LINHA;
        }
        if (rolagem > 0) {
            g.drawString(this.font, Component.literal("▼ " + rolagem), x + largura - 30, base - 9, 0xFFD54F);
        }

        g.drawCenteredString(this.font, Component.translatable("tela.onipotencia.teclas"), centro, this.height - 12, 0x707080);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
