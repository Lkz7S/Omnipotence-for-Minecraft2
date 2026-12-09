package com.onipotencia;

import com.onipotencia.network.HitboxPayload;
import com.onipotencia.network.SincPayload;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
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

import java.util.ArrayList;
import java.util.List;

/**
 * Poderes com números sem limite.
 */
public final class Poderes {
    public static final String TAG_DANO = "onipotencia_dano";
    public static final String TAG_HITBOX = "onipotencia_hitbox";
    public static final String TAG_RESISTENCIA = "onipotencia_resistencia";
    private static final ResourceLocation DANO_BASE = ResourceLocation.withDefaultNamespace("base_attack_damage");

    private Poderes() {}

    // ---------------- Dano do item ----------------

    public static final String TAG_DANO_NIVEL = "onipotencia_dano_nivel";
    public static final String TAG_DANO_TEXTO = "onipotencia_dano_texto";

    /** Define o dano de um item (pode ser gigante ou infinito). O limite de 2048 do Minecraft é removido (Limites). */
    public static void definirDano(ItemStack stack, double dano) {
        definirDano(stack, dano, Double.isInfinite(dano) || Double.isNaN(dano) ? Numeros.INFINITO : Numeros.FINITO, null);
    }

    /**
     * Dano com nível (0 finito, 1 ∞, 2 transfinito, 3 Infinito Absoluto) e o número exatamente como foi pedido.
     */
    public static void definirDano(ItemStack stack, double dano, int nivel, String literal) {
        double d = nivel >= Numeros.INFINITO || Double.isNaN(dano) ? Double.POSITIVE_INFINITY : Math.max(0.0, dano);
        String texto = nivel == Numeros.FINITO && literal != null && !literal.isEmpty() ? literal : null;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.putDouble(TAG_DANO, d);
            if (nivel >= Numeros.TRANSFINITO) tag.putInt(TAG_DANO_NIVEL, nivel);
            else tag.remove(TAG_DANO_NIVEL);
            if (texto != null) tag.putString(TAG_DANO_TEXTO, texto);
            else tag.remove(TAG_DANO_TEXTO);
        });

        // O atributo de verdade (o jogador tem 1 de dano base, por isso o -1)
        double valor = Double.isInfinite(d) ? Double.MAX_VALUE : Math.max(0.0, d - 1.0);
        ItemAttributeModifiers atual = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        List<ItemAttributeModifiers.Entry> lista = new ArrayList<>();
        for (ItemAttributeModifiers.Entry e : atual.modifiers()) {
            boolean eDanoBase = e.attribute().equals(Attributes.ATTACK_DAMAGE) && e.modifier().id().equals(DANO_BASE);
            if (!eDanoBase) lista.add(e);
        }
        lista.add(new ItemAttributeModifiers.Entry(Attributes.ATTACK_DAMAGE,
                new AttributeModifier(DANO_BASE, valor, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND));
        // Números enormes ficariam com centenas de dígitos na descrição: aí mostramos só a nossa linha "⚔ Dano onipotente"
        boolean mostrar = d < 1e9;
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, new ItemAttributeModifiers(lista, mostrar));
    }

    /** Dano personalizado do item, ou -1 se não tiver. */
    public static double lerDano(ItemStack stack) {
        CustomData dados = stack.get(DataComponents.CUSTOM_DATA);
        if (dados == null || !dados.contains(TAG_DANO)) return -1;
        return dados.copyTag().getDouble(TAG_DANO);
    }

    /** Nível do dano do item: 0 finito, 1 ∞, 2 transfinito, 3 Infinito Absoluto (-1 se não tem dano mudado). */
    public static int nivelDano(ItemStack stack) {
        CustomData dados = stack.get(DataComponents.CUSTOM_DATA);
        if (dados == null || !dados.contains(TAG_DANO)) return -1;
        var tag = dados.copyTag();
        if (tag.contains(TAG_DANO_NIVEL)) return Math.max(Numeros.TRANSFINITO, tag.getInt(TAG_DANO_NIVEL));
        return Double.isInfinite(tag.getDouble(TAG_DANO)) ? Numeros.INFINITO : Numeros.FINITO;
    }

    /** O número do dano como foi pedido (null se não tem texto guardado). */
    public static String textoDano(ItemStack stack) {
        CustomData dados = stack.get(DataComponents.CUSTOM_DATA);
        if (dados == null || !dados.contains(TAG_DANO_TEXTO)) return null;
        return dados.copyTag().getString(TAG_DANO_TEXTO);
    }

    // ---------------- Resistência ----------------

    /** Resistência N: a entidade recebe o dano dividido por N. Infinita = não recebe dano. 1 = normal. */
    public static void definirResistencia(Entity e, double n) {
        double r = Double.isNaN(n) ? Double.POSITIVE_INFINITY : n;
        if (r <= 1.0) e.getPersistentData().remove(TAG_RESISTENCIA);
        else e.getPersistentData().putDouble(TAG_RESISTENCIA, r);
    }

    public static double resistencia(Entity e) {
        return e.getPersistentData().contains(TAG_RESISTENCIA) ? e.getPersistentData().getDouble(TAG_RESISTENCIA) : 1.0;
    }

    // ---------------- Vida ----------------

    /** Define a vida em corações. Acima de 512 corações (limite do jogo), o resto vira "vida extra". */
    public static void definirVida(ServerPlayer p, double coracoes) {
        double pontos = Double.isNaN(coracoes) ? Double.POSITIVE_INFINITY : Math.max(1.0, coracoes) * 2.0;
        if (Double.isInfinite(pontos) && !Double.isInfinite(coracoes)) pontos = Double.MAX_VALUE; // gigante, mas finito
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
        sincronizarCliente(p);
    }

    /** Manda para o cliente o que ele precisa saber: alcance e atravessar paredes. */
    public static void sincronizarCliente(ServerPlayer p) {
        EstadoOnipotente e = ModAttachments.get(p);
        PacketDistributor.sendToPlayer(p, new SincPayload(e.alcance(), e.onipotente() && e.atravessar(),
                e.onipotente() ? p.getData(ModAttachments.DESTRUICAO) : 0.0, Telecinese.ativa(p),
                Velocidades.nivel(p) >= Velocidades.IMENSURAVEL));
    }

    // ---------------- Hitbox ----------------

    public static float hitboxSalva(Entity e) {
        CompoundTag t = dadosSeguros(e);
        float m = t != null && t.contains(TAG_HITBOX) ? t.getFloat(TAG_HITBOX) : 1.0F;
        return m > 0 ? m : 1.0F;
    }

    /**
     * Os dados extras da entidade, ou null. Alguns mods (os chefes do Omni-Mobs) devolvem null aqui enquanto a criatura
     * ainda está sendo construída, e o jogo já pede o tamanho dela nessa hora.
     */
    static CompoundTag dadosSeguros(Entity e) {
        try {
            return e.getPersistentData();
        } catch (Throwable t) {
            return null;
        }
    }

    /** Multiplica a hitbox (caixa de colisão) de uma entidade, sem mudar a aparência nem a câmera. */
    public static void definirHitbox(Entity e, float multiplicador) {
        float m = Math.max(0.05F, Math.min(multiplicador, 64.0F));
        if (Math.abs(m - 1.0F) < 0.001F) e.getPersistentData().remove(TAG_HITBOX);
        else e.getPersistentData().putFloat(TAG_HITBOX, m);
        e.refreshDimensions();
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(e, new HitboxPayload(e.getId(), m, alturaSalva(e)));
    }

    /** Manda a hitbox e a altura do próprio jogador para ele, mesmo se forem 1 (limpa valores antigos no cliente). */
    public static void sincronizarHitboxPropria(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, new HitboxPayload(p.getId(), hitboxSalva(p), alturaSalva(p)));
    }

    public static void enviarHitbox(ServerPlayer para, Entity e) {
        float m = hitboxSalva(e);
        float a = alturaSalva(e);
        if (m != 1.0F || a != 1.0F) PacketDistributor.sendToPlayer(para, new HitboxPayload(e.getId(), m, a));
    }

    // ---------------- Altura ----------------

    public static final String TAG_ALTURA = "onipotencia_altura";

    public static float alturaSalva(Entity e) {
        CompoundTag t = dadosSeguros(e);
        float a = t != null && t.contains(TAG_ALTURA) ? t.getFloat(TAG_ALTURA) : 1.0F;
        return a > 0 ? a : 1.0F;
    }

    /** Estica (ou encolhe) só a altura: o corpo, a hitbox e a câmera ficam mais altos ou mais baixos; a largura não muda. */
    public static float definirAltura(Entity e, double altura) {
        float a = (float) Math.max(0.1, Math.min(Double.isNaN(altura) ? 1.0 : altura, 64.0));
        if (Math.abs(a - 1.0F) < 0.001F) e.getPersistentData().remove(TAG_ALTURA);
        else e.getPersistentData().putFloat(TAG_ALTURA, a);
        e.refreshDimensions();
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(e, new HitboxPayload(e.getId(), hitboxSalva(e), a));
        return a;
    }
}
