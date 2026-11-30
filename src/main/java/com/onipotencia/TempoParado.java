package com.onipotencia;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * "Za Warudo": para o tempo de verdade.
 * - Usa o congelamento nativo do Minecraft (o mesmo do /tick freeze): mobs, itens, projéteis, TNT,
 *   água, redstone e o ciclo do dia param.
 * - Jogadores que NÃO são onipotentes ficam congelados no lugar e não conseguem fazer nada.
 * - Todo dano causado enquanto o tempo está parado é guardado e aplicado de uma vez quando o tempo volta.
 */
public final class TempoParado {
    private static final ResourceLocation MODIFICADOR =
            ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "tempo_parado");

    private static boolean parado = false;
    private static final Map<UUID, Vec3> CONGELADOS = new HashMap<>();
    private static final Map<UUID, Pendente> DANO = new HashMap<>();

    private record Pendente(ResourceKey<Level> dimensao, DamageSource fonte, float total) {}

    private TempoParado() {}

    public static boolean parado() {
        return parado;
    }

    private static boolean onipotente(Player p) {
        return livre(p);
    }

    /** Quem anda com o tempo parado: Onipotentes, quem tem velocidade imensurável e quem transcendeu o tempo. */
    public static boolean livre(Player p) {
        return ModAttachments.get(p).onipotente() || Velocidades.nivel(p) >= Velocidades.IMENSURAVEL
                || Transcendencia.tem(p, Transcendencia.TEMPO);
    }

    // =====================================================================
    // Parar / voltar
    // =====================================================================

    public static void parar(ServerPlayer quem) {
        MinecraftServer server = quem.getServer();
        if (server == null) return;
        if (parado) {
            Desejos.responder(quem, Desejos.msg("tempo_ja_parado"));
            return;
        }
        parado = true;
        server.tickRateManager().setFrozen(true);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!onipotente(p)) congelar(p);
        }
        anunciar(server, "tempo_parou_titulo", "tempo_parou_sub", ChatFormatting.DARK_PURPLE);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.MASTER, 1.0F, 0.5F);
        }
    }

    public static void voltar(ServerPlayer quem) {
        MinecraftServer server = quem.getServer();
        if (server == null) return;
        if (!parado) {
            Desejos.responder(quem, Desejos.msg("tempo_nao_parado"));
            return;
        }
        parado = false;
        server.tickRateManager().setFrozen(false);

        for (UUID id : new ArrayList<>(CONGELADOS.keySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) descongelar(p);
        }
        CONGELADOS.clear();

        // Todo o dano acumulado acontece AGORA
        int atingidos = 0;
        List<Map.Entry<UUID, Pendente>> fila = new ArrayList<>(DANO.entrySet());
        DANO.clear();
        for (Map.Entry<UUID, Pendente> e : fila) {
            ServerLevel level = server.getLevel(e.getValue().dimensao());
            if (level == null) continue;
            Entity alvo = level.getEntity(e.getKey());
            if (alvo instanceof LivingEntity vivo && vivo.isAlive()) {
                vivo.invulnerableTime = 0;
                vivo.hurt(e.getValue().fonte(), e.getValue().total());
                atingidos++;
            }
        }

        anunciar(server, "tempo_voltou_titulo", "tempo_voltou_sub", ChatFormatting.GOLD);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.MASTER, 1.0F, 1.5F);
        }
        if (atingidos > 0) Desejos.responder(quem, Desejos.msg("dano_liberado", atingidos));
    }

    private static void anunciar(MinecraftServer server, String titulo, String sub, ChatFormatting cor) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(5, 40, 15));
            p.connection.send(new ClientboundSetTitleTextPacket(
                    Component.translatable("onipotencia.msg." + titulo).withStyle(cor, ChatFormatting.BOLD)));
            p.connection.send(new ClientboundSetSubtitleTextPacket(
                    Component.translatable("onipotencia.msg." + sub).withStyle(ChatFormatting.GRAY)));
        }
    }

    // =====================================================================
    // Jogadores congelados
    // =====================================================================

    private static void congelar(ServerPlayer p) {
        CONGELADOS.put(p.getUUID(), p.position());
        travar(p.getAttribute(Attributes.MOVEMENT_SPEED));
        travar(p.getAttribute(Attributes.JUMP_STRENGTH));
        p.setDeltaMovement(Vec3.ZERO);
        p.hurtMarked = true;
    }

    private static void descongelar(ServerPlayer p) {
        destravar(p.getAttribute(Attributes.MOVEMENT_SPEED));
        destravar(p.getAttribute(Attributes.JUMP_STRENGTH));
    }

    private static void travar(AttributeInstance a) {
        if (a != null && !a.hasModifier(MODIFICADOR)) {
            a.addTransientModifier(new AttributeModifier(MODIFICADOR, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private static void destravar(AttributeInstance a) {
        if (a != null) a.removeModifier(MODIFICADOR);
    }

    private static boolean congelado(Player p) {
        return parado && !p.level().isClientSide() && CONGELADOS.containsKey(p.getUUID());
    }

    @SubscribeEvent
    public static void aoTick(PlayerTickEvent.Post event) {
        if (!parado || !(event.getEntity() instanceof ServerPlayer p)) return;
        boolean noMapa = CONGELADOS.containsKey(p.getUUID());
        boolean oni = onipotente(p);
        if (oni && noMapa) {
            // virou onipotente com o tempo parado: está livre
            CONGELADOS.remove(p.getUUID());
            descongelar(p);
            return;
        }
        if (!oni && !noMapa) congelar(p); // entrou no mundo com o tempo parado
        Vec3 pos = CONGELADOS.get(p.getUUID());
        if (pos != null && p.position().distanceToSqr(pos) > 0.0025) {
            p.teleportTo(pos.x, pos.y, pos.z);
            p.setDeltaMovement(Vec3.ZERO);
            p.hurtMarked = true;
        }
    }

    // Quem está congelado não faz nada
    @SubscribeEvent
    public static void aoAtacar(AttackEntityEvent event) {
        if (congelado(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void aoQuebrar(BlockEvent.BreakEvent event) {
        if (congelado(event.getPlayer())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void aoUsarItem(PlayerInteractEvent.RightClickItem event) {
        if (congelado(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void aoUsarBloco(PlayerInteractEvent.RightClickBlock event) {
        if (congelado(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void aoBaterBloco(PlayerInteractEvent.LeftClickBlock event) {
        if (congelado(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void aoInteragir(PlayerInteractEvent.EntityInteract event) {
        if (congelado(event.getEntity())) event.setCanceled(true);
    }

    // =====================================================================
    // Dano acumulado
    // =====================================================================

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void aoReceberDano(LivingIncomingDamageEvent event) {
        if (!parado) return;
        LivingEntity alvo = event.getEntity();
        if (alvo.level().isClientSide()) return;
        if (alvo instanceof Player p && onipotente(p)) return; // onipotentes vivem fora do tempo

        UUID id = alvo.getUUID();
        Pendente antes = DANO.get(id);
        float total = (antes == null ? 0.0F : antes.total()) + event.getAmount();
        if (Float.isNaN(total)) total = Float.MAX_VALUE;
        DANO.put(id, new Pendente(alvo.level().dimension(), event.getSource(), total));
        event.setCanceled(true);

        if (event.getSource().getEntity() instanceof ServerPlayer atacante) {
            atacante.displayClientMessage(Desejos.msg("dano_acumulado", Desejos.formatar(total))
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
        }
    }

    @SubscribeEvent
    public static void aoDesligarServidor(ServerStoppingEvent event) {
        parado = false;
        CONGELADOS.clear();
        DANO.clear();
    }
}
