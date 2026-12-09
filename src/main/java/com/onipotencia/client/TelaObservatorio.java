package com.onipotencia.client;

import com.onipotencia.network.ClienteComandoPayload;
import com.onipotencia.network.DesejoPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * O Observatório da 11ª dimensão: o mundo visto de fora, como um arquivo aberto.
 * Pausar/retomar a existência, mudar a hora, o clima e a dificuldade, editar as criaturas uma a uma
 * (apagar, duplicar, trazer, congelar), escrever qualquer desejo, e as versões do mundo (duplicar, escolher qual é real).
 */
public class TelaObservatorio extends Screen {
    private record Linha(int id, String nome, String tipo, int x, int y, int z, boolean congelada) {}

    private static final List<Linha> ENTIDADES = new ArrayList<>();
    private static final List<String> VERSOES = new ArrayList<>();
    /** No cliente: a existência do mundo está pausada (o shader e a tela usam). */
    public static volatile boolean pausado = false;

    private static final int POR_PAGINA = 8;
    private int paginaEntidades = 0, paginaVersoes = 0;
    private EditBox desejo;

    public TelaObservatorio() {
        super(Component.translatable("onipotencia.onze.titulo"));
    }

    /** Pacote vindo do servidor. */
    public static void receber(ClienteComandoPayload c) {
        Minecraft mc = Minecraft.getInstance();
        switch (c.acao()) {
            case "observatorio" -> {
                pausado = c.dados().equals("1");
                if (!(mc.screen instanceof TelaObservatorio)) mc.setScreen(new TelaObservatorio());
            }
            case "xray" -> XRay.ligar(c.dados());
            case "mira" -> MiraCliente.iniciar(c.dados());
            case "forma" -> Metamorfoses.receber(c.dados());
            case "fechar" -> {
                if (mc.screen instanceof TelaObservatorio) mc.setScreen(null);
            }
            case "estado" -> {
                pausado = c.dados().equals("1");
                refazer(mc);
            }
            case "entidades" -> {
                ENTIDADES.clear();
                for (String l : c.dados().split("\n")) {
                    String[] p = l.split("\\|");
                    if (p.length < 7) continue;
                    try {
                        ENTIDADES.add(new Linha(Integer.parseInt(p[0]), p[1], p[2], Integer.parseInt(p[3]), Integer.parseInt(p[4]),
                                Integer.parseInt(p[5]), p[6].equals("1")));
                    } catch (NumberFormatException ignored) {
                        // linha estragada
                    }
                }
                refazer(mc);
            }
            case "versoes" -> {
                VERSOES.clear();
                for (String l : c.dados().split("\n")) if (!l.isBlank()) VERSOES.add(l.trim());
                refazer(mc);
            }
            case "recarregar" -> {
                // hot-swap: recarrega texturas, modelos e sons, e redesenha o mundo
                mc.reloadResourcePacks().thenRun(() -> mc.execute(() -> {
                    if (mc.levelRenderer != null && mc.level != null) mc.levelRenderer.allChanged();
                }));
            }
            default -> {
            }
        }
    }

    public static void esquecer() {
        ENTIDADES.clear();
        VERSOES.clear();
        pausado = false;
    }

    private static void refazer(Minecraft mc) {
        if (mc.screen instanceof TelaObservatorio t) t.rebuildWidgets();
    }

    private static void mandar(String diretiva) {
        Minecraft mc = Minecraft.getInstance();
        PacketDistributor.sendToServer(new DesejoPayload("#onze " + diretiva, mc.getLanguageManager().getSelected()));
    }

    private Button botao(String chave, int x, int y, int w, com.onipotencia.Acao r) {
        return addRenderableWidget(Button.builder(Component.translatable("onipotencia.onze." + chave), b -> r.fazer())
                .bounds(x, y, w, 18).build());
    }

    @Override
    protected void init() {
        int meio = this.width / 2;
        int y = 28;
        // linha 1: a existência
        botao(pausado ? "retomar" : "pausar", meio - 205, y, 100, () -> mandar(pausado ? "retomar" : "pausar"));
        botao("dia", meio - 100, y, 48, () -> mandar("dia"));
        botao("noite", meio - 48, y, 48, () -> mandar("noite"));
        botao("limpo", meio + 4, y, 48, () -> mandar("limpo"));
        botao("chuva", meio + 56, y, 48, () -> mandar("chuva"));
        botao("tempestade", meio + 108, y, 97, () -> mandar("tempestade"));
        y += 22;
        botao("pacifico", meio - 205, y, 100, () -> mandar("pacifico"));
        botao("dificil", meio - 100, y, 100, () -> mandar("dificil"));
        botao("maquete", meio + 4, y, 97, () -> mandar("maquete"));
        botao("sair", meio + 108, y, 97, () -> mandar("sair"));

        // coluna das criaturas
        int ex = meio - 205, ey = 86;
        int ini = paginaEntidades * POR_PAGINA;
        for (int i = ini; i < Math.min(ENTIDADES.size(), ini + POR_PAGINA); i++) {
            Linha l = ENTIDADES.get(i);
            int ly = ey + (i - ini) * 20;
            botao("apagar_curto", ex + 120, ly, 22, () -> mandar("apagar " + l.id()));
            botao("duplicar_curto", ex + 144, ly, 22, () -> mandar("duplicar " + l.id()));
            botao("trazer_curto", ex + 168, ly, 22, () -> mandar("trazer " + l.id()));
            botao(l.congelada() ? "descongelar_curto" : "congelar_curto", ex + 192, ly, 22, () -> mandar("congelar " + l.id()));
        }
        int rodape = ey + POR_PAGINA * 20 + 2;
        botao("anterior", ex, rodape, 40, () -> {
            paginaEntidades = Math.max(0, paginaEntidades - 1);
            rebuildWidgets();
        });
        botao("proxima", ex + 44, rodape, 40, () -> {
            if ((paginaEntidades + 1) * POR_PAGINA < ENTIDADES.size()) paginaEntidades++;
            rebuildWidgets();
        });
        botao("atualizar", ex + 88, rodape, 126, () -> mandar("entidades"));

        // coluna das versões
        int vx = meio + 10, vy = 86;
        int vini = paginaVersoes * POR_PAGINA;
        for (int i = vini; i < Math.min(VERSOES.size(), vini + POR_PAGINA); i++) {
            String nome = VERSOES.get(i);
            int ly = vy + (i - vini) * 20;
            botao("real_agora", vx + 100, ly, 34, () -> mandar("versao_agora " + nome));
            botao("real_abrir", vx + 136, ly, 34, () -> mandar("versao_abrir " + nome));
            botao("apagar_curto", vx + 172, ly, 22, () -> mandar("versao_apagar " + nome));
        }
        botao("anterior", vx, rodape, 40, () -> {
            paginaVersoes = Math.max(0, paginaVersoes - 1);
            rebuildWidgets();
        });
        botao("proxima", vx + 44, rodape, 40, () -> {
            if ((paginaVersoes + 1) * POR_PAGINA < VERSOES.size()) paginaVersoes++;
            rebuildWidgets();
        });
        botao("duplicar_mundo", vx + 88, rodape, 107, () -> mandar("versao_criar"));

        // qualquer desejo, sem sair daqui (transmutar, leis, axiomas...)
        int largura = Math.min(410, this.width - 20);
        desejo = new EditBox(this.font, meio - largura / 2, this.height - 28, largura, 20, Component.translatable("onipotencia.onze.desejo"));
        desejo.setMaxLength(500);
        desejo.setHint(Component.translatable("onipotencia.onze.desejo"));
        addRenderableWidget(desejo);
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && desejo != null && !desejo.getValue().isBlank()) {
            String idioma = Minecraft.getInstance().getLanguageManager().getSelected();
            for (String d : Interpretador.converter(desejo.getValue().trim())) PacketDistributor.sendToServer(new DesejoPayload(d, idioma));
            desejo.setValue("");
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        int meio = this.width / 2;
        g.drawCenteredString(this.font, Component.translatable("onipotencia.onze.titulo").withStyle(ChatFormatting.BOLD),
                meio, 8, 0xEDEDFF);
        g.drawCenteredString(this.font, Component.translatable(pausado ? "onipotencia.onze.estado_pausado" : "onipotencia.onze.estado_correndo"),
                meio, 18, pausado ? 0xB39DDB : 0x9FE3A0);
        int ex = meio - 205, vx = meio + 10, topo = 74;
        g.drawString(this.font, Component.translatable("onipotencia.onze.criaturas", ENTIDADES.size()), ex, topo, 0xFFD54F);
        g.drawString(this.font, Component.translatable("onipotencia.onze.versoes", VERSOES.size()), vx, topo, 0xFFD54F);
        int ini = paginaEntidades * POR_PAGINA;
        for (int i = ini; i < Math.min(ENTIDADES.size(), ini + POR_PAGINA); i++) {
            Linha l = ENTIDADES.get(i);
            int ly = 86 + (i - ini) * 20 + 5;
            String nome = l.nome().length() > 14 ? l.nome().substring(0, 13) + "…" : l.nome();
            g.drawString(this.font, nome, ex, ly - 4, l.congelada() ? 0x90CAF9 : 0xFFFFFF);
            g.drawString(this.font, l.x() + " " + l.y() + " " + l.z(), ex, ly + 5, 0x8888A0);
        }
        if (ENTIDADES.isEmpty()) g.drawString(this.font, Component.translatable("onipotencia.onze.nenhuma"), ex, 90, 0x8888A0);
        int vini = paginaVersoes * POR_PAGINA;
        for (int i = vini; i < Math.min(VERSOES.size(), vini + POR_PAGINA); i++) {
            String n = VERSOES.get(i);
            if (n.length() > 16) n = n.substring(0, 15) + "…";
            g.drawString(this.font, (i + 1) + ") " + n, vx, 86 + (i - vini) * 20 + 5, 0xE1BEE7);
        }
        if (VERSOES.isEmpty()) g.drawString(this.font, Component.translatable("onipotencia.onze.sem_versoes"), vx, 90, 0x8888A0);
        g.drawCenteredString(this.font, Component.translatable("onipotencia.onze.legenda"), meio, this.height - 40, 0x8888A0);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
