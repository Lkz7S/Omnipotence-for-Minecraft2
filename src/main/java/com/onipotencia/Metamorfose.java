package com.onipotencia;

import com.onipotencia.network.ClienteComandoPayload;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Metamorfose: o Onipotente vira uma criatura ("me transforme em um lobo", "virar um creeper", "turn me into a ghast").
 * Todos os jogadores o veem como ela (andando, virando a cabeça, atacando), e ele fica do tamanho dela (a caixa de
 * colisão e a altura dos olhos acompanham). "forma normal" / "voltar a forma humana" desfaz. Continua depois de sair do
 * mundo e de morrer. O desenho é do cliente (client/Metamorfoses).
 */
public final class Metamorfose {
    private Metamorfose() {}

    private static final String TAG = "onipotencia_forma";
    private static final ResourceLocation ESCALA = ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "metamorfose");
    /** Quem está em que forma agora (só quem está no servidor). */
    private static final Map<UUID, String> FORMAS = new HashMap<>();

    /** "#forma minecraft:wolf" (o cliente achou a criatura pelo nome). */
    static void virar(ServerPlayer p, String id) {
        ResourceLocation rl = id == null ? null : ResourceLocation.tryParse(id);
        Optional<EntityType<?>> tipo = rl == null ? Optional.empty() : BuiltInRegistries.ENTITY_TYPE.getOptional(rl);
        if (tipo.isEmpty() || tipo.get() == EntityType.PLAYER) {
            Desejos.erro(p, "metamorfose_nao");
            return;
        }
        // "virar Azathoth" é entrar nele
        if (tipo.get() == ModEntities.AZATHOTH.get()) {
            AzathothControle.controlar(p);
            return;
        }
        Entity teste = tipo.get().create(p.serverLevel());
        boolean vivo = teste instanceof LivingEntity;
        if (teste != null) teste.discard();
        if (!vivo) {
            Desejos.erro(p, "metamorfose_nao");
            return;
        }
        aplicar(p, rl.toString(), tipo.get());
        efeito(p);
        Desejos.ok(p, "metamorfose_ok", tipo.get().getDescription());
    }

    /** O pedido sem criatura: "forma normal", "desfazer metamorfose"... (e "metamorfose" sozinho pergunta qual). */
    static void comando(ServerPlayer p, Desejos.Pedido d) {
        if (d.ligar()) {
            Desejos.erro(p, "metamorfose_qual");
            return;
        }
        if (!FORMAS.containsKey(p.getUUID())) {
            // "voltar à forma humana" quando está dentro de Azathoth: sai dele
            if (AzathothControle.controlando(p)) AzathothControle.soltar(p, true);
            else Desejos.ok(p, "metamorfose_ja_normal");
            return;
        }
        desfazer(p);
        efeito(p);
        Desejos.ok(p, "metamorfose_desfeita");
    }

    private static void aplicar(ServerPlayer p, String id, EntityType<?> tipo) {
        p.getPersistentData().putString(TAG, id);
        FORMAS.put(p.getUUID(), id);
        escala(p, tipo);
        enviarTodos(p.getServer());
    }

    static void desfazer(ServerPlayer p) {
        p.getPersistentData().remove(TAG);
        FORMAS.remove(p.getUUID());
        AttributeInstance esc = p.getAttribute(Attributes.SCALE);
        if (esc != null) esc.removeModifier(ESCALA);
        enviarTodos(p.getServer());
    }

    /** Do tamanho da criatura: a altura dela sobre a de uma pessoa (1,8 bloco). */
    private static void escala(ServerPlayer p, EntityType<?> tipo) {
        AttributeInstance esc = p.getAttribute(Attributes.SCALE);
        if (esc == null) return;
        esc.removeModifier(ESCALA);
        double f = Mth.clamp(tipo.getDimensions().height() / 1.8, 0.15, 12.0);
        if (Math.abs(f - 1.0) > 0.02) esc.addPermanentModifier(new AttributeModifier(ESCALA, f - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    private static void efeito(ServerPlayer p) {
        ServerLevel nivel = p.serverLevel();
        nivel.sendParticles(ParticleTypes.POOF, p.getX(), p.getY() + p.getBbHeight() * 0.5, p.getZ(), 40, p.getBbWidth() * 0.6,
                p.getBbHeight() * 0.4, p.getBbWidth() * 0.6, 0.05);
        nivel.sendParticles(ParticleTypes.WITCH, p.getX(), p.getY() + p.getBbHeight() * 0.5, p.getZ(), 30, 0.6, 0.8, 0.6, 0.1);
        nivel.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 1.0F, 0.8F);
    }

    /** Todo mundo fica sabendo quem está em que forma ("uuid=id;uuid=id"). */
    private static void enviarTodos(MinecraftServer server) {
        if (server == null) return;
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<UUID, String> e : FORMAS.entrySet()) {
            if (sb.length() > 0) sb.append(';');
            sb.append(e.getKey()).append('=').append(e.getValue());
        }
        ClienteComandoPayload pc = new ClienteComandoPayload("forma", sb.toString());
        for (ServerPlayer p : server.getPlayerList().getPlayers()) PacketDistributor.sendToPlayer(p, pc);
    }

    private static void recarregar(ServerPlayer p) {
        String id = p.getPersistentData().getString(TAG);
        if (id.isEmpty()) {
            if (FORMAS.remove(p.getUUID()) != null) enviarTodos(p.getServer());
            else PacketDistributor.sendToPlayer(p, new ClienteComandoPayload("forma", lista()));
            return;
        }
        ResourceLocation rl = ResourceLocation.tryParse(id);
        Optional<EntityType<?>> tipo = rl == null ? Optional.empty() : BuiltInRegistries.ENTITY_TYPE.getOptional(rl);
        if (tipo.isEmpty()) {
            desfazer(p);
            return;
        }
        FORMAS.put(p.getUUID(), id);
        escala(p, tipo.get());
        enviarTodos(p.getServer());
    }

    private static String lista() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<UUID, String> e : FORMAS.entrySet()) {
            if (sb.length() > 0) sb.append(';');
            sb.append(e.getKey()).append('=').append(e.getValue());
        }
        return sb.toString();
    }

    @SubscribeEvent
    public static void aoEntrar(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) recarregar(p);
    }

    @SubscribeEvent
    public static void aoSair(PlayerEvent.PlayerLoggedOutEvent event) {
        if (FORMAS.remove(event.getEntity().getUUID()) != null) enviarTodos(event.getEntity().getServer());
    }

    @SubscribeEvent
    public static void aoRenascer(PlayerEvent.Clone event) {
        String id = event.getOriginal().getPersistentData().getString(TAG);
        if (!id.isEmpty()) event.getEntity().getPersistentData().putString(TAG, id);
    }

    @SubscribeEvent
    public static void aoVoltar(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) recarregar(p);
    }
}
