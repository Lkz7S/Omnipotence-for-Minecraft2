package com.onipotencia;

import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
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
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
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
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Manipulação de dimensões.
 *
 * - Dimensões do mod (em data/onipotencia/dimension): o Vazio Absoluto, o Reino Celestial, as camadas da
 *   4ª dimensão (W = -3 a 3, o mundo normal é W = 0) e 5 vagas para dimensões criadas pelo Onipotente.
 * - Criar: "criar uma dimensão de ouro" ocupa uma vaga e a enche daquele bloco (o terreno vai se formando).
 * - Destruir: expulsa todo mundo, tranca a dimensão e apaga os arquivos dela quando o servidor desligar.
 *   Ela renasce do zero se for recriada.
 * - Reescrever: "trocar netherrack por gelo no nether" vale para todo o terreno, o que já existe e o que
 *   ainda vai ser gerado.
 */
public final class Dimensoes {
    private static final Logger LOGGER = LogUtils.getLogger();

    public static final ResourceKey<Level> VAZIO = chave("vazio");
    public static final ResourceKey<Level> CEU = chave("ceu");
    public static final int W_MIN = -3, W_MAX = 3, VAGAS = 5;

    private static final Map<UUID, ResourceKey<Level>> DESTRUICAO_PENDENTE = new HashMap<>();
    private static final List<String> PARA_LIMPAR = new ArrayList<>();
    private static Path raizDoMundo;

    private Dimensoes() {}

    public static ResourceKey<Level> chave(String caminho) {
        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, caminho));
    }

    public static ResourceKey<Level> chaveW(int w) {
        return w == 0 ? Level.OVERWORLD : chave("w" + w);
    }

    public static ResourceKey<Level> chaveVaga(int n) {
        return chave("criada_" + n);
    }

    /** Em qual camada W está essa dimensão (null se não faz parte da 4ª dimensão). */
    public static Integer wDe(ResourceKey<Level> dim) {
        if (dim == Level.OVERWORLD) return 0;
        ResourceLocation rl = dim.location();
        if (!rl.getNamespace().equals(Onipotencia.MODID) || !rl.getPath().startsWith("w")) return null;
        try {
            return Integer.parseInt(rl.getPath().substring(1));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static Integer vagaDe(ResourceKey<Level> dim) {
        ResourceLocation rl = dim.location();
        if (!rl.getNamespace().equals(Onipotencia.MODID) || !rl.getPath().startsWith("criada_")) return null;
        try {
            return Integer.parseInt(rl.getPath().substring(7));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static ServerLevel nivel(MinecraftServer server, ResourceKey<Level> dim) {
        return server == null ? null : server.getLevel(dim);
    }

    public static boolean destruida(MinecraftServer server, ResourceKey<Level> dim) {
        return MundoOnipotente.get(server).dimensoesDestruidas.contains(dim.location().toString());
    }

    public static MutableComponent nome(MinecraftServer server, ResourceKey<Level> dim) {
        if (dim == Level.OVERWORLD) return Desejos.msg("dim_overworld");
        if (dim == Level.NETHER) return Desejos.msg("dim_nether");
        if (dim == Level.END) return Desejos.msg("dim_end");
        Integer w = wDe(dim);
        if (w != null) return Desejos.msg("dim_w", w);
        Integer vaga = vagaDe(dim);
        if (vaga != null) {
            MundoOnipotente.Criada c = MundoOnipotente.get(server).criadas.get(vaga);
            Block b = c == null ? null : bloco(c.bloco());
            return Desejos.msg("dim_criada", vaga, b == null ? Component.literal("?") : b.getName());
        }
        if (dim == VAZIO) return Desejos.msg("dim_vazio");
        if (dim == CEU) return Desejos.msg("dim_ceu");
        return Component.literal(dim.location().toString());
    }

    static Block bloco(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null || !BuiltInRegistries.BLOCK.containsKey(rl)) return null;
        return BuiltInRegistries.BLOCK.get(rl);
    }

    // =====================================================================
    // Descobrir a dimensão pelo texto
    // =====================================================================

    private static final Pattern W_TEXTO = Pattern.compile("(?:^|\\s)w\\s?(-?\\d)(?:\\s|$)");
    private static final Pattern VAGA_TEXTO = Pattern.compile("(?:criada|created|creada|vaga|slot|dimensao|dimension)\\s?(\\d)(?:\\s|$)");

    /** "no nether", "the end", "w 2", "dimensão criada 3", "esta dimensão"... (null = não disse) */
    public static ResourceKey<Level> doTexto(ServerPlayer p, String textoNormalizado) {
        String t = " " + textoNormalizado + " ";
        if (t.contains(" nether ") || t.contains(" inferno ") || t.contains(" hell ") || t.contains(" infierno ")) return Level.NETHER;
        if (t.contains(" end ") || t.contains(" fim ") || t.contains(" el fin ")) return Level.END;
        if (t.contains(" vazio ") || t.contains(" void ") || t.contains(" vacio ") || t.contains(" limbo ")) return VAZIO;
        if (t.contains(" celestial ") || t.contains(" ceu ") || t.contains(" cielo ") || t.contains(" sky ")) return CEU;
        Matcher w = W_TEXTO.matcher(textoNormalizado);
        if (w.find()) {
            int n = Integer.parseInt(w.group(1));
            if (n >= W_MIN && n <= W_MAX) return chaveW(n);
        }
        Matcher v = VAGA_TEXTO.matcher(textoNormalizado);
        if (v.find()) {
            int n = Integer.parseInt(v.group(1));
            if (n >= 1 && n <= VAGAS) return chaveVaga(n);
        }
        if (t.contains(" overworld ") || t.contains(" mundo normal ") || t.contains(" mundo principal ")
                || t.contains(" normal world ") || t.contains(" superficie ")) return Level.OVERWORLD;
        if (t.contains(" esta dimens") || t.contains(" essa dimens") || t.contains(" this dimension ") || t.contains(" aqui ")
                || t.contains(" here ") || t.contains(" atual ") || t.contains(" current ") || t.contains(" aca ")) {
            return p.level().dimension();
        }
        return null;
    }

    // =====================================================================
    // Viajar
    // =====================================================================

    private static boolean seguro(ServerLevel level, int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        BlockState baixo = level.getBlockState(pos.below());
        return level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()
                && !baixo.isAir() && baixo.getFluidState().isEmpty();
    }

    /** Lugar seguro o mais perto possível da altura pedida. Se não existir, cria uma plataforma. */
    public static BlockPos lugarPerto(ServerLevel level, int x, int y, int z) {
        int min = level.getMinBuildHeight() + 1;
        int max = level.getMaxBuildHeight() - 2;
        int y0 = Math.max(min, Math.min(max, y));
        for (int d = 0; d <= max - min; d++) {
            int a = y0 - d, b = y0 + d;
            if (a >= min && seguro(level, x, a, z)) return new BlockPos(x, a, z);
            if (b <= max && seguro(level, x, b, z)) return new BlockPos(x, b, z);
            if (a < min && b > max) break;
        }
        BlockPos pos = new BlockPos(x, Math.max(min + 1, Math.min(max - 1, 70)), z);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                level.setBlockAndUpdate(pos.offset(dx, -1, dz), Blocks.OBSIDIAN.defaultBlockState());
            }
        }
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
        return pos;
    }

    private static void efeito(ServerPlayer p) {
        p.serverLevel().sendParticles(ParticleTypes.REVERSE_PORTAL, p.getX(), p.getY() + 1, p.getZ(), 80, 0.5, 1, 0.5, 0.1);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 0.7F);
    }

    /** Leva o jogador para uma dimensão, na mesma posição x/z (ou perto da altura atual). */
    public static boolean ir(ServerPlayer p, ResourceKey<Level> dim, boolean mesmaPosicao) {
        MinecraftServer server = p.getServer();
        ServerLevel destino = nivel(server, dim);
        if (destino == null) {
            Desejos.responder(p, Desejos.msg("dim_nao_existe", Component.literal(dim.location().toString())).withStyle(ChatFormatting.RED));
            return false;
        }
        if (destruida(server, dim)) {
            Desejos.responder(p, Desejos.msg("dim_destruida_bloqueada", nome(server, dim)).withStyle(ChatFormatting.RED));
            return false;
        }
        BlockPos pos;
        if (mesmaPosicao) {
            pos = lugarPerto(destino, p.getBlockX(), p.getBlockY(), p.getBlockZ());
        } else {
            Integer vaga = vagaDe(dim);
            if (vaga != null) prepararVaga(destino, vaga);
            int y = destino.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 8, 8);
            pos = lugarPerto(destino, 8, Math.max(y, destino.getMinBuildHeight() + 1), 8);
        }
        efeito(p);
        p.teleportTo(destino, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, p.getYRot(), p.getXRot());
        p.resetFallDistance();
        efeito(p);
        return true;
    }

    // =====================================================================
    // 4ª dimensão espacial (eixo W)
    // =====================================================================

    public static void moverW(ServerPlayer p, int delta) {
        Integer atual = wDe(p.level().dimension());
        int de = atual == null ? 0 : atual;
        irW(p, de + delta);
    }

    public static void irW(ServerPlayer p, int w) {
        if (w < W_MIN || w > W_MAX) {
            Desejos.responder(p, Desejos.msg("w_limite", W_MIN, W_MAX).withStyle(ChatFormatting.LIGHT_PURPLE));
            return;
        }
        if (ir(p, chaveW(w), true)) {
            p.displayClientMessage(Desejos.msg("w_agora", w).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), true);
            Desejos.responder(p, Desejos.msg("w_descricao_" + (w < 0 ? "m" + (-w) : String.valueOf(w))).withStyle(ChatFormatting.GRAY));
        }
    }

    // =====================================================================
    // Criar
    // =====================================================================

    /** Cria uma dimensão feita de um bloco, numa vaga livre, e leva o jogador para lá. */
    public static void criar(ServerPlayer p, String blocoId, int altura) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        MundoOnipotente m = MundoOnipotente.get(server);
        Block b = blocoId.equals("vazio") ? Blocks.AIR : bloco(blocoId);
        if (b == null) {
            Desejos.responder(p, Desejos.msg("item_desconhecido").withStyle(ChatFormatting.RED));
            return;
        }
        int vaga = -1;
        for (int i = 1; i <= VAGAS; i++) {
            if (!m.criadas.containsKey(i)) {
                vaga = i;
                break;
            }
        }
        if (vaga < 0) {
            Desejos.responder(p, Desejos.msg("dim_sem_vaga", VAGAS).withStyle(ChatFormatting.RED));
            return;
        }
        ResourceKey<Level> dim = chaveVaga(vaga);
        m.criadas.put(vaga, new MundoOnipotente.Criada(BuiltInRegistries.BLOCK.getKey(b).toString(), Math.max(1, Math.min(altura, 256))));
        m.dimensoesDestruidas.remove(dim.location().toString());
        m.limpezasPendentes.remove(dim.location().toString());
        m.setDirty();
        recarregarCache(server);
        Desejos.responder(p, Desejos.msg("dim_criada_ok", nome(server, dim)).withStyle(ChatFormatting.GOLD));
        ir(p, dim, false);
    }

    /** Forma o terreno em volta do spawn da vaga na hora (o resto se forma aos poucos). */
    static void prepararVaga(ServerLevel level, int vaga) {
        for (int cx = -1; cx <= 1; cx++) {
            for (int cz = -1; cz <= 1; cz++) {
                LevelChunk c = level.getChunk(cx, cz);
                processarChunk(level, c);
            }
        }
    }

    // =====================================================================
    // Destruir / recriar
    // =====================================================================

    public static void pedirDestruicao(ServerPlayer p, ResourceKey<Level> dim) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        if (dim == Level.OVERWORLD) {
            Desejos.responder(p, Desejos.msg("dim_overworld_protegido").withStyle(ChatFormatting.RED));
            return;
        }
        if (nivel(server, dim) == null) {
            Desejos.responder(p, Desejos.msg("dim_nao_existe", Component.literal(dim.location().toString())).withStyle(ChatFormatting.RED));
            return;
        }
        DESTRUICAO_PENDENTE.put(p.getUUID(), dim);
        Desejos.responder(p, Desejos.msg("dim_confirmar", nome(server, dim)).withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
    }

    public static boolean confirmar(ServerPlayer p) {
        ResourceKey<Level> dim = DESTRUICAO_PENDENTE.remove(p.getUUID());
        if (dim == null) return false;
        destruir(p, dim);
        return true;
    }

    private static void destruir(ServerPlayer p, ResourceKey<Level> dim) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        MundoOnipotente m = MundoOnipotente.get(server);
        MutableComponent nome = nome(server, dim);
        String id = dim.location().toString();
        m.dimensoesDestruidas.add(id);
        m.limpezasPendentes.add(id);
        m.regras.remove(id);
        Integer vaga = vagaDe(dim);
        if (vaga != null) m.criadas.remove(vaga);
        m.setDirty();
        recarregarCache(server);

        // Expulsa todo mundo que estava lá
        ServerLevel level = nivel(server, dim);
        ServerLevel mundo = server.overworld();
        if (level != null) {
            BlockPos spawn = mundo.getSharedSpawnPos();
            int y = mundo.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.getX(), spawn.getZ());
            for (ServerPlayer outro : List.copyOf(level.players())) {
                outro.teleportTo(mundo, spawn.getX() + 0.5, y, spawn.getZ() + 0.5, outro.getYRot(), outro.getXRot());
                outro.displayClientMessage(Desejos.msg("dim_expulso", nome).withStyle(ChatFormatting.DARK_RED), false);
            }
        }
        for (ServerPlayer todos : server.getPlayerList().getPlayers()) {
            todos.serverLevel().playSound(null, todos.blockPosition(), SoundEvents.WITHER_DEATH, SoundSource.MASTER, 0.6F, 0.5F);
        }
        Desejos.responder(p, Desejos.msg("dim_destruida", nome).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
    }

    public static void recriar(ServerPlayer p, ResourceKey<Level> dim) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        MundoOnipotente m = MundoOnipotente.get(server);
        String id = dim.location().toString();
        boolean estava = m.dimensoesDestruidas.remove(id);
        m.limpezasPendentes.remove(id);
        m.setDirty();
        Desejos.responder(p, Desejos.msg(estava ? "dim_recriada" : "dim_nao_destruida", nome(server, dim)).withStyle(ChatFormatting.GOLD));
    }

    /** Ninguém entra numa dimensão destruída (nem por portal). */
    @SubscribeEvent
    public static void aoViajar(EntityTravelToDimensionEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        MinecraftServer server = event.getEntity().getServer();
        if (server != null && destruida(server, event.getDimension())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void aoDesligando(ServerStoppingEvent event) {
        MinecraftServer server = event.getServer();
        MundoOnipotente m = MundoOnipotente.get(server);
        PARA_LIMPAR.clear();
        PARA_LIMPAR.addAll(m.limpezasPendentes);
        if (!m.limpezasPendentes.isEmpty()) {
            m.limpezasPendentes.clear();
            m.setDirty();
        }
        raizDoMundo = server.getWorldPath(LevelResource.ROOT);
        DESTRUICAO_PENDENTE.clear();
        FILA.clear();
        NA_FILA.clear();
    }

    /** Com o servidor desligado (arquivos fechados), apaga de verdade as dimensões destruídas. */
    @SubscribeEvent
    public static void aoDesligado(ServerStoppedEvent event) {
        if (raizDoMundo == null) return;
        for (String id : PARA_LIMPAR) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl == null) continue;
            ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION, rl);
            if (dim == Level.OVERWORLD) continue;
            Path pasta = DimensionType.getStorageFolder(dim, raizDoMundo);
            for (String sub : new String[]{"region", "entities", "poi"}) apagarPasta(pasta.resolve(sub));
            LOGGER.info("[Onipotência] Dimensão {} apagada da existência.", id);
        }
        PARA_LIMPAR.clear();
        raizDoMundo = null;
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

    // =====================================================================
    // Reescrever dimensões: regras de terreno
    // =====================================================================

    private static final Block[] BLOCOS_BASE = {
            Blocks.STONE, Blocks.DEEPSLATE, Blocks.NETHERRACK, Blocks.END_STONE, Blocks.BASALT, Blocks.BLACKSTONE,
            Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE, Blocks.TUFF, Blocks.CALCITE, Blocks.DIRT, Blocks.GRASS_BLOCK,
            Blocks.SAND, Blocks.SANDSTONE, Blocks.GRAVEL, Blocks.SOUL_SAND, Blocks.SOUL_SOIL, Blocks.CRIMSON_NYLIUM,
            Blocks.WARPED_NYLIUM, Blocks.SMOOTH_BASALT, Blocks.MAGMA_BLOCK};

    /** "base" = o chão/pedra principal de qualquer dimensão. Retorna quantos tipos de bloco foram trocados. */
    public static int adicionarRegra(ServerPlayer p, ResourceKey<Level> dim, String de, String para) {
        MinecraftServer server = p.getServer();
        if (server == null) return 0;
        Block destino = para.equals("minecraft:air") ? Blocks.AIR : bloco(para);
        if (destino == null) return 0;
        MundoOnipotente m = MundoOnipotente.get(server);
        Map<String, String> regras = m.regras.computeIfAbsent(dim.location().toString(), k -> new HashMap<>());
        String idDestino = BuiltInRegistries.BLOCK.getKey(destino).toString();
        int n = 0;
        if (de.equals("base")) {
            for (Block b : BLOCOS_BASE) {
                if (b == destino) continue;
                regras.put(BuiltInRegistries.BLOCK.getKey(b).toString(), idDestino);
                n++;
            }
        } else {
            Block origem = bloco(de);
            if (origem == null || origem == Blocks.AIR || origem == destino) return 0;
            regras.put(BuiltInRegistries.BLOCK.getKey(origem).toString(), idDestino);
            n = 1;
        }
        m.setDirty();
        recarregarCache(server);
        enfileirarCarregados(server, dim);
        return n;
    }

    public static boolean limparRegras(MinecraftServer server, ResourceKey<Level> dim) {
        MundoOnipotente m = MundoOnipotente.get(server);
        boolean tinha = m.regras.remove(dim.location().toString()) != null;
        if (tinha) {
            m.setDirty();
            recarregarCache(server);
        }
        return tinha;
    }

    // ---------- Processamento do terreno, aos poucos para não travar ----------

    private record Tarefa(ResourceKey<Level> dim, ChunkPos pos) {
        String chave() {
            return dim.location() + "|" + pos.x + "|" + pos.z;
        }
    }

    private static final ConcurrentLinkedQueue<Tarefa> FILA = new ConcurrentLinkedQueue<>();
    private static final Set<String> NA_FILA = ConcurrentHashMap.newKeySet();
    private static final Map<ResourceKey<Level>, Map<Block, BlockState>> REGRAS = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, BlockState> PREENCHIMENTO = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Integer> ALTURA = new ConcurrentHashMap<>();
    /** Dimensões apagadas por inteiro: todo bloco vira ar (o planeta apagado). */
    private static final Set<ResourceKey<Level>> VAZIAS = ConcurrentHashMap.newKeySet();

    public static void recarregarCache(MinecraftServer server) {
        MundoOnipotente m = MundoOnipotente.get(server);
        REGRAS.clear();
        for (Map.Entry<String, Map<String, String>> d : m.regras.entrySet()) {
            ResourceLocation rl = ResourceLocation.tryParse(d.getKey());
            if (rl == null) continue;
            Map<Block, BlockState> mapa = new HashMap<>();
            for (Map.Entry<String, String> r : d.getValue().entrySet()) {
                Block de = bloco(r.getKey());
                Block para = r.getValue().equals("minecraft:air") ? Blocks.AIR : bloco(r.getValue());
                if (de != null && para != null) mapa.put(de, para.defaultBlockState());
            }
            if (!mapa.isEmpty()) REGRAS.put(ResourceKey.create(Registries.DIMENSION, rl), mapa);
        }
        PREENCHIMENTO.clear();
        ALTURA.clear();
        VAZIAS.clear();
        if (m.planetaApagado) VAZIAS.add(Level.OVERWORLD);
        for (Map.Entry<Integer, MundoOnipotente.Criada> c : m.criadas.entrySet()) {
            Block b = bloco(c.getValue().bloco());
            if (b == null || b == Blocks.AIR) continue;
            PREENCHIMENTO.put(chaveVaga(c.getKey()), b.defaultBlockState());
            ALTURA.put(chaveVaga(c.getKey()), c.getValue().altura());
        }
    }

    private static boolean temTrabalho(ResourceKey<Level> dim) {
        return REGRAS.containsKey(dim) || PREENCHIMENTO.containsKey(dim) || VAZIAS.contains(dim);
    }

    private static void enfileirar(ResourceKey<Level> dim, ChunkPos pos) {
        Tarefa t = new Tarefa(dim, pos);
        if (NA_FILA.add(t.chave())) FILA.add(t);
    }

    /** Coloca na fila todos os chunks carregados, para serem apagados. */
    public static void esvaziarCarregados(MinecraftServer server, ResourceKey<Level> dim) {
        enfileirarCarregados(server, dim);
    }

    private static void enfileirarCarregados(MinecraftServer server, ResourceKey<Level> dim) {
        ServerLevel level = nivel(server, dim);
        if (level == null) return;
        int raio = Math.min(34, Math.max(server.getPlayerList().getViewDistance(), server.getPlayerList().getSimulationDistance()) + 2);
        for (ServerPlayer p : level.players()) {
            ChunkPos centro = p.chunkPosition();
            for (int dx = -raio; dx <= raio; dx++) {
                for (int dz = -raio; dz <= raio; dz++) {
                    if (level.getChunkSource().getChunkNow(centro.x + dx, centro.z + dz) != null) {
                        enfileirar(dim, new ChunkPos(centro.x + dx, centro.z + dz));
                    }
                }
            }
        }
    }

    @SubscribeEvent
    public static void aoCarregarChunk(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getChunk() instanceof LevelChunk)) return;
        if (temTrabalho(level.dimension())) enfileirar(level.dimension(), event.getChunk().getPos());
    }

    @SubscribeEvent
    public static void aoTick(ServerTickEvent.Post event) {
        // planeta apagado: de tempos em tempos passa de novo em tudo o que está carregado perto dos jogadores
        // (pega os pedaços que sobravam flutuando: areia que caiu, água que escorreu, chunks que já estavam carregados)
        if (!VAZIAS.isEmpty() && event.getServer().getTickCount() % 200 == 0 && FILA.size() < 2000) {
            for (ResourceKey<Level> dim : VAZIAS) enfileirarCarregados(event.getServer(), dim);
        }
        int orcamento = 24576; // blocos examinados por tick
        while (orcamento > 0) {
            Tarefa t = FILA.poll();
            if (t == null) break;
            NA_FILA.remove(t.chave());
            ServerLevel level = nivel(event.getServer(), t.dim());
            if (level == null) continue;
            LevelChunk chunk = level.getChunkSource().getChunkNow(t.pos().x, t.pos().z);
            if (chunk == null) continue;
            orcamento -= processarChunk(level, chunk);
        }
    }

    /** Aplica as regras/preenchimento num chunk. Retorna quantos blocos examinou. */
    private static int processarChunk(ServerLevel level, LevelChunk chunk) {
        ResourceKey<Level> dim = level.dimension();
        Map<Block, BlockState> regras = REGRAS.get(dim);
        BlockState preencher = PREENCHIMENTO.get(dim);
        boolean vazia = VAZIAS.contains(dim);
        BlockState ar = Blocks.AIR.defaultBlockState();
        int topo = level.getMinBuildHeight() + ALTURA.getOrDefault(dim, 0);
        int minX = chunk.getPos().getMinBlockX();
        int minZ = chunk.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int examinados = 0;

        LevelChunkSection[] secoes = chunk.getSections();
        for (int i = 0; i < secoes.length; i++) {
            LevelChunkSection secao = secoes[i];
            int baseY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
            boolean encher = preencher != null && baseY < topo && secao.getStates().maybeHas(BlockState::isAir);
            boolean trocar = regras != null && !secao.hasOnlyAir()
                    && secao.getStates().maybeHas(st -> regras.containsKey(st.getBlock()));
            boolean apagar = vazia && !secao.hasOnlyAir();
            if (!encher && !trocar && !apagar) continue;
            examinados += 4096;
            for (int y = 0; y < 16; y++) {
                int wy = baseY + y;
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        BlockState atual = secao.getBlockState(x, y, z);
                        BlockState novo = null;
                        if (apagar) novo = atual.isAir() ? null : ar;
                        else if (encher && wy < topo && atual.isAir()) novo = preencher;
                        else if (trocar) novo = regras.get(atual.getBlock());
                        if (novo != null && novo != atual) {
                            level.setBlock(pos.set(minX + x, wy, minZ + z), novo, 2 | 16);
                        }
                    }
                }
            }
        }
        return Math.max(examinados, 64);
    }

    @SubscribeEvent
    public static void aoIniciar(ServerStartedEvent event) {
        recarregarCache(event.getServer());
    }
}
