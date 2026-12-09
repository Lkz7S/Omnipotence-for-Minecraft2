package com.onipotencia.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Cetro da Onipotência.
 * Clique direito: usa o poder atual onde você está olhando.
 * Shift + clique direito: troca de poder.
 * Tecla V (com ele na mão): troca o jeito de mandar raios (relâmpago, tempestade, corrente, descarga). Ver Raios.
 */
public class CetroItem extends ItemDaOnipotencia {

    public enum Poder {
        RAIO("raio", ChatFormatting.YELLOW),
        EXPLOSAO("explosao", ChatFormatting.RED),
        TELEPORTE("teleporte", ChatFormatting.LIGHT_PURPLE),
        JULGAMENTO("julgamento", ChatFormatting.GOLD),
        GENESIS("genesis", ChatFormatting.GREEN),
        TEMPO("tempo", ChatFormatting.AQUA);

        final String id;
        final ChatFormatting cor;

        Poder(String id, ChatFormatting cor) {
            this.id = id;
            this.cor = cor;
        }

        Component nome() {
            return Component.translatable("poder.onipotencia." + id).withStyle(cor, ChatFormatting.BOLD);
        }
    }

    private static final String TAG_PODER = "poder";
    private static final double ALCANCE = 128.0;
    private static final List<EntityType<?>> CRIATURAS = List.of(
            EntityType.PIG, EntityType.COW, EntityType.SHEEP, EntityType.CHICKEN,
            EntityType.HORSE, EntityType.RABBIT, EntityType.WOLF, EntityType.CAT,
            EntityType.FOX, EntityType.PANDA, EntityType.AXOLOTL, EntityType.FROG);

    public CetroItem(Properties properties) {
        super(properties);
    }

    // ---------- Poder salvo no item ----------

    public static Poder getPoder(ItemStack stack) {
        int i = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getInt(TAG_PODER);
        Poder[] todos = Poder.values();
        return todos[Math.floorMod(i, todos.length)];
    }

    public static void setPoder(ItemStack stack, Poder poder) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(TAG_PODER, poder.ordinal()));
    }

    // ---------- Uso ----------

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        if (!(level instanceof ServerLevel server)) {
            return InteractionResultHolder.sidedSuccess(stack, true);
        }

        if (player.isShiftKeyDown()) {
            Poder proximo = Poder.values()[(getPoder(stack).ordinal() + 1) % Poder.values().length];
            setPoder(stack, proximo);
            player.displayClientMessage(Component.translatable("msg.onipotencia.poder_atual", proximo.nome()), true);
            level.playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6F, 1.5F);
            return InteractionResultHolder.sidedSuccess(stack, false);
        }

        if (getPoder(stack) == Poder.RAIO && player instanceof net.minecraft.server.level.ServerPlayer sp) {
            int espera = com.onipotencia.Raios.usar(sp, stack, hand);
            player.getCooldowns().addCooldown(this, espera);
            return InteractionResultHolder.sidedSuccess(stack, false);
        }

        HitResult alvo = player.pick(ALCANCE, 0.0F, false);
        Vec3 ponto = alvo.getLocation();

        switch (getPoder(stack)) {
            case RAIO -> com.onipotencia.Raios.relampago(server, null, ponto, 1.0F, 26.0F, 3.5, true);
            case EXPLOSAO -> server.explode(null, ponto.x, ponto.y, ponto.z, 6.0F, Level.ExplosionInteraction.TNT);
            case TELEPORTE -> teleporte(server, player, alvo);
            case JULGAMENTO -> julgamento(server, player);
            case GENESIS -> genesis(server, alvo);
            case TEMPO -> tempo(server, player);
        }

        player.getCooldowns().addCooldown(this, 10);
        return InteractionResultHolder.sidedSuccess(stack, false);
    }

    private static BlockPos posicaoLivre(HitResult alvo) {
        if (alvo instanceof BlockHitResult bloco && alvo.getType() == HitResult.Type.BLOCK) {
            return bloco.getBlockPos().relative(bloco.getDirection());
        }
        return BlockPos.containing(alvo.getLocation());
    }

    private static void teleporte(ServerLevel server, Player player, HitResult alvo) {
        server.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY() + 1, player.getZ(), 60, 0.5, 1, 0.5, 0.1);
        BlockPos destino = posicaoLivre(alvo);
        player.teleportTo(destino.getX() + 0.5, destino.getY(), destino.getZ() + 0.5);
        player.resetFallDistance();
        server.playSound(null, destino, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
        server.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY() + 1, player.getZ(), 60, 0.5, 1, 0.5, 0.1);
    }

    private static void julgamento(ServerLevel server, Player player) {
        List<Monster> monstros = server.getEntitiesOfClass(Monster.class, player.getBoundingBox().inflate(48.0));
        for (Monster m : monstros) {
            com.onipotencia.Raios.visual(server, m.position());
            m.kill();
        }
        player.displayClientMessage(Component.translatable("msg.onipotencia.julgamento", monstros.size()), true);
    }

    private static void genesis(ServerLevel server, HitResult alvo) {
        BlockPos pos = posicaoLivre(alvo);
        for (int i = 0; i < 5; i++) {
            EntityType<?> tipo = CRIATURAS.get(server.random.nextInt(CRIATURAS.size()));
            tipo.spawn(server, pos, MobSpawnType.MOB_SUMMONED);
        }
        server.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 40, 1.5, 1, 1.5, 0.1);
        server.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 2.0F, 1.0F);
    }

    private static void tempo(ServerLevel server, Player player) {
        long hora = server.getDayTime() % 24000L;
        boolean ehDia = hora < 12000L;
        long base = server.getDayTime() - hora;
        server.setDayTime(base + (ehDia ? 13000L : 24000L + 1000L));
        server.setWeatherParameters(12000, 0, false, false);
        player.displayClientMessage(Component.translatable(ehDia ? "msg.onipotencia.noite" : "msg.onipotencia.dia"), true);
        server.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    // ---------- Visual ----------

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("msg.onipotencia.poder_atual", getPoder(stack).nome()));
        if (getPoder(stack) == Poder.RAIO) {
            tooltip.add(Component.translatable("msg.onipotencia.raio_modo", com.onipotencia.Raios.modo(stack).nome()));
        }
        tooltip.add(Component.translatable("item.onipotencia.cetro.desc1").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.onipotencia.cetro.desc2").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.onipotencia.cetro.desc3").withStyle(ChatFormatting.GRAY));
    }
}
