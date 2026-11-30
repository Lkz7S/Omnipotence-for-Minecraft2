package com.onipotencia;

import com.onipotencia.api.MudancaDimensionalEvent;
import com.onipotencia.network.AcaoCamadaPayload;
import com.onipotencia.network.CamadaPayload;
import com.onipotencia.network.CoordenadasPayload;
import com.onipotencia.network.RepresentacoesPayload;
import com.onipotencia.network.VisaoPayload;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * As dimensões espaciais acima da 3ª, no mesmo mundo:
 *
 * 4D (W) e 5D (V): fatias do mesmo lugar. Um bloco pode existir em W=0 e não em W=1; uma criatura em W=0 não toca,
 *   não acerta e não é acertada por quem está em W=1. As fatias vizinhas aparecem transparentes; as longe, nada.
 * 6D: um círculo minúsculo em cada ponto. Girar nele mostra o mundo como ele era (a história fica gravada);
 *   uma volta inteira (360°) volta ao presente. "reviver a história" faz o replay; "restaurar o passado" o traz de volta.
 * 7D: uma esfera minúscula em cada ponto. Mergulhar nela reorganiza o mundo; cada profundidade guarda os seus blocos.
 * 8D: a representação (Representacoes). 9D: todas as possibilidades (Possibilidades).
 *
 * Quem não é Onipotente tem um corpo 3D (posto 3): fora das 3 dimensões ele sofre cisalhamento dimensional.
 */
public final class Hiperespaco {
    private Hiperespaco() {}

    /** Alguma coisa das dimensões de cima existe (os mixins só trabalham quando isto é verdade). */
    public static volatile boolean ATIVO = false;

    /** O lado do cliente (preenchido pelo ClientSetup). */
    public interface Cliente {
        default BlockState visivel(Entity e, Coordenadas co, long pos, BlockState real) {
            return real;
        }

        default Long2ObjectMap<Representacoes.Rep> repDoLugar() {
            return null;
        }

        /** isInvisible(): a entidade está noutra fatia (ou é uma cópia da 9ª dimensão sendo desenhada). */
        default boolean fantasma(Entity e) {
            return false;
        }

        /** isInvisibleTo(): longe demais nas fatias para aparecer, nem transparente. */
        default boolean escondida(Entity e) {
            return false;
        }

        default boolean naoDesenhar(Entity e) {
            return false;
        }

        default boolean naoTocavel(Entity e) {
            return false;
        }

        /** É o jogador deste computador? */
        default boolean ehLocal(Entity e) {
            return false;
        }
    }

    public static Cliente cliente = new Cliente() {};

    // =====================================================================
    // Coordenadas
    // =====================================================================

    public static Coordenadas de(Entity e) {
        return e instanceof Multidimensional m ? m.onipotencia$coordenadas() : null;
    }

    public static Coordenadas copiaDe(Entity e) {
        Coordenadas c = de(e);
        return c == null ? new Coordenadas() : c.copia();
    }

    public static boolean onipotente(Entity e) {
        return e instanceof Player p && p.hasData(ModAttachments.ESTADO.get()) && ModAttachments.get(p).onipotente();
    }

    public static int postoEfetivo(Entity e) {
        if (onipotente(e)) return 99;
        Coordenadas c = de(e);
        if (c != null) return c.posto;
        return e.hasData(ModAttachments.POSTO.get()) ? e.getData(ModAttachments.POSTO) : 3;
    }

    /** Entidades fora das 3 dimensões (servidor): para o cisalhamento. */
    private static final Set<Entity> RASTREADAS = Collections.newSetFromMap(new WeakHashMap<>());

    /** Muda as coordenadas (servidor): campo, NBT, clientes, evento para outros mods. */
    public static void definir(Entity e, Coordenadas nova) {
        Coordenadas velha = copiaDe(e);
        Coordenadas guardar = nova.ehBase() ? null : nova.copia();
        if (e instanceof Multidimensional m) m.onipotencia$definirCoordenadas(guardar);
        salvar(e, nova);
        if (guardar != null) ATIVO = true;
        if (!e.level().isClientSide()) {
            if (guardar != null) RASTREADAS.add(e);
            else RASTREADAS.remove(e);
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(e, CoordenadasPayload.de(e.getId(), guardar));
            if (e instanceof ServerPlayer p && (velha.temFase() || nova.temFase())) atualizarPassado(p);
        }
        NeoForge.EVENT_BUS.post(new MudancaDimensionalEvent(e, velha, nova.copia()));
    }

    private static void salvar(Entity e, Coordenadas c) {
        porSeMudou(e, ModAttachments.W, c.w, 0.0);
        porSeMudou(e, ModAttachments.V, c.v, 0.0);
        porSeMudou(e, ModAttachments.FASE, c.fase, 0.0);
        porSeMudou(e, ModAttachments.PROFUNDIDADE, c.prof, 0);
        porSeMudou(e, ModAttachments.VISAO8, c.visao8, false);
        porSeMudou(e, ModAttachments.SUPERPOSTO, c.superposto, false);
        porSeMudou(e, ModAttachments.POSTO, c.posto, 3);
        porSeMudou(e, ModAttachments.DEZ, c.dez, false);
        porSeMudou(e, ModAttachments.ONZE, c.onze, false);
    }

    private static <T> void porSeMudou(Entity e, java.util.function.Supplier<net.neoforged.neoforge.attachment.AttachmentType<T>> tipo,
                                       T valor, T padrao) {
        if (e.hasData(tipo.get()) || !valor.equals(padrao)) e.setData(tipo, valor);
    }

    /** Lê o que está salvo no NBT para o campo. */
    private static Coordenadas carregar(Entity e) {
        if (!e.hasData(ModAttachments.W.get()) && !e.hasData(ModAttachments.V.get()) && !e.hasData(ModAttachments.FASE.get())
                && !e.hasData(ModAttachments.PROFUNDIDADE.get()) && !e.hasData(ModAttachments.SUPERPOSTO.get())
                && !e.hasData(ModAttachments.VISAO8.get()) && !e.hasData(ModAttachments.POSTO.get())
                && !e.hasData(ModAttachments.DEZ.get()) && !e.hasData(ModAttachments.ONZE.get())) return null;
        Coordenadas c = new Coordenadas();
        c.w = e.getData(ModAttachments.W);
        c.v = e.getData(ModAttachments.V);
        c.fase = e.getData(ModAttachments.FASE);
        c.prof = e.getData(ModAttachments.PROFUNDIDADE);
        c.visao8 = e.getData(ModAttachments.VISAO8);
        c.superposto = e.getData(ModAttachments.SUPERPOSTO);
        c.posto = e.getData(ModAttachments.POSTO);
        c.dez = e.getData(ModAttachments.DEZ);
        c.onze = e.getData(ModAttachments.ONZE);
        return c.ehBase() ? null : c;
    }

    /** O bloco que alguém vê num lugar. */
    public static BlockState blocoVisto(Entity e, BlockPos pos) {
        BlockState real = e.level().getBlockState(pos);
        Coordenadas co = de(e);
        if (co == null || co.vistaBase()) return real;
        return Visao.paraEntidade(e, co, pos.asLong(), real);
    }

    // =====================================================================
    // Escrever na camada certa
    // =====================================================================

    /** Coloca um bloco onde o jogador está na realidade (fatia, profundidade ou o mundo de sempre). */
    public static boolean escrever(ServerPlayer p, BlockPos pos, BlockState estado) {
        return escreverPara(p, p.serverLevel(), pos, estado);
    }

    public static boolean escreverPara(Entity quem, ServerLevel nivel, BlockPos pos, BlockState estado) {
        Coordenadas co = de(quem);
        if (co == null || co.escreveNoMundo()) {
            nivel.setBlock(pos, estado, Block.UPDATE_ALL);
            return true;
        }
        if (co.temFase()) {
            if (quem instanceof ServerPlayer p) p.displayClientMessage(Desejos.msg("seis_somente_leitura").withStyle(ChatFormatting.GOLD), true);
            return false;
        }
        long chave = co.prof > 0 ? Camadas.profundidade(co.prof) : co.chaveFatia();
        escreverNaCamada(nivel, chave, pos, estado);
        return true;
    }

    /** Escreve numa camada e manda para todos nesta dimensão. */
    public static void escreverNaCamada(ServerLevel nivel, long chave, BlockPos pos, BlockState estado) {
        Camadas c = Camadas.de(nivel);
        BlockState real = nivel.getBlockState(pos);
        // na fatia, escrever o mesmo bloco do mundo de sempre = tirar a diferença
        BlockState guardar = Camadas.tipo(chave) == Camadas.FATIA && estado == real ? null : estado;
        c.escrever(chave, pos.asLong(), guardar);
        ATIVO = true;
        PacketDistributor.sendToPlayersInDimension(nivel, new CamadaPayload(chave, !c.inativas.contains(chave), false,
                new long[]{pos.asLong()}, new int[]{guardar == null ? -1 : Block.getId(guardar)}));
    }

    // =====================================================================
    // Sincronizar (entrar no mundo / trocar de dimensão)
    // =====================================================================

    public static void sincronizarTudo(ServerPlayer p) {
        ServerLevel nivel = p.serverLevel();
        Camadas c = Camadas.de(nivel);
        // começa do zero no cliente
        PacketDistributor.sendToPlayer(p, new CamadaPayload(0L, true, true, new long[0], new int[0]));
        for (Long2ObjectMap.Entry<Long2ObjectOpenHashMap<BlockState>> e : c.camadas.long2ObjectEntrySet()) {
            enviarCamada(p, e.getLongKey(), e.getValue(), !c.inativas.contains(e.getLongKey()));
        }
        enviarRepresentacoes(p);
        PacketDistributor.sendToPlayer(p, CoordenadasPayload.de(p.getId(), de(p)));
        atualizarPassado(p);
        Leis.sincronizar(p);
        Axiomas.sincronizar(p);
    }

    private static void enviarCamada(ServerPlayer p, long chave, Long2ObjectOpenHashMap<BlockState> m, boolean ativa) {
        final int lote = 16384;
        long[] pos = new long[Math.min(lote, m.size())];
        int[] ids = new int[pos.length];
        int i = 0;
        boolean primeiro = true;
        for (Long2ObjectMap.Entry<BlockState> b : m.long2ObjectEntrySet()) {
            pos[i] = b.getLongKey();
            ids[i] = Block.getId(b.getValue());
            if (++i == pos.length) {
                PacketDistributor.sendToPlayer(p, new CamadaPayload(chave, ativa, primeiro, pos, ids));
                primeiro = false;
                int resto = Math.min(lote, m.size());
                pos = new long[resto];
                ids = new int[resto];
                i = 0;
            }
        }
        if (i > 0 || primeiro) {
            long[] p2 = java.util.Arrays.copyOf(pos, i);
            int[] i2 = java.util.Arrays.copyOf(ids, i);
            PacketDistributor.sendToPlayer(p, new CamadaPayload(chave, ativa, primeiro, p2, i2));
        }
    }

    public static void enviarRepresentacoes(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, pacoteRepresentacoes(p.serverLevel()));
    }

    public static void enviarRepresentacoesParaTodos(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) enviarRepresentacoes(p);
    }

    private static RepresentacoesPayload pacoteRepresentacoes(ServerLevel nivel) {
        Map<Block, Representacoes.Rep> t = Representacoes.tipos();
        int[] tipos = new int[t.size()];
        int[] dt = new int[t.size() * 5];
        int i = 0;
        for (Map.Entry<Block, Representacoes.Rep> e : t.entrySet()) {
            tipos[i] = BuiltInRegistries.BLOCK.getId(e.getKey());
            System.arraycopy(e.getValue().numeros(), 0, dt, i * 5, 5);
            i++;
        }
        Long2ObjectOpenHashMap<Representacoes.Rep> rp = Camadas.de(nivel).repPos;
        long[] pos = new long[rp.size()];
        int[] dp = new int[rp.size() * 5];
        i = 0;
        for (Long2ObjectMap.Entry<Representacoes.Rep> e : rp.long2ObjectEntrySet()) {
            pos[i] = e.getLongKey();
            System.arraycopy(e.getValue().numeros(), 0, dp, i * 5, 5);
            i++;
        }
        return new RepresentacoesPayload(tipos, dt, pos, dp);
    }

    // =====================================================================
    // 6ª dimensão: o passado
    // =====================================================================

    private static final Map<UUID, Long2ObjectOpenHashMap<BlockState>> PASSADO = new HashMap<>();
    private static final Map<UUID, int[]> REPLAY = new HashMap<>();
    public static final int RAIO_PASSADO = 96;

    public static Long2ObjectOpenHashMap<BlockState> passadoDe(ServerPlayer p) {
        return PASSADO.get(p.getUUID());
    }

    /** O tick que a fase aponta: 0° = agora, 360° = agora de novo; no meio, voltando pela história gravada. */
    public static long tickDaFase(Camadas c, long agora, double fase) {
        double f = (fase % Coordenadas.VOLTA + Coordenadas.VOLTA) % Coordenadas.VOLTA;
        long janela = Math.max(200, agora - c.inicioHistoria(agora));
        return agora - (long) (f / Coordenadas.VOLTA * janela);
    }

    public static void atualizarPassado(ServerPlayer p) {
        Coordenadas co = de(p);
        if (co == null || !co.temFase()) {
            if (PASSADO.remove(p.getUUID()) != null || co == null) {
                PacketDistributor.sendToPlayer(p, new VisaoPayload(new long[0], new int[0]));
            }
            return;
        }
        ServerLevel nivel = p.serverLevel();
        Camadas c = Camadas.de(nivel);
        long t = tickDaFase(c, nivel.getGameTime(), co.fase);
        Long2ObjectOpenHashMap<BlockState> m = c.passado(t, p.blockPosition(), RAIO_PASSADO, 30000);
        PASSADO.put(p.getUUID(), m);
        long[] pos = new long[m.size()];
        int[] ids = new int[m.size()];
        int i = 0;
        for (Long2ObjectMap.Entry<BlockState> e : m.long2ObjectEntrySet()) {
            pos[i] = e.getLongKey();
            ids[i] = Block.getId(e.getValue());
            i++;
        }
        PacketDistributor.sendToPlayer(p, new VisaoPayload(pos, ids));
    }

    /** Traz para o presente o que a fase está mostrando (num raio). */
    private static void restaurarPassado(ServerPlayer p) {
        Coordenadas co = de(p);
        if (co == null || !co.temFase()) {
            Desejos.erro(p, "seis_gire_antes");
            return;
        }
        Long2ObjectOpenHashMap<BlockState> m = PASSADO.get(p.getUUID());
        if (m == null || m.isEmpty()) {
            Desejos.erro(p, "seis_nada_mudou");
            return;
        }
        ServerLevel nivel = p.serverLevel();
        int n = 0;
        for (Long2ObjectMap.Entry<BlockState> e : m.long2ObjectEntrySet()) {
            BlockPos pos = BlockPos.of(e.getLongKey());
            if (!nivel.isLoaded(pos)) continue;
            nivel.setBlock(pos, e.getValue(), Block.UPDATE_CLIENTS);
            n++;
        }
        Coordenadas nova = co.copia();
        nova.fase = 0;
        definir(p, nova);
        nivel.playSound(null, p.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.0F, 0.6F);
        Desejos.ok(p, "seis_restaurado", n);
    }

    // =====================================================================
    // Ticks: cisalhamento, replay, passado
    // =====================================================================

    @SubscribeEvent
    public static void aoTickServidor(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        int tick = server.getTickCount();
        if (!REPLAY.isEmpty()) {
            for (Map.Entry<UUID, int[]> e : new ArrayList<>(REPLAY.entrySet())) {
                ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
                int[] r = e.getValue();
                if (p == null || --r[0] <= 0) {
                    REPLAY.remove(e.getKey());
                    if (p != null) {
                        Coordenadas c = copiaDe(p);
                        c.fase = 0;
                        definir(p, c);
                        Desejos.ok(p, "seis_replay_fim");
                    }
                    continue;
                }
                Coordenadas c = copiaDe(p);
                c.fase = Coordenadas.VOLTA * r[0] / (double) r[1];
                if (c.fase >= Coordenadas.VOLTA - 1.0E-3) c.fase = Coordenadas.VOLTA - 0.01;
                if (r[0] % 6 == 0) definir(p, c);
            }
        }
        if (tick % 40 == 0) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                Coordenadas c = de(p);
                if (c != null && c.temFase() && !REPLAY.containsKey(p.getUUID())) atualizarPassado(p);
            }
        }
        if (tick % 20 == 0 && !RASTREADAS.isEmpty()) {
            for (Entity e : new ArrayList<>(RASTREADAS)) {
                if (e == null || e.isRemoved()) {
                    RASTREADAS.remove(e);
                    continue;
                }
                Coordenadas c = de(e);
                if (c == null) {
                    RASTREADAS.remove(e);
                    continue;
                }
                if (e instanceof LivingEntity v && Mundos.numero(e.level()) == 3) {
                    int precisa = c.dimensaoOcupada();
                    if (postoEfetivo(v) < precisa) cisalhar(v, precisa);
                }
            }
        }
    }

    /** Um corpo 3D não aguenta existir nas dimensões de cima (é de propósito). */
    public static void cisalhar(LivingEntity v, int dimensao) {
        if (!(v.level() instanceof ServerLevel nivel)) return;
        DamageSource fonte = Aniquilacao.fonteSemAtacante(nivel, Aniquilacao.CISALHAMENTO);
        v.hurt(fonte, 3.0F);
        v.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 120, 0, false, false));
        v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2, false, false));
        v.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, false));
        nivel.sendParticles(ParticleTypes.REVERSE_PORTAL, v.getX(), v.getY() + v.getBbHeight() / 2, v.getZ(), 20,
                v.getBbWidth() / 2, v.getBbHeight() / 2, v.getBbWidth() / 2, 0.2);
        if (v instanceof ServerPlayer p) {
            p.displayClientMessage(Desejos.msg("cisalhando", dimensao).withStyle(ChatFormatting.DARK_PURPLE), true);
        }
    }

    // =====================================================================
    // Quem está noutra fatia não toca, não acerta e não é acertado
    // =====================================================================

    private static boolean separados(Entity a, Entity b) {
        if (a == null || b == null || a == b) return false;
        Coordenadas ca = de(a), cb = de(b);
        if (ca == null && cb == null) return false;
        return !Coordenadas.mesmaFatia(ca, cb);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void aoMirar(LivingChangeTargetEvent event) {
        if (ATIVO && separados(event.getEntity(), event.getNewAboutToBeSetTarget())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void aoSerFerido(LivingIncomingDamageEvent event) {
        if (!ATIVO) return;
        LivingEntity v = event.getEntity();
        if (separados(event.getSource().getEntity(), v) || separados(event.getSource().getDirectEntity(), v)) {
            event.setCanceled(true);
            return;
        }
        // atravessando um bloco que não existe na sua camada: não sufoca
        if (event.getSource().is(DamageTypes.IN_WALL)) {
            Coordenadas c = de(v);
            if (c != null && !c.vistaBase()) event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void aoBater(AttackEntityEvent event) {
        if (ATIVO && separados(event.getEntity(), event.getTarget())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void aoInteragir(PlayerInteractEvent.EntityInteract event) {
        if (ATIVO && separados(event.getEntity(), event.getTarget())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void aoAcertar(ProjectileImpactEvent event) {
        if (ATIVO && event.getRayTraceResult() instanceof EntityHitResult hit && separados(event.getProjectile(), hit.getEntity())) {
            event.setCanceled(true);
        }
    }

    /** Fora da sua camada, quebrar e colocar é com o mod (o cliente manda AcaoCamadaPayload). */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void aoQuebrar(BlockEvent.BreakEvent event) {
        Coordenadas c = de(event.getPlayer());
        if (c != null && !c.vistaBase()) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void aoUsarBloco(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide()) return;
        Coordenadas c = de(event.getEntity());
        if (c == null || c.vistaBase()) return;
        BlockState real = event.getLevel().getBlockState(event.getPos());
        BlockState visto = Visao.paraEntidade(event.getEntity(), c, event.getPos().asLong(), real);
        if (visto != real || event.getItemStack().getItem() instanceof BlockItem) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void aoEntrar(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        Entity e = event.getEntity();
        Mundos.nativo(e);
        Coordenadas c = carregar(e);
        if (c != null || e instanceof Player) {
            // cada mundo só tem os eixos dele: quem chega (ou renasce) fica com as coordenadas daquele mundo
            Coordenadas certa = Mundos.ajustar(e, c, Mundos.numero(event.getLevel()));
            if (!certa.igual(c)) {
                salvar(e, certa);
                c = certa.ehBase() ? null : certa;
            }
        }
        if (c == null && e instanceof Projectile pr && pr.getOwner() != null) {
            // a flecha nasce na fatia de quem atirou
            Coordenadas dono = de(pr.getOwner());
            if (dono != null && !dono.naFatiaBase()) {
                c = new Coordenadas();
                c.w = dono.fw();
                c.v = dono.fv();
            }
        }
        if (c == null) return;
        if (e instanceof Multidimensional m) m.onipotencia$definirCoordenadas(c);
        ATIVO = true;
        RASTREADAS.add(e);
    }

    @SubscribeEvent
    public static void aoVer(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Coordenadas c = de(event.getTarget());
        if (c != null) PacketDistributor.sendToPlayer(p, CoordenadasPayload.de(event.getTarget().getId(), c));
    }

    @SubscribeEvent
    public static void aoLogar(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) sincronizarTudo(p);
    }

    @SubscribeEvent
    public static void aoMudarDimensao(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) sincronizarTudo(p);
    }

    @SubscribeEvent
    public static void aoRenascer(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            Coordenadas c = carregar(p);
            if (p instanceof Multidimensional m) m.onipotencia$definirCoordenadas(c);
            sincronizarTudo(p);
        }
    }

    // =====================================================================
    // Efeito observador (9ª dimensão): criaturas só existem quando observadas
    // =====================================================================

    @SubscribeEvent
    public static void aoTickEntidade(EntityTickEvent.Pre event) {
        if (!Leis.observador()) return;
        Entity en = event.getEntity();
        if (!(en instanceof Mob m) || en.level().isClientSide() || en instanceof com.onipotencia.entity.Corpo) return;
        if (!(en instanceof Multidimensional md)) return;
        long agora = en.level().getGameTime();
        long obs = md.onipotencia$observacao();
        boolean visto;
        if (obs == 0 || agora - (obs >>> 1) >= 5) {
            visto = observada(m);
            if (visto && obs != 0 && (obs & 1) == 0) colapsarCriatura(m);
            md.onipotencia$definirObservacao((agora << 1) | (visto ? 1 : 0));
        } else {
            visto = (obs & 1) != 0;
        }
        if (!visto) event.setCanceled(true);
    }

    private static boolean observada(Mob m) {
        for (Player pl : m.level().players()) {
            if (pl.isSpectator() || separados(pl, m)) continue;
            double d2 = pl.distanceToSqr(m);
            if (d2 > 96 * 96) continue;
            if (d2 < 4) return true;
            Vec3 olhar = pl.getViewVector(1.0F);
            Vec3 para = m.getEyePosition().subtract(pl.getEyePosition()).normalize();
            if (olhar.dot(para) > 0.45 && pl.hasLineOfSight(m)) return true;
        }
        return false;
    }

    /** Ao ser observada de novo, a criatura "escolhe" uma das posições em que podia estar. */
    private static void colapsarCriatura(Mob m) {
        if (!(m.level() instanceof ServerLevel nivel)) return;
        for (int t = 0; t < 6; t++) {
            double dx = (m.getRandom().nextDouble() - 0.5) * 3, dz = (m.getRandom().nextDouble() - 0.5) * 3;
            if (nivel.noCollision(m, m.getBoundingBox().move(dx, 0, dz))) {
                nivel.sendParticles(ParticleTypes.WITCH, m.getX(), m.getY() + m.getBbHeight() / 2, m.getZ(), 10, 0.3, 0.4, 0.3, 0.02);
                m.teleportTo(m.getX() + dx, m.getY(), m.getZ() + dz);
                return;
            }
        }
    }

    // =====================================================================
    // Ações vindas do cliente (quebrar / colocar / colapsar na sua camada)
    // =====================================================================

    public static void acao(ServerPlayer p, AcaoCamadaPayload a) {
        if (!onipotente(p) && postoEfetivo(p) < Mundos.dimensao(p)) return;
        ServerLevel nivel = p.serverLevel();
        BlockPos pos = BlockPos.of(a.pos());
        if (!nivel.isLoaded(pos) || p.distanceToSqr(Vec3.atCenterOf(pos)) > 64 * 64) return;
        Coordenadas co = copiaDe(p);
        BlockState real = nivel.getBlockState(pos);
        BlockState visto = co.vistaBase() ? real : Visao.paraEntidade(p, co, pos.asLong(), real);
        switch (a.acao()) {
            case AcaoCamadaPayload.QUEBRAR -> {
                if (visto.isAir()) return;
                if (escrever(p, pos, Blocks.AIR.defaultBlockState())) {
                    if (!p.getAbilities().instabuild) Block.dropResources(visto, nivel, pos);
                    nivel.playSound(null, pos, visto.getSoundType().getBreakSound(), SoundSource.BLOCKS, 1.0F, 1.0F);
                    nivel.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 8, 0.3, 0.3, 0.3, 0.02);
                }
            }
            case AcaoCamadaPayload.COLOCAR -> {
                InteractionHand mao = a.principal() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
                ItemStack item = p.getItemInHand(mao);
                if (!(item.getItem() instanceof BlockItem bi)) return;
                Direction face = Direction.from3DDataValue(a.face());
                BlockPos alvo = visto.canBeReplaced() ? pos : pos.relative(face);
                BlockState noAlvo = co.vistaBase() ? nivel.getBlockState(alvo) : Visao.paraEntidade(p, co, alvo.asLong(), nivel.getBlockState(alvo));
                if (!noAlvo.canBeReplaced()) return;
                BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(alvo), face, alvo, false);
                BlockState estado;
                try {
                    estado = bi.getBlock().getStateForPlacement(new BlockPlaceContext(p, mao, item, hit));
                } catch (Throwable t) {
                    estado = null;
                }
                if (estado == null) estado = bi.getBlock().defaultBlockState();
                if (escrever(p, alvo, estado)) {
                    if (!p.getAbilities().instabuild) item.shrink(1);
                    nivel.playSound(null, alvo, estado.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 1.0F, 1.0F);
                }
            }
            case AcaoCamadaPayload.COLAPSAR -> Possibilidades.colapsar(p, pos, a.estado() < 0 ? null : Block.stateById(a.estado()));
            default -> {
            }
        }
    }

    // =====================================================================
    // Pedidos
    // =====================================================================

    private static final String[][] ORDINAIS = {
            {"decima primeira", "11"}, {"decimo primeira", "11"}, {"undecima", "11"}, {"eleventh", "11"}, {"onceava", "11"},
            {"decimoprimera", "11"}, {"decima", "10"}, {"tenth", "10"}, {"decimo", "10"},
            {"primeira", "1"}, {"first", "1"}, {"primera", "1"}, {"segunda", "2"}, {"second", "2"},
            {"terceira", "3"}, {"third", "3"}, {"tercera", "3"}, {"zero", "0"}, {"zeroth", "0"}, {"cero", "0"}, {"nula", "0"},
            {"quarta", "4"}, {"fourth", "4"}, {"cuarta", "4"}, {"quinta", "5"}, {"fifth", "5"}, {"sexta", "6"}, {"sixth", "6"},
            {"setima", "7"}, {"seventh", "7"}, {"septima", "7"}, {"oitava", "8"}, {"eighth", "8"}, {"octava", "8"},
            {"nona", "9"}, {"ninth", "9"}, {"novena", "9"}};
    private static final Pattern NUMERO_DIM = Pattern.compile(
            "(?:\\b(1[01]|[0-9])\\s*(?:a|o|th|st|nd|rd|ª|º)?\\s*dimens\\w*|\\bdimens\\w*\\s*(1[01]|[0-9])\\s*d?\\b|\\b(1[01]|[0-9])\\s*d\\b)");

    /** "quinta dimensão", "5ª dimensão", "dimensão 5", "5d" -> 5; "dimensão zero" -> 0. -1 = nenhuma. */
    public static int dimensaoCitada(String texto) {
        String t = " " + texto + " ";
        for (String[] o : ORDINAIS) {
            if (t.contains(" " + o[0] + " dimens")) return Integer.parseInt(o[1]);
        }
        if (t.contains(" dimensao zero") || t.contains(" dimension zero") || t.contains(" dimension cero") || t.contains(" dimensao nula")) return 0;
        Matcher m = NUMERO_DIM.matcher(t);
        if (m.find()) {
            for (int g = 1; g <= 3; g++) if (m.group(g) != null) return Integer.parseInt(m.group(g));
        }
        return -1;
    }

    /** O texto sem a menção da dimensão (para o número que sobra ser o valor: "quinta dimensão 3" -> 3). */
    private static String semDimensao(String texto) {
        String t = " " + texto + " ";
        for (String[] o : ORDINAIS) t = t.replace(" " + o[0] + " dimensao ", " ").replace(" " + o[0] + " dimension ", " ");
        t = t.replace(" dimensao zero ", " ").replace(" dimension zero ", " ").replace(" dimension cero ", " ");
        t = NUMERO_DIM.matcher(t).replaceAll(" ");
        return t.trim();
    }

    public static void comando(ServerPlayer p, Desejos.Pedido d) {
        String texto = d.texto();
        int dim = dimensaoCitada(texto);
        // ---- 10ª e 11ª (antes de adivinhar pelas palavras: "gravidade para ana" é axioma, não 4D) ----
        if (dim < 0 && d.tem(" axiom", " nao existe", " nao existem", " nao existira", " deixa de existir", " deixam de existir",
                " volta a existir", " voltam a existir", " existe de novo", " existem de novo", " doesnt exist", " dont exist",
                " does not exist", " do not exist", " no longer exist", " exists again", " no existe", " no existen", " ya no existe",
                " deja de existir", " vuelve a existir", " tempo nao linear", " nonlinear time", " tiempo no lineal",
                " materia nao colide", " materia que nao colide", " matter doesnt collide", " materia no colisiona", " dano cura",
                " damage heals", " hot swap", " hotswap", " recarregar a realidade", " recarregar o jogo", " reload reality",
                " recargar la realidad")) dim = 10;
        if (dim < 0 && d.tem(" observatorio", " observatory", " fora do mundo", " outside the world", " fuera del mundo",
                " pausar a existencia", " pause existence", " pausar la existencia", " retomar a existencia", " resume existence",
                " reanudar la existencia", " duplicar o mundo", " duplique o mundo", " duplicate the world", " duplicar el mundo",
                " versao real", " versoes do mundo", " world versions", " versiones del mundo", " sair do mundo", " leave the world",
                " salir del mundo", " saia do mundo", " voltar para o mundo", " voltar ao mundo", " volte para o mundo", " volte ao mundo",
                " back to the world", " return to the world", " volver al mundo", " regresar al mundo", " versao", " versoes",
                " version", " versiones")) dim = 11;
        if (dim < 0) {
            if (d.tem(" w ", " eixo w", " ana", " kata")) dim = 4;
            else if (d.tem(" eixo v", " v ")) dim = 5;
            else if (d.tem(" gir", " rotac", " rotat", " rota ", " passado", " replay", " revive", " revivir", " revivir", " history",
                    " historia")) dim = 6;
            else if (d.tem(" mergulh", " emerg", " profundidade", " dive", " depth", " bucear", " sumerg", " profundidad")) dim = 7;
            else if (d.tem(" representa")) dim = 8;
            else if (d.tem(" superpos", " possibilidade", " possibilit", " posibilidad", " colaps", " collapse", " observador",
                    " observer")) dim = 9;
        }
        String resto = semDimensao(texto);
        List<Double> numeros = Desejos.valores(resto);
        Double valor = numeros.isEmpty() ? null : numeros.get(0);
        boolean desligar = !d.ligar() || d.tem(" sair", " saia", " voltar", " volte", " volta ", " leave", " exit", " back ", " salir",
                " volver", " vuelve", " desligar", " desativar", " desative", " turn off", " apagar", " normal", " 3d", " 3 d");

        if (dim == 11) {
            Onze.comando(p, d, desligar);
            return;
        }
        if (dim == 10 && (d.tem(" axiom", " existe", " exist", " gravidade", " gravity", " gravedad", " cair", " fall", " caer",
                " tempo", " time", " tiempo", " materia", " matter", " luz", " light", " dano cura", " causalidade", " damage heals",
                " hot swap", " hotswap", " recarreg", " reload", " recarg") && !d.tem(" entrar", " entre ", " enter", " ir para", " va para"))) {
            Axiomas.comando(p, d);
            return;
        }

        // ---- especiais ----
        if (d.tem(" camadas", " layers", " capas")) {
            camadas(p, d);
            return;
        }
        if (d.tem(" observador", " observer")) {
            Leis.definirObservador(p, !desligar);
            return;
        }
        if (dim == 9 && d.tem(" colaps", " collapse")) {
            HitResult hit = p.pick(64, 0, false);
            if (hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK) Possibilidades.colapsar(p, b.getBlockPos(), null);
            else Desejos.erro(p, "nove_olhe_bloco");
            return;
        }
        if (d.tem(" elev", " forma 4d", " forma 5d", " corpo de ", " posto")) {
            elevar(p, d, dim < 4 ? 9 : dim);
            return;
        }
        if (dim == 8 && (d.tem(" representa", " parec", " aparenc", " look like", " looks like", " soa", " som ", " sound",
                " suen", " drop", " solt", " colis", " collision", " invisiv", " solid"))) {
            Oitava.comando(p, d);
            return;
        }
        if (dim == 6 && d.tem(" restaur", " trazer", " traga", " traz ", " bring", " restore", " recuperar")) {
            restaurarPassado(p);
            return;
        }
        if (dim == 6 && d.tem(" replay", " reviv", " rever ", " reveja", " revive", " historia", " history")) {
            if (Camadas.de(p.serverLevel()).tamanhoHistoria() == 0) {
                Desejos.erro(p, "seis_sem_historia");
                return;
            }
            REPLAY.put(p.getUUID(), new int[]{200, 200});
            Desejos.ok(p, "seis_replay");
            return;
        }

        // ---- para quem ----
        Alvos.Resultado r = Alvos.escolher(p, resto, true, d.idioma());
        if (r.vazio()) {
            Desejos.semAlvo(p, r);
            return;
        }
        if (dim < 0) {
            if (desligar) {
                for (Entity e : List.copyOf(r.alvos())) Mundos.voltar(e);
                Desejos.ok(p, "hiper_3d");
            } else {
                Desejos.ok(p, "hiper_estado", descrever(p));
                Desejos.responder(p, Desejos.msg("hiper_ajuda").withStyle(ChatFormatting.GRAY));
            }
            return;
        }
        if (dim == 3) desligar = true;
        int afetados = 0;
        for (Entity alvo : List.copyOf(r.alvos())) {
            int onde = Mundos.numero(alvo.level());
            // sair: de volta para o mundo comum de onde veio
            if (desligar) {
                if (onde != 3 && (dim == 3 || onde == dim)) {
                    Mundos.voltar(alvo);
                    afetados++;
                }
                continue;
            }
            // noutro mundo: vai para o mundo daquela dimensão (e só para ele: sai do que estava)
            if (onde != dim) {
                if (Mundos.ir(alvo, dim)) afetados++;
                if (alvo instanceof ServerPlayer && valor != null && !alvo.isRemoved()) eixo(alvo, dim, d, valor);
                continue;
            }
            // já está lá: anda pelos eixos daquele mundo
            eixo(alvo, dim, d, valor);
            efeito(alvo, dim);
            afetados++;
        }
        if (r.proprio()) {
            if (desligar) {
                Desejos.ok(p, "hiper_3d");
                return;
            }
            Desejos.ok(p, "hiper_" + dim, valorMostrado(copiaDe(p), dim));
            Desejos.responder(p, Desejos.msg("hiper_dica_" + dim).withStyle(ChatFormatting.GRAY));
        } else {
            Desejos.ok(p, "hiper_outros", afetados, dim);
            boolean fragil = false;
            for (Entity e : r.alvos()) if (dim >= 4 && postoEfetivo(e) < dim && !desligar) fragil = true;
            if (fragil) Desejos.responder(p, Desejos.msg("hiper_incompativel", dim).withStyle(ChatFormatting.DARK_PURPLE));
        }
    }

    /** Dentro do mundo da dimensão: W na 4ª, V na 5ª, girar na 6ª, mergulhar na 7ª. */
    private static void eixo(Entity e, int dim, Desejos.Pedido d, Double valor) {
        Coordenadas c = copiaDe(e);
        switch (dim) {
            case 4 -> c.w = valor != null ? valor : (d.tem(" kata") ? c.fw() - 1 : c.fw() + 1);
            case 5 -> c.v = valor != null ? valor : c.fv() + 1;
            case 6 -> {
                if (d.tem(" presente", " present ")) c.fase = 0;
                else {
                    double graus = valor != null ? valor : 90;
                    boolean tras = d.tem(" tras", " back", " anti", " contra", " atras", " esquerda", " left");
                    c.fase = d.tem(" para ", " em ", " to ", " at ") && valor != null ? Math.toRadians(graus)
                            : c.faseNormal() + Math.toRadians(tras ? -graus : graus);
                }
            }
            case 7 -> {
                if (d.tem(" emerg", " subir", " surface", " emerger")) c.prof = Math.max(0, c.prof - (valor != null ? valor.intValue() : 1));
                else c.prof = valor != null ? (int) Math.max(0, Math.min(valor, Reorganizacao.MAXIMA)) : Math.min(Reorganizacao.MAXIMA, c.prof + 1);
            }
            default -> {
                return;
            }
        }
        if (Math.abs(c.w) > 64) c.w = Math.signum(c.w) * 64;
        if (Math.abs(c.v) > 64) c.v = Math.signum(c.v) * 64;
        definir(e, c);
    }

    private static Coordenadas baseComPosto(Entity e) {
        Coordenadas c = new Coordenadas();
        c.posto = copiaDe(e).posto;
        return c;
    }

    private static Object valorMostrado(Coordenadas c, int dim) {
        return switch (dim) {
            case 10 -> "";
            case 4 -> c.fw();
            case 5 -> c.fv();
            case 6 -> Math.round(Math.toDegrees(c.faseNormal())) + "°";
            case 7 -> c.prof;
            default -> "";
        };
    }

    private static void efeito(Entity e, int dim) {
        if (!(e.level() instanceof ServerLevel nivel)) return;
        nivel.sendParticles(dim >= 8 ? ParticleTypes.END_ROD : ParticleTypes.REVERSE_PORTAL, e.getX(), e.getY() + e.getBbHeight() / 2,
                e.getZ(), 30, e.getBbWidth() / 2, e.getBbHeight() / 2, e.getBbWidth() / 2, 0.08);
        nivel.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.8F, 0.6F + dim * 0.1F);
    }

    /**
     * Teclas de atalho (Y/H = W, U/J = V, R = girar, G = mergulhar). Fora do mundo daquela dimensão, a tecla leva
     * você para ele; dentro, anda pelo eixo dele. Voltando além do começo do eixo (W, V ou profundidade 0), você
     * volta para o mundo comum.
     */
    public static void mover(ServerPlayer p, int dim, double delta) {
        if (!onipotente(p) && postoEfetivo(p) < dim) {
            Desejos.erro(p, "hiper_incompativel", dim);
            return;
        }
        int onde = Mundos.numero(p.level());
        if (onde != dim) {
            Mundos.ir(p, dim);
            p.displayClientMessage(descrever(p).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), true);
            return;
        }
        Coordenadas c = copiaDe(p);
        switch (dim) {
            case 4 -> {
                if (c.fw() == 0 && delta < 0) {
                    Mundos.voltar(p);
                    return;
                }
                c.w = Math.max(0, Math.min(64, c.fw() + delta));
            }
            case 5 -> {
                if (c.fv() == 0 && delta < 0) {
                    Mundos.voltar(p);
                    return;
                }
                c.v = Math.max(0, Math.min(64, c.fv() + delta));
            }
            case 6 -> c.fase = c.faseNormal() + Math.toRadians(45 * delta);
            case 7 -> {
                if (c.prof == 0 && delta < 0) {
                    Mundos.voltar(p);
                    return;
                }
                c.prof = (int) Math.max(0, Math.min(Reorganizacao.MAXIMA, c.prof + delta));
            }
            default -> {
                Mundos.ir(p, dim);
                return;
            }
        }
        definir(p, c);
        efeito(p, dim);
        p.displayClientMessage(descrever(p).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), true);
    }

    private static final String[] NOMES = {"0D •", "1D ─", "2D ▭", "3D", "4D", "5D", "6D", "7D", "8D ◇", "9D ∿", "10D ⚖", "11D ◎"};

    /** Onde a entidade está: o mundo da dimensão e os eixos dele. */
    public static MutableComponent descrever(Entity e) {
        return descrever(Mundos.dimensao(e), de(e));
    }

    public static MutableComponent descrever(int mundo, Coordenadas c) {
        if (mundo == 3 && (c == null || c.dimensaoOcupada() == 3)) return Desejos.msg("hiper_so_3d");
        StringBuilder sb = new StringBuilder(NOMES[Math.max(0, Math.min(11, mundo))]);
        if (c != null) {
            if (c.fw() != 0) sb.append("  W=").append(c.fw());
            if (c.fv() != 0) sb.append("  V=").append(c.fv());
            if (c.temFase()) sb.append("  ").append(Math.round(Math.toDegrees(c.faseNormal()))).append("°");
            if (c.prof != 0) sb.append("  ↓").append(c.prof);
        }
        if (mundo == 10) sb.append(Axiomas.SETAS[Axiomas.sentido]);
        return Component.literal("✧ " + sb);
    }

    /** "eleve o zumbi para a 5ª dimensão": dá ao corpo dele mais dimensões (aí ele aguenta existir lá). */
    private static void elevar(ServerPlayer p, Desejos.Pedido d, int dim) {
        Alvos.Resultado r = Alvos.escolher(p, semDimensao(d.texto()), false, d.idioma());
        if (r.vazio()) {
            Desejos.semAlvo(p, r);
            return;
        }
        boolean rebaixar = !d.ligar() || d.tem(" 3d", " rebaix", " tirar");
        int n = 0;
        for (Entity e : r.alvos()) {
            if (onipotente(e)) continue;
            Coordenadas c = copiaDe(e);
            c.posto = rebaixar ? 3 : Math.max(3, Math.min(11, dim));
            definir(e, c);
            efeito(e, c.posto);
            n++;
        }
        Desejos.ok(p, rebaixar ? "hiper_rebaixado" : "hiper_elevado", n, rebaixar ? 3 : dim);
    }

    /** "camadas": lista; "desativar a camada w 2", "ativar a camada w 2", "apagar a camada w 2". */
    private static void camadas(ServerPlayer p, Desejos.Pedido d) {
        ServerLevel nivel = p.serverLevel();
        Camadas c = Camadas.de(nivel);
        List<Double> nums = Desejos.valores(d.texto());
        Long chave = null;
        if (d.tem(" profund", " depth", " ↓") && !nums.isEmpty()) chave = Camadas.profundidade(nums.get(0).intValue());
        else if (!nums.isEmpty()) chave = Camadas.fatia(nums.get(0).intValue(), nums.size() > 1 ? nums.get(1).intValue() : 0);
        else if (!copiaDe(p).naFatiaBase()) chave = copiaDe(p).chaveFatia();
        boolean apagar = d.tem(" apag", " limp", " erase", " clear", " borr");
        boolean desativar = d.tem(" desativ", " deslig", " disable", " desactiv");
        boolean ativar = d.tem(" ativ", " lig", " enable", " activ") && !desativar;
        if (chave != null && (apagar || desativar || ativar)) {
            if (apagar) c.camadas.remove(chave.longValue());
            else if (desativar) c.inativas.add(chave.longValue());
            else c.inativas.remove(chave.longValue());
            c.setDirty();
            for (ServerPlayer outro : nivel.players()) sincronizarTudo(outro);
            Desejos.ok(p, apagar ? "camada_apagada" : (desativar ? "camada_desativada" : "camada_ativada"), Camadas.nome(chave));
            return;
        }
        if (c.camadas.isEmpty()) {
            Desejos.ok(p, "camadas_nenhuma");
            return;
        }
        Desejos.responder(p, Desejos.msg("camadas_titulo").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
        for (Long2ObjectMap.Entry<Long2ObjectOpenHashMap<BlockState>> e : c.camadas.long2ObjectEntrySet()) {
            boolean ativa = !c.inativas.contains(e.getLongKey());
            Desejos.responder(p, Component.literal(" • " + Camadas.nome(e.getLongKey()) + ": " + e.getValue().size() + " ")
                    .append(Desejos.msg(ativa ? "camada_ativa" : "camada_inativa"))
                    .withStyle(ativa ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY));
        }
        Desejos.responder(p, Desejos.msg("camadas_dica").withStyle(ChatFormatting.GRAY));
    }

    /** Para o tick de outros: as entidades rastreadas agora. */
    public static int quantasForaDas3() {
        return RASTREADAS.size();
    }

    public static void esquecer() {
        PASSADO.clear();
        REPLAY.clear();
        RASTREADAS.clear();
    }
}
