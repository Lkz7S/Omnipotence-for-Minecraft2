package com.onipotencia;

import com.onipotencia.entity.ChefeCosmico;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.warden.Warden;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.bus.api.SubscribeEvent;

/** Os aliados cósmicos (os chefes e os servos deles, inclusive os Wardens chamados) não se atacam. */
public final class EventosCosmicos {
    private EventosCosmicos() {}

    @SubscribeEvent
    public static void aoMudarAlvo(LivingChangeTargetEvent event) {
        LivingEntity novo = event.getNewAboutToBeSetTarget();
        if (novo != null && ChefeCosmico.aliado(event.getEntity()) && ChefeCosmico.aliado(novo)) event.setCanceled(true);
    }

    /** Os Wardens chamados pelo Warden Cósmico esquecem a raiva dos aliados (eles se irritam com tudo que vibra). */
    @SubscribeEvent
    public static void aoTique(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Warden w) || w.level().isClientSide() || w.tickCount % 10 != 0) return;
        if (!ChefeCosmico.aliado(w)) return;
        LivingEntity alvo = w.getTarget();
        if (alvo != null && ChefeCosmico.aliado(alvo)) w.clearAnger(alvo);
        w.getEntityAngryAt().ifPresent(e -> {
            if (ChefeCosmico.aliado(e)) w.clearAnger(e);
        });
    }
}
