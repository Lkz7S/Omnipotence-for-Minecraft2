package com.onipotencia;

import com.onipotencia.network.LeisPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * As leis do mundo, que o Onipotente reescreve: o fogo não queima, a água queima, o leite não pode ser bebido,
 * explosões não quebram blocos, a gravidade a favor do Onipotente, a velocidade do tempo...
 * Ficam salvas no mundo e são mandadas para os jogadores (o cliente precisa saber para prever a física).
 */
public final class Leis {
    private Leis() {}

    public static final int FOGO_NAO_QUEIMA = 1, LAVA_NAO_QUEIMA = 1 << 1, AGUA_QUEIMA = 1 << 2, CHUVA_QUEIMA = 1 << 3,
            AGUA_CURA = 1 << 4, FOGO_CURA = 1 << 5, LEITE_PROIBIDO = 1 << 6, COMIDA_PROIBIDA = 1 << 7, POCOES_PROIBIDAS = 1 << 8,
            EXPLOSOES_NAO_QUEBRAM = 1 << 9, QUEDA_NAO_MACHUCA = 1 << 10, MOBS_PACIFICOS = 1 << 11, LAVA_CURA = 1 << 12;
    private static final int[] BITS = {FOGO_NAO_QUEIMA, LAVA_NAO_QUEIMA, AGUA_QUEIMA, CHUVA_QUEIMA, AGUA_CURA, FOGO_CURA,
            LEITE_PROIBIDO, COMIDA_PROIBIDA, POCOES_PROIBIDAS, EXPLOSOES_NAO_QUEBRAM, QUEDA_NAO_MACHUCA, MOBS_PACIFICOS, LAVA_CURA};
    private static final String[] NOMES = {"fogo_nao_queima", "lava_nao_queima", "agua_queima", "chuva_queima", "agua_cura",
            "fogo_cura", "leite_proibido", "comida_proibida", "pocoes_proibidas", "explosoes_nao_quebram", "queda_nao_machuca",
            "mobs_pacificos", "lava_cura"};

    /** Gravidade: normal, puxando para o Onipotente, empurrando para longe dele, ou "a favor" (inimigos esmagados, itens vêm). */
    public static final int GRAV_NORMAL = 0, GRAV_PARA_MIM = 1, GRAV_LONGE = 2, GRAV_FAVOR = 3;

    // O estado atual (o mesmo no servidor e no cliente, exceto "isento", que é de cada jogador).
    public static volatile int regras = 0;
    public static volatile float gravidade = 1.0F;
    public static volatile int modo = GRAV_NORMAL;
    public static volatile double cx, cy, cz, raio = 48;
    public static volatile boolean observador = false;
    /** No cliente: o jogador deste computador não sofre a gravidade mudada (é Onipotente). */
    public static volatile boolean isentoCliente = false;
    private static volatile Set<Item> proibidos = Set.of();
    private static UUID dono;

    public static boolean tem(int bit) {
        return (regras & bit) != 0;
    }

    public static boolean observador() {
        return observador;
    }

    // =====================================================================
    // Salvo no mundo
    // =====================================================================

    public static final class Dados extends SavedData {
        public static final SavedData.Factory<Dados> FABRICA = new SavedData.Factory<>(Dados::new, Dados::carregar, null);
        int regras;
        float gravidade = 1.0F;
        int modo;
        UUID dono;
        double raio = 48;
        boolean observador;
        final Set<ResourceLocation> proibidos = new HashSet<>();
        final Map<Block, Representacoes.Rep> repTipo = new IdentityHashMap<>();

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registros) {
            tag.putInt("regras", regras);
            tag.putFloat("gravidade", gravidade);
            tag.putInt("modo", modo);
            if (dono != null) tag.putUUID("dono", dono);
            tag.putDouble("raio", raio);
            tag.putBoolean("observador", observador);
            ListTag l = new ListTag();
            for (ResourceLocation r : proibidos) l.add(StringTag.valueOf(r.toString()));
            tag.put("proibidos", l);
            ListTag reps = new ListTag();
            for (Map.Entry<Block, Representacoes.Rep> e : repTipo.entrySet()) {
                CompoundTag r = e.getValue().salvar();
                r.putString("bloco", BuiltInRegistries.BLOCK.getKey(e.getKey()).toString());
                reps.add(r);
            }
            tag.put("rep_tipo", reps);
            return tag;
        }

        public static Dados carregar(CompoundTag tag, HolderLookup.Provider registros) {
            Dados d = new Dados();
            d.regras = tag.getInt("regras");
            d.gravidade = tag.contains("gravidade") ? tag.getFloat("gravidade") : 1.0F;
            d.modo = tag.getInt("modo");
            if (tag.hasUUID("dono")) d.dono = tag.getUUID("dono");
            d.raio = tag.contains("raio") ? tag.getDouble("raio") : 48;
            d.observador = tag.getBoolean("observador");
            ListTag l = tag.getList("proibidos", Tag.TAG_STRING);
            for (int i = 0; i < l.size(); i++) {
                ResourceLocation r = ResourceLocation.tryParse(l.getString(i));
                if (r != null) d.proibidos.add(r);
            }
            ListTag reps = tag.getList("rep_tipo", Tag.TAG_COMPOUND);
            for (int i = 0; i < reps.size(); i++) {
                CompoundTag r = reps.getCompound(i);
                Block b = Camadas.blocoDe(ResourceLocation.tryParse(r.getString("bloco")));
                Representacoes.Rep rep = Representacoes.Rep.carregar(r);
                if (b != null && rep != null) d.repTipo.put(b, rep);
            }
            return d;
        }
    }

    private static Dados dados;

    public static Dados dados(MinecraftServer server) {
        if (dados == null) dados = server.overworld().getDataStorage().computeIfAbsent(Dados.FABRICA, "onipotencia_leis");
        return dados;
    }

    public static void esquecer() {
        dados = null;
        regras = 0;
        gravidade = 1.0F;
        modo = GRAV_NORMAL;
        observador = false;
        proibidos = Set.of();
        dono = null;
        Representacoes.definirTipos(Map.of());
    }

    @SubscribeEvent
    public static void aoParar(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        esquecer();
        Camadas.esquecer();
        Hiperespaco.esquecer();
    }

    /** 8ª dimensão: o que o bloco solta vem da representação dele. */
    @SubscribeEvent
    public static void aoSoltar(net.neoforged.neoforge.event.level.BlockDropsEvent event) {
        if (!Hiperespaco.ATIVO) return;
        Camadas c = Camadas.seCarregada(event.getLevel());
        Representacoes.Rep r = Representacoes.de(event.getState(), event.getPos().asLong(), c == null ? null : c.repPos);
        if (r == null || r.drop() == null) return;
        if (r.drop() == Items.AIR) {
            event.getDrops().clear();
            return;
        }
        for (ItemEntity ie : event.getDrops()) {
            ItemStack s = ie.getItem();
            ie.setItem(new ItemStack(r.drop(), Math.max(1, Math.min(s.getCount(), new ItemStack(r.drop()).getMaxStackSize()))));
        }
    }

    @SubscribeEvent
    public static void aoIniciar(ServerStartedEvent event) {
        Camadas.esquecer();
        dados = null;
        // carrega as camadas de cada dimensão já (a 6ª dimensão começa a gravar a história desde o início)
        for (ServerLevel nivel : event.getServer().getAllLevels()) Camadas.de(nivel);
        Dados d = dados(event.getServer());
        aplicar(d);
        Representacoes.definirTipos(d.repTipo);
    }

    private static void aplicar(Dados d) {
        regras = d.regras;
        gravidade = d.gravidade;
        modo = d.modo;
        dono = d.dono;
        raio = d.raio;
        observador = d.observador;
        Set<Item> s = new HashSet<>();
        for (ResourceLocation r : d.proibidos) if (BuiltInRegistries.ITEM.containsKey(r)) s.add(BuiltInRegistries.ITEM.get(r));
        proibidos = s;
        if (observador) Hiperespaco.ATIVO = true;
    }

    private static void mudou(MinecraftServer server) {
        Dados d = dados(server);
        d.setDirty();
        aplicar(d);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) sincronizar(p);
    }

    public static void sincronizar(ServerPlayer p) {
        int[] ids = new int[proibidos.size()];
        int i = 0;
        for (Item it : proibidos) ids[i++] = BuiltInRegistries.ITEM.getId(it);
        PacketDistributor.sendToPlayer(p, new LeisPayload(regras, gravidade, modo, cx, cy, cz, raio, Hiperespaco.onipotente(p),
                observador, ids));
    }

    /** No cliente: chegou o pacote. */
    public static void receber(LeisPayload l) {
        regras = l.regras();
        gravidade = l.gravidade();
        modo = l.modo();
        cx = l.cx();
        cy = l.cy();
        cz = l.cz();
        raio = l.raio();
        isentoCliente = l.isento();
        observador = l.observador();
        Set<Item> s = new HashSet<>();
        for (int id : l.proibidos()) s.add(BuiltInRegistries.ITEM.byId(id));
        proibidos = s;
    }

    public static void definirRepresentacoesDeTipo(MinecraftServer server, Map<Block, Representacoes.Rep> novas) {
        Dados d = dados(server);
        d.repTipo.clear();
        d.repTipo.putAll(novas);
        d.setDirty();
        Representacoes.definirTipos(novas);
    }

    public static void definirObservador(ServerPlayer p, boolean ligar) {
        Dados d = dados(p.serverLevel().getServer());
        d.observador = ligar;
        mudou(p.serverLevel().getServer());
        Desejos.ok(p, ligar ? "observador_on" : "observador_off");
    }

    // =====================================================================
    // Gravidade (mixin em Entity#getGravity)
    // =====================================================================

    private static boolean isento(Entity e) {
        if (!(e instanceof Player p)) return false;
        if (p.level().isClientSide()) return isentoCliente && p.isLocalPlayer();
        return Hiperespaco.onipotente(p);
    }

    private static boolean noCampo(Entity e) {
        double dx = e.getX() - cx, dy = e.getY() - cy, dz = e.getZ() - cz;
        return dx * dx + dy * dy + dz * dz < raio * raio;
    }

    public static double gravidade(Entity e, double g) {
        float mult = gravidade;
        int m = modo;
        if (mult == 1.0F && m == GRAV_NORMAL) return g;
        if (isento(e)) return g;
        double r = g * mult;
        if (m == GRAV_FAVOR && e instanceof Enemy) r = Math.abs(g) * 5;
        else if ((m == GRAV_PARA_MIM || m == GRAV_LONGE) && noCampo(e)) r = 0; // dentro do campo quem manda é o Onipotente
        else if (m == GRAV_FAVOR && (e instanceof ItemEntity || e instanceof ExperienceOrb) && noCampo(e)) r = 0;
        return r;
    }

    @SubscribeEvent
    public static void aoTickEntidade(EntityTickEvent.Post event) {
        int rg = regras;
        int m = modo;
        if (rg == 0 && m == GRAV_NORMAL) return;
        Entity e = event.getEntity();
        if (e.level().isClientSide()) return;
        if (m != GRAV_NORMAL && dono != null && !isento(e) && noCampo(e)) {
            Vec3 para = new Vec3(cx - e.getX(), cy + 1 - e.getY(), cz - e.getZ());
            double d = para.length();
            if (d > 1.5) {
                boolean puxa = m == GRAV_PARA_MIM || (m == GRAV_FAVOR && (e instanceof ItemEntity || e instanceof ExperienceOrb));
                boolean empurra = m == GRAV_LONGE;
                if (puxa || empurra) {
                    Vec3 v = para.scale((puxa ? 0.09 : -0.09) / d);
                    e.setDeltaMovement(e.getDeltaMovement().scale(0.9).add(v));
                    if (e instanceof ServerPlayer) e.hurtMarked = true;
                    e.resetFallDistance();
                }
            }
        }
        if (rg == 0 || !(e instanceof LivingEntity v) || isento(v)) return;
        if (tem(FOGO_NAO_QUEIMA | FOGO_CURA) && v.isOnFire() && !v.isInLava()) v.clearFire();
        if (tem(LAVA_NAO_QUEIMA | LAVA_CURA) && v.isInLava()) v.clearFire();
        boolean naAgua = v.isInWater();
        if (tem(AGUA_QUEIMA) && naAgua && v.tickCount % 10 == 0) queimar(v);
        if (tem(CHUVA_QUEIMA) && !naAgua && v.isInWaterOrRain() && v.tickCount % 10 == 0) queimar(v);
        if (v.tickCount % 20 == 0) {
            if (tem(AGUA_CURA) && naAgua) v.heal(2.0F);
            if (tem(LAVA_CURA) && v.isInLava()) v.heal(2.0F);
        }
    }

    private static void queimar(LivingEntity v) {
        v.hurt(v.damageSources().inFire(), 2.0F);
        if (v.level() instanceof ServerLevel nivel) {
            nivel.sendParticles(ParticleTypes.LARGE_SMOKE, v.getX(), v.getY() + v.getBbHeight() / 2, v.getZ(), 4, 0.3, 0.3, 0.3, 0.01);
            if (v.tickCount % 40 == 0) nivel.playSound(null, v.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.NEUTRAL, 0.5F, 1.4F);
        }
    }

    /** Chamado pelo mixin de BaseFireBlock#entityInside: true = o fogo não faz nada com ela. */
    public static boolean fogoInofensivo(Entity e) {
        if (!tem(FOGO_NAO_QUEIMA | FOGO_CURA)) return false;
        if (tem(FOGO_CURA) && e instanceof LivingEntity v && !e.level().isClientSide() && e.tickCount % 20 == 0) v.heal(2.0F);
        return true;
    }

    /** Chamado pelo mixin de Entity#lavaHurt. */
    public static boolean lavaInofensiva(Entity e) {
        return tem(LAVA_NAO_QUEIMA | LAVA_CURA);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void aoSerFerido(LivingIncomingDamageEvent event) {
        if (regras == 0) return;
        DamageSource f = event.getSource();
        if (tem(FOGO_NAO_QUEIMA | FOGO_CURA) && (f.is(DamageTypes.IN_FIRE) || f.is(DamageTypes.ON_FIRE) || f.is(DamageTypes.CAMPFIRE)
                || f.is(DamageTypes.HOT_FLOOR))) {
            if (!(tem(AGUA_QUEIMA | CHUVA_QUEIMA) && event.getEntity().isInWaterOrRain())) event.setCanceled(true);
        }
        if (tem(LAVA_NAO_QUEIMA | LAVA_CURA) && f.is(DamageTypes.LAVA)) event.setCanceled(true);
        if (tem(MOBS_PACIFICOS) && f.getEntity() instanceof Mob) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void aoMirar(LivingChangeTargetEvent event) {
        if (tem(MOBS_PACIFICOS) && event.getEntity() instanceof Mob && event.getNewAboutToBeSetTarget() != null) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void aoCair(LivingFallEvent event) {
        if (tem(QUEDA_NAO_MACHUCA)) event.setDamageMultiplier(0.0F);
    }

    @SubscribeEvent
    public static void aoExplodir(ExplosionEvent.Detonate event) {
        if (tem(EXPLOSOES_NAO_QUEBRAM)) event.getAffectedBlocks().clear();
    }

    private static boolean proibido(ItemStack s) {
        if (s.isEmpty()) return false;
        if (tem(LEITE_PROIBIDO) && s.is(Items.MILK_BUCKET)) return true;
        if (tem(COMIDA_PROIBIDA) && s.has(DataComponents.FOOD)) return true;
        if (tem(POCOES_PROIBIDAS) && s.getItem() instanceof PotionItem) return true;
        Set<Item> p = proibidos;
        return !p.isEmpty() && p.contains(s.getItem());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void aoComecarAUsar(LivingEntityUseItemEvent.Start event) {
        if (proibido(event.getItem()) && !isento(event.getEntity())) {
            event.setCanceled(true);
            avisar(event.getEntity());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void aoUsarItem(PlayerInteractEvent.RightClickItem event) {
        if (proibido(event.getItemStack()) && !isento(event.getEntity())) {
            event.setCanceled(true);
            avisar(event.getEntity());
        }
    }

    private static void avisar(Entity e) {
        if (e instanceof ServerPlayer p) p.displayClientMessage(Desejos.msg("lei_proibe").withStyle(ChatFormatting.GOLD), true);
    }

    @SubscribeEvent
    public static void aoTickServidor(ServerTickEvent.Post event) {
        if (modo == GRAV_NORMAL || dono == null) return;
        ServerPlayer p = event.getServer().getPlayerList().getPlayer(dono);
        if (p == null) return;
        boolean mexeu = Math.abs(p.getX() - cx) + Math.abs(p.getY() - cy) + Math.abs(p.getZ() - cz) > 0.5;
        cx = p.getX();
        cy = p.getY();
        cz = p.getZ();
        if (mexeu && event.getServer().getTickCount() % 10 == 0) {
            for (ServerPlayer outro : event.getServer().getPlayerList().getPlayers()) sincronizar(outro);
        }
    }

    // =====================================================================
    // Pedidos
    // =====================================================================

    private static final String[] NEGA = {" nao ", " not ", " dont ", " doesnt ", " no ", " nunca ", " never ", " sem ", " without ", " sin "};
    private static final String[] PROIBE = {" nao pode", " nao podem", " proib", " forbid", " cannot", " cant ", " can not",
            " no se puede", " no se pueden", " ninguem pode", " nadie puede", " nobody can", " no one can", " prohib", " nao da para"};
    private static final String[] LIBERA = {" liber", " allow", " permit", " pode ser", " podem ser", " can be", " se puede ",
            " de novo", " again", " volta a", " voltam a", " vuelve a"};

    private static boolean nega(Desejos.Pedido d) {
        return !d.ligar() || d.tem(NEGA);
    }

    public static void comando(ServerPlayer p, Desejos.Pedido d) {
        MinecraftServer server = p.serverLevel().getServer();
        Dados dd = dados(server);
        if (d.tem(" leis normais", " restaurar as leis", " restaure as leis", " leis originais", " normal laws", " reset laws",
                " leyes normales", " restaurar las leyes")) {
            dd.regras = 0;
            dd.proibidos.clear();
            dd.gravidade = 1.0F;
            dd.modo = GRAV_NORMAL;
            mudou(server);
            Desejos.ok(p, "leis_restauradas");
            return;
        }
        int antes = dd.regras;
        boolean fogo = d.tem(" fogo", " fire", " fuego"), lava = d.tem(" lava"), agua = d.tem(" agua", " water"),
                chuva = d.tem(" chuva", " rain", " lluvia");
        boolean queima = d.tem(" queim", " burn", " quem", " machuc", " hurt", " dan"), cura = d.tem(" cura", " heal", " regenera");
        boolean negado = nega(d);
        boolean feito = false;
        if (queima || cura) {
            if (fogo) {
                if (cura) dd.regras = negado ? dd.regras & ~FOGO_CURA : dd.regras | FOGO_CURA;
                else dd.regras = negado ? dd.regras | FOGO_NAO_QUEIMA : dd.regras & ~(FOGO_NAO_QUEIMA | FOGO_CURA);
                feito = true;
            }
            if (lava) {
                if (cura) dd.regras = negado ? dd.regras & ~LAVA_CURA : dd.regras | LAVA_CURA;
                else dd.regras = negado ? dd.regras | LAVA_NAO_QUEIMA : dd.regras & ~(LAVA_NAO_QUEIMA | LAVA_CURA);
                feito = true;
            }
            if (agua) {
                if (cura) dd.regras = negado ? dd.regras & ~AGUA_CURA : dd.regras | AGUA_CURA;
                else dd.regras = negado ? dd.regras & ~AGUA_QUEIMA : dd.regras | AGUA_QUEIMA;
                feito = true;
            }
            if (chuva) {
                dd.regras = negado ? dd.regras & ~CHUVA_QUEIMA : dd.regras | CHUVA_QUEIMA;
                feito = true;
            }
        }
        boolean proibe = d.tem(PROIBE) || (negado && d.tem(" beb", " drink", " beber", " com", " eat", " usa", " use"));
        boolean libera = d.tem(LIBERA) && !d.tem(" nao pode", " cannot", " cant ", " no se puede");
        if (proibe || libera) {
            boolean ligar = proibe && !libera;
            if (d.tem(" leite", " milk", " leche")) {
                dd.regras = ligar ? dd.regras | LEITE_PROIBIDO : dd.regras & ~LEITE_PROIBIDO;
                feito = true;
            } else if (d.tem(" poc", " potion", " pocion")) {
                dd.regras = ligar ? dd.regras | POCOES_PROIBIDAS : dd.regras & ~POCOES_PROIBIDAS;
                feito = true;
            } else if (d.tem(" comida", " comer", " food", " eat ", " comidas")) {
                dd.regras = ligar ? dd.regras | COMIDA_PROIBIDA : dd.regras & ~COMIDA_PROIBIDA;
                feito = true;
            } else {
                Item it = Alvos.itemCitado(d.texto(), d.idioma());
                if (it != null && it != Items.AIR) {
                    ResourceLocation rl = BuiltInRegistries.ITEM.getKey(it);
                    if (ligar) dd.proibidos.add(rl);
                    else dd.proibidos.remove(rl);
                    feito = true;
                }
            }
        }
        if (d.tem(" explos")) {
            boolean naoQuebra = d.tem(" nao quebr", " nao destr", " dont break", " do not break", " no romp", " no destru", " sem quebrar");
            dd.regras = naoQuebra ? dd.regras | EXPLOSOES_NAO_QUEBRAM : dd.regras & ~EXPLOSOES_NAO_QUEBRAM;
            feito = true;
        }
        if (d.tem(" queda", " fall", " caida")) {
            boolean semDano = negado || d.tem(" sem dano", " no damage", " sin dano", " nao machuca");
            dd.regras = semDano ? dd.regras | QUEDA_NAO_MACHUCA : dd.regras & ~QUEDA_NAO_MACHUCA;
            feito = true;
        }
        if (d.tem(" mobs", " mob ", " criaturas", " monstros", " monsters", " monstruos")) {
            if (d.tem(" todos os mobs atacam", " all mobs attack", " todos los mobs atacan", " furios", " todos atacam", " hostis")) {
                dd.regras &= ~MOBS_PACIFICOS;
                int n = 0;
                for (EntityType<?> tipo : BuiltInRegistries.ENTITY_TYPE) {
                    if (tipo == EntityType.PLAYER || tipo.getCategory() == MobCategory.MISC || !DefaultAttributes.hasSupplier(tipo)) continue;
                    n += Comportamentos.aplicarEspecie(server, tipo, Comportamentos.Tipo.HOSTIL);
                }
                mudou(server);
                Desejos.ok(p, "leis_mobs_furiosos", n);
                return;
            }
            dd.regras = negado || d.tem(" pacific", " peaceful", " parem de atacar") ? dd.regras | MOBS_PACIFICOS : dd.regras & ~MOBS_PACIFICOS;
            feito = true;
        }
        if (!feito) {
            Desejos.ok(p, "leis_lista", listar(dd.regras));
            Desejos.responder(p, Desejos.msg("leis_dica").withStyle(ChatFormatting.GRAY));
            return;
        }
        mudou(server);
        int ligadas = dd.regras & ~antes, desligadas = antes & ~dd.regras;
        if (ligadas == 0 && desligadas == 0) Desejos.ok(p, "leis_lista", listar(dd.regras));
        else Desejos.ok(p, "leis_mudou", listar(ligadas), listar(desligadas));
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.0F, 0.5F);
    }

    private static MutableComponent listar(int bits) {
        MutableComponent c = Component.empty();
        boolean primeiro = true;
        for (int i = 0; i < BITS.length; i++) {
            if ((bits & BITS[i]) == 0) continue;
            if (!primeiro) c.append(" · ");
            c.append(Desejos.msg("lei_mundo_" + NOMES[i]));
            primeiro = false;
        }
        Set<Item> pr = proibidos;
        for (Item it : pr) {
            if (!primeiro) c.append(" · ");
            c.append(Desejos.msg("lei_mundo_item", it.getDescription()));
            primeiro = false;
        }
        return primeiro ? Desejos.msg("leis_nenhuma") : c;
    }

    /** "gravidade global 3", "gravidade a meu favor", "gravidade puxa para mim", "gravidade do mundo normal". */
    public static void gravidadeGlobal(ServerPlayer p, Desejos.Pedido d) {
        MinecraftServer server = p.serverLevel().getServer();
        Dados dd = dados(server);
        List<Double> v = d.valores();
        if (d.tem(" normal", " padrao", " default", " voltar")) {
            dd.gravidade = 1.0F;
            dd.modo = GRAV_NORMAL;
        } else if (d.tem(" favor")) {
            dd.modo = GRAV_FAVOR;
            dd.dono = p.getUUID();
            dd.raio = v.isEmpty() ? 32 : Math.max(4, Math.min(v.get(0), 256));
        } else if (d.tem(" para mim", " minha direcao", " em mim", " towards me", " to me", " hacia mi", " puxa", " puxe", " atrai", " pull")) {
            dd.modo = GRAV_PARA_MIM;
            dd.dono = p.getUUID();
            dd.raio = v.isEmpty() ? 48 : Math.max(4, Math.min(v.get(0), 256));
        } else if (d.tem(" longe", " away", " lejos", " empurr", " repel", " repele", " push")) {
            dd.modo = GRAV_LONGE;
            dd.dono = p.getUUID();
            dd.raio = v.isEmpty() ? 48 : Math.max(4, Math.min(v.get(0), 256));
        } else {
            dd.modo = GRAV_NORMAL;
            if (d.tem(" invert", " contrari", " negativ", " para cima", " upside")) dd.gravidade = -1.0F;
            else if (d.tem(" zero", " sem ", " nenhuma", " no gravity", " sin ")) dd.gravidade = 0.0F;
            else if (!v.isEmpty()) dd.gravidade = (float) Math.max(-10, Math.min(v.get(0), 10));
            else if (d.tem(" forte", " alta", " pesad", " strong", " heavy", " fuerte")) dd.gravidade = 3.0F;
            else if (d.tem(" fraca", " baixa", " lua", " weak", " low", " moon", " debil")) dd.gravidade = 0.2F;
        }
        cx = p.getX();
        cy = p.getY();
        cz = p.getZ();
        mudou(server);
        String modoNome = switch (dd.modo) {
            case GRAV_PARA_MIM -> "grav_para_mim";
            case GRAV_LONGE -> "grav_longe";
            case GRAV_FAVOR -> "grav_favor";
            default -> "grav_global";
        };
        Desejos.ok(p, modoNome, Desejos.formatar(dd.gravidade), (int) dd.raio);
    }

    /** "velocidade do tempo 3", "acelerar o tempo 5 vezes", "câmera lenta", "tempo normal". */
    public static void velocidadeTempo(ServerPlayer p, Desejos.Pedido d) {
        MinecraftServer server = p.serverLevel().getServer();
        List<Double> v = d.valores();
        float tps;
        if (d.tem(" normal", " padrao", " default")) tps = 20.0F;
        else if (!v.isEmpty()) {
            double n = v.get(0);
            boolean vezes = d.tem(" vez", " x ", " times", " veces") || n <= 20;
            boolean devagar = d.tem(" desacel", " devagar", " lent", " slow", " ralent", " mais lento");
            double mult = vezes ? n : n / 20.0;
            if (devagar && mult > 1) mult = 1.0 / mult;
            tps = (float) Math.max(1, Math.min(20 * mult, 10000));
        } else if (d.tem(" desacel", " devagar", " lent", " slow", " ralent", " camera lenta", " camara lenta")) tps = 5.0F;
        else tps = 60.0F;
        server.tickRateManager().setTickRate(tps);
        Desejos.ok(p, "tempo_velocidade", Desejos.formatar(tps / 20.0), Desejos.formatar(tps));
    }

    /** Uma lista para o diagnóstico. */
    public static List<String> ativas() {
        List<String> l = new ArrayList<>();
        for (int i = 0; i < BITS.length; i++) if (tem(BITS[i])) l.add(NOMES[i]);
        return l;
    }
}
