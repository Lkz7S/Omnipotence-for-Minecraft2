package com.onipotencia.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.Tags;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Raio X: o terreno some (mixin em LevelRenderer#renderSectionLayer) e só os minérios e a bedrock aparecem, com a
 * textura de verdade e acesos (sem sombra), através de tudo. As criaturas continuam aparecendo.
 *
 * Os pedaços do mundo em volta são lidos aos poucos (alguns por tique, pulando de cara as seções sem minério nenhum) e
 * relidos sem parar, então o que você minera ou coloca aparece/some em segundos.
 */
public final class XRay {
    private XRay() {}

    /** Ligado pelo desejo (o servidor manda). */
    public static volatile boolean ativo = false;
    /** O mixin escondeu o terreno neste quadro (se não escondeu, os minérios são desenhados por cima de tudo). */
    public static boolean escondeu = false;

    /** Até onde (em pedaços de 16 blocos) os minérios aparecem, e a bedrock (em blocos). */
    private static final int RAIO = 4, RAIO_BEDROCK = 40;
    /** No máximo isto de blocos desenhados por quadro (os mais perto). */
    private static final int MAXIMO = 9000;

    private record Alvo(BlockPos pos, BlockState estado) {}

    private static final Map<Long, List<Alvo>> LIDOS = new HashMap<>();
    private static Level mundo;
    private static int proximo = 0;

    public static void ligar(String dados) {
        ativo = "1".equals(dados);
        LIDOS.clear();
        proximo = 0;
    }

    public static void esquecer() {
        ativo = false;
        LIDOS.clear();
        mundo = null;
    }

    /** É o que o raio X mostra? Minérios (de qualquer mod, pela etiqueta comum ou pelo nome) e bedrock. */
    public static boolean alvo(BlockState s) {
        if (s.isAir()) return false;
        if (s.is(Blocks.BEDROCK) || s.is(Blocks.ANCIENT_DEBRIS)) return true;
        if (s.is(Tags.Blocks.ORES)) return true;
        String nome = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        return nome.endsWith("_ore") || nome.startsWith("ore_");
    }

    // =====================================================================
    // Ler o mundo em volta, aos poucos
    // =====================================================================

    @SubscribeEvent
    public static void aoTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!ativo || mc.level == null || mc.player == null) {
            if (!LIDOS.isEmpty()) LIDOS.clear();
            return;
        }
        if (mc.level != mundo) {
            mundo = mc.level;
            LIDOS.clear();
            proximo = 0;
        }
        ChunkPos meu = mc.player.chunkPosition();
        // esquece o que ficou longe
        LIDOS.keySet().removeIf(k -> Math.max(Math.abs(ChunkPos.getX(k) - meu.x), Math.abs(ChunkPos.getZ(k) - meu.z)) > RAIO + 1);
        // os pedaços em volta, do mais perto ao mais longe; lê 3 por tique, dando a volta sem parar
        List<long[]> ordem = new ArrayList<>();
        for (int dx = -RAIO; dx <= RAIO; dx++) {
            for (int dz = -RAIO; dz <= RAIO; dz++) ordem.add(new long[]{(long) dx * dx + (long) dz * dz, meu.x + dx, meu.z + dz});
        }
        ordem.sort((a, b) -> Long.compare(a[0], b[0]));
        int n = ordem.size();
        // os que ainda não foram lidos primeiro
        int lidosAgora = 0;
        for (long[] o : ordem) {
            if (lidosAgora >= 3) break;
            long k = ChunkPos.asLong((int) o[1], (int) o[2]);
            if (LIDOS.containsKey(k)) continue;
            if (ler(mc.level, (int) o[1], (int) o[2])) lidosAgora++;
        }
        while (lidosAgora < 3) {
            long[] o = ordem.get(proximo % n);
            proximo = (proximo + 1) % n;
            ler(mc.level, (int) o[1], (int) o[2]);
            lidosAgora++;
        }
    }

    /** Lê um pedaço do mundo: onde estão os minérios e a bedrock à mostra. false = o pedaço não está carregado. */
    private static boolean ler(Level nivel, int cx, int cz) {
        if (!nivel.hasChunk(cx, cz)) return false;
        LevelChunk ch = nivel.getChunk(cx, cz);
        List<Alvo> lista = new ArrayList<>();
        LevelChunkSection[] secoes = ch.getSections();
        int baseY = ch.getMinBuildHeight();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int i = 0; i < secoes.length; i++) {
            LevelChunkSection sec = secoes[i];
            if (sec == null || sec.hasOnlyAir()) continue;
            if (!sec.getStates().maybeHas(XRay::alvo)) continue;
            int y0 = baseY + i * 16;
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        BlockState s = sec.getBlockState(x, y, z);
                        if (!alvo(s)) continue;
                        BlockPos pos = new BlockPos(cx * 16 + x, y0 + y, cz * 16 + z);
                        // da bedrock, só a que está à mostra (a de dentro da camada nunca aparece mesmo)
                        if (s.is(Blocks.BEDROCK) && !aMostra(nivel, pos, m)) continue;
                        lista.add(new Alvo(pos, s));
                    }
                }
            }
        }
        LIDOS.put(ChunkPos.asLong(cx, cz), lista);
        return true;
    }

    private static boolean aMostra(Level nivel, BlockPos p, BlockPos.MutableBlockPos m) {
        int[][] lados = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (int[] l : lados) {
            m.set(p.getX() + l[0], p.getY() + l[1], p.getZ() + l[2]);
            if (nivel.isOutsideBuildHeight(m)) continue;
            if (!nivel.getBlockState(m).is(Blocks.BEDROCK)) return true;
        }
        return false;
    }

    // =====================================================================
    // Desenhar
    // =====================================================================

    @SubscribeEvent
    public static void aoDesenhar(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        boolean escondido = escondeu;
        escondeu = false;
        Minecraft mc = Minecraft.getInstance();
        if (!ativo || mc.level == null || mc.level != mundo || LIDOS.isEmpty() || event.getPoseStack() == null) return;
        Vec3 cam = event.getCamera().getPosition();
        List<Alvo> todos = new ArrayList<>();
        for (List<Alvo> l : LIDOS.values()) {
            for (Alvo a : l) {
                if (a.estado().is(Blocks.BEDROCK)) {
                    double dx = a.pos().getX() + 0.5 - cam.x, dz = a.pos().getZ() + 0.5 - cam.z;
                    if (dx * dx + dz * dz > RAIO_BEDROCK * RAIO_BEDROCK) continue;
                }
                todos.add(a);
            }
        }
        if (todos.size() > MAXIMO) {
            todos.sort((a, b) -> Double.compare(a.pos().distToCenterSqr(cam), b.pos().distToCenterSqr(cam)));
            todos = todos.subList(0, MAXIMO);
        }
        // se o terreno não foi escondido (outro mod de desenho, por exemplo), os minérios aparecem por cima de tudo
        if (!escondido) RenderSystem.clear(256, Minecraft.ON_OSX);
        PoseStack ps = event.getPoseStack();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        for (Alvo a : todos) {
            ps.pushPose();
            ps.translate(a.pos().getX() - cam.x, a.pos().getY() - cam.y, a.pos().getZ() - cam.z);
            mc.getBlockRenderer().renderSingleBlock(a.estado(), ps, buf, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            ps.popPose();
        }
        buf.endBatch();
    }
}
