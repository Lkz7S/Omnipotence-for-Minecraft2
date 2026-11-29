package com.onipotencia;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Interpreta o que o Onipotente escreve na tela do Infinito.
 * Ordem: /comando -> palavra-chave -> comando sem barra -> "não entendi".
 * (Nomes de itens e criaturas são convertidos em /give e /summon no cliente, ver TelaDesejo.)
 */
public final class Desejos {
    private static final Map<String, Consumer<ServerPlayer>> ACOES = new LinkedHashMap<>();
    private static final Map<String, String> AJUDA = new LinkedHashMap<>();

    static {
        // ---- Poderes pessoais ----
        add("voar", "liga o voo", p -> voo(p, true), "voar", "voo", "asas");
        add("parar de voar", "desliga o voo", p -> voo(p, false), "parar de voar", "nao voar", "sem voo");
        add("invencivel", "nada te machuca", p -> invencivel(p, true), "invencivel", "imortal", "invencibilidade");
        add("vulneravel", "volta a levar dano", p -> invencivel(p, false), "vulneravel", "nao invencivel");
        add("curar", "vida e fome cheias", Desejos::curar, "curar", "cura", "vida");
        add("comida", "enche a fome", Desejos::saciar, "comida", "fome", "saciar");
        add("xp", "+100 níveis", p -> { p.giveExperienceLevels(100); ok(p, "+100 níveis de experiência."); }, "xp", "experiencia", "nivel", "niveis");
        add("consertar", "conserta todos os itens", Desejos::consertar, "consertar", "reparar");

        // ---- Efeitos permanentes ----
        add("super forca", "força X", p -> efeito(p, MobEffects.DAMAGE_BOOST, 9, "Super força"), "super forca", "forca");
        add("super velocidade", "velocidade V", p -> efeito(p, MobEffects.MOVEMENT_SPEED, 4, "Super velocidade"), "super velocidade", "velocidade", "correr");
        add("super pulo", "pulo IV", p -> efeito(p, MobEffects.JUMP, 3, "Super pulo"), "super pulo", "pulo", "pular alto");
        add("minerar rapido", "pressa X", p -> efeito(p, MobEffects.DIG_SPEED, 9, "Mineração instantânea"), "minerar rapido", "pressa");
        add("visao noturna", "enxergar no escuro", p -> efeito(p, MobEffects.NIGHT_VISION, 0, "Visão noturna"), "visao noturna", "enxergar");
        add("respirar na agua", "respiração aquática", p -> efeito(p, MobEffects.WATER_BREATHING, 0, "Respiração aquática"), "respirar na agua", "respirar agua");
        add("invisivel", "invisibilidade", p -> efeito(p, MobEffects.INVISIBILITY, 0, "Invisibilidade"), "invisivel", "invisibilidade");
        add("limpar efeitos", "remove todos os efeitos", p -> { p.removeAllEffects(); ok(p, "Efeitos removidos."); }, "limpar efeitos", "sem efeitos");

        // ---- Modos de jogo ----
        add("criativo", "modo criativo", p -> modo(p, GameType.CREATIVE), "criativo", "modo criativo");
        add("sobrevivencia", "modo sobrevivência", p -> modo(p, GameType.SURVIVAL), "sobrevivencia", "modo sobrevivencia", "survival");
        add("espectador", "modo espectador", p -> modo(p, GameType.SPECTATOR), "espectador", "modo espectador");
        add("aventura", "modo aventura", p -> modo(p, GameType.ADVENTURE), "aventura", "modo aventura");

        // ---- Mundo ----
        add("dia", "vira dia", p -> hora(p, 1000L, "Faça-se a luz."), "dia", "manha");
        add("noite", "vira noite", p -> hora(p, 13000L, "Que venha a noite."), "noite");
        add("sol", "céu limpo", p -> clima(p, false, false, "O céu se abre."), "sol", "limpar clima", "tempo bom");
        add("chuva", "faz chover", p -> clima(p, true, false, "Que chova."), "chuva", "chover");
        add("tempestade", "trovões", p -> clima(p, true, true, "Que os céus rujam."), "tempestade", "trovao", "trovoada");

        // ---- Poderes divinos (no ponto para onde você olha) ----
        add("raio", "raio onde você olha", p -> raio(p.serverLevel(), alvo(p).getLocation(), false), "raio", "relampago");
        add("explosao", "explosão onde você olha", p -> {
            Vec3 v = alvo(p).getLocation();
            p.serverLevel().explode(null, v.x, v.y, v.z, 6.0F, Level.ExplosionInteraction.TNT);
        }, "explosao", "explodir", "boom");
        add("teleportar", "vai até onde você olha", Desejos::teleportar, "teleportar", "teleporte", "ir ali");
        add("matar monstros", "julgamento divino (64 blocos)", Desejos::julgamento, "matar monstros", "julgamento", "julgamento divino");

        // ---- Outros ----
        add("desativar", "deixa de ser onipotente", Desejos::abdicar, "desativar", "abdicar", "virar mortal");
        add("ajuda", "mostra esta lista", Desejos::ajuda, "ajuda", "help", "?");
    }

    private Desejos() {}

    // =============================================================
    // Entrada principal
    // =============================================================

    public static void processar(ServerPlayer p, String bruto) {
        if (!ModAttachments.get(p).onipotente()) {
            p.displayClientMessage(Component.literal("Você não é onipotente.").withStyle(ChatFormatting.RED), true);
            return;
        }
        String texto = bruto.trim();
        if (texto.isEmpty()) return;

        if (texto.startsWith("/")) {
            comando(p, texto.substring(1));
            return;
        }

        String n = normalizar(texto);
        Consumer<ServerPlayer> acao = ACOES.get(n);
        if (acao == null) acao = ACOES.get(tirarPrefixo(n));
        if (acao != null) {
            acao.accept(p);
            return;
        }

        // Comando escrito sem a barra? (ex: "give @s diamond 64")
        String primeira = texto.split(" ")[0].toLowerCase(Locale.ROOT);
        MinecraftServer server = p.getServer();
        if (server != null && server.getCommands().getDispatcher().getRoot().getChild(primeira) != null) {
            comando(p, texto);
            return;
        }

        p.sendSystemMessage(Component.literal("Nem a onipotência entendeu \"" + texto + "\". Escreva ")
                .withStyle(ChatFormatting.GRAY)
                .append(Component.literal("ajuda").withStyle(ChatFormatting.GOLD))
                .append(Component.literal(" para ver o que dá pra pedir.").withStyle(ChatFormatting.GRAY)));
    }

    /** Usado pelo cliente para não confundir palavra-chave com nome de item. */
    public static boolean ehPalavraChave(String normalizado) {
        return ACOES.containsKey(normalizado) || ACOES.containsKey(tirarPrefixo(normalizado));
    }

    public static String normalizar(String s) {
        String semAcento = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return semAcento.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
    }

    private static final List<String> PREFIXOS = List.of(
            "eu quero ", "quero ", "eu desejo ", "desejo ", "me deixa ", "me deixe ", "ficar ", "fazer ");

    public static String tirarPrefixo(String n) {
        for (String pre : PREFIXOS) {
            if (n.startsWith(pre)) return n.substring(pre.length()).trim();
        }
        return n;
    }

    // =============================================================
    // Ações
    // =============================================================

    private static void add(String nome, String descricao, Consumer<ServerPlayer> acao, String... palavras) {
        for (String w : palavras) ACOES.put(w, acao);
        AJUDA.put(nome, descricao);
    }

    private static void ok(ServerPlayer p, String msg) {
        p.displayClientMessage(Component.literal("✦ " + msg).withStyle(ChatFormatting.GOLD), true);
    }

    private static void comando(ServerPlayer p, String cmd) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        // Permissão máxima (nível 4), funciona mesmo com cheats desativados
        CommandSourceStack fonte = p.createCommandSourceStack().withPermission(4);
        server.getCommands().performPrefixedCommand(fonte, cmd);
    }

    private static void voo(ServerPlayer p, boolean ligar) {
        ModAttachments.set(p, ModAttachments.get(p).comVoo(ligar));
        if (ligar) {
            p.getAbilities().mayfly = true;
        } else if (!p.isCreative() && !p.isSpectator()) {
            p.getAbilities().mayfly = false;
            p.getAbilities().flying = false;
        }
        p.onUpdateAbilities();
        ok(p, ligar ? "Você pode voar. (pule duas vezes)" : "Você voltou ao chão.");
    }

    private static void invencivel(ServerPlayer p, boolean ligar) {
        ModAttachments.set(p, ModAttachments.get(p).comInvencivel(ligar));
        ok(p, ligar ? "Nada pode te ferir." : "Você voltou a sentir dor.");
    }

    private static void curar(ServerPlayer p) {
        p.setHealth(p.getMaxHealth());
        p.getFoodData().setFoodLevel(20);
        p.getFoodData().setSaturation(20.0F);
        p.clearFire();
        ok(p, "Curado.");
    }

    private static void saciar(ServerPlayer p) {
        p.getFoodData().setFoodLevel(20);
        p.getFoodData().setSaturation(20.0F);
        ok(p, "Fome saciada.");
    }

    private static void consertar(ServerPlayer p) {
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

    private static void efeito(ServerPlayer p, Holder<MobEffect> efeito, int nivel, String nome) {
        p.addEffect(new MobEffectInstance(efeito, MobEffectInstance.INFINITE_DURATION, nivel, true, false, true));
        ok(p, nome + " ativada.");
    }

    private static void modo(ServerPlayer p, GameType tipo) {
        p.setGameMode(tipo);
        if (ModAttachments.get(p).voo()) {
            p.getAbilities().mayfly = true;
            p.onUpdateAbilities();
        }
        ok(p, "Modo alterado.");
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

    private static void clima(ServerPlayer p, boolean chuva, boolean trovao, String msg) {
        ServerLevel level = p.serverLevel();
        if (chuva) level.setWeatherParameters(0, 12000, true, trovao);
        else level.setWeatherParameters(12000, 0, false, false);
        ok(p, msg);
    }

    private static HitResult alvo(ServerPlayer p) {
        return p.pick(128.0, 0.0F, false);
    }

    private static void raio(ServerLevel level, Vec3 ponto, boolean soVisual) {
        LightningBolt raio = EntityType.LIGHTNING_BOLT.create(level);
        if (raio != null) {
            raio.moveTo(ponto);
            raio.setVisualOnly(soVisual);
            level.addFreshEntity(raio);
        }
    }

    private static void teleportar(ServerPlayer p) {
        HitResult hit = alvo(p);
        BlockPos destino = hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK
                ? b.getBlockPos().relative(b.getDirection())
                : BlockPos.containing(hit.getLocation());
        p.teleportTo(destino.getX() + 0.5, destino.getY(), destino.getZ() + 0.5);
        p.resetFallDistance();
    }

    private static void julgamento(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        List<Monster> monstros = level.getEntitiesOfClass(Monster.class, p.getBoundingBox().inflate(64.0));
        for (Monster m : monstros) {
            raio(level, m.position(), true);
            m.kill();
        }
        ok(p, monstros.size() + " criaturas foram julgadas.");
    }

    private static void abdicar(ServerPlayer p) {
        ModAttachments.set(p, EstadoOnipotente.MORTAL);
        if (!p.isCreative() && !p.isSpectator()) {
            p.getAbilities().mayfly = false;
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
        }
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (p.getInventory().getItem(i).is(ModItems.INFINITO.get())) {
                p.getInventory().setItem(i, ItemStack.EMPTY);
            }
        }
        p.sendSystemMessage(Component.literal("Você abriu mão da onipotência e voltou a ser mortal.")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }

    private static void ajuda(ServerPlayer p) {
        p.sendSystemMessage(Component.literal("═══ O que o Onipotente pode pedir ═══").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        for (Map.Entry<String, String> e : AJUDA.entrySet()) {
            p.sendSystemMessage(Component.literal("  " + e.getKey()).withStyle(ChatFormatting.YELLOW)
                    .append(Component.literal(" - " + e.getValue()).withStyle(ChatFormatting.GRAY)));
        }
        p.sendSystemMessage(Component.literal("  [nome do item] [quantidade]").withStyle(ChatFormatting.AQUA)
                .append(Component.literal(" - ex: espada de diamante, diamante 64").withStyle(ChatFormatting.GRAY)));
        p.sendSystemMessage(Component.literal("  invocar [criatura] [quantidade]").withStyle(ChatFormatting.AQUA)
                .append(Component.literal(" - ex: invocar lobo 3").withStyle(ChatFormatting.GRAY)));
        p.sendSystemMessage(Component.literal("  qualquer comando").withStyle(ChatFormatting.AQUA)
                .append(Component.literal(" - ex: /time set day, give @s elytra (sem precisar de cheats)").withStyle(ChatFormatting.GRAY)));
    }
}
