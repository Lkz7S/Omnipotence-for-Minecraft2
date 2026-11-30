package com.onipotencia;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.UUID;

/**
 * Só existe um Onipotente por mundo.
 *
 * O mundo guarda quem é (salvo no próprio mundo, vale mesmo com ele desconectado).
 * - Ninguém mais consegue usar a Onipotência enquanto ele existir.
 * - Se outro jogador já estiver onipotente (de antes desta regra, ou por edição de dados), perde a onipotência ao entrar.
 * - Quando ele abdica ("virar mortal"), a vaga fica livre.
 * - /onipotencia quem: diz quem é. /onipotencia liberar (operador): libera a vaga.
 */
public final class Unico {
    private Unico() {}

    static final class Dados extends SavedData {
        static final SavedData.Factory<Dados> FABRICA = new SavedData.Factory<>(Dados::new, Dados::carregar, null);
        UUID dono;
        String nome = "";

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registros) {
            if (dono != null) {
                tag.putUUID("dono", dono);
                tag.putString("nome", nome);
            }
            return tag;
        }

        static Dados carregar(CompoundTag tag, HolderLookup.Provider registros) {
            Dados d = new Dados();
            if (tag.hasUUID("dono")) {
                d.dono = tag.getUUID("dono");
                d.nome = tag.getString("nome");
            }
            return d;
        }
    }

    private static Dados dados(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Dados.FABRICA, "onipotencia_unico");
    }

    /** Quem já é o Onipotente deste mundo, se não for este jogador (null = a vaga é dele ou está livre). */
    public static String ocupadoPor(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        if (server == null) return null;
        Dados d = dados(server);
        if (d.dono == null || d.dono.equals(p.getUUID())) return null;
        return d.nome.isEmpty() ? d.dono.toString() : d.nome;
    }

    public static void assumir(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        Dados d = dados(server);
        d.dono = p.getUUID();
        d.nome = p.getGameProfile().getName();
        d.setDirty();
    }

    /** Ele deixou de ser onipotente: a vaga fica livre. */
    public static void largar(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        Dados d = dados(server);
        if (d.dono != null && d.dono.equals(p.getUUID())) {
            d.dono = null;
            d.nome = "";
            d.setDirty();
        }
    }

    /** Confere a regra para um jogador: se a vaga é de outro, ele perde a onipotência. */
    public static void conferir(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        if (server == null || !p.hasData(ModAttachments.ESTADO.get()) || !ModAttachments.get(p).onipotente()) return;
        Dados d = dados(server);
        if (d.dono == null) {
            assumir(p);
            return;
        }
        if (d.dono.equals(p.getUUID())) {
            String nome = p.getGameProfile().getName();
            if (!nome.equals(d.nome)) {
                d.nome = nome;
                d.setDirty();
            }
            return;
        }
        Desejos.tornarMortal(p);
        p.sendSystemMessage(Desejos.msg("unico_desfeito", d.nome).withStyle(ChatFormatting.RED));
    }

    @SubscribeEvent
    public static void aoEntrar(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) conferir(p);
    }

    @SubscribeEvent
    public static void aoTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && p.tickCount % 100 == 37) conferir(p);
    }

    @SubscribeEvent
    public static void aoRegistrarComandos(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("onipotencia")
                .then(Commands.literal("quem").executes(ctx -> {
                    Dados dd = dados(ctx.getSource().getServer());
                    if (dd.dono == null) ctx.getSource().sendSuccess(() -> Desejos.msg("unico_ninguem"), false);
                    else ctx.getSource().sendSuccess(() -> Desejos.msg("unico_quem", dd.nome), false);
                    return 1;
                }))
                .then(Commands.literal("liberar").requires(s -> s.hasPermission(2)).executes(ctx -> {
                    Dados dd = dados(ctx.getSource().getServer());
                    dd.dono = null;
                    dd.nome = "";
                    dd.setDirty();
                    ctx.getSource().sendSuccess(() -> Desejos.msg("unico_liberado"), true);
                    return 1;
                })));
    }
}
