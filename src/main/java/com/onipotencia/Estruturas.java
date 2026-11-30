package com.onipotencia;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Criar estruturas: as do próprio jogo (vila, templos, mansão, cidade antiga, fortalezas...)
 * e formas feitas de qualquer bloco (esfera, cúpula, cubo, pirâmide, torre, casa, muro, ponte, castelo).
 */
public final class Estruturas {

    /** Estruturas do jogo: id, e as frases que as chamam (mais específicas primeiro). */
    private static final String[][] DO_JOGO = {
            {"minecraft:village_desert", " vila do deserto", " vila deserto", " aldeia do deserto", " desert village", " aldea del desierto", " aldea desierto", " pueblo del desierto"},
            {"minecraft:village_savanna", " vila da savana", " vila savana", " aldeia da savana", " savanna village", " aldea de la sabana", " aldea sabana"},
            {"minecraft:village_snowy", " vila da neve", " vila de neve", " vila nevada", " aldeia da neve", " snowy village", " snow village", " aldea nevada", " aldea de nieve"},
            {"minecraft:village_taiga", " vila da taiga", " vila taiga", " aldeia da taiga", " taiga village", " aldea de la taiga", " aldea taiga"},
            {"minecraft:village_plains", " vila", " vilarejo", " aldeia", " village", " aldea", " pueblo"},
            {"minecraft:pillager_outpost", " posto avancado", " posto dos saqueadores", " torre dos saqueadores", " pillager outpost", " outpost", " puesto de saqueadores", " puesto avanzado"},
            {"minecraft:mansion", " mansao", " mansion"},
            {"minecraft:desert_pyramid", " templo do deserto", " piramide do deserto", " desert temple", " desert pyramid", " templo del desierto", " piramide del desierto"},
            {"minecraft:jungle_pyramid", " templo da selva", " templo da floresta", " jungle temple", " templo de la jungla", " templo de la selva"},
            {"minecraft:igloo", " iglu", " igloo"},
            {"minecraft:swamp_hut", " cabana da bruxa", " casa da bruxa", " witch hut", " swamp hut", " cabana de la bruja", " choza de bruja", " casa de la bruja"},
            {"minecraft:monument", " monumento", " monument", " templo do oceano", " templo oceanico"},
            {"minecraft:fortress", " fortaleza do nether", " fortaleza no nether", " fortaleza do inferno", " nether fortress",
                    " fortaleza del nether", " fortaleza de nether"},
            {"minecraft:stronghold", " stronghold", " fortaleza do end", " fortaleza do fim", " fortaleza subterranea",
                    " fortaleza do portal", " fortaleza com portal", " fortaleza del end", " fortaleza subterranea"},
            {"minecraft:bastion_remnant", " bastiao", " bastion"},
            {"minecraft:end_city", " cidade do end", " end city", " ciudad del end"},
            {"minecraft:ancient_city", " cidade antiga", " ancient city", " ciudad antigua", " cidade ancestral"},
            {"minecraft:trial_chambers", " camaras de provacao", " camara de provacao", " camaras do desafio", " trial chamber", " camaras de desafio", " camara de pruebas", " camaras de prueba", " camaras del desafio"},
            {"minecraft:trail_ruins", " ruinas da trilha", " ruinas de trilha", " trail ruins", " ruinas del sendero", " ruinas de sendero"},
            {"minecraft:ruined_portal", " portal em ruinas", " portal arruinado", " ruined portal", " portal en ruinas", " portal destruido"},
            {"minecraft:shipwreck", " naufragio", " navio naufragado", " shipwreck", " barco hundido", " barco naufragado"},
            {"minecraft:ocean_ruin_warm", " ruinas oceanicas", " ruina oceanica", " ocean ruin", " ruinas del oceano", " ruinas submarinas"},
            {"minecraft:mineshaft", " mina abandonada", " mineshaft", " mina "},
            {"minecraft:buried_treasure", " tesouro enterrado", " buried treasure", " tesoro enterrado"},
            {"minecraft:nether_fossil", " fossil do nether", " nether fossil", " fosil del nether"}};

    private enum Forma { ESFERA, CUPULA, CUBO, PIRAMIDE, TORRE, CASA, MURO, PONTE, CASTELO }

    private Estruturas() {}

    /** Existe alguma estrutura citada no texto? (usado para decidir se o pedido é de estrutura) */
    public static boolean citada(Desejos.Pedido d) {
        return idDoJogo(d) != null || forma(d) != null;
    }

    private static String idDoJogo(Desejos.Pedido d) {
        for (String[] linha : DO_JOGO) {
            for (int i = 1; i < linha.length; i++) if (d.tem(linha[i])) return linha[0];
        }
        // "fortaleza" sozinha: a do Nether (é a que todo mundo chama de fortaleza); "stronghold" / "fortaleza do End" é a outra
        if (d.tem(" fortaleza", " fortress", " fortalezas")) return "minecraft:fortress";
        return null;
    }

    /** O nome da estrutura no idioma do jogador ("Fortaleza do Nether", não "fortress"). */
    static net.minecraft.network.chat.Component nome(String id) {
        String path = id.substring(id.indexOf(':') + 1);
        return Desejos.msg("estrutura_nome_" + path);
    }

    private static Forma forma(Desejos.Pedido d) {
        if (d.tem(" esfera", " bola ", " sphere", " ball", " globo", " orbe")) return Forma.ESFERA;
        if (d.tem(" cupula", " domo", " dome", " abobada")) return Forma.CUPULA;
        if (d.tem(" castelo", " castle", " castillo")) return Forma.CASTELO;
        if (d.tem(" piramide", " pyramid")) return Forma.PIRAMIDE;
        if (d.tem(" torre", " tower")) return Forma.TORRE;
        if (d.tem(" casa", " house", " cabana", " cabin", " casinha")) return Forma.CASA;
        if (d.tem(" muralha", " muro", " wall", " muralla", " parede")) return Forma.MURO;
        if (d.tem(" ponte", " bridge", " puente")) return Forma.PONTE;
        if (d.tem(" cubo", " caixa", " cube", " box", " caja")) return Forma.CUBO;
        return null;
    }

    /** Palavras de apagar: "apague a vila", "destrua a torre", "remova a esfera". */
    private static boolean querApagar(Desejos.Pedido d) {
        return !d.ligar() || d.tem(" apag", " remov", " destru", " delet", " erase", " borr", " desfaz", " desfa", " sumir",
                " suma ", " some ", " elimin", " quit", " tire ", " tira ", " desconstr", " demol", " remove", " destroy");
    }

    public static void criar(ServerPlayer p, Desejos.Pedido d) {
        if (querApagar(d)) {
            apagar(p, d);
            return;
        }
        String id = idDoJogo(d);
        if (id != null) {
            criarDoJogo(p, id);
            return;
        }
        Forma f = forma(d);
        if (f == null) {
            Desejos.erro(p, "estrutura_como");
            return;
        }
        criarForma(p, d, f);
    }

    private static void criarDoJogo(ServerPlayer p, String id) {
        int distancia = id.equals("minecraft:mansion") ? 64 : id.contains("village") || id.contains("city") ? 40 : 24;
        BlockPos pos = p.blockPosition().relative(p.getDirection(), distancia);
        Desejos.ok(p, "estrutura_jogo", nome(id));
        if (id.equals("minecraft:fortress")) Desejos.responder(p, Desejos.msg("estrutura_dica_fortaleza")
                .withStyle(net.minecraft.ChatFormatting.GRAY, net.minecraft.ChatFormatting.ITALIC));
        Desejos.comando(p, "place structure " + id + " " + pos.getX() + " " + pos.getY() + " " + pos.getZ());
    }

    // =====================================================================
    // Formas de qualquer bloco
    // =====================================================================

    private static final class Obra {
        final ServerLevel nivel;
        int blocos;
        long[] posicoes = new long[1024];

        Obra(ServerLevel nivel) {
            this.nivel = nivel;
        }

        void por(BlockPos pos, BlockState estado) {
            if (pos.getY() < nivel.getMinBuildHeight() || pos.getY() >= nivel.getMaxBuildHeight()) return;
            if (nivel.getBlockState(pos).getDestroySpeed(nivel, pos) < 0) return; // não apaga bedrock, portais...
            nivel.setBlock(pos, estado, Block.UPDATE_CLIENTS);
            if (estado.isAir()) return;
            if (blocos == posicoes.length) posicoes = Arrays.copyOf(posicoes, blocos * 2);
            posicoes[blocos++] = pos.asLong();
        }
    }

    /** Uma forma criada pelo Onipotente (lembrada até o servidor desligar, para poder apagar depois). */
    private record Construcao(UUID dono, String dim, Forma forma, long[] posicoes, BlockPos centro) {}

    private static final List<Construcao> CONSTRUIDAS = new ArrayList<>();

    private static void criarForma(ServerPlayer p, Desejos.Pedido d, Forma f) {
        Block citado = Alvos.blocoCitado(d.texto(), d.idioma());
        BlockState material = citado != null ? citado.defaultBlockState() : padrao(f).defaultBlockState();
        boolean macico = d.tem(" macic", " solid", " cheia", " cheio", " compact", " llena", " lleno", " maciz");
        boolean oco = d.tem(" oca", " oco ", " hollow", " vazia", " vazio", " hueca", " hueco");
        Direction frente = p.getDirection();
        BlockPos base = p.blockPosition();
        Obra obra = new Obra(p.serverLevel());

        switch (f) {
            case ESFERA -> {
                int r = limitar(d.numero(8), 1, macico ? 40 : 64);
                BlockPos c = base.relative(frente, r + 3).above(r);
                esfera(obra, c, r, !macico, false, material);
            }
            case CUPULA -> {
                int r = limitar(d.numero(12), 2, macico ? 40 : 64);
                BlockPos c = base.relative(frente, r + 3);
                esfera(obra, c, r, !macico, true, material);
            }
            case CUBO -> {
                int l = limitar(d.numero(9), 1, macico ? 64 : 96);
                BlockPos c = base.relative(frente, l / 2 + 3);
                cubo(obra, c, l, !macico, material);
            }
            case PIRAMIDE -> {
                int h = limitar(d.numero(12), 2, 64);
                BlockPos c = base.relative(frente, h + 3);
                piramide(obra, c, h, oco, material);
            }
            case TORRE -> {
                int h = limitar(d.numero(20), 4, 256);
                int r = d.tem(" larga", " wide", " ancha", " grossa") ? 5 : 3;
                BlockPos c = base.relative(frente, r + 3);
                torre(obra, c, h, r, frente.getOpposite(), material, true);
            }
            case CASA -> {
                BlockPos c = base.relative(frente, 7);
                casa(obra, c, frente, material);
            }
            case MURO -> {
                int l = limitar(d.numero(32), 3, 256);
                int h = d.valores().size() >= 2 ? limitar((int) Math.min(256, d.valores().get(1)), 2, 128) : 6;
                muro(obra, base.relative(frente, 4), frente.getClockWise(), l, h, material);
            }
            case PONTE -> {
                int l = limitar(d.numero(32), 3, 512);
                ponte(obra, base.below(), frente, l, material);
            }
            case CASTELO -> {
                int s = limitar(d.numero(25), 13, 61);
                if (s % 2 == 0) s++;
                BlockPos c = base.relative(frente, s / 2 + 6);
                castelo(obra, c, s, frente, material);
            }
        }
        ServerLevel nivel = p.serverLevel();
        if (obra.blocos > 0) {
            CONSTRUIDAS.add(new Construcao(p.getUUID(), nivel.dimension().location().toString(), f,
                    Arrays.copyOf(obra.posicoes, obra.blocos), base.relative(frente, 6)));
            while (CONSTRUIDAS.size() > 64) CONSTRUIDAS.remove(0);
        }
        nivel.sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 1.0, p.getZ(), 30, 1.5, 0.5, 1.5, 0.05);
        nivel.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.6F, 1.6F);
        Component nomeBloco = material.getBlock().getName();
        Desejos.ok(p, "estrutura_criada", Desejos.msg("forma_" + f.name().toLowerCase()), nomeBloco, obra.blocos);
    }

    // =====================================================================
    // Apagar estruturas
    // =====================================================================

    public static void apagar(ServerPlayer p, Desejos.Pedido d) {
        String id = idDoJogo(d);
        Forma f = forma(d);
        boolean todas = d.tem(" todas", " todos", " all ", " every", " todo ");
        if (id == null) {
            int n = apagarConstrucoes(p, f, todas);
            if (n > 0) {
                Desejos.ok(p, "estrutura_apagada", n);
                return;
            }
            if (f != null) {
                Desejos.erro(p, "estrutura_nao_achada");
                return;
            }
        }
        StructureStart inicio = acharDoJogo(p, id);
        if (inicio == null) {
            Desejos.erro(p, "estrutura_nao_achada");
            return;
        }
        int n = apagarDoJogo(p.serverLevel(), inicio);
        Desejos.ok(p, "estrutura_apagada", n);
    }

    private static int apagarConstrucoes(ServerPlayer p, Forma f, boolean todas) {
        String dim = p.level().dimension().location().toString();
        ServerLevel nivel = p.serverLevel();
        int n = 0;
        for (int i = CONSTRUIDAS.size() - 1; i >= 0; i--) {
            Construcao c = CONSTRUIDAS.get(i);
            if (!c.dim().equals(dim) || (f != null && c.forma() != f)) continue;
            if (c.centro().distSqr(p.blockPosition()) > 256.0 * 256.0) continue;
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (long l : c.posicoes()) {
                m.set(l);
                if (!nivel.getBlockState(m).isAir()) nivel.setBlock(m, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            nivel.sendParticles(ParticleTypes.POOF, c.centro().getX() + 0.5, c.centro().getY() + 2.0, c.centro().getZ() + 0.5,
                    40, 3.0, 2.0, 3.0, 0.05);
            CONSTRUIDAS.remove(i);
            n++;
            if (!todas) break;
        }
        return n;
    }

    /** A estrutura do jogo (vila, templo...) em que você está ou que está mais perto (até ~96 blocos). */
    private static StructureStart acharDoJogo(ServerPlayer p, String id) {
        ServerLevel nivel = p.serverLevel();
        Predicate<Holder<Structure>> filtro = h -> {
            if (id == null) return true;
            String nome = h.unwrapKey().map(k -> k.location().toString()).orElse("");
            if (id.contains("village")) return nome.contains("village");
            if (id.contains("ocean_ruin")) return nome.contains("ocean_ruin");
            return nome.startsWith(id);
        };
        BlockPos centro = p.blockPosition();
        List<BlockPos> pontos = new ArrayList<>();
        for (int dx = -96; dx <= 96; dx += 8) {
            for (int dz = -96; dz <= 96; dz += 8) pontos.add(centro.offset(dx, 0, dz));
        }
        pontos.sort(Comparator.comparingDouble(b -> b.distSqr(centro)));
        for (BlockPos b : pontos) {
            if (!nivel.hasChunkAt(b)) continue;
            int topo = nivel.getHeight(Heightmap.Types.WORLD_SURFACE, b.getX(), b.getZ());
            for (int y : new int[]{centro.getY(), topo - 1, topo - 4}) {
                StructureStart s = nivel.structureManager().getStructureWithPieceAt(new BlockPos(b.getX(), y, b.getZ()), filtro);
                if (s != null && s.isValid()) return s;
            }
        }
        return null;
    }

    /** Tira tudo o que foi construído (mantém o terreno natural) e as criaturas de dentro. */
    private static int apagarDoJogo(ServerLevel nivel, StructureStart inicio) {
        int n = 0;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (StructurePiece peca : inicio.getPieces()) {
            BoundingBox caixa = peca.getBoundingBox();
            for (int x = caixa.minX(); x <= caixa.maxX(); x++) {
                for (int z = caixa.minZ(); z <= caixa.maxZ(); z++) {
                    for (int y = caixa.minY(); y <= caixa.maxY(); y++) {
                        m.set(x, y, z);
                        if (!nivel.hasChunkAt(m)) continue;
                        BlockState s = nivel.getBlockState(m);
                        if (s.isAir() || s.getDestroySpeed(nivel, m) < 0) continue;
                        if (s.is(Blocks.DIRT_PATH) || s.is(Blocks.FARMLAND)) {
                            nivel.setBlock(m, Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
                            continue;
                        }
                        if (natural(s)) continue;
                        nivel.setBlock(m, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                        n++;
                    }
                }
            }
        }
        AABB tudo = AABB.of(inicio.getBoundingBox()).inflate(2.0);
        for (Entity e : nivel.getEntities((Entity) null, tudo, x -> x instanceof Mob)) e.discard();
        BlockPos c = inicio.getBoundingBox().getCenter();
        nivel.sendParticles(ParticleTypes.POOF, c.getX() + 0.5, c.getY() + 2.0, c.getZ() + 0.5, 80, 8.0, 3.0, 8.0, 0.05);
        return n;
    }

    /** Terreno do próprio mundo (fica): terra, pedra, areia, neve, gelo, folhas, plantas, água... */
    private static boolean natural(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.BASE_STONE_NETHER)
                || s.is(BlockTags.SAND) || s.is(BlockTags.SNOW) || s.is(BlockTags.ICE) || s.is(BlockTags.TERRACOTTA)
                || s.is(BlockTags.NYLIUM) || s.is(BlockTags.LEAVES) || s.is(Blocks.GRAVEL) || s.is(Blocks.SANDSTONE)
                || s.is(Blocks.RED_SANDSTONE) || s.is(Blocks.CLAY) || s.is(Blocks.END_STONE) || s.is(Blocks.BEDROCK)
                || !s.getFluidState().isEmpty() || s.canBeReplaced();
    }

    private static Block padrao(Forma f) {
        return switch (f) {
            case ESFERA, CUPULA -> Blocks.GLASS;
            case CUBO -> Blocks.STONE;
            case PIRAMIDE -> Blocks.SANDSTONE;
            case TORRE, MURO, CASTELO -> Blocks.STONE_BRICKS;
            case CASA, PONTE -> Blocks.OAK_PLANKS;
        };
    }

    private static int limitar(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static void esfera(Obra o, BlockPos c, int r, boolean oca, boolean metade, BlockState m) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = metade ? 0 : -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (dist > r + 0.5) continue;
                    if (oca && dist < r - 0.5) continue;
                    o.por(c.offset(dx, dy, dz), m);
                }
            }
        }
    }

    private static void cubo(Obra o, BlockPos c, int l, boolean oco, BlockState m) {
        int a = -(l / 2);
        int b = a + l - 1;
        for (int x = a; x <= b; x++) {
            for (int y = 0; y < l; y++) {
                for (int z = a; z <= b; z++) {
                    boolean face = x == a || x == b || y == 0 || y == l - 1 || z == a || z == b;
                    if (oco && !face) continue;
                    o.por(c.offset(x, y, z), m);
                }
            }
        }
    }

    private static void piramide(Obra o, BlockPos c, int h, boolean oca, BlockState m) {
        for (int y = 0; y < h; y++) {
            int meio = h - 1 - y;
            for (int x = -meio; x <= meio; x++) {
                for (int z = -meio; z <= meio; z++) {
                    boolean borda = Math.abs(x) == meio || Math.abs(z) == meio;
                    if (oca && !borda && y > 0) continue;
                    o.por(c.offset(x, y, z), m);
                }
            }
        }
    }

    /** Torre redonda: paredes, porta, janelas, escada de mão, topo com ameias. */
    private static void torre(Obra o, BlockPos c, int h, int r, Direction ladoPorta, BlockState m, boolean comPorta) {
        BlockState vidro = Blocks.GLASS_PANE.defaultBlockState();
        Direction fundo = ladoPorta.getOpposite();
        BlockPos escada = c.relative(fundo, r - 1);
        for (int y = 0; y <= h; y++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    double dist = Math.sqrt(dx * dx + dz * dz);
                    if (dist > r + 0.5) continue;
                    BlockPos pos = c.offset(dx, y, dz);
                    boolean parede = dist >= r - 0.5;
                    if (y == h) {
                        if (parede && ((dx + dz) & 1) == 0) o.por(pos, m); // ameias
                        continue;
                    }
                    if (y == 0 || (y == h - 1 && !pos.equals(escada.above(h - 1)))) {
                        o.por(pos, m);
                        continue;
                    }
                    if (!parede) {
                        o.por(pos, Blocks.AIR.defaultBlockState());
                        continue;
                    }
                    boolean janela = y % 4 == 2 && (dx == 0 || dz == 0);
                    o.por(pos, janela ? vidro : m);
                }
            }
        }
        if (comPorta) {
            BlockPos porta = c.relative(ladoPorta, r);
            o.por(porta.above(1), Blocks.AIR.defaultBlockState());
            o.por(porta.above(2), Blocks.AIR.defaultBlockState());
        }
        BlockState degrau = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, ladoPorta);
        for (int y = 1; y < h; y++) o.por(escada.above(y), degrau);
    }

    /** Casinha 9x9 com porta, janelas, telhado, cama, baú, bancada, fornalha e lanternas. */
    private static void casa(Obra o, BlockPos c, Direction frente, BlockState m) {
        Direction lado = frente.getClockWise();
        Direction porta = frente.getOpposite(); // a porta fica virada para você
        BlockState chao = Blocks.SPRUCE_PLANKS.defaultBlockState();
        BlockState tronco = Blocks.OAK_LOG.defaultBlockState();
        BlockState vidro = Blocks.GLASS_PANE.defaultBlockState();
        BlockState ar = Blocks.AIR.defaultBlockState();
        int meio = 4;
        for (int a = -meio; a <= meio; a++) {
            for (int b = -meio; b <= meio; b++) {
                BlockPos col = c.relative(lado, a).relative(frente, b);
                o.por(col, chao);
                boolean borda = Math.abs(a) == meio || Math.abs(b) == meio;
                boolean canto = Math.abs(a) == meio && Math.abs(b) == meio;
                for (int y = 1; y <= 4; y++) {
                    BlockPos pos = col.above(y);
                    if (!borda) {
                        o.por(pos, ar);
                        continue;
                    }
                    if (canto) {
                        o.por(pos, tronco);
                        continue;
                    }
                    boolean janela = y == 2 && (Math.abs(a) == 2 || Math.abs(b) == 2) && !(b == -meio && a == 0);
                    o.por(pos, janela ? vidro : m);
                }
            }
        }
        // telhado em degraus
        for (int camada = 0; camada <= meio + 1; camada++) {
            int raio = meio + 1 - camada;
            for (int a = -raio; a <= raio; a++) {
                for (int b = -raio; b <= raio; b++) {
                    if (Math.abs(a) != raio && Math.abs(b) != raio && camada < meio + 1) continue;
                    o.por(c.relative(lado, a).relative(frente, b).above(5 + camada), m);
                }
            }
        }
        // porta
        BlockPos pPorta = c.relative(frente, -meio).above(1);
        o.por(pPorta, Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, frente).setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        o.por(pPorta.above(), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, frente).setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        // móveis
        BlockPos pe = c.relative(lado, -2).relative(frente, 2).above(1);
        o.por(pe, Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, frente).setValue(BedBlock.PART, BedPart.FOOT));
        o.por(pe.relative(frente), Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, frente).setValue(BedBlock.PART, BedPart.HEAD));
        o.por(c.relative(lado, 3).relative(frente, 3).above(1), Blocks.CHEST.defaultBlockState());
        o.por(c.relative(lado, 3).relative(frente, 1).above(1), Blocks.CRAFTING_TABLE.defaultBlockState());
        o.por(c.relative(lado, 3).relative(frente, -1).above(1), Blocks.FURNACE.defaultBlockState());
        o.por(c.relative(lado, -3).relative(frente, -3).above(1), Blocks.LANTERN.defaultBlockState());
        o.por(c.relative(lado, 3).relative(frente, -3).above(1), Blocks.LANTERN.defaultBlockState());
        o.por(c.relative(porta, meio + 1).relative(lado, 1).above(1), Blocks.TORCH.defaultBlockState());
        o.por(c.relative(porta, meio + 1).relative(lado, -1).above(1), Blocks.TORCH.defaultBlockState());
    }

    /** Muro reto de espessura 2, com ameias. */
    private static void muro(Obra o, BlockPos inicioCentro, Direction ao, int comprimento, int altura, BlockState m) {
        Direction profundidade = ao.getCounterClockWise();
        int a = -(comprimento / 2);
        for (int i = a; i < a + comprimento; i++) {
            for (int e = 0; e < 2; e++) {
                BlockPos col = inicioCentro.relative(ao, i).relative(profundidade, e);
                for (int y = 0; y < altura; y++) o.por(col.above(y), m);
                if (e == 1 && (i & 1) == 0) o.por(col.above(altura), m);
            }
        }
    }

    /** Ponte reta para a frente, com corrimão e pilares até o chão. */
    private static void ponte(Obra o, BlockPos inicio, Direction frente, int comprimento, BlockState m) {
        Direction lado = frente.getClockWise();
        BlockState cerca = Blocks.OAK_FENCE.defaultBlockState();
        BlockState pilar = Blocks.STONE_BRICKS.defaultBlockState();
        for (int i = 1; i <= comprimento; i++) {
            BlockPos meio = inicio.relative(frente, i);
            for (int l = -1; l <= 1; l++) o.por(meio.relative(lado, l), m);
            o.por(meio.relative(lado, 2), m);
            o.por(meio.relative(lado, -2), m);
            o.por(meio.relative(lado, 2).above(), cerca);
            o.por(meio.relative(lado, -2).above(), cerca);
            if (i % 8 == 0) {
                for (int l : new int[]{-2, 2}) {
                    BlockPos p = meio.relative(lado, l).below();
                    for (int k = 0; k < 96 && p.getY() > o.nivel.getMinBuildHeight(); k++) {
                        BlockState s = o.nivel.getBlockState(p);
                        if (!s.isAir() && s.getFluidState().isEmpty()) break;
                        o.por(p, pilar);
                        p = p.below();
                    }
                }
            }
        }
    }

    /** Castelo: muralha quadrada com ameias, portão e quatro torres nos cantos. */
    private static void castelo(Obra o, BlockPos c, int s, Direction frente, BlockState m) {
        Direction lado = frente.getClockWise();
        int meio = s / 2;
        int altura = 8;
        for (int a = -meio; a <= meio; a++) {
            for (int b = -meio; b <= meio; b++) {
                if (Math.abs(a) != meio && Math.abs(b) != meio) continue;
                BlockPos col = c.relative(lado, a).relative(frente, b);
                boolean portao = b == -meio && Math.abs(a) <= 1;
                for (int y = 0; y < altura; y++) {
                    if (portao && y >= 1 && y <= 4) o.por(col.above(y), Blocks.AIR.defaultBlockState());
                    else o.por(col.above(y), m);
                }
                if (((a + b) & 1) == 0) o.por(col.above(altura), m);
            }
        }
        int[][] cantos = {{-meio, -meio}, {meio, -meio}, {-meio, meio}, {meio, meio}};
        for (int[] k : cantos) {
            BlockPos centro = c.relative(lado, k[0]).relative(frente, k[1]);
            Direction paraDentro = k[1] < 0 ? frente : frente.getOpposite();
            torre(o, centro, altura + 6, 3, paraDentro, m, false);
        }
    }
}
