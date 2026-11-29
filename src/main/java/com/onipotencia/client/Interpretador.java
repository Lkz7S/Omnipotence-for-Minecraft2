package com.onipotencia.client;

import com.onipotencia.Desejos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * Roda no cliente: transforma "diamante 64" em "/give @s minecraft:diamond 64"
 * e "invocar zumbi 3" em três "/summon minecraft:zombie ...".
 * Funciona no idioma em que o jogo estiver (português, inglês...).
 */
public final class Interpretador {
    private static final List<String> PREFIXOS_ITEM = List.of(
            "eu quero ", "quero ", "me da ", "me de ", "dar ", "pegar ", "me ve ", "desejo ");
    private static final List<String> PREFIXOS_CRIATURA = List.of(
            "invocar ", "spawnar ", "criar ", "summon ", "chamar ");
    private static final List<String> ARTIGOS = List.of("um ", "uma ", "uns ", "umas ", "o ", "a ", "os ", "as ");

    private Interpretador() {}

    public static List<String> converter(String bruto) {
        String n = Desejos.normalizar(bruto);
        if (bruto.startsWith("/") || Desejos.ehPalavraChave(n)) return List.of(bruto);

        boolean forcarCriatura = false;
        for (String pre : PREFIXOS_CRIATURA) {
            if (n.startsWith(pre)) { n = n.substring(pre.length()); forcarCriatura = true; break; }
        }
        if (!forcarCriatura) {
            for (String pre : PREFIXOS_ITEM) {
                if (n.startsWith(pre)) { n = n.substring(pre.length()); break; }
            }
        }
        for (String art : ARTIGOS) {
            if (n.startsWith(art)) { n = n.substring(art.length()); break; }
        }

        // Quantidade no final: "diamante 64"
        int quantidade = 1;
        int espaco = n.lastIndexOf(' ');
        if (espaco > 0) {
            try {
                quantidade = Math.max(1, Integer.parseInt(n.substring(espaco + 1)));
                n = n.substring(0, espaco).trim();
            } catch (NumberFormatException ignored) {}
        }
        // Quantidade no começo: "64 diamantes" -> tenta também sem o "s" final
        int espaco2 = n.indexOf(' ');
        if (espaco2 > 0) {
            try {
                quantidade = Math.max(1, Integer.parseInt(n.substring(0, espaco2)));
                n = n.substring(espaco2 + 1).trim();
            } catch (NumberFormatException ignored) {}
        }

        if (!forcarCriatura) {
            Item item = acharItem(n);
            if (item == null && n.endsWith("s")) item = acharItem(n.substring(0, n.length() - 1));
            if (item != null) {
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
                return List.of("/give @s " + id + " " + Math.min(quantidade, 6400));
            }
        }

        EntityType<?> tipo = acharCriatura(n);
        if (tipo == null && n.endsWith("s")) tipo = acharCriatura(n.substring(0, n.length() - 1));
        if (tipo != null) {
            ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(tipo);
            List<String> cmds = new ArrayList<>();
            for (int i = 0; i < Math.min(quantidade, 50); i++) {
                cmds.add("/summon " + id + " ^ ^ ^3");
            }
            return cmds;
        }

        // Não reconheceu: manda como está (palavra-chave com prefixo, comando sem barra...)
        return List.of(bruto);
    }

    private static boolean bate(String procurado, String nomeTraduzido, ResourceLocation id) {
        return procurado.equals(Desejos.normalizar(nomeTraduzido))
                || procurado.equals(id.getPath().replace('_', ' '))
                || procurado.equals(id.getPath())
                || procurado.equals(id.toString());
    }

    private static Item acharItem(String nome) {
        if (nome.isEmpty()) return null;
        for (Item item : BuiltInRegistries.ITEM) {
            if (item == Items.AIR) continue;
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
            if (bate(nome, item.getDescription().getString(), id)) return item;
        }
        return null;
    }

    private static EntityType<?> acharCriatura(String nome) {
        if (nome.isEmpty()) return null;
        for (EntityType<?> tipo : BuiltInRegistries.ENTITY_TYPE) {
            if (!tipo.canSummon()) continue;
            ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(tipo);
            if (bate(nome, tipo.getDescription().getString(), id)) return tipo;
        }
        return null;
    }
}
