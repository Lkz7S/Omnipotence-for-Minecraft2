package com.onipotencia;

import com.onipotencia.network.AxiomasPayload;
import com.onipotencia.network.ClienteComandoPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A 10ª dimensão: a dos axiomas. Aqui o Onipotente não muda blocos nem representações: muda as REGRAS que dizem o que
 * é um bloco e como a física funciona. O mundo parece o mesmo, mas quem está na 10ª dimensão vive sob outras leis:
 *
 * - existência: "a madeira não existe", "minérios não existem", "a água não existe" (somem para quem está aqui:
 *   não aparecem e não seguram ninguém);
 * - gravidade em 10 sentidos: baixo, cima, norte, sul, leste, oeste, ana e kata (cai pelas fatias da 4ª dimensão),
 *   dentro e fora (cai pela esfera da 7ª);
 * - tempo não linear (engasga, volta alguns segundos, o céu anda para frente e para trás);
 * - matéria que não colide (só o chão, no sentido da gravidade, segura);
 * - a luz não existe; o dano cura (causalidade invertida).
 *
 * Fica salvo no mundo (SavedData) e é mandado para os jogadores.
 */
public final class Axiomas {
    private Axiomas() {}

    public static final int TEMPO_NAO_LINEAR = 1, MATERIA_NAO_COLIDE = 2, LUZ_NAO_EXISTE = 4, DANO_CURA = 8;
    public static final int BAIXO = 0, CIMA = 1, NORTE = 2, SUL = 3, LESTE = 4, OESTE = 5, ANA = 6, KATA = 7, DENTRO = 8, FORA = 9;
    public static final String[] SENTIDOS = {"baixo", "cima", "norte", "sul", "leste", "oeste", "ana", "kata", "dentro", "fora"};
    /** Como o sentido da gravidade aparece na tela. */
    public static final String[] SETAS = {"↓", "↑", "→N", "→S", "→L", "→O", "→ana", "→kata", "→dentro", "→fora"};

    public static volatile int bits = 0;
    public static volatile int sentido = BAIXO;
    private static volatile List<String> naoExistem = List.of();
    private static volatile List<TagKey<Block>> tagsQueSomem = List.of();
    private static volatile List<Block> blocosQueSomem = List.of();
    private static volatile boolean liquidosSomem = false;
    private static final Map<BlockState, Boolean> EXISTE = new ConcurrentHashMap<>();

    /** No cliente: o jogador deste computador está na 10ª dimensão e algo deixou de existir (o mixin de Level usa). */
    public static boolean blocosSomemNoCliente = false;
    /** No cliente: o tempo do céu não é linear para quem está aqui. */
    public static boolean tempoTortoNoCliente = false;
    /** O próprio jogo está trocando um bloco na 10ª dimensão (aí ele vê o bloco de verdade). Um por lado (cada um numa thread). */
    public static int escrevendoCliente = 0, escrevendoServidor = 0;

    /** Tempo não linear no céu: a hora vai para frente e volta, em ondas. */
    public static long tempoTorto(long t, long jogo) {
        double onda = Math.sin(jogo * 0.011) * 2600 + Math.sin(jogo * 0.067) * 700 + Math.sin(jogo * 0.0023) * 5200;
        return t + (long) onda;
    }

    public static boolean tem(int b) {
        return (bits & b) != 0;
    }

    public static boolean materiaNaoColide() {
        return tem(MATERIA_NAO_COLIDE);
    }

    public static boolean temExistencia() {
        return !naoExistem.isEmpty();
    }

    // =====================================================================
    // Existência
    // =====================================================================

    public static boolean existe(BlockState s) {
        if (naoExistem.isEmpty() || s.isAir()) return true;
        Boolean b = EXISTE.get(s);
        if (b != null) return b;
        boolean r = true;
        if (liquidosSomem && s.getBlock() instanceof LiquidBlock) r = false;
        if (r) for (Block bl : blocosQueSomem) if (s.getBlock() == bl) {
            r = false;
            break;
        }
        if (r) for (TagKey<Block> t : tagsQueSomem) if (s.is(t)) {
            r = false;
            break;
        }
        if (EXISTE.size() < 50_000) EXISTE.put(s, r);
        return r;
    }

    private static void compilar(List<String> lista) {
        List<TagKey<Block>> tags = new ArrayList<>();
        List<Block> blocos = new ArrayList<>();
        boolean liq = false;
        for (String e : lista) {
            if (e.equals("@liquidos")) liq = true;
            else if (e.startsWith("#")) {
                ResourceLocation rl = ResourceLocation.tryParse(e.substring(1));
                if (rl != null) tags.add(TagKey.create(Registries.BLOCK, rl));
            } else {
                Block b = Camadas.blocoDe(ResourceLocation.tryParse(e));
                if (b != null) blocos.add(b);
            }
        }
        tagsQueSomem = tags;
        blocosQueSomem = blocos;
        liquidosSomem = liq;
        naoExistem = List.copyOf(lista);
        EXISTE.clear();
        if (!lista.isEmpty() || bits != 0 || sentido != BAIXO) Hiperespaco.ATIVO = true;
    }

    // =====================================================================
    // Gravidade em 10 sentidos (mixin em Entity#getGravity e Entity#tick)
    // =====================================================================

    public static double gravidade(Entity e, double g) {
        int s = sentido;
        if (s == CIMA) return -Math.abs(g);
        if (s >= NORTE && s <= OESTE) return 0;
        return g;
    }

    private static Vec3 vetor(int s) {
        return switch (s) {
            case CIMA -> new Vec3(0, 1, 0);
            case NORTE -> new Vec3(0, 0, -1);
            case SUL -> new Vec3(0, 0, 1);
            case LESTE -> new Vec3(1, 0, 0);
            case OESTE -> new Vec3(-1, 0, 0);
            default -> new Vec3(0, -1, 0);
        };
    }

    /** Para onde a gravidade puxa agora (para a câmera do cliente girar junto). */
    public static Vec3 vetorAtual() {
        return vetor(sentido);
    }

    /** O bloco é o "chão" no sentido da gravidade (o único que segura quando a matéria não colide)? */
    public static boolean ehChao(Entity e, BlockPos pos) {
        AABB b = e.getBoundingBox();
        return switch (sentido) {
            case CIMA -> pos.getY() >= Math.ceil(b.maxY - 0.001);
            case NORTE -> pos.getZ() < Math.floor(b.minZ + 0.001);
            case SUL -> pos.getZ() >= Math.ceil(b.maxZ - 0.001);
            case LESTE -> pos.getX() >= Math.ceil(b.maxX - 0.001);
            case OESTE -> pos.getX() < Math.floor(b.minX + 0.001);
            default -> pos.getY() < Math.floor(b.minY + 0.001);
        };
    }

    /** Chamado pelo mixin no fim de Entity#tick (no cliente, só para o seu jogador; no servidor, para o resto). */
    public static void aposTick(Entity e) {
        Coordenadas co = Hiperespaco.de(e);
        if (!Mundos.ehDez(e.level()) && (co == null || !co.dez)) return;
        boolean cliente = e.level().isClientSide();
        int s = sentido;
        if (s >= NORTE && s <= OESTE) {
            boolean move = cliente ? Hiperespaco.cliente.ehLocal(e) : !(e instanceof Player);
            if (move && !e.isNoGravity()) {
                e.setDeltaMovement(e.getDeltaMovement().add(vetor(s).scale(0.08)));
                e.resetFallDistance();
            }
        }
        if (cliente || !(e instanceof LivingEntity v)) return;
        if (tem(TEMPO_NAO_LINEAR) && co != null) tempo(v, co);
        if (tem(LUZ_NAO_EXISTE) && v instanceof Player && v.tickCount % 40 == 0) {
            v.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0, true, false, false));
        }
        // ana/kata/dentro/fora: cai através das dimensões de cima
        if (s >= ANA && v.tickCount % 60 == 0) {
            if (co == null) co = new Coordenadas();
            Coordenadas n = co.copia();
            switch (s) {
                case ANA -> n.w = Math.min(64, n.fw() + 1);
                case KATA -> n.w = Math.max(-64, n.fw() - 1);
                case DENTRO -> n.prof = Math.min(Reorganizacao.MAXIMA, n.prof + 1);
                default -> n.prof = Math.max(0, n.prof - 1);
            }
            if (n.fw() != co.fw() || n.prof != co.prof) Hiperespaco.definir(v, n);
        }
    }

    /** Tempo não linear: às vezes a entidade volta para onde estava 2 segundos atrás. */
    private static void tempo(LivingEntity v, Coordenadas co) {
        if (co.rastro == null) co.rastro = new double[60 * 3];
        int i = co.rastroIndice % 60;
        co.rastro[i * 3] = v.getX();
        co.rastro[i * 3 + 1] = v.getY();
        co.rastro[i * 3 + 2] = v.getZ();
        co.rastroIndice++;
        if (co.rastroIndice < 60 || v.tickCount % 80 != 0 || v.getRandom().nextFloat() > 0.35F) return;
        int j = (co.rastroIndice - 40 + 6000) % 60;
        double x = co.rastro[j * 3], y = co.rastro[j * 3 + 1], z = co.rastro[j * 3 + 2];
        if (!(v.level() instanceof ServerLevel nivel)) return;
        nivel.sendParticles(ParticleTypes.REVERSE_PORTAL, v.getX(), v.getY() + 1, v.getZ(), 25, 0.3, 0.6, 0.3, 0.05);
        if (v instanceof ServerPlayer p) {
            p.teleportTo(x, y, z);
            p.displayClientMessage(Desejos.msg("dez_tempo_voltou").withStyle(ChatFormatting.DARK_RED), true);
        } else {
            v.teleportTo(x, y, z);
        }
        nivel.playSound(null, x, y, z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.NEUTRAL, 0.6F, 0.4F);
    }

    /** Tempo não linear: as criaturas engasgam (alguns ticks não acontecem). */
    @SubscribeEvent
    public static void aoTickEntidade(EntityTickEvent.Pre event) {
        if (!tem(TEMPO_NAO_LINEAR)) return;
        Entity e = event.getEntity();
        if (!(e instanceof Mob) || e.level().isClientSide()) return;
        Coordenadas co = Hiperespaco.de(e);
        if ((Mundos.ehDez(e.level()) || (co != null && co.dez)) && e.getRandom().nextFloat() < 0.2F) event.setCanceled(true);
    }

    /** Causalidade invertida: o dano cura. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void aoSerFerido(LivingIncomingDamageEvent event) {
        if (!tem(DANO_CURA)) return;
        LivingEntity v = event.getEntity();
        Coordenadas co = Hiperespaco.de(v);
        if (!Mundos.ehDez(v.level()) && (co == null || !co.dez)) return;
        event.setCanceled(true);
        v.heal(event.getAmount());
        if (v.level() instanceof ServerLevel nivel) {
            nivel.sendParticles(ParticleTypes.HEART, v.getX(), v.getY() + v.getBbHeight(), v.getZ(), 3, 0.3, 0.2, 0.3, 0.02);
        }
    }

    // =====================================================================
    // Salvo no mundo
    // =====================================================================

    public static final class Dados extends SavedData {
        public static final SavedData.Factory<Dados> FABRICA = new SavedData.Factory<>(Dados::new, Dados::carregar, null);
        int bits;
        int sentido;
        final List<String> naoExistem = new ArrayList<>();

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registros) {
            tag.putInt("bits", bits);
            tag.putInt("sentido", sentido);
            ListTag l = new ListTag();
            for (String s : naoExistem) l.add(StringTag.valueOf(s));
            tag.put("nao_existem", l);
            return tag;
        }

        public static Dados carregar(CompoundTag tag, HolderLookup.Provider registros) {
            Dados d = new Dados();
            d.bits = tag.getInt("bits");
            d.sentido = Math.max(0, Math.min(9, tag.getInt("sentido")));
            ListTag l = tag.getList("nao_existem", Tag.TAG_STRING);
            for (int i = 0; i < l.size(); i++) d.naoExistem.add(l.getString(i));
            return d;
        }
    }

    private static Dados dados;

    private static Dados dados(MinecraftServer server) {
        if (dados == null) dados = server.overworld().getDataStorage().computeIfAbsent(Dados.FABRICA, "onipotencia_axiomas");
        return dados;
    }

    @SubscribeEvent
    public static void aoIniciar(ServerStartedEvent event) {
        dados = null;
        aplicar(dados(event.getServer()));
    }

    @SubscribeEvent
    public static void aoParar(ServerStoppedEvent event) {
        esquecer();
    }

    public static void esquecer() {
        dados = null;
        bits = 0;
        sentido = BAIXO;
        compilar(List.of());
        blocosSomemNoCliente = false;
        tempoTortoNoCliente = false;
    }

    private static void aplicar(Dados d) {
        bits = d.bits;
        sentido = d.sentido;
        compilar(d.naoExistem);
    }

    private static void mudou(MinecraftServer server) {
        Dados d = dados(server);
        d.setDirty();
        aplicar(d);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) sincronizar(p);
    }

    public static void sincronizar(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, new AxiomasPayload(bits, sentido, String.join("\n", naoExistem)));
    }

    /** No cliente: chegou o pacote. */
    public static void receber(AxiomasPayload a) {
        bits = a.bits();
        sentido = a.sentido();
        compilar(a.naoExistem().isEmpty() ? List.of() : List.of(a.naoExistem().split("\n")));
    }

    // =====================================================================
    // Pedidos
    // =====================================================================

    private static final Pattern NAO_EXISTE = Pattern.compile(
            "(.+?)\\s+(?:nao existe|nao existem|nao existira|nao existirao|deixa de existir|deixam de existir|deixe de existir|"
                    + "deixem de existir|doesnt exist|dont exist|does not exist|do not exist|no longer exists?|ceases? to exist|"
                    + "no existe|no existen|deja de existir|dejan de existir)");
    private static final Pattern EXISTE_DE_NOVO = Pattern.compile(
            "(.+?)\\s+(?:existe de novo|existem de novo|volta a existir|voltam a existir|existe|existem|exists again|exist again|"
                    + "exists|exist|existe otra vez|vuelve a existir|vuelven a existir)\\b");

    /** O que a palavra quer dizer: uma categoria (tag) ou um bloco. null = não entendi. */
    private static List<String> categoria(String t, Desejos.Idioma id) {
        String s = " " + t.trim() + " ";
        List<String> r = new ArrayList<>();
        if (s.contains(" madeira") || s.contains(" wood") || s.contains(" madera") || s.contains(" tronco") || s.contains(" log")) {
            r.add("#" + BlockTags.LOGS.location());
            r.add("#" + BlockTags.PLANKS.location());
        }
        if (s.contains(" pedra") || s.contains(" stone") || s.contains(" piedra") || s.contains(" rocha") || s.contains(" rock")) {
            r.add("#" + BlockTags.BASE_STONE_OVERWORLD.location());
            r.add("#" + BlockTags.BASE_STONE_NETHER.location());
        }
        if (s.contains(" terra ") || s.contains(" dirt") || s.contains(" tierra") || s.contains(" grama") || s.contains(" grass")) {
            r.add("#" + BlockTags.DIRT.location());
        }
        if (s.contains(" areia") || s.contains(" sand") || s.contains(" arena")) r.add("#" + BlockTags.SAND.location());
        if (s.contains(" folha") || s.contains(" leaves") || s.contains(" hojas")) r.add("#" + BlockTags.LEAVES.location());
        if (s.contains(" flor") || s.contains(" flower")) r.add("#" + BlockTags.FLOWERS.location());
        if (s.contains(" planta") || s.contains(" plant")) {
            r.add("#" + BlockTags.FLOWERS.location());
            r.add("#" + BlockTags.SAPLINGS.location());
            r.add("#" + BlockTags.CROPS.location());
            r.add("#" + BlockTags.LEAVES.location());
        }
        if (s.contains(" minerio") || s.contains(" minerios") || s.contains(" ore") || s.contains(" mineral")) r.add("#" + Tags.Blocks.ORES.location());
        if (s.contains(" vidro") || s.contains(" glass") || s.contains(" vidrio")) r.add("#" + Tags.Blocks.GLASS_BLOCKS.location());
        if (s.contains(" la ") || s.contains(" wool") || s.contains(" lana")) r.add("#" + BlockTags.WOOL.location());
        if (s.contains(" agua") || s.contains(" water") || s.contains(" liquido") || s.contains(" liquid") || s.contains(" lava")) r.add("@liquidos");
        if (!r.isEmpty()) return r;
        Block b = Alvos.blocoCitado(t, id);
        if (b != null) return List.of(BuiltInRegistries.BLOCK.getKey(b).toString());
        return null;
    }

    /** Tira o começo da frase que não é o bloco ("na décima dimensão, a madeira" -> "madeira"). */
    private static String limparSujeito(String s) {
        String t = " " + s.trim() + " ";
        for (String w : new String[]{" axiomas ", " axioma ", " axioms ", " axiom ", " decima dimensao ", " tenth dimension ",
                " decima dimension ", " 10 dimensao ", " 10a dimensao ", " 10d ", " que ", " that ", " agora ", " now ", " ahora ",
                " mais ", " anymore ", " ya ", " a partir de agora "}) t = t.replace(w, " ");
        return t.trim();
    }

    private static int sentidoDaFrase(Desejos.Pedido d) {
        if (d.tem(" invert", " cima", " up ", " upward", " arriba", " para o ceu", " sky")) return CIMA;
        if (d.tem(" norte", " north")) return NORTE;
        if (d.tem(" sul", " south", " sur ")) return SUL;
        if (d.tem(" leste", " east", " este ")) return LESTE;
        if (d.tem(" oeste", " west")) return OESTE;
        if (d.tem(" ana")) return ANA;
        if (d.tem(" kata")) return KATA;
        if (d.tem(" dentro", " inward", " adentro")) return DENTRO;
        if (d.tem(" fora", " outward", " afuera")) return FORA;
        return BAIXO;
    }

    public static void comando(ServerPlayer p, Desejos.Pedido d) {
        MinecraftServer server = p.serverLevel().getServer();
        if (d.tem(" hot swap", " hotswap", " recarregar a realidade", " recarregar o jogo", " recarregue", " reload reality",
                " recargar la realidad", " recarregar tudo")) {
            hotSwap(p);
            return;
        }
        Dados dd = dados(server);
        int antesBits = dd.bits, antesSentido = dd.sentido;
        int antesExist = dd.naoExistem.size();
        boolean feito = false;
        if (d.tem(" axiomas normais", " revogar axiomas", " revogue os axiomas", " reset axioms", " axiomas originais",
                " axiomas de sempre", " axiomas normales")) {
            dd.bits = 0;
            dd.sentido = BAIXO;
            dd.naoExistem.clear();
            mudou(server);
            Desejos.ok(p, "dez_normais");
            return;
        }
        String t = " " + d.texto() + " ";
        if (d.tem(" gravidade", " gravity", " gravedad", " cair ", " cai ", " fall", " caer ", " caiga")) {
            dd.sentido = sentidoDaFrase(d);
            feito = true;
        }
        if (d.tem(" tempo", " time", " tiempo")) {
            boolean naoLinear = d.tem(" nao linear", " nao e linear", " nonlinear", " non linear", " not linear", " no lineal",
                    " no es lineal", " torto", " quebrado");
            dd.bits = naoLinear ? dd.bits | TEMPO_NAO_LINEAR : dd.bits & ~TEMPO_NAO_LINEAR;
            feito = true;
        }
        if (d.tem(" materia", " matter")) {
            boolean nao = d.tem(" nao colide", " sem colisao", " doesnt collide", " does not collide", " no colisiona", " no choca", " nao toca");
            dd.bits = nao ? dd.bits | MATERIA_NAO_COLIDE : dd.bits & ~MATERIA_NAO_COLIDE;
            feito = true;
        }
        if (d.tem(" luz ", " light", " luz")) {
            boolean nao = d.tem(" nao existe", " doesnt exist", " no existe", " sem luz", " no light");
            dd.bits = nao ? dd.bits | LUZ_NAO_EXISTE : dd.bits & ~LUZ_NAO_EXISTE;
            feito = true;
        }
        if (d.tem(" dano cura", " causalidade", " damage heals", " dano sana", " el dano cura", " causality")) {
            boolean normal = d.tem(" normal", " nao cura", " dano machuca", " damage hurts");
            dd.bits = normal ? dd.bits & ~DANO_CURA : dd.bits | DANO_CURA;
            feito = true;
        }
        // existência: cada pedaço da frase ("a água não existe, e a madeira volta a existir")
        for (String pedaco : t.trim().split(",|;| e (?=a |o |os |as )| and (?=the )| y (?=el |la |los |las )")) {
            String c = " " + pedaco.trim() + " ";
            if (c.contains(" luz ") || c.contains(" light ") || c.contains(" gravid") || c.contains(" gravit") || c.contains(" tempo ")
                    || c.contains(" time ") || c.contains(" materia ") || c.contains(" matter ")) continue;
            Matcher m = NAO_EXISTE.matcher(c.trim());
            if (m.find()) {
                List<String> cat = categoria(limparSujeito(m.group(1)), d.idioma());
                if (cat == null) {
                    Desejos.erro(p, "dez_o_que", m.group(1).trim());
                    return;
                }
                for (String s : cat) if (!dd.naoExistem.contains(s)) dd.naoExistem.add(s);
                feito = true;
                continue;
            }
            Matcher m2 = EXISTE_DE_NOVO.matcher(c.trim());
            if (m2.find()) {
                List<String> cat = categoria(limparSujeito(m2.group(1)), d.idioma());
                if (cat != null) {
                    dd.naoExistem.removeAll(cat);
                    feito = true;
                }
            }
        }
        if (!feito) {
            Desejos.ok(p, "dez_lista", listar(dd));
            Desejos.responder(p, Desejos.msg("dez_dica").withStyle(ChatFormatting.GRAY));
            return;
        }
        mudou(server);
        Desejos.ok(p, "dez_mudou", listar(dd));
        Coordenadas co = Hiperespaco.copiaDe(p);
        if (!Mundos.ehDez(p.level())) Desejos.responder(p, Desejos.msg("dez_entre").withStyle(ChatFormatting.GRAY));
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, SoundSource.PLAYERS, 1.0F, 0.5F);
        if (antesBits == dd.bits && antesSentido == dd.sentido && antesExist == dd.naoExistem.size()) {
            Desejos.responder(p, Desejos.msg("dez_igual").withStyle(ChatFormatting.GRAY));
        }
    }

    private static MutableComponent listar(Dados d) {
        MutableComponent c = Component.empty();
        c.append(Desejos.msg("dez_gravidade", Desejos.msg("dez_sentido_" + SENTIDOS[d.sentido])));
        if ((d.bits & TEMPO_NAO_LINEAR) != 0) c.append(" · ").append(Desejos.msg("dez_tempo"));
        if ((d.bits & MATERIA_NAO_COLIDE) != 0) c.append(" · ").append(Desejos.msg("dez_materia"));
        if ((d.bits & LUZ_NAO_EXISTE) != 0) c.append(" · ").append(Desejos.msg("dez_luz"));
        if ((d.bits & DANO_CURA) != 0) c.append(" · ").append(Desejos.msg("dez_dano"));
        for (String s : d.naoExistem) c.append(" · ").append(Desejos.msg("dez_nao_existe", s.replace("@liquidos", "água/lava")));
        return c;
    }

    // =====================================================================
    // Hot-swap: recarrega o jogo (dados, receitas, tags, texturas) sem sair do mundo
    // =====================================================================

    public static void hotSwap(ServerPlayer p) {
        MinecraftServer server = p.serverLevel().getServer();
        Desejos.ok(p, "hotswap_comecou");
        server.getPackRepository().reload();
        server.reloadResources(server.getPackRepository().getSelectedIds()).handle((v, erro) -> {
            server.execute(() -> {
                Reorganizacao.limpar();
                EXISTE.clear();
                for (ServerPlayer pl : server.getPlayerList().getPlayers()) {
                    Hiperespaco.sincronizarTudo(pl);
                    sincronizar(pl);
                    PacketDistributor.sendToPlayer(pl, new ClienteComandoPayload("recarregar", ""));
                }
                if (erro != null) Desejos.erro(p, "hotswap_erro", String.valueOf(erro.getMessage()));
                else Desejos.ok(p, "hotswap_feito");
            });
            return null;
        });
    }
}
