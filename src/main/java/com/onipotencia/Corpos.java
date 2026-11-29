package com.onipotencia;

import com.onipotencia.entity.Corpo;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Clones e corpos do Onipotente: criar, trocar de corpo (a consciência vai para o outro corpo),
 * mandar seguir / parar / atacar / passear, listar e desfazer.
 */
public final class Corpos {
    public static final ResourceLocation PODER = ResourceLocation.fromNamespaceAndPath(Onipotencia.MODID, "corpo_poderoso");
    public static final int MAXIMO = 60;

    private Corpos() {}

    // =====================================================================
    // Consultas
    // =====================================================================

    /** Todos os corpos do jogador, em todas as dimensões carregadas, em ordem de número. */
    public static List<Corpo> doDono(ServerPlayer p) {
        List<Corpo> lista = new ArrayList<>();
        MinecraftServer server = p.getServer();
        if (server == null) return lista;
        for (ServerLevel nivel : server.getAllLevels()) {
            lista.addAll(nivel.getEntities(ModEntities.CLONE.get(), c -> p.getUUID().equals(c.getDono()) && c.isAlive()));
        }
        lista.sort(Comparator.comparingInt(Corpo::getNumero));
        return lista;
    }

    private static Corpo maisPerto(ServerPlayer p, List<Corpo> lista) {
        Corpo melhor = null;
        double dist = Double.MAX_VALUE;
        for (Corpo c : lista) {
            double d = c.level() == p.level() ? c.distanceToSqr(p) : 1e12 + c.getNumero();
            if (d < dist) {
                dist = d;
                melhor = c;
            }
        }
        return melhor;
    }

    // =====================================================================
    // Pedidos
    // =====================================================================

    public static void comando(ServerPlayer p, Desejos.Pedido d) {
        if (d.tem(" lista", " listar", " quantos", " quantas", " list ", " cuantos", " mostrar", " show ", " ver ")) {
            listar(p);
            return;
        }
        if (d.tem(" apag", " remov", " destru", " sumir", " suma ", " desfaz", " desfa", " erase", " remove", " delete",
                " destroy", " borr", " elimin", " quit", " dismiss", " deshac")) {
            apagar(p, d);
            return;
        }
        if (d.tem(" troc", " mud", " entrar", " entre ", " possu", " ir para", " va para", " switch", " swap", " change",
                " go to", " enter", " cambi", " sair", " leave", " salir", " voltar", " volte")) {
            trocar(p, d);
            return;
        }
        if (d.tem(" ataqu", " atac", " attack", " lutem", " luta", " fight", " matem", " mate ", " kill", " cacem", " hunt")) {
            atacar(p, d);
            return;
        }
        if (d.tem(" sigam", " seguir", " siga", " follow", " sigan", " acompanh", " venham", " vem ", " come ")) {
            modo(p, Corpo.Modo.SEGUIR);
            return;
        }
        if (d.tem(" parem", " parados", " paradas", " fiquem", " espera", " stay", " stop", " wait", " quietos", " qued",
                " deteng", " paren", " parar")) {
            modo(p, Corpo.Modo.PARADO);
            return;
        }
        if (d.tem(" livre", " passe", " free", " wander", " libre")) {
            modo(p, Corpo.Modo.LIVRE);
            return;
        }
        boolean poderoso = d.tem(" poderos", " forte", " suprem", " divin", " powerful", " strong", " fuerte", " titan");
        criar(p, Math.max(1, d.numero(1)), poderoso);
    }

    public static void criar(ServerPlayer p, int quantidade, boolean poderoso) {
        List<Corpo> atuais = doDono(p);
        int livres = MAXIMO - atuais.size();
        if (livres <= 0) {
            Desejos.erro(p, "clone_limite", MAXIMO);
            return;
        }
        int n = Math.max(1, Math.min(quantidade, livres));
        int proximo = 1;
        for (Corpo c : atuais) proximo = Math.max(proximo, c.getNumero() + 1);
        ServerLevel nivel = p.serverLevel();
        String nome = p.getGameProfile().getName();
        Corpo ultimo = null;
        for (int i = 0; i < n; i++) {
            Corpo c = ModEntities.CLONE.get().create(nivel);
            if (c == null) continue;
            double ang = Math.PI * 2.0 * i / n + p.getRandom().nextDouble() * 0.3;
            double dist = 1.6 + n * 0.12;
            c.moveTo(p.getX() + Math.cos(ang) * dist, p.getY(), p.getZ() + Math.sin(ang) * dist, p.getYRot(), 0.0F);
            c.definirDono(p.getUUID());
            c.setNumero(proximo + i);
            copiarEquipamento(p, c);
            c.definirPoderoso(poderoso);
            c.atualizarNome(nome);
            nivel.addFreshEntity(c);
            nivel.sendParticles(poderoso ? ParticleTypes.TOTEM_OF_UNDYING : ParticleTypes.END_ROD,
                    c.getX(), c.getY() + 1.0, c.getZ(), 30, 0.3, 0.6, 0.3, 0.1);
            ultimo = c;
        }
        if (ultimo == null) return;
        nivel.playSound(null, p.blockPosition(), poderoso ? SoundEvents.TOTEM_USE : SoundEvents.BEACON_ACTIVATE,
                SoundSource.PLAYERS, 0.8F, 1.3F);
        if (poderoso) Desejos.ok(p, "poderoso_criado", ultimo.getNumero());
        else if (n == 1) Desejos.ok(p, "clone_criado_um", ultimo.getNumero());
        else Desejos.ok(p, "clone_criados", n);
        Desejos.responder(p, Desejos.msg("clone_dica").withStyle(ChatFormatting.GRAY));
    }

    private static void copiarEquipamento(ServerPlayer p, Corpo c) {
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
                EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND}) {
            ItemStack s = p.getItemBySlot(slot);
            if (s.isEmpty() || s.is(ModItems.INFINITO.get()) || s.is(ModItems.OMNIPOTENCE.get())) continue;
            c.setItemSlot(slot, s.copy());
        }
    }

    private static List<Corpo> escolhidos(ServerPlayer p, Desejos.Pedido d) {
        List<Corpo> todos = doDono(p);
        if (!d.valores().isEmpty() && !d.tem(" todos", " todas", " all ", " todo")) {
            int n = d.numero(0);
            List<Corpo> um = new ArrayList<>();
            for (Corpo c : todos) if (c.getNumero() == n) um.add(c);
            return um;
        }
        if (d.tem(" poderos", " powerful", " forte", " strong", " fuerte")) {
            List<Corpo> fortes = new ArrayList<>();
            for (Corpo c : todos) if (c.isPoderoso()) fortes.add(c);
            return fortes;
        }
        return todos;
    }

    private static void apagar(ServerPlayer p, Desejos.Pedido d) {
        List<Corpo> alvo = escolhidos(p, d);
        if (alvo.isEmpty()) {
            Desejos.erro(p, "clone_nenhum");
            return;
        }
        for (Corpo c : alvo) {
            if (c.level() instanceof ServerLevel nivel) {
                nivel.sendParticles(ParticleTypes.POOF, c.getX(), c.getY() + 1.0, c.getZ(), 20, 0.3, 0.5, 0.3, 0.02);
            }
            c.discard();
        }
        Desejos.ok(p, "clones_apagados", alvo.size());
    }

    private static void modo(ServerPlayer p, Corpo.Modo modo) {
        List<Corpo> lista = doDono(p);
        if (lista.isEmpty()) {
            Desejos.erro(p, "clone_nenhum");
            return;
        }
        for (Corpo c : lista) c.setModo(modo);
        Desejos.ok(p, "clones_modo", lista.size(), Desejos.msg("clone_modo_" + modo.name().toLowerCase()));
    }

    private static void atacar(ServerPlayer p, Desejos.Pedido d) {
        List<Corpo> lista = doDono(p);
        if (lista.isEmpty()) {
            Desejos.erro(p, "clone_nenhum");
            return;
        }
        LivingEntity alvo = null;
        Alvos.Citado citado = Alvos.tipoCitado(d.texto(), d.idioma());
        if (citado != null) {
            Entity e = Alvos.umDoTipo(p, citado.tipo(), 64.0);
            if (e instanceof LivingEntity vivo) alvo = vivo;
        }
        if (alvo == null) {
            Entity e = Alvos.entidadeNaMira(p, 128.0);
            if (e instanceof LivingEntity vivo && !(e instanceof Corpo c && p.getUUID().equals(c.getDono()))) alvo = vivo;
        }
        for (Corpo c : lista) {
            c.setModo(Corpo.Modo.ATACAR);
            if (alvo != null && alvo.level() == c.level()) c.setTarget(alvo);
        }
        if (alvo != null) Desejos.ok(p, "clones_atacar_alvo", lista.size(), alvo.getDisplayName());
        else Desejos.ok(p, "clones_modo", lista.size(), Desejos.msg("clone_modo_atacar"));
    }

    private static void listar(ServerPlayer p) {
        List<Corpo> lista = doDono(p);
        if (lista.isEmpty()) {
            Desejos.erro(p, "clone_nenhum");
            return;
        }
        Desejos.responder(p, Desejos.msg("clones_lista_titulo", lista.size()).withStyle(ChatFormatting.GOLD));
        for (Corpo c : lista) {
            String dist = c.level() == p.level() ? String.valueOf((int) Math.sqrt(c.distanceToSqr(p))) : "-";
            Desejos.responder(p, Desejos.msg("clones_lista_item", c.getNumero(),
                    Desejos.msg(c.isPoderoso() ? "clone_tipo_poderoso" : "clone_tipo_normal"),
                    (int) c.getHealth(), dist, Desejos.msg("clone_modo_" + c.getModo().name().toLowerCase()))
                    .withStyle(c.isPoderoso() ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
        }
        if (p.getData(ModAttachments.NO_PODEROSO)) Desejos.responder(p, Desejos.msg("voce_no_poderoso").withStyle(ChatFormatting.GOLD));
    }

    // =====================================================================
    // Trocar de corpo
    // =====================================================================

    private static void trocar(ServerPlayer p, Desejos.Pedido d) {
        List<Corpo> todos = doDono(p);
        boolean querPoderoso = d.tem(" poderos", " powerful", " forte", " strong", " fuerte", " suprem");
        boolean querNormal = d.tem(" normal", " original", " meu corpo", " my body", " mi cuerpo", " sair", " leave", " salir");
        Corpo alvo = null;
        if (!d.valores().isEmpty()) {
            int n = d.numero(0);
            for (Corpo c : todos) if (c.getNumero() == n) alvo = c;
            if (alvo == null) {
                Desejos.erro(p, "clone_nao_achado", n);
                return;
            }
        } else if (querPoderoso) {
            List<Corpo> fortes = new ArrayList<>();
            for (Corpo c : todos) if (c.isPoderoso()) fortes.add(c);
            alvo = maisPerto(p, fortes);
            if (alvo == null) {
                Desejos.erro(p, "clone_sem_poderoso");
                return;
            }
        } else if (querNormal) {
            List<Corpo> normais = new ArrayList<>();
            for (Corpo c : todos) if (!c.isPoderoso()) normais.add(c);
            alvo = maisPerto(p, normais);
            if (alvo == null && p.getData(ModAttachments.NO_PODEROSO)) {
                sairDoPoderoso(p);
                return;
            }
        } else {
            alvo = maisPerto(p, todos);
        }
        if (alvo == null) {
            Desejos.erro(p, "clone_nenhum");
            return;
        }
        trocar(p, alvo);
    }

    /** A consciência vai para o corpo escolhido; o corpo antigo fica onde você estava, como um clone. */
    public static void trocar(ServerPlayer p, Corpo c) {
        ServerLevel nivelP = p.serverLevel();
        ServerLevel nivelC = (ServerLevel) c.level();
        double px = p.getX(), py = p.getY(), pz = p.getZ();
        float pyaw = p.getYRot(), ppitch = p.getXRot();
        double cx = c.getX(), cy = c.getY(), cz = c.getZ();
        float cyaw = c.getYRot();
        boolean eraPoderoso = p.getData(ModAttachments.NO_PODEROSO);
        boolean alvoPoderoso = c.isPoderoso();
        float vidaP = p.getHealth();
        float vidaC = c.getHealth();
        int numero = c.getNumero();

        efeito(nivelP, px, py, pz);
        efeito(nivelC, cx, cy, cz);

        Corpo deixado = c;
        if (nivelC == nivelP) {
            c.teleportTo(px, py, pz);
            c.setYRot(pyaw);
            c.setYHeadRot(pyaw);
        } else {
            c.teleportTo(nivelP, px, py, pz, Set.of(), pyaw, 0.0F);
            Entity novo = nivelP.getEntity(c.getUUID());
            deixado = novo instanceof Corpo nc ? nc : null;
        }
        p.teleportTo(nivelC, cx, cy, cz, cyaw, ppitch);
        p.resetFallDistance();
        definirNoPoderoso(p, alvoPoderoso);
        p.setHealth(Math.max(1.0F, Math.min(vidaC, p.getMaxHealth())));

        if (deixado != null) {
            deixado.definirPoderoso(eraPoderoso);
            deixado.setNumero(numero);
            deixado.atualizarNome(p.getGameProfile().getName());
            deixado.setHealth(Math.max(1.0F, Math.min(vidaP, deixado.getMaxHealth())));
            deixado.setTarget(null);
            deixado.getNavigation().stop();
        }
        Desejos.ok(p, alvoPoderoso ? "corpo_trocado_poderoso" : "corpo_trocado", numero);
    }

    /** Sai do corpo poderoso sem ter outro corpo: ele fica para trás como clone. */
    private static void sairDoPoderoso(ServerPlayer p) {
        ServerLevel nivel = p.serverLevel();
        Corpo c = ModEntities.CLONE.get().create(nivel);
        if (c != null) {
            int proximo = 1;
            for (Corpo outro : doDono(p)) proximo = Math.max(proximo, outro.getNumero() + 1);
            c.moveTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), 0.0F);
            c.definirDono(p.getUUID());
            c.setNumero(proximo);
            c.definirPoderoso(true);
            c.atualizarNome(p.getGameProfile().getName());
            nivel.addFreshEntity(c);
        }
        efeito(nivel, p.getX(), p.getY(), p.getZ());
        definirNoPoderoso(p, false);
        Desejos.ok(p, "saiu_do_poderoso");
    }

    private static void efeito(ServerLevel nivel, double x, double y, double z) {
        nivel.sendParticles(ParticleTypes.REVERSE_PORTAL, x, y + 1.0, z, 60, 0.4, 0.8, 0.4, 0.05);
        nivel.playSound(null, x, y, z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8F, 1.4F);
    }

    // =====================================================================
    // Poderes do corpo poderoso (no jogador)
    // =====================================================================

    public static void definirNoPoderoso(ServerPlayer p, boolean sim) {
        p.setData(ModAttachments.NO_PODEROSO, sim);
        aplicarPoder(p);
    }

    public static void aplicarPoder(ServerPlayer p) {
        boolean sim = p.getData(ModAttachments.NO_PODEROSO);
        mod(p, Attributes.MAX_HEALTH, sim, 980.0, AttributeModifier.Operation.ADD_VALUE);
        mod(p, Attributes.ATTACK_DAMAGE, sim, 500.0, AttributeModifier.Operation.ADD_VALUE);
        mod(p, Attributes.MOVEMENT_SPEED, sim, 0.5, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        mod(p, Attributes.ARMOR, sim, 30.0, AttributeModifier.Operation.ADD_VALUE);
        mod(p, Attributes.ARMOR_TOUGHNESS, sim, 20.0, AttributeModifier.Operation.ADD_VALUE);
        mod(p, Attributes.KNOCKBACK_RESISTANCE, sim, 1.0, AttributeModifier.Operation.ADD_VALUE);
        mod(p, Attributes.SCALE, sim, 0.25, AttributeModifier.Operation.ADD_VALUE);
        mod(p, Attributes.STEP_HEIGHT, sim, 0.65, AttributeModifier.Operation.ADD_VALUE);
        mod(p, Attributes.JUMP_STRENGTH, sim, 0.2, AttributeModifier.Operation.ADD_VALUE);
        mod(p, Attributes.SAFE_FALL_DISTANCE, sim, 1000.0, AttributeModifier.Operation.ADD_VALUE);
        mod(p, Attributes.BLOCK_BREAK_SPEED, sim, 9.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        mod(p, Attributes.ATTACK_KNOCKBACK, sim, 3.0, AttributeModifier.Operation.ADD_VALUE);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }

    private static void mod(ServerPlayer p, Holder<Attribute> atributo, boolean sim, double valor, AttributeModifier.Operation op) {
        AttributeInstance a = p.getAttribute(atributo);
        if (a == null) return;
        a.removeModifier(PODER);
        if (sim) a.addPermanentModifier(new AttributeModifier(PODER, valor, op));
    }

    // =====================================================================
    // Eventos
    // =====================================================================

    /** Shift + clique direito no seu clone = trocar de corpo com ele. */
    @SubscribeEvent
    public static void aoInteragir(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !(event.getTarget() instanceof Corpo c)) return;
        if (!p.isShiftKeyDown() || !p.getUUID().equals(c.getDono()) || !ModAttachments.get(p).onipotente()) return;
        trocar(p, c);
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    /** Um brilho dourado em volta de quem está no corpo poderoso. */
    @SubscribeEvent
    public static void aoTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % 10 != 0) return;
        if (!p.getData(ModAttachments.NO_PODEROSO)) return;
        p.serverLevel().sendParticles(ParticleTypes.WAX_OFF, p.getX(), p.getY() + p.getBbHeight() * 0.6, p.getZ(),
                2, 0.4, 0.6, 0.4, 0.0);
    }

    public static Component nomeDoCorpo(Corpo c) {
        return c.getDisplayName();
    }
}
