package com.onipotencia.client;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.Map;

/** Chamado pelos pacotes que o servidor manda. Só existe/roda no cliente. */
public final class ClientHooks {
    /** Alcance de ataque do Onipotente (0 = normal). */
    public static double alcance = 0;
    /** Atravessar paredes ligado. */
    public static boolean atravessar = false;
    /** Raio da cratera de cada clique (0 = desligado). */
    public static double destruicao = 0;

    private static final Map<Integer, Float> HITBOX = new HashMap<>();

    private ClientHooks() {}

    public static void abrirTela() {
        TelaDesejo.abrir();
    }

    public static void receber(Component mensagem) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof TelaDesejo tela) {
            tela.adicionar(mensagem);
        } else {
            TelaDesejo.registrar(mensagem);
            if (mc.player != null) mc.player.displayClientMessage(mensagem, false);
        }
    }

    /** Telecinese ligada: o botão de atacar pega / arremessa. */
    public static boolean telecinese = false;

    /** O servidor contou o que uma criatura transcendeu. */
    public static void transcendencia(int entidade, int leis) {
        Transcendentes.receber(entidade, leis);
    }

    /** Velocidade imensurável: cada toque no WASD é um salto instantâneo. */
    public static boolean imensuravel = false;

    public static void sincronizar(double valorAlcance, boolean valorAtravessar, double valorDestruicao, boolean valorTelecinese,
                                   boolean valorImensuravel) {
        telecinese = valorTelecinese;
        imensuravel = valorImensuravel;
        alcance = valorAlcance;
        atravessar = valorAtravessar;
        com.onipotencia.Atravessar.cliente = valorAtravessar;
        destruicao = valorDestruicao;
    }

    /** Confere se a hitbox do próprio jogador no cliente é a mesma do servidor; se não, recalcula. */
    public static void conferirHitboxPropria() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        com.onipotencia.OnipotenciaEvents.conferirHitbox(mc.player, hitbox(mc.player.getId()));
    }

    public static float hitbox(int entidade) {
        return HITBOX.getOrDefault(entidade, 1.0F);
    }

    private static final Map<Integer, Float> ALTURA = new HashMap<>();

    public static float altura(int entidade) {
        return ALTURA.getOrDefault(entidade, 1.0F);
    }

    public static void definirHitbox(int entidade, float multiplicador, float altura) {
        if (Math.abs(altura - 1.0F) < 0.001F) ALTURA.remove(entidade);
        else ALTURA.put(entidade, altura);
        definirHitbox(entidade, multiplicador);
    }

    public static void definirHitbox(int entidade, float multiplicador) {
        if (Math.abs(multiplicador - 1.0F) < 0.001F) HITBOX.remove(entidade);
        else HITBOX.put(entidade, multiplicador);
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            Entity e = mc.level.getEntity(entidade);
            if (e != null) e.refreshDimensions();
        }
    }
}
