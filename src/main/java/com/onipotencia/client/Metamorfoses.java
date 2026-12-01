package com.onipotencia.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Metamorfose no cliente: quem virou uma criatura é desenhado como ela (um corpo só de desenho, que copia a posição, o
 * giro do corpo e da cabeça, o andar, o soco e o dano do jogador). O nome em cima some (ninguém sabe quem é).
 */
public final class Metamorfoses {
    private Metamorfoses() {}

    private static final Map<UUID, EntityType<?>> FORMAS = new HashMap<>();
    private static final Map<UUID, LivingEntity> CORPOS = new HashMap<>();
    /** Criaturas que não deu para desenhar assim (o jogador volta a aparecer normal). */
    private static final Set<EntityType<?>> QUEBRADAS = new HashSet<>();
    private static Level mundo;

    /** "uuid=id;uuid=id" (vem do servidor). */
    public static void receber(String dados) {
        FORMAS.clear();
        CORPOS.clear();
        for (String par : dados.split(";")) {
            int i = par.indexOf('=');
            if (i <= 0) continue;
            try {
                UUID u = UUID.fromString(par.substring(0, i));
                ResourceLocation rl = ResourceLocation.tryParse(par.substring(i + 1));
                if (rl == null) continue;
                BuiltInRegistries.ENTITY_TYPE.getOptional(rl).ifPresent(t -> FORMAS.put(u, t));
            } catch (IllegalArgumentException ignored) {
                // pedaço estragado
            }
        }
    }

    public static void esquecer() {
        FORMAS.clear();
        CORPOS.clear();
        mundo = null;
    }

    private static LivingEntity corpo(Player p) {
        EntityType<?> tipo = FORMAS.get(p.getUUID());
        if (tipo == null || QUEBRADAS.contains(tipo)) return null;
        if (p.level() != mundo) {
            mundo = p.level();
            CORPOS.clear();
        }
        LivingEntity c = CORPOS.get(p.getUUID());
        if (c != null && c.getType() == tipo) return c;
        Entity e;
        try {
            e = tipo.create(p.level());
        } catch (Throwable t) {
            e = null;
        }
        if (!(e instanceof LivingEntity vivo)) {
            QUEBRADAS.add(tipo);
            return null;
        }
        vivo.setNoGravity(true);
        CORPOS.put(p.getUUID(), vivo);
        return vivo;
    }

    /** O andar da criatura acompanha o do jogador. */
    @SubscribeEvent
    public static void aoTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || FORMAS.isEmpty()) return;
        for (Player p : mc.level.players()) {
            LivingEntity c = CORPOS.get(p.getUUID());
            if (c == null) continue;
            float dx = (float) (p.getX() - p.xo), dz = (float) (p.getZ() - p.zo);
            c.walkAnimation.update(Math.min(Mth.sqrt(dx * dx + dz * dz) * 4.0F, 1.0F), 0.4F);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void aoDesenhar(RenderPlayerEvent.Pre event) {
        Player p = event.getEntity();
        if (FORMAS.isEmpty() || !FORMAS.containsKey(p.getUUID())) return;
        LivingEntity c = corpo(p);
        if (c == null) return;
        float pt = event.getPartialTick();
        c.setPos(p.getX(), p.getY(), p.getZ());
        c.xo = p.xo;
        c.yo = p.yo;
        c.zo = p.zo;
        c.setYRot(p.getYRot());
        c.yRotO = p.yRotO;
        c.setXRot(p.getXRot());
        c.xRotO = p.xRotO;
        c.yBodyRot = p.yBodyRot;
        c.yBodyRotO = p.yBodyRotO;
        c.yHeadRot = p.yHeadRot;
        c.yHeadRotO = p.yHeadRotO;
        c.tickCount = p.tickCount;
        c.setOnGround(p.onGround());
        c.hurtTime = p.hurtTime;
        c.hurtDuration = p.hurtDuration;
        c.attackAnim = p.attackAnim;
        c.oAttackAnim = p.oAttackAnim;
        c.swinging = p.swinging;
        c.swingTime = p.swingTime;
        c.setInvisible(p.isInvisible());
        c.setShiftKeyDown(p.isShiftKeyDown());
        try {
            EntityRenderer<? super LivingEntity> r = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(c);
            r.render(c, Mth.lerp(pt, p.yRotO, p.getYRot()), pt, event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight());
            event.setCanceled(true);
        } catch (Throwable t) {
            // essa criatura não se deixa desenhar sozinha: o jogador aparece normal
            QUEBRADAS.add(c.getType());
            CORPOS.remove(p.getUUID());
        }
    }
}
