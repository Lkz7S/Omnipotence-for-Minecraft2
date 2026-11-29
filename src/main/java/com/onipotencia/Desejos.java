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
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * O "cérebro" do Infinito. Entende frases em português:
 * - sinônimos e frases inteiras ("quero ficar invencível", "me deixa voar")
 * - negação ("não quero mais voar", "para de chover", "tira a super velocidade")
 * - números ("explosão 50", "xp 1000", "tp 100 64 200", "gigante 10")
 * - erros de digitação pequenos ("invensivel", "teleporta")
 *
 * Itens, criaturas, efeitos e encantamentos por nome chegam já traduzidos pelo cliente
 * como diretivas internas (#item, #mob, #efeito...), porque é o cliente que conhece os nomes.
 */
public final class Desejos {

    // =====================================================================
    // LINGUAGEM
    // =====================================================================

    /** Palavras que não mudam o sentido do pedido. */
    public static final Set<String> FILLER = conjunto(
            "por", "favor", "pfv", "pf", "porfavor", "agora", "ai", "mano", "cara", "eu", "quero", "queria",
            "gostaria", "desejo", "me", "mim", "deixa", "deixe", "faz", "faca", "fazer", "fique", "fica", "ficar",
            "ser", "seja", "esteja", "estar", "pra", "pro", "para", "o", "a", "os", "as", "um", "uma", "uns", "umas",
            "de", "do", "da", "dos", "das", "no", "na", "nos", "nas", "em", "com", "e", "que", "ja", "logo", "so",
            "tipo", "meu", "minha", "meus", "minhas", "vai", "va", "ir", "leva", "levar", "pode", "poderia",
            "quer", "vou", "entao", "isso", "aqui", "favorzinho", "please", "pls", "the", "i", "want", "to",
            "possivel", "consigo", "conseguir", "bem", "ate", "voce", "vc", "tu", "ele");

    /** Palavras que invertem o pedido ("não voar", "tirar invencibilidade"). */
    public static final Set<String> NEGACAO = conjunto(
            "nao", "parar", "pare", "desligar", "desliga", "desligue", "desativar", "desativa", "desative",
            "tirar", "tira", "tire", "remover", "remove", "remova", "sem", "cancelar", "cancela", "cancele",
            "off", "chega", "sair", "sai", "saia", "acabar", "acaba", "nunca", "desfazer", "desfaz");

    private static Set<String> conjunto(String... s) {
        return new HashSet<>(Arrays.asList(s));
    }

    public static String normalizar(String s) {
        String t = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        t = t.replaceAll("[^a-z0-9\\s\\-_:@~^.]", " ");
        return t.trim().replaceAll("\\s+", " ");
    }

    public static boolean ehNumero(String w) {
        return w.matches("-?\\d{1,9}");
    }

    /** Plural -> singular simples do português (aplicado igual em tudo, então só precisa ser consistente). */
    public static String singular(String w) {
        if (w.length() <= 3 || ehNumero(w) || !w.endsWith("s")) return w;
        int n = w.length();
        if (w.endsWith("oes") || w.endsWith("aes")) return w.substring(0, n - 3) + "ao";
        if (w.endsWith("ais")) return w.substring(0, n - 3) + "al";
        if (w.endsWith("eis")) return w.substring(0, n - 3) + "el";
        if (w.endsWith("ois")) return w.substring(0, n - 3) + "ol";
        if (w.endsWith("ns")) return w.substring(0, n - 2) + "m";
        if (w.endsWith("res") || w.endsWith("zes") || w.endsWith("ses")) return w.substring(0, n - 2);
        return w.substring(0, n - 1);
    }

    /** Texto normalizado -> palavras importantes, no singular. */
    public static List<String> tokens(String normalizado) {
        String t = " " + normalizado + " ";
        t = t.replace(" para de ", " parar ").replace(" pare de ", " parar ").replace(" chega de ", " parar ")
                .replace(" nao quero mais ", " nao ").replace(" nunca mais ", " nao ").replace(" nao quero ", " nao ")
                .replace(" nao vou mais ", " nao ");
        List<String> out = new ArrayList<>();
        for (String w : t.trim().split(" ")) {
            if (w.isEmpty() || FILLER.contains(w)) continue;
            out.add(singular(w));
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

    /** Palavras iguais, ou quase iguais (erro de digitação) se forem compridas. */
    public static boolean parecido(String a, String b) {
        if (a.equals(b)) return true;
        int min = Math.min(a.length(), b.length());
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

    private record Pedido(boolean ligar, List<Integer> numeros, String texto) {
        int numero(int padrao) {
            return numeros.isEmpty() ? padrao : numeros.get(0);
        }
    }

    private record Intencao(String id, boolean negavel, Acao acao) {}

    private record Gatilho(String frase, List<String> tokens, Intencao intencao, Boolean fixo) {}

    private record Entendimento(Intencao intencao, boolean ligar, List<Integer> numeros, boolean exato) {}

    private static final List<Gatilho> GATILHOS = new ArrayList<>();

    private static Intencao def(String id, boolean negavel, Acao acao, String... frases) {
        Intencao in = new Intencao(id, negavel, acao);
        gat(in, null, frases);
        return in;
    }

    /** fixo = true/false: a frase já diz se é ligar ou desligar (ignora negação). null = depende da negação. */
    private static void gat(Intencao in, Boolean fixo, String... frases) {
        for (String f : frases) {
            List<String> t = tokens(normalizar(f));
            if (!t.isEmpty()) GATILHOS.add(new Gatilho(f, t, in, fixo));
        }
    }

    static {
        // ---------------- Voo ----------------
        Intencao voo = def("voo", true, Desejos::voo, "voar", "voo", "asa", "fly", "voando", "planar");
        gat(voo, false, "pousar", "descer do ceu", "voltar ao chao");
        def("voo_rapido", false, (p, d) -> velocidadeVoo(p, 0.2F, "Voo turbo ativado."),
                "voo rapido", "voar rapido", "voar mais rapido", "voo turbo", "voo super rapido", "voar muito rapido");
        def("voo_normal", false, (p, d) -> velocidadeVoo(p, 0.05F, "Voo na velocidade normal."),
                "voo normal", "voar devagar", "voo lento", "voar normal", "velocidade voo normal");

        // ---------------- Imortalidade ----------------
        Intencao inv = def("invencivel", true, Desejos::invencivel,
                "invencivel", "imortal", "invencibilidade", "imortalidade", "deus", "modo deus", "god",
                "godmode", "intocavel", "imune");
        gat(inv, true, "nao morrer", "nunca morrer", "nao tomar dano", "sem dano", "nao levar dano");
        gat(inv, false, "vulneravel", "mortal", "sentir dor", "tomar dano", "levar dano", "poder morrer");

        // ---------------- Corpo ----------------
        def("curar", false, Desejos::curar, "curar", "cura", "vida", "vida cheia", "encher vida", "heal",
                "recuperar vida", "sarar", "regenerar vida", "me curar");
        def("comida", false, Desejos::saciar, "comida", "fome", "saciar", "comer", "alimentar", "matar fome",
                "food", "barriga cheia");
        def("xp", true, Desejos::xp, "xp", "experiencia", "nivel", "level", "exp", "nivel xp", "subir nivel");
        def("consertar", false, Desejos::consertar, "consertar", "reparar", "arrumar item", "conserta", "repara",
                "fix", "consertar tudo", "reparar item");
        def("limpar_efeitos", false, (p, d) -> { p.removeAllEffects(); ok(p, "Todos os efeitos foram removidos."); },
                "leite", "limpar efeito", "remover efeito", "tirar efeito", "sem efeito", "tirar todo efeito",
                "remover todo efeito", "limpar todo efeito");

        // Efeitos (ligam para sempre; com negação, removem)
        def("forca", true, (p, d) -> efeito(p, MobEffects.DAMAGE_BOOST, 9, "Super força", d.ligar()),
                "super forca", "forca", "forte", "super forte", "soco forte", "forca maxima");
        def("velocidade", true, (p, d) -> efeito(p, MobEffects.MOVEMENT_SPEED, 4, "Super velocidade", d.ligar()),
                "super velocidade", "velocidade", "rapido", "correr", "correr rapido", "speed", "flash", "super rapido");
        def("pulo", true, (p, d) -> efeito(p, MobEffects.JUMP, 3, "Super pulo", d.ligar()),
                "super pulo", "pulo", "pular", "pular alto", "salto", "super salto", "jump", "pulo alto");
        def("pressa", true, (p, d) -> efeito(p, MobEffects.DIG_SPEED, 9, "Mineração instantânea", d.ligar()),
                "minerar rapido", "pressa", "haste", "quebrar rapido", "mineracao rapida", "minerar", "quebrar bloco rapido");
        def("visao", true, (p, d) -> efeito(p, MobEffects.NIGHT_VISION, 0, "Visão noturna", d.ligar()),
                "visao noturna", "enxergar escuro", "ver escuro", "night vision", "enxergar", "visao");
        def("agua", true, (p, d) -> efeito(p, MobEffects.WATER_BREATHING, 0, "Respiração aquática", d.ligar()),
                "respirar agua", "respirar debaixo agua", "respiracao aquatica", "respirar embaixo agua", "respirar");
        Intencao invis = def("invisivel", true, (p, d) -> efeito(p, MobEffects.INVISIBILITY, 0, "Invisibilidade", d.ligar()),
                "invisivel", "invisibilidade", "sumir", "desaparecer");
        gat(invis, false, "aparecer", "visivel", "ficar visivel", "reaparecer");
        def("brilho", true, (p, d) -> efeito(p, MobEffects.GLOWING, 0, "Brilho", d.ligar()),
                "brilhar", "brilho", "aura", "glowing", "brilhante");
        def("fogo", true, (p, d) -> efeito(p, MobEffects.FIRE_RESISTANCE, 0, "Imunidade ao fogo", d.ligar()),
                "resistencia fogo", "imune fogo", "nadar lava", "resistente fogo", "nao queimar");
        def("sorte", true, (p, d) -> efeito(p, MobEffects.LUCK, 4, "Sorte", d.ligar()), "sorte", "sortudo");

        // ---------------- Tamanho e física ----------------
        def("gigante", true, (p, d) -> tamanho(p, d.ligar() ? d.numero(5) : 1),
                "gigante", "enorme", "grande", "crescer", "tita", "titan", "gigantesco", "aumentar tamanho");
        def("pequeno", true, (p, d) -> tamanho(p, d.ligar() ? 0.25 : 1),
                "pequeno", "mini", "minusculo", "encolher", "formiga", "diminuir", "pequenininho", "diminuir tamanho");
        def("tamanho", false, (p, d) -> tamanho(p, d.numero(1)),
                "tamanho", "tamanho normal", "altura normal", "voltar tamanho", "tamanho original");
        def("sem_gravidade", false, (p, d) -> gravidade(p, 0.01, "Você flutua como na Lua."),
                "sem gravidade", "gravidade zero", "zero gravidade", "lua", "gravidade lunar", "flutuar",
                "baixa gravidade", "gravidade baixa", "tirar gravidade", "desligar gravidade", "desliga gravidade",
                "desativar gravidade", "sem peso");
        def("super_gravidade", false, (p, d) -> gravidade(p, 0.3, "Gravidade esmagadora."),
                "super gravidade", "gravidade alta", "gravidade forte", "pesado", "mais gravidade");
        def("gravidade_normal", false, (p, d) -> gravidade(p, 0.08, "Gravidade normal."),
                "gravidade normal", "voltar gravidade", "gravidade");
        Intencao alc = def("alcance", true, (p, d) -> alcance(p, d.ligar()),
                "alcance", "alcance infinito", "braco longo", "alcance longo", "pegar longe", "alcance maior", "longe");
        gat(alc, false, "alcance normal");
        Intencao vmax = def("vida_max", true, (p, d) -> vidaMaxima(p, d.ligar() ? d.numero(50) : 10),
                "vida maxima", "mais vida", "mais coracao", "coracao", "vida extra", "coracao extra");
        gat(vmax, false, "vida normal", "coracao normal");

        // ---------------- Modos de jogo ----------------
        def("criativo", true, (p, d) -> modo(p, d.ligar() ? GameType.CREATIVE : GameType.SURVIVAL),
                "criativo", "modo criativo", "creative", "gm1");
        def("sobrevivencia", true, (p, d) -> modo(p, d.ligar() ? GameType.SURVIVAL : GameType.CREATIVE),
                "sobrevivencia", "modo sobrevivencia", "survival", "sobreviver", "gm0");
        def("espectador", true, (p, d) -> modo(p, d.ligar() ? GameType.SPECTATOR : GameType.SURVIVAL),
                "espectador", "modo espectador", "spectator", "fantasma", "atravessar parede", "noclip", "gm3");
        def("aventura", true, (p, d) -> modo(p, d.ligar() ? GameType.ADVENTURE : GameType.SURVIVAL),
                "aventura", "modo aventura", "adventure", "gm2");

        // ---------------- Tempo ----------------
        def("dia", false, (p, d) -> hora(p, 1000L, "Faça-se a luz."),
                "dia", "manha", "amanhecer", "de dia", "faca-se a luz", "faca se luz", "day", "clarear");
        def("meio_dia", false, (p, d) -> hora(p, 6000L, "O sol está no ponto mais alto."),
                "meio dia", "meio-dia", "meiodia", "noon");
        def("tarde", false, (p, d) -> hora(p, 12000L, "O sol começa a se pôr."),
                "tarde", "entardecer", "por-do-sol", "sunset", "fim de tarde");
        def("noite", false, (p, d) -> hora(p, 13000L, "Que venha a noite."),
                "noite", "anoitecer", "escurecer", "night", "de noite");
        def("meia_noite", false, (p, d) -> hora(p, 18000L, "Meia-noite."), "meia noite", "meia-noite", "midnight");
        def("parar_tempo", false, (p, d) -> cicloDia(p, false),
                "parar tempo", "congelar tempo", "tempo parado", "dia eterno", "parar relogio", "congelar dia",
                "noite eterna", "pausar tempo");
        def("voltar_tempo", false, (p, d) -> cicloDia(p, true),
                "voltar tempo", "descongelar tempo", "tempo normal", "liberar tempo", "continuar tempo", "despausar tempo");

        // ---------------- Clima ----------------
        def("sol", false, (p, d) -> clima(p, false, false, "O céu se abre."),
                "sol", "ceu limpo", "tempo bom", "limpar clima", "limpar ceu", "parar chuva", "sem chuva",
                "tempo limpo", "ensolarado");
        def("chuva", true, (p, d) -> {
            if (d.ligar()) clima(p, true, false, "Que chova.");
            else clima(p, false, false, "A chuva para.");
        }, "chuva", "chover", "rain", "chuvoso");
        def("tempestade", true, (p, d) -> {
            if (d.ligar()) clima(p, true, true, "Que os céus rujam.");
            else clima(p, false, false, "A tempestade se acalma.");
        }, "tempestade", "trovao", "trovoada", "thunder", "temporal");

        // ---------------- Dificuldade e regras ----------------
        def("pacifico", false, (p, d) -> dificuldade(p, Difficulty.PEACEFUL),
                "pacifico", "peaceful", "sem monstro", "modo pacifico", "dificuldade pacifica");
        def("facil", false, (p, d) -> dificuldade(p, Difficulty.EASY), "facil", "easy", "dificuldade facil");
        def("normal_dif", false, (p, d) -> dificuldade(p, Difficulty.NORMAL), "dificuldade normal", "dificuldade media");
        def("dificil", false, (p, d) -> dificuldade(p, Difficulty.HARD),
                "dificil", "hard", "dificuldade dificil", "modo dificil", "hardcore");
        Intencao keep = def("manter_inv", true, (p, d) -> regra(p, GameRules.RULE_KEEPINVENTORY, d.ligar(), "Manter inventário ao morrer"),
                "manter inventario", "keep inventory", "keepinventory", "manter item");
        gat(keep, true, "nao perder item", "nao perder inventario");
        def("camera_lenta", false, (p, d) -> comando(p, "tick rate 5"),
                "camera lenta", "slow motion", "jogo lento", "tempo lento", "camera lento", "camara lenta");
        def("acelerar", false, (p, d) -> comando(p, "tick rate " + Math.max(1, Math.min(d.numero(100), 1000))),
                "acelerar jogo", "acelerar tempo", "jogo rapido", "tempo rapido", "acelerar", "fast forward");
        def("tick_normal", false, (p, d) -> comando(p, "tick rate 20"),
                "velocidade normal", "jogo normal", "tick normal", "velocidade jogo normal");

        // ---------------- Viagem (antes do teletransporte) ----------------
        def("nether", false, (p, d) -> irNether(p), "nether", "inferno", "portal nether", "dimensao nether");
        def("end", false, (p, d) -> irEnd(p), "end", "the end", "fim", "dimensao end", "portal end");
        def("overworld", false, (p, d) -> irOverworld(p),
                "overworld", "mundo normal", "mundo principal", "voltar mundo", "mundo real", "superficie mundo",
                "sair nether", "tira nether", "tirar nether", "sair end", "tira end", "tirar end");
        def("spawn", false, (p, d) -> irSpawn(p), "spawn", "ponto inicial", "inicio", "voltar spawn");
        def("casa", false, (p, d) -> irCasa(p), "casa", "lar", "voltar casa", "ponto respawn", "home");
        def("subir", false, (p, d) -> subir(p), "subir", "superficie", "topo", "cima", "sair caverna", "ceu");
        def("teleportar", false, Desejos::teleportar,
                "teleportar", "teleporte", "teletransportar", "teletransporte", "tp", "ir ali", "teleporta", "la", "ali");
        def("plataforma", false, Desejos::plataforma, "plataforma", "chao", "criar chao", "ponte", "piso");

        // ---------------- Poderes divinos ----------------
        def("raio", false, (p, d) -> raios(p, d.numero(1)),
                "raio", "relampago", "lightning", "castigo divino", "fulminar", "raio ali");
        def("explosao", false, (p, d) -> explosao(p, d.numero(6)),
                "explosao", "explodir", "boom", "bomba", "kaboom", "explode", "detonar");
        def("meteoros", false, (p, d) -> meteoros(p, d.numero(20)),
                "chuva meteoro", "meteoro", "chuva tnt", "bombardeio", "apocalipse", "chuva fogo", "bombardear");
        def("julgamento", false, (p, d) -> julgamento(p, d.numero(64)),
                "matar monstro", "julgamento", "julgamento divino", "matar mob", "matar inimigo", "matar hostil",
                "exterminar monstro", "limpar monstro", "eliminar monstro", "matar mob hostil", "mata monstro",
                "mate monstro", "mata mob", "mate mob", "mata inimigo");
        def("matar_tudo", false, (p, d) -> matarTudo(p, d.numero(64)),
                "matar tudo", "matar todo", "destruir tudo", "exterminar tudo", "genocidio", "matar geral",
                "eliminar tudo", "matar todo mundo", "mata tudo", "mate tudo", "mata todo", "mata geral");

        // ---------------- Itens ----------------
        def("inquebravel", false, Desejos::inquebravel,
                "inquebravel", "indestrutivel", "unbreakable", "nunca quebrar", "item inquebravel");
        def("encantar", false, Desejos::encantarMao,
                "encantar", "encantar tudo", "encantamento", "encantar item", "enchant", "encanta",
                "encantar supremo", "encantamento supremo", "encantar maximo");
        def("duplicar", false, Desejos::duplicar,
                "duplicar", "clonar", "copiar", "duplica", "clonar item", "dobrar item", "copiar item");
        def("encher", false, Desejos::encher,
                "encher", "encher stack", "completar stack", "mais desse", "stack cheio", "encher pilha");
        def("limpar_inv", false, Desejos::limparInventario,
                "limpar inventario", "esvaziar inventario", "limpar mochila", "apagar inventario", "clear", "limpar inv");

        // ---------------- Outros ----------------
        def("status", false, Desejos::status, "status", "meus poderes", "estado", "quem sou eu", "meu status");
        def("desativar", false, Desejos::abdicar,
                "desativar onipotencia", "abdicar", "virar mortal", "deixar ser onipotente", "perder poder",
                "renunciar", "remover onipotencia", "tirar onipotencia", "nao onipotente", "sair onipotencia",
                "deixar onipotencia", "desligar onipotencia");
        def("ajuda", false, Desejos::ajuda,
                "ajuda", "help", "comando", "lista", "posso fazer", "como funciona", "socorro", "o que posso pedir");

        // Frases mais longas têm prioridade ("voar mais rápido" antes de "voar")
        GATILHOS.sort(Comparator.comparingInt((Gatilho g) -> -g.tokens().size()));
    }

    private Desejos() {}

    private static Optional<Entendimento> entender(String texto) {
        List<String> toks = tokens(normalizar(texto));
        if (toks.isEmpty()) return Optional.empty();

        List<Integer> numeros = new ArrayList<>();
        List<String> semNum = new ArrayList<>();
        boolean negado = false;
        for (String t : toks) {
            if (ehNumero(t)) {
                try { numeros.add(Integer.parseInt(t)); } catch (NumberFormatException ignored) {}
            } else {
                semNum.add(t);
                if (NEGACAO.contains(t)) negado = true;
            }
        }
        List<String> semNeg = new ArrayList<>();
        for (String t : semNum) if (!NEGACAO.contains(t)) semNeg.add(t);

        for (Gatilho g : GATILHOS) {
            if (!contemEmOrdem(semNum, g.tokens())) continue;
            boolean exato = iguais(semNum, g.tokens()) || (g.fixo() == null && iguais(semNeg, g.tokens()));
            boolean ligar = g.fixo() != null ? g.fixo() : !(negado && g.intencao().negavel());
            return Optional.of(new Entendimento(g.intencao(), ligar, numeros, exato));
        }
        return Optional.empty();
    }

    /** Usado pelo cliente: 2 = pedido reconhecido exatamente, 1 = parcialmente, 0 = não é uma palavra-chave. */
    public static int nivelDeEntendimento(String texto) {
        Optional<Entendimento> e = entender(texto);
        if (e.isEmpty()) return 0;
        return e.get().exato() ? 2 : 1;
    }

    // =====================================================================
    // ENTRADA PRINCIPAL
    // =====================================================================

    public static void processar(ServerPlayer p, String bruto) {
        if (!ModAttachments.get(p).onipotente()) {
            erro(p, "Você não é onipotente.");
            return;
        }
        String texto = bruto.trim();
        if (texto.isEmpty()) return;
        try {
            processarSeguro(p, texto);
        } catch (Exception e) {
            erro(p, "Algo deu errado ao realizar \"" + texto + "\": " + e.getMessage());
        }
    }

    private static void processarSeguro(ServerPlayer p, String texto) {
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

        String primeira = texto.split("\\s+")[0].toLowerCase(Locale.ROOT);
        MinecraftServer server = p.getServer();
        boolean ehComando = server != null && !primeira.equals("me")
                && server.getCommands().getDispatcher().getRoot().getChild(primeira) != null;

        Optional<Entendimento> e = entender(texto);
        if (ehComando && (e.isEmpty() || !e.get().exato() || texto.matches(".*[@~^:{\\[].*"))) {
            comando(p, texto);
            return;
        }
        if (e.isPresent()) {
            Entendimento en = e.get();
            en.intencao().acao().executar(p, new Pedido(en.ligar(), en.numeros(), normalizar(texto)));
            return;
        }
        naoEntendi(p, texto);
    }

    private static void naoEntendi(ServerPlayer p, String texto) {
        String alvo = String.join(" ", tokens(normalizar(texto)));
        String melhor = null;
        int melhorDist = Integer.MAX_VALUE;
        for (Gatilho g : GATILHOS) {
            int dist = levenshtein(alvo, String.join(" ", g.tokens()));
            if (dist < melhorDist) {
                melhorDist = dist;
                melhor = g.frase();
            }
        }
        Component msg = Component.literal("Nem a onipotência entendeu \"" + texto + "\".").withStyle(ChatFormatting.GRAY);
        responder(p, msg);
        if (melhor != null && melhorDist <= Math.max(2, alvo.length() / 3)) {
            responder(p, Component.literal("Você quis dizer: ").withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(melhor).withStyle(ChatFormatting.YELLOW))
                    .append(Component.literal("?").withStyle(ChatFormatting.GRAY)));
        }
        responder(p, Component.literal("Escreva ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal("ajuda").withStyle(ChatFormatting.GOLD))
                .append(Component.literal(" para ver exemplos. Itens, criaturas e efeitos precisam do nome que aparece no jogo.")
                        .withStyle(ChatFormatting.GRAY)));
    }

    // =====================================================================
    // RESPOSTAS
    // =====================================================================

    public static void responder(ServerPlayer p, Component c) {
        PacketDistributor.sendToPlayer(p, new RespostaPayload(c));
    }

    private static void ok(ServerPlayer p, String msg) {
        responder(p, Component.literal("✦ " + msg).withStyle(ChatFormatting.GOLD));
    }

    private static void ok(ServerPlayer p, Component msg) {
        responder(p, Component.literal("✦ ").withStyle(ChatFormatting.GOLD).append(msg));
    }

    private static void erro(ServerPlayer p, String msg) {
        responder(p, Component.literal(msg).withStyle(ChatFormatting.RED));
    }

    /** Executa um comando com permissão máxima (funciona sem cheats). A resposta aparece na tela do Infinito. */
    private static void comando(ServerPlayer p, String cmd) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        CommandSource captor = new CommandSource() {
            @Override public void sendSystemMessage(Component c) { responder(p, c); }
            @Override public boolean acceptsSuccess() { return true; }
            @Override public boolean acceptsFailure() { return true; }
            @Override public boolean shouldInformAdmins() { return false; }
        };
        CommandSourceStack fonte = p.createCommandSourceStack().withSource(captor).withPermission(4);
        server.getCommands().performPrefixedCommand(fonte, cmd);
    }

    // =====================================================================
    // AÇÕES
    // =====================================================================

    private static void voo(ServerPlayer p, Pedido d) {
        ModAttachments.set(p, ModAttachments.get(p).comVoo(d.ligar()));
        if (d.ligar()) {
            p.getAbilities().mayfly = true;
            p.onUpdateAbilities();
            ok(p, "Você pode voar. Pule duas vezes para decolar.");
            return;
        }
        p.getAbilities().flying = false;
        if (!p.isCreative() && !p.isSpectator()) p.getAbilities().mayfly = false;
        p.onUpdateAbilities();
        if (p.isCreative() || p.isSpectator()) {
            ok(p, "Você pousou. (No criativo o jogo sempre deixa voar; peça \"sobrevivência\" para perder as asas de vez.)");
        } else {
            ok(p, "Você voltou ao chão.");
        }
    }

    private static void velocidadeVoo(ServerPlayer p, float v, String msg) {
        p.getAbilities().setFlyingSpeed(v);
        p.onUpdateAbilities();
        ok(p, msg);
    }

    private static void invencivel(ServerPlayer p, Pedido d) {
        ModAttachments.set(p, ModAttachments.get(p).comInvencivel(d.ligar()));
        if (d.ligar()) {
            p.setHealth(p.getMaxHealth());
            ok(p, "Você é IMORTAL. Nem o vazio, nem o /kill, nem nada pode te matar.");
        } else {
            ok(p, "Você voltou a ser vulnerável.");
        }
    }

    private static void curar(ServerPlayer p, Pedido d) {
        p.setHealth(p.getMaxHealth());
        p.getFoodData().setFoodLevel(20);
        p.getFoodData().setSaturation(20.0F);
        p.clearFire();
        p.setAirSupply(p.getMaxAirSupply());
        ok(p, "Curado por completo.");
    }

    private static void saciar(ServerPlayer p, Pedido d) {
        p.getFoodData().setFoodLevel(20);
        p.getFoodData().setSaturation(20.0F);
        ok(p, "Fome saciada.");
    }

    private static void xp(ServerPlayer p, Pedido d) {
        if (!d.ligar()) {
            p.setExperienceLevels(0);
            ok(p, "Experiência zerada.");
            return;
        }
        int n = Math.max(1, Math.min(d.numero(100), 100000));
        p.giveExperienceLevels(n);
        ok(p, "+" + n + " níveis de experiência.");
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
        ok(p, n + " itens consertados.");
    }

    private static void efeito(ServerPlayer p, Holder<MobEffect> efeito, int amp, String nome, boolean ligar) {
        if (ligar) {
            p.addEffect(new MobEffectInstance(efeito, MobEffectInstance.INFINITE_DURATION, amp, true, false, true));
            ok(p, nome + " ativado(a) para sempre.");
        } else {
            p.removeEffect(efeito);
            ok(p, nome + " removido(a).");
        }
    }

    private static void atributo(LivingEntity e, Holder<Attribute> attr, double valor) {
        AttributeInstance a = e.getAttribute(attr);
        if (a != null) a.setBaseValue(valor);
    }

    private static void tamanho(ServerPlayer p, double v) {
        double t = Math.max(0.0625, Math.min(16.0, v));
        atributo(p, Attributes.SCALE, t);
        ok(p, t == 1.0 ? "Tamanho normal." : "Seu tamanho agora é " + t + "x.");
    }

    private static void gravidade(ServerPlayer p, double g, String msg) {
        atributo(p, Attributes.GRAVITY, g);
        ok(p, msg);
    }

    private static void alcance(ServerPlayer p, boolean ligar) {
        atributo(p, Attributes.BLOCK_INTERACTION_RANGE, ligar ? 64.0 : 4.5);
        atributo(p, Attributes.ENTITY_INTERACTION_RANGE, ligar ? 64.0 : 3.0);
        ok(p, ligar ? "Seu braço alcança 64 blocos." : "Alcance normal.");
    }

    private static void vidaMaxima(ServerPlayer p, int coracoes) {
        int c = Math.max(1, Math.min(coracoes, 512));
        atributo(p, Attributes.MAX_HEALTH, c * 2.0);
        p.setHealth(p.getMaxHealth());
        ok(p, "Vida máxima: " + c + " corações.");
    }

    private static void modo(ServerPlayer p, GameType tipo) {
        p.setGameMode(tipo);
        if (ModAttachments.get(p).voo()) {
            p.getAbilities().mayfly = true;
            p.onUpdateAbilities();
        }
        ok(p, Component.literal("Modo de jogo: ").append(tipo.getLongDisplayName()));
    }

    private static void hora(ServerPlayer p, long horaDoDia, String msg) {
        ServerLevel level = p.serverLevel();
        long agora = level.getDayTime();
        long base = agora - (agora % 24000L);
        long novo = base + horaDoDia;
        if (novo < agora) novo += 24000L;
        level.setDayTime(novo);
        ok(p, msg);
    }

    private static void cicloDia(ServerPlayer p, boolean ativo) {
        regraSilenciosa(p, GameRules.RULE_DAYLIGHT, ativo);
        ok(p, ativo ? "O tempo volta a correr." : "O tempo parou.");
    }

    private static void clima(ServerPlayer p, boolean chuva, boolean trovao, String msg) {
        ServerLevel level = p.serverLevel();
        if (chuva) level.setWeatherParameters(0, 12000, true, trovao);
        else level.setWeatherParameters(12000, 0, false, false);
        ok(p, msg);
    }

    private static void dificuldade(ServerPlayer p, Difficulty dif) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        server.setDifficulty(dif, true);
        ok(p, Component.literal("Dificuldade: ").append(dif.getDisplayName()));
    }

    private static void regraSilenciosa(ServerPlayer p, GameRules.Key<GameRules.BooleanValue> chave, boolean valor) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        server.getGameRules().getRule(chave).set(valor, server);
    }

    private static void regra(ServerPlayer p, GameRules.Key<GameRules.BooleanValue> chave, boolean valor, String nome) {
        regraSilenciosa(p, chave, valor);
        ok(p, nome + ": " + (valor ? "ligado" : "desligado") + ".");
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
        if (d.numeros().size() >= 3) {
            p.teleportTo(d.numeros().get(0) + 0.5, d.numeros().get(1), d.numeros().get(2) + 0.5);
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

    private static void viajar(ServerPlayer p, ServerLevel destino, BlockPos pos, String msg) {
        efeitoTeleporte(p);
        p.teleportTo(destino, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, p.getYRot(), p.getXRot());
        p.resetFallDistance();
        ok(p, msg);
    }

    private static int superficie(ServerLevel level, int x, int z) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    private static void irNether(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        ServerLevel nether = server == null ? null : server.getLevel(Level.NETHER);
        if (nether == null) { erro(p, "O Nether não existe neste mundo."); return; }
        int x = (int) Math.floor(p.getX() / 8.0);
        int z = (int) Math.floor(p.getZ() / 8.0);
        viajar(p, nether, lugarSeguro(nether, x, z, 118), "Bem-vindo ao Nether.");
    }

    private static void irEnd(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        ServerLevel end = server == null ? null : server.getLevel(Level.END);
        if (end == null) { erro(p, "O End não existe neste mundo."); return; }
        viajar(p, end, lugarSeguro(end, 10, 0, 120), "Bem-vindo ao End.");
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
        viajar(p, mundo, new BlockPos(x, superficie(mundo, x, z), z), "De volta ao mundo normal.");
    }

    private static void irSpawn(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        ServerLevel mundo = server.overworld();
        BlockPos spawn = mundo.getSharedSpawnPos();
        viajar(p, mundo, new BlockPos(spawn.getX(), superficie(mundo, spawn.getX(), spawn.getZ()), spawn.getZ()), "Você está no spawn.");
    }

    private static void irCasa(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        BlockPos casa = p.getRespawnPosition();
        ServerLevel dim = server == null ? null : server.getLevel(p.getRespawnDimension());
        if (casa == null || dim == null) {
            ok(p, "Você ainda não tem uma cama/âncora, então vou te levar ao spawn.");
            irSpawn(p);
            return;
        }
        viajar(p, dim, casa.above(), "Lar, doce lar.");
    }

    private static void subir(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        int y = superficie(level, p.getBlockX(), p.getBlockZ());
        efeitoTeleporte(p);
        p.teleportTo(p.getBlockX() + 0.5, y, p.getBlockZ() + 0.5);
        p.resetFallDistance();
        ok(p, "Você subiu até o topo.");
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
        ok(p, "Uma plataforma surgiu sob seus pés.");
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

    private static void meteoros(ServerPlayer p, int n) {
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
        ok(p, "Que chovam meteoros!");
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
        ok(p, alvos.size() + " criaturas hostis foram julgadas.");
    }

    private static void matarTudo(ServerPlayer p, int raioBusca) {
        ServerLevel level = p.serverLevel();
        double r = Math.max(1, Math.min(raioBusca, 512));
        List<LivingEntity> alvos = level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r),
                e -> !(e instanceof Player) && e.isAlive());
        for (LivingEntity e : alvos) e.kill();
        ok(p, alvos.size() + " criaturas foram eliminadas.");
    }

    // ---------------- Itens ----------------

    private static ItemStack itemNaMao(ServerPlayer p) {
        ItemStack mao = p.getMainHandItem();
        if (mao.isEmpty()) erro(p, "Segure um item na mão principal primeiro.");
        return mao;
    }

    private static void inquebravel(ServerPlayer p, Pedido d) {
        ItemStack mao = itemNaMao(p);
        if (mao.isEmpty()) return;
        mao.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
        ok(p, Component.empty().append(mao.getHoverName()).append(Component.literal(" agora é inquebrável.")));
    }

    private static int encantarTudo(ServerLevel level, ItemStack stack, int nivel) {
        Registry<Enchantment> reg = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        int n = 0;
        for (Holder.Reference<Enchantment> h : reg.holders().toList()) {
            if (h.is(EnchantmentTags.CURSE)) continue;
            if (!h.value().canEnchant(stack)) continue;
            stack.enchant(h, nivel);
            n++;
        }
        return n;
    }

    private static void encantarMao(ServerPlayer p, Pedido d) {
        ItemStack mao = itemNaMao(p);
        if (mao.isEmpty()) return;
        boolean supremo = d.texto().contains("suprem") || d.texto().contains("maxim");
        int nivel = supremo ? 255 : Math.max(1, Math.min(d.numero(10), 255));
        int n = encantarTudo(p.serverLevel(), mao, nivel);
        if (n == 0) erro(p, "Esse item não aceita encantamentos. Tente: encantar com afiação 10");
        else ok(p, n + " encantamentos nível " + nivel + " aplicados.");
    }

    private static void duplicar(ServerPlayer p, Pedido d) {
        ItemStack mao = itemNaMao(p);
        if (mao.isEmpty()) return;
        ItemStack copia = mao.copy();
        copia.setCount(Math.max(1, Math.min(d.numero(mao.getCount()), mao.getMaxStackSize())));
        dar(p, copia);
        ok(p, "Item duplicado.");
    }

    private static void encher(ServerPlayer p, Pedido d) {
        ItemStack mao = itemNaMao(p);
        if (mao.isEmpty()) return;
        mao.setCount(mao.getMaxStackSize());
        ok(p, "Pilha cheia.");
    }

    private static void limparInventario(ServerPlayer p, Pedido d) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (!p.getInventory().getItem(i).is(ModItems.INFINITO.get())) {
                p.getInventory().setItem(i, ItemStack.EMPTY);
            }
        }
        ok(p, "Inventário limpo (o Infinito ficou).");
    }

    private static void dar(ServerPlayer p, ItemStack s) {
        p.getInventory().add(s);
        if (!s.isEmpty()) p.drop(s, false);
    }

    // ---------------- Estado ----------------

    private static void status(ServerPlayer p, Pedido d) {
        EstadoOnipotente e = ModAttachments.get(p);
        responder(p, Component.literal("═══ Seu estado ═══").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        linha(p, "Onipotente", e.onipotente() ? "sim" : "não");
        linha(p, "Voo", e.voo() ? "ligado" : "desligado");
        linha(p, "Imortal", e.invencivel() ? "sim (nada te mata)" : "não");
        AttributeInstance escala = p.getAttribute(Attributes.SCALE);
        linha(p, "Tamanho", escala == null ? "1.0x" : escala.getBaseValue() + "x");
        linha(p, "Vida máxima", (int) (p.getMaxHealth() / 2) + " corações");
    }

    private static void linha(ServerPlayer p, String nome, String valor) {
        responder(p, Component.literal("  " + nome + ": ").withStyle(ChatFormatting.YELLOW)
                .append(Component.literal(valor).withStyle(ChatFormatting.WHITE)));
    }

    private static void abdicar(ServerPlayer p, Pedido d) {
        ModAttachments.set(p, EstadoOnipotente.MORTAL);
        if (!p.isCreative() && !p.isSpectator()) {
            p.getAbilities().mayfly = false;
            p.getAbilities().flying = false;
        }
        p.getAbilities().setFlyingSpeed(0.05F);
        p.onUpdateAbilities();
        atributo(p, Attributes.SCALE, 1.0);
        atributo(p, Attributes.GRAVITY, 0.08);
        atributo(p, Attributes.BLOCK_INTERACTION_RANGE, 4.5);
        atributo(p, Attributes.ENTITY_INTERACTION_RANGE, 3.0);
        atributo(p, Attributes.MAX_HEALTH, 20.0);
        p.removeAllEffects();
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (p.getInventory().getItem(i).is(ModItems.INFINITO.get())) {
                p.getInventory().setItem(i, ItemStack.EMPTY);
            }
        }
        responder(p, Component.literal("Você abriu mão da onipotência e voltou a ser mortal.")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }

    private static void ajuda(ServerPlayer p, Pedido d) {
        responder(p, Component.literal("═══ O que o Onipotente pode pedir ═══").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        topico(p, "Poderes", "voar · parar de voar · voo rápido · invencível · vulnerável · gigante · pequeno · tamanho 3 · sem gravidade · alcance infinito · vida máxima 100");
        topico(p, "Corpo", "curar · comida · xp 500 · super força · super velocidade · super pulo · visão noturna · invisível · limpar efeitos · qualquer efeito: regeneração 5, tirar lentidão");
        topico(p, "Itens", "espada de diamante · 64 diamantes · picareta encantada inquebrável · encantar · encantar com afiação 50 · inquebrável · duplicar · encher · consertar · limpar inventário");
        topico(p, "Criaturas", "invocar lobo domado · 5 vacas bebê · zumbi gigante · matar zumbis · matar monstros · matar tudo");
        topico(p, "Mundo", "dia · noite · meio-dia · parar o tempo · sol · chuva · tempestade · pacífico · difícil · manter inventário · câmera lenta · acelerar o jogo");
        topico(p, "Destruição", "raio · raio 10 · explosão 20 · chuva de meteoros · chuva de diamantes · chuva de porcos · colocar bloco de ouro");
        topico(p, "Viagem", "teleportar (para onde você olha) · tp 100 64 200 · nether · end · mundo normal · spawn · casa · subir · plataforma");
        topico(p, "Comandos", "qualquer comando, com ou sem / (ex: time set day, give @s elytra) — funciona sem cheats");
        topico(p, "Vários de uma vez", "voar, invencível e uma espada de diamante");
        topico(p, "Outros", "status · desativar onipotência · tecla I abre esta tela");
    }

    private static void topico(ServerPlayer p, String nome, String exemplos) {
        responder(p, Component.literal(nome + ": ").withStyle(ChatFormatting.YELLOW)
                .append(Component.literal(exemplos).withStyle(ChatFormatting.GRAY)));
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
            case "#chuva" -> chuvaItem(p, a);
            case "#chuvamob" -> chuvaMob(p, a);
            case "#bloco" -> colocarBloco(p, a);
            default -> naoEntendi(p, texto);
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
        if (item == null) { erro(p, "Item desconhecido."); return; }
        int qtd = Math.max(1, Math.min(inteiro(a, 2, 1), 6400));
        int enc = 0;
        boolean inq = false;
        for (int i = 3; i < a.length; i++) {
            if (a[i].startsWith("enc=")) enc = Math.max(0, Math.min(inteiro(new String[]{a[i].substring(4)}, 0, 10), 255));
            else if (a[i].equals("inq")) inq = true;
        }
        int max = new ItemStack(item).getMaxStackSize();
        int restante = qtd;
        ItemStack exemplo = ItemStack.EMPTY;
        while (restante > 0) {
            ItemStack s = new ItemStack(item, Math.min(restante, max));
            if (enc > 0) encantarTudo(p.serverLevel(), s, enc);
            if (inq) s.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
            restante -= s.getCount();
            if (exemplo.isEmpty()) exemplo = s.copy();
            dar(p, s);
        }
        ok(p, Component.literal("Você recebeu " + qtd + "x ").append(exemplo.getHoverName())
                .append(Component.literal((enc > 0 ? " (encantado)" : "") + (inq ? " (inquebrável)" : ""))));
    }

    private static void invocarMob(ServerPlayer p, String[] a) {
        Optional<EntityType<?>> tipo = a.length > 1 ? EntityType.byString(a[1]) : Optional.empty();
        if (tipo.isEmpty()) { erro(p, "Criatura desconhecida."); return; }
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
        if (feitos == 0) erro(p, "Essa criatura não pode ser invocada aqui.");
        else ok(p, Component.literal("Invocado: " + feitos + "x ").append(tipo.get().getDescription()));
    }

    private static Optional<Holder.Reference<MobEffect>> efeitoPorNome(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) return Optional.empty();
        return BuiltInRegistries.MOB_EFFECT.getHolder(ResourceKey.create(Registries.MOB_EFFECT, rl));
    }

    private static void efeitoPorId(ServerPlayer p, String[] a) {
        Optional<Holder.Reference<MobEffect>> ef = a.length > 1 ? efeitoPorNome(a[1]) : Optional.empty();
        if (ef.isEmpty()) { erro(p, "Efeito desconhecido."); return; }
        int nivel = Math.max(1, Math.min(inteiro(a, 2, 1), 256));
        p.addEffect(new MobEffectInstance(ef.get(), MobEffectInstance.INFINITE_DURATION, nivel - 1, true, false, true));
        ok(p, Component.empty().append(ef.get().value().getDisplayName()).append(Component.literal(" " + nivel + " para sempre.")));
    }

    private static void tirarEfeito(ServerPlayer p, String[] a) {
        Optional<Holder.Reference<MobEffect>> ef = a.length > 1 ? efeitoPorNome(a[1]) : Optional.empty();
        if (ef.isEmpty()) { erro(p, "Efeito desconhecido."); return; }
        p.removeEffect(ef.get());
        ok(p, Component.empty().append(ef.get().value().getDisplayName()).append(Component.literal(" removido(a).")));
    }

    private static void encantarPorId(ServerPlayer p, String[] a) {
        ResourceLocation rl = a.length > 1 ? ResourceLocation.tryParse(a[1]) : null;
        if (rl == null) { erro(p, "Encantamento desconhecido."); return; }
        Registry<Enchantment> reg = p.serverLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        Optional<Holder.Reference<Enchantment>> h = reg.getHolder(ResourceKey.create(Registries.ENCHANTMENT, rl));
        if (h.isEmpty()) { erro(p, "Encantamento desconhecido."); return; }
        ItemStack mao = itemNaMao(p);
        if (mao.isEmpty()) return;
        int nivel = Math.max(1, Math.min(inteiro(a, 2, 10), 255));
        mao.enchant(h.get(), nivel);
        ok(p, Component.empty().append(h.get().value().description()).append(Component.literal(" " + nivel + " aplicado.")));
    }

    private static void chuvaItem(ServerPlayer p, String[] a) {
        Item item = a.length > 1 ? itemPorId(a[1]) : null;
        if (item == null) { erro(p, "Item desconhecido."); return; }
        int qtd = Math.max(1, Math.min(inteiro(a, 2, 64), 512));
        ServerLevel level = p.serverLevel();
        RandomSource r = p.getRandom();
        for (int i = 0; i < qtd; i++) {
            double x = p.getX() + (r.nextDouble() - 0.5) * 20;
            double z = p.getZ() + (r.nextDouble() - 0.5) * 20;
            double y = p.getY() + 15 + r.nextDouble() * 10;
            level.addFreshEntity(new ItemEntity(level, x, y, z, new ItemStack(item)));
        }
        ok(p, Component.literal("Que chova ").append(new ItemStack(item).getHoverName()).append(Component.literal("!")));
    }

    private static void chuvaMob(ServerPlayer p, String[] a) {
        Optional<EntityType<?>> tipo = a.length > 1 ? EntityType.byString(a[1]) : Optional.empty();
        if (tipo.isEmpty()) { erro(p, "Criatura desconhecida."); return; }
        int qtd = Math.max(1, Math.min(inteiro(a, 2, 10), 100));
        ServerLevel level = p.serverLevel();
        RandomSource r = p.getRandom();
        for (int i = 0; i < qtd; i++) {
            BlockPos pos = BlockPos.containing(p.getX() + (r.nextDouble() - 0.5) * 20, p.getY() + 20, p.getZ() + (r.nextDouble() - 0.5) * 20);
            tipo.get().spawn(level, pos, MobSpawnType.COMMAND);
        }
        ok(p, Component.literal("Que chova ").append(tipo.get().getDescription()).append(Component.literal("!")));
    }

    private static void colocarBloco(ServerPlayer p, String[] a) {
        Item item = a.length > 1 ? itemPorId(a[1]) : null;
        if (!(item instanceof BlockItem bloco)) { erro(p, "Isso não é um bloco."); return; }
        BlockPos pos = posicaoLivre(alvo(p, 64.0));
        p.serverLevel().setBlockAndUpdate(pos, bloco.getBlock().defaultBlockState());
        ok(p, Component.empty().append(new ItemStack(item).getHoverName()).append(Component.literal(" colocado.")));
    }
}
