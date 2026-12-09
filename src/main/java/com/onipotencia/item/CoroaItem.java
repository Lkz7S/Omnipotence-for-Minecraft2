package com.onipotencia.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class CoroaItem extends ItemDaOnipotencia {
    public CoroaItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.onipotencia.coroa.desc1").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("item.onipotencia.coroa.desc2").withStyle(ChatFormatting.GRAY));
    }
}
