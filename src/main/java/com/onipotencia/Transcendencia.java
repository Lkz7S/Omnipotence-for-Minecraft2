package com.onipotencia;

import com.onipotencia.entity.Corpo;
import com.onipotencia.network.TranscendenciaPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Transcendência: em vez de números (vida = 100, dano = 500), a criatura passa a ter ESTADOS e LEIS próprias.
 *
 * Os mixins (pasta mixin) leem estes bits direto de um campo da criatura e mudam o próprio jogo:
 * getHealth(), isAlive(), isDeadOrDying(), hurt(), die(), tickEffects(), isPushable(), isPickable()...
 * Assim nenhum outro mod que leia "getHealth()" entende o que ela é. Só criaturas marcadas são afetadas.
 * Tudo é salvo no NBT da criatura e sincronizado com os clientes.
 */
public final class Transcendencia {
    private Transcendencia() {}

    // ---- As leis (bits) ----
    public static final int DANO = 1;              // dano ignorado
    public static final int REFLEXO = 1 << 1;      // o dano volta para quem causou
    public static final int ADAPTACAO = 1 << 2;    // transcende cada ataque com o tempo (e depois devolve)
    public static final int MORTE = 1 << 3;        // não morre nem com 0 corações (sem tela de morte)
    public static final int EVENTOS = 1 << 4;      // fora dos eventos: nada que o jogo/mods mandam sobre ela vale
    public static final int COLISAO = 1 << 5;      // intangível: nada a toca, empurra ou acerta; atravessa paredes
    public static final int TEMPO = 1 << 6;        // fora do tempo: efeitos, fogo, fome, ar e congelamento não passam
    public static final int DIMENSAO = 1 << 7;     // dimensão nativa; a morte do corpo só desfaz o avatar
    public static final int GRAVIDADE = 1 << 8;    // decreto: sem gravidade
    public static final int FOGO = 1 << 9;         // decreto: fogo ignorado
    public static final int EFEITOS = 1 << 10;     // decreto: efeitos ruins ignorados
    public static final int EMPURRAO = 1 << 11;    // decreto: empurrão ignorado
    public static final int INVISIVEL = 1 << 12;   // decreto: nenhuma criatura consegue mirar nela
    public static final int INDESTRUTIVEL = 1 << 13; // estado: a vida é "INDESTRUTÍVEL" (sempre cheia, nada a fere)
    public static final int INCLASSIFICAVEL = 1 << 14; // estado: a vida não é um número (getHealth() = NaN)
    public static final int ANIQUILADOR = 1 << 15; // estado de ataque: todo golpe é o Infinito Absoluto
    public static final int SERVIDOR = 1 << 16;    // acima do servidor: kick, ban, ban-ip, whitelist e comandos de outros não a alcançam

    /** "Transcender tudo": tudo menos o ataque (aniquilador), a gravidade e a dimensão (esses se pedem à parte). */
    public static final int TODAS = DANO | REFLEXO | ADAPTACAO | MORTE | EVENTOS | COLISAO | TEMPO | FOGO | EFEITOS | EMPURRAO
            | INVISIVEL | INCLASSIFICAVEL | SERVIDOR;

    /** As regras que os decretos ligam. */
    public static final int DECRETOS = DANO | REFLEXO | GRAVIDADE | FOGO | EFEITOS | EMPURRAO | INVISIVEL;

    private static final int[] BITS = {DANO, REFLEXO, ADAPTACAO, MORTE, EVENTOS, COLISAO, TEMPO, DIMENSAO, GRAVIDADE, FOGO,
            EFEITOS, EMPURRAO, INVISIVEL, INDESTRUTIVEL, INCLASSIFICAVEL, ANIQUILADOR, SERVIDOR};
    private static final String[] CHAVES = {"dano", "reflexo", "adaptacao", "morte", "eventos", "colisao", "tempo", "dimensao",
            "gravidade", "fogo", "efeitos", "empurrao", "invisivel", "indestrutivel", "inclassificavel", "aniquilador", "servidor"};

    /** A dimensão nativa do Onipotente (vazia, o tempo não passa). */
    public static final ResourceKey<Level> ALEM = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "alem"));

    // =====================================================================
    // Leitura e escrita
    // =====================================================================

    public static int leis(Object o) {
        if (Fim.marcado(o)) return 0; // o Fim atravessa a transcendência: para ele, ela não tem lei nenhuma
        if (o instanceof Transcendivel t) return t.onipotencia$leis();
        // reserva, se o mixin não entrou: lê o que está salvo (só no servidor)
        try {
            if (o instanceof LivingEntity e && !e.level().isClientSide() && e.hasData(ModAttachments.LEIS.get())) {
                return e.getData(ModAttachments.LEIS);
            }
        } catch (Throwable ignored) {
            // nada
        }
        return 0;
    }

    public static boolean tem(Object o, int bits) {
        return (leis(o) & bits) != 0;
    }

    public static boolean tem(int leis, int bits) {
        return (leis & bits) != 0;
    }

    /** "if (isTranscendente(entidade)) return;": quem está fora dos eventos ou é intangível não é tocado pelos poderes. */
    public static boolean transcendente(Object o) {
        return tem(o, EVENTOS | COLISAO);
    }

    public static boolean naoMorre(int leis) {
        return tem(leis, MORTE | INDESTRUTIVEL | INCLASSIFICAVEL | DIMENSAO);
    }

    /** Define as leis (servidor): campo, NBT (attachment) e todos os clientes que veem a criatura. */
    public static void definir(LivingEntity e, int leis) {
        int antes = leis(e);
        if (e instanceof Transcendivel t) t.onipotencia$definirLeis(leis);
        e.setData(ModAttachments.LEIS, leis);
        if (tem(antes, GRAVIDADE) && !tem(leis, GRAVIDADE)) e.setNoGravity(false);
        if (tem(antes, INCLASSIFICAVEL | INDESTRUTIVEL) && !tem(leis, INCLASSIFICAVEL | INDESTRUTIVEL)) {
            float v = e.getHealth();
            if (Float.isNaN(v) || v <= 0) e.setHealth(e.getMaxHealth());
        }
        if (!e.level().isClientSide()) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(e, new TranscendenciaPayload(e.getId(), leis));
            if (e instanceof ServerPlayer sp) {
                Poderes.sincronizarCliente(sp);
                ServidorTranscendido.atualizar(sp, tem(leis, SERVIDOR));
            }
        }
    }

    public static MutableComponent nomes(int leis) {
        MutableComponent c = Component.empty();
        boolean primeiro = true;
        for (int i = 0; i < BITS.length; i++) {
            if (!tem(leis, BITS[i])) continue;
            if (!primeiro) c.append(Component.literal(" · "));
            c.append(Desejos.msg("lei_" + CHAVES[i]));
            primeiro = false;
        }
        return primeiro ? Desejos.msg("lei_nenhuma") : c;
    }

    // =====================================================================
    // Chamado pelos mixins (precisa ser rápido e nunca dar erro)
    // =====================================================================

    /** getHealth(): a vida pelo estado, não pelo número. null = o número normal. */
    public static Float vidaPorEstado(LivingEntity e, int leis) {
        if (tem(leis, INCLASSIFICAVEL)) return Float.NaN;
        if (tem(leis, INDESTRUTIVEL)) return e.getMaxHealth();
        return null;
    }

    private static int profundidade = 0;

    /** hurt(): true = este dano não acontece. */
    public static boolean bloquearDano(LivingEntity e, int leis, DamageSource f, float dano) {
        try {
            if (e.level().isClientSide()) return false;
            if (e.level().dimension() == ALEM) return true; // na dimensão nativa nada afeta
            if (tem(leis, INDESTRUTIVEL | INCLASSIFICAVEL | DANO | EVENTOS)) {
                if (tem(leis, REFLEXO)) refletir(e, f, dano);
                return true;
            }
            if (tem(leis, TEMPO) && continuo(f)) return true;
            if (tem(leis, FOGO) && f.is(DamageTypeTags.IS_FIRE)) return true;
            if (tem(leis, COLISAO) && f.getDirectEntity() != null && f.getDirectEntity() != e) return true; // ninguém a toca
            if (tem(leis, REFLEXO) && f.getEntity() != null && f.getEntity() != e) {
                refletir(e, f, dano);
                return true;
            }
            if (tem(leis, ADAPTACAO) && adaptacao(e, chave(f)) >= 1.0F) {
                refletir(e, f, dano);
                return true;
            }
        } catch (Throwable ignored) {
            // nunca derrubar o jogo por causa disto
        }
        return false;
    }

    /** Dano que depende do tempo passar (fogo, veneno, wither, fome, afogar, congelar, sufocar). */
    private static boolean continuo(DamageSource f) {
        return f.is(DamageTypes.ON_FIRE) || f.is(DamageTypes.IN_FIRE) || f.is(DamageTypes.STARVE) || f.is(DamageTypes.DROWN)
                || f.is(DamageTypes.FREEZE) || f.is(DamageTypes.WITHER) || f.is(DamageTypes.MAGIC) || f.is(DamageTypes.IN_WALL)
                || f.is(DamageTypes.CRAMMING) || f.is(DamageTypes.DRY_OUT);
    }

    /** O dano volta para quem causou (espinhos: "morreu tentando ferir X"). */
    private static void refletir(LivingEntity e, DamageSource f, float dano) {
        Entity quem = f.getEntity();
        if (quem == null || quem == e || profundidade > 2 || dano <= 0) return;
        profundidade++;
        try {
            quem.invulnerableTime = 0;
            quem.hurt(e.damageSources().thorns(e), dano);
            if (e.level() instanceof ServerLevel nivel) {
                nivel.sendParticles(ParticleTypes.REVERSE_PORTAL, quem.getX(), quem.getY() + quem.getBbHeight() / 2, quem.getZ(),
                        12, 0.3, 0.4, 0.3, 0.05);
            }
        } finally {
            profundidade--;
        }
    }

    /** die(): true = não morre. Com a dimensão nativa, quem "morre" é só o avatar, e você se manifesta de novo. */
    public static boolean bloquearMorte(LivingEntity e) {
        int l = leis(e);
        if (!naoMorre(l) || e.level().isClientSide()) return false;
        if (tem(l, DIMENSAO) && !tem(l, MORTE | INDESTRUTIVEL | INCLASSIFICAVEL)) manifestar(e);
        return true;
    }

    private static void manifestar(LivingEntity e) {
        e.setHealth(e.getMaxHealth());
        e.clearFire();
        e.removeAllEffects();
        if (e.level() instanceof ServerLevel nivel) {
            nivel.sendParticles(ParticleTypes.REVERSE_PORTAL, e.getX(), e.getY() + 1, e.getZ(), 80, 0.4, 0.9, 0.4, 0.1);
            nivel.sendParticles(ParticleTypes.END_ROD, e.getX(), e.getY() + 1, e.getZ(), 40, 0.3, 0.8, 0.3, 0.05);
            nivel.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.0F, 0.6F);
        }
        if (e instanceof ServerPlayer p) p.displayClientMessage(Desejos.msg("avatar_desfeito").withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }

    // =====================================================================
    // Adaptação ("transcender ataques"): cada golpe ensina; no fim ele não faz mais efeito e volta para quem bateu
    // =====================================================================

    public static String chave(DamageSource f) {
        String tipo = f.typeHolder().unwrapKey().map(k -> k.location().toString()).orElse("?");
        Entity quem = f.getEntity();
        return quem == null ? tipo : tipo + "|" + EntityType.getKey(quem.getType());
    }

    public static float adaptacao(LivingEntity e, String chave) {
        CompoundTag t = e.getData(ModAttachments.ADAPTACOES);
        return t.contains(chave) ? t.getFloat(chave) : 0.0F;
    }

    private static Component nomeDoAtaque(DamageSource f) {
        Entity quem = f.getEntity();
        String tipo = f.typeHolder().unwrapKey().map(k -> k.location().getPath()).orElse("?");
        return quem != null ? Desejos.msg("ataque_de", quem.getType().getDescription(), tipo) : Component.literal(tipo);
    }

    // =====================================================================
    // Eventos (o que não passa pelos mixins, e reserva caso algum mixin não tenha entrado)
    // =====================================================================

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void aoSerFerido(LivingIncomingDamageEvent event) {
        LivingEntity e = event.getEntity();
        DamageSource f = event.getSource();
        // quem tem o estado ANIQUILADOR: o golpe dele é o Infinito Absoluto
        if (f.getEntity() instanceof LivingEntity atacante && atacante != e && tem(atacante, ANIQUILADOR)
                && !(atacante instanceof Player)) {
            event.setCanceled(true);
            Aniquilacao.aniquilarPor(atacante, e, Numeros.ABSOLUTO);
            return;
        }
        int l = leis(e);
        if (l == 0) return;
        if (bloquearDano(e, l, f, event.getAmount())) {
            event.setCanceled(true);
            return;
        }
        if (tem(l, ADAPTACAO) && event.getAmount() > 0) {
            String k = chave(f);
            float a = adaptacao(e, k);
            event.setAmount(event.getAmount() * (1.0F - a));
            float novo = Math.min(1.0F, a + 0.2F);
            CompoundTag t = e.getData(ModAttachments.ADAPTACOES).copy();
            t.putFloat(k, novo);
            e.setData(ModAttachments.ADAPTACOES, t);
            if (e instanceof ServerPlayer p) {
                p.displayClientMessage((novo >= 1.0F ? Desejos.msg("adaptado", nomeDoAtaque(f))
                        : Desejos.msg("adaptando", nomeDoAtaque(f), Math.round(novo * 100))).withStyle(ChatFormatting.LIGHT_PURPLE), true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void aoMorrer(LivingDeathEvent event) {
        if (bloquearMorte(event.getEntity())) event.setCanceled(true);
    }

    /** Fora dos eventos / invisível: nenhuma criatura consegue mirar nela. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void aoMirar(LivingChangeTargetEvent event) {
        if (tem(event.getNewAboutToBeSetTarget(), EVENTOS | INVISIVEL)) event.setCanceled(true);
    }

    /** Intangível: projéteis atravessam. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void aoAcertar(ProjectileImpactEvent event) {
        if (event.getRayTraceResult() instanceof EntityHitResult hit && tem(hit.getEntity(), COLISAO | EVENTOS)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void aoEmpurrar(LivingKnockBackEvent event) {
        if (tem(event.getEntity(), EMPURRAO | COLISAO | EVENTOS | INDESTRUTIVEL | INCLASSIFICAVEL)) event.setCanceled(true);
    }

    /** Ninguém consegue tocar (bater ou interagir) em quem é intangível ou está fora dos eventos. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void aoBater(AttackEntityEvent event) {
        if (tem(event.getTarget(), COLISAO | EVENTOS)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void aoInteragir(PlayerInteractEvent.EntityInteract event) {
        if (tem(event.getTarget(), COLISAO | EVENTOS)) event.setCanceled(true);
    }

    /** As leis que dependem de tempo passando: aplicadas a cada tick (jogadores e criaturas). */
    @SubscribeEvent
    public static void aoTick(EntityTickEvent.Post event) {
        Entity en = event.getEntity();
        if (!(en instanceof LivingEntity e) || e.level().isClientSide()) return;
        int l = leis(e);
        if (l == 0) return;
        if (tem(l, TEMPO | FOGO) && e.isOnFire()) e.clearFire();
        if (tem(l, TEMPO)) {
            if (e.getTicksFrozen() > 0) e.setTicksFrozen(0);
            if (e.getAirSupply() < e.getMaxAirSupply()) e.setAirSupply(e.getMaxAirSupply());
        }
        if (tem(l, GRAVIDADE) && !e.isNoGravity()) e.setNoGravity(true);
        if (tem(l, EFEITOS) && e.tickCount % 5 == 0) {
            for (MobEffectInstance ef : new ArrayList<>(e.getActiveEffects())) {
                if (ef.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) e.removeEffect(ef.getEffect());
            }
        }
        if (naoMorre(l) && e.deathTime > 0) e.deathTime = 0;
    }

    /** Na dimensão nativa ninguém cai no vazio: volta para a plataforma. */
    @SubscribeEvent
    public static void aoTickNaNativa(EntityTickEvent.Pre event) {
        Entity en = event.getEntity();
        if (en.level().isClientSide() || en.level().dimension() != ALEM || en.getY() > -8) return;
        if (en instanceof ServerPlayer p) p.teleportTo(0.5, 65, 0.5);
        else en.teleportTo(0.5, 65, 0.5);
        en.setDeltaMovement(Vec3.ZERO);
        en.resetFallDistance();
    }

    /** Carrega o que foi salvo no NBT para o campo (o mixin lê o campo). */
    @SubscribeEvent
    public static void aoEntrar(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof LivingEntity e)) return;
        // um avatar antigo cujo dono já voltou ao mundo real: some
        if (e instanceof Corpo && e.getPersistentData().hasUUID(TAG_AVATAR) && e.getServer() != null) {
            UUID dono = e.getPersistentData().getUUID(TAG_AVATAR);
            ServerPlayer p = e.getServer().getPlayerList().getPlayer(dono);
            if (p != null && !p.getPersistentData().contains(TAG_AVATAR)) {
                event.setCanceled(true);
                return;
            }
        }
        if (!e.hasData(ModAttachments.LEIS.get())) return;
        int l = e.getData(ModAttachments.LEIS);
        if (e instanceof Transcendivel t) t.onipotencia$definirLeis(l);
        if (l != 0 && e instanceof ServerPlayer p) PacketDistributor.sendToPlayer(p, new TranscendenciaPayload(p.getId(), l));
    }

    @SubscribeEvent
    public static void aoVer(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof LivingEntity e && event.getEntity() instanceof ServerPlayer p) {
            int l = leis(e);
            if (l != 0) PacketDistributor.sendToPlayer(p, new TranscendenciaPayload(e.getId(), l));
        }
    }

    @SubscribeEvent
    public static void aoMudarDimensao(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            int l = leis(p);
            PacketDistributor.sendToPlayer(p, new TranscendenciaPayload(p.getId(), l));
        }
    }

    // =====================================================================
    // Pedidos
    // =====================================================================

    private static final java.util.regex.Pattern TRANSCENDEU_DANO = java.util.regex.Pattern.compile(
            "tran?sc\\w*\\s+(?:(?:os|o|a|as|the|los|el|las|la|aos|seus|sus|its|their)\\s+)?"
                    + "(?:ataques?|danos?|golpes?|socos?|attacks?|damage|hits?)");
    private static final java.util.regex.Pattern TRANSCENDEU_VIDA = java.util.regex.Pattern.compile(
            "tran?sc\\w*\\s+(?:(?:a|o|the|la|el|sua|su|its)\\s+)?(?:vida|morte|life|death|muerte)");

    private static boolean transcende(Desejos.Pedido d) {
        return d.tem("transcend", "trascend");
    }

    /**
     * Qual lei a frase fala. criando = descrevendo um ser novo ("vida 500" ali é atributo, não "transcender a vida").
     */
    private static int leisDaFrase(Desejos.Pedido d, boolean decreto, boolean criando) {
        boolean contexto = !criando || transcende(d) || decreto;
        int b = 0;
        boolean absoluto = d.tem(" absolut");
        boolean danoPalavra = d.tem(" dano", " ataque", " golpe", " soco", " damage", " attack", " hit ", " hits ", " dano ",
                " daño", " golpes", " ataques", " socos", " punch");
        if (absoluto && danoPalavra) b |= ANIQUILADOR;           // "dano absoluto" = Infinito Absoluto
        else if (contexto && d.tem(" tudo", " total", " complet", " everything", " todo ", " absolut")) b |= TODAS;
        // descrevendo um ser, "dano 50" e "vida 500" são atributos: só conta "transcendeu os ataques / a vida"
        boolean danoTranscendido = !criando || TRANSCENDEU_DANO.matcher(d.texto()).find();
        boolean vidaTranscendida = !criando || TRANSCENDEU_VIDA.matcher(d.texto()).find();
        if (contexto && danoPalavra && !absoluto) {
            if (danoTranscendido) {
                boolean ignora = d.tem(" ignor", " nulo", " zero", " imune", " immune", " inmune", " nao me afet", " no me afect");
                if (decreto) b |= d.tem(" reflet", " devolv", " reflect", " refleja", " devuelv") && !ignora ? REFLEXO : DANO;
                else b |= ignora ? DANO : ADAPTACAO; // transcender ataques: adapta e, no fim, devolve
            }
        }
        if (d.tem(" adapt")) b |= ADAPTACAO;
        if (d.tem(" reflet", " reflect", " refleja", " devolve o dano", " devolva o dano")) b |= REFLEXO;
        if (d.tem(" imortal", " immortal", " inmortal", " nao morre", " never dies", " no muere", " incapaz de morrer")) b |= MORTE;
        if (contexto && vidaTranscendida && d.tem(" vida", " morte", " morrer", " life", " death", " muerte", " morir")) b |= MORTE;
        if (contexto && d.tem(" evento", " event")) b |= EVENTOS;
        if (d.tem(" intangiv", " intangib", " intocav", " untouchable", " intocable")
                || (contexto && d.tem(" colis", " fisica", " toque", " tocad", " physics", " collision", " colision", " fisicas"))) b |= COLISAO;
        if (d.tem(" fora do tempo", " outside time", " fuera del tiempo", " atemporal", " timeless")
                || (contexto && d.tem(" tempo", " time ", " tiempo"))) b |= TEMPO;
        if (contexto && d.tem(" dimens")) b |= DIMENSAO;
        if (contexto && d.tem(" servidor", " server", " kick", " ban ", " bans", " banir", " banimento", " ban-ip", " banip", " whitelist", " expuls")) b |= SERVIDOR;
        if (d.tem(" sem gravidade", " no gravity", " sin gravedad", " flutua", " float")
                || (contexto && d.tem(" gravidade", " gravity", " gravedad"))) b |= GRAVIDADE;
        if (contexto && d.tem(" fogo", " fire", " fuego", " queim", " burn")) b |= FOGO;
        if (contexto && d.tem(" efeito", " effect", " efecto", " veneno", " poison")) b |= EFEITOS;
        if (contexto && d.tem(" empurr", " knockback", " empuj", " repuls")) b |= EMPURRAO;
        if (d.tem(" invisiv", " invisib", " ninguem me ve", " nobody sees", " nadie me ve")
                || (contexto && d.tem(" alvo ", " alvos ", " me mira", " me mirar", " mirar em mim", " target", " apunta"))) b |= INVISIVEL;
        if (d.tem(" indestrutiv", " indestructib", " indestructible")) b |= INDESTRUTIVEL;
        if (d.tem(" inclassificav", " unclassifiable", " inclasificable", " nan ")) b |= INCLASSIFICAVEL;
        if (d.tem(" aniquilad", " annihilat", " aniquilador")) b |= ANIQUILADOR;
        if (tem(b, INCLASSIFICAVEL)) b &= ~INDESTRUTIVEL;
        return b;
    }

    public static void comando(ServerPlayer p, Desejos.Pedido d) {
        // "espada indestrutível" é o item inquebrável, não um estado
        if (Desejos.itemIndestrutivel(" " + d.texto() + " ")) {
            Desejos.inquebravel(p, d);
            return;
        }
        // criar seres: "crie um zumbi indestrutível e aniquilador"
        if (d.tem(" crie", " criar", " cria ", " invoc", " spawn", " summon", " faca um", " faca uma", " create", " crea ",
                " gere ", " gerar", " nasca", " surgir", " surja", " make a", " make an", " haz un", " haz una")) {
            criarSer(p, d);
            return;
        }
        // dimensão nativa
        if (d.tem(" nativa", " native")) {
            dimensaoNativa(p, d);
            return;
        }
        boolean decreto = d.tem(" decret", " decree", " regra", " rule", " revog", " revoke", " revoca", " codigo", " code", " ley ", " lei ");
        int bits = leisDaFrase(d, decreto, false);
        // "não", "ninguém", "sem" fazem parte da regra ("fogo não me afeta", "ninguém me mira", "sem gravidade")
        boolean naoAfeta = decreto || d.tem(" nao me afet", " nao afet", " nao me atinge", " nao me fere", " doesnt affect",
                " does not affect", " dont affect", " no me afect", " no afect", " nao funciona", " no funciona", " ninguem",
                " nobody", " nadie", " sem ", " without", " sin ", " nada me", " nothing ");
        boolean desligar = (!d.ligar() && !naoAfeta) || d.tem(" revog", " revoke", " revoca", " deixar de", " parar de", " stop ",
                " voltar ao normal", " back to normal", " volver a la normalidad", " destranscend", " cancelar", " desfazer", " desfaca");

        // as palavras "tudo"/"todo"/"está" aqui não falam de alvo
        String paraAlvo = (" " + d.texto() + " ").replace(" tudo ", " ").replace(" everything ", " ").replace(" todo ", " ")
                .replace(" esta ", " ").replace(" total ", " ").trim();
        Alvos.Resultado r = Alvos.escolher(p, paraAlvo, true, d.idioma());
        if (r.vazio()) {
            Desejos.semAlvo(p, r);
            return;
        }
        if (bits == 0) {
            if (desligar && decreto) {
                // "revogar decretos": só as regras decretadas saem (os estados ficam)
                for (Entity e : r.alvos()) if (e instanceof LivingEntity v) definir(v, leis(v) & ~DECRETOS);
                Desejos.ok(p, "decretos_revogados");
            } else if (desligar) {
                for (Entity e : r.alvos()) if (e instanceof LivingEntity v) definir(v, 0);
                Desejos.ok(p, "transcendencia_limpa");
            } else {
                // só "transcendência" / "decretos": mostra o que está valendo
                LivingEntity quem = r.alvos().get(0) instanceof LivingEntity v ? v : p;
                Desejos.ok(p, "transcendencia_estado", quem.getDisplayName(), nomes(leis(quem)));
                Desejos.responder(p, Desejos.msg(decreto ? "decretos_lista" : "transcendencia_lista").withStyle(ChatFormatting.GRAY));
            }
            return;
        }
        int ultimo = 0;
        int afetados = 0;
        for (Entity e : r.alvos()) {
            if (!(e instanceof LivingEntity v)) continue;
            int atual = leis(v);
            int novo = desligar ? atual & ~bits : atual | bits;
            if (!desligar && tem(bits, INDESTRUTIVEL)) novo &= ~INCLASSIFICAVEL;
            if (tem(novo, INCLASSIFICAVEL)) novo &= ~INDESTRUTIVEL;
            definir(v, novo);
            ultimo = novo;
            afetados++;
            efeito(v);
        }
        if (afetados == 0) {
            Desejos.erro(p, "transcendencia_sem_vida");
            return;
        }
        if (desligar) Desejos.ok(p, "transcendencia_tirada", nomes(bits));
        else if (r.proprio()) Desejos.ok(p, decreto ? "decreto_feito" : "transcendeu", nomes(bits), nomes(ultimo));
        else Desejos.ok(p, "transcendeu_alvos", afetados, nomes(bits));
        if (!desligar && tem(bits, ADAPTACAO)) Desejos.responder(p, Desejos.msg("adaptacao_dica").withStyle(ChatFormatting.GRAY));
        if (!desligar && tem(bits, DIMENSAO) && r.proprio()) {
            Desejos.responder(p, Desejos.msg("dimensao_nativa_dica").withStyle(ChatFormatting.GRAY));
        }
    }

    private static void efeito(LivingEntity e) {
        if (!(e.level() instanceof ServerLevel nivel)) return;
        nivel.sendParticles(ParticleTypes.END_ROD, e.getX(), e.getY() + e.getBbHeight() / 2, e.getZ(), 40,
                e.getBbWidth(), e.getBbHeight() / 2, e.getBbWidth(), 0.08);
        nivel.sendParticles(ParticleTypes.REVERSE_PORTAL, e.getX(), e.getY() + e.getBbHeight() / 2, e.getZ(), 60,
                e.getBbWidth(), e.getBbHeight() / 2, e.getBbWidth(), 0.1);
        nivel.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 1.6F);
    }

    // ---- Seres com o poder descrito ----

    private static void criarSer(ServerPlayer p, Desejos.Pedido d) {
        ServerLevel nivel = p.serverLevel();
        int bits = leisDaFrase(d, false, true);
        Alvos.Citado citado = Alvos.tipoCitado(d.texto(), d.idioma());
        EntityType<?> tipo = citado == null ? null : citado.tipo();
        Double vida = Numeros.depois(d.texto(), "vida", "health", "coraco", "hearts");
        Double dano = Numeros.depois(d.texto(), "dano", "damage", "forca", "strength", "fuerza");
        Double tamanho = Numeros.depois(d.texto(), "tamanho", "size", "tamano");
        Double rapidez = Numeros.depois(d.texto(), "velocidade", "speed", "velocidad");
        int quantidade = 1;
        for (Double v : d.valores()) {
            if (v.equals(vida) || v.equals(dano) || v.equals(tamanho) || v.equals(rapidez)) continue;
            quantidade = (int) Math.max(1, Math.min(v, 50));
            break;
        }
        Vec3 olhar = p.getViewVector(1.0F);
        Vec3 base = p.position().add(new Vec3(olhar.x, 0, olhar.z).normalize().scale(3));
        List<LivingEntity> criados = new ArrayList<>();
        for (int i = 0; i < quantidade; i++) {
            double ang = Math.PI * 2 * i / quantidade;
            BlockPos pos = BlockPos.containing(base.add(Math.cos(ang) * (quantidade > 1 ? 1.5 : 0), 0, Math.sin(ang) * (quantidade > 1 ? 1.5 : 0)));
            LivingEntity ser = null;
            if (tipo != null) {
                Entity e = tipo.spawn(nivel, pos, MobSpawnType.COMMAND);
                if (e instanceof LivingEntity v) ser = v;
                else if (e != null) e.discard();
            } else {
                Corpo c = ModEntities.CLONE.get().create(nivel);
                if (c != null) {
                    c.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, p.getYRot(), 0);
                    c.definirDono(p.getUUID());
                    c.setModo(d.tem(" clone", " clon", " corpo", " body", " cuerpo") ? Corpo.Modo.SEGUIR : Corpo.Modo.ATACAR);
                    nivel.addFreshEntity(c);
                    ser = c;
                }
            }
            if (ser == null) continue;
            if (vida != null) {
                AttributeInstance a = ser.getAttribute(Attributes.MAX_HEALTH);
                if (a != null) {
                    a.setBaseValue(Math.min(vida * 2, 1.0E9));
                    ser.setHealth(ser.getMaxHealth());
                }
            }
            if (dano != null) {
                AttributeInstance a = ser.getAttribute(Attributes.ATTACK_DAMAGE);
                if (a != null) a.setBaseValue(Math.min(dano, 1.0E9));
            }
            if (tamanho != null) {
                AttributeInstance a = ser.getAttribute(Attributes.SCALE);
                if (a != null) a.setBaseValue(Math.max(0.0625, Math.min(tamanho, 16)));
            }
            if (rapidez != null) {
                AttributeInstance a = ser.getAttribute(Attributes.MOVEMENT_SPEED);
                if (a != null) a.setBaseValue(Math.min(rapidez / 43.17, 5.0));
            }
            if (bits != 0) definir(ser, bits);
            MutableComponent nome = (tipo != null ? tipo.getDescription().copy() : Desejos.msg("ser"));
            if (bits != 0) nome.append(Component.literal(" — ")).append(nomes(bits));
            ser.setCustomName(nome.withStyle(ChatFormatting.LIGHT_PURPLE));
            ser.setCustomNameVisible(true);
            if (ser instanceof Mob mob) mob.setPersistenceRequired();
            efeito(ser);
            criados.add(ser);
        }
        if (criados.isEmpty()) Desejos.erro(p, "ser_falhou");
        else Desejos.ok(p, "ser_criado", criados.size(), criados.get(0).getName());
    }

    // ---- Dimensão nativa ----

    private static final String TAG_AVATAR = "onipotencia_avatar";

    private static void dimensaoNativa(ServerPlayer p, Desejos.Pedido d) {
        // fora dela: entra; dentro dela: sai (se manifesta de volta)
        boolean sair = p.level().dimension() == ALEM;
        ServerLevel alem = p.serverLevel().getServer().getLevel(ALEM);
        if (alem == null) {
            Desejos.erro(p, "dimensao_nativa_falta");
            return;
        }
        if (!sair) {
            if (!d.ligar() || d.tem(" sair", " leave", " salir")) {
                Desejos.erro(p, "fora_da_nativa");
                return;
            }
            // deixa um avatar agindo no seu lugar (o pedaço do mundo dele fica carregado enquanto você está fora)
            ServerLevel aqui = p.serverLevel();
            Corpo avatar = ModEntities.CLONE.get().create(aqui);
            CompoundTag t = new CompoundTag();
            t.putString("Dim", aqui.dimension().location().toString());
            t.putDouble("X", p.getX());
            t.putDouble("Y", p.getY());
            t.putDouble("Z", p.getZ());
            if (avatar != null) {
                avatar.moveTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot());
                avatar.definirDono(p.getUUID());
                avatar.setModo(Corpo.Modo.ATACAR);
                avatar.setCustomName(Desejos.msg("avatar_de", p.getName()).withStyle(ChatFormatting.LIGHT_PURPLE));
                avatar.setCustomNameVisible(true);
                avatar.getPersistentData().putUUID(TAG_AVATAR, p.getUUID());
                aqui.addFreshEntity(avatar);
                t.putUUID("Id", avatar.getUUID());
                int cx = p.chunkPosition().x, cz = p.chunkPosition().z;
                aqui.setChunkForced(cx, cz, true);
                t.putInt("CX", cx);
                t.putInt("CZ", cz);
            }
            p.getPersistentData().put(TAG_AVATAR, t);
            definir(p, leis(p) | DIMENSAO);
            BlockPos chao = new BlockPos(0, 64, 0);
            for (int x = -4; x <= 4; x++) {
                for (int z = -4; z <= 4; z++) {
                    BlockPos b = chao.offset(x, 0, z);
                    if (alem.getBlockState(b).isAir()) {
                        alem.setBlockAndUpdate(b, (x == 0 && z == 0) ? Blocks.SEA_LANTERN.defaultBlockState()
                                : Blocks.END_STONE_BRICKS.defaultBlockState());
                    }
                }
            }
            p.teleportTo(alem, 0.5, 65, 0.5, p.getYRot(), p.getXRot());
            Desejos.ok(p, "nativa_entrou");
        } else {
            CompoundTag t = p.getPersistentData().getCompound(TAG_AVATAR);
            Entity avatar = null;
            ServerLevel destino = null;
            if (t.contains("Dim")) {
                ResourceLocation dim = ResourceLocation.tryParse(t.getString("Dim"));
                destino = dim == null ? null : p.serverLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION, dim));
            }
            if (destino != null && t.hasUUID("Id")) avatar = destino.getEntity(t.getUUID("Id"));
            if (destino == null || destino.dimension() == ALEM) destino = p.serverLevel().getServer().overworld();
            Vec3 para;
            if (avatar != null) {
                para = avatar.position();
                avatar.discard();
            } else if (t.contains("X")) {
                para = new Vec3(t.getDouble("X"), t.getDouble("Y"), t.getDouble("Z"));
            } else {
                BlockPos spawn = destino.getSharedSpawnPos();
                para = new Vec3(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5);
            }
            if (t.contains("CX")) destino.setChunkForced(t.getInt("CX"), t.getInt("CZ"), false);
            p.getPersistentData().remove(TAG_AVATAR);
            p.teleportTo(destino, para.x, para.y, para.z, p.getYRot(), p.getXRot());
            efeito(p);
            Desejos.ok(p, "nativa_saiu");
        }
    }
}
