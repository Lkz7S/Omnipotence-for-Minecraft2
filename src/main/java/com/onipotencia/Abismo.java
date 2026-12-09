package com.onipotencia;

import com.mojang.logging.LogUtils;
import com.onipotencia.network.AbismoPayload;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * O Ultimate Abyss, o domínio do Yog-Sothoth.
 *
 * Ninguém entra por vontade própria nem invoca o Yog-Sothoth: quando a morte contínua prende o onipotente (MorteContinua),
 * a tela de morte para, o onipotente aparece aqui, de frente para ele (gigante e imóvel, no centro), ouve o que ele tem a
 * dizer no chat e depois volta para onde estava, com o laço já apagado.
 *
 * O chão é de barreiras (invisível), o céu é escuro e cheio de universos (desenhados no cliente: AbismoCliente).
 */
public final class Abismo {
    private Abismo() {}

    private static final Logger LOGGER = LogUtils.getLogger();

    public static final ResourceKey<Level> DOMINIO = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "ultimate_abyss"));

    /** O centro do Yog-Sothoth (o cliente desenha ele aqui). */
    public static final double CX = 0.0, CY = 160.0, CZ = 0.0;
    /** Onde o onipotente aparece: de frente para ele, a ~300 blocos. */
    public static final double AX = 0.5, AY = 100.0, AZ = 300.5;
    private static final int RAIO_CHAO = 20;

    static final String VOLTA = "onipotencia_abismo_volta";
    static final String VISITAS = "onipotencia_abismo_visitas";
    static final String MORTES = "onipotencia_abismo_mortes";

    /** Tiques até a primeira fala, entre as falas e depois da última. */
    private static final int PRIMEIRA = 50, ENTRE = 110, DEPOIS = 90;

    private record Visita(long inicio, List<Component> falas, MorteContinua.Apagamento ap) {}

    private record Espera(long desde, MorteContinua.Apagamento ap) {}

    private static final Map<UUID, Visita> VISITAS_ATIVAS = new HashMap<>();
    private static final Map<UUID, Espera> ESPERANDO = new HashMap<>();
    private static boolean chaoFeito = false;

    public static boolean noDominio(Level l) {
        return l != null && l.dimension().equals(DOMINIO);
    }

    /** Chamado e ainda não chegou: nada machuca até chegar ao domínio. */
    public static boolean esperando(Player p) {
        return ESPERANDO.containsKey(p.getUUID());
    }

    public static boolean ocupado(ServerPlayer sp) {
        return VISITAS_ATIVAS.containsKey(sp.getUUID()) || ESPERANDO.containsKey(sp.getUUID()) || noDominio(sp.level());
    }

    /** Um desejo que fala do Yog-Sothoth: ele não atende. */
    public static boolean recusa(String texto) {
        String t = texto.toLowerCase(Locale.ROOT);
        return t.contains("yog") && (t.contains("sothoth") || t.contains("sotoh") || t.contains("sotot") || t.contains("yog "));
    }

    // =====================================================================
    // Chamar
    // =====================================================================

    /** A morte contínua fechou: apaga a causa já e traz o onipotente (depois de renascer, se ele estiver morto). */
    public static void chamar(ServerPlayer sp, List<MorteContinua.Morte> laco) {
        MorteContinua.Apagamento ap = MorteContinua.apagar(sp, laco);
        guardarVolta(sp);
        // a entrada acontece no próximo tique do servidor (depois de quem mais mexe no renascer ou na morte)
        ESPERANDO.put(sp.getUUID(), new Espera(sp.server.getTickCount(), ap));
        if (sp.isDeadOrDying() || sp.getHealth() <= 0.0F || sp.isRemoved()) {
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(sp, new AbismoPayload(AbismoPayload.RENASCER));
        }
    }

    /** Onde ele estava (para voltar). Se já tem uma volta guardada (ainda não voltou de outra vez), fica a antiga. */
    private static void guardarVolta(ServerPlayer sp) {
        if (noDominio(sp.level())) return;
        CompoundTag dados = sp.getPersistentData();
        CompoundTag pers = dados.getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag v = new CompoundTag();
        v.putString("dim", sp.level().dimension().location().toString());
        v.putDouble("x", sp.getX());
        v.putDouble("y", sp.getY());
        v.putDouble("z", sp.getZ());
        v.putFloat("yr", sp.getYRot());
        v.putFloat("xr", sp.getXRot());
        pers.put(VOLTA, v);
        dados.put(Player.PERSISTED_NBT_TAG, pers);
    }

    private static void entrar(ServerPlayer sp, MorteContinua.Apagamento ap) {
        MinecraftServer server = sp.server;
        ServerLevel dominio = server.getLevel(DOMINIO);
        MorteContinua.salvar(sp);
        if (dominio == null) {
            // sem o domínio (datapack desligado?): o apagamento vale do mesmo jeito
            LOGGER.warn("[Onipotência] A dimensão {} não existe; o apagamento foi feito sem a visita.", DOMINIO.location());
            sp.sendSystemMessage(fim(ap));
            limparVolta(sp);
            return;
        }
        chao(dominio);
        sp.stopRiding();
        sp.teleportTo(dominio, AX, AY, AZ, 180.0F, -8.0F);
        sp.setDeltaMovement(Vec3.ZERO);
        sp.fallDistance = 0.0F;
        MorteContinua.salvar(sp);
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(sp, new AbismoPayload(AbismoPayload.CHEGOU));
        sp.playNotifySound(SoundEvents.END_PORTAL_SPAWN, SoundSource.MASTER, 0.6F, 0.5F);

        CompoundTag dados = sp.getPersistentData();
        CompoundTag pers = dados.getCompound(Player.PERSISTED_NBT_TAG);
        int vez = pers.getInt(VISITAS) + 1;
        int total = pers.getInt(MORTES) + ap.mortes();
        pers.putInt(VISITAS, vez);
        pers.putInt(MORTES, total);
        dados.put(Player.PERSISTED_NBT_TAG, pers);
        // a resistência sobe já na chegada (cada visita é um nível)
        MorteContinua.definirNivel(sp, vez);
        VISITAS_ATIVAS.put(sp.getUUID(), new Visita(server.getTickCount(), falas(vez, ap, total), ap));
        LOGGER.info("[Onipotência] {} está no domínio do Yog-Sothoth (visita {}).", sp.getGameProfile().getName(), vez);
    }

    /** O chão invisível: barreiras em volta de onde ele aparece. */
    private static void chao(ServerLevel dominio) {
        if (chaoFeito && dominio.getBlockState(BlockPos.containing(AX, AY - 1, AZ)).is(Blocks.BARRIER)) return;
        int cx = (int) Math.floor(AX), cy = (int) AY - 1, cz = (int) Math.floor(AZ);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -RAIO_CHAO; dx <= RAIO_CHAO; dx++) {
            for (int dz = -RAIO_CHAO; dz <= RAIO_CHAO; dz++) {
                if (dx * dx + dz * dz > RAIO_CHAO * RAIO_CHAO) continue;
                p.set(cx + dx, cy, cz + dz);
                if (!dominio.getBlockState(p).is(Blocks.BARRIER)) dominio.setBlock(p, Blocks.BARRIER.defaultBlockState(), 2);
            }
        }
        chaoFeito = true;
    }

    // =====================================================================
    // As falas
    // =====================================================================

    private static List<Component> falas(int vez, MorteContinua.Apagamento ap, int total) {
        Component n = Component.literal(String.valueOf(ap.mortes())).withStyle(ChatFormatting.GOLD);
        Component t = Component.literal(String.valueOf(total)).withStyle(ChatFormatting.GOLD);
        Component causas = MorteContinua.juntar(ap.causas(), Component.translatable("onipotencia.yog.causa_desconhecida"));
        Component linhas = MorteContinua.linhas(ap.linhas());
        Component dor = Component.literal(MorteContinua.porcentagemDaDor(vez)).withStyle(ChatFormatting.GOLD);
        List<Component> l = new ArrayList<>();
        if (vez == 2) {
            l.add(fala("onipotencia.yog.v2.1", n));
            l.add(fala("onipotencia.yog.v2.2", t));
            l.add(fala("onipotencia.yog.v2.3", causas));
            l.add(fala("onipotencia.yog.v2.4", linhas));
            l.add(fala("onipotencia.yog.v2.5"));
            l.add(fala("onipotencia.yog.v2.6", dor));
            l.add(fala("onipotencia.yog.v2.7"));
            return l;
        }
        if (vez == 3) {
            l.add(fala("onipotencia.yog.v3.1"));
            l.add(fala("onipotencia.yog.v3.2", n, t));
            l.add(fala("onipotencia.yog.v3.3", causas, linhas));
            l.add(fala("onipotencia.yog.v3.4", dor));
            l.add(fala("onipotencia.yog.v3.5"));
            l.add(fala("onipotencia.yog.v3.6"));
            l.add(fala("onipotencia.yog.v3.7"));
            return l;
        }
        if (vez == 4) {
            l.add(fala("onipotencia.yog.v4.1"));
            l.add(fala("onipotencia.yog.v4.2", n, causas));
            l.add(fala("onipotencia.yog.v4.3", linhas));
            l.add(fala("onipotencia.yog.v4.4", dor));
            l.add(fala("onipotencia.yog.v4.5"));
            l.add(fala("onipotencia.yog.v4.6"));
            l.add(fala("onipotencia.yog.v4.7"));
            return l;
        }
        if (vez >= 5) {
            l.add(fala("onipotencia.yog.v5.1"));
            l.add(fala("onipotencia.yog.v5.2", n, t, causas));
            l.add(fala("onipotencia.yog.v5.3", linhas));
            l.add(fala("onipotencia.yog.v5.4", dor));
            l.add(fala("onipotencia.yog.v5.5"));
            l.add(fala("onipotencia.yog.v5.6"));
            return l;
        }
        {
            l.add(fala("onipotencia.yog.1"));
            l.add(fala("onipotencia.yog.2"));
            l.add(fala("onipotencia.yog.3", n));
            l.add(fala("onipotencia.yog.4", causas));
            l.add(fala("onipotencia.yog.5", linhas));
            l.add(fala("onipotencia.yog.6"));
            l.add(fala("onipotencia.yog.7"));
            l.add(fala("onipotencia.yog.8"));
            l.add(fala("onipotencia.yog.9"));
        }
        return l;
    }

    private static Component fala(String chave, Object... args) {
        MutableComponent nome = Component.literal("<").withStyle(ChatFormatting.DARK_PURPLE)
                .append(Component.literal("Yog-Sothoth").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD))
                .append(Component.literal("> ").withStyle(ChatFormatting.DARK_PURPLE));
        return nome.append(Component.translatable(chave, args).withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    private static Component fim(MorteContinua.Apagamento ap) {
        MutableComponent c = Component.translatable("onipotencia.yog.fim", MorteContinua.linhas(ap.linhas()))
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
        int nivel = ap.nivel();
        if (nivel >= 2) {
            c.append(Component.literal("\n")).append(Component.translatable("onipotencia.yog.resistencia", nivel,
                    MorteContinua.porcentagemDaDor(nivel)).withStyle(ChatFormatting.DARK_PURPLE));
        }
        return c;
    }

    // =====================================================================
    // O tempo lá dentro
    // =====================================================================

    @SubscribeEvent
    public static void aoTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server == null) return;
        long agora = server.getTickCount();

        // quem está morto esperando renascer
        if (!ESPERANDO.isEmpty()) {
            for (Map.Entry<UUID, Espera> e : new ArrayList<>(ESPERANDO.entrySet())) {
                ServerPlayer sp = server.getPlayerList().getPlayer(e.getKey());
                if (sp == null) {
                    ESPERANDO.remove(e.getKey());
                    continue;
                }
                boolean morto = sp.isDeadOrDying() || sp.getHealth() <= 0.0F || sp.isRemoved();
                if (!morto) {
                    ESPERANDO.remove(e.getKey());
                    entrar(sp, e.getValue().ap());
                } else if (agora - e.getValue().desde() > 60) {
                    // o cliente não renasceu sozinho: o servidor faz renascer (e espera de novo antes de tentar outra vez)
                    ESPERANDO.put(e.getKey(), new Espera(agora, e.getValue().ap()));
                    try {
                        ServerGamePacketListenerImpl con = sp.connection;
                        ServerPlayer novo = server.getPlayerList().respawn(sp, false, net.minecraft.world.entity.Entity.RemovalReason.KILLED);
                        if (con != null) con.player = novo;
                    } catch (Throwable t) {
                        LOGGER.warn("[Onipotência] Não deu para fazer renascer: {}", t.toString());
                        ESPERANDO.remove(e.getKey());
                    }
                }
            }
        }

        if (VISITAS_ATIVAS.isEmpty()) return;
        for (Map.Entry<UUID, Visita> e : new ArrayList<>(VISITAS_ATIVAS.entrySet())) {
            ServerPlayer sp = server.getPlayerList().getPlayer(e.getKey());
            if (sp == null) {
                VISITAS_ATIVAS.remove(e.getKey());
                continue;
            }
            if (!noDominio(sp.level())) {
                // saiu por conta própria: a visita acaba (o laço já foi apagado)
                VISITAS_ATIVAS.remove(e.getKey());
                limparVolta(sp);
                sp.sendSystemMessage(fim(e.getValue().ap()));
                continue;
            }
            Visita v = e.getValue();
            long t = agora - v.inicio();
            if (sp.getY() < 40.0) {
                sp.teleportTo(sp.serverLevel(), AX, AY, AZ, sp.getYRot(), sp.getXRot());
                sp.fallDistance = 0.0F;
            }
            if (t >= PRIMEIRA && (t - PRIMEIRA) % ENTRE == 0) {
                int i = (int) ((t - PRIMEIRA) / ENTRE);
                if (i < v.falas().size()) {
                    sp.sendSystemMessage(v.falas().get(i));
                    sp.playNotifySound(SoundEvents.BEACON_AMBIENT, SoundSource.MASTER, 1.0F, 0.5F);
                }
            }
            if (t >= PRIMEIRA + (long) (v.falas().size() - 1) * ENTRE + DEPOIS) {
                VISITAS_ATIVAS.remove(e.getKey());
                voltar(sp, v.ap());
            }
        }
    }

    /** Volta para onde estava (ou para o spawn do mundo, se aquele lugar não existe mais). */
    private static void voltar(ServerPlayer sp, MorteContinua.Apagamento ap) {
        MinecraftServer server = sp.server;
        CompoundTag pers = sp.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag v = pers.getCompound(VOLTA);
        ServerLevel destino = null;
        if (v.contains("dim")) {
            ResourceLocation id = ResourceLocation.tryParse(v.getString("dim"));
            if (id != null) destino = server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
        }
        MorteContinua.salvar(sp);
        if (destino != null && !noDominio(destino)) {
            sp.teleportTo(destino, v.getDouble("x"), v.getDouble("y"), v.getDouble("z"), v.getFloat("yr"), v.getFloat("xr"));
        } else {
            ServerLevel mundo = server.overworld();
            BlockPos s = mundo.getSharedSpawnPos();
            sp.teleportTo(mundo, s.getX() + 0.5, s.getY(), s.getZ() + 0.5, sp.getYRot(), sp.getXRot());
        }
        sp.setDeltaMovement(Vec3.ZERO);
        sp.fallDistance = 0.0F;
        limparVolta(sp);
        MorteContinua.salvar(sp);
        sp.playNotifySound(SoundEvents.PORTAL_TRAVEL, SoundSource.MASTER, 0.35F, 0.7F);
        if (ap != null) sp.sendSystemMessage(fim(ap));
    }

    private static void limparVolta(ServerPlayer sp) {
        CompoundTag dados = sp.getPersistentData();
        CompoundTag pers = dados.getCompound(Player.PERSISTED_NBT_TAG);
        pers.remove(VOLTA);
        dados.put(Player.PERSISTED_NBT_TAG, pers);
    }

    // =====================================================================
    // Renascer, entrar no mundo, sair
    // =====================================================================

    /** Saiu do mundo no meio da visita: quando entrar de novo, volta para onde estava. */
    @SubscribeEvent
    public static void aoEntrarNoMundo(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        CompoundTag pers = sp.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!pers.contains(VOLTA)) return;
        if (noDominio(sp.level())) voltar(sp, null);
        else limparVolta(sp);
    }

    @SubscribeEvent
    public static void aoSairDoMundo(PlayerEvent.PlayerLoggedOutEvent event) {
        VISITAS_ATIVAS.remove(event.getEntity().getUUID());
        ESPERANDO.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void aoParar(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        VISITAS_ATIVAS.clear();
        ESPERANDO.clear();
        chaoFeito = false;
    }

    // =====================================================================
    // Nada machuca ninguém no domínio
    // =====================================================================

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void aoSerAtacado(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Player p && (noDominio(p.level()) || esperando(p))) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void aoMorrer(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && (noDominio(sp.level()) || esperando(sp))) {
            event.setCanceled(true);
            MorteContinua.salvar(sp);
        }
    }
}
