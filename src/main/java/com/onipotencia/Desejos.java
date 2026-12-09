package com.onipotencia;

import com.onipotencia.network.RespostaPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * O "cérebro" do Infinito. Entende frases em português, inglês e espanhol:
 * - sinônimos e frases inteiras ("quero ficar invencível", "make me invincible", "hazme invencible")
 * - negação ("não quero mais voar", "stop flying", "no quiero volar")
 * - números de qualquer tamanho ("dano 1e100", "vida 100^100^100", "alcance infinito", "1 milhão")
 * - erros de digitação pequenos ("invensivel", "teleporta")
 *
 * Itens, criaturas, efeitos e encantamentos por nome chegam já traduzidos pelo cliente
 * como diretivas internas (#item, #mob, #efeito...), porque é o cliente que conhece os nomes.
 * As respostas são traduzidas no idioma do jogo de cada jogador (arquivos lang).
 */
public final class Desejos {

    // =====================================================================
    // IDIOMAS
    // =====================================================================

    public enum Idioma {
        PT, EN, ES;

        public static Idioma de(String codigo) {
            if (codigo == null) return PT;
            String c = codigo.toLowerCase(Locale.ROOT);
            if (c.startsWith("pt")) return PT;
            if (c.startsWith("es")) return ES;
            return EN;
        }
    }

    private static final Idioma PT = Idioma.PT, EN = Idioma.EN, ES = Idioma.ES;

    // =====================================================================
    // LINGUAGEM
    // =====================================================================

    /** Palavras que não mudam o sentido do pedido (português, inglês e espanhol). */
    public static final Set<String> FILLER = conjunto(
            // português
            "por", "favor", "pfv", "pf", "porfavor", "agora", "ai", "mano", "cara", "eu", "quero", "queria",
            "gostaria", "desejo", "me", "mim", "deixa", "deixe", "faz", "faca", "fazer", "fique", "fica", "ficar",
            "ser", "seja", "esteja", "estar", "pra", "pro", "para", "o", "a", "os", "as", "um", "uma", "uns", "umas",
            "de", "do", "da", "dos", "das", "na", "nos", "nas", "em", "com", "e", "que", "ja", "logo", "so",
            "tipo", "meu", "minha", "meus", "minhas", "vai", "va", "ir", "leva", "levar", "pode", "poderia",
            "quer", "vou", "entao", "isso", "aqui", "leve", "redor", "around", "nearby", "alrededor", "favorzinho", "possivel", "consigo", "conseguir", "bem",
            "ate", "voce", "vc", "tu", "ele", "dessa", "desse", "deste", "desta", "esse", "essa", "este", "esta",
            "mude", "mudar", "muda", "coloque", "coloca", "colocar", "aumente", "aumentar", "aumenta", "defina",
            "definir", "define", "bota", "botar", "bote", "transforme", "transforma", "transformar", "seu", "sua",
            // inglês
            "please", "pls", "the", "i", "im", "want", "wanna", "would", "like", "give", "make", "let", "lets",
            "be", "become", "get", "to", "an", "some", "of", "my", "can", "could", "you", "now", "turn", "set",
            "go", "take", "on", "in", "into", "for", "with", "it", "its", "is", "am", "are", "and", "just",
            "really", "very", "up", "this", "that", "t", "again", "change", "increase", "put", "your", "will",
            // espanhol
            "yo", "quiero", "quisiera", "dame", "dar", "el", "los", "las", "unos", "unas", "del", "ahora",
            "hacer", "haz", "hazme", "estar", "y", "pon", "ponme", "dejame", "puedes", "podrias", "al", "en",
            "mi", "mis", "ya", "solo", "muy", "se", "lo", "le", "ve", "vamos", "llevame", "lleva", "es", "eso", "con",
            "ese", "esa", "cambia", "cambiar", "cambie", "aumenta", "sube", "pongas", "su", "convierte", "convierteme");

    /** Palavras que invertem o pedido ("não voar", "stop flying", "quitar invencibilidad"). */
    public static final Set<String> NEGACAO = conjunto(
            "nao", "parar", "pare", "desligar", "desliga", "desligue", "desativar", "desativa", "desative",
            "tirar", "tira", "tire", "remover", "remove", "remova", "sem", "cancelar", "cancela", "cancele",
            "off", "chega", "sair", "sai", "saia", "acabar", "acaba", "nunca", "desfazer", "desfaz",
            "not", "dont", "don", "stop", "disable", "without", "cancel", "quit", "exit", "leave", "never",
            "undo", "deactivate", "unset", "remove",
            "quitar", "quita", "quitame", "quite", "sin", "desactivar", "desactiva", "apagar", "apaga", "apague",
            "detener", "deten", "salir", "sal", "basta");

    /** "infinito" e companhia viram o número ∞. */
    private static final Set<String> INFINITOS = conjunto(
            "infinito", "infinita", "infinitos", "infinitas", "infinite", "infinity", "inf", "infinitamente",
            "ilimitado", "ilimitada", "unlimited", "limitless");

    private static final Map<String, Double> MULTIPLICADORES = new HashMap<>();
    private static final Set<String> POTENCIA = conjunto("elevado", "elevada", "elevar", "power", "potencia", "pow");

    static {
        MULTIPLICADORES.put("mil", 1e3);
        MULTIPLICADORES.put("milhao", 1e6);
        MULTIPLICADORES.put("milhoes", 1e6);
        MULTIPLICADORES.put("bilhao", 1e9);
        MULTIPLICADORES.put("bilhoes", 1e9);
        MULTIPLICADORES.put("trilhao", 1e12);
        MULTIPLICADORES.put("trilhoes", 1e12);
        MULTIPLICADORES.put("thousand", 1e3);
        MULTIPLICADORES.put("million", 1e6);
        MULTIPLICADORES.put("millions", 1e6);
        MULTIPLICADORES.put("billion", 1e9);
        MULTIPLICADORES.put("trillion", 1e12);
        MULTIPLICADORES.put("millon", 1e6);
        MULTIPLICADORES.put("millones", 1e6);
        MULTIPLICADORES.put("billon", 1e12);
        MULTIPLICADORES.put("googol", 1e100);
    }

    private static Set<String> conjunto(String... s) {
        return new HashSet<>(Arrays.asList(s));
    }

    public static String normalizar(String s) {
        String t = s.replace("∞", " infinito ");
        t = Normalizer.normalize(t, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        t = t.replaceAll("[^a-z0-9\\s\\-_:@~^.]", " ");
        return t.trim().replaceAll("\\s+", " ");
    }

    public static boolean ehNumero(String w) {
        return w.matches("-?\\d{1,9}");
    }

    /** Lê um número: 1000, 1.5, 1e100, 100^100^100, infinito... (null se não for número). */
    public static Double valor(String w) {
        if (INFINITOS.contains(w)) return Double.POSITIVE_INFINITY;
        String s = w;
        if (s.matches("\\d{1,3}(\\.\\d{3})+")) s = s.replace(".", ""); // 1.000.000
        if (!s.matches("-?\\d+(\\.\\d+)?(e[+-]?\\d+)?(\\^-?\\d+(\\.\\d+)?(e[+-]?\\d+)?)*")) return null;
        try {
            String[] partes = s.split("\\^");
            double r = Double.parseDouble(partes[partes.length - 1]);
            for (int i = partes.length - 2; i >= 0; i--) r = Math.pow(Double.parseDouble(partes[i]), r);
            if (Double.isNaN(r)) return Double.POSITIVE_INFINITY;
            // 1e1000, 100^100^100: gigante, mas FINITO (só "infinito" é infinito de verdade)
            if (Double.isInfinite(r)) return r > 0 ? Double.MAX_VALUE : -Double.MAX_VALUE;
            return r;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Conta que não vira infinito por acidente: só é ∞ se um dos lados já era ∞. */
    private static double finito(double resultado, double a, double b) {
        if (Double.isInfinite(resultado) && !Double.isInfinite(a) && !Double.isInfinite(b)) {
            return resultado > 0 ? Double.MAX_VALUE : -Double.MAX_VALUE;
        }
        return resultado;
    }

    private static boolean ehPalavraDeNumero(String w) {
        return valor(w) != null || MULTIPLICADORES.containsKey(w) || POTENCIA.contains(w);
    }

    /** Todos os números do texto, entendendo "10 elevado a 100" e "2 milhões". */
    public static List<Double> valores(String normalizado) {
        List<Double> out = new ArrayList<>();
        boolean potencia = false;
        for (String w : normalizado.split(" ")) {
            if (w.isEmpty()) continue;
            Double v = valor(w);
            if (v != null) {
                if (potencia && !out.isEmpty()) {
                    int i = out.size() - 1;
                    out.set(i, finito(Math.pow(out.get(i), v), out.get(i), v));
                } else {
                    out.add(v);
                }
                potencia = false;
                continue;
            }
            Double mult = MULTIPLICADORES.get(w);
            if (mult != null) {
                if (out.isEmpty()) out.add(mult);
                else out.set(out.size() - 1, finito(out.get(out.size() - 1) * mult, out.get(out.size() - 1), mult));
                continue;
            }
            if (POTENCIA.contains(w)) potencia = true;
        }
        return out;
    }

    /**
     * Os mesmos números de valores(), mas escritos exatamente como foram pedidos:
     * "2000000000000000" continua 2000000000000000, "1e1000" continua 1e1000, "100^100^100" continua 100^100^100.
     */
    public static List<String> literais(String normalizado) {
        List<String> out = new ArrayList<>();
        boolean potencia = false;
        for (String w : normalizado.split(" ")) {
            if (w.isEmpty()) continue;
            if (valor(w) != null) {
                String lit = literal(w);
                if (potencia && !out.isEmpty()) {
                    int i = out.size() - 1;
                    out.set(i, Numeros.potencia(out.get(i), lit));
                } else {
                    out.add(lit);
                }
                potencia = false;
                continue;
            }
            Double mult = MULTIPLICADORES.get(w);
            if (mult != null) {
                String m = Numeros.bonito(java.math.BigDecimal.valueOf(mult));
                if (out.isEmpty()) out.add(m);
                else out.set(out.size() - 1, Numeros.vezes(out.get(out.size() - 1), m));
                continue;
            }
            if (POTENCIA.contains(w)) potencia = true;
        }
        return out;
    }

    /** Uma palavra de número, do jeito que foi escrita (sem os pontos de milhar). */
    public static String literal(String w) {
        if (INFINITOS.contains(w)) return "∞";
        String s = w;
        if (s.matches("\\d{1,3}(\\.\\d{3})+")) s = s.replace(".", "");
        return s;
    }

    /** Número bonito: 1000, 2.5, 1.000e200, ∞. */
    public static String formatar(double v) {
        if (Double.isNaN(v)) return "?";
        if (Double.isInfinite(v)) return v > 0 ? "∞" : "-∞";
        if (Math.abs(v) >= 1e9) return Numeros.bonito(java.math.BigDecimal.valueOf(v));
        if (v == Math.rint(v)) return String.valueOf((long) v);
        return String.format(Locale.ROOT, "%.2f", v);
    }

    private static boolean ehFiller(String w, Idioma id) {
        if (w.equals("no")) return id == PT;   // "no" = "em + o" em português, mas é negação em inglês/espanhol
        if (w.equals("la")) return id != PT;   // "lá" em português, artigo em espanhol
        return FILLER.contains(w);
    }

    private static boolean ehNegacao(String w, Idioma id) {
        if (w.equals("no")) return id != PT;
        return NEGACAO.contains(w);
    }

    /** Plural -> singular (precisa só ser consistente, porque é aplicado igual no pedido e nos nomes). */
    public static String singular(String w, Idioma id) {
        if (w.length() <= 3 || ehPalavraDeNumero(w) || !w.endsWith("s")) return w;
        int n = w.length();
        switch (id) {
            case EN -> {
                String irregular = switch (w) {
                    case "wolves" -> "wolf";
                    case "leaves" -> "leaf";
                    case "shelves" -> "shelf";
                    case "knives" -> "knife";
                    case "lives" -> "life";
                    case "mice" -> "mouse";
                    case "glasses" -> "glass";
                    case "boxes" -> "box";
                    case "axes" -> "axe";
                    case "potatoes" -> "potato";
                    case "tomatoes" -> "tomato";
                    default -> null;
                };
                if (irregular != null) return irregular;
                if (w.endsWith("ss") || w.endsWith("us") || w.endsWith("is")) return w;
                if (w.endsWith("ches") || w.endsWith("shes") || w.endsWith("xes")) return w.substring(0, n - 2);
                return w.substring(0, n - 1);
            }
            case ES -> {
                if (w.endsWith("ces")) return w.substring(0, n - 3) + "z";
                if (n > 4 && w.endsWith("es") && "rlnd".indexOf(w.charAt(n - 3)) >= 0) return w.substring(0, n - 2);
                return w.substring(0, n - 1);
            }
            default -> {
                if (w.endsWith("oes") || w.endsWith("aes")) return w.substring(0, n - 3) + "ao";
                if (w.endsWith("ais")) return w.substring(0, n - 3) + "al";
                if (w.endsWith("eis")) return w.substring(0, n - 3) + "el";
                if (w.endsWith("ois")) return w.substring(0, n - 3) + "ol";
                if (w.endsWith("ns")) return w.substring(0, n - 2) + "m";
                if (w.endsWith("res") || w.endsWith("zes") || w.endsWith("ses")) return w.substring(0, n - 2);
                return w.substring(0, n - 1);
            }
        }
    }

    /** Texto normalizado -> palavras importantes, no singular. Números continuam na lista. */
    public static List<String> tokens(String normalizado, Idioma id) {
        String t = " " + normalizado + " ";
        String[][] trocas = {
                {" para de ", " parar "}, {" pare de ", " parar "}, {" chega de ", " parar "},
                {" deja de ", " parar "}, {" dejar de ", " parar "}, {" deje de ", " parar "}, {" basta de ", " parar "},
                {" nao quero mais ", " nao "}, {" nunca mais ", " nao "}, {" nao quero ", " nao "}, {" nao vou mais ", " nao "},
                {" no quiero mas ", " nao "}, {" no quiero ", " nao "}, {" ya no ", " nao "},
                {" no more ", " nao "}, {" dont want ", " nao "}, {" do not ", " nao "}, {" don t ", " nao "},
                {" stop being ", " nao "}, {" no longer ", " nao "},
                // "4 dimensão", "4ª dimensão", "dimensão 4" (o número sumiria dos gatilhos)
                {" 4 dimensao ", " quarta dimensao "}, {" 4a dimensao ", " quarta dimensao "}, {" 4 a dimensao ", " quarta dimensao "},
                {" 4o dimensao ", " quarta dimensao "}, {" dimensao 4 ", " quarta dimensao "}, {" dimensao 4d ", " quarta dimensao "},
                {" 4th dimension ", " fourth dimension "}, {" 4 th dimension ", " fourth dimension "},
                {" dimension 4 ", id == Idioma.ES ? " cuarta dimension " : " fourth dimension "},
                {" 4 dimension ", id == Idioma.ES ? " cuarta dimension " : " fourth dimension "},
                {" 4a dimension ", " cuarta dimension "}, {" 4 a dimension ", " cuarta dimension "},
                {" quarta dimencao ", " quarta dimensao "}, {" 4 dimencao ", " quarta dimensao "}};
        for (String[] tr : trocas) t = t.replace(tr[0], tr[1]);
        // "para o tempo" / "para la lluvia" no começo da frase = "parar" (imperativo)
        for (String ini : new String[]{" para o ", " para a ", " para os ", " para as ", " para el ", " para la ",
                " para los ", " para las ", " pare o ", " pare a "}) {
            if (t.startsWith(ini)) {
                t = " parar " + t.substring(ini.length());
                break;
            }
        }
        List<String> out = new ArrayList<>();
        for (String w : t.trim().split(" ")) {
            if (w.isEmpty() || ehFiller(w, id)) continue;
            out.add(singular(w, id));
        }
        return out;
    }

    public static int levenshtein(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int custo = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + custo);
            }
            int[] tmp = prev; prev = cur; cur = tmp;
        }
        return prev[b.length()];
    }

    private static final String[] TERMINACOES = {"ando", "endo", "indo", "ados", "idos", "adas", "idas", "ing",
            "ado", "ido", "ada", "ida", "ed", "ar", "er", "ir", "am", "em", "ou", "eu", "iu", "a", "e", "o"};

    private static boolean formaBase(String w) {
        return w.endsWith("ar") || w.endsWith("er") || w.endsWith("ir") || w.endsWith("ing") || w.endsWith("ed");
    }

    /** Raiz de um verbo/palavra: apagar/apague/apaga -> apag, remover/remova -> remov, colocar/coloque -> coloc. */
    public static String raiz(String w) {
        if (w.length() < 4) return w;
        if (w.endsWith("gue")) return w.substring(0, w.length() - 2);
        if (w.endsWith("que")) return w.substring(0, w.length() - 3) + "c";
        for (String t : TERMINACOES) {
            if (w.endsWith(t) && w.length() - t.length() >= 3) return w.substring(0, w.length() - t.length());
        }
        return w;
    }

    /** Palavras iguais, mesma raiz (apague = apagar), quase iguais (erro de digitação) ou uma letra a mais no fim. */
    public static boolean parecido(String a, String b) {
        if (a.equals(b)) return true;
        int min = Math.min(a.length(), b.length());
        // verbo no infinitivo x conjugado: apagar/apague, remover/remova, erase/erasing (mas não cama/camada)
        if (min >= 4 && formaBase(a) != formaBase(b)) {
            String ra = raiz(a);
            if (ra.length() >= 3 && ra.equals(raiz(b))) return true;
        }
        if (min >= 4 && Math.abs(a.length() - b.length()) == 1 && (a.startsWith(b) || b.startsWith(a))) return true;
        if (min < 6) return false;
        int lim = min >= 9 ? 2 : 1;
        if (Math.abs(a.length() - b.length()) > lim) return false;
        return levenshtein(a, b) <= lim;
    }

    private static boolean contemEmOrdem(List<String> frase, List<String> gatilho) {
        int j = 0;
        for (int i = 0; i < frase.size() && j < gatilho.size(); i++) {
            if (parecido(frase.get(i), gatilho.get(j))) j++;
        }
        return j == gatilho.size();
    }

    private static boolean iguais(List<String> a, List<String> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            if (!parecido(a.get(i), b.get(i))) return false;
        }
        return true;
    }

    // =====================================================================
    // INTENÇÕES
    // =====================================================================

    @FunctionalInterface
    private interface Acao {
        void executar(ServerPlayer p, Pedido d);
    }

    public record Pedido(boolean ligar, List<Double> valores, String texto, Idioma idioma) {
        public int numero(int padrao) {
            if (valores.isEmpty()) return padrao;
            double v = valores.get(0);
            return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, v));
        }

        public double valor(double padrao) {
            return valores.isEmpty() ? padrao : valores.get(0);
        }

        /** 0 = finito, 1 = infinito, 2 = transfinito, 3 = Infinito Absoluto. */
        public int nivel() {
            return Numeros.nivel(texto, valores);
        }

        /** O primeiro número exatamente como foi pedido (null se não tem número). */
        public String literal() {
            List<String> l = literais(texto);
            return l.isEmpty() ? null : l.get(0);
        }

        public boolean tem(String... pedacos) {
            String t = " " + texto + " ";
            for (String p : pedacos) if (t.contains(p)) return true;
            return false;
        }
    }

    private record Intencao(String id, boolean negavel, Acao acao) {}

    private record Gatilho(String frase, Idioma idioma, List<String> tokens, Intencao intencao, Boolean fixo) {}

    private record Entendimento(Intencao intencao, boolean ligar, List<Double> valores, boolean exato) {}

    private static final List<Gatilho> GATILHOS = new ArrayList<>();

    private record Prioridade(Intencao intencao, Set<String> palavras) {}

    private static final List<Prioridade> PRIORIDADES = new ArrayList<>();

    private static void prioridade(Intencao in, String... palavras) {
        PRIORIDADES.add(new Prioridade(in, Set.of(palavras)));
    }

    private static Intencao def(String id, boolean negavel, Acao acao) {
        return new Intencao(id, negavel, acao);
    }

    /** Frases que ativam uma intenção. fixo = true/false: a frase já diz se liga ou desliga. null = depende de negação. */
    private static void t(Intencao in, Idioma id, Boolean fixo, String... frases) {
        for (String f : frases) {
            List<String> tk = new ArrayList<>();
            for (String w : tokens(normalizar(f), id)) if (!ehPalavraDeNumero(w)) tk.add(w);
            if (!tk.isEmpty()) GATILHOS.add(new Gatilho(f, id, tk, in, fixo));
        }
    }

    static {
        // ---------------- Voo ----------------
        // ---------------- Metamorfose (a criatura vem pelo cliente: "#forma id"; aqui, desfazer) ----------------
        Intencao metamorfose = def("metamorfose", true, Metamorfose::comando);
        t(metamorfose, PT, null, "metamorfose", "metamorfosear", "virar bicho", "virar criatura", "virar mob");
        t(metamorfose, EN, null, "morph", "shapeshift", "metamorphosis", "turn into a mob");
        t(metamorfose, ES, null, "metamorfosis", "convertirme en criatura");
        t(metamorfose, PT, false, "forma normal", "forma humana", "voltar a forma normal", "voltar a forma humana", "desfazer metamorfose",
                "desfazer a metamorfose", "destransformar", "voltar a ser humano", "voltar a ser gente", "forma original",
                "voltar ao meu corpo");
        t(metamorfose, EN, false, "normal form", "human form", "undo morph", "unmorph", "back to human", "original form",
                "turn back to normal");
        t(metamorfose, ES, false, "forma normal", "forma humana", "deshacer metamorfosis", "volver a ser humano", "forma original");
        Intencao voo = def("voo", true, Desejos::voo);
        t(voo, PT, null, "voar", "voo", "asa", "voando", "planar");
        t(voo, EN, null, "fly", "flying", "flight", "wings");
        t(voo, ES, null, "volar", "vuelo", "alas", "volando");
        t(voo, PT, false, "pousar", "descer do ceu", "voltar ao chao");
        t(voo, EN, false, "land", "ground");
        t(voo, ES, false, "aterrizar", "bajar al suelo");
        Intencao vooRapido = def("voo_rapido", false, (p, d) -> velocidadeVoo(p, 0.2F, "voo_turbo"));
        t(vooRapido, PT, null, "voo rapido", "voar rapido", "voar mais rapido", "voo turbo", "voar muito rapido");
        t(vooRapido, EN, null, "fly faster", "fast flight", "faster flight", "fly fast");
        t(vooRapido, ES, null, "volar rapido", "vuelo rapido", "volar mas rapido");
        Intencao vooNormal = def("voo_normal", false, (p, d) -> velocidadeVoo(p, 0.05F, "voo_velocidade_normal"));
        t(vooNormal, PT, null, "voo normal", "voar devagar", "voo lento", "voar normal");
        t(vooNormal, EN, null, "normal flight", "fly slower", "slow flight", "fly normal");
        t(vooNormal, ES, null, "vuelo normal", "volar normal", "volar lento");

        // ---------------- Imortalidade ----------------
        Intencao inv = def("invencivel", true, Desejos::invencivel);
        t(inv, PT, null, "invencivel", "imortal", "invencibilidade", "imortalidade", "deus", "modo deus", "intocavel", "imune");
        t(inv, EN, null, "invincible", "immortal", "invincibility", "immortality", "god mode", "godmode", "god",
                "invulnerable", "unkillable");
        t(inv, ES, null, "invencible", "inmortal", "invencibilidad", "inmortalidad", "modo dios", "dios", "invulnerable");
        t(inv, PT, true, "nao morrer", "nunca morrer", "nao tomar dano", "sem dano", "nao levar dano");
        t(inv, EN, true, "never die", "no damage", "cant die", "not die");
        t(inv, ES, true, "no morir", "nunca morir", "sin dano", "no recibir dano");
        t(inv, PT, false, "vulneravel", "mortal", "sentir dor", "tomar dano", "poder morrer");
        t(inv, EN, false, "vulnerable", "feel pain", "can die");
        t(inv, ES, false, "vulnerable", "recibir dano", "sentir dolor", "poder morir");

        // ---------------- Corpo ----------------
        Intencao curar = def("curar", false, Desejos::curar);
        t(curar, PT, null, "curar", "cura", "vida", "vida cheia", "encher vida", "recuperar vida", "sarar", "regenerar vida");
        t(curar, EN, null, "heal", "heal me", "full health", "restore health", "health", "cure", "life", "hp");
        t(curar, ES, null, "curar", "cura", "curame", "vida", "salud", "sanar", "curarme");
        Intencao comida = def("comida", false, Desejos::saciar);
        t(comida, PT, null, "comida", "fome", "saciar", "comer", "alimentar", "matar fome", "barriga cheia");
        t(comida, EN, null, "food", "hunger", "feed", "feed me", "eat", "hungry", "starving");
        t(comida, ES, null, "comida", "hambre", "alimentar", "comer", "saciar");
        Intencao xp = def("xp", true, Desejos::xp);
        t(xp, PT, null, "xp", "experiencia", "nivel", "level", "exp", "subir nivel");
        t(xp, EN, null, "xp", "experience", "levels", "level", "exp", "level up");
        t(xp, ES, null, "experiencia", "niveles", "nivel", "xp");
        Intencao regen = def("regeneracao", true, (p, d) -> {
            if (!d.ligar()) {
                Regeneracao.desligar(p);
                ok(p, "regeneracao_off");
                return;
            }
            boolean inf = d.nivel() >= Numeros.INFINITO;
            Regeneracao.definir(p, inf ? Double.POSITIVE_INFINITY : d.valor(5), d.valores().isEmpty() ? null : d.literal());
        });
        t(regen, PT, null, "regeneracao", "regeneracao constante", "regeneracao continua", "regeneracao permanente",
                "regeneracao eterna", "regeneracao infinita", "regeneracao para sempre", "regen", "regen constante",
                "cura constante", "cura continua", "cura permanente", "regenerar sempre", "me regenerar");
        t(regen, EN, null, "regeneration", "regen", "constant regeneration", "permanent regeneration",
                "infinite regeneration", "constant healing", "permanent healing");
        t(regen, ES, null, "regeneracion", "regeneracion constante", "regeneracion permanente", "regeneracion infinita",
                "curacion constante");
        Intencao consertar = def("consertar", false, Desejos::consertar);
        t(consertar, PT, null, "consertar", "reparar", "arrumar item", "conserta", "repara", "consertar tudo");
        t(consertar, EN, null, "repair", "fix", "fix items", "repair all", "mend");
        t(consertar, ES, null, "reparar", "arreglar", "reparar todo", "arreglar objetos");
        Intencao limpaEf = def("limpar_efeitos", false, (p, d) -> { p.removeAllEffects(); ok(p, "efeitos_limpos"); });
        t(limpaEf, PT, null, "leite", "limpar efeito", "remover efeito", "tirar efeito", "sem efeito", "tirar todo efeito",
                "remover todo efeito", "limpar todo efeito");
        t(limpaEf, EN, null, "milk", "clear effects", "remove effects", "no effects", "remove all effects", "clean effects");
        t(limpaEf, ES, null, "leche", "quitar efectos", "limpiar efectos", "sin efectos", "quitar todos efectos");

        // Efeitos (ligam para sempre; com negação, removem)
        Intencao forca = def("forca", true, (p, d) -> {
            if (!d.valores().isEmpty() || d.nivel() > Numeros.FINITO
                    || d.tem(" soco", " golpe", " hit ", " punch", " mao ", " punho", " puno")) forcaGolpe(p, d);
            else efeito(p, MobEffects.DAMAGE_BOOST, 9, d.ligar());
        });
        t(forca, PT, null, "super forca", "forca", "forte", "super forte", "soco forte", "forca maxima");
        t(forca, EN, null, "super strength", "strength", "strong", "super strong");
        t(forca, ES, null, "super fuerza", "fuerza", "fuerte", "super fuerte");
        Intencao forcaGolpe = def("forca_golpe", true, Desejos::forcaGolpe);
        t(forcaGolpe, PT, null, "forca soco", "forca golpe", "forca hit", "forca ataque", "dano soco", "dano golpe",
                "poder soco", "dano punho", "forca punho", "soco infinito", "golpe infinito");
        t(forcaGolpe, EN, null, "punch strength", "punch damage", "hit strength", "hit damage", "strike strength", "fist damage",
                "punch power", "infinite punch");
        t(forcaGolpe, ES, null, "fuerza golpe", "dano golpe", "fuerza puno", "dano puno", "golpe infinito");
        Intencao empurrao = def("empurrao", true, (p, d) -> {
            double v = !d.ligar() ? 0.0 : d.valor(5.0);
            Golpe.definirEmpurrao(p, v);
            if (v <= 0) ok(p, "empurrao_normal");
            else ok(p, "empurrao_definido", formatar(Math.min(v, 100.0)));
        });
        t(empurrao, PT, null, "empurrao", "repulsao", "knockback", "empurrao soco", "empurrao golpe", "impulso soco");
        t(empurrao, EN, null, "knockback", "knock back", "push strength", "punch knockback");
        t(empurrao, ES, null, "empuje", "retroceso", "knockback", "empuje golpe");
        Intencao destruicao = def("destruicao", true, Desejos::destruicao);
        t(destruicao, PT, null, "destruicao", "raio destruicao", "destruicao golpe", "destruicao clique", "cratera", "golpe destrutivo",
                "soco destrutivo", "clique destrutivo");
        t(destruicao, EN, null, "destruction", "crater", "destructive punch", "destruction radius", "destructive click");
        t(destruicao, ES, null, "destruccion", "crater", "golpe destructivo", "radio destruccion");
        Intencao soltar = def("soltar", false, (p, d) -> Controle.soltar(p, true));
        t(soltar, PT, null, "soltar", "soltar mobs", "soltar todos", "liberar mobs", "liberar controlados", "soltar controlados");
        t(soltar, EN, null, "release", "release mobs", "release all", "let go");
        t(soltar, ES, null, "soltar", "liberar mobs", "soltar todos");
        Intencao hostil = def("hostil", false, (p, d) -> comportamento(p, d, Comportamentos.Tipo.HOSTIL));
        t(hostil, PT, null, "hostil", "agressivo", "agressiva", "malvado", "malvada", "violento", "violenta");
        t(hostil, EN, null, "hostile", "aggressive", "evil", "violent");
        t(hostil, ES, null, "hostil", "agresivo", "agresiva", "malvado", "violento");
        Intencao neutro = def("neutro", false, (p, d) -> comportamento(p, d, Comportamentos.Tipo.NEUTRO));
        t(neutro, PT, null, "neutro", "neutra");
        t(neutro, EN, null, "neutral");
        t(neutro, ES, null, "neutral", "neutro", "neutra");
        Intencao construir = def("estrutura", false, (p, d) -> Estruturas.criar(p, d));
        t(construir, PT, null, "criar casa", "construir casa", "criar ponte", "construir ponte",
                "criar muro", "construir muro", "cubo", "criar cubo", "mina abandonada", "tesouro enterrado",
                "posto avancado", "cabana bruxa", "construir", "criar estrutura", "apagar casa", "apagar ponte", "apagar muro",
                "apagar cubo", "destruir casa", "destruir ponte", "destruir muro", "demolir", "demolir casa");
        t(construir, EN, null, "build house", "build bridge", "build wall", "cube", "erase house", "destroy house", "demolish",
                "buried treasure", "witch hut", "build", "make structure");
        t(construir, ES, null, "crear casa", "construir casa", "crear puente", "construir puente", "crear muro",
                "construir muro", "cubo", "tesoro enterrado", "construir");
        Intencao cancelar = def("cancelar", false, (p, d) -> {
            if (Apocalipse.cancelar(p)) ok(p, "cancelado");
            else erro(p, "nada_cancelar");
        });
        t(cancelar, PT, null, "cancelar", "cancela", "cancele", "nao confirmar", "desistir", "cancelar apagar");
        t(cancelar, EN, null, "cancel", "abort", "dont confirm");
        t(cancelar, ES, null, "cancelar", "cancela", "no confirmar", "abortar");
        Intencao diluvio = def("diluvio", true, Catastrofes::diluvio);
        t(diluvio, PT, null, "diluvio", "inundacao", "inundar", "enchente", "secar diluvio", "secar agua",
                "secar", "drenar");
        t(diluvio, EN, null, "flood", "deluge", "great flood", "drain flood");
        t(diluvio, ES, null, "diluvio", "inundacion", "inundar", "secar");
        Intencao tsunami = def("tsunami", true, Catastrofes::tsunami);
        t(tsunami, PT, null, "tsunami", "maremoto", "onda gigante", "onda enorme");
        t(tsunami, EN, null, "tsunami", "tidal wave", "giant wave", "huge wave");
        t(tsunami, ES, null, "tsunami", "maremoto", "ola gigante");
        Intencao tempestadeCursor = def("tempestade_raios", true, Catastrofes::tempestade);
        t(tempestadeCursor, PT, null, "chuva raio", "chuva trovao", "chuva relampago", "tempestade raio", "tempestade eletrica",
                "raio cursor", "trovao cursor");
        t(tempestadeCursor, EN, null, "lightning storm", "lightning rain", "rain lightning", "thunder rain", "lightning cursor");
        t(tempestadeCursor, ES, null, "lluvia rayo", "lluvia trueno", "tormenta electrica", "tormenta rayo");
        Intencao auraRaios = def("aura_raios", true, Catastrofes::aura);
        t(auraRaios, PT, null, "aura raio", "aura eletrica", "raio corpo", "raio saindo corpo", "poder passivo raio", "corpo eletrico");
        t(auraRaios, EN, null, "lightning aura", "electric aura", "lightning body", "passive lightning");
        t(auraRaios, ES, null, "aura rayo", "aura electrica", "rayo cuerpo", "cuerpo electrico");
        Intencao velocidade = def("velocidade", true, (p, d) -> {
            // "velocidade 1000", "mach 10", "velocidade da luz", "supersônico"... = velocidade de verdade; senão o efeito
            if (Velocidades.ehPedido(d)) Velocidades.comando(p, d);
            else efeito(p, MobEffects.MOVEMENT_SPEED, 4, d.ligar());
        });
        t(velocidade, PT, null, "super velocidade", "velocidade", "rapido", "correr", "correr rapido", "flash", "super rapido");
        t(velocidade, EN, null, "super speed", "speed", "fast", "run fast", "speedy", "run faster");
        t(velocidade, ES, null, "super velocidad", "velocidad", "rapido", "correr rapido", "correr");
        Intencao pulo = def("pulo", true, (p, d) -> efeito(p, MobEffects.JUMP, 3, d.ligar()));
        t(pulo, PT, null, "super pulo", "pulo", "pular", "pular alto", "salto", "super salto", "pulo alto");
        t(pulo, EN, null, "super jump", "jump", "jump high", "high jump", "jump boost");
        t(pulo, ES, null, "super salto", "salto", "saltar", "saltar alto", "brincar");
        Intencao pressa = def("pressa", true, (p, d) -> efeito(p, MobEffects.DIG_SPEED, 9, d.ligar()));
        t(pressa, PT, null, "minerar rapido", "pressa", "haste", "quebrar rapido", "mineracao rapida", "minerar");
        t(pressa, EN, null, "mine fast", "haste", "fast mining", "instant mining", "mine faster");
        t(pressa, ES, null, "minar rapido", "prisa", "mineria rapida", "picar rapido");
        Intencao visao = def("visao", true, (p, d) -> efeito(p, MobEffects.NIGHT_VISION, 0, d.ligar()));
        t(visao, PT, null, "visao noturna", "enxergar escuro", "ver escuro", "enxergar", "visao");
        t(visao, EN, null, "night vision", "see in dark", "see in the dark");
        t(visao, ES, null, "vision nocturna", "ver en oscuridad", "ver oscuro");
        Intencao agua = def("agua", true, (p, d) -> efeito(p, MobEffects.WATER_BREATHING, 0, d.ligar()));
        t(agua, PT, null, "respirar agua", "respirar debaixo agua", "respiracao aquatica", "respirar embaixo agua", "respirar");
        t(agua, EN, null, "water breathing", "breathe underwater", "breathe water");
        t(agua, ES, null, "respirar bajo agua", "respiracion acuatica", "respirar agua");
        Intencao invis = def("invisivel", true, (p, d) -> efeito(p, MobEffects.INVISIBILITY, 0, d.ligar()));
        t(invis, PT, null, "invisivel", "invisibilidade", "sumir", "desaparecer");
        t(invis, EN, null, "invisible", "invisibility", "vanish", "disappear");
        t(invis, ES, null, "invisible", "invisibilidad", "desaparecer");
        t(invis, PT, false, "aparecer", "visivel", "ficar visivel", "reaparecer");
        t(invis, EN, false, "visible", "reappear", "appear");
        t(invis, ES, false, "visible", "aparecer", "reaparecer");
        Intencao brilho = def("brilho", true, (p, d) -> efeito(p, MobEffects.GLOWING, 0, d.ligar()));
        t(brilho, PT, null, "brilhar", "brilho", "aura", "brilhante");
        t(brilho, EN, null, "glow", "glowing", "shine");
        t(brilho, ES, null, "brillar", "brillo", "brillante");
        Intencao fogo = def("fogo", true, (p, d) -> efeito(p, MobEffects.FIRE_RESISTANCE, 0, d.ligar()));
        t(fogo, PT, null, "resistencia fogo", "imune fogo", "nadar lava", "resistente fogo", "nao queimar");
        t(fogo, EN, null, "fire resistance", "fireproof", "immune to fire", "swim in lava");
        t(fogo, ES, null, "resistencia fuego", "inmune fuego", "nadar lava");
        Intencao sorte = def("sorte", true, (p, d) -> efeito(p, MobEffects.LUCK, 4, d.ligar()));
        t(sorte, PT, null, "sorte", "sortudo");
        t(sorte, EN, null, "luck", "lucky");
        t(sorte, ES, null, "suerte");

        // ---------------- Tamanho e física ----------------
        Intencao gigante = def("gigante", true, (p, d) -> tamanho(p, d.ligar() ? d.valor(5) : 1));
        t(gigante, PT, null, "gigante", "enorme", "grande", "crescer", "tita", "titan", "gigantesco");
        t(gigante, EN, null, "giant", "huge", "grow", "big", "bigger", "titan");
        t(gigante, ES, null, "gigante", "enorme", "crecer", "grande", "titan");
        Intencao pequeno = def("pequeno", true, (p, d) -> tamanho(p, d.ligar() ? 0.25 : 1));
        t(pequeno, PT, null, "pequeno", "mini", "minusculo", "encolher", "formiga", "diminuir", "pequenininho");
        t(pequeno, EN, null, "small", "tiny", "shrink", "smaller", "ant");
        t(pequeno, ES, null, "pequeno", "diminuto", "encoger", "mini", "hormiga");
        Intencao altura = def("altura", true, Desejos::altura);
        t(altura, PT, null, "altura", "mais alto", "mais alta", "mais baixo", "mais baixa", "aumentar altura",
                "diminuir altura", "ficar alto", "ficar alta", "ficar baixo", "ficar baixa", "minha altura", "mudar altura",
                "esticar", "mais comprido");
        t(altura, PT, false, "altura normal", "altura original", "voltar altura");
        t(altura, EN, null, "height", "taller", "shorter", "make me taller", "make me shorter", "my height");
        t(altura, EN, false, "normal height", "reset height");
        t(altura, ES, null, "altura", "mas alto", "mas alta", "mas bajo", "mas baja", "mi altura");
        t(altura, ES, false, "altura normal");
        Intencao tamanho = def("tamanho", false, (p, d) -> tamanho(p, d.valor(1)));
        t(tamanho, PT, null, "tamanho", "tamanho normal", "voltar tamanho", "tamanho original");
        t(tamanho, EN, null, "size", "normal size", "reset size");
        t(tamanho, ES, null, "tamano", "tamano normal");
        Intencao semGrav = def("sem_gravidade", false, (p, d) -> gravidade(p, d, 0.005, "gravidade_lua"));
        t(semGrav, PT, null, "sem gravidade", "gravidade zero", "zero gravidade", "lua", "gravidade lunar", "flutuar",
                "baixa gravidade", "gravidade baixa", "tirar gravidade", "desligar gravidade", "desativar gravidade", "sem peso");
        t(semGrav, EN, null, "no gravity", "zero gravity", "low gravity", "moon", "float", "disable gravity");
        t(semGrav, ES, null, "sin gravedad", "gravedad cero", "baja gravedad", "luna", "flotar", "quitar gravedad");
        Intencao superGrav = def("super_gravidade", false, (p, d) -> gravidade(p, d, 0.3, "gravidade_forte"));
        t(superGrav, PT, null, "super gravidade", "gravidade alta", "gravidade forte", "pesado", "mais gravidade");
        t(superGrav, EN, null, "high gravity", "super gravity", "heavy", "strong gravity");
        t(superGrav, ES, null, "super gravedad", "gravedad alta", "pesado");
        Intencao gravNormal = def("gravidade_normal", false, (p, d) -> gravidade(p, d, 0.08, "gravidade_normal"));
        t(gravNormal, PT, null, "gravidade normal", "voltar gravidade", "gravidade");
        t(gravNormal, EN, null, "normal gravity", "gravity", "reset gravity");
        t(gravNormal, ES, null, "gravedad normal", "gravedad");

        // ---------------- Números gigantes: vida, alcance, dano, hitbox ----------------
        Intencao vida = def("vida_max", true, Desejos::vida);
        t(vida, PT, null, "vida maxima", "mais vida", "mais coracao", "coracao", "vida extra", "coracao extra");
        t(vida, EN, null, "max health", "more health", "extra health", "more hearts", "hearts", "max hp", "health boost");
        t(vida, ES, null, "vida maxima", "mas vida", "corazones", "mas corazones", "vida extra");
        t(vida, PT, false, "vida normal", "coracao normal");
        t(vida, EN, false, "normal health", "reset health");
        t(vida, ES, false, "vida normal");
        Intencao alcance = def("alcance", true, Desejos::alcance);
        t(alcance, PT, null, "alcance", "braco longo", "alcance longo", "pegar longe", "alcance maior", "longe", "reach");
        t(alcance, EN, null, "reach", "range", "long reach", "long arms", "attack range", "reach distance");
        t(alcance, ES, null, "alcance", "brazo largo", "rango");
        t(alcance, PT, false, "alcance normal");
        t(alcance, EN, false, "normal reach", "reset reach");
        t(alcance, ES, false, "alcance normal");
        Intencao dano = def("dano", true, Desejos::dano);
        t(dano, PT, null, "dano", "dano item", "dano arma", "dano espada", "ataque", "poder ataque");
        t(dano, EN, null, "damage", "attack damage", "weapon damage", "sword damage", "attack");
        t(dano, ES, null, "dano", "dano arma", "ataque");
        t(dano, PT, false, "dano normal");
        t(dano, EN, false, "normal damage", "reset damage");
        t(dano, ES, false, "dano normal");
        Intencao hitbox = def("hitbox", true, Desejos::hitbox);
        t(hitbox, PT, null, "hitbox", "hit box", "caixa colisao", "area acerto");
        t(hitbox, EN, null, "hitbox", "hit box", "bounding box", "collision box");
        t(hitbox, ES, null, "hitbox", "caja colision", "caja golpe");

        // ---------------- Atravessar paredes ----------------
        Intencao atravessar = def("atravessar", true, Desejos::atravessar);
        t(atravessar, PT, null, "atravessar parede", "atravessar", "fantasma", "modo fantasma", "noclip", "passar parede",
                "atravessar bloco");
        t(atravessar, EN, null, "noclip", "no clip", "walk through walls", "phase", "phasing", "ghost mode", "ghost");
        t(atravessar, ES, null, "atravesar paredes", "modo fantasma", "atravesar", "fantasma");

        // ---------------- Resistência ----------------
        Intencao resist = def("resistencia", true, Desejos::resistencia);
        t(resist, PT, null, "resistencia", "resistente", "defesa", "resistencia dano", "reducao dano");
        t(resist, EN, null, "resistance", "defense", "damage resistance", "damage reduction");
        t(resist, ES, null, "resistencia", "defensa", "resistente");
        t(resist, PT, false, "resistencia normal");
        t(resist, EN, false, "normal resistance", "reset resistance");
        t(resist, ES, false, "resistencia normal");

        // ---------------- Alma ----------------
        Intencao alma = def("alma", false, Desejos::alma);
        t(alma, PT, true, "remover alma", "tirar alma", "arrancar alma", "roubar alma", "sem alma", "alma", "extrair alma",
                "remove alma");
        t(alma, EN, true, "remove soul", "steal soul", "rip soul", "take soul", "soulless", "soul");
        t(alma, ES, true, "quitar alma", "arrancar alma", "robar alma", "sin alma", "alma", "remueve alma", "remover alma");
        t(alma, PT, false, "devolver alma", "restaurar alma", "dar alma", "devolve alma", "alma de volta");
        t(alma, EN, false, "return soul", "restore soul", "give soul back", "give back soul");
        t(alma, ES, false, "devolver alma", "devuelve alma", "restaurar alma", "dar alma");

        // ---------------- Ar ----------------
        Intencao ar = def("ar", false, Desejos::ar);
        t(ar, PT, true, "tirar ar", "remover ar", "sem ar", "sufocar", "asfixiar", "roubar ar", "afogar");
        t(ar, EN, true, "remove air", "take air", "suffocate", "no air", "steal air", "choke", "drown");
        t(ar, ES, true, "quitar aire", "sin aire", "asfixiar", "sofocar", "robar aire", "ahogar");
        t(ar, PT, false, "devolver ar", "restaurar ar", "dar ar", "ar de volta");
        t(ar, EN, false, "return air", "restore air", "give air", "give back air");
        t(ar, ES, false, "devolver aire", "devuelve aire", "restaurar aire", "dar aire");
        Intencao vento = def("vento", false, (p, d) -> vento(p, d, 0));
        t(vento, PT, null, "vento", "rajada", "rajada vento", "empurrar", "repelir", "afastar", "ventania", "sopro");
        t(vento, EN, null, "wind", "gust", "push", "push away", "repel", "blast");
        t(vento, ES, null, "viento", "rafaga", "empujar", "repeler", "alejar");
        Intencao puxar = def("puxar", false, (p, d) -> vento(p, d, 1));
        t(puxar, PT, null, "puxar", "atrair", "aspirar", "sugar", "vacuo", "puxar tudo");
        t(puxar, EN, null, "pull", "attract", "vacuum", "suck", "pull in");
        t(puxar, ES, null, "atraer", "jalar", "aspirar", "succionar", "vacio aire");
        Intencao tornado = def("tornado", false, (p, d) -> vento(p, d, 2));
        t(tornado, PT, null, "tornado", "furacao", "redemoinho", "ciclone", "tufao");
        t(tornado, EN, null, "tornado", "hurricane", "cyclone", "whirlwind", "twister");
        t(tornado, ES, null, "tornado", "huracan", "remolino", "ciclon");
        Intencao gravInv = def("gravidade_invertida", false, (p, d) -> gravidade(p, d, -0.08, "gravidade_invertida"));
        t(gravInv, PT, null, "gravidade invertida", "inverter gravidade", "gravidade contrario", "cair pra cima", "gravidade negativa");
        t(gravInv, EN, null, "inverted gravity", "reverse gravity", "invert gravity", "fall up", "negative gravity");
        t(gravInv, ES, null, "gravedad invertida", "invertir gravedad", "invierte gravedad", "caer hacia arriba", "gravedad negativa");

        // ---------------- Apagamento existencial ----------------
        Intencao apagar = def("apagar", false, Desejos::apagar);
        t(apagar, PT, null, "apagar", "apagar existencia", "deletar", "apagamento existencial", "erradicar", "obliterar",
                "apagar da existencia", "eliminar existencia");
        t(apagar, EN, null, "erase", "delete", "obliterate", "erase from existence", "remove from existence", "existential erasure");
        t(apagar, ES, null, "borrar", "borrar existencia", "obliterar", "eliminar existencia", "borrar de la existencia");
        Intencao restaurar = def("restaurar", false, Desejos::restaurar);
        t(restaurar, PT, null, "restaurar", "desapagar", "trazer de volta", "ressuscitar", "reviver", "devolver existencia");
        t(restaurar, EN, null, "restore", "unerase", "bring back", "revive", "resurrect");
        t(restaurar, ES, null, "restaurar", "revivir", "resucitar", "traer de vuelta");

        // ---------------- Dimensões ----------------
        Intencao vazio = def("vazio", false, (p, d) -> { if (Dimensoes.ir(p, Dimensoes.VAZIO, false)) ok(p, "bem_vindo_vazio"); });
        t(vazio, PT, null, "vazio", "vazio absoluto", "limbo", "dimensao vazio");
        t(vazio, EN, null, "void", "the void", "limbo", "void dimension");
        t(vazio, ES, null, "vacio", "el vacio", "limbo");
        Intencao ceuDim = def("ceu_dim", false, (p, d) -> { if (Dimensoes.ir(p, Dimensoes.CEU, false)) ok(p, "bem_vindo_ceu"); });
        t(ceuDim, PT, null, "reino celestial", "dimensao celestial", "celestial", "ilhas flutuantes");
        t(ceuDim, EN, null, "sky realm", "celestial realm", "celestial", "floating islands", "sky dimension");
        t(ceuDim, ES, null, "reino celestial", "dimension celestial", "celestial", "islas flotantes");
        Intencao ana = def("ana", false, (p, d) -> Hiperespaco.mover(p, 4, 1));
        t(ana, PT, null, "ana", "w mais", "avancar w", "subir w", "proxima camada");
        t(ana, EN, null, "ana", "next layer", "w plus");
        t(ana, ES, null, "ana", "siguiente capa");
        Intencao kata = def("kata", false, (p, d) -> Hiperespaco.mover(p, 4, -1));
        t(kata, PT, null, "kata", "w menos", "voltar w", "descer w", "camada anterior");
        t(kata, EN, null, "kata", "previous layer", "w minus");
        t(kata, ES, null, "kata", "capa anterior");
        Intencao fatias = def("fatias", false, (p, d) -> Dimensoes.irW(p, d.numero(1)));
        t(fatias, PT, null, "mundo paralelo", "mundos paralelos", "fatia do mundo", "ir para o mundo paralelo");
        t(fatias, EN, null, "parallel world", "parallel worlds", "world slice");
        t(fatias, ES, null, "mundo paralelo", "mundos paralelos");
        Intencao quarta = def("quarta", false, Hiperespaco::comando);
        t(quarta, PT, null, "quarta dimensao", "4d", "dimensao w", "eixo w", "w", "camada");
        t(quarta, EN, null, "fourth dimension", "4d", "w axis", "w", "4th dimension", "layer");
        t(quarta, ES, null, "cuarta dimension", "4d", "eje w", "w", "capa");
        Intencao criarDim = def("criar_dim", false, Desejos::criarDimensao);
        t(criarDim, PT, null, "criar dimensao", "nova dimensao", "criar mundo", "gerar dimensao");
        t(criarDim, EN, null, "create dimension", "new dimension", "create world", "make dimension");
        t(criarDim, ES, null, "crear dimension", "nueva dimension", "crear mundo");
        Intencao destruirDim = def("destruir_dim", false, Desejos::destruirDimensao);
        t(destruirDim, PT, null, "destruir dimensao", "destruir nether", "destruir end", "destruir mundo", "aniquilar dimensao",
                "apagar dimensao", "destruir esta dimensao", "destruir vazio", "destruir celestial");
        t(destruirDim, EN, null, "destroy dimension", "destroy nether", "destroy end", "annihilate dimension", "delete dimension",
                "destroy this dimension");
        t(destruirDim, ES, null, "destruir dimension", "destruir nether", "destruir end", "aniquilar dimension", "borrar dimension");
        Intencao recriarDim = def("recriar_dim", false, Desejos::recriarDimensao);
        t(recriarDim, PT, null, "recriar dimensao", "recriar nether", "recriar end", "reconstruir dimensao", "restaurar dimensao",
                "recriar", "restaurar nether", "restaurar end");
        t(recriarDim, EN, null, "recreate dimension", "rebuild dimension", "restore dimension", "recreate nether", "recreate end");
        t(recriarDim, ES, null, "recrear dimension", "restaurar dimension", "reconstruir dimension");
        Intencao confirmar = def("confirmar", false, Desejos::confirmar);
        t(confirmar, PT, null, "confirmar", "confirmo", "sim destruir", "tenho certeza", "pode destruir");
        t(confirmar, EN, null, "confirm", "yes destroy", "im sure", "i am sure");
        t(confirmar, ES, null, "confirmar", "confirmo", "si destruir", "estoy seguro");
        Intencao limparRegras = def("limpar_regras", false, Desejos::limparRegras);
        t(limparRegras, PT, null, "limpar regra", "remover regra", "restaurar regra", "regra normal", "apagar regra", "sem regra");
        t(limparRegras, EN, null, "clear rules", "remove rules", "reset rules", "normal rules");
        t(limparRegras, ES, null, "limpiar reglas", "quitar reglas", "borrar reglas");

        // ---------------- Modos de jogo ----------------
        Intencao criativo = def("criativo", true, (p, d) -> modo(p, d.ligar() ? GameType.CREATIVE : GameType.SURVIVAL));
        t(criativo, PT, null, "criativo", "modo criativo", "gm1");
        t(criativo, EN, null, "creative", "creative mode", "gm1");
        t(criativo, ES, null, "creativo", "modo creativo");
        Intencao sobrev = def("sobrevivencia", true, (p, d) -> modo(p, d.ligar() ? GameType.SURVIVAL : GameType.CREATIVE));
        t(sobrev, PT, null, "sobrevivencia", "modo sobrevivencia", "sobreviver", "gm0");
        t(sobrev, EN, null, "survival", "survival mode", "survive", "gm0");
        t(sobrev, ES, null, "supervivencia", "modo supervivencia", "sobrevivir");
        Intencao espect = def("espectador", true, (p, d) -> modo(p, d.ligar() ? GameType.SPECTATOR : GameType.SURVIVAL));
        t(espect, PT, null, "espectador", "modo espectador", "gm3");
        t(espect, EN, null, "spectator", "spectator mode", "gm3");
        t(espect, ES, null, "espectador", "modo espectador");
        Intencao avent = def("aventura", true, (p, d) -> modo(p, d.ligar() ? GameType.ADVENTURE : GameType.SURVIVAL));
        t(avent, PT, null, "aventura", "modo aventura", "gm2");
        t(avent, EN, null, "adventure", "adventure mode", "gm2");
        t(avent, ES, null, "aventura", "modo aventura");

        // ---------------- Hora do dia ----------------
        Intencao dia = def("dia", false, (p, d) -> hora(p, 1000L, "dia"));
        t(dia, PT, null, "dia", "manha", "amanhecer", "de dia", "faca-se a luz", "faca se luz", "clarear");
        t(dia, EN, null, "day", "daytime", "morning", "sunrise", "let there be light");
        t(dia, ES, null, "dia", "manana", "amanecer", "de dia", "hagase la luz");
        Intencao meioDia = def("meio_dia", false, (p, d) -> hora(p, 6000L, "meio_dia"));
        t(meioDia, PT, null, "meio dia", "meio-dia", "meiodia");
        t(meioDia, EN, null, "noon", "midday");
        t(meioDia, ES, null, "mediodia", "medio dia");
        Intencao tarde = def("tarde", false, (p, d) -> hora(p, 12000L, "tarde"));
        t(tarde, PT, null, "tarde", "entardecer", "por-do-sol", "fim de tarde");
        t(tarde, EN, null, "sunset", "evening", "afternoon", "dusk");
        t(tarde, ES, null, "tarde", "atardecer", "puesta sol");
        Intencao noite = def("noite", false, (p, d) -> hora(p, 13000L, "noite"));
        t(noite, PT, null, "noite", "anoitecer", "escurecer", "de noite");
        t(noite, EN, null, "night", "nighttime", "make it night");
        t(noite, ES, null, "noche", "anochecer", "de noche");
        Intencao meiaNoite = def("meia_noite", false, (p, d) -> hora(p, 18000L, "meia_noite"));
        t(meiaNoite, PT, null, "meia noite", "meia-noite");
        t(meiaNoite, EN, null, "midnight");
        t(meiaNoite, ES, null, "medianoche", "media noche");

        // ---------------- Parar o tempo (de verdade) ----------------
        Intencao pararTempo = def("parar_tempo", false, (p, d) -> TempoParado.parar(p));
        t(pararTempo, PT, null, "parar tempo", "congelar tempo", "tempo parado", "pausar tempo", "parar mundo",
                "congelar mundo", "za warudo", "toki yo tomare", "parar o tempo");
        t(pararTempo, EN, null, "stop time", "time stop", "freeze time", "pause time", "freeze the world", "za warudo");
        t(pararTempo, ES, null, "parar tiempo", "detener tiempo", "congelar tiempo", "pausar tiempo", "tiempo detenido");
        Intencao voltarTempo = def("voltar_tempo", false, Desejos::voltarTempo);
        t(voltarTempo, PT, null, "voltar tempo", "descongelar tempo", "tempo normal", "liberar tempo", "continuar tempo",
                "despausar tempo", "tempo volta", "tempo voltar", "descongelar mundo");
        t(voltarTempo, EN, null, "resume time", "unfreeze time", "unpause time", "time resume", "start time", "time flows",
                "time moves");
        t(voltarTempo, ES, null, "reanudar tiempo", "descongelar tiempo", "continuar tiempo", "volver tiempo", "tiempo normal");
        Intencao cicloParar = def("ciclo_parar", false, (p, d) -> cicloDia(p, false));
        t(cicloParar, PT, null, "dia eterno", "noite eterna", "parar ciclo dia", "congelar dia", "parar relogio", "parar sol");
        t(cicloParar, EN, null, "eternal day", "eternal night", "stop daylight cycle", "freeze daylight", "stop the sun");
        t(cicloParar, ES, null, "dia eterno", "noche eterna", "parar ciclo dia", "detener sol");
        Intencao cicloVoltar = def("ciclo_voltar", false, (p, d) -> cicloDia(p, true));
        t(cicloVoltar, PT, null, "voltar ciclo dia", "ciclo dia normal", "ciclo do dia");
        t(cicloVoltar, EN, null, "resume daylight cycle", "daylight cycle", "normal daylight");
        t(cicloVoltar, ES, null, "ciclo dia normal", "volver ciclo dia");

        // ---------------- Clima ----------------
        Intencao sol = def("sol", false, (p, d) -> clima(p, false, false, "sol"));
        t(sol, PT, null, "sol", "ceu limpo", "tempo bom", "limpar clima", "limpar ceu", "parar chuva", "sem chuva",
                "tempo limpo", "ensolarado");
        t(sol, EN, null, "clear weather", "sun", "sunny", "clear sky", "stop rain", "no rain", "clear skies");
        t(sol, ES, null, "sol", "despejado", "cielo despejado", "parar lluvia", "sin lluvia", "buen tiempo", "soleado");
        Intencao chuva = def("chuva", true, (p, d) -> {
            if (d.ligar()) clima(p, true, false, "chuva");
            else clima(p, false, false, "chuva_para");
        });
        t(chuva, PT, null, "chuva", "chover", "chuvoso");
        t(chuva, EN, null, "rain", "rainy", "raining");
        t(chuva, ES, null, "lluvia", "llover", "lluvioso", "llueva");
        Intencao tempestade = def("tempestade", true, (p, d) -> {
            if (d.ligar()) clima(p, true, true, "tempestade");
            else clima(p, false, false, "tempestade_para");
        });
        t(tempestade, PT, null, "tempestade", "trovao", "trovoada", "temporal");
        t(tempestade, EN, null, "storm", "thunder", "thunderstorm");
        t(tempestade, ES, null, "tormenta", "trueno", "tempestad");

        // ---------------- Dificuldade e regras ----------------
        Intencao pacif = def("pacifico", false, (p, d) -> {
            if (alvoDeComportamento(d)) comportamento(p, d, Comportamentos.Tipo.PACIFICO);
            else dificuldade(p, Difficulty.PEACEFUL);
        });
        t(pacif, PT, null, "pacifico", "sem monstro", "modo pacifico", "dificuldade pacifica");
        t(pacif, EN, null, "peaceful", "no monsters", "peaceful mode");
        t(pacif, ES, null, "pacifico", "sin monstruos", "modo pacifico");
        Intencao facil = def("facil", false, (p, d) -> dificuldade(p, Difficulty.EASY));
        t(facil, PT, null, "facil", "dificuldade facil");
        t(facil, EN, null, "easy", "easy mode");
        t(facil, ES, null, "facil", "dificultad facil");
        Intencao normalDif = def("normal_dif", false, (p, d) -> dificuldade(p, Difficulty.NORMAL));
        t(normalDif, PT, null, "dificuldade normal", "dificuldade media");
        t(normalDif, EN, null, "normal difficulty", "normal mode");
        t(normalDif, ES, null, "dificultad normal");
        Intencao dificil = def("dificil", false, (p, d) -> dificuldade(p, Difficulty.HARD));
        t(dificil, PT, null, "dificil", "dificuldade dificil", "modo dificil", "hardcore");
        t(dificil, EN, null, "hard", "hard mode", "hardcore");
        t(dificil, ES, null, "dificil", "modo dificil");
        Intencao keep = def("manter_inv", true, (p, d) -> regra(p, GameRules.RULE_KEEPINVENTORY, d.ligar(), "regra_manter_inventario"));
        t(keep, PT, null, "manter inventario", "keep inventory", "keepinventory", "manter item");
        t(keep, EN, null, "keep inventory", "keepinventory", "keep items");
        t(keep, ES, null, "mantener inventario", "mantener objetos");
        t(keep, PT, true, "nao perder item", "nao perder inventario");
        t(keep, ES, true, "no perder objetos", "no perder inventario");
        Intencao lenta = def("camera_lenta", false, (p, d) -> comando(p, "tick rate 5"));
        t(lenta, PT, null, "camera lenta", "jogo lento", "tempo lento", "camara lenta");
        t(lenta, EN, null, "slow motion", "slow mo", "slow game");
        t(lenta, ES, null, "camara lenta", "juego lento");
        Intencao acelerar = def("acelerar", false, (p, d) -> comando(p, "tick rate " + Math.max(1, Math.min(d.numero(100), 1000))));
        t(acelerar, PT, null, "acelerar jogo", "acelerar tempo", "jogo rapido", "tempo rapido", "acelerar");
        t(acelerar, EN, null, "speed up game", "fast forward", "speed up time", "faster game", "accelerate");
        t(acelerar, ES, null, "acelerar juego", "acelerar tiempo", "juego rapido", "acelerar");
        Intencao tickNormal = def("tick_normal", false, (p, d) -> comando(p, "tick rate 20"));
        t(tickNormal, PT, null, "jogo normal", "tick normal", "velocidade jogo normal");
        t(tickNormal, EN, null, "normal speed", "normal game speed", "normal tick");
        t(tickNormal, ES, null, "juego normal");

        // ---------------- Viagem (antes do teletransporte) ----------------
        Intencao nether = def("nether", false, (p, d) -> irNether(p));
        t(nether, PT, null, "nether", "inferno", "dimensao nether");
        t(nether, EN, null, "nether", "hell");
        t(nether, ES, null, "nether", "infierno");
        Intencao end = def("end", false, (p, d) -> irEnd(p));
        t(end, PT, null, "end", "the end", "fim", "dimensao end");
        t(end, EN, null, "end", "the end");
        t(end, ES, null, "end", "el fin");
        Intencao overworld = def("overworld", false, (p, d) -> irOverworld(p));
        t(overworld, PT, null, "overworld", "mundo normal", "mundo principal", "voltar mundo", "mundo real",
                "sair nether", "tira nether", "tirar nether", "sair end", "tira end", "tirar end");
        t(overworld, EN, null, "overworld", "normal world", "main world", "leave nether", "leave end", "back to world");
        t(overworld, ES, null, "mundo normal", "mundo principal", "salir nether", "salir end");
        Intencao spawn = def("spawn", false, (p, d) -> irSpawn(p));
        t(spawn, PT, null, "spawn", "ponto inicial", "inicio", "voltar spawn");
        t(spawn, EN, null, "spawn", "world spawn", "spawn point");
        t(spawn, ES, null, "spawn", "punto inicio", "inicio");
        Intencao casa = def("casa", false, (p, d) -> irCasa(p));
        t(casa, PT, null, "casa", "lar", "voltar casa", "ponto respawn", "home");
        t(casa, EN, null, "home", "go home", "house");
        t(casa, ES, null, "casa", "hogar", "volver casa");
        Intencao subir = def("subir", false, (p, d) -> subir(p));
        t(subir, PT, null, "subir", "superficie", "topo", "cima", "sair caverna", "ceu");
        t(subir, EN, null, "surface", "climb", "top", "sky", "get out of cave");
        t(subir, ES, null, "subir", "superficie", "arriba", "cielo");
        Intencao tp = def("teleportar", false, Desejos::teleportar);
        t(tp, PT, null, "teleportar", "teleporte", "teletransportar", "teletransporte", "tp", "ir ali", "teleporta", "la", "ali");
        t(tp, EN, null, "teleport", "tp", "teleport there", "go there", "warp", "blink", "there");
        t(tp, ES, null, "teletransportar", "teletransporte", "tp", "ir alli", "alli", "alla");
        Intencao plat = def("plataforma", false, Desejos::plataforma);
        t(plat, PT, null, "plataforma", "chao", "criar chao", "ponte", "piso");
        t(plat, EN, null, "platform", "floor", "bridge");
        t(plat, ES, null, "plataforma", "suelo", "piso", "puente");

        // ---------------- Poderes divinos ----------------
        Intencao raio = def("raio", false, (p, d) -> raios(p, d.numero(1)));
        t(raio, PT, null, "raio", "relampago", "castigo divino", "fulminar", "raio ali");
        t(raio, EN, null, "lightning", "thunderbolt", "smite", "lightning bolt", "strike");
        t(raio, ES, null, "rayo", "relampago", "fulminar");
        Intencao explosao = def("explosao", false, (p, d) -> explosao(p, d.numero(6)));
        t(explosao, PT, null, "explosao", "explodir", "boom", "bomba", "kaboom", "explode", "detonar");
        t(explosao, EN, null, "explosion", "explode", "boom", "bomb", "blow up", "kaboom", "nuke");
        t(explosao, ES, null, "explosion", "explotar", "bomba", "boom");
        Intencao tnt = def("chuva_tnt", false, (p, d) -> chuvaDeTnt(p, d.numero(20)));
        t(tnt, PT, null, "chuva tnt", "bombardeio", "apocalipse", "chuva fogo", "bombardear");
        t(tnt, EN, null, "tnt rain", "rain tnt", "bombard", "apocalypse");
        t(tnt, ES, null, "lluvia tnt", "bombardeo", "apocalipsis");
        Intencao julg = def("julgamento", false, (p, d) -> julgamento(p, d.numero(64)));
        t(julg, PT, null, "matar monstro", "julgamento", "julgamento divino", "matar mob", "matar inimigo", "matar hostil",
                "exterminar monstro", "limpar monstro", "eliminar monstro", "mata monstro", "mate monstro", "mata mob");
        t(julg, EN, null, "kill monsters", "kill mobs", "kill hostiles", "kill enemies", "divine judgment", "judgment");
        t(julg, ES, null, "matar monstruos", "juicio", "juicio divino", "matar enemigos", "matar mobs");
        Intencao matarTudo = def("matar_tudo", false, (p, d) -> matarTudo(p, d.numero(64)));
        t(matarTudo, PT, null, "matar tudo", "matar todo", "destruir tudo", "exterminar tudo", "genocidio", "matar geral",
                "eliminar tudo", "mata tudo", "mate tudo", "mata todo");
        t(matarTudo, EN, null, "kill everything", "kill all", "kill everyone", "destroy everything", "genocide");
        t(matarTudo, ES, null, "matar todo", "matar todos", "destruir todo", "matar a todos");

        // ---------------- Item na mão ----------------
        Intencao inq = def("inquebravel", false, Desejos::inquebravel);
        t(inq, PT, null, "inquebravel", "indestrutivel", "nunca quebrar", "item inquebravel");
        t(inq, EN, null, "unbreakable", "indestructible", "never break");
        t(inq, ES, null, "irrompible", "indestructible");
        Intencao encantar = def("encantar", false, Desejos::encantarMao);
        t(encantar, PT, null, "encantar", "encantar tudo", "encantamento", "encantar item", "encanta", "encantar supremo",
                "encantamento supremo", "encantar maximo");
        t(encantar, EN, null, "enchant", "enchant all", "enchant item", "enchantment", "max enchant", "supreme enchant");
        t(encantar, ES, null, "encantar", "encantar todo", "encantamiento", "hechizar");
        Intencao dup = def("duplicar", false, Desejos::duplicar);
        t(dup, PT, null, "duplicar", "clonar", "copiar", "duplica", "clonar item", "dobrar item");
        t(dup, EN, null, "duplicate", "clone", "copy", "dupe");
        t(dup, ES, null, "duplicar", "clonar", "copiar");
        Intencao encher = def("encher", false, Desejos::encher);
        t(encher, PT, null, "encher", "encher stack", "completar stack", "mais desse", "stack cheio", "encher pilha");
        t(encher, EN, null, "fill stack", "full stack", "max stack", "more of this");
        t(encher, ES, null, "llenar", "llenar pila", "pila llena");
        Intencao limparInv = def("limpar_inv", false, Desejos::limparInventario);
        t(limparInv, PT, null, "limpar inventario", "esvaziar inventario", "limpar mochila", "apagar inventario", "clear", "limpar inv");
        t(limparInv, EN, null, "clear inventory", "empty inventory", "clear", "wipe inventory");
        t(limparInv, ES, null, "limpiar inventario", "vaciar inventario", "borrar inventario");

        // ---------------- Outros ----------------
        Intencao diag = def("diagnostico", false, Desejos::diagnostico);
        t(diag, PT, null, "diagnostico", "diagnosticar", "debug", "testar mod", "o que nao funciona", "verificar mod");
        t(diag, EN, null, "diagnostic", "diagnostics", "debug", "diagnose", "test mod", "check mod");
        t(diag, ES, null, "diagnostico", "depurar", "probar mod", "revisar mod");
        Intencao status = def("status", false, Desejos::status);
        t(status, PT, null, "status", "meus poderes", "estado", "quem sou eu", "meu status");
        t(status, EN, null, "status", "my powers", "stats", "who am i");
        t(status, ES, null, "estado", "mis poderes", "quien soy");
        Intencao desativar = def("desativar", false, Desejos::abdicar);
        t(desativar, PT, null, "desativar onipotencia", "abdicar", "virar mortal", "deixar ser onipotente", "perder poder",
                "renunciar", "remover onipotencia", "tirar onipotencia", "nao onipotente", "sair onipotencia",
                "deixar onipotencia", "desligar onipotencia");
        t(desativar, EN, null, "disable omnipotence", "abdicate", "renounce", "give up omnipotence", "lose powers",
                "quit omnipotence", "not omnipotent");
        t(desativar, ES, null, "desactivar omnipotencia", "abdicar", "renunciar", "dejar omnipotencia", "perder poderes",
                "no omnipotente", "parar omnipotente");
        Intencao versao = def("versao", false, (p, d) -> ok(p, "versao", Onipotencia.VERSAO));
        t(versao, PT, null, "versao", "versao mod", "qual versao");
        t(versao, EN, null, "version", "mod version", "what version");
        t(versao, ES, null, "version", "version mod", "que version");
        Intencao ajuda = def("ajuda", false, Desejos::ajuda);
        t(ajuda, PT, null, "ajuda", "help", "comando", "lista", "posso fazer", "como funciona", "socorro", "o que posso pedir");
        t(ajuda, EN, null, "help", "commands", "list", "how does it work", "what can i ask");
        t(ajuda, ES, null, "ayuda", "comandos", "lista", "como funciona", "que puedo pedir");

        // Frases mais longas têm prioridade ("voar mais rápido" antes de "voar")
        GATILHOS.sort(Comparator.comparingInt((Gatilho g) -> -g.tokens().size()));

        // Palavras que decidem sozinhas o que é o pedido (qualquer frase com elas vai direto para a intenção).
        // Frases com espaço ("buraco negro") valem como frase inteira.
        // o filho de Azathoth antes do pai ("invocar o filho de Azathoth" não é o Azathoth)
        prioridade(def("filho_azathoth", true, FilhoDeAzathoth::comando),
                "filho de azathoth", "filho do azathoth", "filhos de azathoth", "filhos do azathoth", "cria de azathoth",
                "cria do azathoth", "praga de azathoth", "praga do azathoth", "son of azathoth", "azathoth s son", "azathoths son",
                "spawn of azathoth", "child of azathoth", "hijo de azathoth", "hijos de azathoth", "cria de azatoth",
                "filho de azatoth", "filho do azatoth", "son of azatoth", "hijo de azatoth");
        // os chefes cósmicos (antes de "estrela", "meteoro", "buraco negro", "warden"...)
        prioridade(def("herobrine_cosmico", true, HerobrineCosmicoComando::comando),
                "herobrine cosmico", "herobrines cosmicos", "cosmic herobrine", "cosmic herobrines",
                "entidade cosmica", "entidades cosmicas", "cosmic entity", "cosmic entities", "entidad cosmica");
        prioridade(def("warden_cosmico", true, WardenCosmicoComando::comando),
                "warden cosmico", "wardens cosmicos", "cosmic warden", "cosmic wardens");
        prioridade(def("steve_cosmico", true, ChefeComando::steve),
                "steve cosmico", "steves cosmicos", "cosmic steve", "cosmic steves");
        prioridade(def("notch_cosmico", true, ChefeComando::notch),
                "notch cosmico", "notchs cosmicos", "notches cosmicos", "cosmic notch", "cosmic notches");
        prioridade(def("galinha_cosmica", true, ChefeComando::galinha),
                "galinha cosmica", "galinhas cosmicas", "cosmic chicken", "cosmic chickens", "gallina cosmica", "gallinas cosmicas");
        // raio X antes de "raio" (o raio que cai do céu)
        prioridade(def("xray", true, RaioX::comando),
                "xray", "x-ray", "raio-x", "raiox", "raio x", "raios x", "x ray", "rayos x", "rayo x", "rayos-x", "visao de raio x",
                "vision de rayos x", "xray vision", "x-ray vision");
        prioridade(def("azathoth", true, Azathoth::comando),
                "azathoth", "azatoth", "azathot", "azatot", "deus cego", "deus idiota", "blind idiot god", "dios ciego",
                "sultao demonio", "daemon sultan", "sultan demonio", "caos nuclear", "nuclear chaos");
        prioridade(def("buraco_negro", true, BuracosNegros::comando),
                "buraco negro", "buracos negros", "black hole", "black holes", "agujero negro", "agujeros negros",
                "hoyo negro", "singularidade", "singularity", "singularidad");
        prioridade(def("meteoro", true, Meteoros::comando),
                "meteoro", "meteoros", "meteorito", "meteoritos", "asteroide", "asteroides", "meteor", "meteors",
                "meteorite", "meteorites", "asteroid", "asteroids", "cometa", "cometas", "comet", "comets");
        prioridade(def("telecinese", true, Telecinese::comando),
                "telecinese", "telecinesia", "telequinese", "telequinesia", "telekinesis", "telekinetic", "telequinesis",
                "telekinesia", "psicocinese", "psychokinesis", "psicoquinesis");
        prioridade(def("supernova", true, Supernovas::comando),
                "supernova", "supernovas", "hipernova", "hypernova", "estrela gigante", "estrela enorme", "crie uma estrela",
                "criar uma estrela", "cria uma estrela", "faca uma estrela", "explodir a estrela", "exploda a estrela",
                "explode a estrela", "apagar a estrela", "apague a estrela", "create a star", "giant star", "make a star",
                "explode the star", "erase the star", "crea una estrella", "estrella gigante", "explota la estrella");
        prioridade(def("velocidades", true, Velocidades::comando),
                "mach", "ftl", "supersonico", "supersonica", "supersonic", "hipersonico", "hipersonica", "hypersonic",
                "subsonico", "subsonica", "subsonic", "transonico", "transonica", "transonic", "relativistico",
                "relativistica", "relativistic", "subrelativistico", "imensuravel", "immeasurable", "inmensurable",
                "velocidade da luz", "speed of light", "velocidad de la luz", "mais rapido que a luz", "faster than light",
                "mas rapido que la luz", "velocidade infinita", "infinite speed", "velocidad infinita", "velocidade normal",
                "normal speed", "velocidad normal", "sobre humano", "pico humano", "peak human", "superhuman",
                "lightspeed", "light speed");
        prioridade(def("transcendencia", true, Transcendencia::comando),
                "transcender", "transcenda", "transcende", "transcendeu", "transcendo", "transcendi", "transcendido",
                "transcendida", "transcendidos", "transcendencia", "transcendencias", "transcendental", "transcendentais",
                "transcendente", "transcendentes", "transcend", "transcends", "transcended", "transcendence", "transcendent",
                "trascender", "trascienda", "trasciende", "trascendio", "trascendencia", "trascendente", "trascendental",
                "decreto", "decretos", "decretar", "decrete", "decreta", "decretei", "decree", "decrees",
                "revogar", "revogue", "revoke", "revocar", "revoca",
                "indestrutivel", "indestrutiveis", "indestructible", "indestructibles",
                "inclassificavel", "inclassificaveis", "unclassifiable", "inclasificable", "inclasificables",
                "aniquilador", "aniquiladora", "aniquiladores", "annihilator", "annihilators",
                "dimensao nativa", "native dimension", "dimension nativa", "minha dimensao nativa");
        List<String> hiper = new ArrayList<>(List.of(
                "quarta dimensao", "quinta dimensao", "sexta dimensao", "setima dimensao", "oitava dimensao", "nona dimensao",
                "fourth dimension", "fifth dimension", "sixth dimension", "seventh dimension", "eighth dimension", "ninth dimension",
                "cuarta dimension", "quinta dimension", "sexta dimension", "septima dimension", "octava dimension", "novena dimension",
                "dimensoes superiores", "higher dimensions", "dimensiones superiores", "efeito observador", "observer effect",
                "efecto observador", "eixo w", "eixo v", "w axis", "v axis", "eje w", "eje v",
                "hiperespaco", "hyperspace", "hiperespacio", "girar", "gire", "mergulhar", "mergulhe", "mergulha", "emergir", "emerja",
                "representacao", "representacoes", "representation", "representations", "representacion", "superposicao",
                "superposition", "superposicion", "colapsar", "colapse", "colapsa", "collapse", "elevar", "eleve", "camadas", "replay",
                "reviver", "reviva", "relive", "revivir",
                "3d", "3 dimensoes", "tres dimensoes", "three dimensions", "3 dimensions", "tres dimensiones", "3 dimensiones",
                // 10ª: os axiomas
                "decima dimensao", "tenth dimension", "decima dimension", "axioma", "axiomas", "axiom", "axioms",
                "nao existe", "nao existem", "nao existira", "deixa de existir", "deixam de existir", "volta a existir",
                "voltam a existir", "existe de novo", "existem de novo", "doesnt exist", "dont exist", "does not exist",
                "do not exist", "no longer exists", "no longer exist", "exists again", "no existe", "no existen", "ya no existe",
                "deja de existir", "vuelve a existir", "tempo nao linear", "nonlinear time", "tiempo no lineal", "materia nao colide",
                "materia que nao colide", "matter doesnt collide", "materia no colisiona", "dano cura", "damage heals",
                "hot swap", "hotswap", "recarregar a realidade", "recarregar o jogo", "reload reality", "recargar la realidad",
                // 11ª: fora do mundo
                "decima primeira dimensao", "eleventh dimension", "undecima dimension", "decimoprimera dimension",
                "onceava dimension", "observatorio", "observatory", "pausar a existencia", "pause existence",
                "pausar la existencia", "retomar a existencia", "resume existence", "reanudar la existencia", "duplicar o mundo",
                "duplique o mundo", "duplicate the world", "duplicar el mundo", "versoes do mundo", "world versions",
                "versiones del mundo", "fora do mundo", "outside the world", "fuera del mundo", "sair do mundo", "leave the world",
                "salir del mundo", "saia do mundo", "voltar para o mundo", "voltar ao mundo", "volte para o mundo", "volte ao mundo",
                "back to the world", "return to the world", "volver al mundo", "regresar al mundo",
                // 0ª, 1ª, 2ª (e a volta para a 3ª)
                "primeira dimensao", "segunda dimensao", "terceira dimensao", "first dimension", "second dimension", "third dimension",
                "primera dimension", "segunda dimension", "tercera dimension", "1st dimension", "2nd dimension", "3rd dimension",
                "dimensao zero", "zero dimensao", "dimension zero", "dimension cero", "zeroth dimension", "dimensao nula",
                "flatland", "lineland", "3 dimensao", "3a dimensao", "dimensao 3"));
        for (int n = 0; n <= 2; n++) {
            hiper.addAll(List.of(n + " dimensao", n + "a dimensao", n + "o dimensao", n + "ª dimensao", "dimensao " + n, n + "d",
                    n + "th dimension", "dimension " + n, n + " dimension", n + "a dimension"));
        }
        for (int n = 4; n <= 11; n++) {
            hiper.addAll(List.of(n + " dimensao", n + "a dimensao", n + "o dimensao", n + "ª dimensao", "dimensao " + n, n + "d",
                    n + "th dimension", "dimension " + n, n + " dimension", n + "a dimension"));
        }
        // 11ª: "versão 2 real", "version 3 real on reopen"
        hiper.addAll(List.of("versoes", "escolher a versao", "escolho a versao", "tornar real a versao", "torne real a versao",
                "versao real", "choose version", "choose the version", "make version", "elegir la version", "elige la version"));
        for (int n = 1; n <= 30; n++) hiper.addAll(List.of("versao " + n, "version " + n));
        prioridade(def("hiperespaco", true, Hiperespaco::comando), hiper.toArray(new String[0]));
        prioridade(def("leis", false, Leis::comando),
                "fogo nao queima", "fogo queima", "fogo cura", "fogo nao cura", "lava nao queima", "lava queima", "lava cura",
                "agua queima", "agua nao queima", "agua cura", "chuva queima", "chuva nao queima",
                "fire doesnt burn", "fire does not burn", "fire burns", "fire heals", "lava doesnt burn", "lava does not burn",
                "lava burns", "water burns", "water heals", "rain burns",
                "fuego no quema", "fuego quema", "fuego cura", "lava no quema", "agua quema", "lluvia quema",
                "nao pode ser bebido", "nao pode ser bebida", "nao pode ser comido", "nao pode ser comida", "nao pode ser usado",
                "nao pode ser usada", "nao podem ser usados", "nao podem ser usadas", "nao podem ser bebidas", "nao podem ser comidas",
                "ninguem pode beber", "ninguem pode comer", "ninguem pode usar", "pode ser bebido de novo", "proibir", "proiba",
                "proibido", "proibida", "proibidos", "liberar o leite", "cannot be drunk", "cant be drunk", "cannot be eaten",
                "cant be eaten", "cannot be used", "nobody can drink", "nobody can eat", "forbid", "forbidden", "no se puede beber",
                "no se puede comer", "no se puede usar", "nadie puede beber", "nadie puede comer", "prohibir", "prohibido",
                "explosoes nao quebram", "explosao nao quebra", "explosoes nao destroem", "explosoes quebram", "explosions dont break",
                "explosions do not break", "las explosiones no rompen", "explosiones no rompen",
                "queda nao machuca", "sem dano de queda", "dano de queda", "no fall damage", "fall damage", "sin dano de caida",
                "dano de caida", "mobs nao atacam", "nenhum mob ataca", "mobs pacificos", "todos os mobs atacam", "mobs furiosos",
                "mobs atacam", "mobs dont attack", "no mob attacks", "all mobs attack", "los mobs no atacan", "ningun mob ataca",
                "todos los mobs atacan", "leis do mundo", "regras do mundo", "leis normais", "restaurar as leis", "restaure as leis",
                "world laws", "world rules", "leyes del mundo", "reglas del mundo", "leyes normales");
        prioridade(def("gravidade_global", false, Leis::gravidadeGlobal),
                "gravidade global", "gravidade do mundo", "gravidade mundial", "gravidade a meu favor", "gravidade ao meu favor",
                "gravidade em minha direcao", "gravidade na minha direcao", "gravidade para mim", "gravidade me favorece",
                "gravidade puxa para mim", "gravidade longe de mim", "gravidade empurra", "gravidade de todo mundo", "world gravity",
                "global gravity", "gravity in my favor", "gravity towards me", "gravity away from me", "gravedad global",
                "gravedad del mundo", "gravedad a mi favor", "gravedad hacia mi", "gravedad lejos de mi");
        prioridade(def("tempo_velocidade", false, Leis::velocidadeTempo),
                "velocidade do tempo", "time speed", "velocidad del tiempo", "acelerar o tempo", "acelere o tempo", "acelera o tempo",
                "desacelerar o tempo", "desacelere o tempo", "desacelera o tempo", "tempo mais rapido", "tempo mais lento",
                "tempo mais devagar", "speed up time", "slow down time", "acelerar el tiempo", "ralentizar el tiempo",
                "tiempo mas rapido", "tiempo mas lento");
        prioridade(def("transmutacao", false, Transmutacao::comando),
                "transmutar", "transmute", "transmuta", "transmutem", "transmutacao", "transmutation", "transmutacion", "transformar",
                "transforme", "transforma", "transformem", "transform", "transforms", "converter", "converta", "converte", "convertam",
                "convert", "converts", "convertir", "convierte", "convierta", "vira", "virar", "virem", "viram", "vire", "se torna",
                "se tornar", "se tornam", "se tornem", "becomes", "become", "turn into", "turns into", "into", "se convierte", "se convierten",
                "se vuelve", "se vuelven");
        prioridade(def("duplicar_entidade", false, Transmutacao::duplicar),
                "duplicar", "duplique", "duplica", "dupliquem", "duplicate", "duplicates", "dupe", "duplicacao");
        prioridade(def("controle", true, (p, d) -> Controle.comando(p, d)),
                "controlar", "controle", "controla", "control", "controlling", "controlem", "controlen", "controlo");
        prioridade(def("portal", true, Desejos::portal),
                "portal", "portais", "portales", "portals");
        prioridade(def("raios", true, Desejos::raiosPedido),
                "raios", "relampagos", "trovoes", "lightnings", "thunderbolts", "rayos", "truenos");
        prioridade(def("clones", false, Desejos::clones),
                "clone", "clones", "clon", "clonar", "clonarme", "cloname", "clonem", "clonen", "clonate",
                "corpo", "corpos", "body", "bodies", "cuerpo", "cuerpos");
        prioridade(def("estruturas", false, (p, d) -> Estruturas.criar(p, d)),
                "estrutura", "estruturas", "structure", "structures", "estructura", "estructuras",
                "vila", "vilas", "vilarejo", "aldeia", "village", "villages", "aldea", "aldeas", "pueblo",
                "mansao", "mansion", "templo", "templos", "temple", "iglu", "igloo",
                "esfera", "esferas", "sphere", "piramide", "piramides", "pyramid", "cupula", "domo", "dome",
                "castelo", "castelos", "castle", "castillo", "bastiao", "bastion", "monumento", "monument",
                "naufragio", "shipwreck", "fortaleza", "fortress", "stronghold", "torre", "torres", "tower", "towers",
                "muralha", "muralla", "cidade", "city", "ciudad", "ruina", "ruinas", "ruins", "ruin");
        prioridade(def("comportamento", false, Desejos::comportamentoPedido),
                "comportamento", "comportamentos", "behavior", "behaviour", "comportamiento");
    }

    private Desejos() {}

    /** "reconstrua esses buracos", "tape as crateras", "fix the holes": consertar o que as explosões destruíram. */
    private static final Intencao RECONSTRUIR = def("reconstruir", false, Reconstrucao::comando);

    private static Optional<Entendimento> entender(String texto, Idioma id) {
        String n = normalizar(texto);
        List<String> toks = tokens(n, id);
        if (toks.isEmpty()) return Optional.empty();

        List<Double> valores = valores(n);
        List<String> semNum = new ArrayList<>();
        boolean negado = false;
        for (String t : toks) {
            if (ehPalavraDeNumero(t)) continue;
            semNum.add(t);
            if (ehNegacao(t, id)) negado = true;
        }
        List<String> semNeg = new ArrayList<>();
        for (String t : semNum) if (!ehNegacao(t, id)) semNeg.add(t);

        String comEspacos = " " + n + " ";
        if (Reconstrucao.pedido(comEspacos)) return Optional.of(new Entendimento(RECONSTRUIR, true, valores, true));
        boolean itemIndestrutivel = itemIndestrutivel(comEspacos);
        for (Prioridade pr : PRIORIDADES) {
            // "espada indestrutível" é a qualidade do item (inquebrável), não o estado INDESTRUTÍVEL
            if (itemIndestrutivel && pr.intencao().id().equals("transcendencia")) continue;
            // "revogue os axiomas" é com a 10ª dimensão
            if (pr.intencao().id().equals("transcendencia") && (comEspacos.contains(" axioma") || comEspacos.contains(" axiom"))) continue;
            // "portal para a quarta dimensão" é com os portais
            if (pr.intencao().id().equals("hiperespaco") && (comEspacos.contains(" portal ") || comEspacos.contains(" portais ")
                    || comEspacos.contains(" portals ") || comEspacos.contains(" portales "))) continue;
            // "transformar o nether em gelo" é regra de terreno; "me transforme em gigante" é com outro pedido
            if (pr.intencao().id().equals("transmutacao") && (Transmutacao.ehRegraDeDimensao(comEspacos)
                    || comEspacos.contains(" me ") || comEspacos.contains(" eu ") || comEspacos.contains(" myself ")
                    || comEspacos.contains(" yo "))) continue;
            for (String frase : pr.palavras()) {
                if (frase.indexOf(' ') > 0 && comEspacos.contains(" " + frase + " ")) {
                    boolean ligar = !(negado && pr.intencao().negavel());
                    return Optional.of(new Entendimento(pr.intencao(), ligar, valores, true));
                }
            }
            for (String w : n.split(" ")) {
                if (w.isEmpty()) continue;
                if (pr.palavras().contains(w) || pr.palavras().contains(singular(w, id))) {
                    boolean ligar = !(negado && pr.intencao().negavel());
                    return Optional.of(new Entendimento(pr.intencao(), ligar, valores, true));
                }
            }
        }

        for (Gatilho g : GATILHOS) {
            if (!contemEmOrdem(semNum, g.tokens())) continue;
            boolean exato = iguais(semNum, g.tokens()) || (g.fixo() == null && iguais(semNeg, g.tokens()));
            boolean ligar = g.fixo() != null ? g.fixo() : !(negado && g.intencao().negavel());
            return Optional.of(new Entendimento(g.intencao(), ligar, valores, exato));
        }
        return Optional.empty();
    }

    /** Itens que podem ser "indestrutíveis" (inquebráveis). */
    public static final String[] PALAVRAS_DE_ITEM = {" item ", " itens ", " items ", " espada", " ferramenta", " armadura",
            " picareta", " machado", " pa ", " enxada", " arco ", " besta ", " tridente", " escudo", " capacete", " peitoral",
            " calca", " botas", " bota ", " elmo", " maca ", " vara", " elitro", " sword", " tool", " armor", " armour",
            " pickaxe", " axe ", " shovel", " hoe ", " bow ", " crossbow", " trident", " shield", " helmet", " chestplate",
            " leggings", " boots", " mace", " rod ", " elytra", " pico ", " hacha", " pala ", " azada", " ballesta",
            " casco", " peto ", " pantalon", " herramienta", " isso ", " this ", " esto ", " na mao", " in my hand",
            " en la mano", " na minha mao", " picaxe"};

    /** A frase fala de deixar um ITEM indestrutível (e não de transcender). */
    public static boolean itemIndestrutivel(String comEspacos) {
        if (!(comEspacos.contains("indestrut") || comEspacos.contains("indestructib"))) return false;
        if (comEspacos.contains("transcend") || comEspacos.contains("trascend")) return false;
        for (String w : PALAVRAS_DE_ITEM) if (comEspacos.contains(w)) return true;
        return false;
    }

    /** Usado pelo cliente: 2 = pedido reconhecido exatamente, 1 = parcialmente, 0 = não é uma palavra-chave. */
    public static int nivelDeEntendimento(String texto, Idioma id) {
        Optional<Entendimento> e = entender(texto, id);
        if (e.isEmpty()) return 0;
        return e.get().exato() ? 2 : 1;
    }

    // =====================================================================
    // ENTRADA PRINCIPAL
    // =====================================================================

    public static void processar(ServerPlayer p, String bruto, String codigoIdioma) {
        if (!ModAttachments.get(p).onipotente()) {
            erro(p, "nao_onipotente");
            return;
        }
        String texto = bruto.trim();
        if (texto.isEmpty()) return;
        Idioma id = Idioma.de(codigoIdioma);
        try {
            processarSeguro(p, texto, id);
        } catch (Exception e) {
            erro(p, "erro", texto, String.valueOf(e.getMessage()));
        }
    }

    private static void processarSeguro(ServerPlayer p, String texto, Idioma id) {
        if (texto.startsWith("#")) {
            diretiva(p, texto);
            return;
        }
        if (texto.startsWith("/")) {
            comando(p, texto.substring(1));
            return;
        }
        if (texto.equals("?")) {
            ajuda(p, null);
            return;
        }
        if (Abismo.recusa(texto)) {
            // o Yog-Sothoth não é invocado, nem apagado, nem nada: ele só aparece quando um laço precisa ser desfeito
            responder(p, Component.translatable("onipotencia.yog.nao_invoca").withStyle(ChatFormatting.DARK_PURPLE));
            return;
        }

        String primeira = texto.split("\\s+")[0].toLowerCase(Locale.ROOT);
        MinecraftServer server = p.getServer();
        boolean ehComando = server != null && !primeira.equals("me")
                && server.getCommands().getDispatcher().getRoot().getChild(primeira) != null;

        Optional<Entendimento> e = entender(texto, id);
        if (ehComando && (e.isEmpty() || !e.get().exato() || texto.matches(".*[@~^:{\\[].*"))) {
            comando(p, texto);
            return;
        }
        if (e.isPresent()) {
            Entendimento en = e.get();
            en.intencao().acao().executar(p, new Pedido(en.ligar(), en.valores(), normalizar(texto), id));
            return;
        }
        naoEntendi(p, texto, id);
    }

    private static void naoEntendi(ServerPlayer p, String texto, Idioma id) {
        String alvo = String.join(" ", tokens(normalizar(texto), id));
        String melhor = null;
        int melhorDist = Integer.MAX_VALUE;
        for (int volta = 0; volta < 2 && melhor == null; volta++) {
            for (Gatilho g : GATILHOS) {
                if (volta == 0 && g.idioma() != id) continue; // primeiro sugere no idioma do jogador
                int dist = levenshtein(alvo, String.join(" ", g.tokens()));
                if (dist < melhorDist && dist <= Math.max(2, alvo.length() / 3)) {
                    melhorDist = dist;
                    melhor = g.frase();
                }
            }
        }
        responder(p, msg("nao_entendi", texto).withStyle(ChatFormatting.GRAY));
        if (melhor != null) {
            responder(p, msg("quis_dizer", Component.literal(melhor).withStyle(ChatFormatting.YELLOW)).withStyle(ChatFormatting.GRAY));
        }
        responder(p, msg("dica_ajuda").withStyle(ChatFormatting.GRAY));
    }

    // =====================================================================
    // RESPOSTAS (traduzidas no cliente pelos arquivos lang)
    // =====================================================================

    public static MutableComponent msg(String chave, Object... args) {
        return Component.translatable("onipotencia.msg." + chave, args);
    }

    public static void responder(ServerPlayer p, Component c) {
        PacketDistributor.sendToPlayer(p, new RespostaPayload(c));
    }

    static void ok(ServerPlayer p, String chave, Object... args) {
        responder(p, Component.literal("✦ ").withStyle(ChatFormatting.GOLD).append(msg(chave, args).withStyle(ChatFormatting.GOLD)));
    }

    static void erro(ServerPlayer p, String chave, Object... args) {
        responder(p, msg(chave, args).withStyle(ChatFormatting.RED));
    }

    /** Executa um comando com permissão máxima (funciona sem cheats). A resposta aparece na tela do Infinito. */
    static void comando(ServerPlayer p, String cmd) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        CommandSourceStack fonte = p.createCommandSourceStack().withSource(new Captor(p)).withPermission(4);
        server.getCommands().performPrefixedCommand(fonte, cmd);
    }

    /** Quem ouve a resposta de um comando de desejo (ela aparece na tela do Infinito). É também a marca de "comando nosso". */
    static final class Captor implements CommandSource {
        private final ServerPlayer p;

        Captor(ServerPlayer p) {
            this.p = p;
        }

        @Override public void sendSystemMessage(Component c) { responder(p, c); }
        @Override public boolean acceptsSuccess() { return true; }
        @Override public boolean acceptsFailure() { return true; }
        @Override public boolean shouldInformAdmins() { return false; }
    }

    /**
     * Um desejo que vira comando não é barrado por outro mod. O pig2mod (Pig2) cancela todo comando que vem do código de
     * outro mod, e todos os comandos quando um tique do servidor passa de 100 ms; aqui, por último, o comando do desejo
     * volta a valer. Os comandos dos outros (e os seus digitados) ficam como os outros mods deixaram.
     */
    public static final class ComandoProprio {
        private ComandoProprio() {}

        @net.neoforged.bus.api.SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST, receiveCanceled = true)
        public static void aoComando(net.neoforged.neoforge.event.CommandEvent event) {
            if (!event.isCanceled()) return;
            try {
                if (event.getParseResults().getContext().getSource().source instanceof Captor) event.setCanceled(false);
            } catch (Throwable ignored) {
                // nada
            }
        }
    }

    // =====================================================================
    // AÇÕES
    // =====================================================================

    private static void voo(ServerPlayer p, Pedido d) {
        ModAttachments.set(p, ModAttachments.get(p).comVoo(d.ligar()));
        if (d.ligar()) {
            p.getAbilities().mayfly = true;
            p.onUpdateAbilities();
            ok(p, "voo_on");
            return;
        }
        p.getAbilities().flying = false;
        if (!p.isCreative() && !p.isSpectator()) p.getAbilities().mayfly = false;
        p.onUpdateAbilities();
        ok(p, p.isCreative() || p.isSpectator() ? "voo_off_criativo" : "voo_off");
    }

    private static void velocidadeVoo(ServerPlayer p, float v, String chave) {
        p.getAbilities().setFlyingSpeed(v);
        p.onUpdateAbilities();
        ok(p, chave);
    }

    private static void invencivel(ServerPlayer p, Pedido d) {
        ModAttachments.set(p, ModAttachments.get(p).comInvencivel(d.ligar()));
        if (d.ligar()) {
            p.setHealth(p.getMaxHealth());
            ok(p, "imortal_on");
        } else {
            ok(p, "imortal_off");
        }
    }

    private static void curar(ServerPlayer p, Pedido d) {
        if (!d.valores().isEmpty()) { // "vida 1000", "vida infinita"
            vida(p, d);
            return;
        }
        p.setHealth(p.getMaxHealth());
        p.getFoodData().setFoodLevel(20);
        p.getFoodData().setSaturation(20.0F);
        p.clearFire();
        p.setAirSupply(p.getMaxAirSupply());
        EstadoOnipotente e = ModAttachments.get(p);
        if (e.vidaExtra() < e.vidaExtraMax()) ModAttachments.set(p, e.comVidaExtra(e.vidaExtraMax()));
        ok(p, "curado");
    }

    private static void saciar(ServerPlayer p, Pedido d) {
        p.getFoodData().setFoodLevel(20);
        p.getFoodData().setSaturation(20.0F);
        ok(p, "saciado");
    }

    private static void xp(ServerPlayer p, Pedido d) {
        if (!d.ligar()) {
            p.setExperienceLevels(0);
            ok(p, "xp_zerado");
            return;
        }
        int n = Math.max(1, Math.min(d.numero(100), 1_000_000));
        p.giveExperienceLevels(n);
        ok(p, "xp_mais", n);
    }

    private static void consertar(ServerPlayer p, Pedido d) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.isDamageableItem() && s.isDamaged()) {
                s.setDamageValue(0);
                n++;
            }
        }
        ok(p, "consertados", n);
    }

    private static void efeito(ServerPlayer p, Holder<MobEffect> efeito, int amp, boolean ligar) {
        if (ligar) {
            p.addEffect(new MobEffectInstance(efeito, MobEffectInstance.INFINITE_DURATION, amp, true, false, true));
            ok(p, "efeito_on", efeito.value().getDisplayName());
        } else {
            p.removeEffect(efeito);
            ok(p, "efeito_off", efeito.value().getDisplayName());
        }
    }

    static void semAlvo(ServerPlayer p, Alvos.Resultado r) {
        if (r.porTipo()) erro(p, "nenhum_perto", r.descricao());
        else erro(p, "alvo_nenhum");
    }

    private static void atributo(LivingEntity e, Holder<Attribute> attr, double valor) {
        AttributeInstance a = e.getAttribute(attr);
        if (a != null) a.setBaseValue(valor);
    }

    private static void tamanho(ServerPlayer p, double v) {
        double t = Math.max(0.0625, Math.min(16.0, v));
        atributo(p, Attributes.SCALE, t);
        if (t == 1.0) ok(p, "tamanho_normal");
        else ok(p, "tamanho", formatar(t));
    }


    private static void vida(ServerPlayer p, Pedido d) {
        if (!d.ligar()) {
            Poderes.vidaNormal(p);
            ok(p, "vida_normal");
            return;
        }
        double coracoes = d.valor(50);
        Poderes.definirVida(p, coracoes);
        ok(p, "vida_definida", Numeros.mostrar(coracoes, Numeros.FINITO, d.valores().isEmpty() ? null : d.literal()));
    }

    private static void alcance(ServerPlayer p, Pedido d) {
        if (!d.ligar() || d.tem(" normal ")) {
            Poderes.definirAlcance(p, 0);
            ok(p, "alcance_normal");
            return;
        }
        double r = d.valor(100);
        Poderes.definirAlcance(p, r);
        ok(p, "alcance_definido", formatar(r));
    }

    private static void dano(ServerPlayer p, Pedido d) {
        if (p.getMainHandItem().isEmpty() || d.tem(" soco", " punho", " meu dano", " punch", " fist", " my damage", " puno", " mi dano")) {
            forcaGolpe(p, d);
            return;
        }
        ItemStack mao = itemNaMao(p);
        if (mao.isEmpty()) return;
        if (!d.ligar() || d.tem(" normal ")) {
            CustomData.update(DataComponents.CUSTOM_DATA, mao, tag -> tag.remove(Poderes.TAG_DANO));
            mao.set(DataComponents.ATTRIBUTE_MODIFIERS,
                    mao.getItem().components().getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY));
            ok(p, "dano_normal", mao.getHoverName());
            return;
        }
        int nivel = d.nivel();
        if (d.valores().isEmpty() && nivel == Numeros.FINITO) {
            erro(p, "dano_sem_numero");
            return;
        }
        double v = d.valor(Double.POSITIVE_INFINITY);
        String literal = d.literal();
        Poderes.definirDano(mao, v, nivel, literal);
        ok(p, "dano_definido", mao.getHoverName(), Numeros.mostrar(v, nivel, literal));
        notaNivel(p, nivel);
    }

    /** Explica o que o nível faz, na primeira vez que alguém pede. */
    private static void notaNivel(ServerPlayer p, int nivel) {
        if (nivel == Numeros.INFINITO) responder(p, msg("nivel_infinito_nota").withStyle(ChatFormatting.GRAY));
        else if (nivel == Numeros.TRANSFINITO) responder(p, msg("nivel_transfinito_nota").withStyle(ChatFormatting.GRAY));
        else if (nivel >= Numeros.ABSOLUTO) responder(p, msg("nivel_absoluto_nota").withStyle(ChatFormatting.GRAY));
    }


    /** "mais alto" / "mais baixo" / "altura 3" / "altura desse mob 2" / "altura normal": estica só na vertical. */
    private static void altura(ServerPlayer p, Pedido d) {
        Alvos.Resultado r = Alvos.escolher(p, d.texto(), true, d.idioma());
        if (r.vazio()) {
            semAlvo(p, r);
            return;
        }
        boolean normal = !d.ligar() || d.tem(" normal", " original", " padrao", " reset");
        boolean baixar = d.tem(" baix", " short", " bajo", " baja", " diminu", " menor", " encolh");
        float ultima = 1.0F;
        for (Entity e : r.alvos()) {
            double atual = Poderes.alturaSalva(e);
            double nova;
            if (normal) nova = 1.0;
            else if (!d.valores().isEmpty()) nova = d.valores().get(0);
            else nova = baixar ? atual / 1.5 : atual * 1.5;
            ultima = Poderes.definirAltura(e, nova);
        }
        if (r.proprio()) ok(p, normal ? "altura_normal" : "altura_propria", formatar(ultima));
        else ok(p, "altura_alvos", r.alvos().size(), formatar(ultima));
    }

    private static void hitbox(ServerPlayer p, Pedido d) {
        float m;
        if (!d.ligar() || d.tem(" normal ", " reset", " padrao ", " original ")) m = 1.0F;
        else if (!d.valores().isEmpty()) m = (float) Math.max(0.05, Math.min(d.valores().get(0), 64.0));
        else if (d.tem("diminu", "menor", "pequen", "smaller", "shrink", "decrease", "reduc", "achic")) m = 0.5F;
        else m = 3.0F;
        Alvos.Resultado r = Alvos.escolher(p, d.texto(), true, d.idioma());
        if (r.vazio()) {
            erro(p, "hitbox_sem_alvo");
            return;
        }
        for (Entity e : r.alvos()) Poderes.definirHitbox(e, m);
        if (r.proprio()) ok(p, "hitbox_propria", formatar(m));
        else if (r.alvos().size() == 1) ok(p, "hitbox_alvo", r.descricao(), formatar(m));
        else ok(p, "hitbox_varios", r.alvos().size(), formatar(m));
    }

    private static void gravidade(ServerPlayer p, Pedido d, double padrao, String chave) {
        double g = d.valores().isEmpty() ? padrao : Math.max(-1.0, Math.min(1.0, d.valores().get(0)));
        Alvos.Resultado r = Alvos.escolher(p, d.texto(), true, d.idioma());
        if (r.vazio()) {
            semAlvo(p, r);
            return;
        }
        for (Entity e : r.alvos()) if (e instanceof LivingEntity vivo) atributo(vivo, Attributes.GRAVITY, g);
        if (r.proprio()) {
            ok(p, chave);
            notas(p, false, true);
        } else ok(p, "gravidade_alvos", r.alvos().size(), formatar(g));
    }

    private static void atravessar(ServerPlayer p, Pedido d) {
        ModAttachments.set(p, ModAttachments.get(p).comAtravessar(d.ligar()));
        Poderes.sincronizarCliente(p);
        ok(p, d.ligar() ? "atravessar_on" : "atravessar_off");
    }

    private static void resistencia(ServerPlayer p, Pedido d) {
        double v = (!d.ligar() || d.tem(" normal ")) ? 1.0 : Math.max(1.0, d.valor(10));
        Alvos.Resultado r = Alvos.escolher(p, d.texto(), true, d.idioma());
        if (r.vazio()) {
            semAlvo(p, r);
            return;
        }
        for (Entity e : r.alvos()) Poderes.definirResistencia(e, v);
        Component mostrar = Numeros.mostrar(v, Numeros.FINITO, d.valores().isEmpty() ? null : d.literal());
        if (v <= 1.0) ok(p, "resistencia_normal");
        else if (r.proprio()) {
            ok(p, "resistencia_propria", mostrar);
            notas(p, true, false);
        }
        else ok(p, "resistencia_alvos", r.alvos().size(), mostrar);
    }

    private static boolean protegido(ServerPlayer p, Entity e) {
        if (e instanceof ServerPlayer outro && ModAttachments.get(outro).onipotente()) {
            erro(p, "alvo_onipotente", outro.getDisplayName());
            return true;
        }
        return false;
    }

    private static void alma(ServerPlayer p, Pedido d) {
        Alvos.Resultado r = Alvos.escolher(p, d.texto(), false, d.idioma());
        if (r.vazio()) {
            semAlvo(p, r);
            return;
        }
        int n = 0;
        for (Entity e : r.alvos()) {
            if (e == p || protegido(p, e)) continue;
            if (d.ligar()) Maldicoes.removerAlma(e);
            else Maldicoes.devolverAlma(e);
            n++;
        }
        if (n > 0) ok(p, d.ligar() ? "alma_removida" : "alma_devolvida", n);
    }

    private static void ar(ServerPlayer p, Pedido d) {
        Alvos.Resultado r = Alvos.escolher(p, d.texto(), false, d.idioma());
        if (r.vazio()) {
            semAlvo(p, r);
            return;
        }
        int n = 0;
        for (Entity e : r.alvos()) {
            if (e == p || protegido(p, e)) continue;
            if (d.ligar()) Maldicoes.removerAr(e);
            else Maldicoes.devolverAr(e);
            n++;
        }
        if (n > 0) ok(p, d.ligar() ? "ar_removido" : "ar_devolvido", n);
    }

    /** modo 0 = empurrar, 1 = puxar, 2 = tornado */
    private static void vento(ServerPlayer p, Pedido d, int modo) {
        ServerLevel level = p.serverLevel();
        double raio = Math.max(2, Math.min(d.numero(16), 64));
        List<Entity> alvos = level.getEntities(p, p.getBoundingBox().inflate(raio),
                e -> !(e instanceof Player outro && ModAttachments.get(outro).onipotente()));
        for (Entity e : alvos) {
            Vec3 dir = e.position().subtract(p.position());
            Vec3 horizontal = new Vec3(dir.x, 0, dir.z);
            Vec3 n = horizontal.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : horizontal.normalize();
            Vec3 impulso = switch (modo) {
                case 0 -> n.scale(3.0).add(0, 0.6, 0);
                case 1 -> n.scale(-2.0).add(0, 0.25, 0);
                default -> new Vec3(-n.z, 0, n.x).scale(1.2).add(0, 2.2, 0);
            };
            e.setDeltaMovement(impulso);
            e.hurtMarked = true;
        }
        level.sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 1, p.getZ(), 120, raio / 3, 1.5, raio / 3, 0.3);
        level.playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 2.0F, modo == 1 ? 0.6F : 1.0F);
        ok(p, modo == 0 ? "vento_ok" : modo == 1 ? "puxar_ok" : "tornado_ok", alvos.size());
    }

    private static void apagar(ServerPlayer p, Pedido d) {
        ServerLevel level = p.serverLevel();
        // 0) o planeta inteiro ou o mundo inteiro (pedem confirmação)
        if (d.tem(" planeta", " planet", " overworld", " mundo normal", " normal world")) {
            Apocalipse.pedirPlaneta(p);
            return;
        }
        // qualquer "mundo"/"world" solto ("apagar mundo", "apague o mundo", "erase world") é o mundo inteiro
        if (d.tem(" mundo ", " mundos ", " world ", " worlds ", " universo", " universe", " mundo inteiro", " mundo todo")
                && !d.tem(" todo o mundo", " todo mundo", " todo el mundo", " everyone", " everybody")) {
            Apocalipse.pedirMundo(p);
            return;
        }
        // 1) jogador pelo nome
        List<ServerPlayer> citados = Alvos.jogadoresCitados(p, d.texto());
        citados.remove(p);
        if (!citados.isEmpty()) {
            for (ServerPlayer alvo : citados) {
                if (protegido(p, alvo)) continue;
                Existencia.apagarJogador(p, alvo);
                ok(p, "jogador_apagado", alvo.getDisplayName());
            }
            return;
        }
        // o Metapotent Flashfur (mod Omni-Mobs) pelo nome: ele não é uma criatura comum, mora fora do mundo
        if (Metapotencia.presente() && Metapotencia.citado(d.texto())) {
            if (Metapotencia.todos().isEmpty()) {
                erro(p, "metapotencia_nenhum");
                return;
            }
            for (Object ser : Metapotencia.todos()) {
                Vec3 onde = Metapotencia.posicao(ser);
                if (onde != null && Metapotencia.nivel(ser) instanceof ServerLevel nl) {
                    nl.sendParticles(ParticleTypes.REVERSE_PORTAL, onde.x, onde.y + 6, onde.z, 300, 3, 5, 3, 0.2);
                }
            }
            int n = 0;
            for (Object ser : Metapotencia.todos()) if (Metapotencia.apagar(ser)) n++;
            if (n > 0) ok(p, "metapotencia_apagada");
            else erro(p, "apagar_resistiu", Component.literal("Metapotent Flashfur"));
            return;
        }
        // 2) um tipo de criatura pelo nome: "apague os slimes", "apague os zumbis ao meu redor", "apague esse porco"
        Alvos.Citado citado = Alvos.tipoCitado(d.texto(), d.idioma());
        if (citado != null) {
            EntityType<?> tipo = citado.tipo();
            boolean perto = d.tem(" redor ", " perto ", " proxim", " em volta ", " around ", " near", " close ", " cerca ",
                    " alrededor ", " raio ", " radius ", " aqui ", " here ");
            boolean especie = !perto && (citado.plural() || d.tem(" todos ", " todas ", " all ", " every ", " especie",
                    " species", " raca ", " race ", " tipo ", " type ", " extin", " nunca ", " never ", " para sempre ",
                    " forever ", " siempre ", " existencia ", " existence "));
            String id = BuiltInRegistries.ENTITY_TYPE.getKey(tipo).toString();
            if (perto) apagarPerto(p, new String[]{"#apagar_perto", id, String.valueOf(d.numero(32))});
            else if (especie) apagarEspecie(p, new String[]{"#apagar_especie", id});
            else apagarUm(p, new String[]{"#apagar_um", id});
            return;
        }
        boolean querMob = d.tem(" mob", " criatura", " bicho", " entidade", " monstro", " animal", " creature", " entity",
                " monster", " bestia", " ser ");
        // 3) uma área inteira (de blocos)
        if (!querMob && d.tem(" raio ", " radius ", " area ", " ao redor ", " around ", " alrededor ", " em volta ")) {
            ok(p, "esfera_apagada", Existencia.apagarEsfera(level, p.blockPosition(), d.numero(5)));
            return;
        }
        // 4) uma dimensão
        ResourceKey<Level> dim = Dimensoes.doTexto(p, d.texto());
        if (dim != null && d.tem(" dimens", " nether ", " end ")) {
            Dimensoes.pedirDestruicao(p, dim);
            return;
        }
        // 5) o que você está olhando: criatura ou bloco
        boolean querBloco = !querMob && d.tem(" bloco ", " block ", " bloque ");
        Entity alvo = querBloco ? null : (querMob ? Alvos.entidadeNaMira(p, 128.0) : Alvos.entidadeMirada(p, 128.0));
        // o Metapotent Flashfur na mira (a caixa dele é bem maior que o corpo que ele deixa no mundo)
        Object meta = querBloco ? null : Metapotencia.mirado(p, 128.0);
        if (meta != null && (alvo == null || Metapotencia.doCorpo(alvo) == meta
                || Metapotencia.distanciaNaMira(p, meta) <= p.getEyePosition().distanceTo(alvo.getBoundingBox().getCenter()))) {
            Vec3 onde = Metapotencia.posicao(meta);
            if (onde != null) level.sendParticles(ParticleTypes.REVERSE_PORTAL, onde.x, onde.y + 6, onde.z, 300, 3, 5, 3, 0.2);
            if (Metapotencia.apagar(meta)) ok(p, "metapotencia_apagada");
            else erro(p, "apagar_resistiu", Component.literal("Metapotent Flashfur"));
            return;
        }
        if (alvo != null) {
            if (protegido(p, alvo)) return;
            if (alvo instanceof ServerPlayer outro) {
                Existencia.apagarJogador(p, outro);
                ok(p, "jogador_apagado", outro.getDisplayName());
                return;
            }
            Component nome = alvo.getDisplayName();
            if (Existencia.apagarEntidade(alvo)) ok(p, "entidade_apagada", nome);
            else erro(p, "apagar_resistiu", nome);
            return;
        }
        if (querMob) {
            erro(p, "alvo_nenhum");
            return;
        }
        HitResult hit = p.pick(128.0, 0.0F, false);
        if (hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK) {
            Component nome = level.getBlockState(b.getBlockPos()).getBlock().getName();
            Existencia.apagarBloco(level, b.getBlockPos());
            ok(p, "bloco_apagado", nome);
            return;
        }
        erro(p, "apagar_como");
    }

    private static void restaurar(ServerPlayer p, Pedido d) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        if (d.tem(" planeta", " planet", " overworld", " mundo normal")) {
            Apocalipse.restaurarPlaneta(p);
            return;
        }
        String nome = Existencia.restaurarJogador(server, d.texto());
        if (nome != null) {
            ok(p, "jogador_restaurado", nome);
            return;
        }
        Alvos.Citado citado = Alvos.tipoCitado(d.texto(), d.idioma());
        if (citado != null) {
            restaurarEspecie(p, new String[]{"#restaurar_especie", BuiltInRegistries.ENTITY_TYPE.getKey(citado.tipo()).toString()});
            return;
        }
        if (d.tem(" tudo ", " todos ", " everything ", " all ", " todo ")) {
            ok(p, "restaurado_tudo", Existencia.restaurarTodos(server));
            return;
        }
        ResourceKey<Level> dim = Dimensoes.doTexto(p, d.texto());
        if (dim != null) {
            Dimensoes.recriar(p, dim);
            return;
        }
        erro(p, "restaurar_como");
    }

    private static void quartaDimensao(ServerPlayer p, Pedido d) {
        if (!d.valores().isEmpty() && d.tem(" w ", " camada", " layer", " capa", " eixo", " axis", " eje")
                && !d.tem(" 4 dimens", " 4a dimens", " dimensao 4", " dimension 4", " 4th")) {
            Dimensoes.irW(p, d.numero(0));
            return;
        }
        responder(p, msg("quarta_info", Dimensoes.W_MIN, Dimensoes.W_MAX).withStyle(ChatFormatting.LIGHT_PURPLE));
        Integer w = Dimensoes.wDe(p.level().dimension());
        if (w == null || w == 0) Dimensoes.moverW(p, 1);
    }

    private static void criarDimensao(ServerPlayer p, Pedido d) {
        if (d.tem("vazi", "void", "vaci", " nada ", " nothing ")) Dimensoes.criar(p, "vazio", 64);
        else erro(p, "criar_dim_como");
    }

    private static void destruirDimensao(ServerPlayer p, Pedido d) {
        ResourceKey<Level> dim = Dimensoes.doTexto(p, d.texto());
        if (dim == null) erro(p, "qual_dimensao");
        else Dimensoes.pedirDestruicao(p, dim);
    }

    private static void recriarDimensao(ServerPlayer p, Pedido d) {
        ResourceKey<Level> dim = Dimensoes.doTexto(p, d.texto());
        if (dim == null) erro(p, "qual_dimensao");
        else Dimensoes.recriar(p, dim);
    }

    private static void confirmar(ServerPlayer p, Pedido d) {
        if (Apocalipse.confirmar(p)) return;
        if (!Dimensoes.confirmar(p)) erro(p, "nada_confirmar");
    }

    private static void limparRegras(ServerPlayer p, Pedido d) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        ResourceKey<Level> dim = Dimensoes.doTexto(p, d.texto());
        if (dim == null) dim = p.level().dimension();
        if (Dimensoes.limparRegras(server, dim)) ok(p, "regras_limpas", Dimensoes.nome(server, dim));
        else erro(p, "sem_regras", Dimensoes.nome(server, dim));
    }

    private static void modo(ServerPlayer p, GameType tipo) {
        p.setGameMode(tipo);
        if (ModAttachments.get(p).voo()) {
            p.getAbilities().mayfly = true;
            p.onUpdateAbilities();
        }
        ok(p, "modo", tipo.getLongDisplayName());
    }

    private static void hora(ServerPlayer p, long horaDoDia, String chave) {
        ServerLevel level = p.serverLevel();
        long agora = level.getDayTime();
        long base = agora - (agora % 24000L);
        long novo = base + horaDoDia;
        if (novo < agora) novo += 24000L;
        level.setDayTime(novo);
        ok(p, chave);
    }

    private static void voltarTempo(ServerPlayer p, Pedido d) {
        if (TempoParado.parado()) TempoParado.voltar(p);
        else cicloDia(p, true);
    }

    private static void cicloDia(ServerPlayer p, boolean ativo) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        server.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(ativo, server);
        ok(p, ativo ? "ciclo_volta" : "ciclo_parado");
    }

    private static void clima(ServerPlayer p, boolean chuva, boolean trovao, String chave) {
        ServerLevel level = p.serverLevel();
        if (chuva) level.setWeatherParameters(0, 12000, true, trovao);
        else level.setWeatherParameters(12000, 0, false, false);
        ok(p, chave);
    }

    private static void dificuldade(ServerPlayer p, Difficulty dif) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        server.setDifficulty(dif, true);
        ok(p, "dificuldade", dif.getDisplayName());
    }

    private static void regra(ServerPlayer p, GameRules.Key<GameRules.BooleanValue> chave, boolean valor, String nome) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        server.getGameRules().getRule(chave).set(valor, server);
        ok(p, valor ? "regra_on" : "regra_off", msg(nome));
    }

    // ---------------- Viagem ----------------

    private static HitResult alvo(ServerPlayer p, double alcance) {
        return p.pick(alcance, 0.0F, false);
    }

    private static BlockPos posicaoLivre(HitResult hit) {
        if (hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK) {
            return b.getBlockPos().relative(b.getDirection());
        }
        return BlockPos.containing(hit.getLocation());
    }

    private static void efeitoTeleporte(ServerPlayer p) {
        p.serverLevel().sendParticles(ParticleTypes.REVERSE_PORTAL, p.getX(), p.getY() + 1, p.getZ(), 60, 0.5, 1, 0.5, 0.1);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    private static void teleportar(ServerPlayer p, Pedido d) {
        efeitoTeleporte(p);
        List<Double> v = d.valores();
        if (v.size() >= 3 && Double.isFinite(v.get(0)) && Double.isFinite(v.get(1)) && Double.isFinite(v.get(2))) {
            double lim = 29_999_000;
            p.teleportTo(Math.max(-lim, Math.min(lim, v.get(0))) + 0.5, v.get(1), Math.max(-lim, Math.min(lim, v.get(2))) + 0.5);
        } else {
            BlockPos destino = posicaoLivre(alvo(p, 256.0));
            p.teleportTo(destino.getX() + 0.5, destino.getY(), destino.getZ() + 0.5);
        }
        p.resetFallDistance();
        efeitoTeleporte(p);
    }

    /** Procura um lugar com chão firme e duas casas de ar. Se não achar, cria uma plataforma. */
    private static BlockPos lugarSeguro(ServerLevel level, int x, int z, int topo) {
        int min = level.getMinBuildHeight() + 1;
        for (int y = Math.min(topo, level.getMaxBuildHeight() - 2); y > min; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState baixo = level.getBlockState(pos.below());
            if (level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()
                    && !baixo.isAir() && baixo.getFluidState().isEmpty()) {
                return pos;
            }
        }
        BlockPos pos = new BlockPos(x, Math.max(min + 1, 70), z);
        level.setBlockAndUpdate(pos.below(), Blocks.OBSIDIAN.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
        return pos;
    }

    private static void viajar(ServerPlayer p, ServerLevel destino, BlockPos pos, String chave) {
        if (Dimensoes.destruida(p.getServer(), destino.dimension())) {
            erro(p, "dim_destruida_bloqueada", Dimensoes.nome(p.getServer(), destino.dimension()));
            return;
        }
        efeitoTeleporte(p);
        p.teleportTo(destino, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, p.getYRot(), p.getXRot());
        p.resetFallDistance();
        ok(p, chave);
    }

    private static int superficie(ServerLevel level, int x, int z) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    private static void irNether(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        ServerLevel nether = server == null ? null : server.getLevel(Level.NETHER);
        if (nether == null) { erro(p, "nether_nao_existe"); return; }
        int x = (int) Math.floor(p.getX() / 8.0);
        int z = (int) Math.floor(p.getZ() / 8.0);
        viajar(p, nether, lugarSeguro(nether, x, z, 118), "bem_vindo_nether");
    }

    private static void irEnd(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        ServerLevel end = server == null ? null : server.getLevel(Level.END);
        if (end == null) { erro(p, "end_nao_existe"); return; }
        viajar(p, end, lugarSeguro(end, 10, 0, 120), "bem_vindo_end");
    }

    private static void irOverworld(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        ServerLevel mundo = server.overworld();
        int x, z;
        if (p.level().dimension() == Level.NETHER) {
            x = (int) Math.floor(p.getX() * 8.0);
            z = (int) Math.floor(p.getZ() * 8.0);
        } else {
            BlockPos spawn = mundo.getSharedSpawnPos();
            x = spawn.getX();
            z = spawn.getZ();
        }
        viajar(p, mundo, new BlockPos(x, superficie(mundo, x, z), z), "mundo_normal");
    }

    private static void irSpawn(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        ServerLevel mundo = server.overworld();
        BlockPos spawn = mundo.getSharedSpawnPos();
        viajar(p, mundo, new BlockPos(spawn.getX(), superficie(mundo, spawn.getX(), spawn.getZ()), spawn.getZ()), "no_spawn");
    }

    private static void irCasa(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        BlockPos casa = p.getRespawnPosition();
        ServerLevel dim = server == null ? null : server.getLevel(p.getRespawnDimension());
        if (casa == null || dim == null) {
            ok(p, "sem_casa");
            irSpawn(p);
            return;
        }
        viajar(p, dim, casa.above(), "em_casa");
    }

    private static void subir(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        int y = superficie(level, p.getBlockX(), p.getBlockZ());
        efeitoTeleporte(p);
        p.teleportTo(p.getBlockX() + 0.5, y, p.getBlockZ() + 0.5);
        p.resetFallDistance();
        ok(p, "topo");
    }

    private static void plataforma(ServerPlayer p, Pedido d) {
        ServerLevel level = p.serverLevel();
        BlockPos base = p.blockPosition().below();
        int r = Math.max(1, Math.min(d.numero(2), 10));
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                BlockPos pos = base.offset(dx, 0, dz);
                if (level.getBlockState(pos).canBeReplaced()) {
                    level.setBlockAndUpdate(pos, Blocks.GLASS.defaultBlockState());
                }
            }
        }
        ok(p, "plataforma");
    }

    // ---------------- Poderes divinos ----------------

    private static void raio(ServerLevel level, Vec3 ponto, boolean soVisual) {
        LightningBolt raio = EntityType.LIGHTNING_BOLT.create(level);
        if (raio != null) {
            raio.moveTo(ponto);
            raio.setVisualOnly(soVisual);
            level.addFreshEntity(raio);
        }
    }

    private static void raios(ServerPlayer p, int n) {
        int qtd = Math.max(1, Math.min(n, 50));
        Vec3 alvo = alvo(p, 256.0).getLocation();
        RandomSource r = p.getRandom();
        for (int i = 0; i < qtd; i++) {
            double ox = qtd > 1 ? (r.nextDouble() - 0.5) * 8 : 0;
            double oz = qtd > 1 ? (r.nextDouble() - 0.5) * 8 : 0;
            raio(p.serverLevel(), alvo.add(ox, 0, oz), false);
        }
    }

    private static void explosao(ServerPlayer p, int forca) {
        float f = Math.max(1, Math.min(forca, 100));
        Vec3 v = alvo(p, 256.0).getLocation();
        p.serverLevel().explode(null, v.x, v.y, v.z, f, Level.ExplosionInteraction.TNT);
    }

    /** TNT caindo do céu (o antigo "chuva de meteoros"; os meteoros de verdade estão em Meteoros). */
    public static void chuvaDeTnt(ServerPlayer p, int n) {
        int qtd = Math.max(1, Math.min(n, 200));
        ServerLevel level = p.serverLevel();
        Vec3 alvo = alvo(p, 256.0).getLocation();
        RandomSource r = p.getRandom();
        for (int i = 0; i < qtd; i++) {
            double x = alvo.x + (r.nextDouble() - 0.5) * 24;
            double z = alvo.z + (r.nextDouble() - 0.5) * 24;
            double y = alvo.y + 30 + r.nextDouble() * 20;
            PrimedTnt tnt = new PrimedTnt(level, x, y, z, p);
            tnt.setFuse(60 + r.nextInt(40));
            level.addFreshEntity(tnt);
        }
        ok(p, "meteoros");
    }

    private static void julgamento(ServerPlayer p, int raioBusca) {
        ServerLevel level = p.serverLevel();
        double r = Math.max(1, Math.min(raioBusca, 512));
        List<LivingEntity> alvos = level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r),
                e -> e instanceof Enemy && e.isAlive());
        for (LivingEntity e : alvos) {
            raio(level, e.position(), true);
            e.kill();
        }
        ok(p, "julgados", alvos.size());
    }

    private static void matarTudo(ServerPlayer p, int raioBusca) {
        ServerLevel level = p.serverLevel();
        double r = Math.max(1, Math.min(raioBusca, 512));
        List<LivingEntity> alvos = level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r),
                e -> !(e instanceof Player) && e.isAlive());
        for (LivingEntity e : alvos) e.kill();
        ok(p, "eliminados", alvos.size());
    }

    // ---------------- Itens ----------------

    private static ItemStack itemNaMao(ServerPlayer p) {
        ItemStack mao = p.getMainHandItem();
        if (mao.isEmpty()) erro(p, "segure_item");
        return mao;
    }

    static void inquebravel(ServerPlayer p, Pedido d) {
        ItemStack mao = itemNaMao(p);
        if (mao.isEmpty()) return;
        mao.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
        ok(p, "inquebravel", mao.getHoverName());
    }

    private static int encantarTudo(ServerLevel level, ItemStack stack, double nivel) {
        return encantarTudo(level, stack, nivel, null);
    }

    private static int encantarTudo(ServerLevel level, ItemStack stack, double nivel, String literal) {
        Registry<Enchantment> reg = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        int n = 0;
        for (Holder.Reference<Enchantment> h : reg.holders().toList()) {
            if (h.is(EnchantmentTags.CURSE)) continue;
            if (!h.value().canEnchant(stack)) continue;
            Encantos.definir(stack, h, nivel, literal);
            n++;
        }
        return n;
    }

    private static void encantarMao(ServerPlayer p, Pedido d) {
        ItemStack mao = itemNaMao(p);
        if (mao.isEmpty()) return;
        boolean supremo = d.tem("suprem", "maxim", " max ");
        double nivel = supremo ? 255 : Math.max(1, d.valor(10));
        String literal = supremo || d.valores().isEmpty() ? null : d.literal();
        int n = encantarTudo(p.serverLevel(), mao, nivel, literal);
        if (n == 0) erro(p, "encantar_nao_aceita");
        else ok(p, "encantados", n, Numeros.mostrar(nivel, Numeros.FINITO, literal));
    }

    static void duplicar(ServerPlayer p, Pedido d) {
        ItemStack mao = itemNaMao(p);
        if (mao.isEmpty()) return;
        ItemStack copia = mao.copy();
        copia.setCount(Math.max(1, Math.min(d.numero(mao.getCount()), mao.getMaxStackSize())));
        dar(p, copia);
        ok(p, "duplicado");
    }

    private static void encher(ServerPlayer p, Pedido d) {
        ItemStack mao = itemNaMao(p);
        if (mao.isEmpty()) return;
        mao.setCount(mao.getMaxStackSize());
        ok(p, "pilha_cheia");
    }

    private static void limparInventario(ServerPlayer p, Pedido d) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (!p.getInventory().getItem(i).is(ModItems.INFINITO.get())) {
                p.getInventory().setItem(i, ItemStack.EMPTY);
            }
        }
        ok(p, "inventario_limpo");
    }

    private static void dar(ServerPlayer p, ItemStack s) {
        p.getInventory().add(s);
        if (!s.isEmpty()) p.drop(s, false);
    }

    // ---------------- Estado ----------------

    // =====================================================================
    // v1.4: comportamento, clones, controle, golpe, portais
    // =====================================================================

    private static void forcaGolpe(ServerPlayer p, Pedido d) {
        if (!d.ligar() || d.tem(" normal ", " reset", " padrao", " default")) {
            Golpe.definirForca(p, 0.0, true);
            ok(p, "forca_normal");
            return;
        }
        int nivel = d.nivel();
        if (d.valores().isEmpty() && nivel == Numeros.FINITO) {
            erro(p, "forca_numero");
            return;
        }
        double v = d.valor(Double.POSITIVE_INFINITY);
        Golpe.definirForca(p, v, true, nivel, d.literal());
        ok(p, "forca_definida", Golpe.mostrarForca(p), formatar(p.getData(ModAttachments.EMPURRAO)));
        notaNivel(p, nivel);
        notas(p, false, false);
    }

    private static void destruicao(ServerPlayer p, Pedido d) {
        double r = !d.ligar() ? 0.0 : d.valor(5.0);
        if (r <= 0) {
            Golpe.definirDestruicao(p, 0.0);
            ok(p, "destruicao_off");
            return;
        }
        Golpe.definirDestruicao(p, r);
        ok(p, "destruicao_definida", formatar(Math.min(r, Golpe.RAIO_MAXIMO)));
        if (r > Golpe.RAIO_MAXIMO) responder(p, msg("destruicao_limite", formatar(Golpe.RAIO_MAXIMO)).withStyle(ChatFormatting.GRAY));
    }

    /** "raios": chuva que segue o cursor, aura saindo do corpo, ou alguns raios onde você olha. */
    private static void raiosPedido(ServerPlayer p, Pedido d) {
        if (!d.ligar()) {
            Catastrofes.pararRaios(p);
            return;
        }
        if (d.tem(" corpo", " saindo", " sair do", " passiv", " aura", " body", " cuerpo", " pasiv", " de mim", " from me",
                " de mi ")) {
            Catastrofes.aura(p, d);
            return;
        }
        if (d.tem(" chuva", " tempestade", " storm", " rain", " lluvia", " tormenta", " muit", " cursor", " segue", " seguem",
                " siga", " follow", " sigan", " varios", " many", " lots", " monte", " sem parar", " non stop", " sin parar")) {
            Catastrofes.tempestade(p, d);
            return;
        }
        raios(p, d.numero(3));
    }

    private static void portal(ServerPlayer p, Pedido d) {
        if (d.tem(" ruina", " ruined", " arruinad")) {
            Estruturas.criar(p, d);
            return;
        }
        Portais.comando(p, d);
    }

    private static void clones(ServerPlayer p, Pedido d) {
        if (d.tem(" item", " itens", " espada", " objeto", " isso ", " this ", " esto ", " eso ", " stack", " pilha", " mao ",
                " hand ", " mano ", " ferramenta", " tool")) {
            duplicar(p, d);
            return;
        }
        Corpos.comando(p, d);
    }

    /** Frase com "comportamento": descobre qual (pacífico, hostil, neutro ou normal). */
    private static void comportamentoPedido(ServerPlayer p, Pedido d) {
        if (d.tem(" pacific", " manso", " mansa", " inofensiv", " peaceful", " passiv", " harmless", " docil", " amigavel",
                " friendly", " amigable", " calmo", " calma")) comportamento(p, d, Comportamentos.Tipo.PACIFICO);
        else if (d.tem(" hostil", " agressiv", " hostile", " aggressive", " agresiv", " malvad", " violent", " bravo", " brava"))
            comportamento(p, d, Comportamentos.Tipo.HOSTIL);
        else if (d.tem(" neutr")) comportamento(p, d, Comportamentos.Tipo.NEUTRO);
        else if (d.tem(" normal", " original", " padrao", " default", " reset", " volt", " natural"))
            comportamento(p, d, null);
        else erro(p, "comp_como");
    }

    /** "deixe esse creeper pacífico" é sobre mobs; "modo pacífico" é a dificuldade. */
    private static boolean alvoDeComportamento(Pedido d) {
        if (d.tem(" modo", " dificuldade", " difficulty", " dificultad", " mode ", " sem monstro", " no monster",
                " sin monstruo", " jogo ", " game ", " mundo ", " world ", " juego ")) return false;
        return Alvos.tipoCitado(d.texto(), d.idioma()) != null
                || d.tem(" mob", " esse ", " essa ", " este ", " desse ", " dessa ", " dele ", " dela ", " monstro",
                " animal", " criatura", " bicho", " this ", " that ", " ese ", " esa ", " creature", " monster", " todos ",
                " all ", " eles ", " elas ", " them ", " ellos ");
    }

    /** Muda o comportamento: tipo null = volta ao normal. Plural/"todos" vale para a espécie inteira. */
    private static void comportamento(ServerPlayer p, Pedido d, Comportamentos.Tipo tipo) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        if (tipo == null && d.tem(" todos os mobs", " todas as criaturas", " all mobs", " everything", " tudo ", " todos los mobs")) {
            ok(p, "comp_especies_limpas", Comportamentos.limparEspecies(server));
            return;
        }
        Component nomeTipo = tipo == null ? msg("comp_tipo_normal") : msg("comp_tipo_" + tipo.name().toLowerCase());
        Alvos.Citado citado = Alvos.tipoCitado(d.texto(), d.idioma());
        boolean especie = citado != null && (citado.plural() || d.tem(" todos", " todas", " all ", " every", " especie",
                " species", " sempre", " forever", " siempre", " para sempre"));
        if (especie) {
            if (citado.tipo() == EntityType.PLAYER) {
                erro(p, "comp_so_mobs");
                return;
            }
            int n = Comportamentos.aplicarEspecie(server, citado.tipo(), tipo);
            ok(p, "comp_especie", citado.tipo().getDescription(), nomeTipo, n);
            return;
        }
        Alvos.Resultado r = Alvos.escolher(p, d.texto(), false, d.idioma());
        if (r.vazio()) {
            semAlvo(p, r);
            return;
        }
        int n = 0;
        for (Entity e : r.alvos()) {
            if (!(e instanceof Mob m)) continue;
            if (tipo == null) Comportamentos.normal(m);
            else Comportamentos.definir(m, tipo, true);
            n++;
        }
        if (n == 0) {
            erro(p, "comp_so_mobs");
            return;
        }
        if (n == 1) ok(p, "comp_um", r.descricao(), nomeTipo);
        else ok(p, "comp_varios", n, nomeTipo);
    }

    /** Mostra o que está funcionando por baixo dos panos, para achar problemas. */
    private static void diagnostico(ServerPlayer p, Pedido d) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        responder(p, msg("diag_titulo", Onipotencia.VERSAO).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));

        List<ResourceKey<Level>> dims = new ArrayList<>(List.of(Dimensoes.VAZIO, Dimensoes.CEU));
        for (int w = Dimensoes.W_MIN; w <= Dimensoes.W_MAX; w++) if (w != 0) dims.add(Dimensoes.chaveW(w));
        for (int i = 1; i <= Dimensoes.VAGAS; i++) dims.add(Dimensoes.chaveVaga(i));
        List<String> faltam = new ArrayList<>();
        for (ResourceKey<Level> k : dims) if (server.getLevel(k) == null) faltam.add(k.location().getPath());
        ChatFormatting corDim = faltam.isEmpty() ? ChatFormatting.GREEN : ChatFormatting.RED;
        responder(p, msg("diag_dimensoes", dims.size() - faltam.size(), dims.size()).withStyle(corDim));
        if (!faltam.isEmpty()) responder(p, msg("diag_dim_faltam", String.join(", ", faltam)).withStyle(ChatFormatting.RED));

        double limite = Attributes.ATTACK_DAMAGE.value() instanceof RangedAttribute r ? r.getMaxValue() : -1;
        if (limite > 2048) responder(p, msg("diag_limite_ok").withStyle(ChatFormatting.GREEN));
        else responder(p, msg("diag_limite_preso", formatar(limite)).withStyle(ChatFormatting.YELLOW));

        double danoItem = Poderes.lerDano(p.getMainHandItem());
        responder(p, msg("diag_dano", formatar(p.getAttributeValue(Attributes.ATTACK_DAMAGE)),
                danoItem < 0 ? "-" : formatar(danoItem)).withStyle(ChatFormatting.GRAY));
        responder(p, msg("diag_resistencia", formatar(Poderes.resistencia(p))).withStyle(ChatFormatting.GRAY));
        responder(p, msg("diag_gravidade", formatar(p.getAttributeValue(Attributes.GRAVITY))).withStyle(ChatFormatting.GRAY));
        Integer w = Dimensoes.wDe(p.level().dimension());
        responder(p, msg("diag_w", w == null ? "-" : String.valueOf(w), p.level().dimension().location().toString())
                .withStyle(ChatFormatting.GRAY));
        responder(p, msg("diag_tempo", msg(TempoParado.parado() ? "sim" : "nao")).withStyle(ChatFormatting.GRAY));
        responder(p, msg("diag_ia", msg(Comportamentos.reflexaoOk() ? "sim" : "nao"))
                .withStyle(Comportamentos.reflexaoOk() ? ChatFormatting.GREEN : ChatFormatting.RED));
        responder(p, msg("diag_golpe", Golpe.mostrarForca(p), formatar(Golpe.destruicao(p)), Corpos.doDono(p).size(),
                Controle.quantos(p)).withStyle(ChatFormatting.GRAY));
        responder(p, msg("diag_blindagem", msg(Blindagem.protegido(p) ? "sim" : "nao"), Blindagem.estado())
                .withStyle(ChatFormatting.GRAY));
        responder(p, msg("diag_fim", Fim.estado()).withStyle(ChatFormatting.GRAY));
        notas(p, true, true);
    }

    /** Avisos de coisas que escondem o efeito de um poder (criativo, invencível, voando). */
    private static void notas(ServerPlayer p, boolean dano, boolean gravidade) {
        if (dano && p.isCreative()) responder(p, msg("nota_criativo").withStyle(ChatFormatting.YELLOW));
        else if (dano && OnipotenciaEvents.imortal(p)) responder(p, msg("nota_invencivel").withStyle(ChatFormatting.YELLOW));
        if (gravidade && p.getAbilities().flying) responder(p, msg("nota_voando").withStyle(ChatFormatting.YELLOW));
    }

    private static void status(ServerPlayer p, Pedido d) {
        EstadoOnipotente e = ModAttachments.get(p);
        responder(p, msg("status_titulo").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                .append(Component.literal("  v" + Onipotencia.VERSAO).withStyle(ChatFormatting.DARK_GRAY)));
        linha(p, "status_onipotente", msg(e.onipotente() ? "sim" : "nao"));
        linha(p, "status_voo", msg(e.voo() ? "ligado" : "desligado"));
        linha(p, "status_imortal", msg(e.intocavel() ? "sim" : "nao"));
        linha(p, "status_vida", Component.literal(formatar(Poderes.vidaTotalCoracoes(p)) + " ❤"));
        linha(p, "status_alcance", Component.literal(e.alcance() > 0 ? formatar(e.alcance()) : "3"));
        AttributeInstance escala = p.getAttribute(Attributes.SCALE);
        linha(p, "status_tamanho", Component.literal((escala == null ? "1" : formatar(escala.getBaseValue())) + "x"));
        linha(p, "status_hitbox", Component.literal(formatar(Poderes.hitboxSalva(p)) + "x"));
        linha(p, "status_resistencia", Component.literal("÷" + formatar(Poderes.resistencia(p))));
        linha(p, "status_atravessar", msg(e.atravessar() ? "ligado" : "desligado"));
        Integer w = Dimensoes.wDe(p.level().dimension());
        if (w != null) linha(p, "status_w", Component.literal(String.valueOf(w)));
        linha(p, "status_tempo", msg(TempoParado.parado() ? "parado" : "correndo"));
    }

    private static void linha(ServerPlayer p, String chave, Component valor) {
        responder(p, Component.literal("  ").append(msg(chave).withStyle(ChatFormatting.YELLOW))
                .append(Component.literal(": ").withStyle(ChatFormatting.YELLOW))
                .append(valor.copy().withStyle(ChatFormatting.WHITE)));
    }

    private static void abdicar(ServerPlayer p, Pedido d) {
        tornarMortal(p);
        responder(p, msg("abdicou").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }

    /** Deixa de ser onipotente (abdicar, ou a regra de um Onipotente só por mundo). A vaga do mundo fica livre. */
    public static void tornarMortal(ServerPlayer p) {
        AzathothControle.soltar(p, false);
        Unico.largar(p);
        ModAttachments.set(p, EstadoOnipotente.MORTAL);
        if (!p.isCreative() && !p.isSpectator()) {
            p.getAbilities().mayfly = false;
            p.getAbilities().flying = false;
        }
        p.getAbilities().setFlyingSpeed(0.05F);
        p.onUpdateAbilities();
        atributo(p, Attributes.SCALE, 1.0);
        atributo(p, Attributes.GRAVITY, 0.08);
        Poderes.vidaNormal(p);
        Poderes.definirAlcance(p, 0);
        Poderes.definirHitbox(p, 1.0F);
        Poderes.definirResistencia(p, 1.0);
        Poderes.sincronizarCliente(p);
        p.removeAllEffects();
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (p.getInventory().getItem(i).is(ModItems.INFINITO.get())) {
                p.getInventory().setItem(i, ItemStack.EMPTY);
            }
        }
    }

    private static final String[] TOPICOS_AJUDA = {
            "poderes", "numeros", "corpo", "efeitos", "itens", "mao", "criaturas", "matar", "alma", "existencia",
            "elementos", "tempo", "mundo", "regras", "destruicao", "viagem", "dimensoes", "quarta", "comportamento", "clones",
            "controle", "golpe", "niveis", "velocidades", "telecinese", "transcendencia", "transmutacao", "leis", "planos", "hiperespaco", "axiomas", "observatorio", "azathoth", "filho", "herobrine", "warden_cosmico", "steve_cosmico", "notch_cosmico", "galinha_cosmica", "visao_raiox", "metamorfose", "portais", "estruturas", "catastrofes", "espaco", "fim", "comandos", "varios", "outros"};

    private static void ajuda(ServerPlayer p, Pedido d) {
        responder(p, Component.translatable("onipotencia.ajuda.titulo").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        for (String t : TOPICOS_AJUDA) {
            responder(p, Component.translatable("onipotencia.ajuda." + t + ".nome").withStyle(ChatFormatting.YELLOW)
                    .append(Component.literal(": ").withStyle(ChatFormatting.YELLOW))
                    .append(Component.translatable("onipotencia.ajuda." + t + ".ex").withStyle(ChatFormatting.GRAY)));
        }
    }

    // =====================================================================
    // DIRETIVAS (vindas do cliente, que traduz nomes de itens/criaturas/efeitos)
    // =====================================================================

    private static void diretiva(ServerPlayer p, String texto) {
        String[] a = texto.split(" ");
        switch (a[0]) {
            case "#item" -> darItem(p, a);
            case "#mob" -> invocarMob(p, a);
            case "#efeito" -> efeitoPorId(p, a);
            case "#tirarefeito" -> tirarEfeito(p, a);
            case "#encantar" -> encantarPorId(p, a);
            case "#forma" -> Metamorfose.virar(p, a.length > 1 ? a[1] : null);
            case "#chuva" -> chuvaItem(p, a);
            case "#chuvamob" -> chuvaMob(p, a);
            case "#bloco" -> colocarBloco(p, a);
            case "#apagar_especie" -> apagarEspecie(p, a);
            case "#apagar_um" -> apagarUm(p, a);
            case "#apagar_perto" -> apagarPerto(p, a);
            case "#apagar_bloco" -> apagarTipoBloco(p, a);
            case "#restaurar_especie" -> restaurarEspecie(p, a);
            case "#criar_dim" -> Dimensoes.criar(p, a.length > 1 ? a[1] : "vazio", inteiro(a, 2, 64));
            case "#regra" -> regra(p, a);
            case "#hiper" -> Hiperespaco.mover(p, inteiro(a, 1, 4), inteiro(a, 2, 1));
            case "#onze" -> Onze.diretiva(p, a);
            default -> erro(p, "desconhecido");
        }
    }

    private static int inteiro(String[] a, int i, int padrao) {
        if (i >= a.length) return padrao;
        try { return Integer.parseInt(a[i]); } catch (NumberFormatException e) { return padrao; }
    }

    private static Item itemPorId(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null || !BuiltInRegistries.ITEM.containsKey(rl)) return null;
        return BuiltInRegistries.ITEM.get(rl);
    }

    private static void darItem(ServerPlayer p, String[] a) {
        Item item = a.length > 1 ? itemPorId(a[1]) : null;
        if (item == null) { erro(p, "item_desconhecido"); return; }
        int qtd = Math.max(1, Math.min(inteiro(a, 2, 1), 6400));
        int enc = 0;
        boolean inq = false;
        Double danoArma = null;
        int nivelDano = Numeros.FINITO;
        String literalDano = null;
        for (int i = 3; i < a.length; i++) {
            if (a[i].startsWith("enc=")) enc = Math.max(0, Math.min(inteiro(new String[]{a[i].substring(4)}, 0, 10), 255));
            else if (a[i].equals("inq")) inq = true;
            else if (a[i].startsWith("dano=")) {
                String w = normalizar(a[i].substring(5));
                nivelDano = Numeros.nivelDaPalavra(w);
                danoArma = nivelDano >= Numeros.INFINITO ? Double.valueOf(Double.POSITIVE_INFINITY) : valor(w);
                if (danoArma != null && nivelDano == Numeros.FINITO) literalDano = literal(w);
            }
        }
        int max = new ItemStack(item).getMaxStackSize();
        int restante = qtd;
        ItemStack exemplo = ItemStack.EMPTY;
        while (restante > 0) {
            ItemStack s = new ItemStack(item, Math.min(restante, max));
            if (enc > 0) encantarTudo(p.serverLevel(), s, enc);
            if (inq) s.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
            if (danoArma != null) Poderes.definirDano(s, danoArma, nivelDano, literalDano);
            restante -= s.getCount();
            if (exemplo.isEmpty()) exemplo = s.copy();
            dar(p, s);
        }
        MutableComponent extras = Component.empty();
        if (enc > 0) extras.append(Component.literal(" (")).append(msg("encantado")).append(Component.literal(")"));
        if (inq) extras.append(Component.literal(" (")).append(msg("inquebravel_curto")).append(Component.literal(")"));
        if (danoArma != null) extras.append(Component.literal(" (⚔ ")).append(Numeros.mostrar(danoArma, nivelDano, literalDano))
                .append(Component.literal(")"));
        ok(p, "recebeu", qtd, exemplo.getHoverName(), extras);
    }

    private static void invocarMob(ServerPlayer p, String[] a) {
        Optional<EntityType<?>> tipo = a.length > 1 ? EntityType.byString(a[1]) : Optional.empty();
        if (tipo.isEmpty()) { erro(p, "criatura_desconhecida"); return; }
        int qtd = Math.max(1, Math.min(inteiro(a, 2, 1), 100));
        Set<String> flags = new HashSet<>(Arrays.asList(a).subList(Math.min(3, a.length), a.length));
        BlockPos pos = posicaoLivre(alvo(p, 24.0));
        ServerLevel level = p.serverLevel();
        int feitos = 0;
        for (int i = 0; i < qtd; i++) {
            Entity e = tipo.get().spawn(level, pos, MobSpawnType.COMMAND);
            if (e == null) continue;
            feitos++;
            if (flags.contains("bebe") && e instanceof Mob m) m.setBaby(true);
            if (flags.contains("domado")) {
                if (e instanceof TamableAnimal t) t.tame(p);
                else if (e instanceof AbstractHorse h) h.tameWithName(p);
            }
            if (e instanceof LivingEntity le) {
                if (flags.contains("gigante")) atributo(le, Attributes.SCALE, 4.0);
                if (flags.contains("mini")) atributo(le, Attributes.SCALE, 0.3);
            }
        }
        if (feitos == 0) erro(p, "invocar_falhou");
        else ok(p, "invocado", feitos, tipo.get().getDescription());
    }

    private static Optional<Holder.Reference<MobEffect>> efeitoPorNome(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) return Optional.empty();
        return BuiltInRegistries.MOB_EFFECT.getHolder(ResourceKey.create(Registries.MOB_EFFECT, rl));
    }

    private static void efeitoPorId(ServerPlayer p, String[] a) {
        Optional<Holder.Reference<MobEffect>> ef = a.length > 1 ? efeitoPorNome(a[1]) : Optional.empty();
        if (ef.isEmpty()) { erro(p, "efeito_desconhecido"); return; }
        // qualquer número (1000, 1e100, infinito...): a regeneração do mod não tem limite
        double pedido = 1;
        String literal = null;
        if (a.length > 2) {
            String w = normalizar(a[2]);
            Double v = valor(w);
            if (v != null) {
                pedido = v;
                literal = literal(w);
            } else {
                pedido = inteiro(a, 2, 1);
            }
        }
        if (ef.get().value() == MobEffects.REGENERATION.value()) {
            Regeneracao.definir(p, Math.max(1, pedido), literal);
            return;
        }
        if (pedido > 256) responder(p, msg("efeito_limite_jogo").withStyle(ChatFormatting.GRAY));
        int nivel = (int) Math.max(1, Math.min(pedido, 256));
        p.addEffect(new MobEffectInstance(ef.get(), MobEffectInstance.INFINITE_DURATION, nivel - 1, true, false, true));
        ok(p, "efeito_nivel", ef.get().value().getDisplayName(), nivel);
    }

    private static void tirarEfeito(ServerPlayer p, String[] a) {
        Optional<Holder.Reference<MobEffect>> ef = a.length > 1 ? efeitoPorNome(a[1]) : Optional.empty();
        if (ef.isEmpty()) { erro(p, "efeito_desconhecido"); return; }
        if (ef.get().value() == MobEffects.REGENERATION.value()) Regeneracao.desligar(p);
        p.removeEffect(ef.get());
        ok(p, "efeito_off", ef.get().value().getDisplayName());
    }

    private static void encantarPorId(ServerPlayer p, String[] a) {
        ResourceLocation rl = a.length > 1 ? ResourceLocation.tryParse(a[1]) : null;
        if (rl == null) { erro(p, "encantamento_desconhecido"); return; }
        Registry<Enchantment> reg = p.serverLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        Optional<Holder.Reference<Enchantment>> h = reg.getHolder(ResourceKey.create(Registries.ENCHANTMENT, rl));
        if (h.isEmpty()) { erro(p, "encantamento_desconhecido"); return; }
        ItemStack mao = itemNaMao(p);
        if (mao.isEmpty()) return;
        double nivel = 10;
        String literal = null;
        if (a.length > 2) {
            String w = normalizar(a[2]);
            Double v = valor(w);
            if (v == null) {
                try {
                    v = Double.parseDouble(a[2]);
                } catch (NumberFormatException e) {
                    v = a[2].startsWith("inf") ? Double.POSITIVE_INFINITY : 10.0;
                }
            } else {
                literal = literal(w);
            }
            nivel = v;
        }
        if (Double.isNaN(nivel) || nivel < 1) {
            nivel = 1;
            literal = null;
        }
        Encantos.definir(mao, h.get(), nivel, literal);
        ok(p, "encantamento_aplicado", h.get().value().description(), Numeros.mostrar(nivel, Numeros.FINITO, literal));
    }

    private static void chuvaItem(ServerPlayer p, String[] a) {
        Item item = a.length > 1 ? itemPorId(a[1]) : null;
        if (item == null) { erro(p, "item_desconhecido"); return; }
        int qtd = Math.max(1, Math.min(inteiro(a, 2, 64), 512));
        ServerLevel level = p.serverLevel();
        RandomSource r = p.getRandom();
        for (int i = 0; i < qtd; i++) {
            double x = p.getX() + (r.nextDouble() - 0.5) * 20;
            double z = p.getZ() + (r.nextDouble() - 0.5) * 20;
            double y = p.getY() + 15 + r.nextDouble() * 10;
            level.addFreshEntity(new ItemEntity(level, x, y, z, new ItemStack(item)));
        }
        ok(p, "chova", new ItemStack(item).getHoverName());
    }

    private static void chuvaMob(ServerPlayer p, String[] a) {
        Optional<EntityType<?>> tipo = a.length > 1 ? EntityType.byString(a[1]) : Optional.empty();
        if (tipo.isEmpty()) { erro(p, "criatura_desconhecida"); return; }
        int qtd = Math.max(1, Math.min(inteiro(a, 2, 10), 100));
        ServerLevel level = p.serverLevel();
        RandomSource r = p.getRandom();
        for (int i = 0; i < qtd; i++) {
            BlockPos pos = BlockPos.containing(p.getX() + (r.nextDouble() - 0.5) * 20, p.getY() + 20, p.getZ() + (r.nextDouble() - 0.5) * 20);
            tipo.get().spawn(level, pos, MobSpawnType.COMMAND);
        }
        ok(p, "chova", tipo.get().getDescription());
    }

    private static Block blocoPorId(String id) {
        Item item = itemPorId(id);
        if (item instanceof BlockItem bi) return bi.getBlock();
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl != null && BuiltInRegistries.BLOCK.containsKey(rl)) return BuiltInRegistries.BLOCK.get(rl);
        return null;
    }

    private static void apagarEspecie(ServerPlayer p, String[] a) {
        Optional<EntityType<?>> tipo = a.length > 1 ? EntityType.byString(a[1]) : Optional.empty();
        if (tipo.isEmpty() || tipo.get() == EntityType.PLAYER) { erro(p, "criatura_desconhecida"); return; }
        int n = Existencia.apagarEspecie(p, tipo.get());
        ok(p, "especie_apagada", tipo.get().getDescription(), n);
    }

    private static void apagarUm(ServerPlayer p, String[] a) {
        Optional<EntityType<?>> tipo = a.length > 1 ? EntityType.byString(a[1]) : Optional.empty();
        if (tipo.isEmpty()) { erro(p, "criatura_desconhecida"); return; }
        Entity alvo = Alvos.umDoTipo(p, tipo.get(), 128.0);
        if (alvo == null) { erro(p, "nenhum_perto", tipo.get().getDescription()); return; }
        Component nome = alvo.getDisplayName();
        if (Existencia.apagarEntidade(alvo)) ok(p, "entidade_apagada", nome);
        else erro(p, "apagar_resistiu", nome);
    }

    private static void apagarPerto(ServerPlayer p, String[] a) {
        Optional<EntityType<?>> tipo = a.length > 1 ? EntityType.byString(a[1]) : Optional.empty();
        if (tipo.isEmpty() || tipo.get() == EntityType.PLAYER) { erro(p, "criatura_desconhecida"); return; }
        double raio = Math.max(1, Math.min(inteiro(a, 2, 32), 256));
        List<Entity> perto = p.serverLevel().getEntities((Entity) null, p.getBoundingBox().inflate(raio),
                x -> x.getType() == tipo.get() && !(x instanceof net.neoforged.neoforge.entity.PartEntity<?>));
        int n = 0;
        for (Entity e : perto) if (Existencia.apagarEntidade(e)) n++;
        if (perto.isEmpty()) erro(p, "nenhum_perto", tipo.get().getDescription());
        else ok(p, "apagados_perto", n, tipo.get().getDescription());
    }

    private static void apagarTipoBloco(ServerPlayer p, String[] a) {
        Block bloco = a.length > 1 ? blocoPorId(a[1]) : null;
        if (bloco == null) { erro(p, "nao_e_bloco"); return; }
        int n = Existencia.apagarTipoDeBloco(p.serverLevel(), p.blockPosition(), bloco, inteiro(a, 2, 16));
        ok(p, "blocos_apagados", n, bloco.getName());
    }

    private static void restaurarEspecie(ServerPlayer p, String[] a) {
        Optional<EntityType<?>> tipo = a.length > 1 ? EntityType.byString(a[1]) : Optional.empty();
        MinecraftServer server = p.getServer();
        if (tipo.isEmpty() || server == null) { erro(p, "criatura_desconhecida"); return; }
        if (Existencia.restaurarEspecie(server, tipo.get())) ok(p, "especie_restaurada", tipo.get().getDescription());
        else erro(p, "especie_nao_apagada", tipo.get().getDescription());
    }

    /** #regra <de|base> <para> <texto original> */
    private static void regra(ServerPlayer p, String[] a) {
        MinecraftServer server = p.getServer();
        if (server == null || a.length < 3) return;
        String texto = a.length > 3 ? String.join(" ", Arrays.copyOfRange(a, 3, a.length)) : "";
        ResourceKey<Level> dim = Dimensoes.doTexto(p, texto);
        if (dim == null) dim = p.level().dimension();
        String de = a[1].equals("base") ? "base" : idDeBloco(a[1]);
        String para = idDeBloco(a[2]);
        if (de == null || para == null) { erro(p, "nao_e_bloco"); return; }
        int n = Dimensoes.adicionarRegra(p, dim, de, para);
        if (n == 0) { erro(p, "regra_falhou"); return; }
        Block bPara = Dimensoes.bloco(para);
        Component nomeDe = de.equals("base") ? msg("terreno") : Dimensoes.bloco(de).getName();
        ok(p, "regra_ok", nomeDe, bPara == null ? Component.literal(para) : bPara.getName(), Dimensoes.nome(server, dim));
    }

    private static String idDeBloco(String id) {
        if (id.equals("minecraft:air") || id.equals("minecraft:water") || id.equals("minecraft:lava")) return id;
        Block b = blocoPorId(id);
        return b == null ? null : BuiltInRegistries.BLOCK.getKey(b).toString();
    }

    private static void colocarBloco(ServerPlayer p, String[] a) {
        Item item = a.length > 1 ? itemPorId(a[1]) : null;
        if (!(item instanceof BlockItem bloco)) { erro(p, "nao_e_bloco"); return; }
        BlockPos pos = posicaoLivre(alvo(p, 64.0));
        p.serverLevel().setBlockAndUpdate(pos, bloco.getBlock().defaultBlockState());
        ok(p, "colocado", new ItemStack(item).getHoverName());
    }
}
