package com.onipotencia;

import com.onipotencia.network.AlcancePayload;
import com.onipotencia.network.HitboxPayload;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Poderes com números sem limite (o Minecraft trava dano em 2048, vida em 1024 e alcance em 64;
 * aqui isso é contornado).
 */
public final class Poderes {
    public static final String TAG_DANO = "onipotencia_dano";
    public static final String TAG_HITBOX = "onipotencia_hitbox";
    private static final ResourceLocation DANO_BASE = ResourceLocation.withDefaultNamespace("base_attack_damage");

    private Poderes() {}

    // ---------------- Dano do item ----------------

    /** Define o dano de um item (pode ser gigante ou infinito). */
    public static void definirDano(ItemStack stack, double dano) {
        double d = Double.isNaN(dano) ? Double.POSITIVE_INFINITY : Math.max(0.0, dano);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putDouble(TAG_DANO, d));
        // Atributo normal (aparece na descrição do item); o Minecraft limita a 2048, o resto é feito no evento de dano
        double visivel = Math.min(d, 2048.0) - 1.0;
        ItemAttributeModifiers atual = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        ItemAttributeModifiers.Builder novo = ItemAttributeModifiers.builder();
        for (ItemAttributeModifiers.Entry e : atual.modifiers()) {
            boolean eDanoBase = e.attribute().equals(Attributes.ATTACK_DAMAGE) && e.modifier().id().equals(DANO_BASE);
            if (!eDanoBase) novo.add(e.attribute(), e.modifier(), e.slot());
        }
        novo.add(Attributes.ATTACK_DAMAGE,
                new AttributeModifier(DANO_BASE, visivel, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, novo.build());
    }

    /** Dano personalizado do item, ou -1 se não tiver. */
    public static double lerDano(ItemStack stack) {
        CustomData dados = stack.get(DataComponents.CUSTOM_DATA);
        if (dados == null || !dados.contains(TAG_DANO)) return -1;
        return dados.copyTag().getDouble(TAG_DANO);
    }

    // ---------------- Vida ----------------

    /** Define a vida em corações. Acima de 512 corações (limite do jogo), o resto vira "vida extra". */
    public static void definirVida(ServerPlayer p, double coracoes) {
        double pontos = Double.isNaN(coracoes) ? Double.POSITIVE_INFINITY : Math.max(1.0, coracoes) * 2.0;
        double normal = Math.min(pontos, 1024.0);
        double extra = Math.max(0.0, pontos - 1024.0);
        AttributeInstance a = p.getAttribute(Attributes.MAX_HEALTH);
        if (a != null) a.setBaseValue(normal);
        p.setHealth(p.getMaxHealth());
        ModAttachments.set(p, ModAttachments.get(p).comVidaExtra(extra, extra));
    }

    public static void vidaNormal(ServerPlayer p) {
        AttributeInstance a = p.getAttribute(Attributes.MAX_HEALTH);
        if (a != null) a.setBaseValue(20.0);
        p.setHealth(Math.min(p.getHealth(), p.getMaxHealth()));
        ModAttachments.set(p, ModAttachments.get(p).comVidaExtra(0, 0));
    }

    /** Vida total em corações (normal + extra). */
    public static double vidaTotalCoracoes(ServerPlayer p) {
        return (p.getHealth() + ModAttachments.get(p).vidaExtra()) / 2.0;
    }

    // ---------------- Alcance ----------------

    /** Alcance para bater em criaturas (0 = normal). Acima de 64 blocos o ataque é feito pelo mod. */
    public static void definirAlcance(ServerPlayer p, double blocos) {
        double r = Double.isNaN(blocos) ? Double.POSITIVE_INFINITY : Math.max(0.0, blocos);
        AttributeInstance bloco = p.getAttribute(Attributes.BLOCK_INTERACTION_RANGE);
        AttributeInstance entidade = p.getAttribute(Attributes.ENTITY_INTERACTION_RANGE);
        if (bloco != null) bloco.setBaseValue(r <= 0 ? 4.5 : Math.min(Math.max(r, 4.5), 64.0));
        if (entidade != null) entidade.setBaseValue(r <= 0 ? 3.0 : Math.min(Math.max(r, 3.0), 64.0));
        ModAttachments.set(p, ModAttachments.get(p).comAlcance(r));
        sincronizarAlcance(p);
    }

    public static void sincronizarAlcance(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, new AlcancePayload(ModAttachments.get(p).alcance()));
    }

    // ---------------- Hitbox ----------------

    public static float hitboxSalva(Entity e) {
        float m = e.getPersistentData().contains(TAG_HITBOX) ? e.getPersistentData().getFloat(TAG_HITBOX) : 1.0F;
        return m > 0 ? m : 1.0F;
    }

    /** Multiplica a hitbox (caixa de colisão) de uma entidade, sem mudar a aparência. */
    public static void definirHitbox(Entity e, float multiplicador) {
        float m = Math.max(0.05F, Math.min(multiplicador, 64.0F));
        if (Math.abs(m - 1.0F) < 0.001F) e.getPersistentData().remove(TAG_HITBOX);
        else e.getPersistentData().putFloat(TAG_HITBOX, m);
        e.refreshDimensions();
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(e, new HitboxPayload(e.getId(), m));
    }

    /** Manda a hitbox do próprio jogador para ele, mesmo se for 1 (limpa valores antigos no cliente). */
    public static void sincronizarHitboxPropria(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, new HitboxPayload(p.getId(), hitboxSalva(p)));
    }

    public static void enviarHitbox(ServerPlayer para, Entity e) {
        float m = hitboxSalva(e);
        if (m != 1.0F) PacketDistributor.sendToPlayer(para, new HitboxPayload(e.getId(), m));
    }
}
