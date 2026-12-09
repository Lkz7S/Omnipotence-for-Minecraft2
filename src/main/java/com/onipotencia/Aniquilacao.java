package com.onipotencia;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;

/**
 * O golpe acima do finito.
 *
 * ∞ Infinito: dano infinito de verdade (atravessa armadura, encantamentos, efeitos, totem, resistência finita e o criativo).
 * ℵ Transfinito: maior que o infinito. Se a resistência infinita, um chefe ou outro mod segurar o dano
 *   (ou cancelar a morte), a vida é zerada e a morte acontece mesmo assim.
 * Ω Infinito Absoluto: não é dano. A vida é escrita como 0 direto no dado do jogo, a morte é forçada e a criatura
 *   é removida do mundo na hora. Jogadores vão direto para a tela de morte.
 *
 * Só quem é imortal (Onipotente + invencível) não é afetado: a blindagem segura até o Absoluto.
 */
public final class Aniquilacao {
    private Aniquilacao() {}

    public static final ResourceKey<DamageType> INFINITO = chave("infinito");
    public static final ResourceKey<DamageType> TRANSFINITO = chave("transfinito");
    public static final ResourceKey<DamageType> ABSOLUTO = chave("absoluto");
    /** Horizonte de eventos do buraco negro (66576776 por tick). */
    public static final ResourceKey<DamageType> BURACO_NEGRO = chave("buraco_negro");
    /** A singularidade: dano infinito (conta como nível ∞). */
    public static final ResourceKey<DamageType> SINGULARIDADE = chave("singularidade");
    /** A onda de uma supernova. */
    public static final ResourceKey<DamageType> SUPERNOVA = chave("supernova");
    /** Um corpo 3D se rasgando fora das 3 dimensões. */
    public static final ResourceKey<DamageType> CISALHAMENTO = chave("cisalhamento");
    /** Devorado por Azathoth (sem perceber, dormindo). */
    public static final ResourceKey<DamageType> AZATHOTH = chave("azathoth");
    /** Deixou de existir quando Azathoth acordou (o Fim). */
    public static final ResourceKey<DamageType> DESPERTAR = chave("despertar");
    /** Aniquilado pelo Steve Cósmico (passa pelo criativo, pela armadura e pelas resistências). */
    public static final ResourceKey<DamageType> COSMICA = chave("aniquilacao_cosmica");

    private static ResourceKey<DamageType> chave(String nome) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, nome));
    }

    /** Nível de uma fonte de dano: 0 normal, 1 ∞, 2 transfinito, 3 absoluto. */
    public static int nivelDaFonte(DamageSource f) {
        if (f == null) return 0;
        if (f.is(ABSOLUTO)) return Numeros.ABSOLUTO;
        if (f.is(TRANSFINITO)) return Numeros.TRANSFINITO;
        if (f.is(INFINITO) || f.is(SINGULARIDADE)) return Numeros.INFINITO;
        return 0;
    }

    /** Fonte de dano de um tipo do mod, com quem causou (pode ser null). */
    public static DamageSource fonte(net.minecraft.world.level.Level nivel, ResourceKey<DamageType> k, Entity direta, Entity causador) {
        Registry<DamageType> reg = nivel.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE);
        Holder<DamageType> tipo = reg.getHolder(k).<Holder<DamageType>>map(h -> h)
                .orElseGet(() -> reg.getHolderOrThrow(DamageTypes.EXPLOSION));
        return new DamageSource(tipo, direta, causador);
    }

    /** Fonte de dano sem atacante (buraco negro, singularidade...). */
    public static DamageSource fonteSemAtacante(net.minecraft.world.level.Level nivel, ResourceKey<DamageType> k) {
        Registry<DamageType> reg = nivel.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE);
        Holder<DamageType> tipo = reg.getHolder(k).<Holder<DamageType>>map(h -> h)
                .orElseGet(() -> reg.getHolderOrThrow(DamageTypes.GENERIC_KILL));
        return new DamageSource(tipo);
    }

    public static DamageSource fonte(Entity atacante, int nivel) {
        ResourceKey<DamageType> k = nivel >= Numeros.ABSOLUTO ? ABSOLUTO : nivel == Numeros.TRANSFINITO ? TRANSFINITO : INFINITO;
        Registry<DamageType> reg = atacante.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE);
        Holder<DamageType> tipo = reg.getHolder(k).<Holder<DamageType>>map(h -> h)
                .orElseGet(() -> reg.getHolderOrThrow(DamageTypes.GENERIC_KILL));
        return new DamageSource(tipo, atacante, atacante);
    }

    // =====================================================================
    // O golpe
    // =====================================================================

    /** Bateu com um golpe ∞ / transfinito / absoluto: o próprio mod resolve (o ataque normal do jogo não mataria o criativo). */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void aoAtacar(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        int nivel = Golpe.nivel(p);
        if (nivel < Numeros.INFINITO) return;
        event.setCanceled(true);
        aniquilar(p, event.getTarget(), nivel);
    }

    public static boolean aniquilar(ServerPlayer atacante, Entity alvoBruto, int nivel) {
        return aniquilarPor(atacante, alvoBruto, nivel);
    }

    private static boolean aniquilando;

    /** O mesmo golpe vindo de qualquer criatura (um ser criado com o estado ANIQUILADOR, por exemplo). */
    public static boolean aniquilarPor(Entity atacante, Entity alvoBruto, int nivel) {
        if (aniquilando) return false;
        Entity alvo = alvoBruto instanceof PartEntity<?> parte && parte.getParent() != null ? parte.getParent() : alvoBruto;
        if (alvo == null || alvo == atacante) return false;
        Object meta = Metapotencia.doCorpo(alvo);
        if (meta != null) {
            // o Metapotent Flashfur está além do infinito: só o Absoluto o alcança
            if (nivel < Numeros.ABSOLUTO) {
                if (atacante instanceof ServerPlayer p) {
                    p.displayClientMessage(Desejos.msg("metapotencia_alem").withStyle(ChatFormatting.LIGHT_PURPLE), true);
                }
                return false;
            }
            efeito(alvo, nivel);
            boolean foi = Metapotencia.apagar(meta);
            if (foi && atacante instanceof ServerPlayer p) {
                p.displayClientMessage(Desejos.msg("metapotencia_apagada").withStyle(ChatFormatting.LIGHT_PURPLE), false);
            }
            return foi;
        }
        if (alvo.isRemoved()) return false;
        // o imortal e quem transcendeu a vida não são apagados nem pelo Absoluto
        if (Blindagem.protegido(alvo) || Transcendencia.naoMorre(Transcendencia.leis(alvo))) {
            if (atacante instanceof ServerPlayer p) {
                p.displayClientMessage(Desejos.msg("alvo_imortal", alvo.getDisplayName()).withStyle(ChatFormatting.LIGHT_PURPLE), true);
            }
            return false;
        }
        aniquilando = true;
        try {
            DamageSource fonte = fonte(atacante, nivel);
            efeito(alvo, nivel);
            if (nivel >= Numeros.ABSOLUTO) {
                apagar(alvo, fonte);
                return true;
            }
            alvo.invulnerableTime = 0;
            alvo.hurt(fonte, Float.MAX_VALUE);
            if (nivel >= Numeros.TRANSFINITO) {
                if (alvo instanceof LivingEntity v) {
                    if (!v.isDeadOrDying() && !v.isRemoved()) forcarMorte(v, fonte);
                } else if (!alvo.isRemoved()) {
                    alvo.kill();
                }
            }
            return true;
        } finally {
            aniquilando = false;
        }
    }

    // =====================================================================
    // Morte forçada (transfinito) e apagamento (absoluto)
    // =====================================================================

    /** A criatura que está sendo forçada a morrer agora: se alguém cancelar a morte dela, a gente descancela. */
    private static Entity forcada;

    static void morrer(LivingEntity v, DamageSource fonte) {
        Entity antes = forcada;
        forcada = v;
        try {
            v.die(fonte);
        } catch (Throwable ignored) {
            // outro mod pode explodir aqui; a vida zerada continua valendo
        } finally {
            forcada = antes;
        }
    }

    static void forcarMorte(LivingEntity v, DamageSource fonte) {
        Blindagem.escreverVida(v, 0.0F);
        morrer(v, fonte);
        if (!v.isDeadOrDying()) Blindagem.escreverVida(v, 0.0F);
        // se mesmo assim ela continua de pé (vida presa por outro mod), sai do mundo
        if (!(v instanceof Player) && v.isAlive()) v.remove(Entity.RemovalReason.KILLED);
        // chefes que ignoram remove() (Omni-Mobs e outros): o Fim tira do mundo
        if (!(v instanceof Player) && v.isAlive() && Fim.noMundo(v)) Fim.acabar(v, fonte);
    }

    static void apagar(Entity alvo, DamageSource fonte) {
        if (alvo instanceof LivingEntity v) {
            Blindagem.escreverVida(v, 0.0F);
            morrer(v, fonte);
            Blindagem.escreverVida(v, 0.0F);
            if (v instanceof Player) return; // o jogador vai para a tela de morte
            if (v instanceof EnderDragon dragao) {
                dragao.kill(); // avisa a luta do End (portal de saída, ovo)
                if (!dragao.isRemoved()) dragao.remove(Entity.RemovalReason.KILLED);
                return;
            }
            v.remove(Entity.RemovalReason.KILLED);
        } else {
            alvo.kill();
            if (!alvo.isRemoved()) alvo.remove(Entity.RemovalReason.KILLED);
        }
        // chefes que ignoram remove() (Omni-Mobs e outros): o Fim tira do mundo
        if (Fim.noMundo(alvo)) Fim.acabar(alvo, fonte);
    }

    /** Outro mod cancelou a morte de quem o transfinito/absoluto mandou morrer: não vale. */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void naoCancelar(LivingDeathEvent event) {
        if (forcada != null && event.getEntity() == forcada && event.isCanceled() && !Blindagem.protegido(forcada)) {
            event.setCanceled(false);
        }
    }

    private static void efeito(Entity alvo, int nivel) {
        if (!(alvo.level() instanceof ServerLevel nivelMundo)) return;
        double x = alvo.getX(), y = alvo.getY() + alvo.getBbHeight() / 2.0, z = alvo.getZ();
        double w = alvo.getBbWidth();
        switch (nivel) {
            case Numeros.INFINITO -> nivelMundo.sendParticles(ParticleTypes.ENCHANTED_HIT, x, y, z, 30, w / 2, 0.4, w / 2, 0.3);
            case Numeros.TRANSFINITO -> {
                nivelMundo.sendParticles(ParticleTypes.REVERSE_PORTAL, x, y, z, 80, w / 2, 0.6, w / 2, 0.1);
                nivelMundo.playSound(null, x, y, z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 0.6F);
            }
            default -> {
                nivelMundo.sendParticles(ParticleTypes.END_ROD, x, y, z, 120, w / 2, 0.8, w / 2, 0.15);
                nivelMundo.sendParticles(ParticleTypes.REVERSE_PORTAL, x, y, z, 120, w / 2, 0.8, w / 2, 0.2);
                nivelMundo.playSound(null, x, y, z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 0.3F);
            }
        }
    }
}
