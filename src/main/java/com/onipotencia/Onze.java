package com.onipotencia;

import com.onipotencia.network.ClienteComandoPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A 11ª dimensão: fora do mundo. O Onipotente sai e vê o mundo de fora, como um observador; pode pausar a existência
 * dele (nada acontece: nem tempo, nem criaturas, nem blocos), editá-lo pelo Observatório (como um arquivo aberto)
 * e duplicá-lo em versões, escolhendo qual é a real.
 *
 * Pausar: o mixin em MinecraftServer#tickChildren deixa de rodar o tick de cada dimensão (a conexão e os jogadores
 * continuam, os pedaços do mundo continuam chegando, mas nada no mundo anda).
 */
public final class Onze {
    private Onze() {}

    /** A existência está pausada (lido pelo mixin do servidor). */
    public static volatile boolean pausado = false;

    private static final String TAG = "onipotencia_onze";
    private static final Pattern NUMERO_VERSAO = Pattern.compile("(?:versao|versoes|version|versiones|numero)\\s*(?:numero\\s*|n\\s*|#\\s*)?(\\d{1,4})");

    @SubscribeEvent
    public static void aoParar(ServerStoppedEvent event) {
        pausado = false;
    }

    /**
     * Na versão 1.11 a 11ª dimensão punha você no modo espectador lá no alto. Quem ficou preso assim volta
     * ao lugar e ao modo de jogo de antes assim que entrar no mundo.
     */
    @SubscribeEvent
    public static void aoEntrar(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !p.getPersistentData().contains(TAG)) return;
        CompoundTag t = p.getPersistentData().getCompound(TAG);
        p.getPersistentData().remove(TAG);
        MinecraftServer server = p.serverLevel().getServer();
        ResourceLocation rl = ResourceLocation.tryParse(t.getString("dim"));
        ServerLevel destino = rl == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, rl));
        if (destino == null) destino = server.overworld();
        Coordenadas c = Hiperespaco.copiaDe(p);
        c.onze = false;
        Hiperespaco.definir(p, c);
        if (t.contains("x")) p.teleportTo(destino, t.getDouble("x"), t.getDouble("y"), t.getDouble("z"), t.getFloat("yaw"), t.getFloat("pitch"));
        p.setGameMode(t.contains("modo") ? GameType.byId(t.getInt("modo")) : GameType.SURVIVAL);
        Desejos.ok(p, "onze_resgatado");
    }

    public static void comando(ServerPlayer p, Desejos.Pedido d, boolean desligar) {
        // "sair do mundo" é ENTRAR aqui; "voltar para o mundo" é sair daqui
        boolean volta = d.tem(" voltar para o mundo", " voltar ao mundo", " volte para o mundo", " volte ao mundo", " back to the world",
                " return to the world", " volver al mundo", " regresar al mundo", " entrar no mundo");
        if (d.tem(" sair do mundo", " saia do mundo", " leave the world", " salir del mundo", " fora do mundo", " outside the world",
                " fuera del mundo")) desligar = false;
        if (volta) desligar = true;
        if (d.tem(" retom", " resume", " despaus", " continuar a existencia", " reanudar")) {
            pausar(p, false);
            return;
        }
        if (d.tem(" pausa", " pause", " congelar a existencia")) {
            pausar(p, true);
            return;
        }
        if (d.tem(" duplic", " nova versao", " new version", " nueva version", " copiar o mundo")) {
            Versoes.criar(p, null);
            enviarVersoes(p);
            return;
        }
        if (d.tem(" versao", " versoes", " version")) {
            List<String> l = Versoes.listar(p.serverLevel().getServer());
            Matcher m = NUMERO_VERSAO.matcher(d.texto());
            if (d.tem(" real", " escolher", " escolha", " escolho", " choose", " elegir", " elige") && m.find()) {
                int i = Integer.parseInt(m.group(1)) - 1;
                if (i < 0 || i >= l.size()) {
                    Desejos.erro(p, "versao_nao_existe", m.group(1));
                    return;
                }
                if (d.tem(" reabrir", " abrir", " reopen", " tudo", " inteira", " whole")) Versoes.realAoAbrir(p, l.get(i));
                else Versoes.realAgora(p, l.get(i));
                return;
            }
            Desejos.ok(p, "versoes_lista", l.isEmpty() ? "—" : numerar(l));
            return;
        }
        if (d.tem(" maquete", " model", " miniatura")) {
            refazerMaquete(p);
            return;
        }
        boolean fora = Mundos.ehOnze(p.level());
        if (desligar) {
            if (fora) sair(p);
            else Desejos.erro(p, "onze_nao_esta");
            return;
        }
        if (fora) abrir(p);
        else entrar(p);
    }

    private static String numerar(List<String> l) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < l.size(); i++) sb.append(i == 0 ? "" : " · ").append(i + 1).append(") ").append(l.get(i));
        return sb.toString();
    }

    /** Sai do mundo: vai para a 11ª dimensão (um mundo de verdade, onde você continua jogando normalmente). */
    public static void entrar(ServerPlayer p) {
        if (Mundos.ehOnze(p.level())) {
            abrir(p);
            return;
        }
        if (!Mundos.ir(p, 11)) {
            Desejos.erro(p, "mundo_faltando", 11);
            return;
        }
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 0.5F);
        Desejos.ok(p, "onze_entrou");
        abrir(p);
    }

    /** Volta para dentro do mundo, para o lugar de onde saiu. */
    public static void sair(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, new ClienteComandoPayload("fechar", ""));
        if (!Mundos.ehOnze(p.level())) {
            Desejos.erro(p, "onze_nao_esta");
            return;
        }
        Mundos.voltar(p);
        Desejos.ok(p, pausado ? "onze_saiu_pausado" : "onze_saiu");
    }

    /** Refaz a maquete com o que o mundo de origem tem agora. */
    public static void refazerMaquete(ServerPlayer p) {
        Mundos.Origem o = Mundos.origem(p);
        if (!Mundos.ehOnze(p.level()) || o == null) {
            Desejos.erro(p, "onze_nao_esta");
            return;
        }
        Maquete.construir(p.serverLevel(), o.nivel(), o.pos().x, o.pos().z);
        Desejos.ok(p, "onze_maquete");
    }

    public static void abrir(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, new ClienteComandoPayload("observatorio", pausado ? "1" : "0"));
        enviarEntidades(p);
        enviarVersoes(p);
    }

    /** Chamado pelo mixin do servidor a cada tick de cada dimensão enquanto a existência está pausada. */
    public static void manterPausado(ServerLevel nivel) {
        if (!nivel.tickRateManager().isFrozen()) nivel.getServer().tickRateManager().setFrozen(true);
    }

    public static void pausar(ServerPlayer p, boolean pausar) {
        pausado = pausar;
        MinecraftServer server = p.serverLevel().getServer();
        server.tickRateManager().setFrozen(pausar);
        for (ServerPlayer pl : server.getPlayerList().getPlayers()) {
            PacketDistributor.sendToPlayer(pl, new ClienteComandoPayload("estado", pausar ? "1" : "0"));
            if (pl != p) pl.displayClientMessage(Desejos.msg(pausar ? "onze_pausou_outros" : "onze_retomou_outros")
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
        }
        Desejos.ok(p, pausar ? "onze_pausou" : "onze_retomou");
    }

    // ---------------- O Observatório (a tela manda "#onze ...") ----------------

    public static void diretiva(ServerPlayer p, String[] a) {
        if (!Hiperespaco.onipotente(p)) return;
        String acao = a.length > 1 ? a[1] : "abrir";
        String arg = a.length > 2 ? a[2] : "";
        ServerLevel nivel = p.serverLevel();
        MinecraftServer server = nivel.getServer();
        switch (acao) {
            case "abrir" -> {
                if (Mundos.ehOnze(p.level())) abrir(p);
                else entrar(p);
            }
            case "sair" -> sair(p);
            case "pausar" -> pausar(p, true);
            case "retomar" -> pausar(p, false);
            case "dia" -> nivel.setDayTime(1000);
            case "noite" -> nivel.setDayTime(13000);
            case "limpo" -> nivel.setWeatherParameters(12000, 0, false, false);
            case "chuva" -> nivel.setWeatherParameters(0, 12000, true, false);
            case "tempestade" -> nivel.setWeatherParameters(0, 12000, true, true);
            case "pacifico" -> server.setDifficulty(Difficulty.PEACEFUL, true);
            case "dificil" -> server.setDifficulty(Difficulty.HARD, true);
            case "entidades" -> enviarEntidades(p);
            case "maquete" -> refazerMaquete(p);
            case "apagar", "duplicar", "trazer", "congelar" -> entidade(p, acao, arg);
            case "versao_criar" -> {
                Versoes.criar(p, null);
                enviarVersoes(p);
            }
            case "versoes" -> enviarVersoes(p);
            case "versao_agora" -> Versoes.realAgora(p, arg);
            case "versao_abrir" -> Versoes.realAoAbrir(p, arg);
            case "versao_apagar" -> {
                Versoes.apagar(p, arg);
                enviarVersoes(p);
            }
            default -> {
            }
        }
    }

    private static void entidade(ServerPlayer p, String acao, String arg) {
        int id;
        try {
            id = Integer.parseInt(arg);
        } catch (NumberFormatException e) {
            return;
        }
        Entity e = null;
        for (ServerLevel nivel : p.serverLevel().getServer().getAllLevels()) {
            e = nivel.getEntity(id);
            if (e != null) break;
        }
        if (e == null || e instanceof Player) return;
        switch (acao) {
            case "apagar" -> {
                if (!Blindagem.protegido(e) && !Transcendencia.naoMorre(Transcendencia.leis(e))) {
                    e.discard();
                    if (Fim.noMundo(e)) Fim.apagar(e); // um chefe que não aceita sair: sai pelo caminho do Fim
                }
            }
            case "duplicar" -> Transmutacao.copiar(e, (ServerLevel) e.level(), 1.0, 0.0);
            case "trazer" -> {
                // para perto de você (mesmo que você esteja fora do mundo)
                if (e.level() == p.level()) e.teleportTo(p.getX() + 1.5, p.getY(), p.getZ());
                else e.teleportTo(p.serverLevel(), p.getX() + 1.5, p.getY(), p.getZ(), java.util.Set.of(), e.getYRot(), e.getXRot());
            }
            case "congelar" -> {
                if (e instanceof Mob m) m.setNoAi(!m.isNoAi());
            }
            default -> {
            }
        }
        enviarEntidades(p);
    }

    private static void enviarEntidades(ServerPlayer p) {
        // de fora do mundo, o que se vê é o mundo de onde você saiu
        Mundos.Origem o = Mundos.ehOnze(p.level()) ? Mundos.origem(p) : null;
        ServerLevel nivel = o != null ? o.nivel() : p.serverLevel();
        double x = o != null ? o.pos().x : p.getX(), z = o != null ? o.pos().z : p.getZ();
        AABB caixa = new AABB(x - 128, nivel.getMinBuildHeight(), z - 128, x + 128, nivel.getMaxBuildHeight(), z + 128);
        List<Entity> l = nivel.getEntities((Entity) null, caixa, e -> !(e instanceof Player) && e.isAlive());
        l.sort(Comparator.comparingDouble(e -> e.distanceToSqr(x, e.getY(), z)));
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (Entity e : l) {
            if (n++ >= 40) break;
            String nome = e.getName().getString().replace('|', '/').replace('\n', ' ');
            sb.append(e.getId()).append('|').append(nome).append('|').append(EntityType.getKey(e.getType())).append('|')
                    .append((int) e.getX()).append('|').append((int) e.getY()).append('|').append((int) e.getZ())
                    .append('|').append(e instanceof Mob m && m.isNoAi() ? "1" : "0").append('\n');
        }
        PacketDistributor.sendToPlayer(p, new ClienteComandoPayload("entidades", sb.toString()));
    }

    private static void enviarVersoes(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, new ClienteComandoPayload("versoes",
                String.join("\n", Versoes.listar(p.serverLevel().getServer()))));
    }
}
