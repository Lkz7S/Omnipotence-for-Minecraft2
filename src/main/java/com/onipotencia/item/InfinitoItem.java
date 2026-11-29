package com.onipotencia.item;

import com.onipotencia.Desejos;
import com.onipotencia.ModAttachments;
import com.onipotencia.network.AbrirTelaPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/**
 * Infinito: clique direito abre a tela de desejos (só para quem é Onipotente).
 * A tecla I (configurável) também abre a tela, mesmo sem o item na mão.
 */
public class InfinitoItem extends Item {
    public InfinitoItem(Properties properties) {
        super(properties);
    }

    public static void tentarAbrir(ServerPlayer sp) {
        if (ModAttachments.get(sp).onipotente()) {
            PacketDistributor.sendToPlayer(sp, AbrirTelaPayload.INSTANCE);
        } else {
            Desejos.responder(sp, Component.literal("O Infinito não responde a mortais.")
                    .withStyle(ChatFormatting.DARK_PURPLE));
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) {
            tentarAbrir(sp);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.onipotencia.infinito.desc").withStyle(ChatFormatting.LIGHT_PURPLE));
    }
}
