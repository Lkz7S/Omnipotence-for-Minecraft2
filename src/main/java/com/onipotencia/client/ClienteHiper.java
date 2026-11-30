package com.onipotencia.client;

import com.onipotencia.Axiomas;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.onipotencia.Camadas;
import com.onipotencia.Coordenadas;
import com.onipotencia.Hiperespaco;
import com.onipotencia.Multidimensional;
import com.onipotencia.Possibilidades;
import com.onipotencia.Reorganizacao;
import com.onipotencia.Representacoes;
import com.onipotencia.network.AcaoCamadaPayload;
import com.onipotencia.network.CamadaPayload;
import com.onipotencia.network.AxiomasPayload;
import com.onipotencia.network.CoordenadasPayload;
import com.onipotencia.network.RepresentacoesPayload;
import com.onipotencia.network.VisaoPayload;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.AddSectionGeometryEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * O cliente das dimensões de cima: guarda as camadas que o servidor mandou, monta o que VOCÊ vê (a sua fatia,
 * o passado da 6ª, a profundidade da 7ª, as aparências da 8ª), desenha as fatias vizinhas transparentes e a
 * superposição da 9ª dentro dos próprios pedaços do mundo (ficam guardados: não custam nada por quadro), e mostra
 * as coordenadas na tela.
 */
public final class ClienteHiper {
    private ClienteHiper() {}

    // ---------------- Dados (só na thread do jogo) ----------------
    private static final Long2ObjectOpenHashMap<Long2ObjectOpenHashMap<BlockState>> CAMADAS = new Long2ObjectOpenHashMap<>();
    private static final LongOpenHashSet INATIVAS = new LongOpenHashSet();
    private static Long2ObjectOpenHashMap<BlockState> PASSADO = new Long2ObjectOpenHashMap<>();
    private static final Map<Integer, Coordenadas> PENDENTES = new HashMap<>();

    // ---------------- Prontos para as threads que montam os pedaços (imutáveis, trocados inteiros) ----------------
    private static volatile Long2ObjectOpenHashMap<BlockState> VISTA = new Long2ObjectOpenHashMap<>();
    private static volatile Long2ObjectOpenHashMap<BlockState> PROF_EXPLICITA = new Long2ObjectOpenHashMap<>();
    private static volatile Long2ObjectOpenHashMap<Representacoes.Rep> REP_POS = new Long2ObjectOpenHashMap<>();
    private static volatile int PROF = 0;
    private static volatile boolean MUDA = false;

    /** Algo muda o desenho dos blocos agora? */
    public static boolean mudaDesenho() {
        return MUDA;
    }

    /** O bloco a desenhar neste lugar (thread de montagem dos pedaços). */
    public static BlockState desenho(long pos, BlockState real) {
        BlockState s = visto(pos, real);
        Long2ObjectOpenHashMap<Representacoes.Rep> rp = REP_POS;
        Representacoes.Rep r = Representacoes.de(s, pos, rp);
        return r == null ? s : Representacoes.aparencia(s, r);
    }

    /** O bloco que você vê (sem a aparência da 8ª, que não muda a colisão). */
    private static BlockState visto(long pos, BlockState real) {
        BlockState s = real;
        Long2ObjectOpenHashMap<BlockState> v = VISTA;
        if (!v.isEmpty()) {
            BlockState o = v.get(pos);
            if (o != null) s = o;
        }
        int d = PROF;
        if (d > 0) {
            BlockState e = PROF_EXPLICITA.get(pos);
            s = e != null ? e : Reorganizacao.de(s, d);
        }
        if (DEZ && !s.isAir() && !Axiomas.existe(s)) s = Blocks.AIR.defaultBlockState();
        return s;
    }

    /** 10ª dimensão: você está nela e algum axioma apaga blocos. */
    private static volatile boolean DEZ = false;

    /** Os axiomas chegaram do servidor. */
    public static void axiomas(AxiomasPayload a) {
        Axiomas.receber(a);
        atualizarDez(true);
    }

    private static net.minecraft.world.level.Level ultimoMundo;

    private static void atualizarDez(boolean axiomasMudaram) {
        Minecraft mc0 = Minecraft.getInstance();
        boolean dez = mc0.level != null && com.onipotencia.Mundos.ehDez(mc0.level);
        boolean antes = DEZ;
        DEZ = dez && Axiomas.temExistencia();
        Axiomas.blocosSomemNoCliente = DEZ;
        Axiomas.tempoTortoNoCliente = dez && Axiomas.tem(Axiomas.TEMPO_NAO_LINEAR);
        atualizarMuda();
        Minecraft mc = Minecraft.getInstance();
        if ((antes != DEZ || (DEZ && axiomasMudaram)) && mc.levelRenderer != null && mc.level != null) mc.levelRenderer.allChanged();
    }

    private static Coordenadas minhas() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? null : Hiperespaco.de(mc.player);
    }

    // =====================================================================
    // O gancho que o código comum usa
    // =====================================================================

    /** Força as cópias da 9ª dimensão a serem desenhadas transparentes. */
    private static boolean forcarFantasma = false;

    public static void instalar() {
        Hiperespaco.cliente = new Hiperespaco.Cliente() {
            @Override
            public BlockState visivel(Entity e, Coordenadas co, long pos, BlockState real) {
                Minecraft mc = Minecraft.getInstance();
                return e == mc.player ? visto(pos, real) : real;
            }

            @Override
            public Long2ObjectMap<Representacoes.Rep> repDoLugar() {
                return REP_POS;
            }

            @Override
            public boolean fantasma(Entity e) {
                if (forcarFantasma) return true;
                Minecraft mc = Minecraft.getInstance();
                if (mc.player == null || e == mc.player) return false;
                return Coordenadas.distanciaFatias(Hiperespaco.de(e), Hiperespaco.de(mc.player)) >= 1;
            }

            @Override
            public boolean escondida(Entity e) {
                if (forcarFantasma) return false;
                Minecraft mc = Minecraft.getInstance();
                if (mc.player == null) return false;
                return Coordenadas.distanciaFatias(Hiperespaco.de(e), Hiperespaco.de(mc.player)) > 1;
            }

            @Override
            public boolean naoDesenhar(Entity e) {
                Minecraft mc = Minecraft.getInstance();
                if (mc.player == null || e == mc.player) return false;
                int d = Coordenadas.distanciaFatias(Hiperespaco.de(e), Hiperespaco.de(mc.player));
                return d > 1 || (d == 1 && !(e instanceof LivingEntity));
            }

            @Override
            public boolean ehLocal(Entity e) {
                return e == Minecraft.getInstance().player;
            }

            @Override
            public boolean naoTocavel(Entity e) {
                Minecraft mc = Minecraft.getInstance();
                if (mc.player == null || e == mc.player) return false;
                return Coordenadas.distanciaFatias(Hiperespaco.de(e), Hiperespaco.de(mc.player)) >= 1;
            }
        };
        Possibilidades.cliente = ClienteHiper::camadasEm;
    }

    private static Collection<BlockState> camadasEm(long pos) {
        List<BlockState> l = new ArrayList<>();
        for (Long2ObjectOpenHashMap<BlockState> m : CAMADAS.values()) {
            BlockState s = m.get(pos);
            if (s != null) l.add(s);
        }
        BlockState p = PASSADO.get(pos);
        if (p != null) l.add(p);
        return l;
    }

    // =====================================================================
    // Pacotes
    // =====================================================================

    public static void coordenadas(CoordenadasPayload p) {
        Minecraft mc = Minecraft.getInstance();
        Coordenadas c = p.coordenadas();
        if (c.ehBase()) c = null;
        if (c != null) Hiperespaco.ATIVO = true;
        if (mc.level == null) {
            PENDENTES.put(p.entidade(), c);
            return;
        }
        Entity e = mc.level.getEntity(p.entidade());
        if (e instanceof Multidimensional m) {
            Coordenadas antes = m.onipotencia$coordenadas();
            m.onipotencia$definirCoordenadas(c);
            if (e == mc.player) minhasMudaram(antes, c);
        } else {
            PENDENTES.put(p.entidade(), c);
        }
    }

    public static void camada(CamadaPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (p.chave() == 0L && p.substituir()) {
            CAMADAS.clear();
            INATIVAS.clear();
            PASSADO = new Long2ObjectOpenHashMap<>();
            reconstruir(true);
            return;
        }
        Hiperespaco.ATIVO = true;
        Long2ObjectOpenHashMap<BlockState> m = CAMADAS.get(p.chave());
        if (m == null || p.substituir()) {
            m = new Long2ObjectOpenHashMap<>();
            CAMADAS.put(p.chave(), m);
        }
        if (p.ativa()) INATIVAS.remove(p.chave());
        else INATIVAS.add(p.chave());
        long[] pos = p.pos();
        int[] ids = p.ids();
        for (int i = 0; i < Math.min(pos.length, ids.length); i++) {
            if (ids[i] < 0) m.remove(pos[i]);
            else m.put(pos[i], Block.stateById(ids[i]));
            sujar(pos[i]);
        }
        if (m.isEmpty()) CAMADAS.remove(p.chave());
        reconstruir(false);
        if (mc.level != null) indexar();
    }

    public static void visao(VisaoPayload p) {
        Long2ObjectOpenHashMap<BlockState> novo = new Long2ObjectOpenHashMap<>();
        long[] pos = p.pos();
        int[] ids = p.ids();
        for (int i = 0; i < Math.min(pos.length, ids.length); i++) novo.put(pos[i], Block.stateById(ids[i]));
        for (long k : PASSADO.keySet()) sujar(k);
        for (long k : novo.keySet()) sujar(k);
        PASSADO = novo;
        if (!novo.isEmpty()) Hiperespaco.ATIVO = true;
        reconstruir(false);
    }

    public static void representacoes(RepresentacoesPayload p) {
        Map<Block, Representacoes.Rep> tipos = new IdentityHashMap<>();
        int[] t = p.tipos(), dt = p.dadosTipos();
        for (int i = 0; i < t.length && i * 5 + 4 < dt.length; i++) {
            tipos.put(BuiltInRegistries.BLOCK.byId(t[i]), Representacoes.Rep.deNumeros(dt, i * 5));
        }
        Long2ObjectOpenHashMap<Representacoes.Rep> rp = new Long2ObjectOpenHashMap<>();
        long[] pos = p.pos();
        int[] dp = p.dadosPos();
        for (int i = 0; i < pos.length && i * 5 + 4 < dp.length; i++) rp.put(pos[i], Representacoes.Rep.deNumeros(dp, i * 5));
        boolean mudouTipos = !tipos.equals(Representacoes.tipos());
        Representacoes.definirTipos(tipos);
        REP_POS = rp;
        if (!tipos.isEmpty() || !rp.isEmpty()) Hiperespaco.ATIVO = true;
        atualizarMuda();
        Minecraft mc = Minecraft.getInstance();
        if (mc.levelRenderer != null && mc.level != null) {
            if (mudouTipos) mc.levelRenderer.allChanged();
            else for (long k : rp.keySet()) sujar(k);
        }
    }

    private static void minhasMudaram(Coordenadas antes, Coordenadas agora) {
        int profAntes = antes == null ? 0 : antes.prof;
        int profAgora = agora == null ? 0 : agora.prof;
        boolean fatiaMudou = !Coordenadas.mesmaFatia(antes, agora);
        TelaDimensional.mudou(antes, agora);
        reconstruir(fatiaMudou);
        Minecraft mc = Minecraft.getInstance();
        if (profAntes != profAgora && mc.levelRenderer != null) mc.levelRenderer.allChanged();
        boolean superAntes = antes != null && antes.superposto, superAgora = agora != null && agora.superposto;
        if (superAntes != superAgora) sujarPerto(2);
        atualizarDez(false);
    }

    /** Monta o que você vê a partir das camadas (thread do jogo) e marca para redesenhar o que mudou. */
    private static void reconstruir(boolean sujarTudoDasCamadas) {
        Coordenadas c = minhas();
        Long2ObjectOpenHashMap<BlockState> v = new Long2ObjectOpenHashMap<>();
        if (c != null && !c.naFatiaBase()) {
            long k = c.chaveFatia();
            Long2ObjectOpenHashMap<BlockState> m = CAMADAS.get(k);
            if (m != null && !INATIVAS.contains(k)) v.putAll(m);
        }
        if (c != null && c.temFase()) v.putAll(PASSADO);
        Long2ObjectOpenHashMap<BlockState> px = new Long2ObjectOpenHashMap<>();
        int d = c == null ? 0 : c.prof;
        if (d > 0) {
            Long2ObjectOpenHashMap<BlockState> m = CAMADAS.get(Camadas.profundidade(d));
            if (m != null && !INATIVAS.contains(Camadas.profundidade(d))) px.putAll(m);
        }
        Long2ObjectOpenHashMap<BlockState> velha = VISTA;
        VISTA = v;
        PROF_EXPLICITA = px;
        PROF = d;
        atualizarMuda();
        for (long k : velha.keySet()) sujar(k);
        for (long k : v.keySet()) sujar(k);
        if (sujarTudoDasCamadas) for (Long2ObjectOpenHashMap<BlockState> m : CAMADAS.values()) for (long k : m.keySet()) sujar(k);
        indexar();
    }

    private static void atualizarMuda() {
        MUDA = !VISTA.isEmpty() || PROF > 0 || Representacoes.algumaAtiva() || !REP_POS.isEmpty() || DEZ;
    }

    private static final LongOpenHashSet SUJAS = new LongOpenHashSet();

    private static void sujar(long pos) {
        SUJAS.add(SectionPos.asLong(SectionPos.blockToSectionCoord(BlockPos.getX(pos)), SectionPos.blockToSectionCoord(BlockPos.getY(pos)),
                SectionPos.blockToSectionCoord(BlockPos.getZ(pos))));
    }

    private static void sujarPerto(int raioSecoes) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        int sx = SectionPos.blockToSectionCoord(mc.player.getBlockX()), sy = SectionPos.blockToSectionCoord(mc.player.getBlockY()),
                sz = SectionPos.blockToSectionCoord(mc.player.getBlockZ());
        for (int x = -raioSecoes; x <= raioSecoes; x++)
            for (int y = -raioSecoes; y <= raioSecoes; y++)
                for (int z = -raioSecoes; z <= raioSecoes; z++) SUJAS.add(SectionPos.asLong(sx + x, sy + y, sz + z));
    }

    /** A cada tick: manda redesenhar os pedaços que mudaram, e aplica coordenadas que chegaram antes da entidade. */
    public static void aoTick(Minecraft mc) {
        if (mc.level == null) return;
        if (mc.level != ultimoMundo) {
            // mudou de mundo (de dimensão): a 10ª apaga blocos, as outras não
            ultimoMundo = mc.level;
            atualizarDez(false);
        }
        if (!PENDENTES.isEmpty()) {
            PENDENTES.entrySet().removeIf(e -> {
                Entity en = mc.level.getEntity(e.getKey());
                if (en instanceof Multidimensional m) {
                    Coordenadas antes = m.onipotencia$coordenadas();
                    m.onipotencia$definirCoordenadas(e.getValue());
                    if (en == mc.player) minhasMudaram(antes, e.getValue());
                    return true;
                }
                return false;
            });
            if (PENDENTES.size() > 2048) PENDENTES.clear();
        }
        Coordenadas c = minhas();
        if (c != null && c.superposto && mc.player.tickCount % 20 == 0) {
            BlockPos aqui = mc.player.blockPosition();
            if (ultimaSuperposicao == null || ultimaSuperposicao.distManhattan(aqui) > 3) {
                ultimaSuperposicao = aqui;
                sujarPerto(1);
            }
        }
        if (!SUJAS.isEmpty() && mc.levelRenderer != null) {
            for (long s : SUJAS) mc.levelRenderer.setSectionDirty(SectionPos.x(s), SectionPos.y(s), SectionPos.z(s));
            SUJAS.clear();
        }
        TelaDimensional.aoTick(mc);
        Atmosfera.aoTick(mc);
    }

    private static BlockPos ultimaSuperposicao;

    public static void esquecer() {
        CAMADAS.clear();
        INATIVAS.clear();
        PASSADO = new Long2ObjectOpenHashMap<>();
        VISTA = new Long2ObjectOpenHashMap<>();
        PROF_EXPLICITA = new Long2ObjectOpenHashMap<>();
        REP_POS = new Long2ObjectOpenHashMap<>();
        PROF = 0;
        MUDA = false;
        PENDENTES.clear();
        POR_SECAO.clear();
        DEZ = false;
        Axiomas.blocosSomemNoCliente = false;
        Axiomas.tempoTortoNoCliente = false;
        Axiomas.escrevendoCliente = 0;
        ultimoMundo = null;
        TelaObservatorio.esquecer();
    }

    // =====================================================================
    // Fantasmas: as fatias vizinhas (4D/5D) e a superposição (9D), dentro dos pedaços do mundo
    // =====================================================================

    /** seção -> lugares com alguma diferença em alguma camada. */
    private static final Long2ObjectOpenHashMap<List<Long>> POR_SECAO = new Long2ObjectOpenHashMap<>();

    private static void indexar() {
        POR_SECAO.clear();
        for (Long2ObjectOpenHashMap<BlockState> m : CAMADAS.values()) {
            for (long k : m.keySet()) {
                long s = SectionPos.asLong(SectionPos.blockToSectionCoord(BlockPos.getX(k)), SectionPos.blockToSectionCoord(BlockPos.getY(k)),
                        SectionPos.blockToSectionCoord(BlockPos.getZ(k)));
                List<Long> l = POR_SECAO.get(s);
                if (l == null) {
                    l = new ArrayList<>();
                    POR_SECAO.put(s, l);
                }
                if (!l.contains(k)) l.add(k);
            }
        }
    }

    private record Fantasma(BlockPos pos, BlockState estado, BakedModel modelo, int cor, float alfa, float escala, float desvio) {}

    private static final Map<BlockState, List<BlockState>> POSSIVEIS = new IdentityHashMap<>();

    @SubscribeEvent
    public static void aoMontarPedaco(AddSectionGeometryEvent event) {
        if (!Hiperespaco.ATIVO) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || event.getLevel() != mc.level) return;
        BlockPos o = event.getSectionOrigin();
        List<Fantasma> lista = fantasmas(mc, mc.level, o);
        if (lista.isEmpty()) return;
        event.addRenderer(ctx -> {
            VertexConsumer vc = ctx.getOrCreateChunkBuffer(RenderType.translucent());
            PoseStack ps = ctx.getPoseStack();
            var renderizador = Minecraft.getInstance().getBlockRenderer().getModelRenderer();
            for (Fantasma f : lista) {
                ps.pushPose();
                ps.translate(f.pos().getX() - o.getX() + 0.5 + f.desvio(), f.pos().getY() - o.getY() + 0.5 + f.desvio() * 0.5,
                        f.pos().getZ() - o.getZ() + 0.5 - f.desvio());
                ps.scale(f.escala(), f.escala(), f.escala());
                ps.translate(-0.5, -0.5, -0.5);
                int luz = LevelRenderer.getLightColor(ctx.getRegion(), f.pos());
                float r = ((f.cor() >> 16) & 255) / 255.0F, g = ((f.cor() >> 8) & 255) / 255.0F, b = (f.cor() & 255) / 255.0F;
                try {
                    renderizador.renderModel(ps.last(), new Alfa(vc, f.alfa()), f.estado(), f.modelo(), r, g, b, luz, OverlayTexture.NO_OVERLAY);
                } catch (Throwable ignored) {
                    // um modelo estranho não estraga o pedaço
                }
                ps.popPose();
            }
        });
    }

    private static List<Fantasma> fantasmas(Minecraft mc, Level nivel, BlockPos origem) {
        List<Fantasma> out = new ArrayList<>();
        Coordenadas c = Hiperespaco.de(mc.player);
        int w = c == null ? 0 : c.fw(), v = c == null ? 0 : c.fv();
        long secao = SectionPos.asLong(SectionPos.blockToSectionCoord(origem.getX()), SectionPos.blockToSectionCoord(origem.getY()),
                SectionPos.blockToSectionCoord(origem.getZ()));
        // ---- 4D/5D: o que existe nas fatias vizinhas e não na sua ----
        List<Long> lugares = POR_SECAO.get(secao);
        if (lugares != null && (c == null || !c.temFase())) {
            long[] vizinhas = {Camadas.fatia(w + 1, v), Camadas.fatia(w - 1, v), Camadas.fatia(w, v + 1), Camadas.fatia(w, v - 1)};
            for (long lp : lugares) {
                BlockPos pos = BlockPos.of(lp);
                BlockState real = nivel.getBlockState(pos);
                BlockState meu = visto(lp, real);
                for (long k : vizinhas) {
                    BlockState outro;
                    if (Camadas.w(k) == 0 && Camadas.v(k) == 0) outro = real;
                    else {
                        Long2ObjectOpenHashMap<BlockState> m = CAMADAS.get(k);
                        BlockState o = m == null || INATIVAS.contains(k) ? null : m.get(lp);
                        outro = o != null ? o : real;
                    }
                    if (outro == meu || outro.isAir() || outro.getRenderShape() != RenderShape.MODEL) continue;
                    out.add(fantasma(mc, nivel, pos, outro, 0.30F, meu.isAir() ? 1.0F : 1.002F, 0));
                    break;
                }
                if (out.size() > 3000) return out;
            }
        }
        // ---- 9D: todas as possibilidades ao mesmo tempo, perto de você ----
        if (c != null && c.superposto) {
            BlockPos eu = mc.player.blockPosition();
            int raio = 6;
            int minX = Math.max(origem.getX(), eu.getX() - raio), maxX = Math.min(origem.getX() + 15, eu.getX() + raio);
            int minY = Math.max(origem.getY(), eu.getY() - raio), maxY = Math.min(origem.getY() + 15, eu.getY() + raio);
            int minZ = Math.max(origem.getZ(), eu.getZ() - raio), maxZ = Math.min(origem.getZ() + 15, eu.getZ() + raio);
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int x = minX; x <= maxX; x++)
                for (int y = minY; y <= maxY; y++)
                    for (int z = minZ; z <= maxZ; z++) {
                        m.set(x, y, z);
                        if (m.distSqr(eu) > raio * raio) continue;
                        BlockState s = visto(m.asLong(), nivel.getBlockState(m));
                        if (s.isAir() || !exposto(nivel, m)) continue;
                        List<BlockState> l = POSSIVEIS.get(s);
                        if (l == null) {
                            l = Possibilidades.de(nivel, m.immutable(), s, 3);
                            if (POSSIVEIS.size() < 4096) POSSIVEIS.put(s, l);
                        }
                        float desvio = 0.06F;
                        for (BlockState q : l) {
                            if (q.isAir() || q.getRenderShape() != RenderShape.MODEL) continue;
                            out.add(fantasma(mc, nivel, m.immutable(), q, 0.20F, 1.01F + desvio * 0.5F, desvio));
                            desvio = -desvio * 1.6F;
                        }
                        if (out.size() > 6000) return out;
                    }
        }
        return out;
    }

    private static boolean exposto(Level nivel, BlockPos p) {
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
            if (!nivel.getBlockState(p.relative(d)).canOcclude()) return true;
        }
        return false;
    }

    private static Fantasma fantasma(Minecraft mc, Level nivel, BlockPos pos, BlockState s, float alfa, float escala, float desvio) {
        BakedModel modelo = mc.getBlockRenderer().getBlockModel(s);
        int cor = mc.getBlockColors().getColor(s, nivel, pos, 0);
        if (cor == -1) cor = 0xFFFFFF;
        return new Fantasma(pos.immutable(), s, modelo, cor, alfa, escala, desvio);
    }

    /** Deixa tudo o que passa por ele transparente. */
    private static final class Alfa extends VertexConsumerWrapper {
        private final float alfa;

        Alfa(VertexConsumer pai, float alfa) {
            super(pai);
            this.alfa = alfa;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            parent.setColor(r, g, b, (int) (a * alfa));
            return this;
        }
    }

    // =====================================================================
    // Quebrar, colocar e colapsar na sua camada
    // =====================================================================

    @SubscribeEvent
    public static void aoClicar(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        Coordenadas c = minhas();
        if (c == null || mc.player == null || mc.screen != null) return;
        if (c.vistaBase() && !c.superposto) return;
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        int acao;
        int estado = -1;
        if (event.isAttack()) {
            if (c.vistaBase()) return;
            acao = AcaoCamadaPayload.QUEBRAR;
        } else if (event.isUseItem()) {
            boolean maoVazia = mc.player.getMainHandItem().isEmpty();
            if (c.superposto && maoVazia) {
                acao = AcaoCamadaPayload.COLAPSAR;
                BlockState s = visto(hit.getBlockPos().asLong(), mc.level.getBlockState(hit.getBlockPos()));
                List<BlockState> l = POSSIVEIS.get(s);
                if (l == null) l = Possibilidades.de(mc.level, hit.getBlockPos(), s, 3);
                if (!l.isEmpty()) estado = Block.getId(l.get((int) ((mc.level.getGameTime() / 10) % l.size())));
            } else if (!c.vistaBase()) {
                acao = AcaoCamadaPayload.COLOCAR;
            } else {
                return;
            }
        } else {
            return;
        }
        PacketDistributor.sendToServer(new AcaoCamadaPayload(acao, hit.getBlockPos().asLong(), hit.getDirection().get3DDataValue(),
                event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND, estado));
        event.setSwingHand(true);
        event.setCanceled(true);
    }

    // =====================================================================
    // 9ª dimensão: cada criatura existe em várias versões ao mesmo tempo
    // =====================================================================

    private static boolean desenhandoCopia = false;

    @SubscribeEvent
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void aoDesenharCriatura(RenderLivingEvent.Post<?, ?> event) {
        if (desenhandoCopia) return;
        Coordenadas c = minhas();
        if (c == null || !c.superposto) return;
        LivingEntity e = event.getEntity();
        Minecraft mc = Minecraft.getInstance();
        if (e == mc.player || mc.player == null || e.distanceToSqr(mc.player) > 32 * 32) return;
        LivingEntityRenderer r = event.getRenderer();
        PoseStack ps = event.getPoseStack();
        float t = (e.tickCount + event.getPartialTick()) * 0.05F + e.getId();
        desenhandoCopia = true;
        forcarFantasma = true;
        try {
            for (int i = 0; i < 2; i++) {
                double a = t + i * Math.PI;
                ps.pushPose();
                ps.translate(Math.cos(a) * 0.7, Math.sin(a * 1.3) * 0.15, Math.sin(a) * 0.7);
                r.render(e, e.getYRot() + (i == 0 ? 25 : -25), event.getPartialTick(), ps, event.getMultiBufferSource(), event.getPackedLight());
                ps.popPose();
            }
        } catch (Throwable ignored) {
            // renderizador de outro mod que não aceita isso: só não desenha as cópias
        } finally {
            forcarFantasma = false;
            desenhandoCopia = false;
        }
    }

    // =====================================================================
    // Na tela: as coordenadas e a visão da 8ª dimensão
    // =====================================================================

    public static void desenharHud(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui) return;
        Coordenadas c = minhas();
        GuiGraphics g = event.getGuiGraphics();
        int onde = com.onipotencia.Mundos.dimensao(mc.player);
        if (onde == 0) return; // num ponto não há nada para mostrar
        if (onde != 3) {
            g.drawString(mc.font, Hiperespaco.descrever(mc.player).withStyle(ChatFormatting.LIGHT_PURPLE), 6, 18, 0xFFFFFF, true);
        }
        if (c != null && c.visao8 && mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = hit.getBlockPos();
            BlockState s = visto(pos.asLong(), mc.level.getBlockState(pos));
            Representacoes.Rep r = Representacoes.de(s, pos.asLong(), REP_POS);
            Component txt = Component.literal("◇ " + Representacoes.descrever(s.getBlock(), r));
            int x = g.guiWidth() / 2 + 10, y = g.guiHeight() / 2 + 6;
            g.drawString(mc.font, txt, x, y, 0xFFC9A6FF, true);
            g.drawString(mc.font, Component.translatable("onipotencia.hud.oitava", Representacoes.QUANTAS), x, y + 10, 0xFF8F7FB0, true);
        }
    }
}
