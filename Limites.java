package com.onipotencia;

import com.mojang.logging.LogUtils;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import org.slf4j.Logger;

import java.lang.reflect.Field;

/**
 * Tira os limites do Minecraft de alguns atributos (como fazem mods tipo AttributeFix):
 * dano de ataque (2048), armadura (30), resistência da armadura (20) e repulsão (5).
 * Vida e alcance continuam com o limite normal porque o jogo travaria desenhando corações / mirando,
 * mas o mod contorna isso de outro jeito (vida extra e ataque à distância).
 */
public final class Limites {
    private static final Logger LOGGER = LogUtils.getLogger();

    private Limites() {}

    public static void elevar() {
        elevar(Attributes.ATTACK_DAMAGE);
        elevar(Attributes.ARMOR);
        elevar(Attributes.ARMOR_TOUGHNESS);
        elevar(Attributes.ATTACK_KNOCKBACK);
    }

    private static void elevar(Holder<Attribute> atributo) {
        try {
            if (!(atributo.value() instanceof RangedAttribute r)) return;
            Field campo = RangedAttribute.class.getDeclaredField("maxValue");
            campo.setAccessible(true);
            campo.setDouble(r, Double.MAX_VALUE);
        } catch (Throwable e) {
            LOGGER.warn("[Onipotência] Não consegui tirar o limite do atributo {}: {}", atributo, e.toString());
        }
    }
}
