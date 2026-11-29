package com.onipotencia;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Tudo o que o Onipotente mudou na existência e precisa ser lembrado (salvo junto com o mundo):
 * jogadores apagados, espécies apagadas, dimensões destruídas, regras de terreno e dimensões criadas.
 */
public class MundoOnipotente extends SavedData {
    public static final SavedData.Factory<MundoOnipotente> FABRICA =
            new SavedData.Factory<>(MundoOnipotente::new, MundoOnipotente::carregar, null);

    /** Dimensão criada pelo Onipotente: feita de um bloco, com certa altura. */
    public record Criada(String bloco, int altura) {}

    public final Map<UUID, String> jogadoresApagados = new HashMap<>();
    public final Set<String> especiesApagadas = new HashSet<>();
    public final Set<String> dimensoesDestruidas = new HashSet<>();
    public final Set<String> limpezasPendentes = new HashSet<>();
    /** dimensão -> (bloco de origem -> bloco de destino) */
    public final Map<String, Map<String, String>> regras = new HashMap<>();
    /** número da vaga (1 a 5) -> dimensão criada */
    public final Map<Integer, Criada> criadas = new LinkedHashMap<>();
    /** espécie (id) -> comportamento (PACIFICO, HOSTIL, NEUTRO) */
    public final Map<String, String> comportamentos = new HashMap<>();
    /** portais abertos pelo Onipotente */
    public final Map<Integer, Portais.Portal> portais = new LinkedHashMap<>();
    public int proximoPortal = 1;
    /** O planeta (overworld) foi apagado: todo bloco vira ar. */
    public boolean planetaApagado = false;
    /** Ao desligar, apagar os arquivos do overworld para ele nascer de novo. */
    public boolean planetaRestaurar = false;

    private static MundoOnipotente atual;

    public static MundoOnipotente get(MinecraftServer server) {
        if (atual == null) {
            if (server.overworld() == null) return new MundoOnipotente(); // mundo ainda carregando
            atual = server.overworld().getDataStorage().computeIfAbsent(FABRICA, "onipotencia_mundo");
        }
        return atual;
    }

    public static MundoOnipotente getSeCarregado() {
        return atual;
    }

    public static void esquecer() {
        atual = null;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registros) {
        CompoundTag jogadores = new CompoundTag();
        for (Map.Entry<UUID, String> e : jogadoresApagados.entrySet()) jogadores.putString(e.getKey().toString(), e.getValue());
        tag.put("jogadores_apagados", jogadores);
        tag.put("especies_apagadas", lista(especiesApagadas));
        tag.put("dimensoes_destruidas", lista(dimensoesDestruidas));
        tag.put("limpezas_pendentes", lista(limpezasPendentes));
        CompoundTag tagRegras = new CompoundTag();
        for (Map.Entry<String, Map<String, String>> d : regras.entrySet()) {
            CompoundTag r = new CompoundTag();
            for (Map.Entry<String, String> e : d.getValue().entrySet()) r.putString(e.getKey(), e.getValue());
            tagRegras.put(d.getKey(), r);
        }
        tag.put("regras", tagRegras);
        CompoundTag tagCriadas = new CompoundTag();
        for (Map.Entry<Integer, Criada> e : criadas.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.putString("bloco", e.getValue().bloco());
            c.putInt("altura", e.getValue().altura());
            tagCriadas.put(String.valueOf(e.getKey()), c);
        }
        tag.put("criadas", tagCriadas);
        CompoundTag tagComp = new CompoundTag();
        for (Map.Entry<String, String> e : comportamentos.entrySet()) tagComp.putString(e.getKey(), e.getValue());
        tag.put("comportamentos", tagComp);
        ListTag tagPortais = new ListTag();
        for (Portais.Portal pt : portais.values()) tagPortais.add(pt.salvar());
        tag.put("portais", tagPortais);
        tag.putInt("proximo_portal", proximoPortal);
        tag.putBoolean("planeta_apagado", planetaApagado);
        tag.putBoolean("planeta_restaurar", planetaRestaurar);
        return tag;
    }

    public static MundoOnipotente carregar(CompoundTag tag, HolderLookup.Provider registros) {
        MundoOnipotente m = new MundoOnipotente();
        CompoundTag jogadores = tag.getCompound("jogadores_apagados");
        for (String k : jogadores.getAllKeys()) {
            try { m.jogadoresApagados.put(UUID.fromString(k), jogadores.getString(k)); } catch (IllegalArgumentException ignored) {}
        }
        ler(tag, "especies_apagadas", m.especiesApagadas);
        ler(tag, "dimensoes_destruidas", m.dimensoesDestruidas);
        ler(tag, "limpezas_pendentes", m.limpezasPendentes);
        CompoundTag tagRegras = tag.getCompound("regras");
        for (String d : tagRegras.getAllKeys()) {
            CompoundTag r = tagRegras.getCompound(d);
            Map<String, String> mapa = new HashMap<>();
            for (String k : r.getAllKeys()) mapa.put(k, r.getString(k));
            m.regras.put(d, mapa);
        }
        CompoundTag tagCriadas = tag.getCompound("criadas");
        for (String k : tagCriadas.getAllKeys()) {
            try {
                CompoundTag c = tagCriadas.getCompound(k);
                m.criadas.put(Integer.parseInt(k), new Criada(c.getString("bloco"), c.getInt("altura")));
            } catch (NumberFormatException ignored) {}
        }
        CompoundTag tagComp = tag.getCompound("comportamentos");
        for (String k : tagComp.getAllKeys()) m.comportamentos.put(k, tagComp.getString(k));
        ListTag tagPortais = tag.getList("portais", Tag.TAG_COMPOUND);
        for (int i = 0; i < tagPortais.size(); i++) {
            Portais.Portal pt = Portais.Portal.carregar(tagPortais.getCompound(i));
            if (pt != null) m.portais.put(pt.id(), pt);
        }
        m.proximoPortal = Math.max(1, tag.getInt("proximo_portal"));
        m.planetaApagado = tag.getBoolean("planeta_apagado");
        m.planetaRestaurar = tag.getBoolean("planeta_restaurar");
        for (int id : m.portais.keySet()) m.proximoPortal = Math.max(m.proximoPortal, id + 1);
        return m;
    }

    private static ListTag lista(Set<String> valores) {
        ListTag l = new ListTag();
        for (String v : valores) l.add(StringTag.valueOf(v));
        return l;
    }

    private static void ler(CompoundTag tag, String chave, Set<String> destino) {
        ListTag l = tag.getList(chave, Tag.TAG_STRING);
        for (int i = 0; i < l.size(); i++) destino.add(l.getString(i));
    }
}
