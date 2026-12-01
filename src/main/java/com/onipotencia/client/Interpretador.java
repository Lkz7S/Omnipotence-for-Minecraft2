package com.onipotencia.client;

import com.onipotencia.Desejos;
import com.onipotencia.Numeros;
import com.onipotencia.Desejos.Idioma;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Roda no cliente (que conhece os nomes traduzidos do jogo) e transforma o texto em pedidos:
 *   "parar de voar e me dá 3 maçãs douradas"   -> ["parar de voar", "#item minecraft:golden_apple 3"]
 *   "give me a diamond sword with infinite damage" -> ["#item minecraft:diamond_sword 1 dano=infinite"]
 *   "invocar 2 lobos domados"                   -> ["#mob minecraft:wolf 2 domado"]
 *   "regeneración 5"                            -> ["#efeito minecraft:regeneration 5"]
 * Palavras-chave (voar, fly, volar...) e comandos vão como texto para o servidor.
 */
public final class Interpretador {

    private Interpretador() {}

    // ---------------------------------------------------------------------
    // Vocabulário (português, inglês e espanhol)
    // ---------------------------------------------------------------------

    private static final Set<String> COMANDOS = conjunto(
            "give", "tp", "teleport", "summon", "kill", "effect", "enchant", "time", "weather", "gamemode",
            "setblock", "fill", "clone", "execute", "say", "tellraw", "title", "gamerule", "difficulty",
            "experience", "particle", "playsound", "locate", "spreadplayers", "attribute", "scoreboard",
            "tag", "team", "worldborder", "spawnpoint", "setworldspawn", "place", "ride", "damage", "fillbiome",
            "function", "schedule", "bossbar", "loot", "recipe", "advancement", "defaultgamemode", "forceload",
            "tick", "msg", "tell", "stopsound", "spectate", "random", "trigger", "kick", "ban", "op", "deop",
            "whitelist", "reload", "data", "item", "clear");

    /** Palavras que só atrapalham na hora de achar um item/criatura. */
    private static final Set<String> EXTRA = conjunto(
            "dar", "da", "de", "pegar", "pega", "ganhar", "ganha", "manda", "mande", "mandar", "gerar", "gera",
            "traz", "trazer", "traga", "ve", "todo", "toda", "todos", "todas", "algum", "alguma", "alguns",
            "all", "every", "especie", "especies", "species", "raca", "race", "tipo", "type", "inteira", "inteiro",
            "whole", "entire", "cada", "existencia", "existence", "sempre", "forever", "siempre", "mundo",
            "infinito", "infinita", "infinitos", "infinitas", "infinitamente", "infinite", "ilimitado", "ilimitada",
            "algumas", "itens", "item", "receber", "quero", "queria", "preciso", "precisando", "dai", "unidade",
            "give", "me", "some", "get", "want", "a", "an", "the", "items", "need", "bring",
            "dame", "unos", "unas", "un", "una", "algunos", "algunas", "objeto", "objetos", "necesito", "trae",
            "ao", "aos", "redor", "perto", "proximo", "proxima", "volta", "around", "near", "nearby", "close", "cerca",
            "alrededor", "daqui", "raio", "radius", "num", "numa", "of", "my", "mi");

    /** Palavras de ligação entre "dano" e o número: "dano de 1000", "damage of 1e100". */
    private static final Set<String> LIGACAO = conjunto("de", "of", "com", "with", "con", "=", "x", "igual", "para", "to");

    private static final Map<String, Integer> NUMEROS = new HashMap<>();
    static {
        String[][] pares = {
                // português
                {"dois", "2"}, {"duas", "2"}, {"tres", "3"}, {"quatro", "4"}, {"cinco", "5"}, {"seis", "6"},
                {"sete", "7"}, {"oito", "8"}, {"nove", "9"}, {"dez", "10"}, {"onze", "11"}, {"doze", "12"},
                {"quinze", "15"}, {"vinte", "20"}, {"trinta", "30"}, {"quarenta", "40"}, {"cinquenta", "50"},
                {"cem", "100"}, {"cento", "100"}, {"duzentos", "200"}, {"quinhentos", "500"}, {"mil", "1000"},
                {"pack", "64"}, {"stack", "64"}, {"pilha", "64"}, {"pacote", "64"}, {"monte", "64"},
                {"muito", "64"}, {"muitos", "64"}, {"muitas", "64"}, {"varios", "16"}, {"varias", "16"},
                // inglês
                {"two", "2"}, {"three", "3"}, {"four", "4"}, {"five", "5"}, {"six", "6"}, {"seven", "7"},
                {"eight", "8"}, {"nine", "9"}, {"ten", "10"}, {"twelve", "12"}, {"twenty", "20"}, {"fifty", "50"},
                {"hundred", "100"}, {"thousand", "1000"}, {"lots", "64"}, {"many", "64"}, {"several", "16"},
                // espanhol ("dos" só no espanhol, em português é "de + os")
                {"cuatro", "4"}, {"siete", "7"}, {"ocho", "8"}, {"nueve", "9"}, {"diez", "10"}, {"veinte", "20"},
                {"cincuenta", "50"}, {"cien", "100"}, {"muchos", "64"}, {"muchas", "64"}, {"monton", "64"}};
        for (String[] p : pares) NUMEROS.put(p[0], Integer.parseInt(p[1]));
    }

    private static final String[] PREF_INVOCAR = {"invocar ", "invoca ", "invoque ", "spawnar ", "spawna ", "summon ",
            "chamar ", "chama ", "criar ", "cria ", "crie ", "nascer ", "aparecer ", "spawn ", "invoke ", "call ",
            "create ", "generar ", "genera ", "crear ", "crea ", "llamar ", "llama "};
    private static final String[] PREF_MATAR = {"matar ", "mata ", "mate ", "kill ", "exterminar ", "extermina ",
            "eliminar ", "elimina ", "destruir ", "destroi ", "acabar com ", "slay ", "murder ", "exterminate ",
            "destruye ", "acabar con "};
    private static final String[] PREF_CHUVA = {"chuva de ", "chover ", "chove ", "chuva ", "fazer chover ", "faz chover ",
            "make it rain ", "rain of ", "raining ", "rain ", "lluvia de ", "que llueva ", "llover ", "llueva ", "lluvia "};
    private static final String[] PREF_COLOCAR = {"colocar ", "coloca ", "coloque ", "botar ", "bota ", "bote ",
            "construir ", "posicionar ", "place ", "put ", "build ", "poner ", "pon ", "construye "};
    private static final String[] PREF_TIRAR = {"tirar ", "tira ", "tire ", "remover ", "remove ", "remova ",
            "sem ", "cancelar ", "curar ", "no ", "without ", "cure ", "quitar ", "quita ", "quitame ", "sin ", "cura "};
    private static final String[] PREF_ENCANTAR = {"encantar com ", "encantar ", "encanta com ", "encanta ",
            "enchant with ", "enchant ", "encantamento de ", "encantamento ", "enchantment ", "encantar con ",
            "encanta con ", "hechizar con ", "hechizar "};
    private static final String[] PREF_APAGAR = {"apagar ", "apaga ", "apague ", "deletar ", "deleta ", "delete ", "erase ",
            "obliterate ", "obliterar ", "borrar ", "borra ", "erradicar ", "erradique ", "extinguir ", "extinguish ",
            "extingue ", "extinga ", "oblitere ", "deleta ", "delete ", "remove from existence ", "borre ", "suprime ",
            "elimine da existencia ", "remova da existencia ", "tire da existencia ", "tira da existencia "};
    private static final String[] PREF_RESTAURAR = {"restaurar ", "restaure ", "restaura ", "desapagar ", "reviver ",
            "ressuscitar ", "restore ", "revive ", "resurrect ", "unerase ", "bring back ", "revivir ", "resucitar ",
            "devolva ", "devolver ", "devolve ", "traga de volta ", "reviva ", "ressuscite ", "desapague ", "recupere ",
            "recuperar ", "devuelve ", "devolver ", "revive ", "resucita ", "recupera ",
            "traer de vuelta ", "trazer de volta "};
    private static final String[] PREF_CRIAR_DIM = {"criar dimensao de ", "criar uma dimensao de ", "criar dimensao feita de ",
            "criar uma dimensao feita de ", "criar um mundo de ", "criar mundo de ", "nova dimensao de ", "uma dimensao de ",
            "crie uma dimensao de ", "crie dimensao de ", "crie uma dimensao feita de ", "crie um mundo de ",
            "cria uma dimensao de ", "cria dimensao de ", "faca uma dimensao de ", "fazer uma dimensao de ",
            "make a dimension of ", "make a world of ", "crea una dimension de ", "crea dimension de ", "crea un mundo de ",
            "haz una dimension de ",
            "create a dimension of ", "create dimension of ", "create a dimension made of ", "create a world of ",
            "create a world made of ", "crear una dimension de ", "crear dimension de ", "crear un mundo de ",
            "crear una dimension hecha de "};
    private static final String[] PREF_TROCAR = {"trocar ", "troque ", "troca ", "substituir ", "substitua ", "substitui ",
            "replace ", "swap ", "cambiar ", "cambia ", "reemplazar ", "reemplaza ", "sustituir ", "sustituye "};
    private static final String[] PREF_TRANSFORMAR = {"transformar ", "transforme ", "transforma ", "turn ", "convert ",
            "convertir ", "convierte ", "mudar ", "muda ", "mude ", "make ", "fazer ", "faca ", "hacer ", "haz "};
    /** Virar uma criatura (metamorfose): "me transforme em um lobo", "turn me into a creeper", "conviérteme en un zombi". */
    private static final String[] PREF_METAMORFOSE = {"me transforme em ", "me transforma em ", "me transformar em ",
            "me transforme num ", "me transforme numa ", "me transforma num ", "me transforma numa ", "me transformar num ",
            "me transformar numa ", "transforme-me em ", "transforma-me em ", "transforme me em ", "transforma me em ",
            "se transformar em ", "se transformar num ", "se transformar numa ", "quero me transformar em ", "quero virar ",
            "quero ser um ", "quero ser uma ", "metamorfose em ", "metamorfose de ", "metamorfosear em ", "me metamorfoseie em ",
            "metamorfoseie em ", "metamorfoseia em ", "me metamorfosear em ", "me vire ", "me vira ", "me virar ", "virar ", "vire ",
            "turn me into ", "transform me into ", "change me into ", "morph me into ", "morph into ", "shapeshift into ",
            "transform into ", "make me a ", "make me an ", "i want to be a ", "i want to be an ", "become a ", "become an ",
            "convierteme en ", "transformame en ", "convertirme en ", "transformarme en ", "metamorfosis en ", "quiero ser un ",
            "quiero ser una ", "quiero convertirme en ", "volverme "};
    private static final String[][] TODOS_PREFIXOS = {PREF_INVOCAR, PREF_MATAR, PREF_CHUVA, PREF_COLOCAR, PREF_TIRAR,
            PREF_ENCANTAR, PREF_APAGAR, PREF_RESTAURAR, PREF_CRIAR_DIM, PREF_TROCAR, PREF_TRANSFORMAR, PREF_METAMORFOSE};

    /** Palavras que indicam "esse aqui", e não a espécie inteira. */
    private static final Set<String> DEMONSTRATIVOS = conjunto("esse", "essa", "este", "esta", "aquele", "aquela",
            "desse", "dessa", "deste", "desta", "this", "that", "ese", "esa", "aquel", "aquella");
    /** Palavras que indicam "só os que estão por perto". */
    private static final Set<String> PERTO = conjunto("redor", "perto", "proximo", "proximos", "proxima", "proximas",
            "volta", "around", "near", "nearby", "close", "cerca", "alrededor", "aqui", "here", "daqui", "raio", "radius");
    /** Palavras que indicam a espécie inteira. */
    private static final Set<String> ESPECIE = conjunto("todos", "todas", "all", "every", "especie", "species", "raca",
            "race", "tipo", "type", "extinguir", "extinguish", "extincao", "extinction", "extincion", "nunca", "never");
    /** Palavras de dimensão (saem do nome do bloco nas regras de terreno). */
    private static final Set<String> PALAVRAS_DIM = conjunto("nether", "end", "overworld", "vazio", "void", "vacio",
            "celestial", "ceu", "cielo", "sky", "inferno", "hell", "infierno", "dimensao", "dimension", "mundo", "world",
            "aqui", "here", "aca", "fim", "w", "no", "na", "nos", "nas", "in", "en", "el", "the", "do", "da", "nesta",
            "nessa", "neste", "nesse", "esta", "essa", "this", "todo", "toda", "inteiro", "inteira", "whole", "entire",
            "normal", "principal", "main", "reino", "realm", "criada", "created", "creada", "camada", "layer", "capa");
    private static final Set<String> PALAVRAS_TERRENO = conjunto("base", "chao", "terreno", "pedra base", "ground",
            "terrain", "suelo", "terreno base", "solo");

    static {
        // prefixos mais longos primeiro ("encantar con " antes de "encantar ")
        for (String[] lista : TODOS_PREFIXOS) {
            Arrays.sort(lista, (a, b) -> Integer.compare(b.length(), a.length()));
        }
    }

    private static Set<String> conjunto(String... s) {
        return new HashSet<>(Arrays.asList(s));
    }

    private static Idioma idioma() {
        return Idioma.de(Minecraft.getInstance().getLanguageManager().getSelected());
    }

    // ---------------------------------------------------------------------
    // Entrada
    // ---------------------------------------------------------------------

    public static List<String> converter(String bruto) {
        String texto = bruto.trim();
        if (texto.isEmpty()) return List.of();
        String primeira = texto.split("\\s+")[0].toLowerCase(Locale.ROOT);
        boolean pareceComando = COMANDOS.contains(primeira) && texto.matches(".*[@~^:{\\[=].*");
        if (texto.startsWith("/") || texto.startsWith("#") || pareceComando) return List.of(texto);
        Idioma id = idioma();

        // 1) Tenta entender a frase inteira ("kill zombies", "give me a sword" também passam por aqui)
        Resultado inteiro = resolver(texto, id);
        if (inteiro.nivel >= 40) return inteiro.envios;
        if (COMANDOS.contains(primeira)) return List.of(texto); // comando escrito sem a barra

        // 2) Vários pedidos numa frase só: "voar, invencível e uma espada" / "fly and give me a sword"
        List<String> partes = dividir(texto);
        if (partes.size() <= 1) return inteiro.envios;
        List<String> envios = new ArrayList<>();
        for (String parte : partes) envios.addAll(resolver(parte, id).envios);
        return envios;
    }

    private static List<String> dividir(String texto) {
        String base = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        String[] p = base.split("\\s*[,;]\\s*|\\s+(?:e depois|depois|e tambem|tambem|and then|then|and|also|"
                + "y luego|luego|despues|y tambien|tambien|e|y)\\s+");
        List<String> out = new ArrayList<>();
        for (String s : p) if (!s.isBlank()) out.add(s.trim());
        return out;
    }

    private record Resultado(int nivel, List<String> envios) {}

    private static Resultado bruto(int nivel, String texto) {
        return new Resultado(nivel, List.of(texto));
    }

    private static Resultado resolver(String clausula, Idioma id) {
        // "virar um lobo", "become a wolf": virar a criatura (antes da transmutação, que pegaria o "virar")
        String restoMet = depoisDe(semFillerInicial(Desejos.normalizar(clausula)), PREF_METAMORFOSE);
        if (restoMet != null) {
            Resultado r = metamorfose(restoMet, id);
            if (r != null) return r;
        }
        int intencao = Desejos.nivelDeEntendimento(clausula, id);
        if (intencao == 2) return bruto(50, clausula);

        String n0 = Desejos.normalizar(clausula);
        // um item/criatura com o nome exato vem antes dos padrões: "bota de ferro" é a bota, não "botar ferro";
        // "bote de roble" é o barco, não "botar carvalho"
        Achado exato = acharLiteral(semFillerInicial(n0), ITEM | MOB, id);
        if (exato != null && exato.pontos >= 95) return exato.resultado(40);
        Resultado padrao = padroes(n0, id);
        if (padrao != null) return padrao;
        String n = semFillerInicial(n0);
        if (!n.equals(n0)) {
            padrao = padroes(n, id);
            if (padrao != null) return padrao;
        }

        Achado coisa = achar(n, TODOS, id);
        if (coisa != null && (coisa.pontos >= 90 || !coisa.temPalavraChave)) return coisa.resultado(40);
        if (intencao == 1) return bruto(20, clausula);
        if (coisa != null) return coisa.resultado(10);
        return bruto(0, clausula);
    }

    private static boolean comecaComPadrao(String n) {
        for (String[] lista : TODOS_PREFIXOS) {
            for (String pre : lista) if (n.startsWith(pre)) return true;
        }
        return false;
    }

    /** Tira "quero", "me dá", "give me"... do começo, mas para antes de "invocar", "matar", "colocar"... */
    private static String semFillerInicial(String n) {
        String atual = n;
        while (!comecaComPadrao(atual)) {
            int esp = atual.indexOf(' ');
            if (esp < 0) return atual;
            String w = atual.substring(0, esp);
            if (Desejos.FILLER.contains(w) || EXTRA.contains(w)) atual = atual.substring(esp + 1);
            else return atual;
        }
        return atual;
    }

    private static String depoisDe(String n, String[] prefixos) {
        for (String pre : prefixos) {
            if (n.startsWith(pre)) return n.substring(pre.length()).trim();
        }
        return null;
    }

    /**
     * Metamorfose: o Onipotente vira a criatura (a aparência, para todos, e o tamanho dela). "virar Azathoth" é outra coisa
     * (entrar nele), e o nome tem que ser de uma criatura mesmo ("virar dia" não é).
     */
    private static Resultado metamorfose(String resto, Idioma id) {
        if (resto.isEmpty()) return null;
        String r = " " + resto + " ";
        if (r.contains("azathoth") && !(r.contains(" filho") || r.contains(" son") || r.contains(" hijo") || r.contains(" cria")
                || r.contains(" spawn"))) return null;
        Achado a = achar(resto, MOB, id);
        if (a == null || a.tipo != MOB || a.pontos < 80) return null;
        return bruto(40, "#forma " + a.id);
    }

    private static final String[] VERBO_ENCANTAR = {"encant", "enchant", "hechiz"};
    /** Para onde o encantamento vai (só para reconhecer a frase): "na espada", "on my sword", "en la espada"... */
    private static final Set<String> NO_ITEM = conjunto("na", "no", "nas", "nos", "em", "pra", "para", "on", "onto", "to", "en", "al");

    /**
     * Um encantamento pelo nome no meio da frase é só ele: "encante minha espada com afiação", "coloque afiação na minha
     * espada", "put sharpness on my sword", "encanta mi espada con filo". Antes isso caía no "encantar" geral, que põe
     * todos os encantamentos que o item aceita. Precisa do verbo (encantar) ou de "na/no/on/en" + o nome exato.
     */
    private static Resultado encantamentoNoMeio(String n, Idioma id) {
        String[] w = n.split(" ");
        boolean verbo = false, noItem = false;
        for (String p : w) {
            for (String v : VERBO_ENCANTAR) if (p.startsWith(v)) verbo = true;
            if (NO_ITEM.contains(p)) noItem = true;
        }
        if (!verbo && !noItem) return null;
        Achado melhor = null;
        for (int tam = Math.min(4, w.length); tam >= 1 && melhor == null; tam--) {
            for (int i = 0; i + tam <= w.length; i++) {
                boolean pula = false;
                for (int k = i; k < i + tam; k++) for (String v : VERBO_ENCANTAR) if (w[k].startsWith(v)) pula = true;
                if (pula) continue;
                Achado a = acharLiteral(String.join(" ", Arrays.copyOfRange(w, i, i + tam)), ENCANTAMENTO, id);
                if (a == null || a.pontos < 95) continue;
                if (melhor == null || a.pontos > melhor.pontos) melhor = a;
            }
        }
        if (melhor == null) return null;
        List<String> numeros = Desejos.literais(Desejos.normalizar(n));
        if (!numeros.isEmpty()) {
            String lit = numeros.get(0).replace("∞", "infinito").replace("×", "*");
            if (!lit.contains("*")) return bruto(40, "#encantar " + melhor.id + " " + lit);
            return bruto(40, "#encantar " + melhor.id + " " + Desejos.valores(Desejos.normalizar(n)).get(0));
        }
        return melhor.resultado(40);
    }

    /** Frases com formato conhecido: invocar X, matar X, chuva de X, colocar X, tirar X, encantar com X. */
    private static Resultado padroes(String n, Idioma id) {
        String resto;
        if ((resto = depoisDe(n, PREF_METAMORFOSE)) != null) {
            Resultado r = metamorfose(resto, id);
            if (r != null) return r;
        }
        if ((resto = depoisDe(n, PREF_INVOCAR)) != null) {
            Achado a = achar(resto, MOB, id);
            if (a != null) return a.resultado(40);
        }
        if ((resto = depoisDe(n, PREF_MATAR)) != null) {
            Achado a = achar(resto, MOB, id);
            if (a != null) return bruto(40, "/kill @e[type=" + a.id + ",distance=..128]");
        }
        if ((resto = depoisDe(n, PREF_CHUVA)) != null) {
            Achado a = achar(resto, ITEM | MOB, id);
            if (a != null) {
                String qtd = a.quantidade > 0 ? " " + a.quantidade : "";
                return bruto(40, (a.tipo == ITEM ? "#chuva " : "#chuvamob ") + a.id + qtd);
            }
        }
        if ((resto = depoisDe(n, PREF_COLOCAR)) != null) {
            Achado a = achar(resto, BLOCO, id);
            if (a != null) return bruto(40, "#bloco " + a.id);
        }
        if ((resto = depoisDe(n, PREF_TIRAR)) != null) {
            Achado a = achar(resto, EFEITO, id);
            if (a != null) return bruto(40, "#tirarefeito " + a.id);
        }
        if ((resto = depoisDe(n, PREF_ENCANTAR)) != null && !resto.isEmpty()) {
            Achado a = achar(resto, ENCANTAMENTO, id);
            if (a != null) {
                // qualquer número: 1000, 1e100, infinito...
                // vai o número como foi escrito (o servidor guarda o literal: 2000000000000000 continua igual)
                List<String> numeros = Desejos.literais(Desejos.normalizar(resto));
                if (!numeros.isEmpty()) {
                    String lit = numeros.get(0).replace("∞", "infinito").replace("×", "*");
                    if (!lit.contains("*")) return bruto(40, "#encantar " + a.id + " " + lit);
                    return bruto(40, "#encantar " + a.id + " " + Desejos.valores(Desejos.normalizar(resto)).get(0));
                }
                return a.resultado(40);
            }
        }
        // "encante minha espada com afiação", "coloque afiação na espada": só aquele encantamento
        Resultado enc = encantamentoNoMeio(n, id);
        if (enc != null) return enc;
        if ((resto = depoisDe(n, PREF_CRIAR_DIM)) != null) {
            Resultado r = criarDimensao(resto, id);
            if (r != null) return r;
        }
        if ((resto = depoisDe(n, PREF_APAGAR)) != null) {
            Resultado r = apagar(resto, id);
            if (r != null) return r;
        }
        if ((resto = depoisDe(n, PREF_RESTAURAR)) != null) {
            Achado a = achar(resto, MOB, id);
            if (a != null) return bruto(40, "#restaurar_especie " + a.id);
        }
        if ((resto = depoisDe(n, PREF_TROCAR)) != null) {
            Resultado r = trocar(resto, n, id);
            if (r != null) return r;
        }
        if ((resto = depoisDe(n, PREF_TRANSFORMAR)) != null) {
            Resultado r = transformar(resto, n, id);
            if (r != null) return r;
        }
        return null;
    }

    private static boolean temPalavra(String texto, Set<String> palavras) {
        for (String w : texto.split(" ")) if (palavras.contains(w)) return true;
        return false;
    }

    /** "apagar os zumbis" = espécie inteira; "apagar esse zumbi" = só aquele; "apagar pedra" = blocos de pedra perto. */
    /** "apagar mundo", "apague o planeta": isso é com o servidor (pede confirmação), nunca um bloco parecido. */
    private static final Set<String> MUNDO = conjunto("mundo", "mundos", "planeta", "planetas", "world", "worlds", "planet",
            "planets", "universo", "universe", "overworld");

    private static Resultado apagar(String resto, Idioma id) {
        if (temPalavra(resto, DEMONSTRATIVOS)) return null; // o servidor apaga o que você está olhando
        if (temPalavra(resto, MUNDO)) return null;
        Achado mob = achar(resto, MOB, id);
        if (mob != null && mob.pontos >= 60) {
            if (temPalavra(resto, PERTO)) { // "apague os slimes ao meu redor": só os de perto
                return bruto(40, "#apagar_perto " + mob.id + (mob.quantidade > 0 ? " " + mob.quantidade : ""));
            }
            boolean especie = temPalavra(resto, ESPECIE) || mob.plural;
            return bruto(40, (especie ? "#apagar_especie " : "#apagar_um ") + mob.id);
        }
        Achado bloco = achar(resto, BLOCO, id);
        // apagar blocos é perigoso: só com o nome bem certo
        if (bloco != null && bloco.pontos >= 80) {
            return bruto(40, "#apagar_bloco " + bloco.id + (bloco.quantidade > 0 ? " " + bloco.quantidade : ""));
        }
        return null;
    }

    /** Bloco por nome, incluindo água, lava e ar (que não têm item). */
    private static String blocoDoNome(String texto, Idioma id) {
        String t = " " + texto.trim() + " ";
        if (t.contains(" agua ") || t.contains(" water ")) return "minecraft:water";
        if (t.contains(" lava ")) return "minecraft:lava";
        if (t.contains(" ar ") || t.contains(" air ") || t.contains(" aire ") || t.contains(" nada ") || t.contains(" nothing ")) {
            return "minecraft:air";
        }
        Achado a = achar(texto, BLOCO, id);
        return a == null || a.pontos < 60 ? null : a.id;
    }

    private static String semPalavrasDeDimensao(String texto) {
        StringBuilder sb = new StringBuilder();
        for (String w : texto.split(" ")) {
            if (w.isEmpty() || PALAVRAS_DIM.contains(w) || Desejos.FILLER.contains(w) || w.matches("-?\\d")) continue;
            sb.append(w).append(' ');
        }
        return sb.toString().trim();
    }

    /** "criar uma dimensão de ouro", "create a world made of water 100" */
    private static Resultado criarDimensao(String resto, Idioma id) {
        String t = " " + resto + " ";
        if (t.contains(" vazi") || t.contains(" void") || t.contains(" vaci") || t.contains(" nada ") || t.contains(" nothing ")) {
            return bruto(40, "#criar_dim vazio");
        }
        int altura = 64;
        for (String w : resto.split(" ")) {
            if (Desejos.ehNumero(w)) {
                altura = Math.max(1, Math.min(Integer.parseInt(w), 256));
                break;
            }
        }
        String bloco = blocoDoNome(resto.replaceAll("-?\\d+", " "), id);
        if (bloco == null || bloco.equals("minecraft:air")) return null;
        return bruto(40, "#criar_dim " + bloco + " " + altura);
    }

    private static final String[] SEPARADORES_TROCA = {" por ", " pelo ", " pela ", " with ", " for ", " by ", " to ", " into "};

    /** "trocar netherrack por gelo no nether", "replace stone with gold in the overworld" */
    private static Resultado trocar(String resto, String textoInteiro, Idioma id) {
        for (String sep : SEPARADORES_TROCA) {
            int i = resto.indexOf(sep);
            if (i < 0) continue;
            String esquerda = semPalavrasDeDimensao(resto.substring(0, i));
            String direita = semPalavrasDeDimensao(resto.substring(i + sep.length()));
            String de = PALAVRAS_TERRENO.contains(esquerda) ? "base" : blocoDoNome(esquerda, id);
            String para = blocoDoNome(direita, id);
            if (de == null || para == null || de.equals("minecraft:air")) return null;
            return bruto(40, "#regra " + de + " " + para + " " + textoInteiro);
        }
        return null;
    }

    private static final String[] SEPARADORES_TRANSFORMAR = {" em ", " into ", " en ", " para ", " out of ", " de ", " in "};

    /** "transformar o nether em gelo", "turn the end into gold", "convertir el nether en hielo" */
    private static Resultado transformar(String resto, String textoInteiro, Idioma id) {
        for (String sep : SEPARADORES_TRANSFORMAR) {
            int i = resto.indexOf(sep);
            if (i < 0) continue;
            String esquerda = resto.substring(0, i);
            if (!temPalavra(esquerda, PALAVRAS_DIM) || semPalavrasDeDimensao(esquerda).length() > 0) continue;
            String para = blocoDoNome(semPalavrasDeDimensao(resto.substring(i + sep.length())), id);
            if (para == null) return null;
            return bruto(40, "#regra base " + para + " " + textoInteiro);
        }
        return null;
    }

    // ---------------------------------------------------------------------
    // Busca por nome
    // ---------------------------------------------------------------------

    private static final int ITEM = 1, MOB = 2, EFEITO = 4, ENCANTAMENTO = 8, TODOS = 15, BLOCO = 16;

    private record Nome(int tipo, String id, List<String> tokens, List<String> tokensId, boolean ruim, List<String> tokensLiteral) {}

    /** Só artigos e preposições: o resto da frase pode ser parte do nome ("bota" é a bota, não o verbo botar). */
    private static final Set<String> PARADA = conjunto("de", "do", "da", "dos", "das", "o", "a", "os", "as", "um", "uma", "uns", "umas",
            "the", "of", "an", "el", "la", "los", "las", "un", "una", "del", "com", "with", "con", "em", "en", "in", "e", "y", "and");

    private static List<String> tokensLiteral(String normalizado, Idioma id) {
        List<String> out = new ArrayList<>();
        for (String w : normalizado.split(" ")) {
            if (w.isEmpty() || PARADA.contains(w)) continue;
            out.add(Desejos.singular(w, id));
        }
        return out;
    }

    private static final class Achado {
        int tipo;
        String id;
        int pontos;
        int quantidade = -1;
        String dano;
        /** Número grande ou infinito escrito no pedido (1e100, 2000000000000000, infinito): vai como foi escrito. */
        String numero;
        boolean ruim;
        boolean temPalavraChave;
        boolean plural;
        boolean encantado, supremo, inquebravel, bebe, domado, gigante, mini, superForte;

        Resultado resultado(int nivel) {
            StringBuilder sb = new StringBuilder();
            switch (tipo) {
                case ITEM -> {
                    sb.append("#item ").append(id).append(' ').append(quantidade > 0 ? quantidade : 1);
                    if (encantado || supremo) sb.append(" enc=").append(supremo ? 255 : 10);
                    if (inquebravel) sb.append(" inq");
                    if (dano != null) sb.append(" dano=").append(dano);
                }
                case MOB -> {
                    sb.append("#mob ").append(id).append(' ').append(quantidade > 0 ? quantidade : 1);
                    if (bebe) sb.append(" bebe");
                    if (domado) sb.append(" domado");
                    if (gigante) sb.append(" gigante");
                    if (mini) sb.append(" mini");
                }
                case EFEITO -> {
                    int nivelEf = quantidade > 0 ? quantidade : (supremo || superForte ? 10 : (ruim ? 1 : 3));
                    // número gigante ou infinito vai como foi escrito (a regeneração do mod aceita qualquer um)
                    if (quantidade <= 0 && numero != null) sb.append("#efeito ").append(id).append(' ').append(numero);
                    else sb.append("#efeito ").append(id).append(' ').append(nivelEf);
                }
                default -> {
                    int nivelEnc = quantidade > 0 ? quantidade : (supremo ? 255 : 10);
                    sb.append("#encantar ").append(id).append(' ').append(nivelEnc);
                }
            }
            return new Resultado(nivel, List.of(sb.toString()));
        }
    }

    private static String chaveCache = null;
    private static List<Nome> cache = List.of();

    private static List<Nome> nomes(Idioma id) {
        Minecraft mc = Minecraft.getInstance();
        String chave = mc.getLanguageManager().getSelected() + (mc.level == null ? "" : "+mundo");
        if (chave.equals(chaveCache)) return cache;

        List<Nome> lista = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (item == Items.AIR) continue;
            int tipoItem = ITEM | (item instanceof BlockItem ? BLOCO : 0);
            lista.add(nome(tipoItem, BuiltInRegistries.ITEM.getKey(item), item.getDescription().getString(), false, id));
        }
        for (EntityType<?> tipo : BuiltInRegistries.ENTITY_TYPE) {
            if (!tipo.canSummon()) continue;
            lista.add(nome(MOB, BuiltInRegistries.ENTITY_TYPE.getKey(tipo), tipo.getDescription().getString(), false, id));
        }
        for (MobEffect ef : BuiltInRegistries.MOB_EFFECT) {
            ResourceLocation rl = BuiltInRegistries.MOB_EFFECT.getKey(ef);
            if (rl == null) continue;
            lista.add(nome(EFEITO, rl, ef.getDisplayName().getString(), ef.getCategory() == MobEffectCategory.HARMFUL, id));
        }
        if (mc.level != null) {
            Registry<Enchantment> reg = mc.level.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
            for (Enchantment en : reg) {
                ResourceLocation rl = reg.getKey(en);
                if (rl == null) continue;
                lista.add(nome(ENCANTAMENTO, rl, en.description().getString(), false, id));
            }
        }
        cache = lista;
        chaveCache = chave;
        return lista;
    }

    private static Nome nome(int tipo, ResourceLocation rl, String traduzido, boolean ruim, Idioma id) {
        return new Nome(tipo, rl.toString(),
                Desejos.tokens(Desejos.normalizar(traduzido), id),
                Desejos.tokens(rl.getPath().replace('_', ' '), Idioma.EN),
                ruim,
                tokensLiteral(Desejos.normalizar(traduzido), id));
    }

    /** Pontua o quanto as palavras pedidas batem com um nome (100 = igual, ~60 = falta especificar, 0 = nada). */
    private static int pontuar(List<String> pedido, List<String> nome) {
        if (pedido.isEmpty() || nome.isEmpty()) return 0;
        if (String.join("", pedido).replace("-", "").equals(String.join("", nome).replace("-", ""))) return 100;
        if (pedido.size() > nome.size()) return 0;
        boolean[] usado = new boolean[nome.size()];
        int penalidade = 0;
        for (String w : pedido) {
            int achou = -1;
            for (int i = 0; i < nome.size(); i++) {
                if (!usado[i] && nome.get(i).equals(w)) { achou = i; break; }
            }
            if (achou < 0) {
                for (int i = 0; i < nome.size(); i++) {
                    if (!usado[i] && Desejos.parecido(w, nome.get(i))) { achou = i; penalidade += 5; break; }
                }
            }
            if (achou < 0) return 0;
            usado[achou] = true;
        }
        int extras = nome.size() - pedido.size();
        if (extras == 0) return 100 - penalidade;
        int p = 70 - 10 * extras - penalidade;
        return p >= 30 ? p : 0;
    }

    private static Achado melhor(List<String> pedido, int tipos, Idioma id) {
        return melhor(pedido, tipos, id, false);
    }

    private static Achado melhor(List<String> pedido, int tipos, Idioma id, boolean literal) {
        Achado melhor = null;
        for (Nome nm : nomes(id)) {
            if ((nm.tipo() & tipos) == 0) continue;
            int p = literal ? pontuar(pedido, nm.tokensLiteral())
                    : Math.max(pontuar(pedido, nm.tokens()), pontuar(pedido, nm.tokensId()));
            if (p <= 0) continue;
            // empate: fica com o último da lista (ex: "picareta" -> a de netherite)
            int tipo = (nm.tipo() & ITEM) != 0 ? ITEM : nm.tipo();
            if (melhor == null || p > melhor.pontos || (p == melhor.pontos && tipo == melhor.tipo)) {
                melhor = new Achado();
                melhor.tipo = tipo;
                melhor.id = nm.id();
                melhor.pontos = p;
                melhor.ruim = nm.ruim();
            }
        }
        return melhor;
    }

    /** Número de dano: 1000, 1e100, infinito, transfinito, absoluto... */
    private static boolean ehNumeroDeDano(String w) {
        return Desejos.valor(w) != null || Numeros.nivelDaPalavra(w) > Numeros.FINITO;
    }

    private static boolean ehPalavraDano(String w) {
        return w.equals("dano") || w.equals("damage") || w.equals("danos");
    }

    private static Achado achar(String texto, int tipos, Idioma id) {
        return achar(texto, tipos, id, false);
    }

    /** Como achar(), mas sem tirar as palavras "de enfeite" (só artigos e preposições): o nome tem que bater inteiro. */
    private static Achado acharLiteral(String texto, int tipos, Idioma id) {
        return achar(texto, tipos, id, true);
    }

    private static Achado achar(String texto, int tipos, Idioma id, boolean literal) {
        List<String> palavras = new ArrayList<>(Arrays.asList(Desejos.normalizar(texto).split(" ")));

        // "com dano infinito", "with 1e100 damage", "con daño de 1000"
        String dano = null;
        for (int i = 0; i < palavras.size() && dano == null; i++) {
            if (!ehPalavraDano(palavras.get(i))) continue;
            int j = i + 1;
            while (j < palavras.size() && LIGACAO.contains(palavras.get(j))) j++;
            if (j < palavras.size() && ehNumeroDeDano(palavras.get(j))) {
                dano = palavras.get(j);
                int fim = j;
                // "dano infinito absoluto" / "dano infinito transfinito"
                if (fim + 1 < palavras.size() && Numeros.nivelDaPalavra(palavras.get(fim + 1)) > Numeros.nivelDaPalavra(dano)) {
                    dano = palavras.get(++fim);
                }
                palavras.subList(i, fim + 1).clear();
            } else {
                int k = i - 1;
                while (k >= 0 && LIGACAO.contains(palavras.get(k))) k--;
                if (k >= 0 && ehNumeroDeDano(palavras.get(k))) {
                    dano = palavras.get(k);
                    int inicio = k;
                    // "absolute infinity damage"
                    if (inicio - 1 >= 0 && Numeros.nivelDaPalavra(palavras.get(inicio - 1)) > Numeros.nivelDaPalavra(dano)) {
                        dano = palavras.get(--inicio);
                    }
                    palavras.subList(inicio, i + 1).clear();
                    i = inicio;
                }
            }
            if (dano != null && i > 0 && i - 1 < palavras.size() && LIGACAO.contains(palavras.get(i - 1))) {
                palavras.remove(i - 1);
            }
        }

        // Quantidade: "64", "x64", "três", "a stack"...
        int quantidade = -1;
        String numero = null;
        List<String> resto = new ArrayList<>();
        for (String w : palavras) {
            if (w.isEmpty()) continue;
            String limpo = w.startsWith("x") && Desejos.ehNumero(w.substring(1)) ? w.substring(1)
                    : (w.endsWith("x") && Desejos.ehNumero(w.substring(0, w.length() - 1)) ? w.substring(0, w.length() - 1) : w);
            if (Desejos.ehNumero(limpo)) {
                if (quantidade < 0) {
                    try { quantidade = Math.abs(Integer.parseInt(limpo)); } catch (NumberFormatException ignored) {}
                }
                continue;
            }
            // números escritos como 1e100, 10^50, 2.5: não fazem parte do nome
            if (limpo.matches(".*\\d.*") && !Desejos.valores(limpo).isEmpty()) {
                if (numero == null) numero = Desejos.literal(limpo);
                continue;
            }
            Double inf = Desejos.valor(w);
            if (inf != null && inf == Double.POSITIVE_INFINITY && numero == null) numero = "infinito";
            Integer porExtenso = NUMEROS.get(w);
            if (porExtenso == null && id == Idioma.ES && w.equals("dos")) porExtenso = 2;
            if (porExtenso != null) {
                if (quantidade < 0) quantidade = porExtenso;
                continue;
            }
            resto.add(w);
        }

        List<String> todos = new ArrayList<>();
        if (literal) {
            for (String t : tokensLiteral(String.join(" ", resto), id)) {
                if (!EXTRA.contains(t) || t.equals("bota") || t.equals("bote")) todos.add(t);
            }
        } else {
            for (String t : Desejos.tokens(String.join(" ", resto), id)) {
                if (!EXTRA.contains(t)) todos.add(t);
            }
        }
        if (todos.isEmpty()) return null;

        // Separa as "qualidades" do nome: encantada, inquebrável, bebê, domado, gigante...
        Achado flags = new Achado();
        List<String> semFlags = new ArrayList<>();
        for (String t : todos) {
            if (t.startsWith("encantad") || t.equals("enchanted")) flags.encantado = true;
            else if (t.startsWith("suprem") || t.equals("op") || t.startsWith("divin") || t.startsWith("apelon")
                    || t.startsWith("maxim") || t.startsWith("roubad") || t.equals("max") || t.equals("maxed")
                    || t.equals("godly") || t.equals("ultimate")) flags.supremo = true;
            else if (t.equals("inquebravel") || t.equals("indestrutivel") || t.equals("unbreakable")
                    || t.equals("indestructible") || t.equals("irrompible")) flags.inquebravel = true;
            else if (t.equals("bebe") || t.startsWith("filhote") || t.equals("baby") || t.equals("nenem") || t.equals("cria"))
                flags.bebe = true;
            else if (t.startsWith("domad") || t.startsWith("mans") || t.equals("pet") || t.startsWith("domestic")
                    || t.equals("estimacao") || t.startsWith("tame") || t.equals("mascota")) flags.domado = true;
            else if (t.startsWith("gigant") || t.equals("enorme") || t.equals("huge") || t.equals("giant")) flags.gigante = true;
            else if (t.equals("mini") || t.startsWith("minuscul") || t.startsWith("pequen") || t.equals("tiny")
                    || t.equals("small") || t.equals("little") || t.equals("diminuto")) flags.mini = true;
            else if (t.equals("super") || t.equals("forte") || t.equals("strong") || t.equals("fuerte")) flags.superForte = true;
            else semFlags.add(t);
        }

        // Primeiro com todas as palavras ("livro encantado" é um item!), depois sem as qualidades
        Achado a = melhor(todos, tipos, id, literal);
        List<String> usadas = todos;
        if ((a == null || a.pontos < 90) && !semFlags.isEmpty() && semFlags.size() < todos.size()) {
            Achado b = melhor(semFlags, tipos, id, literal);
            if (b != null && (a == null || b.pontos > a.pontos)) {
                a = b;
                usadas = semFlags;
                a.encantado = flags.encantado;
                a.supremo = flags.supremo;
                a.inquebravel = flags.inquebravel;
                a.bebe = flags.bebe;
                a.domado = flags.domado;
                a.gigante = flags.gigante;
                a.mini = flags.mini;
                a.superForte = flags.superForte;
            }
        }
        if (a == null) return null;
        a.quantidade = quantidade;
        a.dano = dano;
        a.numero = numero;
        // Plural ("zumbis", "zombies"): alguma palavra mudou ao virar singular
        for (String w : resto) {
            if (!Desejos.singular(w, id).equals(w)) {
                a.plural = true;
                break;
            }
        }
        a.temPalavraChave = Desejos.nivelDeEntendimento(String.join(" ", usadas), id) > 0;
        return a;
    }
}
