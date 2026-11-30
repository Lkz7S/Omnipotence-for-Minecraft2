package com.onipotencia;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;

/**
 * Versões do mundo (11ª dimensão): "duplicar o mundo" salva tudo e copia os arquivos de cada dimensão
 * (o mixin em ServerLevel#save faz a cópia logo depois que cada dimensão termina de salvar).
 *
 * "Tornar real" de dois jeitos:
 * - agora: o que está carregado em volta dos jogadores volta a ser como na versão, bloco por bloco (lendo os arquivos
 *   .mca da versão direto, sem fechar o mundo);
 * - ao reabrir: a versão inteira (todas as regiões, entidades, POIs) substitui o mundo quando ele for aberto de novo
 *   (antes, uma cópia do estado atual é guardada, por segurança).
 */
public final class Versoes {
    private Versoes() {}

    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static final String[] PASTAS = {"region", "entities", "poi"};
    /** Enquanto não é null, cada dimensão que termina de salvar é copiada para cá. */
    private static volatile Path destinoPendente;
    private static int copiadas;

    public static Path pasta(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("onipotencia_versoes");
    }

    private static String nomeDaDimensao(ResourceKey<Level> k) {
        return k.location().toString().replace(':', '_').replace('/', '_');
    }

    private static String nomeSeguro(String nome) {
        String s = nome.replaceAll("[^A-Za-z0-9_\\-]", "_");
        return s.isEmpty() ? "versao" : (s.length() > 40 ? s.substring(0, 40) : s);
    }

    // =====================================================================
    // Duplicar
    // =====================================================================

    public static void criar(ServerPlayer p, String nomePedido) {
        MinecraftServer server = p.serverLevel().getServer();
        String nome = nomeSeguro(nomePedido != null && !nomePedido.isBlank() ? nomePedido
                : "versao_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")));
        Path destino = pasta(server).resolve(nome);
        try {
            Files.createDirectories(destino);
        } catch (IOException e) {
            Desejos.erro(p, "versao_erro", e.getMessage());
            return;
        }
        copiadas = 0;
        destinoPendente = destino;
        try {
            server.saveAllChunks(true, true, true);
        } finally {
            destinoPendente = null;
        }
        StringBuilder mapa = new StringBuilder();
        for (ServerLevel nivel : server.getAllLevels()) {
            mapa.append(nomeDaDimensao(nivel.dimension())).append('=').append(nivel.dimension().location()).append('\n');
        }
        try {
            Files.writeString(destino.resolve("dimensoes.txt"), mapa.toString(), StandardCharsets.UTF_8);
            Files.writeString(destino.resolve("info.txt"), "criada=" + LocalDateTime.now() + "\npor=" + p.getGameProfile().getName()
                    + "\n", StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // só informação
        }
        Desejos.ok(p, "versao_criada", nome, copiadas);
    }

    /** Chamado pelo mixin no fim de ServerLevel#save: se o mundo está sendo duplicado, copia esta dimensão. */
    public static void aposSalvar(ServerLevel nivel) {
        Path destino = destinoPendente;
        if (destino == null) return;
        try {
            Path raiz = nivel.getServer().getWorldPath(LevelResource.ROOT);
            Path origem = DimensionType.getStorageFolder(nivel.dimension(), raiz);
            Path alvo = destino.resolve(nomeDaDimensao(nivel.dimension()));
            for (String sub : PASTAS) copiarPasta(origem.resolve(sub), alvo.resolve(sub));
            copiadas++;
        } catch (Throwable t) {
            LOGGER.warn("Onipotência: não deu para copiar {} para a versão: {}", nivel.dimension().location(), t.toString());
        }
    }

    private static void copiarPasta(Path de, Path para) throws IOException {
        if (!Files.isDirectory(de)) return;
        Files.createDirectories(para);
        try (Stream<Path> s = Files.walk(de)) {
            for (Path f : (Iterable<Path>) s::iterator) {
                Path rel = de.relativize(f);
                Path dest = para.resolve(rel.toString());
                if (Files.isDirectory(f)) Files.createDirectories(dest);
                else Files.copy(f, dest, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    private static void apagarPasta(Path p) throws IOException {
        if (!Files.exists(p)) return;
        try (Stream<Path> s = Files.walk(p)) {
            List<Path> l = new ArrayList<>();
            s.forEach(l::add);
            l.sort(Comparator.reverseOrder());
            for (Path f : l) Files.deleteIfExists(f);
        }
    }

    public static List<String> listar(MinecraftServer server) {
        List<String> out = new ArrayList<>();
        Path base = pasta(server);
        if (!Files.isDirectory(base)) return out;
        try (Stream<Path> s = Files.list(base)) {
            s.filter(Files::isDirectory).map(f -> f.getFileName().toString()).sorted().forEach(out::add);
        } catch (IOException ignored) {
            // nada
        }
        return out;
    }

    public static void apagar(ServerPlayer p, String nome) {
        try {
            apagarPasta(pasta(p.serverLevel().getServer()).resolve(nomeSeguro(nome)));
            Desejos.ok(p, "versao_apagada", nome);
        } catch (IOException e) {
            Desejos.erro(p, "versao_erro", e.getMessage());
        }
    }

    // =====================================================================
    // Tornar real ao reabrir o mundo
    // =====================================================================

    public static void realAoAbrir(ServerPlayer p, String nome) {
        MinecraftServer server = p.serverLevel().getServer();
        if (!Files.isDirectory(pasta(server).resolve(nomeSeguro(nome)))) {
            Desejos.erro(p, "versao_nao_existe", nome);
            return;
        }
        try {
            Files.writeString(pasta(server).resolve("restaurar.txt"), nomeSeguro(nome), StandardCharsets.UTF_8);
            Desejos.ok(p, "versao_ao_abrir", nome);
        } catch (IOException e) {
            Desejos.erro(p, "versao_erro", e.getMessage());
        }
    }

    /** Antes das dimensões carregarem: se uma versão foi escolhida, ela vira o mundo. */
    @SubscribeEvent
    public static void aoComecar(ServerAboutToStartEvent event) {
        MinecraftServer server = event.getServer();
        Path base = pasta(server);
        Path pedido = base.resolve("restaurar.txt");
        if (!Files.exists(pedido)) return;
        try {
            String nome = Files.readString(pedido, StandardCharsets.UTF_8).trim();
            Path versao = base.resolve(nome);
            Path raiz = server.getWorldPath(LevelResource.ROOT);
            Path mapa = versao.resolve("dimensoes.txt");
            if (Files.isDirectory(versao) && Files.exists(mapa)) {
                Path seguranca = base.resolve("antes_de_" + nome + "_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH-mm-ss")));
                for (String linha : Files.readAllLines(mapa, StandardCharsets.UTF_8)) {
                    int i = linha.indexOf('=');
                    if (i <= 0) continue;
                    ResourceLocation rl = ResourceLocation.tryParse(linha.substring(i + 1).trim());
                    if (rl == null) continue;
                    Path pastaDim = DimensionType.getStorageFolder(ResourceKey.create(Registries.DIMENSION, rl), raiz);
                    Path daVersao = versao.resolve(linha.substring(0, i));
                    if (!Files.isDirectory(daVersao)) continue;
                    for (String sub : PASTAS) {
                        copiarPasta(pastaDim.resolve(sub), seguranca.resolve(linha.substring(0, i)).resolve(sub));
                        apagarPasta(pastaDim.resolve(sub));
                        copiarPasta(daVersao.resolve(sub), pastaDim.resolve(sub));
                    }
                }
                LOGGER.info("Onipotência: a versão {} virou o mundo real (cópia de segurança em {}).", nome, seguranca);
            }
        } catch (Throwable t) {
            LOGGER.error("Onipotência: não deu para trocar a versão do mundo", t);
        } finally {
            try {
                Files.deleteIfExists(pedido);
            } catch (IOException ignored) {
                // nada
            }
        }
    }

    // =====================================================================
    // Tornar real agora (o que está carregado), lendo os .mca da versão
    // =====================================================================

    private record Trabalho(ServerPlayer dono, ServerLevel nivel, Path regioes, LongArrayList chunks, int[] feitos) {}

    private static final List<Trabalho> TRABALHOS = new ArrayList<>();

    public static void realAgora(ServerPlayer p, String nome) {
        MinecraftServer server = p.serverLevel().getServer();
        Path versao = pasta(server).resolve(nomeSeguro(nome));
        if (!Files.isDirectory(versao)) {
            Desejos.erro(p, "versao_nao_existe", nome);
            return;
        }
        int distancia = Math.max(2, Math.min(16, server.getPlayerList().getViewDistance()));
        int total = 0;
        for (ServerLevel nivel : server.getAllLevels()) {
            Path regioes = versao.resolve(nomeDaDimensao(nivel.dimension())).resolve("region");
            if (!Files.isDirectory(regioes)) continue;
            LongArrayList chunks = new LongArrayList();
            List<int[]> centros = new ArrayList<>();
            for (ServerPlayer pl : nivel.players()) centros.add(new int[]{pl.chunkPosition().x, pl.chunkPosition().z, distancia, 0});
            // quem está noutra dimensão (ou fora do mundo) conta pelo lugar de onde saiu (num raio menor, carregando se precisar)
            for (ServerPlayer pl : server.getPlayerList().getPlayers()) {
                Mundos.Origem o = Mundos.numero(pl.level()) != 3 ? Mundos.origem(pl) : null;
                if (o != null && o.nivel() == nivel) {
                    centros.add(new int[]{((int) Math.floor(o.pos().x)) >> 4, ((int) Math.floor(o.pos().z)) >> 4, Math.min(distancia, 6), 1});
                }
            }
            for (int[] centro : centros) {
                int cx = centro[0], cz = centro[1], raio = centro[2];
                boolean carregar = centro[3] == 1;
                for (int x = -raio; x <= raio; x++) {
                    for (int z = -raio; z <= raio; z++) {
                        long k = net.minecraft.world.level.ChunkPos.asLong(cx + x, cz + z);
                        if (!chunks.contains(k) && (carregar || nivel.hasChunk(cx + x, cz + z))) chunks.add(k);
                    }
                }
            }
            if (chunks.isEmpty()) continue;
            total += chunks.size();
            TRABALHOS.add(new Trabalho(p, nivel, regioes, chunks, new int[1]));
        }
        if (total == 0) Desejos.erro(p, "versao_nada_carregado");
        else Desejos.ok(p, "versao_agora", nome, total);
    }

    @SubscribeEvent
    public static void aoTick(ServerTickEvent.Post event) {
        if (TRABALHOS.isEmpty()) return;
        Trabalho t = TRABALHOS.get(0);
        int n = 0;
        while (!t.chunks().isEmpty() && n < 3) {
            long k = t.chunks().removeLong(t.chunks().size() - 1);
            int cx = net.minecraft.world.level.ChunkPos.getX(k), cz = net.minecraft.world.level.ChunkPos.getZ(k);
            try {
                CompoundTag c = lerChunk(t.regioes(), cx, cz);
                if (c != null) t.feitos()[0] += aplicar(t.nivel(), cx, cz, c);
            } catch (Throwable e) {
                LOGGER.warn("Onipotência: chunk {},{} da versão não pôde ser lido: {}", cx, cz, e.toString());
            }
            n++;
        }
        if (t.chunks().isEmpty()) {
            TRABALHOS.remove(0);
            if (!t.dono().isRemoved()) {
                t.dono().displayClientMessage(Desejos.msg("versao_agora_fim", t.nivel().dimension().location().toString(), t.feitos()[0])
                        .withStyle(ChatFormatting.LIGHT_PURPLE), false);
            }
        }
    }

    /** Lê um chunk de um arquivo de região (.mca) do jeito que o Minecraft grava. */
    public static CompoundTag lerChunk(Path pastaRegioes, int cx, int cz) throws IOException {
        Path f = pastaRegioes.resolve("r." + (cx >> 5) + "." + (cz >> 5) + ".mca");
        if (!Files.exists(f)) return null;
        try (RandomAccessFile raf = new RandomAccessFile(f.toFile(), "r")) {
            if (raf.length() < 8192) return null;
            int indice = (cx & 31) + (cz & 31) * 32;
            raf.seek(indice * 4L);
            int local = raf.readInt();
            if (local == 0) return null;
            long inicio = (long) (local >>> 8) * 4096L;
            if (inicio + 5 > raf.length()) return null;
            raf.seek(inicio);
            int tamanho = raf.readInt();
            int tipo = raf.readUnsignedByte();
            InputStream bruto;
            if ((tipo & 128) != 0) {
                Path externo = pastaRegioes.resolve("c." + cx + "." + cz + ".mcc");
                if (!Files.exists(externo)) return null;
                bruto = Files.newInputStream(externo);
                tipo &= 127;
            } else {
                if (tamanho <= 1 || inicio + 4 + tamanho > raf.length()) return null;
                byte[] dados = new byte[tamanho - 1];
                raf.readFully(dados);
                bruto = new ByteArrayInputStream(dados);
            }
            InputStream des = switch (tipo) {
                case 1 -> new GZIPInputStream(bruto);
                case 2 -> new InflaterInputStream(bruto);
                case 3 -> bruto;
                default -> null;
            };
            if (des == null) {
                bruto.close();
                return null;
            }
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(des))) {
                return NbtIo.read(in);
            }
        }
    }

    /** Põe no mundo os blocos (e o conteúdo dos baús, fornalhas...) do chunk da versão. Devolve quantos mudaram. */
    private static int aplicar(ServerLevel nivel, int cx, int cz, CompoundTag chunk) {
        ListTag secoes = chunk.getList("sections", Tag.TAG_COMPOUND);
        int mudaram = 0;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int minSecao = nivel.getMinSection(), maxSecao = nivel.getMaxSection();
        for (int s = 0; s < secoes.size(); s++) {
            CompoundTag sec = secoes.getCompound(s);
            int sy = sec.getByte("Y");
            if (sy < minSecao || sy >= maxSecao || !sec.contains("block_states", Tag.TAG_COMPOUND)) continue;
            CompoundTag bs = sec.getCompound("block_states");
            ListTag paleta = bs.getList("palette", Tag.TAG_COMPOUND);
            if (paleta.isEmpty()) continue;
            BlockState[] estados = new BlockState[paleta.size()];
            for (int i = 0; i < paleta.size(); i++) {
                try {
                    estados[i] = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), paleta.getCompound(i));
                } catch (Throwable t) {
                    estados[i] = Blocks.AIR.defaultBlockState();
                }
            }
            long[] dados = bs.getLongArray("data");
            int bits = paleta.size() <= 1 ? 0 : Math.max(4, 32 - Integer.numberOfLeadingZeros(paleta.size() - 1));
            int porLong = bits == 0 ? 0 : 64 / bits;
            long mascara = bits == 0 ? 0 : (1L << bits) - 1;
            for (int i = 0; i < 4096; i++) {
                int v = 0;
                if (bits > 0) {
                    int li = i / porLong;
                    if (li >= dados.length) break;
                    v = (int) ((dados[li] >>> ((i % porLong) * bits)) & mascara);
                    if (v >= estados.length) v = 0;
                }
                int x = i & 15, z = (i >> 4) & 15, y = (i >> 8) & 15;
                m.set(cx * 16 + x, sy * 16 + y, cz * 16 + z);
                BlockState alvo = estados[v];
                BlockState atual = nivel.getBlockState(m);
                if (atual != alvo) {
                    nivel.setBlock(m, alvo, Block.UPDATE_CLIENTS);
                    mudaram++;
                }
            }
        }
        // o que tinha dentro dos blocos (baús, placas, fornalhas...)
        ListTag bes = chunk.getList("block_entities", Tag.TAG_COMPOUND);
        for (int i = 0; i < bes.size(); i++) {
            CompoundTag be = bes.getCompound(i);
            BlockPos pos = new BlockPos(be.getInt("x"), be.getInt("y"), be.getInt("z"));
            BlockEntity atual = nivel.getBlockEntity(pos);
            if (atual == null) continue;
            try {
                atual.loadWithComponents(be, nivel.registryAccess());
                atual.setChanged();
                BlockState s = nivel.getBlockState(pos);
                nivel.sendBlockUpdated(pos, s, s, Block.UPDATE_CLIENTS);
            } catch (Throwable ignored) {
                // um bloco de outro mod com dados estranhos: fica como está
            }
        }
        return mudaram;
    }
}
