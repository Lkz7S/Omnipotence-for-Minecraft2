package com.onipotencia;

import com.mojang.authlib.GameProfile;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Transcender o servidor (lei SERVIDOR da Transcendência): o servidor deixa de mandar em você.
 * - kick: nenhum desconectar forçado passa (/kick, kick de outros mods, kick por "voar", por ficar parado...);
 *   só valem as saídas de verdade: você saindo, a conexão caindo, o servidor desligando, você entrando de novo em
 *   outro lugar, e o apagamento do mundo da própria Onipotência;
 * - ban, ban-ip: não entram na lista; e se já estavam (ou a whitelist não te tem, ou o servidor está cheio), você
 *   entra mesmo assim;
 * - deop e tirar da whitelist: não te tiram;
 * - comandos de outros (outros jogadores, o console, blocos de comando, mods, chefes): os seletores (@a, @p, @e, o seu
 *   nome) não te acham. Os seus próprios comandos continuam valendo para você.
 * Quem transcendeu fica guardado no mundo (com o último IP), para valer mesmo com você fora do servidor.
 */
public final class ServidorTranscendido {
    private ServidorTranscendido() {}

    /** As saídas que são de verdade e sempre passam. */
    private static final Set<String> SAIDAS_REAIS = Set.of(
            "disconnect.endOfStream", "disconnect.timeout", "disconnect.genericReason", "disconnect.quitting",
            "disconnect.disconnected", "disconnect.closed", "disconnect.lost",
            "multiplayer.disconnect.server_shutdown", "multiplayer.disconnect.duplicate_login");

    static final class Dados extends SavedData {
        final Map<UUID, String> quem = new HashMap<>(); // uuid -> último IP

        @Override
        public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registros) {
            CompoundTag l = new CompoundTag();
            for (Map.Entry<UUID, String> e : quem.entrySet()) l.putString(e.getKey().toString(), e.getValue() == null ? "" : e.getValue());
            tag.put("quem", l);
            return tag;
        }

        static Dados carregar(CompoundTag tag) {
            Dados d = new Dados();
            CompoundTag l = tag.getCompound("quem");
            for (String k : l.getAllKeys()) {
                try {
                    d.quem.put(UUID.fromString(k), l.getString(k));
                } catch (IllegalArgumentException ignored) {
                    // nada
                }
            }
            return d;
        }
    }

    private static Dados dados(MinecraftServer server) {
        if (server == null || server.overworld() == null) return null;
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Dados::new, (tag, registros) -> Dados.carregar(tag), null), "onipotencia_servidor");
    }

    private static String ip(ServerPlayer p) {
        try {
            return p.getIpAddress();
        } catch (Throwable t) {
            return "";
        }
    }

    /** Chamado quando as leis de um jogador mudam (e quando ele entra). */
    public static void atualizar(ServerPlayer p, boolean transcendeu) {
        Dados d = dados(p.getServer());
        if (d == null) return;
        if (transcendeu) {
            String ip = ip(p);
            if (!ip.equals(d.quem.get(p.getUUID()))) {
                d.quem.put(p.getUUID(), ip);
                d.setDirty();
            }
        } else if (d.quem.remove(p.getUUID()) != null) {
            d.setDirty();
        }
    }

    @SubscribeEvent
    public static void aoEntrar(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) atualizar(p, Transcendencia.tem(p, Transcendencia.SERVIDOR));
    }

    public static boolean protegido(ServerPlayer p) {
        return p != null && Transcendencia.tem(p, Transcendencia.SERVIDOR);
    }

    public static boolean protegido(UUID id) {
        if (id == null) return false;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return false;
        ServerPlayer online = server.getPlayerList().getPlayer(id);
        if (online != null) return protegido(online);
        Dados d = dados(server);
        return d != null && d.quem.containsKey(id);
    }

    public static boolean protegido(GameProfile perfil) {
        return perfil != null && protegido(perfil.getId());
    }

    /** Esse IP é de alguém que transcendeu o servidor? */
    public static boolean ipProtegido(String ip) {
        if (ip == null || ip.isEmpty()) return false;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return false;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) if (protegido(p) && ip.equals(ip(p))) return true;
        Dados d = dados(server);
        return d != null && d.quem.containsValue(ip);
    }

    private static void avisar(UUID id, String oque) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        ServerPlayer p = server == null || id == null ? null : server.getPlayerList().getPlayer(id);
        if (p != null) avisar(p, oque);
    }

    private static void avisar(ServerPlayer p, String oque) {
        try {
            p.displayClientMessage(Desejos.msg("servidor_barrado", oque).withStyle(ChatFormatting.LIGHT_PURPLE), true);
        } catch (Throwable ignored) {
            // nada
        }
    }

    // ---------------------------------------------------------------------
    // Chamados pelos mixins
    // ---------------------------------------------------------------------

    /** Um desconectar pode passar? false = é um kick, e quem transcendeu o servidor fica. */
    public static boolean podeDesconectar(ServerPlayer p, Component motivo) {
        if (!protegido(p)) return true;
        MinecraftServer server = p.getServer();
        if (server == null || !server.isRunning()) return true; // o servidor está desligando
        if (motivo != null && motivo.getContents() instanceof TranslatableContents t) {
            String k = t.getKey();
            if (SAIDAS_REAIS.contains(k) || k.startsWith("onipotencia.")) return true;
        }
        avisar(p, "kick");
        return false;
    }

    /** Entrar no servidor: quem transcendeu passa por ban, ban-ip, whitelist e servidor cheio. */
    public static boolean entraSempre(GameProfile perfil) {
        return protegido(perfil);
    }

    /** Algo vai entrar numa lista do servidor (ban, ban-ip). true = barrar. */
    public static boolean barrarNaLista(Object lista, Object usuario) {
        if (lista instanceof net.minecraft.server.players.UserBanList && usuario instanceof GameProfile g && protegido(g)) {
            avisar(g.getId(), "ban");
            return true;
        }
        if (lista instanceof net.minecraft.server.players.IpBanList && usuario instanceof String ip && ipProtegido(ip)) {
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (server != null) for (ServerPlayer p : server.getPlayerList().getPlayers()) if (protegido(p) && ip.equals(ip(p))) avisar(p, "ban-ip");
            return true;
        }
        return false;
    }

    /** Algo vai sair de uma lista do servidor (op, whitelist). true = barrar. */
    public static boolean barrarSaida(Object lista, Object usuario) {
        boolean listaQueImporta = lista instanceof net.minecraft.server.players.ServerOpList
                || lista instanceof net.minecraft.server.players.UserWhiteList;
        if (listaQueImporta && usuario instanceof GameProfile g && protegido(g)) {
            avisar(g.getId(), lista instanceof net.minecraft.server.players.ServerOpList ? "deop" : "whitelist");
            return true;
        }
        return false;
    }

    /** O que um seletor (@a, @p, @e, nome) achou, sem quem transcendeu o servidor (a não ser que o comando seja dele). */
    public static <T extends Entity> List<T> filtrar(List<T> achados, CommandSourceStack fonte) {
        if (achados == null || achados.isEmpty()) return achados;
        Entity quemManda = fonte == null ? null : fonte.getEntity();
        boolean tirou = false;
        List<T> l = new ArrayList<>(achados.size());
        for (T e : achados) {
            if (e instanceof ServerPlayer p && p != quemManda && protegido(p)) {
                tirou = true;
                continue;
            }
            l.add(e);
        }
        return tirou ? l : achados;
    }
}
