package com.onipotencia;

import net.minecraft.util.Mth;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.server.level.TicketType;
import com.onipotencia.entity.Meteoro;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Meteoros: "crie um meteoro gigante", "meteoro 500" (área do fogo), "meteoro tamanho 20", "meteoro com raio de destruição
 * 80", "chuva de meteoros 10". O desejo abre a mira (você aponta, a roda do mouse muda o tamanho e a destruição, o clique
 * lança); "meteoro agora" cai direto onde você olha. Ao bater: cratera do raio de destruição, núcleo de rocha derretida,
 * onda de choque e um incêndio que se espalha em anel até a área pedida (200 blocos se não disser).
 */
public final class Meteoros {
    private Meteoros() {}

    public static final double AREA_PADRAO = 200;
    public static final double AREA_MAXIMA = 1000;

    public static void comando(ServerPlayer p, Desejos.Pedido d) {
        if (!d.ligar() || d.tem(" parar", " pare ", " stop", " sumir", " cancel")) {
            int n = 0;
            for (Meteoro m : p.serverLevel().getEntities(ModEntities.METEORO.get(), x -> true)) {
                m.discard();
                n++;
            }
            if (n == 0) Desejos.erro(p, "meteoro_nenhum");
            else Desejos.ok(p, "meteoros_sumiram", n);
            return;
        }
        // TNT caindo do céu continua existindo: "chuva de tnt", "bombardeio"
        if (d.tem(" tnt", " bombard", " bomba")) {
            Desejos.chuvaDeTnt(p, d.numero(20));
            return;
        }
        boolean chuva = d.tem(" chuva", " shower", " lluvia", " varios", " muitos", " many", " meteoros", " meteors",
                " meteoritos", " asteroides", " asteroids");
        Double tamanho = Numeros.depois(d.texto(), "tamanho", "size", "tamano", "diametro", "grossura");
        // o raio de destruição (a cratera): "meteoro com raio de destruição 80", "cratera 100", "destruction 60"
        Double destruicao = Numeros.depois(d.texto(), "destruicao", "destruction", "destruccion", "cratera", "crater", "crateras",
                "estrago", "impacto", "impact", "devastacao", "devastation");
        Double area = Numeros.depois(d.texto(), "area", "alcance", "raio", "radius", "fogo", "fire", "incendio", "explosao",
                "explosion", "radio", "fuego");
        // "raio de destruição 80": o 80 é da destruição, não do fogo
        if (destruicao != null && destruicao.equals(area) && d.tem(" raio de destru", " raio da cratera", " radius of destru",
                " radio de destru", " destruction radius")) area = null;
        Double quantidade = chuva ? Numeros.depois(d.texto(), "chuva", "shower", "lluvia", "quantidade", "amount") : null;
        // número solto: na chuva é a quantidade; no meteoro sozinho é a área do fogo
        for (Double v : d.valores()) {
            if (v.equals(tamanho) || v.equals(area) || v.equals(quantidade) || v.equals(destruicao)) continue;
            if (chuva && quantidade == null) quantidade = v;
            else if (area == null) area = v;
            else if (tamanho == null) tamanho = v; // "meteoro de 30 blocos com área de 400"
        }
        double r;
        if (tamanho != null) r = tamanho / 2.0;
        else if (d.tem(" colossal", " titanic", " massiv", " planet", " extincao", " extinction", " dinossauro")) r = 16;
        else if (d.tem(" gigante", " giant", " enorme", " huge", " grande", " big")) r = 10;
        else if (d.tem(" pequen", " small", " mini", " tiny")) r = 3;
        else r = chuva ? 3 : 7;
        r = Math.max(0.5, Math.min(r, RAIO_MAXIMO));
        double a = Math.max(8, Math.min(area != null ? area : (chuva ? 40 : AREA_PADRAO), AREA_MAXIMA));
        if (a == AREA_MAXIMA && area != null && area > AREA_MAXIMA) {
            Desejos.responder(p, Desejos.msg("meteoro_area_limite", (int) AREA_MAXIMA).withStyle(ChatFormatting.GRAY));
        }
        double destr = destruicao != null ? destruicao : destruicaoPadrao(r);
        if (destr > DESTRUICAO_MAXIMA) {
            Desejos.responder(p, Desejos.msg("meteoro_destruicao_limite", (int) DESTRUICAO_MAXIMA).withStyle(ChatFormatting.GRAY));
        }
        destr = Math.max(3, Math.min(destr, DESTRUICAO_MAXIMA));
        int n = chuva ? (int) Math.max(1, Math.min(quantidade != null ? quantidade : 12, 60)) : 1;

        // sem mira ("meteoro agora"): cai onde você está olhando, como antes; com mira: você escolhe o ponto e clica
        if (d.tem(" sem mira", " agora", " direto", " now", " instant", " sin mira", " ahora", " ja ", " logo")) {
            lancarMirado(p, alvo(p), r, destr, a, n);
            return;
        }
        Mira.abrir(p, chuva ? Mira.CHUVA : Mira.METEORO, r * 2.0, destr, a, n);
    }

    /** O raio da cratera para um meteoro de raio r (quando não se pede outro). */
    public static double destruicaoPadrao(double r) {
        return Math.min(48, Math.max(3, r * 2.8));
    }

    public static final double RAIO_MAXIMO = 100, DESTRUICAO_MAXIMA = 200;

    /** Lança no ponto escolhido (pela mira ou pelo olhar): um meteoro, ou uma chuva em volta do ponto. */
    public static void lancarMirado(ServerPlayer p, Vec3 alvo, double r, double destruicao, double area, int quantidade) {
        r = Math.max(0.5, Math.min(r, RAIO_MAXIMO));
        destruicao = Math.max(3, Math.min(destruicao, DESTRUICAO_MAXIMA));
        area = Math.max(8, Math.min(area, AREA_MAXIMA));
        ServerLevel nivel = p.serverLevel();
        if (quantidade > 1) {
            int n = Math.min(quantidade, 60);
            RandomSource sorte = p.getRandom();
            double espalha = Math.max(24, destruicao * 2.5);
            for (int i = 0; i < n; i++) {
                double ang = sorte.nextDouble() * Math.PI * 2, dist = Math.sqrt(sorte.nextDouble()) * espalha;
                Vec3 ponto = alvo.add(Math.cos(ang) * dist, 0, Math.sin(ang) * dist);
                double ri = r * (0.6 + sorte.nextDouble() * 0.8);
                lancar(p, nivel, ponto, ri, area, destruicao * ri / r, 140 + sorte.nextDouble() * 160);
            }
            Desejos.ok(p, "chuva_meteoros", n);
        } else {
            lancar(p, nivel, alvo, r, area, destruicao, Math.max(160, r * 5));
            Desejos.ok(p, "meteoro_lancado", Desejos.formatar(r * 2), Desejos.formatar(destruicao), Desejos.formatar(area));
        }
    }

    /** Onde vai cair: o bloco que você olha (até 120 blocos, para o meteoro não cair em terra que não está carregada). */
    private static Vec3 alvo(ServerPlayer p) {
        HitResult hit = p.pick(256.0, 0.0F, false);
        if (hit.getType() != HitResult.Type.MISS) return hit.getLocation();
        Vec3 olhar = p.getViewVector(1.0F);
        Vec3 frente = new Vec3(olhar.x, 0, olhar.z);
        frente = frente.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : frente.normalize();
        double x = p.getX() + frente.x * 80, z = p.getZ() + frente.z * 80;
        int y = p.serverLevel().getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
        return new Vec3(x, y, z);
    }

    private static void lancar(ServerPlayer p, ServerLevel nivel, Vec3 alvo, double raio, double area, double destruicao,
                               double alturaQueda) {
        Vec3 olhar = p.getViewVector(1.0F);
        Vec3 frente = new Vec3(olhar.x, 0, olhar.z);
        frente = frente.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : frente.normalize();
        // vem de longe, na frente de quem pediu, descendo em diagonal (dá para ver chegando)
        Vec3 inicio = alvo.add(frente.scale(alturaQueda * 0.4)).add(0, alturaQueda, 0);
        Vec3 vel = alvo.subtract(inicio).normalize().scale(1.6);
        Meteoro m = ModEntities.METEORO.get().create(nivel);
        if (m == null) return;
        manterCaminho(nivel, inicio, alvo);
        m.configurar(raio, area, destruicao, vel, p.getUUID());
        m.moveTo(inicio.x, inicio.y, inicio.z, 0, 0);
        nivel.addFreshEntity(m);
        nivel.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.0F, 0.4F);
    }

    /** Mantém os chunks do caminho do meteoro ativos por 40 segundos (some sozinho depois). */
    private static final TicketType<ChunkPos> CAMINHO = TicketType.create("onipotencia_meteoro",
            java.util.Comparator.comparingLong(ChunkPos::toLong), 20 * 40);

    /**
     * O meteoro nasce longe e alto, e o jogo só faz andar o que está perto dos jogadores: se ele nascesse num chunk parado,
     * ficava congelado no céu e caía depois, em outro lugar, quando alguém chegasse perto. Cada chunk por onde ele passa,
     * do começo até o alvo, fica ativo enquanto ele cai.
     */
    private static void manterCaminho(ServerLevel nivel, Vec3 de, Vec3 ate) {
        java.util.Set<Long> feitos = new java.util.HashSet<>();
        double dist = Math.hypot(ate.x - de.x, ate.z - de.z);
        int passos = Math.max(1, (int) Math.ceil(dist / 4.0));
        for (int i = 0; i <= passos; i++) {
            double t = (double) i / passos;
            ChunkPos c = new ChunkPos(SectionPos.blockToSectionCoord(Mth.lerp(t, de.x, ate.x)),
                    SectionPos.blockToSectionCoord(Mth.lerp(t, de.z, ate.z)));
            if (!feitos.add(c.toLong())) continue;
            nivel.getChunkSource().addRegionTicket(CAMINHO, c, 2, c);
        }
    }

    // =====================================================================
    // Impacto
    // =====================================================================

    public static void impacto(ServerLevel nivel, Meteoro meteoro, Vec3 ponto) {
        double r = meteoro.raio();
        double area = meteoro.area();
        UUID dono = meteoro.dono();
        Player causador = dono == null ? null : nivel.getPlayerByUUID(dono);
        double raioCratera = meteoro.destruicao() > 0 ? Math.min(DESTRUICAO_MAXIMA, meteoro.destruicao()) : destruicaoPadrao(r);

        // som e luz
        nivel.playSound(null, ponto.x, ponto.y, ponto.z, SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 24.0F, 0.45F);
        nivel.playSound(null, ponto.x, ponto.y, ponto.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.BLOCKS, 24.0F, 0.5F);
        nivel.sendParticles(ParticleTypes.EXPLOSION_EMITTER, ponto.x, ponto.y, ponto.z, (int) Math.min(40, 4 + r * 2),
                raioCratera / 2, raioCratera / 4, raioCratera / 2, 0);
        nivel.sendParticles(ParticleTypes.LAVA, ponto.x, ponto.y + 1, ponto.z, (int) Math.min(300, 40 + r * 15),
                raioCratera / 2, 1, raioCratera / 2, 0);
        nivel.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, ponto.x, ponto.y + 2, ponto.z, (int) Math.min(200, 30 + r * 10),
                raioCratera / 2, 2, raioCratera / 2, 0.08);
        nivel.sendParticles(ParticleTypes.FLAME, ponto.x, ponto.y + 1, ponto.z, (int) Math.min(400, 60 + r * 20),
                raioCratera, 2, raioCratera, 0.4);

        // onda de choque: empurra, fere e põe fogo
        AABB caixa = new AABB(ponto, ponto).inflate(area);
        for (Entity e : nivel.getEntities(meteoro, caixa, x -> !x.isSpectator())) {
            if (e instanceof Player pl && pl.hasData(ModAttachments.ESTADO.get()) && ModAttachments.get(pl).onipotente()) continue;
            double dist = e.position().distanceTo(ponto);
            if (dist > area) continue;
            double k = 1.0 - dist / area;
            if (e instanceof LivingEntity vivo) {
                vivo.hurt(nivel.damageSources().explosion(meteoro, causador), (float) (k * k * r * 40.0));
                if (dist < area * 0.8) vivo.igniteForSeconds((float) (8 + 20 * k));
            }
            Vec3 fora = e.position().subtract(ponto);
            fora = fora.lengthSqr() < 1.0E-4 ? new Vec3(0, 1, 0) : fora.normalize();
            e.setDeltaMovement(e.getDeltaMovement().add(fora.x * k * 3.0, 0.25 + k * 0.8, fora.z * k * 3.0));
            e.hurtMarked = true;
        }

        CRATERAS.add(new Cratera(nivel.dimension(), BlockPos.containing(ponto), raioCratera, r));
        INCENDIOS.add(new Incendio(nivel.dimension(), ponto.x, ponto.z, raioCratera, area));
    }

    // ---- Cratera (cavada aos poucos para não travar) ----

    private static final class Cratera {
        final ResourceKey<Level> dim;
        final BlockPos c;
        final double raio, vertical, nucleo;
        final int r, v;
        long cursor = 0;
        int fase = 0;

        Cratera(ResourceKey<Level> dim, BlockPos c, double raio, double raioMeteoro) {
            this.dim = dim;
            this.c = c;
            this.raio = raio;
            this.vertical = raio * 0.6;
            this.nucleo = Math.max(1.5, raioMeteoro * 0.5);
            this.r = (int) Math.ceil(raio * 1.3);
            this.v = (int) Math.ceil(vertical * 1.3);
        }
    }

    private static final List<Cratera> CRATERAS = new ArrayList<>();

    private static void tickCrateras(MinecraftServer server) {
        for (Cratera cr : new ArrayList<>(CRATERAS)) {
            ServerLevel nivel = server.getLevel(cr.dim);
            if (nivel == null) {
                CRATERAS.remove(cr);
                continue;
            }
            if (cavar(nivel, cr)) CRATERAS.remove(cr);
        }
    }

    /** Fase 0: cava a tigela. Fase 1: reveste com rocha queimada e magma. Fase 2: o núcleo do meteoro. */
    private static boolean cavar(ServerLevel nivel, Cratera cr) {
        RandomSource sorte = nivel.getRandom();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int ladoX = 2 * cr.r + 1;
        int alturaY = cr.v + cr.r + 1; // de -v (fundo) até +r (o que está em cima: árvores, casas)
        long total = (long) ladoX * ladoX * alturaY;
        int orcamento = 60000;
        while (cr.fase < 2 && orcamento-- > 0) {
            if (cr.cursor >= total) {
                cr.fase++;
                cr.cursor = 0;
                continue;
            }
            long i = cr.cursor++;
            int dx = (int) (i % ladoX) - cr.r;
            int dz = (int) ((i / ladoX) % ladoX) - cr.r;
            int dy = (int) (i / ((long) ladoX * ladoX)) - cr.v;
            double horiz = (dx * dx + dz * dz) / (cr.raio * cr.raio);
            double vert = dy < 0 ? (dy * dy) / (cr.vertical * cr.vertical) : (dy * dy) / (cr.raio * cr.raio * 0.5);
            double f = horiz + vert;
            int y = cr.c.getY() + dy;
            if (y < nivel.getMinBuildHeight() || y >= nivel.getMaxBuildHeight()) continue;
            m.set(cr.c.getX() + dx, y, cr.c.getZ() + dz);
            if (!nivel.hasChunkAt(m)) continue;
            if (cr.fase == 0) {
                double borda = 1.0 + (sorte.nextDouble() - 0.5) * 0.12;
                if (f > borda) continue;
                BlockState s = nivel.getBlockState(m);
                if (s.isAir() || s.getDestroySpeed(nivel, m) < 0) continue;
                nivel.setBlock(m, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            } else {
                // revestimento: logo fora da tigela, só embaixo
                if (dy > 1 || f <= 1.0 || f > 1.35) continue;
                BlockState s = nivel.getBlockState(m);
                if (s.isAir() || s.getDestroySpeed(nivel, m) < 0 || !s.getFluidState().isEmpty()) continue;
                nivel.setBlock(m, rochaQueimada(sorte), Block.UPDATE_CLIENTS);
                BlockPos cima = m.above();
                if (sorte.nextInt(5) == 0 && nivel.getBlockState(cima).isAir()) {
                    BlockState fogo = BaseFireBlock.getState(nivel, cima);
                    if (fogo.canSurvive(nivel, cima)) nivel.setBlock(cima, fogo, Block.UPDATE_ALL);
                }
            }
        }
        if (cr.fase == 2) {
            // o meteoro em si, meio enterrado no fundo
            BlockPos centro = cr.c.below((int) Math.max(0, cr.vertical - cr.nucleo * 0.6));
            int n = (int) Math.ceil(cr.nucleo);
            for (int dx = -n; dx <= n; dx++) {
                for (int dy = -n; dy <= n; dy++) {
                    for (int dz = -n; dz <= n; dz++) {
                        double ruido = 1.0 + (sorte.nextDouble() - 0.5) * 0.35;
                        if (dx * dx + dy * dy + dz * dz > cr.nucleo * cr.nucleo * ruido) continue;
                        m.set(centro.getX() + dx, centro.getY() + dy, centro.getZ() + dz);
                        if (m.getY() < nivel.getMinBuildHeight() || m.getY() >= nivel.getMaxBuildHeight() || !nivel.hasChunkAt(m)) continue;
                        if (nivel.getBlockState(m).getDestroySpeed(nivel, m) < 0) continue;
                        nivel.setBlock(m, nucleo(sorte), Block.UPDATE_CLIENTS);
                    }
                }
            }
            return true;
        }
        return false;
    }

    private static BlockState rochaQueimada(RandomSource s) {
        int n = s.nextInt(100);
        if (n < 22) return Blocks.MAGMA_BLOCK.defaultBlockState();
        if (n < 45) return Blocks.BLACKSTONE.defaultBlockState();
        if (n < 63) return Blocks.BASALT.defaultBlockState();
        if (n < 80) return Blocks.NETHERRACK.defaultBlockState();
        if (n < 90) return Blocks.OBSIDIAN.defaultBlockState();
        if (n < 96) return Blocks.COARSE_DIRT.defaultBlockState();
        return Blocks.CRYING_OBSIDIAN.defaultBlockState();
    }

    private static BlockState nucleo(RandomSource s) {
        int n = s.nextInt(100);
        if (n < 35) return Blocks.BLACKSTONE.defaultBlockState();
        if (n < 58) return Blocks.MAGMA_BLOCK.defaultBlockState();
        if (n < 72) return Blocks.OBSIDIAN.defaultBlockState();
        if (n < 84) return Blocks.RAW_IRON_BLOCK.defaultBlockState();
        if (n < 92) return Blocks.GILDED_BLACKSTONE.defaultBlockState();
        if (n < 97) return Blocks.CRYING_OBSIDIAN.defaultBlockState();
        return Blocks.ANCIENT_DEBRIS.defaultBlockState();
    }

    // ---- Incêndio em anel até a área pedida ----

    private static final class Incendio {
        final ResourceKey<Level> dim;
        final double cx, cz, area;
        double r;

        Incendio(ResourceKey<Level> dim, double cx, double cz, double inicio, double area) {
            this.dim = dim;
            this.cx = cx;
            this.cz = cz;
            this.r = Math.max(1, inicio * 0.8);
            this.area = area;
        }
    }

    private static final List<Incendio> INCENDIOS = new ArrayList<>();

    /** Fogo se espalhando em anel a partir de um ponto (usado também pela supernova). */
    public static void incendiar(ServerLevel nivel, double x, double z, double inicio, double area) {
        INCENDIOS.add(new Incendio(nivel.dimension(), x, z, inicio, Math.min(area, AREA_MAXIMA)));
    }

    private static void tickIncendios(MinecraftServer server) {
        for (Incendio in : new ArrayList<>(INCENDIOS)) {
            ServerLevel nivel = server.getLevel(in.dim);
            if (nivel == null || in.r >= in.area) {
                INCENDIOS.remove(in);
                continue;
            }
            double prox = Math.min(in.area, in.r + 6);
            queimarAnel(nivel, in, in.r, prox);
            in.r = prox;
        }
    }

    private static void queimarAnel(ServerLevel nivel, Incendio in, double de, double ate) {
        RandomSource sorte = nivel.getRandom();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int max = (int) Math.ceil(ate);
        double de2 = de * de, ate2 = ate * ate;
        int fumaca = 0;
        for (int dx = -max; dx <= max; dx++) {
            double resto2 = ate2 - dx * dx;
            if (resto2 < 0) continue;
            int zMax = (int) Math.floor(Math.sqrt(resto2));
            for (int dz = -zMax; dz <= zMax; dz++) {
                double d2 = dx * dx + dz * dz;
                if (d2 < de2) continue; // só o anel novo
                double dist = Math.sqrt(d2);
                double chance = 0.12 + 0.6 * (1.0 - dist / in.area);
                if (sorte.nextDouble() > chance) continue;
                int x = (int) Math.floor(in.cx + dx), z = (int) Math.floor(in.cz + dz);
                m.set(x, nivel.getMinBuildHeight(), z);
                if (!nivel.hasChunkAt(m)) continue;
                int y = nivel.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                if (y >= nivel.getMaxBuildHeight()) continue;
                m.set(x, y, z);
                BlockPos chao = m.below();
                BlockState embaixo = nivel.getBlockState(chao);
                // perto do impacto o chão fica queimado
                if (dist < in.area * 0.3 && sorte.nextInt(3) == 0 && (embaixo.is(BlockTags.DIRT) || embaixo.is(BlockTags.SAND))) {
                    nivel.setBlock(chao, dist < in.area * 0.12 ? Blocks.NETHERRACK.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState(),
                            Block.UPDATE_CLIENTS);
                }
                if (!nivel.getBlockState(m).isAir()) continue;
                BlockState fogo = BaseFireBlock.getState(nivel, m);
                if (fogo.canSurvive(nivel, m)) {
                    nivel.setBlock(m, fogo, Block.UPDATE_ALL);
                    if (fumaca++ < 24 && sorte.nextInt(6) == 0) {
                        nivel.sendParticles(ParticleTypes.LARGE_SMOKE, x + 0.5, y + 1, z + 0.5, 3, 0.5, 0.5, 0.5, 0.02);
                    }
                }
            }
        }
    }

    // =====================================================================
    // Eventos
    // =====================================================================

    @SubscribeEvent
    public static void aoTick(ServerTickEvent.Post event) {
        if (!CRATERAS.isEmpty()) tickCrateras(event.getServer());
        if (!INCENDIOS.isEmpty()) tickIncendios(event.getServer());
    }

    @SubscribeEvent
    public static void aoDesligar(ServerStoppingEvent event) {
        CRATERAS.clear();
        INCENDIOS.clear();
    }
}
