package com.onipotencia;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Onipotencia.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> ONIPOTENCIA_TAB = TABS.register("onipotencia",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.onipotencia"))
                    .icon(() -> new ItemStack(ModItems.OMNIPOTENCE.get()))
                    .displayItems((params, output) -> {
                        output.accept(ModItems.OMNIPOTENCE.get());
                        output.accept(ModItems.INFINITO.get());
                        output.accept(ModItems.CETRO.get());
                        output.accept(ModItems.COROA.get());
                        output.accept(ModItems.FRUTO_PROIBIDO.get());
                    })
                    .build());

    private ModCreativeTabs() {}
}
