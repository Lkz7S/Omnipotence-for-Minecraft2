package com.onipotencia;

import com.onipotencia.entity.Corpo;
import com.onipotencia.network.TranscendenciaPayload;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityInLevelCallback;
import net.minecraft.world.level.entity.EntityLookup;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.level.entity.EntityTickList;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

/**
 * O Fim: o ataque absoluto de Azathoth (escrito do zero para este mod).
 *
 * Não é dano. É deixar de existir, em camadas, para que nenhuma proteção segure:
 * 1. Marca na alma: um campo na própria entidade (mixin em Entity). Marcada, o jogo responde que ela está morta para
 *    sempre: getHealth() = 0, isAlive() = false, isDeadOrDying() = true. A Blindagem do imortal e as leis da Transcendência
 *    deixam de valer para ela, e qualquer mod que pergunte a esses métodos ouve "morta".
 * 2. A vida é escrita como 0 direto no dado sincronizado (sem passar por setHealth()).
 * 3. Jogador: morte de verdade, com tela de morte. Se outro mod cancelar a morte, a gente descancela; se o die() for
 *    barrado antes de tudo, a tela de morte é mandada assim mesmo (e renascer funciona, porque a vida dele é 0).
 * 4. Criatura: sai do mundo sem passar por remove(), discard() ou kill(), que outros mods podem reescrever para não sair.
 *    O motivo da remoção é escrito direto no campo, e o lugar dela no mundo é desfeito na hora: some da seção do chunk,
 *    perde o tique, para de ser vista, os clientes apagam. Sem restos: nada cai, slime não se divide.
 *    Depois a saída é conferida: se um mod travou no meio, ela é arrancada à força das listas do mundo, e as barras de
 *    chefe guardadas nela somem. Por 30 segundos ela é caçada: se aparecer de novo (do mesmo jeito ou com o mesmo UUID),
 *    sai de novo.
 * 5. Não volta: o UUID fica proibido de entrar em qualquer mundo de novo (salvo no mundo). Cópias do mesmo tipo que
 *    aparecem perto logo depois (mods que "renascem" com outro UUID) não entram por 1 minuto, e criaturas novas do mesmo
 *    mod ali perto (a "segunda fase" de um chefe) por 10 segundos.
 * 6. Eras: quando Azathoth acorda, o sonho daquele mundo acaba. Toda criatura carrega a era em que entrou no mundo; quem
 *    estava em chunks descarregados, ao carregar de novo, é de uma era que já acabou, e não entra.
 *
 * Só o Onipotente (e os corpos dele) nunca é alvo: quem decide isso é quem chama.
 */
public final class Fim {
    private Fim() {}

    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static final String TAG_ERA = "onipotencia_era";
    private static final int MAX_PROIBIDOS = 50000;

    /** Alguém já foi marcado nesta sessão (os mixins só olham a marca depois disso). */
    public static boolean ALGUM = false;

    public static boolean marcado(Object o) {
        return ALGUM && o instanceof Marcado m && m.onipotencia$fim();
    }

    public static void marcar(Entity e) {
        if (e instanceof Marcado m) {
            ALGUM = true;
            m.onipotencia$marcarFim();
        }
    }

    // =====================================================================
    // O que fica salvo no mundo: UUIDs proibidos e a era de cada dimensão
    // =====================================================================

    static final class Dados extends SavedData {
        static final SavedData.Factory<Dados> FABRICA = new SavedData.Factory<>(Dados::new, Dados::carregar, null);
        final LinkedHashSet<UUID> proibidos = new LinkedHashSet<>();
        final CompoundTag eras = new CompoundTag();

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registros) {
            ListTag l = new ListTag();
            for (UUID u : proibidos) l.add(NbtUtils.createUUID(u));
            tag.put("proibidos", l);
            tag.put("eras", eras.copy());
            return tag;
        }

        static Dados carregar(CompoundTag tag, HolderLookup.Provider registros) {
            Dados d = new Dados();
            ListTag l = tag.getList("proibidos", Tag.TAG_INT_ARRAY);
            for (int i = 0; i < l.size(); i++) {
                try {
                    d.proibidos.add(NbtUtils.loadUUID(l.get(i)));
                } catch (Throwable ignored) {
                    // um UUID estragado não derruba o resto
                }
            }
            CompoundTag e = tag.getCompound("eras");
            for (String k : e.getAllKeys()) d.eras.putInt(k, e.getInt(k));
            return d;
        }
    }

    private static Dados dados;

    private static Dados dados(MinecraftServer server) {
        if (dados == null) dados = server.overworld().getDataStorage().computeIfAbsent(Dados.FABRICA, "onipotencia_fim");
        return dados;
    }

    @SubscribeEvent
    public static void aoIniciar(ServerStartedEvent event) {
        dados = null;
        ECOS.clear();
        CACADA.clear();
        Dados d = dados(event.getServer());
        if (!d.proibidos.isEmpty()) ALGUM = true;
    }

    @SubscribeEvent
    public static void aoParar(ServerStoppedEvent event) {
        dados = null;
        ECOS.clear();
        CACADA.clear();
    }

    public static int era(ServerLevel nivel) {
        return dados(nivel.getServer()).eras.getInt(nivel.dimension().location().toString());
    }

    /** Azathoth acordou neste mundo: a era dele acaba. Quem estava em chunks descarregados não volta. */
    public static void novaEra(ServerLevel nivel) {
        Dados d = dados(nivel.getServer());
        String k = nivel.dimension().location().toString();
        d.eras.putInt(k, d.eras.getInt(k) + 1);
        d.setDirty();
    }

    // =====================================================================
    // O ataque
    // =====================================================================

    /** Quem nunca é atingido pelo Fim, nem pela onda do despertar. */
    public static boolean intocavel(Entity e) {
        if (Hiperespaco.onipotente(e)) return true;
        if (e instanceof Corpo) return true;
        if (e instanceof com.onipotencia.entity.AzathothCoracao) return true; // o coração do próprio Azathoth
        if (e instanceof Player p && p.isSpectator()) return true;
        return false;
    }

    /** A entidade de verdade (um pedaço de um chefe grande vira o chefe inteiro). */
    private static Entity raiz(Entity bruto) {
        return bruto instanceof PartEntity<?> parte && parte.getParent() != null ? parte.getParent() : bruto;
    }

    /** Já acabou de verdade: marcada e fora do mundo (se a saída falhou, ela pode ser atingida de novo). */
    public static boolean acabou(Entity e) {
        return marcado(e) && (e instanceof Player || !noMundo(e));
    }

    /** Faz a entidade deixar de existir. true = acabou agora. */
    public static boolean acabar(Entity bruto, DamageSource fonte) {
        Entity e = raiz(bruto);
        if (e == null || !(e.level() instanceof ServerLevel nivel)) return false;
        if (acabou(e)) return false; // já acabou
        marcar(e);
        if (e instanceof LivingEntity v) {
            Blindagem.escreverVida(v, 0.0F);
            if (v instanceof ServerPlayer p) {
                morrerJogador(p, fonte);
                return true;
            }
        }
        retirar(nivel, e, Entity.RemovalReason.KILLED);
        return true;
    }

    /**
     * Apagamento existencial de uma criatura: some sem morrer e sem deixar nada, pelo mesmo caminho do Fim (sem passar
     * por remove()/discard(), que os chefes de outros mods reescrevem para não sumir), e não volta.
     * true = ela não está mais no mundo.
     */
    public static boolean apagar(Entity bruto) {
        Entity e = raiz(bruto);
        if (e == null || e instanceof Player || !(e.level() instanceof ServerLevel nivel)) return false;
        if (acabou(e)) return true;
        marcar(e);
        retirar(nivel, e, Entity.RemovalReason.DISCARDED);
        return !noMundo(e);
    }

    private static void retirar(ServerLevel nivel, Entity e, Entity.RemovalReason motivo) {
        Vec3 onde = e.position();
        if (e instanceof EnderDragon dragao && dragao.getDragonFight() != null) {
            try {
                dragao.getDragonFight().setDragonKilled(dragao); // o portal de saída e o ovo continuam funcionando
            } catch (Throwable ignored) {
                // nada
            }
        }
        sair(e, motivo);
        proibir(nivel, e, onde);
        cacar(nivel, e);
    }

    private static Entity morrendo;
    private static boolean morreu;

    private static void morrerJogador(ServerPlayer p, DamageSource fonte) {
        // as leis dele somem da tela dele também (senão a tela de morte mostraria corações cheios)
        try {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new TranscendenciaPayload(p.getId(), 0));
        } catch (Throwable ignored) {
            // nada
        }
        Entity antes = morrendo;
        morrendo = p;
        morreu = false;
        try {
            Aniquilacao.morrer(p, fonte);
        } finally {
            morrendo = antes;
        }
        Blindagem.escreverVida(p, 0.0F);
        if (!morreu) {
            // o die() foi barrado antes de tudo: a tela de morte vai assim mesmo
            try {
                p.connection.send(new ClientboundPlayerCombatKillPacket(p.getId(), fonte.getLocalizedDeathMessage(p)));
            } catch (Throwable ignored) {
                // nada
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void aoMorrer(LivingDeathEvent event) {
        if (morrendo != null && event.getEntity() == morrendo) {
            morreu = true;
            if (event.isCanceled()) event.setCanceled(false);
        }
    }

    // ---------------- Sair do mundo sem passar pelos métodos que outros mods reescrevem ----------------

    private static Field campoMotivo, campoEndereco;
    private static boolean camposLidos;

    private static void lerCampos() {
        if (camposLidos) return;
        camposLidos = true;
        for (Field f : Entity.class.getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
            if (f.getType() == Entity.RemovalReason.class && campoMotivo == null) campoMotivo = f;
            else if (f.getType() == EntityInLevelCallback.class && campoEndereco == null) campoEndereco = f;
        }
        try {
            if (campoMotivo != null) campoMotivo.setAccessible(true);
            if (campoEndereco != null) campoEndereco.setAccessible(true);
        } catch (Throwable t) {
            LOGGER.warn("[Onipotência] O Fim não conseguiu abrir os campos de remoção: {}", t.toString());
            campoMotivo = null;
            campoEndereco = null;
        }
    }

    static void sair(Entity e) {
        sair(e, Entity.RemovalReason.KILLED);
    }

    /**
     * Tira a entidade do mundo e confere. 1) O caminho do próprio jogo, direto no lugar dela (sem remove()/discard());
     * 2) se ela continuar lá (um mod que trava a saída no meio), setRemoved(); 3) se ainda continuar, ela é arrancada
     * à força das listas do mundo (quem tica, quem é visto, a seção do chunk). No fim os jogadores recebem o "sumiu",
     * e as barras de chefe dela são apagadas.
     */
    static void sair(Entity e, Entity.RemovalReason motivo) {
        try {
            e.stopRiding();
        } catch (Throwable ignored) {
            // nada
        }
        try {
            e.ejectPassengers();
        } catch (Throwable ignored) {
            // nada
        }
        lerCampos();
        EntityInLevelCallback endereco = null;
        try {
            if (campoMotivo != null && campoMotivo.get(e) == null) campoMotivo.set(e, motivo);
            if (campoEndereco != null) endereco = (EntityInLevelCallback) campoEndereco.get(e);
        } catch (Throwable ignored) {
            // nada
        }
        if (endereco != null && endereco != EntityInLevelCallback.NULL) {
            try {
                endereco.onRemove(motivo);
            } catch (Throwable t) {
                LOGGER.debug("[Onipotência] Fim: saída direta falhou para {}: {}", e, t.toString());
            }
        }
        if (noMundo(e)) {
            try {
                e.setRemoved(motivo);
            } catch (Throwable t) {
                LOGGER.debug("[Onipotência] Fim: setRemoved falhou para {}: {}", e, t.toString());
            }
        }
        if (e.level() instanceof ServerLevel nivel) {
            if (noMundo(e)) arrancar(nivel, e);
            avisarClientes(nivel, e);
        }
        limparBarras(e);
        if (noMundo(e)) LOGGER.warn("[Onipotência] O Fim não conseguiu tirar {} do mundo", e);
    }

    /** Ainda está no mundo (o mundo ainda acha ela pelo número, ou ela ainda tem lugar numa seção do chunk)? */
    public static boolean noMundo(Entity e) {
        if (!(e.level() instanceof ServerLevel nivel)) return false;
        try {
            if (nivel.getEntity(e.getId()) == e) return true;
        } catch (Throwable ignored) {
            // nada
        }
        lerCampos();
        try {
            if (campoEndereco != null) {
                Object c = campoEndereco.get(e);
                return c != null && c != EntityInLevelCallback.NULL;
            }
        } catch (Throwable ignored) {
            // nada
        }
        return false;
    }

    // ---- O último recurso: arrancar das listas do mundo ----

    private static Field campoGerente, campoTiques, campoNavegando, campoUuids, campoVisiveis, campoSecoes;
    private static boolean internosLidos;

    private static Field campoPorTipo(Class<?> dono, Class<?> tipo) {
        for (Field f : dono.getDeclaredFields()) {
            if (!java.lang.reflect.Modifier.isStatic(f.getModifiers()) && f.getType() == tipo) {
                try {
                    f.setAccessible(true);
                    return f;
                } catch (Throwable t) {
                    return null;
                }
            }
        }
        return null;
    }

    private static Field campoPorNome(Class<?> dono, String nome) {
        try {
            Field f = dono.getDeclaredField(nome);
            f.setAccessible(true);
            return f;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void lerInternos() {
        if (internosLidos) return;
        internosLidos = true;
        campoGerente = campoPorTipo(ServerLevel.class, PersistentEntitySectionManager.class);
        campoTiques = campoPorTipo(ServerLevel.class, EntityTickList.class);
        campoNavegando = campoPorNome(ServerLevel.class, "navigatingMobs");
        if (campoNavegando == null) campoNavegando = campoPorTipo(ServerLevel.class, java.util.Set.class); // o único Set<…> declarado
        campoVisiveis = campoPorTipo(PersistentEntitySectionManager.class, EntityLookup.class);
        campoSecoes = campoPorTipo(PersistentEntitySectionManager.class, EntitySectionStorage.class);
        campoUuids = campoPorNome(PersistentEntitySectionManager.class, "knownUuids");
        if (campoUuids == null) campoUuids = campoPorTipo(PersistentEntitySectionManager.class, java.util.Set.class); // o único Set<…> declarado
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void arrancar(ServerLevel nivel, Entity e) {
        lerInternos();
        try {
            if (campoTiques != null) ((EntityTickList) campoTiques.get(nivel)).remove(e);
        } catch (Throwable ignored) {
            // nada
        }
        try {
            nivel.getChunkSource().removeEntity(e); // para de ser vista: os jogadores recebem o "sumiu"
        } catch (Throwable ignored) {
            // nada
        }
        try {
            if (e instanceof Mob && campoNavegando != null) ((java.util.Set) campoNavegando.get(nivel)).remove(e);
        } catch (Throwable ignored) {
            // nada
        }
        try {
            Object gerente = campoGerente == null ? null : campoGerente.get(nivel);
            if (gerente != null) {
                if (campoVisiveis != null) ((EntityLookup) campoVisiveis.get(gerente)).remove(e);
                if (campoSecoes != null) {
                    EntitySection secao = ((EntitySectionStorage) campoSecoes.get(gerente)).getSection(SectionPos.asLong(e.blockPosition()));
                    if (secao != null) secao.remove(e);
                }
                if (campoUuids != null) ((java.util.Set) campoUuids.get(gerente)).remove(e.getUUID());
            }
        } catch (Throwable ignored) {
            // nada
        }
        try {
            if (campoEndereco != null) campoEndereco.set(e, EntityInLevelCallback.NULL);
        } catch (Throwable ignored) {
            // nada
        }
    }

    /** Os jogadores apagam ela (e os pedaços dela) da tela, mesmo que o mundo não tenha avisado. */
    private static void avisarClientes(ServerLevel nivel, Entity e) {
        try {
            it.unimi.dsi.fastutil.ints.IntArrayList ids = new it.unimi.dsi.fastutil.ints.IntArrayList();
            ids.add(e.getId());
            if (e.isMultipartEntity() && e.getParts() != null) {
                for (PartEntity<?> parte : e.getParts()) ids.add(parte.getId());
            }
            ClientboundRemoveEntitiesPacket pacote = new ClientboundRemoveEntitiesPacket(ids);
            for (ServerPlayer p : nivel.players()) p.connection.send(pacote);
        } catch (Throwable ignored) {
            // nada
        }
    }

    /** As barras de chefe guardadas na própria criatura (de qualquer mod) somem da tela de todo mundo. */
    private static void limparBarras(Entity e) {
        for (Class<?> c = e.getClass(); c != null && c != Entity.class; c = c.getSuperclass()) {
            Field[] campos;
            try {
                campos = c.getDeclaredFields();
            } catch (Throwable t) {
                continue;
            }
            for (Field f : campos) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !ServerBossEvent.class.isAssignableFrom(f.getType())) continue;
                try {
                    f.setAccessible(true);
                    Object barra = f.get(e);
                    if (barra instanceof ServerBossEvent b) {
                        b.removeAllPlayers();
                        b.setVisible(false);
                    }
                } catch (Throwable ignored) {
                    // nada
                }
            }
        }
    }

    // ---- A caçada: por alguns segundos, quem acabou é procurado; se aparecer de novo no mundo, sai de novo ----

    private record Caca(Entity entidade, UUID id, ResourceKey<Level> mundo, Entity.RemovalReason motivo, long ate) {}

    private static final List<Caca> CACADA = new ArrayList<>();

    private static void cacar(ServerLevel nivel, Entity e) {
        if (e instanceof Player) return;
        CACADA.add(new Caca(e, e.getUUID(), nivel.dimension(),
                e.getRemovalReason() != null ? e.getRemovalReason() : Entity.RemovalReason.KILLED, nivel.getGameTime() + 600));
        if (CACADA.size() > 2000) CACADA.remove(0);
    }

    private static void tickCacada(MinecraftServer server) {
        if (CACADA.isEmpty()) return;
        long agora = server.overworld().getGameTime();
        Iterator<Caca> it = CACADA.iterator();
        List<Entity> denovo = new ArrayList<>();
        while (it.hasNext()) {
            Caca c = it.next();
            if (agora > c.ate()) {
                it.remove();
                continue;
            }
            if (noMundo(c.entidade())) denovo.add(c.entidade());
            for (ServerLevel nivel : server.getAllLevels()) {
                Entity outra = nivel.getEntity(c.id());
                if (outra != null && outra != c.entidade()) denovo.add(outra);
            }
        }
        for (Entity e : denovo) {
            marcar(e);
            if (e instanceof LivingEntity v) Blindagem.escreverVida(v, 0.0F);
            sair(e, Entity.RemovalReason.KILLED);
        }
    }

    // ---------------- Não volta ----------------

    /**
     * O eco de quem acabou: chefes de outros mods que "renascem" (com outro UUID, outra fase, ou o mod trazendo de volta
     * depois) não entram. Do mesmo tipo, perto de onde acabou, por 1 minuto; do mesmo mod (a segunda fase, os pedaços),
     * perto, por 10 segundos.
     */
    private record Eco(EntityType<?> tipo, String mod, ResourceKey<Level> mundo, Vec3 onde, long ateTipo, long ateMod) {}

    private static final List<Eco> ECOS = new ArrayList<>();

    private static void proibir(ServerLevel nivel, Entity e, Vec3 onde) {
        if (e instanceof Player) return;
        Dados d = dados(nivel.getServer());
        d.proibidos.remove(e.getUUID());
        d.proibidos.add(e.getUUID());
        if (d.proibidos.size() > MAX_PROIBIDOS) {
            Iterator<UUID> it = d.proibidos.iterator();
            while (d.proibidos.size() > MAX_PROIBIDOS && it.hasNext()) {
                it.next();
                it.remove();
            }
        }
        d.setDirty();
        if (!(e instanceof LivingEntity)) return;
        String mod = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace();
        long agora = nivel.getGameTime();
        boolean semFamilia = mod.equals("minecraft") || mod.equals(Onipotencia.MODID);
        ECOS.add(new Eco(e.getType(), semFamilia ? null : mod, nivel.dimension(), onde, agora + 1200, agora + 200));
        if (ECOS.size() > 500) ECOS.remove(0);
    }

    public static boolean proibido(Entity e) {
        if (e instanceof Player) return false;
        if (marcado(e)) return true;
        if (dados == null || !ALGUM) return false;
        return dados.proibidos.contains(e.getUUID());
    }

    private static boolean eco(Entity e, ServerLevel nivel) {
        if (ECOS.isEmpty() || !(e instanceof LivingEntity)) return false;
        long agora = nivel.getGameTime();
        String mod = null;
        for (Eco c : ECOS) {
            if (c.mundo() != nivel.dimension()) continue;
            double d2 = e.position().distanceToSqr(c.onde());
            if (c.tipo() == e.getType() && c.ateTipo() >= agora && d2 < 128 * 128) return true;
            if (c.mod() != null && c.ateMod() >= agora && d2 < 96 * 96) {
                if (mod == null) mod = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace();
                if (mod.equals(c.mod())) return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void aoTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 2 == 0) tickCacada(server);
        if (ECOS.isEmpty() || server.getTickCount() % 20 != 0) return;
        long agora = server.overworld().getGameTime();
        ECOS.removeIf(c -> c.ateTipo() < agora - 200);
    }

    /** Toda entidade que entra num mundo: o Fim confere se ela ainda existe. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void aoEntrar(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel nivel)) return;
        Entity e = event.getEntity();
        if (e instanceof Player) return;
        // (o eco só barra quem nasce agora: quem vem do disco é de antes)
        if (proibido(e) || (ALGUM && !event.loadedFromDisk() && eco(e, nivel))) {
            event.setCanceled(true);
            return;
        }
        if (!(e instanceof LivingEntity) || e instanceof ArmorStand || e instanceof Corpo) return;
        int era = era(nivel);
        CompoundTag pd = e.getPersistentData();
        if (event.loadedFromDisk() && pd.contains(TAG_ERA) && pd.getInt(TAG_ERA) < era) {
            // de um sonho que já acabou
            event.setCanceled(true);
            return;
        }
        if (!pd.contains(TAG_ERA) || pd.getInt(TAG_ERA) != era) pd.putInt(TAG_ERA, era);
    }

    /**
     * Quem já estava carregado mas fora de alcance quando a era acabou (a borda dos chunks carregados) não recebe a onda
     * nem passa pela entrada de novo: de vez em quando, cada criatura confere a própria era.
     */
    @SubscribeEvent
    public static void aoTickDaCriatura(EntityTickEvent.Pre event) {
        Entity e = event.getEntity();
        if (e.tickCount % 40 != 7 || dados == null || dados.eras.isEmpty() || !(e.level() instanceof ServerLevel nivel)) return;
        if (!(e instanceof LivingEntity) || e instanceof Player || e instanceof ArmorStand || e instanceof Corpo) return;
        CompoundTag pd = e.getPersistentData();
        if (!pd.contains(TAG_ERA)) return;
        if (pd.getInt(TAG_ERA) < era(nivel) && acabar(e, Aniquilacao.fonteSemAtacante(nivel, Aniquilacao.DESPERTAR))) {
            event.setCanceled(true); // já não existe: este tique não acontece
        }
    }

    /** Se outro mod descancelar a entrada de quem acabou, não vale. */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void aoEntrarPorUltimo(EntityJoinLevelEvent event) {
        if (event.isCanceled() || event.getLevel().isClientSide()) return;
        if (proibido(event.getEntity())) event.setCanceled(true);
    }

    /** Lista de quem está no mundo agora (cópia: o Fim muda a lista enquanto anda por ela). */
    static List<Entity> todas(ServerLevel nivel) {
        List<Entity> l = new ArrayList<>();
        for (Entity e : nivel.getAllEntities()) l.add(e);
        return l;
    }

    /** Usado no diagnóstico. */
    public static String estado() {
        lerCampos();
        return (campoMotivo != null ? "✔" : "…") + " motivo  " + (campoEndereco != null ? "✔" : "…") + " endereço  "
                + (dados == null ? 0 : dados.proibidos.size()) + " proibidos";
    }
}
