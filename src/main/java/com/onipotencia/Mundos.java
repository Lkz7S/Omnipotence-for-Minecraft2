package com.onipotencia;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Cada dimensão espacial é um MUNDO de verdade (como o Nether e o End), não um efeito por cima da 3ª:
 *
 *  0ª  um ponto: não há espaço nenhum
 *  1ª  uma linha: só existe x (para frente e para trás)
 *  2ª  um plano: x e z, sem cima nem baixo (visto de cima)
 *  3ª  o mundo normal (e qualquer outro mundo do jogo ou de outros mods)
 *  4ª  ilhas soltas num vazio turquesa (e o eixo W dentro dela)
 *  5ª  montanhas altíssimas (e o eixo V)
 *  6ª  o mundo como nasceu, antes de qualquer mudança (e o círculo do tempo)
 *  7ª  dentro da esfera: cavernas profundas (e o mergulho)
 *  8ª  o mundo rosa das representações
 *  9ª  todas as possibilidades lado a lado (biomas misturados)
 * 10ª  o mesmo mundo da 3ª, mas sob outros axiomas
 * 11ª  fora do mundo: um vazio branco com a maquete do mundo de onde você veio
 *
 * Quem está numa dimensão não vê, não toca, não ataca e não é atacado por quem está noutra: são mundos diferentes.
 */
public final class Mundos {
    private Mundos() {}

    public static final int[] NUMEROS = {0, 1, 2, 4, 5, 6, 7, 8, 9, 10, 11};
    @SuppressWarnings("unchecked")
    private static final ResourceKey<Level>[] CHAVES = new ResourceKey[12];

    static {
        for (int n : NUMEROS) {
            CHAVES[n] = ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "dimensao_" + n));
        }
    }

    /** Altura dos pés no plano da 1ª e da 2ª dimensão (as bordas invisíveis ficam logo abaixo e dois blocos acima). */
    public static final int PLANO = 8;
    private static final String ORIGEM = "onipotencia_origem";

    /** O gerador da 1ª e da 2ª dimensão (o resto usa os geradores do próprio jogo, pelos arquivos de dados). */
    public static final DeferredRegister<MapCodec<? extends ChunkGenerator>> GERADORES =
            DeferredRegister.create(Registries.CHUNK_GENERATOR, Onipotencia.MODID);

    static {
        GERADORES.register("dimensional", () -> GeradorDimensional.CODEC);
    }

    public static ResourceKey<Level> chave(int n) {
        return n >= 0 && n < CHAVES.length ? CHAVES[n] : null;
    }

    /** Que dimensão é este mundo (3 = qualquer mundo comum). */
    public static int numero(ResourceKey<Level> k) {
        if (k == null) return 3;
        for (int n : NUMEROS) if (CHAVES[n] == k) return n;
        return 3;
    }

    public static int numero(Level l) {
        return l == null ? 3 : numero(l.dimension());
    }

    public static boolean ehPonto(Level l) {
        return l != null && l.dimension() == CHAVES[0];
    }

    public static boolean ehLinha(Level l) {
        return l != null && l.dimension() == CHAVES[1];
    }

    public static boolean ehPlano(Level l) {
        return l != null && l.dimension() == CHAVES[2];
    }

    /** 0ª, 1ª ou 2ª. */
    public static boolean ehBaixo(Level l) {
        if (l == null) return false;
        ResourceKey<Level> k = l.dimension();
        return k == CHAVES[0] || k == CHAVES[1] || k == CHAVES[2];
    }

    public static boolean ehDez(Level l) {
        return l != null && l.dimension() == CHAVES[10];
    }

    public static boolean ehOnze(Level l) {
        return l != null && l.dimension() == CHAVES[11];
    }

    /** A dimensão de uma entidade: a do mundo em que está. */
    public static int dimensao(Entity e) {
        if (e == null) return 3;
        int n = numero(e.level());
        if (n != 3) return n;
        Coordenadas c = Hiperespaco.de(e);
        return c == null ? 3 : c.dimensaoOcupada();
    }

    // =====================================================================
    // Ir e voltar
    // =====================================================================

    /** Leva a entidade para o mundo da dimensão n (3 = de volta para o mundo de onde veio). */
    public static boolean ir(Entity e, int n) {
        if (!(e.level() instanceof ServerLevel atual) || e.isRemoved()) return false;
        if (n == 3) return voltar(e);
        ResourceKey<Level> k = chave(n);
        ServerLevel destino = k == null ? null : atual.getServer().getLevel(k);
        if (destino == null) return false;
        int de = numero(atual);
        if (de == n) return false;
        if (de == 3) guardarOrigem(e, atual);
        // quem chega de fora não é "nativo" dali (é isso que decide o cisalhamento de corpos 3D)
        if (!(e instanceof Player) && !e.hasData(ModAttachments.POSTO.get())) e.setData(ModAttachments.POSTO, 3);

        if (n == 11) {
            Origem o = origem(e);
            ServerLevel mundoDeOrigem = o != null ? o.nivel() : atual;
            Vec3 pos = o != null ? o.pos() : e.position();
            Maquete.construir(destino, mundoDeOrigem, pos.x, pos.z);
        }
        Vec3 alvo = chegada(destino, n, e);
        float yaw = e.getYRot(), pitch = e.getXRot();
        switch (n) {
            case 0 -> {
                yaw = 0;
                pitch = 0;
            }
            case 1 -> {
                yaw = -90;
                pitch = 0;
            }
            case 2 -> pitch = 0;
            case 11 -> {
                yaw = 0;
                pitch = 20;
            }
            default -> {
            }
        }
        Hiperespaco.definir(e, ajustar(e, Hiperespaco.de(e), n));
        efeito(atual, e);
        teleportar(e, destino, alvo.x, alvo.y, alvo.z, yaw, pitch);
        efeito(destino, e);
        return true;
    }

    /** De volta para o mundo comum de onde a entidade saiu (ou o mundo principal, se não houver). */
    public static boolean voltar(Entity e) {
        if (!(e.level() instanceof ServerLevel atual)) return false;
        MinecraftServer server = atual.getServer();
        int n = numero(atual);
        Origem o = origem(e);
        if (n == 3) {
            Hiperespaco.definir(e, ajustar(e, Hiperespaco.de(e), 3));
            return true;
        }
        ServerLevel destino;
        Vec3 alvo;
        if (o != null) {
            destino = o.nivel();
            boolean perto = Math.abs(e.getX() - o.pos().x) < 32 && Math.abs(e.getZ() - o.pos().z) < 32;
            // de um ponto ou de fora do mundo não há "lugar correspondente": volta exatamente para onde estava
            if (perto || n == 0 || n == 11) alvo = o.pos();
            else alvo = superficie(destino, Mth.floor(e.getX()), Mth.floor(e.getZ()), o.pos().y);
        } else {
            destino = server.overworld();
            BlockPos s = destino.getSharedSpawnPos();
            alvo = superficie(destino, s.getX(), s.getZ(), 64);
        }
        e.getPersistentData().remove(ORIGEM);
        Hiperespaco.definir(e, ajustar(e, Hiperespaco.de(e), 3));
        efeito(atual, e);
        teleportar(e, destino, alvo.x, alvo.y, alvo.z, o != null ? o.yaw() : e.getYRot(), o != null ? o.pitch() : 0);
        efeito(destino, e);
        return true;
    }

    public record Origem(ServerLevel nivel, Vec3 pos, float yaw, float pitch) {}

    private static void guardarOrigem(Entity e, ServerLevel nivel) {
        CompoundTag t = new CompoundTag();
        t.putString("dim", nivel.dimension().location().toString());
        t.putDouble("x", e.getX());
        t.putDouble("y", e.getY());
        t.putDouble("z", e.getZ());
        t.putFloat("yaw", e.getYRot());
        t.putFloat("pitch", e.getXRot());
        e.getPersistentData().put(ORIGEM, t);
    }

    /** O mundo comum de onde a entidade saiu (null = não saiu de nenhum). */
    public static Origem origem(Entity e) {
        if (!(e.level() instanceof ServerLevel atual)) return null;
        CompoundTag t = e.getPersistentData().getCompound(ORIGEM);
        if (!t.contains("dim")) return null;
        ResourceLocation rl = ResourceLocation.tryParse(t.getString("dim"));
        ServerLevel nivel = rl == null ? null : atual.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, rl));
        if (nivel == null || numero(nivel) != 3) return null;
        return new Origem(nivel, new Vec3(t.getDouble("x"), t.getDouble("y"), t.getDouble("z")), t.getFloat("yaw"), t.getFloat("pitch"));
    }

    private static void teleportar(Entity e, ServerLevel destino, double x, double y, double z, float yaw, float pitch) {
        if (e.isPassenger()) e.stopRiding();
        if (e instanceof ServerPlayer p) {
            p.teleportTo(destino, x, y, z, yaw, pitch);
            p.resetFallDistance();
        } else {
            e.teleportTo(destino, x, y, z, Set.of(), yaw, pitch);
        }
    }

    private static void efeito(ServerLevel nivel, Entity e) {
        nivel.sendParticles(ParticleTypes.REVERSE_PORTAL, e.getX(), e.getY() + e.getBbHeight() / 2, e.getZ(), 40,
                e.getBbWidth() / 2, e.getBbHeight() / 2, e.getBbWidth() / 2, 0.1);
        nivel.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.8F, 0.6F);
    }

    /**
     * As coordenadas que valem dentro do mundo n: cada mundo só tem os eixos dele
     * (W na 4ª, V na 5ª, o círculo na 6ª, a profundidade na 7ª; a 8ª e a 9ª ligam a visão daquela dimensão).
     * Isso é o que garante que, indo da 6ª para a 5ª, você sai de verdade da 6ª.
     */
    public static Coordenadas ajustar(Entity e, Coordenadas c, int n) {
        boolean jogador = e instanceof Player;
        Coordenadas r = c == null ? new Coordenadas() : c.copia();
        if (n != 4 && n != 5) r.w = 0;
        if (n != 5) r.v = 0;
        if (n != 6) r.fase = 0;
        if (n != 7) r.prof = 0;
        r.visao8 = jogador && n == 8;
        r.superposto = n == 9 && (jogador || (c != null && c.superposto));
        // a 10ª e a 11ª valem pelo próprio mundo (todo mundo que está lá), não por uma marca em quem entra
        r.dez = false;
        r.onze = false;
        return r;
    }

    // =====================================================================
    // Onde chegar
    // =====================================================================

    private static Vec3 chegada(ServerLevel nivel, int n, Entity e) {
        int x = Mth.floor(e.getX()), z = Mth.floor(e.getZ());
        return switch (n) {
            case 0 -> {
                // um apoio invisível sob o ponto (senão servidores reclamam de "voo")
                BlockPos apoio = new BlockPos(0, PLANO - 1, 0);
                if (!nivel.getBlockState(apoio).is(Blocks.BARRIER)) nivel.setBlock(apoio, Blocks.BARRIER.defaultBlockState(), Block.UPDATE_ALL);
                yield new Vec3(0.5, PLANO, 0.5);
            }
            case 1 -> Planos.vagaNaLinha(nivel, x);
            case 2 -> Planos.vagaNoPlano(nivel, x, z);
            case 11 -> Maquete.chegada();
            default -> superficie(nivel, x, z, e.getY());
        };
    }

    /** Um lugar seguro para ficar em pé perto de (x, z). */
    public static Vec3 superficie(ServerLevel nivel, int x, int z, double yPreferido) {
        boolean teto = nivel.dimensionType().hasCeiling();
        for (int r = 0; r <= 48; r += 4) {
            for (int i = 0; i < Math.max(1, r * 2); i++) {
                double a = i * Math.PI * 2 / Math.max(1, r * 2);
                int px = x + (int) Math.round(Math.cos(a) * r), pz = z + (int) Math.round(Math.sin(a) * r);
                Vec3 v = teto ? vao(nivel, px, pz, (int) yPreferido) : topo(nivel, px, pz);
                if (v != null) return v;
                if (r == 0) break;
            }
        }
        // nada por perto (o vazio entre as ilhas): uma plataforma
        int y = Math.max(nivel.getMinBuildHeight() + 2, Math.min(nivel.getMaxBuildHeight() - 4, teto ? (int) yPreferido : 100));
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                nivel.setBlock(m.set(x + dx, y - 1, z + dz), Blocks.CALCITE.defaultBlockState(), Block.UPDATE_ALL);
                for (int dy = 0; dy < 3; dy++) nivel.setBlock(m.set(x + dx, y + dy, z + dz), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        return new Vec3(x + 0.5, y, z + 0.5);
    }

    private static Vec3 topo(ServerLevel nivel, int x, int z) {
        int y = nivel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (y <= nivel.getMinBuildHeight() + 1) return null;
        BlockState chao = nivel.getBlockState(new BlockPos(x, y - 1, z));
        if (chao.is(Blocks.LAVA) || chao.is(Blocks.MAGMA_BLOCK) || chao.is(Blocks.POWDER_SNOW)) return null;
        return new Vec3(x + 0.5, y, z + 0.5);
    }

    /** Num mundo com teto (cavernas): um vão de 2 blocos com chão firme, perto da altura preferida. */
    private static Vec3 vao(ServerLevel nivel, int x, int z, int yPreferido) {
        int min = nivel.getMinBuildHeight() + 1, max = Math.min(nivel.getMaxBuildHeight() - 2, nivel.getMinBuildHeight() + nivel.dimensionType().logicalHeight() - 2);
        int y0 = Math.max(min, Math.min(max, yPreferido));
        for (int d = 0; d < max - min; d++) {
            for (int s = -1; s <= 1; s += 2) {
                int y = y0 + d * s;
                if (y < min || y > max) continue;
                BlockPos p = new BlockPos(x, y, z);
                BlockState pe = nivel.getBlockState(p), cabeca = nivel.getBlockState(p.above()), chao = nivel.getBlockState(p.below());
                if (pe.isAir() && cabeca.isAir() && chao.isFaceSturdy(nivel, p.below(), net.minecraft.core.Direction.UP)
                        && nivel.getFluidState(p.below()).isEmpty()) return new Vec3(x + 0.5, y, z + 0.5);
            }
        }
        return null;
    }

    // =====================================================================
    // Corpos 3D nas dimensões de cima (de propósito)
    // =====================================================================

    /** Quem nasce num mundo de cima é feito para ele (não sofre cisalhamento). */
    public static void nativo(Entity e) {
        int n = numero(e.level());
        if (n >= 4 && e instanceof LivingEntity && !(e instanceof Player) && !e.hasData(ModAttachments.POSTO.get())) {
            e.setData(ModAttachments.POSTO, n);
        }
    }

    @SubscribeEvent
    public static void aoTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        int tick = server.getTickCount();
        if (tick % 20 == 0) {
            for (int n = 4; n <= 11; n++) {
                ServerLevel nivel = server.getLevel(CHAVES[n]);
                if (nivel == null) continue;
                List<LivingEntity> fracos = new ArrayList<>();
                for (Entity e : nivel.getAllEntities()) {
                    if (e instanceof LivingEntity v && v.isAlive() && Hiperespaco.postoEfetivo(v) < n) fracos.add(v);
                }
                for (LivingEntity v : fracos) Hiperespaco.cisalhar(v, n);
            }
        }
        Planos.aoTickServidor(server, tick);
    }
}
