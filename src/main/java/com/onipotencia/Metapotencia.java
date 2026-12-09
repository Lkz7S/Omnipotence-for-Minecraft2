package com.onipotencia;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * Onipotência contra Metapotência: o Metapotent Flashfur do mod Omni-Mobs.
 *
 * Ele não é uma criatura do mundo. Ele mora numa lista própria do Omni-Mobs (protegida: só o Omni-Mobs pode tirar ou pôr),
 * é tocado e desenhado por ganchos que o Omni-Mobs enxerta no jogo, e no mundo deixa só um "corpo" (uma criatura de
 * mentira, para os outros mirarem). Por isso o apagamento e Azathoth acertavam só o corpo, e ele continuava.
 * Enquanto existe, ele também troca o barramento de eventos do Forge por um que engole os tiques: Azathoth e outras
 * coisas do mod ficam paradas.
 *
 * Aqui a Onipotência alcança o Flashfur de verdade, sem usar nada do código do Omni-Mobs (tudo por reflexão, e nada
 * acontece se o Omni-Mobs não estiver instalado):
 * - o apagamento existencial, o Fim e o golpe absoluto que pegam o corpo apagam o Flashfur dono dele;
 * - "apague o Metapotent Flashfur" (pelo nome) e mirar nele também funcionam;
 * - a presença de Azathoth e o despertar dele o devoram. Isso roda num gancho do próprio mod no tique do servidor
 *   (MinecraftServerMixin), que não passa pelo barramento de eventos.
 * Quando a lista fica vazia, o próprio Omni-Mobs devolve o barramento normal no tique seguinte, e o resto volta a andar.
 */
public final class Metapotencia {
    private Metapotencia() {}

    private static final Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    private static final String NIVEL = "flashfur.omnimobs.entities.metapotent_flashfur.MetapotentFlashfurLevel";
    private static final String SER = "flashfur.omnimobs.entities.metapotent_flashfur.MetapotentFlashfur";
    private static final String CORPO = "flashfur.omnimobs.entities.metapotent_flashfur.MetapotentFlashfurEntity";

    private static boolean procurou;
    private static List<Object> lista;
    private static Field fPos, fNivel, fBarra, fCorpoDoSer, fSerDoCorpo;

    @SuppressWarnings("unchecked")
    private static void preparar() {
        if (procurou) return;
        procurou = true;
        try {
            ClassLoader cl = Metapotencia.class.getClassLoader();
            Class<?> nivel = Class.forName(NIVEL, true, cl);
            Field f = nivel.getDeclaredField("metapotentFlashfurList");
            f.setAccessible(true);
            Object l = f.get(null);
            if (!(l instanceof List<?>)) return;
            Class<?> ser = Class.forName(SER, false, cl);
            fPos = campo(ser, "pos", Vec3.class);
            fNivel = campo(ser, "level", Level.class);
            fBarra = campo(ser, "bossEvent", ServerBossEvent.class);
            fCorpoDoSer = campoDeTipoComNome(ser, "metapotentFlashfurProxy");
            Class<?> corpo = Class.forName(CORPO, false, cl);
            fSerDoCorpo = campo(corpo, "metapotentFlashfur", ser);
            lista = (List<Object>) l;
            LOGGER.info("[Onipotência] Omni-Mobs encontrado: a Onipotência alcança o Metapotent Flashfur.");
        } catch (ClassNotFoundException e) {
            lista = null; // o Omni-Mobs não está instalado
        } catch (Throwable t) {
            lista = null;
            LOGGER.warn("[Onipotência] Omni-Mobs encontrado, mas não deu para alcançar o Metapotent Flashfur: {}", t.toString());
        }
    }

    private static Field campo(Class<?> c, String nome, Class<?> tipo) {
        try {
            Field f = c.getDeclaredField(nome);
            f.setAccessible(true);
            return f;
        } catch (Throwable t) {
            for (Field f : c.getDeclaredFields()) {
                if (f.getType() == tipo && !java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                    try {
                        f.setAccessible(true);
                        return f;
                    } catch (Throwable ignored) {
                        return null;
                    }
                }
            }
            return null;
        }
    }

    private static Field campoDeTipoComNome(Class<?> c, String nome) {
        try {
            Field f = c.getDeclaredField(nome);
            f.setAccessible(true);
            return f;
        } catch (Throwable t) {
            return null;
        }
    }

    /** O Omni-Mobs está aí (e dá para alcançar o Flashfur)? */
    public static boolean presente() {
        preparar();
        return lista != null;
    }

    /** Os Metapotent Flashfurs que existem agora (uma cópia da lista). */
    public static List<Object> todos() {
        preparar();
        if (lista == null) return List.of();
        try {
            return new ArrayList<>(lista);
        } catch (Throwable t) {
            return List.of();
        }
    }

    public static Vec3 posicao(Object ser) {
        try {
            Object v = fPos == null ? null : fPos.get(ser);
            return v instanceof Vec3 p ? p : null;
        } catch (Throwable t) {
            return null;
        }
    }

    public static Level nivel(Object ser) {
        try {
            Object v = fNivel == null ? null : fNivel.get(ser);
            return v instanceof Level l ? l : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** O corpo dele no mundo (a criatura de mentira que os outros miram), ou null. */
    private static Entity corpo(Object ser) {
        try {
            Object v = fCorpoDoSer == null ? null : fCorpoDoSer.get(ser);
            return v instanceof Entity e ? e : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** A caixa dele (10 de largura, 12 de altura, como o Omni-Mobs faz). */
    public static AABB caixa(Object ser) {
        Vec3 p = posicao(ser);
        if (p == null) return null;
        return new AABB(p.x - 5.0, p.y, p.z - 5.0, p.x + 5.0, p.y + 12.0, p.z + 5.0);
    }

    /** Se a criatura é o corpo de um Metapotent Flashfur, o Flashfur dono dele; senão null. */
    public static Object doCorpo(Entity e) {
        if (e == null || !e.getClass().getName().equals(CORPO)) return null;
        preparar();
        try {
            return fSerDoCorpo == null ? null : fSerDoCorpo.get(e);
        } catch (Throwable t) {
            return null;
        }
    }

    /** O Flashfur na mira do jogador (o mais perto), ou null. */
    public static Object mirado(ServerPlayer p, double alcance) {
        if (!presente()) return null;
        Vec3 olho = p.getEyePosition();
        Vec3 fim = olho.add(p.getViewVector(1.0F).scale(alcance));
        Object melhor = null;
        double melhorD = Double.MAX_VALUE;
        for (Object ser : todos()) {
            if (nivel(ser) != p.level()) continue;
            AABB c = caixa(ser);
            if (c == null) continue;
            var hit = c.clip(olho, fim);
            double d = c.contains(olho) ? 0 : hit.map(h -> h.distanceTo(olho)).orElse(Double.MAX_VALUE);
            if (d < melhorD) {
                melhorD = d;
                melhor = ser;
            }
        }
        return melhor;
    }

    /** A distância do olho do jogador até o Flashfur mirado (para comparar com outra criatura na mira). */
    public static double distanciaNaMira(ServerPlayer p, Object ser) {
        AABB c = caixa(ser);
        if (c == null) return Double.MAX_VALUE;
        Vec3 olho = p.getEyePosition();
        if (c.contains(olho)) return 0;
        return c.clip(olho, olho.add(p.getViewVector(1.0F).scale(4096))).map(h -> h.distanceTo(olho)).orElse(Double.MAX_VALUE);
    }

    /** O texto fala dele? ("apague o Metapotent Flashfur", "apague o flashfur") */
    public static boolean citado(String texto) {
        String t = " " + texto.toLowerCase(java.util.Locale.ROOT) + " ";
        return t.contains("flashfur") || t.contains("metapot") || t.contains("meta pot");
    }

    /**
     * Apaga o Flashfur da existência: some a barra dele, ele sai da lista do Omni-Mobs (sem passar pelos métodos
     * protegidos dela) e o corpo dele sai do mundo. true = ele não existe mais.
     */
    public static boolean apagar(Object ser) {
        preparar();
        if (lista == null || ser == null) return false;
        try {
            Object b = fBarra == null ? null : fBarra.get(ser);
            if (b instanceof ServerBossEvent barra) {
                barra.removeAllPlayers();
                barra.setVisible(false);
            }
        } catch (Throwable ignored) {
            // nada
        }
        tirarDaLista(ser);
        Entity c = corpo(ser);
        if (c != null) {
            try {
                Fim.sair(c, Entity.RemovalReason.KILLED);
            } catch (Throwable ignored) {
                // o corpo some sozinho no próximo tique dele (ele confere se o dono ainda existe)
            }
        }
        boolean foi = !contem(ser);
        if (foi) LOGGER.info("[Onipotência] O Metapotent Flashfur deixou de existir.");
        else LOGGER.warn("[Onipotência] O Metapotent Flashfur resistiu ao apagamento.");
        return foi;
    }

    /** Apaga todos os Flashfurs deste mundo; quantos foram. */
    public static int apagarTodos(Level nivel) {
        int n = 0;
        for (Object ser : todos()) {
            if (nivel != null && nivel(ser) != nivel) continue;
            if (apagar(ser)) n++;
        }
        return n;
    }

    private static boolean contem(Object ser) {
        try {
            for (Object o : lista) if (o == ser) return true;
        } catch (Throwable ignored) {
            // nada
        }
        return false;
    }

    private static void tirarDaLista(Object ser) {
        tirar(lista, ser);
    }

    /**
     * Tira algo de uma lista protegida do Omni-Mobs sem usar os métodos que ela guarda (remove, clear, removeIf...):
     * retainAll() é do ArrayList e a lista dele não o reescreve. Se um dia reescrever, a lista é refeita direto na memória.
     */
    static void tirar(List<Object> l, Object alvo) {
        if (l == null || alvo == null) return;
        try {
            Set<Object> ficam = Collections.newSetFromMap(new IdentityHashMap<>());
            boolean tem = false;
            for (Object o : l) {
                if (o == alvo) tem = true;
                else ficam.add(o);
            }
            if (!tem) return;
            l.retainAll(ficam);
        } catch (Throwable ignored) {
            // nada
        }
        if (l instanceof ArrayList<?> al && contemEm(l, alvo)) refazerNaMemoria(al, alvo);
    }

    private static boolean contemEm(List<Object> l, Object alvo) {
        try {
            for (Object o : l) if (o == alvo) return true;
        } catch (Throwable ignored) {
            // nada
        }
        return false;
    }

    private static void refazerNaMemoria(ArrayList<?> l, Object alvo) {
        try {
            Field fu = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            fu.setAccessible(true);
            sun.misc.Unsafe u = (sun.misc.Unsafe) fu.get(null);
            long oDados = u.objectFieldOffset(ArrayList.class.getDeclaredField("elementData"));
            long oTam = u.objectFieldOffset(ArrayList.class.getDeclaredField("size"));
            Object[] dados = (Object[]) u.getObject(l, oDados);
            int tam = u.getInt(l, oTam);
            int k = 0;
            for (int i = 0; i < tam; i++) {
                if (dados[i] != alvo) dados[k++] = dados[i];
            }
            for (int i = k; i < tam; i++) dados[i] = null;
            u.putInt(l, oTam, k);
        } catch (Throwable t) {
            LOGGER.warn("[Onipotência] Não deu para tirar da lista do Omni-Mobs: {}", t.toString());
        }
    }

    // =====================================================================
    // Os chefes comuns do Omni-Mobs
    // =====================================================================

    private static final String RENASCER = "flashfur.omnimobs.entities.flashfur.powers.Respawning";
    private static boolean procurouRenascer;
    private static List<Object> renascem;

    /**
     * O Flashfur comum (e quem mais o Omni-Mobs puser nessa lista) se põe de volta no mundo sozinho quando some.
     * Quem a Onipotência apaga sai dessa lista antes de sair do mundo.
     */
    @SuppressWarnings("unchecked")
    public static void naoRenascer(Entity e) {
        if (e == null || !presente()) return;
        try {
            if (!procurouRenascer) {
                procurouRenascer = true;
                Class<?> c = Class.forName(RENASCER, true, Metapotencia.class.getClassLoader());
                for (Field f : c.getDeclaredFields()) {
                    if (!java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !List.class.isAssignableFrom(f.getType())) continue;
                    f.setAccessible(true);
                    renascem = (List<Object>) f.get(null);
                    break;
                }
            }
            tirar(renascem, e);
        } catch (Throwable ignored) {
            // nada
        }
    }

    // =====================================================================
    // Azathoth: a presença e o despertar (fora do barramento de eventos)
    // =====================================================================

    /** Chamado no começo de cada tique do servidor, pelo MinecraftServerMixin. */
    public static void tick(MinecraftServer server) {
        try {
            if (!presente() || lista.isEmpty()) return;
            if (server.getTickCount() % 2 != 0) return;
            for (Object ser : todos()) {
                if (nivel(ser) instanceof ServerLevel nivel && azathothAlcanca(nivel, ser) && apagar(ser)) {
                    for (ServerPlayer p : nivel.players()) {
                        p.displayClientMessage(Desejos.msg("metapotencia_devorada").withStyle(ChatFormatting.DARK_PURPLE), false);
                    }
                }
            }
        } catch (Throwable t) {
            LOGGER.debug("[Onipotência] Metapotência: {}", t.toString());
        }
    }

    /** O Azathoth deste mundo alcança o Flashfur? (o corpo e os tentáculos; ou a onda do despertar) */
    private static boolean azathothAlcanca(ServerLevel nivel, Object ser) {
        Azathoth.Ser az = Azathoth.unico(nivel);
        Vec3 pos = posicao(ser);
        if (az == null || pos == null) return false;
        long tempo = nivel.getGameTime();
        double r = az.raioAgora(tempo);
        if (r < 1) return false;
        Vec3 centro = pos.add(0, 6, 0);
        double d = centro.distanceTo(new Vec3(az.x, az.y, az.z));
        if (az.despertar >= 0) {
            // acordando: os olhos abrem, depois a onda passa; no fim dela, nada neste mundo continua existindo
            long t = tempo - az.despertar;
            if (t < FormaAzathoth.ABRIR) return false;
            if (t >= FormaAzathoth.ABRIR + FormaAzathoth.ONDA) return true;
            double frente = FormaAzathoth.frente(r, t - FormaAzathoth.ABRIR);
            if (d - 6.0 <= frente) {
                az.apagados++;
                return true;
            }
            return false;
        }
        FormaAzathoth.Corpo c = az.corpo(tempo, r);
        if (d < c.alcance() + 6.0 && c.dentro(centro.x - az.x, centro.y - az.y, centro.z - az.z, 1.1)) return true;
        // a ponta de um tentáculo
        double raioPonta = Math.max(3.0, r * 0.014) * 1.6 + 6.0;
        if (d < r * 2.2) {
            Vec3 base = new Vec3(az.x, az.y, az.z);
            for (int i = 0; i < FormaAzathoth.TENTACULOS; i++) {
                if (c.tentaculo(i, 1.0).add(base).distanceToSqr(centro) < raioPonta * raioPonta) return true;
            }
        }
        return false;
    }
}
