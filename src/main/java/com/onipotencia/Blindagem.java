package com.onipotencia;

import net.minecraft.ChatFormatting;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Blindagem da imortalidade: o que os eventos do jogo não pegam, os mixins (pasta mixin) pegam.
 *
 * - Remoção: discard(), remove(), setRemoved() e die() não funcionam em quem é imortal.
 * - Vida: setHealth() e a escrita direta em DATA_HEALTH_ID nunca deixam a vida abaixo do máximo.
 * - Teleporte: só vale o que é seu (seus comandos, portais em que você entra, pérola, fruta do coro,
 *   renascer e os poderes do próprio mod). /tp de outros, teleportTo() e setPos() de outros mods são desfeitos.
 */
public final class Blindagem {
    private Blindagem() {}

    /** Distância que empurrões do servidor (pistão, colisão) podem mover sem contar como teleporte. */
    private static final double TOLERANCIA = 6.0;
    private static final StackWalker PILHA = StackWalker.getInstance();
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    // ---- Diagnóstico: cada parte marca quando roda pela primeira vez (prova de que o mixin entrou) ----
    public static boolean vRemocao, vVida, vDados, vMorte, vTeleporte, vMovimento;

    // =====================================================================
    // Quem é protegido
    // =====================================================================

    /** Imortal do lado do servidor. Nunca lança erro (é chamado de dentro do código do jogo). */
    public static boolean protegido(Object o) {
        if (!(o instanceof Player p)) return false;
        if (Fim.marcado(p)) return false; // o Fim atravessa a blindagem
        try {
            Level l = p.level();
            if (l == null || l.isClientSide()) return false;
            if (!p.hasData(ModAttachments.ESTADO.get())) return false;
            return ModAttachments.get(p).intocavel();
        } catch (Throwable t) {
            return false;
        }
    }

    // =====================================================================
    // Remoção
    // =====================================================================

    /** true = bloquear esta remoção. */
    public static boolean bloquearRemocao(Object entidade, Entity.RemovalReason motivo) {
        vRemocao = true;
        return motivo != null && motivo.shouldDestroy() && protegido(entidade);
    }

    public static boolean bloquearMorte(Object entidade) {
        vMorte = true;
        return protegido(entidade);
    }

    // =====================================================================
    // Vida
    // =====================================================================

    /** Vida que pode ser escrita: imortal nunca fica abaixo do máximo (nem com NaN). */
    public static float vida(Object entidade, float pedida) {
        vVida = true;
        // vida zerada direto por uma linha que o Yog-Sothoth apagou: não vale
        if ((Float.isNaN(pedida) || pedida <= 0.0F) && entidade instanceof net.minecraft.server.level.ServerPlayer sp
                && MorteContinua.vidaApagada(sp)) {
            float agora = sp.getHealth();
            return agora > 0.0F ? agora : sp.getMaxHealth();
        }
        if (!(entidade instanceof LivingEntity v) || !protegido(v)) return pedida;
        float max = v.getMaxHealth();
        return Float.isNaN(pedida) || pedida < max ? max : pedida;
    }

    private static EntityDataAccessor<?> chaveVida;
    private static boolean chaveVidaLida;
    private static Field campoDono;
    private static boolean campoDonoLido;

    /** O LivingEntity.DATA_HEALTH_ID (lido uma vez por reflexão). */
    public static EntityDataAccessor<?> chaveVida() {
        if (!chaveVidaLida) {
            chaveVidaLida = true;
            try {
                Field f = LivingEntity.class.getDeclaredField("DATA_HEALTH_ID");
                f.setAccessible(true);
                chaveVida = (EntityDataAccessor<?>) f.get(null);
            } catch (Throwable t) {
                LOGGER.warn("[Onipotência] Não achei DATA_HEALTH_ID: {}", t.toString());
            }
        }
        return chaveVida;
    }

    /** A entidade dona de um SynchedEntityData. */
    public static Object donoDosDados(SynchedEntityData dados) {
        if (!campoDonoLido) {
            campoDonoLido = true;
            try {
                for (Field f : SynchedEntityData.class.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                    if (f.getType() == Object.class || !f.getType().isAssignableFrom(Entity.class)) continue;
                    f.setAccessible(true);
                    campoDono = f;
                    break;
                }
            } catch (Throwable t) {
                LOGGER.warn("[Onipotência] Não achei o dono dos dados: {}", t.toString());
            }
        }
        if (campoDono == null) return null;
        try {
            return campoDono.get(dados);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Escrita direta em DATA_HEALTH_ID: devolve o valor que pode ser escrito (ou null = deixar como está). */
    public static Float dadoDeVida(SynchedEntityData dados, EntityDataAccessor<?> chave, Object valor) {
        vDados = true;
        EntityDataAccessor<?> vida = chaveVida();
        if (vida == null || chave != vida || !(valor instanceof Float f)) return null;
        Object dono = donoDosDados(dados);
        if (!(dono instanceof LivingEntity v) || !protegido(v)) return null;
        float max = v.getMaxHealth();
        if (!Float.isNaN(f) && f >= max) return null;
        return max;
    }

    /** Escreve a vida direto no dado sincronizado (o "dano" Infinito Absoluto usa isto). */
    @SuppressWarnings("unchecked")
    public static void escreverVida(LivingEntity v, float valor) {
        EntityDataAccessor<?> vida = chaveVida();
        if (vida == null) {
            v.setHealth(valor);
            return;
        }
        v.getEntityData().set((EntityDataAccessor<Float>) vida, valor);
    }

    // =====================================================================
    // Teleporte
    // =====================================================================

    private record Ancora(ResourceKey<Level> dim, double x, double y, double z) {}

    private static final Map<ServerPlayer, Ancora> ANCORAS = Collections.synchronizedMap(new WeakHashMap<>());
    private static int liberado = 0;
    private static Entity comandoDe;
    private static int comandoTick = -1;

    /** Roda um movimento do próprio mod sem a blindagem atrapalhar. */
    public static void liberar(Acao r) {
        liberado++;
        try {
            r.fazer();
        } finally {
            liberado--;
        }
    }

    /** Chamado no começo de ServerGamePacketListenerImpl.teleport (todo teleporte de jogador passa por lá). true = pode. */
    public static boolean teleporte(ServerPlayer p, double x, double y, double z, Set<RelativeMovement> relativo) {
        vTeleporte = true;
        if (p == null || !protegido(p)) return true;
        double ax = relativo != null && relativo.contains(RelativeMovement.X) ? p.getX() + x : x;
        double ay = relativo != null && relativo.contains(RelativeMovement.Y) ? p.getY() + y : y;
        double az = relativo != null && relativo.contains(RelativeMovement.Z) ? p.getZ() + z : z;
        Ancora a = ANCORAS.get(p);
        boolean perto = a != null && vMovimento && a.dim() == p.level().dimension() && dist2(a, ax, ay, az) <= TOLERANCIA * TOLERANCIA;
        if (a == null || perto || origemPermitida(p, true)) {
            ANCORAS.put(p, new Ancora(p.level().dimension(), ax, ay, az));
            return true;
        }
        // Teleporte forçado: não acontece. Se o servidor já tinha saído do lugar, volta para a âncora.
        if (a.dim() == p.level().dimension() && dist2(a, p.getX(), p.getY(), p.getZ()) > 0.25) {
            liberar(() -> p.connection.teleport(a.x(), a.y(), a.z(), p.getYRot(), p.getXRot()));
        }
        avisar(p);
        return false;
    }

    /** Fim de ServerGamePacketListenerImpl.handleMovePlayer: o movimento que o seu jogo mandou e o servidor aceitou. */
    public static void moveu(ServerPlayer p, double px, double py, double pz) {
        vMovimento = true;
        if (p == null || !protegido(p)) return;
        if (Double.isNaN(px) || p.isPassenger()) return;
        if (Math.abs(p.getX() - px) < 1.0E-3 && Math.abs(p.getY() - py) < 1.0E-3 && Math.abs(p.getZ() - pz) < 1.0E-3) {
            ancorarAqui(p);
        }
    }

    public static void ancorarAqui(ServerPlayer p) {
        ANCORAS.put(p, new Ancora(p.level().dimension(), p.getX(), p.getY(), p.getZ()));
    }

    private static double dist2(Ancora a, double x, double y, double z) {
        double dx = a.x() - x, dy = a.y() - y, dz = a.z() - z;
        return dx * dx + dy * dy + dz * dz;
    }

    /**
     * O movimento é seu? Seus comandos, portais/blocos em que você entrou, pérola, fruta do coro, renascer,
     * desmontar, acordar e qualquer poder do próprio mod.
     */
    private static boolean origemPermitida(ServerPlayer p, boolean viaPacote) {
        if (liberado > 0) return true;
        if (comandoDe == p && p.getServer() != null && comandoTick == p.getServer().getTickCount()) return true;
        try {
            return PILHA.walk(s -> {
                boolean primeiro = true;
                for (StackWalker.StackFrame f : (Iterable<StackWalker.StackFrame>) s::iterator) {
                    String c = f.getClassName();
                    String m = f.getMethodName();
                    if (c.startsWith("com.onipotencia.Blindagem") || c.startsWith("com.onipotencia.mixin")) continue;
                    if (m.contains("onipotencia$")) continue; // o próprio mixin
                    if (viaPacote && c.endsWith("ServerGamePacketListenerImpl") && m.equals("teleport")) continue;
                    if (primeiro && viaPacote && c.endsWith("ServerGamePacketListenerImpl")) {
                        // correções do próprio servidor (anti-trapaça, reenvio): vão para onde você já está
                        if (m.equals("handleMovePlayer") || m.equals("handleMoveVehicle") || m.equals("tick")
                                || m.equals("handleAcceptTeleportPacket") || m.equals("handleTeleportToEntityPacket")
                                || m.equals("resetPosition")) return true;
                    }
                    primeiro = false;
                    if (c.startsWith("com.onipotencia.")) return true;
                    switch (m) {
                        case "handlePortal", "entityInside", "placeNewPlayer", "dismountTo", "dismountVehicle",
                             "stopSleepInBed", "setCamera", "handleTeleportToEntityPacket" -> { return true; }
                        default -> {}
                    }
                    if (c.endsWith("ThrownEnderpearl")) return true;
                    if (c.endsWith("ChorusFruitItem")) return true;
                    if (c.endsWith("PlayerList") && m.equals("respawn")) return true;
                }
                return false;
            });
        } catch (Throwable t) {
            return true; // na dúvida, não trava o jogador
        }
    }

    private static int ultimoAviso = -100;

    private static void avisar(ServerPlayer p) {
        if (p.getServer() == null) return;
        int agora = p.getServer().getTickCount();
        if (agora - ultimoAviso < 40) return;
        ultimoAviso = agora;
        p.displayClientMessage(Desejos.msg("blindagem_tp").withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }

    // ---- Eventos ----

    /** Lembra quem mandou o comando que está rodando agora (o /tp que você mesmo digitou vale). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void aoComando(CommandEvent event) {
        if (event.isCanceled()) return;
        try {
            var fonte = event.getParseResults().getContext().getSource();
            comandoDe = fonte.getEntity();
            comandoTick = fonte.getServer().getTickCount();
        } catch (Throwable t) {
            comandoDe = null;
        }
    }

    /** Mudança de dimensão forçada (por /tp de outro, ou outro mod) não acontece. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void aoViajar(EntityTravelToDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !protegido(p)) return;
        if (origemPermitida(p, false)) return;
        event.setCanceled(true);
        avisar(p);
    }

    @SubscribeEvent
    public static void aoMudarDeDimensao(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !protegido(p)) return;
        if (origemPermitida(p, false)) ancorarAqui(p);
    }

    @SubscribeEvent
    public static void aoRenascer(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) ANCORAS.remove(p);
    }

    /** A cada tick: desfaz setPos()/moveTo() de outros mods e garante que o imortal nunca "está morrendo". */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void aoTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !protegido(p)) return;
        if (p.deathTime > 0) p.deathTime = 0;
        if (p.getHealth() < p.getMaxHealth() || Float.isNaN(p.getHealth())) escreverVida(p, p.getMaxHealth());

        if (!vMovimento) return; // sem saber os seus movimentos, não dá para julgar (e não vamos te puxar à toa)
        Ancora a = ANCORAS.get(p);
        if (a == null || p.isPassenger() || p.isSleeping() || p.isChangingDimension()) {
            ancorarAqui(p);
            return;
        }
        if (a.dim() != p.level().dimension()) {
            ServerLevel volta = p.getServer() == null ? null : p.getServer().getLevel(a.dim());
            if (volta == null) {
                ancorarAqui(p);
                return;
            }
            liberar(() -> p.teleportTo(volta, a.x(), a.y(), a.z(), p.getYRot(), p.getXRot()));
            avisar(p);
            return;
        }
        if (dist2(a, p.getX(), p.getY(), p.getZ()) > TOLERANCIA * TOLERANCIA) {
            liberar(() -> p.connection.teleport(a.x(), a.y(), a.z(), p.getYRot(), p.getXRot()));
            avisar(p);
        }
    }

    // =====================================================================
    // Diagnóstico
    // =====================================================================

    public static String estado() {
        return marca(vRemocao) + " remoção  " + marca(vVida) + " vida  " + marca(vDados) + " dados  "
                + marca(vMorte) + " morte  " + marca(vTeleporte) + " tp  " + marca(vMovimento) + " movimento";
    }

    private static String marca(boolean b) {
        return b ? "✔" : "…";
    }
}
