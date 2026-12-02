package com.onipotencia;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.List;
import java.util.UUID;

/**
 * Apagamento existencial.
 * - Jogador apagado: some do mundo e fica preso no Limbo (o Vazio Absoluto) como espírito,
 *   sem poder renascer nem interagir, até o Onipotente restaurá-lo. Vale mesmo se ele sair e voltar.
 * - Criatura apagada: desaparece sem deixar nada.
 * - Espécie apagada: todas somem e NUNCA mais nascem (nem natural, nem por ovo, nem por spawner, nem por comando).
 * - Blocos apagados: somem sem dropar nada.
 */
public final class Existencia {
    private Existencia() {}

    // =====================================================================
    // Jogadores
    // =====================================================================

    public static boolean apagado(Player p) {
        MundoOnipotente m = MundoOnipotente.getSeCarregado();
        return m != null && m.jogadoresApagados.containsKey(p.getUUID());
    }

    public static void apagarJogador(ServerPlayer quem, ServerPlayer alvo) {
        MinecraftServer server = quem.getServer();
        if (server == null) return;
        MundoOnipotente m = MundoOnipotente.get(server);
        m.jogadoresApagados.put(alvo.getUUID(), alvo.getGameProfile().getName());
        m.setDirty();
        efeitoApagar(alvo.serverLevel(), alvo);
        mandarProLimbo(alvo, true);
    }

    /** Restaura pelo nome (funciona mesmo se o jogador estiver offline). Retorna o nome restaurado ou null. */
    public static String restaurarJogador(MinecraftServer server, String textoNormalizado) {
        MundoOnipotente m = MundoOnipotente.get(server);
        String t = " " + textoNormalizado + " ";
        for (UUID id : List.copyOf(m.jogadoresApagados.keySet())) {
            String nome = m.jogadoresApagados.get(id);
            if (!t.contains(" " + Desejos.normalizar(nome) + " ")) continue;
            m.jogadoresApagados.remove(id);
            m.setDirty();
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) trazerDeVolta(p);
            return nome;
        }
        return null;
    }

    public static int restaurarTodos(MinecraftServer server) {
        MundoOnipotente m = MundoOnipotente.get(server);
        int n = m.jogadoresApagados.size() + m.especiesApagadas.size();
        for (UUID id : List.copyOf(m.jogadoresApagados.keySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            m.jogadoresApagados.remove(id);
            if (p != null) trazerDeVolta(p);
        }
        m.especiesApagadas.clear();
        m.setDirty();
        return n;
    }

    private static void trazerDeVolta(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        ServerLevel mundo = server.overworld();
        BlockPos spawn = mundo.getSharedSpawnPos();
        p.setGameMode(GameType.SURVIVAL);
        p.teleportTo(mundo, spawn.getX() + 0.5, mundo.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                spawn.getX(), spawn.getZ()), spawn.getZ() + 0.5, p.getYRot(), p.getXRot());
        p.setHealth(p.getMaxHealth());
        titulo(p, "restaurado_titulo", "restaurado_sub", ChatFormatting.GOLD);
    }

    private static void mandarProLimbo(ServerPlayer p, boolean avisar) {
        if (!p.isSpectator()) p.setGameMode(GameType.SPECTATOR);
        ServerLevel limbo = Dimensoes.nivel(p.getServer(), Dimensoes.VAZIO);
        if (limbo != null && p.level() != limbo && !Dimensoes.destruida(p.getServer(), Dimensoes.VAZIO)) {
            p.teleportTo(limbo, 0.5, 64, 0.5, p.getYRot(), p.getXRot());
        }
        if (avisar) titulo(p, "apagado_titulo", "apagado_sub", ChatFormatting.DARK_GRAY);
    }

    private static void titulo(ServerPlayer p, String titulo, String sub, ChatFormatting cor) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 80, 20));
        p.connection.send(new ClientboundSetTitleTextPacket(Desejos.msg(titulo).withStyle(cor, ChatFormatting.BOLD)));
        p.connection.send(new ClientboundSetSubtitleTextPacket(Desejos.msg(sub).withStyle(ChatFormatting.GRAY)));
    }

    /** Jogador apagado não sai do Limbo nem deixa de ser espírito. */
    @SubscribeEvent
    public static void aoTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % 10 != 0) return;
        if (!apagado(p)) return;
        ServerLevel limbo = Dimensoes.nivel(p.getServer(), Dimensoes.VAZIO);
        if (!p.isSpectator() || (limbo != null && p.level() != limbo)) mandarProLimbo(p, false);
    }

    @SubscribeEvent
    public static void aoEntrar(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && apagado(p)) mandarProLimbo(p, true);
    }

    // =====================================================================
    // Criaturas e espécies
    // =====================================================================

    private static void efeitoApagar(ServerLevel level, Entity e) {
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, e.getX(), e.getY() + e.getBbHeight() / 2, e.getZ(), 60,
                e.getBbWidth() / 2, e.getBbHeight() / 2, e.getBbWidth() / 2, 0.02);
        level.playSound(null, e.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0F, 0.3F);
    }

    /**
     * Apaga uma criatura: some sem morrer, sem dropar nada, e não volta. Não usa discard() (os chefes de outros mods
     * reescrevem para não sumir): vai pelo mesmo caminho do Fim. true = ela saiu do mundo.
     */
    public static boolean apagarEntidade(Entity bruto) {
        Entity e = bruto instanceof net.neoforged.neoforge.entity.PartEntity<?> parte && parte.getParent() != null ? parte.getParent() : bruto;
        if (e.level() instanceof ServerLevel level) efeitoApagar(level, e);
        return Fim.apagar(e);
    }

    /** Apaga uma espécie inteira: todas as que existem somem e nunca mais nascem. Retorna quantas sumiram. */
    public static int apagarEspecie(ServerPlayer quem, EntityType<?> tipo) {
        MinecraftServer server = quem.getServer();
        if (server == null) return 0;
        MundoOnipotente m = MundoOnipotente.get(server);
        m.especiesApagadas.add(BuiltInRegistries.ENTITY_TYPE.getKey(tipo).toString());
        m.setDirty();
        int n = 0;
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity e : level.getEntities(tipo, x -> true)) {
                if (apagarEntidade(e)) n++;
            }
        }
        return n;
    }

    public static boolean restaurarEspecie(MinecraftServer server, EntityType<?> tipo) {
        MundoOnipotente m = MundoOnipotente.get(server);
        boolean removeu = m.especiesApagadas.remove(BuiltInRegistries.ENTITY_TYPE.getKey(tipo).toString());
        if (removeu) m.setDirty();
        return removeu;
    }

    /** Espécies apagadas não podem entrar no mundo de jeito nenhum. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void aoEntrarNoMundo(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || event.getEntity() instanceof Player) return;
        MundoOnipotente m = MundoOnipotente.getSeCarregado();
        if (m == null && event.getLevel() instanceof ServerLevel sl) m = MundoOnipotente.get(sl.getServer());
        if (m == null || m.especiesApagadas.isEmpty()) return;
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(event.getEntity().getType());
        if (m.especiesApagadas.contains(id.toString())) event.setCanceled(true);
    }

    // =====================================================================
    // Blocos
    // =====================================================================

    /** Apaga todos os blocos de um tipo num raio. Retorna quantos. */
    public static int apagarTipoDeBloco(ServerLevel level, BlockPos centro, Block bloco, int raio) {
        int r = Math.max(1, Math.min(raio, 48));
        int n = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    pos.set(centro.getX() + dx, centro.getY() + dy, centro.getZ() + dz);
                    if (!level.isInWorldBounds(pos)) continue;
                    if (level.getBlockState(pos).is(bloco)) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
                        n++;
                    }
                }
            }
        }
        return n;
    }

    /** Apaga tudo numa esfera. Retorna quantos blocos. */
    public static int apagarEsfera(ServerLevel level, BlockPos centro, int raio) {
        int r = Math.max(1, Math.min(raio, 32));
        int n = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (dx * dx + dy * dy + dz * dz > r * r) continue;
                    pos.set(centro.getX() + dx, centro.getY() + dy, centro.getZ() + dz);
                    if (!level.isInWorldBounds(pos)) continue;
                    BlockState st = level.getBlockState(pos);
                    if (!st.isAir()) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
                        n++;
                    }
                }
            }
        }
        return n;
    }

    public static void apagarBloco(ServerLevel level, BlockPos pos) {
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 30, 0.3, 0.3, 0.3, 0.02);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
    }

    // =====================================================================
    // Ciclo de vida do servidor
    // =====================================================================

    @SubscribeEvent
    public static void aoIniciar(ServerStartedEvent event) {
        MundoOnipotente.esquecer();
        MundoOnipotente.get(event.getServer());
    }

    @SubscribeEvent
    public static void aoParar(ServerStoppedEvent event) {
        MundoOnipotente.esquecer();
    }
}
