package com.onipotencia;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Regeneração com qualquer número, para sempre: "regeneração 1000" = 1000 corações por segundo.
 * O jogo só deixa o efeito ir até o nível 256 (e acima do 6 ele já não cura mais rápido); aqui não tem limite.
 * O que passar da vida cheia vai para a vida extra (se você tiver).
 */
public final class Regeneracao {
    private Regeneracao() {}

    public static double valor(ServerPlayer p) {
        return p.getData(ModAttachments.REGENERACAO);
    }

    public static void definir(ServerPlayer p, double coracoesPorSegundo, String literal) {
        double v = Double.isNaN(coracoesPorSegundo) ? Double.POSITIVE_INFINITY : Math.max(0.0, coracoesPorSegundo);
        if (v <= 0) {
            desligar(p);
            Desejos.ok(p, "regeneracao_off");
            return;
        }
        p.setData(ModAttachments.REGENERACAO, v);
        p.setData(ModAttachments.REGENERACAO_TEXTO, literal != null && !Double.isInfinite(v) ? literal : "");
        // o ícone e as partículas do efeito do jogo (o nível dele vai só até 256)
        int amp = (int) Math.max(0, Math.min(v, 256) - 1);
        p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, MobEffectInstance.INFINITE_DURATION, amp, true, false, true));
        Desejos.ok(p, "regeneracao_on", mostrar(p), mostrar(p));
    }

    public static void desligar(ServerPlayer p) {
        p.setData(ModAttachments.REGENERACAO, 0.0);
        p.setData(ModAttachments.REGENERACAO_TEXTO, "");
        p.removeEffect(MobEffects.REGENERATION);
    }

    public static net.minecraft.network.chat.MutableComponent mostrar(ServerPlayer p) {
        String t = p.getData(ModAttachments.REGENERACAO_TEXTO);
        return Numeros.mostrar(valor(p), Numeros.FINITO, t.isEmpty() ? null : t);
    }

    @SubscribeEvent
    public static void aoTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.isDeadOrDying()) return;
        double v = valor(p);
        if (v <= 0) return;
        EstadoOnipotente e = ModAttachments.get(p);
        if (Double.isInfinite(v)) {
            if (p.getHealth() < p.getMaxHealth()) p.setHealth(p.getMaxHealth());
            if (e.vidaExtra() < e.vidaExtraMax()) ModAttachments.set(p, e.comVidaExtra(e.vidaExtraMax()));
            return;
        }
        double porTick = v * 2.0 / 20.0; // corações por segundo -> vida por tick
        double falta = p.getMaxHealth() - p.getHealth();
        if (falta > 0) p.heal((float) Math.min(porTick, Float.MAX_VALUE));
        double sobra = porTick - Math.max(0, falta);
        if (sobra > 0 && e.vidaExtra() < e.vidaExtraMax()) {
            ModAttachments.set(p, e.comVidaExtra(Math.min(e.vidaExtraMax(), e.vidaExtra() + sobra)));
        }
    }
}
