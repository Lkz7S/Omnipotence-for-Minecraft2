package com.onipotencia.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

public class FrutoProibidoItem extends ItemDaOnipotencia {
    private static final int DOIS_MINUTOS = 20 * 120;

    public FrutoProibidoItem(Properties properties) {
        super(properties);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!level.isClientSide()) {
            entity.heal(entity.getMaxHealth());
            entity.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, DOIS_MINUTOS, 9));
            entity.addEffect(new MobEffectInstance(MobEffects.REGENERATION, DOIS_MINUTOS, 2));
            entity.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, DOIS_MINUTOS, 2));
            entity.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, DOIS_MINUTOS, 2));
            entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, DOIS_MINUTOS, 1));
            entity.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, DOIS_MINUTOS, 0));
            entity.addEffect(new MobEffectInstance(MobEffects.GLOWING, DOIS_MINUTOS, 0));
        }
        return super.finishUsingItem(stack, level, entity);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.onipotencia.fruto_proibido.desc").withStyle(ChatFormatting.LIGHT_PURPLE));
    }
}
