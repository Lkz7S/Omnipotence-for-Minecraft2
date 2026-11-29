package com.onipotencia.client;

import com.onipotencia.Desejos;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.EntityType;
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
 *   "parar de voar e me dá 3 maçãs douradas" -> ["parar de voar", "#item minecraft:golden_apple 3"]
 *   "invocar 2 lobos domados"                 -> ["#mob minecraft:wolf 2 domado"]
 *   "regeneração 5"                           -> ["#efeito minecraft:regeneration 5"]
 *   "encantar com afiação 50"                 -> ["#encantar minecraft:sharpness 50"]
 * Palavras-chave (voar, dia, curar...) e comandos vão como texto para o servidor.
 */
public final class Interpretador {

    private Interpretador() {}

    // ---------------------------------------------------------------------
    // Vocabulário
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
            "algumas", "itens", "item", "receber", "quero", "queria", "preciso", "precisando", "dai", "unidade");

    private static final Map<String, Integer> NUMEROS = new HashMap<>();
    static {
        String[][] pares = {
                {"dois", "2"}, {"duas", "2"}, {"tres", "3"}, {"quatro", "4"}, {"cinco", "5"}, {"seis", "6"},
                {"sete", "7"}, {"oito", "8"}, {"nove", "9"}, {"dez", "10"}, {"onze", "11"}, {"doze", "12"},
                {"quinze", "15"}, {"vinte", "20"}, {"trinta", "30"}, {"quarenta", "40"}, {"cinquenta", "50"},
                {"cem", "100"}, {"cento", "100"}, {"duzentos", "200"}, {"quinhentos", "500"}, {"mil", "1000"},
                {"pack", "64"}, {"stack", "64"}, {"pilha", "64"}, {"pacote", "64"}, {"monte", "64"},
                {"muito", "64"}, {"muitos", "64"}, {"muitas", "64"}, {"varios", "16"}, {"varias", "16"}};
        for (String[] p : pares) NUMEROS.put(p[0], Integer.parseInt(p[1]));
    }

    private static final String[] PREF_INVOCAR = {"invocar ", "invoca ", "invoque ", "spawnar ", "spawna ", "summon ",
            "chamar ", "chama ", "criar ", "cria ", "crie ", "nascer ", "aparecer "};
    private static final String[] PREF_MATAR = {"matar ", "mata ", "mate ", "kill ", "exterminar ", "extermina ",
            "eliminar ", "elimina ", "destruir ", "destroi ", "acabar com "};
    private static final String[] PREF_CHUVA = {"chuva de ", "chover ", "chove ", "chuva ", "fazer chover ", "faz chover "};
    private static final String[] PREF_COLOCAR = {"colocar ", "coloca ", "coloque ", "botar ", "bota ", "bote ",
            "construir ", "posicionar "};
    private static final String[] PREF_TIRAR = {"tirar ", "tira ", "tire ", "remover ", "remove ", "remova ",
            "sem ", "cancelar ", "curar "};
    private static final String[] PREF_ENCANTAR = {"encantar com ", "encantar ", "encanta com ", "encanta ",
            "enchant ", "encantamento de ", "encantamento "};

    private static Set<String> conjunto(String... s) {
        return new HashSet<>(Arrays.asList(s));
    }

    // ---------------------------------------------------------------------
    // Entrada
    // ---------------------------------------------------------------------

    public static List<String> converter(String bruto) {
        String texto = bruto.trim();
        if (texto.isEmpty()) return List.of();
        String primeira = texto.split("\\s+")[0].toLowerCase(Locale.ROOT);
        if (texto.startsWith("/") || texto.startsWith("#") || COMANDOS.contains(primeira)) return List.of(texto);

        // 1) Tenta entender a frase inteira
        Resultado inteiro = resolver(texto);
        if (inteiro.nivel >= 40) return inteiro.envios;

        // 2) Vários pedidos numa frase só: "voar, invencível e uma espada"
        List<String> partes = dividir(texto);
        if (partes.size() <= 1) return inteiro.envios;
        List<String> envios = new ArrayList<>();
        for (String parte : partes) envios.addAll(resolver(parte).envios);
        return envios;
    }

    private static List<String> dividir(String texto) {
        String base = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        String[] p = base.split("\\s*[,;]\\s*|\\s+(?:e depois|depois|e tambem|tambem|e)\\s+");
        List<String> out = new ArrayList<>();
        for (String s : p) if (!s.isBlank()) out.add(s.trim());
        return out;
    }

    private record Resultado(int nivel, List<String> envios) {}

    private static Resultado bruto(int nivel, String texto) {
        return new Resultado(nivel, List.of(texto));
    }

    private static Resultado resolver(String clausula) {
        int intencao = Desejos.nivelDeEntendimento(clausula);
        if (intencao == 2) return bruto(50, clausula);

        String n = semFillerInicial(Desejos.normalizar(clausula));
        Resultado padrao = padroes(n);
        if (padrao != null) return padrao;

        Achado coisa = achar(n, TODOS);
        if (coisa != null && (coisa.pontos >= 90 || !coisa.temPalavraChave)) return coisa.resultado(40);
        if (intencao == 1) return bruto(20, clausula);
        if (coisa != null) return coisa.resultado(10);
        return bruto(0, clausula);
    }

    private static String semFillerInicial(String n) {
        String atual = n;
        while (true) {
            int esp = atual.indexOf(' ');
            if (esp < 0) return atual;
            String w = atual.substring(0, esp);
            if (Desejos.FILLER.contains(w) || EXTRA.contains(w)) atual = atual.substring(esp + 1);
            else return atual;
        }
    }

    private static String depoisDe(String n, String[] prefixos) {
        for (String pre : prefixos) {
            if (n.startsWith(pre)) return n.substring(pre.length()).trim();
        }
        return null;
    }

    /** Frases com formato conhecido: invocar X, matar X, chuva de X, colocar X, tirar X, encantar com X. */
    private static Resultado padroes(String n) {
        String resto;
        if ((resto = depoisDe(n, PREF_INVOCAR)) != null) {
            Achado a = achar(resto, MOB);
            if (a != null) return a.resultado(40);
        }
        if ((resto = depoisDe(n, PREF_MATAR)) != null) {
            Achado a = achar(resto, MOB);
            if (a != null) return bruto(40, "/kill @e[type=" + a.id + ",distance=..128]");
        }
        if ((resto = depoisDe(n, PREF_CHUVA)) != null) {
            Achado a = achar(resto, ITEM | MOB);
            if (a != null) {
                String qtd = a.quantidade > 0 ? " " + a.quantidade : "";
                return bruto(40, (a.tipo == ITEM ? "#chuva " : "#chuvamob ") + a.id + qtd);
            }
        }
        if ((resto = depoisDe(n, PREF_COLOCAR)) != null) {
            Achado a = achar(resto, ITEM);
            if (a != null) return bruto(40, "#bloco " + a.id);
        }
        if ((resto = depoisDe(n, PREF_TIRAR)) != null) {
            Achado a = achar(resto, EFEITO);
            if (a != null) return bruto(40, "#tirarefeito " + a.id);
        }
        if ((resto = depoisDe(n, PREF_ENCANTAR)) != null && !resto.isEmpty()) {
            Achado a = achar(resto, ENCANTAMENTO);
            if (a != null) return a.resultado(40);
        }
        return null;
    }

    // ---------------------------------------------------------------------
    // Busca por nome
    // ---------------------------------------------------------------------

    private static final int ITEM = 1, MOB = 2, EFEITO = 4, ENCANTAMENTO = 8, TODOS = 15;

    private record Nome(int tipo, String id, List<String> tokens, List<String> tokensId, boolean ruim) {}

    private static final class Achado {
        int tipo;
        String id;
        int pontos;
        int quantidade = -1;
        boolean ruim;
        boolean temPalavraChave;
        boolean encantado, supremo, inquebravel, bebe, domado, gigante, mini, superForte;

        Resultado resultado(int nivel) {
            StringBuilder sb = new StringBuilder();
            switch (tipo) {
                case ITEM -> {
                    sb.append("#item ").append(id).append(' ').append(quantidade > 0 ? quantidade : 1);
                    if (encantado || supremo) sb.append(" enc=").append(supremo ? 255 : 10);
                    if (inquebravel) sb.append(" inq");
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
                    sb.append("#efeito ").append(id).append(' ').append(nivelEf);
                }
                default -> {
                    int nivelEnc = quantidade > 0 ? quantidade : (supremo ? 255 : 10);
                    sb.append("#encantar ").append(id).append(' ').append(nivelEnc);
                }
            }
            return new Resultado(nivel, List.of(sb.toString()));
        }
    }

    private static String idiomaEmCache = null;
    private static List<Nome> cache = List.of();

    private static List<Nome> nomes() {
        Minecraft mc = Minecraft.getInstance();
        String idioma = mc.getLanguageManager().getSelected() + (mc.level == null ? "" : "+mundo");
        if (idioma.equals(idiomaEmCache)) return cache;

        List<Nome> lista = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (item == Items.AIR) continue;
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
            lista.add(nome(ITEM, id, item.getDescription().getString(), false));
        }
        for (EntityType<?> tipo : BuiltInRegistries.ENTITY_TYPE) {
            if (!tipo.canSummon()) continue;
            ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(tipo);
            lista.add(nome(MOB, id, tipo.getDescription().getString(), false));
        }
        for (MobEffect ef : BuiltInRegistries.MOB_EFFECT) {
            ResourceLocation id = BuiltInRegistries.MOB_EFFECT.getKey(ef);
            if (id == null) continue;
            lista.add(nome(EFEITO, id, ef.getDisplayName().getString(), ef.getCategory() == MobEffectCategory.HARMFUL));
        }
        if (mc.level != null) {
            Registry<Enchantment> reg = mc.level.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
            for (Enchantment en : reg) {
                ResourceLocation id = reg.getKey(en);
                if (id == null) continue;
                lista.add(nome(ENCANTAMENTO, id, en.description().getString(), false));
            }
        }
        cache = lista;
        idiomaEmCache = idioma;
        return lista;
    }

    private static Nome nome(int tipo, ResourceLocation id, String traduzido, boolean ruim) {
        return new Nome(tipo, id.toString(),
                Desejos.tokens(Desejos.normalizar(traduzido)),
                Desejos.tokens(id.getPath().replace('_', ' ')),
                ruim);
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

    private static Achado melhor(List<String> pedido, int tipos) {
        Achado melhor = null;
        for (Nome nm : nomes()) {
            if ((nm.tipo() & tipos) == 0) continue;
            int p = Math.max(pontuar(pedido, nm.tokens()), pontuar(pedido, nm.tokensId()));
            if (p <= 0) continue;
            // empate: fica com o último da lista (ex: "picareta" -> a de netherite)
            if (melhor == null || p > melhor.pontos || (p == melhor.pontos && nm.tipo() == melhor.tipo)) {
                melhor = new Achado();
                melhor.tipo = nm.tipo();
                melhor.id = nm.id();
                melhor.pontos = p;
                melhor.ruim = nm.ruim();
            }
        }
        return melhor;
    }

    private static Achado achar(String texto, int tipos) {
        // Quantidade: "64", "x64", "três", "um pack"...
        int quantidade = -1;
        List<String> resto = new ArrayList<>();
        for (String w : Desejos.normalizar(texto).split(" ")) {
            if (w.isEmpty()) continue;
            String limpo = w.startsWith("x") && Desejos.ehNumero(w.substring(1)) ? w.substring(1)
                    : (w.endsWith("x") && Desejos.ehNumero(w.substring(0, w.length() - 1)) ? w.substring(0, w.length() - 1) : w);
            if (Desejos.ehNumero(limpo)) {
                if (quantidade < 0) {
                    try { quantidade = Math.abs(Integer.parseInt(limpo)); } catch (NumberFormatException ignored) {}
                }
                continue;
            }
            Integer porExtenso = NUMEROS.get(w);
            if (porExtenso != null) {
                if (quantidade < 0) quantidade = porExtenso;
                continue;
            }
            resto.add(w);
        }

        List<String> todos = new ArrayList<>();
        for (String t : Desejos.tokens(String.join(" ", resto))) {
            if (!EXTRA.contains(t)) todos.add(t);
        }
        if (todos.isEmpty()) return null;

        // Separa as "qualidades" do nome: encantada, inquebrável, bebê, domado, gigante...
        Achado flags = new Achado();
        List<String> semFlags = new ArrayList<>();
        for (String t : todos) {
            if (t.startsWith("encantad")) flags.encantado = true;
            else if (t.startsWith("suprem") || t.equals("op") || t.startsWith("divin") || t.startsWith("apelon")
                    || t.startsWith("maxim") || t.startsWith("roubad")) flags.supremo = true;
            else if (t.equals("inquebravel") || t.equals("indestrutivel") || t.equals("unbreakable")) flags.inquebravel = true;
            else if (t.equals("bebe") || t.startsWith("filhote") || t.equals("baby") || t.equals("nenem")) flags.bebe = true;
            else if (t.startsWith("domad") || t.startsWith("mans") || t.equals("pet") || t.startsWith("domestic")
                    || t.equals("estimacao") || t.equals("tame")) flags.domado = true;
            else if (t.startsWith("gigant") || t.equals("enorme")) flags.gigante = true;
            else if (t.equals("mini") || t.startsWith("minuscul") || t.startsWith("pequen")) flags.mini = true;
            else if (t.equals("super") || t.equals("forte")) flags.superForte = true;
            else { semFlags.add(t); continue; }
        }

        // Primeiro com todas as palavras ("livro encantado" é um item!), depois sem as qualidades
        Achado a = melhor(todos, tipos);
        List<String> usadas = todos;
        if ((a == null || a.pontos < 90) && !semFlags.isEmpty() && semFlags.size() < todos.size()) {
            Achado b = melhor(semFlags, tipos);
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
        a.temPalavraChave = Desejos.nivelDeEntendimento(String.join(" ", usadas)) > 0;
        return a;
    }
}
