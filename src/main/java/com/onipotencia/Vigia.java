package com.onipotencia;

import com.mojang.logging.LogUtils;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * O vigia dos eventos da Onipotência no barramento do Forge.
 *
 * Alguns mods (o pig2mod, o Pig2) tiram do NeoForge.EVENT_BUS os eventos de todos os outros mods quando acham que
 * estão "sob ataque". Sem os eventos, a Onipotência para quase inteira: a tecla I, o dano das armas pedidas, os poderes.
 * Todo ouvinte da Onipotência passa por aqui; o vigia confere várias vezes por segundo se eles continuam no barramento e
 * devolve quem foi tirado.
 *
 * Quem chama conferir() são ganchos que não passam pelo barramento e que esses mods não arrancam: o laço do servidor
 * (MinecraftServerMixin, @ModifyConstant) e o relógio do cliente (TimerMixin, @Redirect).
 */
public final class Vigia {
    private Vigia() {}

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final List<Object> OUVINTES = new CopyOnWriteArrayList<>();
    private static final Object TRAVA = new Object();
    private static volatile long proxima = 0L;
    private static Field campoOuvintes;
    private static boolean campoLido;

    /** Quantas vezes outro mod tirou os eventos e eles foram devolvidos (o cliente avisa na primeira). */
    public static volatile int devolucoes = 0;

    /** Registra no barramento do Forge e passa a vigiar. */
    public static void registrar(Object ouvinte) {
        // com a trava: o vigia (em outra thread) não pode registrar o mesmo ouvinte ao mesmo tempo (ficaria duplicado)
        synchronized (TRAVA) {
            NeoForge.EVENT_BUS.register(ouvinte);
            OUVINTES.add(ouvinte);
        }
    }

    /** Barato: no máximo 10 vezes por segundo, e cada conferência é só olhar um mapa. */
    public static void conferir() {
        long agora = System.nanoTime();
        if (agora - proxima < 0L) return;
        proxima = agora + 100_000_000L;
        if (OUVINTES.isEmpty()) return;
        synchronized (TRAVA) {
            Map<?, ?> mapa = mapa();
            int voltaram = 0;
            for (Object o : OUVINTES) {
                if (mapa != null && mapa.containsKey(o)) continue;
                try {
                    // register() não faz nada se ele ainda estiver lá (sem o mapa, é só garantir)
                    NeoForge.EVENT_BUS.register(o);
                    if (mapa != null) voltaram++;
                } catch (Throwable ignored) {
                    // nada
                }
            }
            if (voltaram > 0) {
                devolucoes++;
                if (devolucoes <= 3 || devolucoes % 100 == 0) {
                    LOGGER.warn("[Onipotência] Outro mod{} tirou {} ouvintes da Onipotência do barramento de eventos do Forge; eles foram devolvidos.",
                            pig2() ? " (pig2mod)" : "", voltaram);
                }
            }
        }
    }

    /** O mapa de quem está registrado no barramento (EventBus.listeners), ou null se não der para ler. */
    private static Map<?, ?> mapa() {
        try {
            if (!campoLido) {
                campoLido = true;
                for (Class<?> c = NeoForge.EVENT_BUS.getClass(); c != null && campoOuvintes == null; c = c.getSuperclass()) {
                    try {
                        Field f = c.getDeclaredField("listeners");
                        f.setAccessible(true);
                        campoOuvintes = f;
                    } catch (NoSuchFieldException ignored) {
                        // a classe de cima
                    }
                }
            }
            if (campoOuvintes == null) return null;
            Object v = campoOuvintes.get(NeoForge.EVENT_BUS);
            return v instanceof Map<?, ?> m ? m : null;
        } catch (Throwable t) {
            campoOuvintes = null;
            return null;
        }
    }

    public static boolean pig2() {
        try {
            return net.neoforged.fml.ModList.get() != null && net.neoforged.fml.ModList.get().isLoaded("pig2mod");
        } catch (Throwable t) {
            return false;
        }
    }

    /** Quantos ganchos (mixins) outro mod tinha arrancado na abertura do jogo e o plugin dos mixins devolveu. */
    public static int ganchosDevolvidos() {
        try {
            return Integer.parseInt(System.getProperty("onipotencia.ganchosDevolvidos", "0"));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
