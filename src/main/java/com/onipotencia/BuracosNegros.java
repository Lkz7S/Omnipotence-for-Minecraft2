package com.onipotencia;

import com.onipotencia.entity.BuracoNegro;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;

/**
 * "crie um buraco negro" · "buraco negro 10" (raio do horizonte de eventos) · "buraco negro alcance 300" (até onde puxa)
 * · "aumentar o buraco negro" / "buraco negro 30" com um já criado · "apagar o buraco negro".
 */
public final class BuracosNegros {
    private BuracosNegros() {}

    public static final double RAIO_PADRAO = 6;

    public static void comando(ServerPlayer p, Desejos.Pedido d) {
        ServerLevel nivel = p.serverLevel();
        List<? extends BuracoNegro> existentes = nivel.getEntities(ModEntities.BURACO_NEGRO.get(),
                b -> b.distanceToSqr(p) < 1024 * 1024);

        if (!d.ligar() || d.tem(" apag", " destru", " remov", " sumir", " some ", " suma ", " fech", " desfaz", " acab",
                " parar", " pare ", " delete", " remove", " destroy", " close", " stop", " borra", " elimin", " quita")) {
            for (BuracoNegro b : existentes) b.discard();
            if (existentes.isEmpty()) Desejos.erro(p, "buraco_nenhum");
            else Desejos.ok(p, "buraco_sumiu", existentes.size());
            return;
        }

        Double raio = Numeros.depois(d.texto(), "raio", "tamanho", "size", "radius", "horizonte", "horizon", "tamano", "radio");
        Double alcance = Numeros.depois(d.texto(), "alcance", "area", "reach", "influencia", "gravidade", "gravity", "puxa",
                "pull", "atrai");
        for (Double v : d.valores()) {
            if (v.equals(raio) || v.equals(alcance)) continue;
            if (raio == null) raio = v;
            else if (alcance == null) alcance = v;
        }

        boolean mudar = d.tem(" aument", " diminu", " cresc", " encolh", " maior", " menor", " grow", " shrink", " bigger",
                " smaller", " expand", " agrand", " reduc");
        if (mudar && !existentes.isEmpty()) {
            BuracoNegro b = existentes.stream().min(Comparator.comparingDouble(x -> x.distanceToSqr(p))).get();
            double r = raio != null ? raio : (d.tem(" diminu", " encolh", " menor", " shrink", " smaller", " reduc")
                    ? b.raio() / 2.0 : b.raio() * 2.0);
            double a = alcance != null ? alcance : b.alcance() * (r / b.raio());
            b.definir(r, a);
            Desejos.ok(p, "buraco_mudou", Desejos.formatar(b.raio()), Desejos.formatar(b.alcance()));
            return;
        }

        double r = raio != null ? raio : (d.tem(" gigante", " giant", " enorme", " huge", " supermassivo", " supermassive") ? 20
                : (d.tem(" pequen", " small", " mini", " tiny") ? 2 : RAIO_PADRAO));
        if (r > BuracoNegro.RAIO_MAXIMO) {
            Desejos.responder(p, Desejos.msg("buraco_limite", (int) BuracoNegro.RAIO_MAXIMO).withStyle(ChatFormatting.GRAY));
        }
        double a = alcance != null ? alcance : Math.min(r, BuracoNegro.RAIO_MAXIMO) * 8.0;

        BuracoNegro b = ModEntities.BURACO_NEGRO.get().create(nivel);
        if (b == null) return;
        b.definir(r, a);
        b.setDono(p.getUUID());
        Vec3 pos = posicao(p, b.raio());
        b.moveTo(pos.x, pos.y, pos.z, 0, 0);
        nivel.addFreshEntity(b);
        nivel.playSound(null, pos.x, pos.y, pos.z, SoundEvents.END_PORTAL_SPAWN, SoundSource.AMBIENT, 6.0F, 0.4F);
        Desejos.ok(p, "buraco_criado", Desejos.formatar(b.raio()), Desejos.formatar(b.alcance()));
    }

    /** Na frente de quem pediu, longe o bastante para não nascer em cima dele. */
    private static Vec3 posicao(ServerPlayer p, double raio) {
        double longe = Math.max(16, raio * 3 + 8);
        HitResult hit = p.pick(longe, 0.0F, false);
        Vec3 olho = p.getEyePosition();
        Vec3 dir = p.getViewVector(1.0F);
        Vec3 ponto = hit.getType() == HitResult.Type.MISS ? olho.add(dir.scale(longe)) : hit.getLocation();
        // fica acima do chão o suficiente para o disco aparecer
        return ponto.add(0, Math.max(2, raio * 1.2), 0);
    }
}
