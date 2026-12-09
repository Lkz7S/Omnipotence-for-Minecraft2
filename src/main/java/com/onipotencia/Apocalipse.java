package com.onipotencia;

import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * O fim de tudo:
 * - "apague o planeta": o mundo normal (overworld) vira vazio, bloco por bloco, inclusive o que ainda vai ser gerado.
 *   "restaure o planeta" faz ele nascer de novo (gerado do zero) da próxima vez que o mundo for aberto.
 * - "apague o mundo": todos são desconectados e a pasta do mundo é apagada de verdade. Não tem volta.
 * Os dois pedem "confirmar".
 */
public final class Apocalipse {
    private static final Logger LOGGER = LogUtils.getLogger();

    private record Pendente(String tipo, long ate) {}

    private static final Map<UUID, Pendente> PENDENTES = new HashMap<>();

    /** Contagem regressiva para apagar o mundo (em ticks; -1 = nada). */
    private static int contagem = -1;
    private static Path mundoParaApagar = null;
    private static Path raizParaPlaneta = null;

    private Apocalipse() {}

    public static boolean planetaApagado(MinecraftServer server) {
        return MundoOnipotente.get(server).planetaApagado;
    }

    // =====================================================================
    // Pedidos e confirmação
    // =====================================================================

    public static void pedirPlaneta(ServerPlayer p) {
        PENDENTES.put(p.getUUID(), new Pendente("planeta", System.currentTimeMillis() + 60_000));
        Desejos.responder(p, Desejos.msg("planeta_confirmar").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
    }

    public static void pedirMundo(ServerPlayer p) {
        PENDENTES.put(p.getUUID(), new Pendente("mundo", System.currentTimeMillis() + 60_000));
        Desejos.responder(p, Desejos.msg("mundo_confirmar").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
    }

    /** "confirmar": executa o que estava esperando. false = não havia nada. */
    public static boolean confirmar(ServerPlayer p) {
        Pendente pendente = PENDENTES.remove(p.getUUID());
        if (pendente == null || System.currentTimeMillis() > pendente.ate()) return false;
        if (pendente.tipo().equals("planeta")) apagarPlaneta(p);
        else apagarMundo(p);
        return true;
    }

    public static boolean cancelar(ServerPlayer p) {
        boolean tinha = PENDENTES.remove(p.getUUID()) != null;
        if (contagem > 0) {
            contagem = -1;
            mundoParaApagar = null;
            tinha = true;
            MinecraftServer server = p.getServer();
            if (server != null) avisarTodos(server, Desejos.msg("mundo_cancelado").withStyle(ChatFormatting.GREEN));
        }
        return tinha;
    }

    // =====================================================================
    // Planeta
    // =====================================================================

    private static void apagarPlaneta(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        MundoOnipotente m = MundoOnipotente.get(server);
        m.planetaApagado = true;
        m.planetaRestaurar = false;
        m.setDirty();
        Dimensoes.recarregarCache(server);
        Dimensoes.esvaziarCarregados(server, Level.OVERWORLD);
        ServerLevel planeta = server.overworld();
        List<Entity> sumir = new ArrayList<>();
        for (Entity e : planeta.getAllEntities()) if (!(e instanceof Player)) sumir.add(e);
        for (Entity e : sumir) {
            e.discard();
            if (Fim.noMundo(e)) Fim.apagar(e); // um chefe que não aceita sair: sai pelo caminho do Fim
        }
        for (ServerPlayer todos : server.getPlayerList().getPlayers()) {
            todos.serverLevel().playSound(null, todos.getX(), todos.getY(), todos.getZ(), SoundEvents.WITHER_DEATH,
                    SoundSource.MASTER, 1.0F, 0.4F);
        }
        avisarTodos(server, Desejos.msg("planeta_apagado").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
    }

    public static void restaurarPlaneta(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        MundoOnipotente m = MundoOnipotente.get(server);
        if (!m.planetaApagado) {
            Desejos.erro(p, "planeta_nao_apagado");
            return;
        }
        m.planetaApagado = false;
        m.planetaRestaurar = true;
        m.setDirty();
        Dimensoes.recarregarCache(server);
        avisarTodos(server, Desejos.msg("planeta_restaurado").withStyle(ChatFormatting.GOLD));
    }

    /** Quem renascer num planeta apagado ganha uma plataforma para não cair para sempre. */
    @SubscribeEvent
    public static void aoRenascer(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.getServer() == null) return;
        if (!planetaApagado(p.getServer()) || p.level().dimension() != Level.OVERWORLD) return;
        ServerLevel nivel = p.serverLevel();
        BlockPos spawn = nivel.getSharedSpawnPos();
        BlockPos base = new BlockPos(spawn.getX(), 64, spawn.getZ());
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) nivel.setBlockAndUpdate(base.offset(dx, -1, dz), Blocks.OBSIDIAN.defaultBlockState());
        }
        p.teleportTo(nivel, base.getX() + 0.5, base.getY(), base.getZ() + 0.5, p.getYRot(), p.getXRot());
    }

    // =====================================================================
    // Mundo
    // =====================================================================

    private static void apagarMundo(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        Path raiz = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        if (!Files.exists(raiz.resolve("level.dat")) || raiz.getNameCount() < 2) {
            Desejos.erro(p, "mundo_nao_achado");
            return;
        }
        mundoParaApagar = raiz;
        contagem = 100;
        avisarTodos(server, Desejos.msg("mundo_vai_sumir").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
    }

    private static void avisarTodos(MinecraftServer server, Component msg) {
        for (ServerPlayer todos : server.getPlayerList().getPlayers()) {
            todos.displayClientMessage(msg, false);
            Desejos.responder(todos, msg);
        }
    }

    @SubscribeEvent
    public static void aoTick(ServerTickEvent.Post event) {
        if (contagem < 0 || mundoParaApagar == null) return;
        MinecraftServer server = event.getServer();
        if (contagem > 0) {
            if (contagem % 20 == 0) {
                Component aviso = Desejos.msg("mundo_contagem", contagem / 20).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD);
                for (ServerPlayer todos : server.getPlayerList().getPlayers()) {
                    todos.displayClientMessage(aviso, true);
                    todos.serverLevel().playSound(null, todos.getX(), todos.getY(), todos.getZ(), SoundEvents.NOTE_BLOCK_BASS,
                            SoundSource.MASTER, 1.0F, 0.5F);
                }
            }
            contagem--;
            return;
        }
        contagem = -1;
        LOGGER.warn("[Onipotência] O mundo {} vai ser apagado da existência.", mundoParaApagar);
        Component adeus = Desejos.msg("mundo_apagado_kick");
        for (ServerPlayer todos : new ArrayList<>(server.getPlayerList().getPlayers())) todos.connection.disconnect(adeus);
        server.halt(false);
    }

    @SubscribeEvent
    public static void aoDesligando(ServerStoppingEvent event) {
        MinecraftServer server = event.getServer();
        PENDENTES.clear();
        MundoOnipotente m = MundoOnipotente.get(server);
        if (m.planetaRestaurar) {
            raizParaPlaneta = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
            m.planetaRestaurar = false;
            m.setDirty();
        }
    }

    /** Com tudo fechado, apaga de verdade: o planeta (para nascer de novo) ou o mundo inteiro. */
    @SubscribeEvent
    public static void aoDesligado(ServerStoppedEvent event) {
        if (raizParaPlaneta != null) {
            for (String sub : new String[]{"region", "entities", "poi"}) apagarPasta(raizParaPlaneta.resolve(sub));
            LOGGER.info("[Onipotência] O planeta foi recriado (será gerado de novo).");
            raizParaPlaneta = null;
        }
        if (mundoParaApagar != null) {
            Path raiz = mundoParaApagar;
            mundoParaApagar = null;
            if (Files.exists(raiz.resolve("level.dat"))) {
                apagarPasta(raiz);
                LOGGER.warn("[Onipotência] Mundo apagado: {}", raiz);
            }
        }
    }

    private static void apagarPasta(Path pasta) {
        if (!Files.exists(pasta)) return;
        try (Stream<Path> arquivos = Files.walk(pasta)) {
            arquivos.sorted(Comparator.reverseOrder()).forEach(f -> {
                try {
                    Files.deleteIfExists(f);
                } catch (IOException e) {
                    LOGGER.warn("[Onipotência] Não consegui apagar {}", f);
                }
            });
        } catch (IOException e) {
            LOGGER.warn("[Onipotência] Não consegui apagar {}", pasta);
        }
    }
}
