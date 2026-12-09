package com.onipotencia;

import com.onipotencia.client.ClientHooks;
import com.onipotencia.item.OmnipotenceItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Poderes que rodam o tempo todo:
 * - Imortalidade absoluta, vida extra além do limite, dano sem limite das armas, hitbox personalizada.
 * - Infinito nunca se perde; alcance e hitbox sincronizados ao entrar no mundo.
 * - Coroa da Onipotência (item extra).
 */
public final class OnipotenciaEvents {
    private static final String TAG_VOO_COROA = "onipotencia_voo";

    private OnipotenciaEvents() {}

    public static boolean temCoroa(Player player) {
        return player.getInventory().hasAnyMatching(stack -> stack.is(ModItems.COROA.get()));
    }

    /** Onipotente que pediu imortalidade (ou tem vida infinita): nada, absolutamente nada, o mata. */
    public static boolean imortal(Player player) {
        return ModAttachments.get(player).intocavel();
    }

    // =====================================================================
    // Tick
    // =====================================================================

    @SubscribeEvent
    public static void aoTickDoJogador(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide()) return;

        EstadoOnipotente estado = ModAttachments.get(player);
        boolean coroa = temCoroa(player);
        var dados = player.getPersistentData();

        // ---- Imortal: vida sempre cheia e o vazio não te engole ----
        if (estado.intocavel()) {
            if (player.getHealth() < player.getMaxHealth()) player.setHealth(player.getMaxHealth());
            if (player instanceof ServerPlayer sp && sp.getY() < sp.level().getMinBuildHeight() - 16) {
                resgatarDoVazio(sp);
            }
        }

        // ---- Vida extra se regenera devagar (2% por segundo) ----
        if (player.tickCount % 20 == 0 && estado.vidaExtra() < estado.vidaExtraMax()) {
            double novo = Math.min(estado.vidaExtraMax(), estado.vidaExtra() + Math.max(1.0, estado.vidaExtraMax() * 0.02));
            ModAttachments.set(player, estado.comVidaExtra(novo));
        }

        // ---- Hitbox: se o tamanho de verdade não bate com o pedido, recalcula (evita o "puxão para trás") ----
        if (player.tickCount % 20 == 0) conferirHitbox(player, Poderes.hitboxSalva(player));

        // ---- Atravessar paredes: o servidor aceita o jogador dentro dos blocos ----
        if (estado.onipotente() && estado.atravessar()) player.noPhysics = true;

        // ---- Voo do Onipotente (pedido com "voar") ou da Coroa ----
        boolean deveVoar = (estado.onipotente() && estado.voo()) || coroa;
        if (deveVoar && !player.getAbilities().mayfly) {
            player.getAbilities().mayfly = true;
            player.onUpdateAbilities();
        }

        if (coroa) {
            dados.putBoolean(TAG_VOO_COROA, true);
            if (player.tickCount % 40 == 0) {
                dar(player, MobEffects.REGENERATION, 4);
                dar(player, MobEffects.DAMAGE_RESISTANCE, 4);
                dar(player, MobEffects.FIRE_RESISTANCE, 0);
                dar(player, MobEffects.WATER_BREATHING, 0);
                dar(player, MobEffects.NIGHT_VISION, 0);
                dar(player, MobEffects.SATURATION, 0);
                dar(player, MobEffects.MOVEMENT_SPEED, 2);
                dar(player, MobEffects.DIG_SPEED, 9);
                dar(player, MobEffects.DAMAGE_BOOST, 9);
            }
        } else if (dados.getBoolean(TAG_VOO_COROA)) {
            dados.remove(TAG_VOO_COROA);
            if (!deveVoar && !player.isCreative() && !player.isSpectator()) {
                player.getAbilities().mayfly = false;
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
            }
        }
    }

    private static void resgatarDoVazio(ServerPlayer sp) {
        ServerLevel level = sp.serverLevel();
        int x = sp.getBlockX();
        int z = sp.getBlockZ();
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (y <= level.getMinBuildHeight()) {
            // Não existe chão aqui (ex: vazio do End): o Onipotente cria um
            y = Math.max(level.getMinBuildHeight() + 1, 64);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos p = new BlockPos(x + dx, y - 1, z + dz);
                    if (level.getBlockState(p).canBeReplaced()) {
                        level.setBlockAndUpdate(p, Blocks.OBSIDIAN.defaultBlockState());
                    }
                }
            }
        }
        sp.teleportTo(x + 0.5, y, z + 0.5);
        sp.setDeltaMovement(Vec3.ZERO);
        sp.hurtMarked = true;
        sp.resetFallDistance();
        Desejos.responder(sp, Desejos.msg("vazio").withStyle(ChatFormatting.DARK_PURPLE));
    }

    // =====================================================================
    // Dano
    // =====================================================================

    // Camada 1: o dano nem chega (inclui /kill e vazio)
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void aoReceberDano(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Player player) {
            if (imortal(player)) {
                event.setCanceled(true);
                return;
            }
            // Atravessando paredes não sufoca
            EstadoOnipotente e = ModAttachments.get(player);
            if (e.onipotente() && e.atravessar() && event.getSource().is(DamageTypes.IN_WALL)) {
                event.setCanceled(true);
                return;
            }
            // A Coroa (item extra) protege de tudo, menos /kill e vazio
            if (temCoroa(player) && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                event.setCanceled(true);
            }
        }
    }

    // Armas com dano personalizado (pode ser maior que o limite de 2048, até infinito)
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void danoDaArma(LivingDamageEvent.Pre event) {
        DamageSource fonte = event.getSource();
        if (!(fonte.getEntity() instanceof Player atacante) || fonte.getDirectEntity() != atacante) return;
        if (event.getEntity() instanceof Player alvo && imortal(alvo)) return;
        double dano = Golpe.danoTotal(atacante);
        if (dano < 0) return;
        event.setNewDamage((float) Math.min(dano, Float.MAX_VALUE));
    }

    // Se outro mod (ou um chefe) segurou o dano, o dano onipotente vence mesmo assim:
    // quando o dano da arma passa da vida que a criatura tem, ela cai (o jogo cuida do totem e da morte).
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void danoAbsoluto(LivingDamageEvent.Post event) {
        LivingEntity alvo = event.getEntity();
        if (alvo.level().isClientSide() || alvo.isDeadOrDying()) return;
        DamageSource fonte = event.getSource();
        if (!(fonte.getEntity() instanceof Player atacante) || fonte.getDirectEntity() != atacante) return;
        if (alvo instanceof Player outro && (imortal(outro) || outro.isCreative() || outro.isSpectator())) return;
        double dano = Golpe.danoTotal(atacante);
        if (dano < 0) return;
        double r = Poderes.resistencia(alvo);
        double efetivo = r <= 1.0 ? dano : (Double.isInfinite(r) ? 0.0 : dano / r);
        // os chefes cósmicos têm a vida de verdade fora do float do jogo (octilhões): compara com ela
        if (alvo instanceof com.onipotencia.entity.ChefeCosmico cosmica) {
            cosmica.danoOnipotente(efetivo);
            return;
        }
        if (efetivo <= 0 || efetivo < alvo.getHealth() + alvo.getAbsorptionAmount()) return;
        alvo.setAbsorptionAmount(0.0F);
        alvo.setHealth(0.0F);
    }

    // Resistência N: o dano é dividido por N (infinita = nenhum dano)
    @SubscribeEvent
    public static void resistencia(LivingDamageEvent.Pre event) {
        double r = Poderes.resistencia(event.getEntity());
        if (r <= 1.0) return;
        // ∞ atravessa resistência finita; transfinito e absoluto atravessam até a infinita
        int nivel = Aniquilacao.nivelDaFonte(event.getSource());
        if (nivel >= Numeros.TRANSFINITO || (nivel == Numeros.INFINITO && !Double.isInfinite(r))) return;
        event.setNewDamage(Double.isInfinite(r) ? 0.0F : (float) (event.getNewDamage() / r));
    }

    // Vida extra absorve o dano antes da vida normal
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void vidaExtra(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        EstadoOnipotente e = ModAttachments.get(sp);
        if (e.vidaExtra() <= 0) return;
        if (Aniquilacao.nivelDaFonte(event.getSource()) >= Numeros.INFINITO && !Double.isInfinite(e.vidaExtra())) {
            ModAttachments.set(sp, e.comVidaExtra(0)); // vida extra finita não segura o infinito
            return;
        }
        double dano = event.getNewDamage();
        if (dano <= 0) return;
        double absorvido = Math.min(dano, e.vidaExtra());
        double resta = e.vidaExtra() - absorvido;
        ModAttachments.set(sp, e.comVidaExtra(resta));
        event.setNewDamage((float) (dano - absorvido));
        sp.displayClientMessage(Desejos.msg("vida_extra_restante", Desejos.formatar(resta / 2.0))
                .withStyle(ChatFormatting.RED), true);
    }

    // Camada final: imortal nunca leva dano...
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void aoTomarDano(LivingDamageEvent.Pre event) {
        if (event.getEntity() instanceof Player player && imortal(player)) {
            event.setNewDamage(0.0F);
        }
    }

    // ...e se mesmo assim tentar morrer, a morte é cancelada
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void aoMorrer(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player player && imortal(player)) {
            event.setCanceled(true);
            player.setHealth(player.getMaxHealth());
        }
    }

    // =====================================================================
    // Hitbox (caixa de colisão) personalizada
    // =====================================================================

    /** A hitbox que cada entidade está usando de fato (separado por lado, para achar e consertar dessincronias). */
    private static final Map<Entity, Float> HITBOX_SERVIDOR = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Entity, Float> HITBOX_CLIENTE = Collections.synchronizedMap(new WeakHashMap<>());

    public static Float hitboxAplicada(Entity e) {
        return (e.level().isClientSide() ? HITBOX_CLIENTE : HITBOX_SERVIDOR).get(e);
    }

    /** Recalcula o tamanho se o que está valendo for diferente do que deveria (ex.: depois de trocar de dimensão). */
    public static void conferirHitbox(Entity e, float esperado) {
        Float aplicado = hitboxAplicada(e);
        if (aplicado == null || Math.abs(aplicado - esperado) > 1.0E-4F) e.refreshDimensions();
    }

    @SubscribeEvent
    public static void aoMudarTamanho(EntityEvent.Size event) {
        Entity e = event.getEntity();
        if (e == null || e.level() == null) return;
        float m = e.level().isClientSide() ? ClientHooks.hitbox(e.getId()) : Poderes.hitboxSalva(e);
        float alt = e.level().isClientSide() ? ClientHooks.altura(e.getId()) : Poderes.alturaSalva(e);
        (e.level().isClientSide() ? HITBOX_CLIENTE : HITBOX_SERVIDOR).put(e, m);
        if (alt != 1.0F) {
            // Mais alto ou mais baixo: corpo, hitbox e olhos (câmera) esticam só na vertical
            event.setNewSize(event.getNewSize().scale(1.0F, alt));
        }
        if (m != 1.0F) {
            // Muda só a caixa de colisão; a altura dos olhos (câmera) continua a mesma
            EntityDimensions antes = event.getNewSize();
            event.setNewSize(antes.scale(m).withEyeHeight(antes.eyeHeight()));
        }
    }

    /** Ao carregar (do disco ou ao entrar no mundo), a hitbox salva já vale: sem isso o servidor ficava com a normal. */
    @SubscribeEvent
    public static void aoEntrarNoNivel(EntityJoinLevelEvent event) {
        Entity e = event.getEntity();
        float m = e.level().isClientSide() ? ClientHooks.hitbox(e.getId()) : Poderes.hitboxSalva(e);
        float alt = e.level().isClientSide() ? ClientHooks.altura(e.getId()) : Poderes.alturaSalva(e);
        if (m != 1.0F || alt != 1.0F) e.refreshDimensions();
    }

    /** Hitbox pequena = difícil de acertar: ataques de criaturas e flechas erram na proporção do tamanho. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void esquiva(LivingIncomingDamageEvent event) {
        LivingEntity alvo = event.getEntity();
        if (alvo.level().isClientSide()) return;
        float m = Poderes.hitboxSalva(alvo);
        if (m >= 1.0F) return;
        DamageSource fonte = event.getSource();
        Entity atacante = fonte.getEntity();
        if (atacante == null || atacante == alvo || fonte.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (atacante instanceof Player pl && ModAttachments.get(pl).onipotente()) return;
        if (alvo.getRandom().nextFloat() < 1.0F - m * m) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void aoMudarDeDimensao(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            Poderes.sincronizarHitboxPropria(sp);
            Poderes.sincronizarCliente(sp);
        }
    }

    @SubscribeEvent
    public static void aoComecarAVer(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer sp) Poderes.enviarHitbox(sp, event.getTarget());
    }

    // =====================================================================
    // Entrar / morrer / renascer
    // =====================================================================

    @SubscribeEvent
    public static void aoEntrar(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            Golpe.aplicar(sp);
            Velocidades.aplicar(sp);
            Corpos.aplicarPoder(sp);
            Poderes.sincronizarCliente(sp);
            Poderes.sincronizarHitboxPropria(sp);
        }
    }

    /** O Infinito não cai no chão quando o Onipotente morre... */
    @SubscribeEvent
    public static void aoDroparItens(LivingDropsEvent event) {
        if (event.getEntity() instanceof Player player && ModAttachments.get(player).onipotente()) {
            event.getDrops().removeIf(e -> e.getItem().is(ModItems.INFINITO.get()));
        }
    }

    /** ...ele volta para o inventário ao renascer. */
    @SubscribeEvent
    public static void aoRenascer(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && ModAttachments.get(sp).onipotente()) {
            OmnipotenceItem.darInfinito(sp);
            if (ModAttachments.get(sp).voo()) {
                sp.getAbilities().mayfly = true;
                sp.onUpdateAbilities();
            }
            Poderes.sincronizarCliente(sp);
        }
        if (event.getEntity() instanceof ServerPlayer sp) {
            Golpe.aplicar(sp);
            Velocidades.aplicar(sp);
            Corpos.aplicarPoder(sp);
            Poderes.sincronizarHitboxPropria(sp);
        }
    }

    private static void dar(Player player, Holder<MobEffect> efeito, int nivel) {
        player.addEffect(new MobEffectInstance(efeito, 400, nivel, true, false));
    }
}
