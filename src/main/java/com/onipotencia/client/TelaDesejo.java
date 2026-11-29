package com.onipotencia.client;

import com.onipotencia.ModItems;
import com.onipotencia.network.DesejoPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * A tela do Infinito: um "chat" separado onde tudo o que você escreve acontece.
 * Enter = desejar, Esc = fechar, setas cima/baixo = histórico.
 */
public class TelaDesejo extends Screen {
    private static final List<String> HISTORICO = new ArrayList<>();
    private static final int COR_TITULO = 0xFFD54F;
    private static final int COR_DICA = 0xB0B0C0;

    private EditBox caixa;
    private int posHistorico = -1;

    public TelaDesejo() {
        super(Component.translatable("tela.onipotencia.titulo"));
    }

    public static void abrir() {
        Minecraft.getInstance().setScreen(new TelaDesejo());
    }

    @Override
    protected void init() {
        int largura = Math.min(320, this.width - 40);
        caixa = new EditBox(this.font, (this.width - largura) / 2, this.height / 2 + 10, largura, 20,
                Component.translatable("tela.onipotencia.titulo"));
        caixa.setMaxLength(500);
        caixa.setHint(Component.translatable("tela.onipotencia.exemplo"));
        addRenderableWidget(caixa);
        setInitialFocus(caixa);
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
        return super.keyPressed(key, scanCode, modifiers);
    }

    private void desejar() {
        String texto = caixa.getValue().trim();
        if (!texto.isEmpty()) {
            HISTORICO.remove(texto);
            HISTORICO.add(texto);
            if (HISTORICO.size() > 50) HISTORICO.remove(0);

            // Nomes de itens/criaturas viram /give e /summon aqui no cliente,
            // porque é o cliente que conhece os nomes em português.
            for (String desejo : Interpretador.converter(texto)) {
                PacketDistributor.sendToServer(new DesejoPayload(desejo));
            }
        }
        this.onClose();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);

        // Símbolo do infinito gigante (animado) no topo
        g.pose().pushPose();
        float escala = 4.0F;
        g.pose().translate(this.width / 2.0F - 8 * escala, this.height / 2.0F - 90, 0);
        g.pose().scale(escala, escala, 1.0F);
        g.renderItem(new ItemStack(ModItems.INFINITO.get()), 0, 0);
        g.pose().popPose();

        g.drawCenteredString(this.font, this.title, this.width / 2, this.height / 2 - 20, COR_TITULO);
        g.drawCenteredString(this.font, Component.translatable("tela.onipotencia.dica"), this.width / 2, this.height / 2 - 6, COR_DICA);
        g.drawCenteredString(this.font, Component.translatable("tela.onipotencia.teclas"), this.width / 2, this.height / 2 + 40, 0x707080);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
