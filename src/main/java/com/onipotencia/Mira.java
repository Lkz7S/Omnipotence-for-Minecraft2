package com.onipotencia;

import com.onipotencia.network.ClienteComandoPayload;
import com.onipotencia.network.MiraPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Locale;

/**
 * A mira do meteoro e do buraco negro: o desejo abre a mira no cliente (client/MiraCliente: o alvo no chão, o tamanho e o
 * raio de destruição, a roda do mouse para mudar), e o clique volta aqui com o ponto escolhido.
 */
public final class Mira {
    private Mira() {}

    public static final int METEORO = 0, CHUVA = 1, BURACO = 2;

    /** Abre a mira no cliente com os números do desejo. */
    static void abrir(ServerPlayer p, int tipo, double tamanho, double destruicao, double area, int quantidade) {
        String dados = String.format(Locale.ROOT, "%d;%.3f;%.3f;%.3f;%d", tipo, tamanho, destruicao, area, quantidade);
        PacketDistributor.sendToPlayer(p, new ClienteComandoPayload("mira", dados));
        Desejos.ok(p, tipo == BURACO ? "mira_buraco" : "mira_meteoro");
    }

    /** O clique: lança no ponto mirado (só o Onipotente, e não longe demais de onde ele está). */
    public static void disparar(ServerPlayer p, MiraPayload m) {
        if (!Hiperespaco.onipotente(p)) return;
        Vec3 alvo = new Vec3(m.x(), m.y(), m.z());
        if (!Double.isFinite(alvo.x) || !Double.isFinite(alvo.y) || !Double.isFinite(alvo.z)) return;
        if (alvo.distanceTo(p.getEyePosition()) > 2100) return;
        switch (m.tipo()) {
            case METEORO -> Meteoros.lancarMirado(p, alvo, m.tamanho() / 2.0, m.destruicao(), m.area(), 1);
            case CHUVA -> Meteoros.lancarMirado(p, alvo, m.tamanho() / 2.0, m.destruicao(), m.area(), Math.max(1, m.quantidade()));
            case BURACO -> BuracosNegros.criarEm(p, alvo, m.tamanho(), m.destruicao());
            default -> {
            }
        }
    }
}
