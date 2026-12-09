package com.onipotencia;

import com.onipotencia.item.CetroItem;
import com.onipotencia.item.CoroaItem;
import com.onipotencia.item.FrutoProibidoItem;
import com.onipotencia.item.InfinitoItem;
import com.onipotencia.item.OmnipotenceItem;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Onipotencia.MODID);

    /** /give @s onipotencia:omnipotence */
    public static final DeferredItem<OmnipotenceItem> OMNIPOTENCE = ITEMS.register("omnipotence",
            () -> new OmnipotenceItem(new Item.Properties()
                    .stacksTo(1)
                    .rarity(Rarity.EPIC)
                    .fireResistant()));

    /** O item animado que abre a tela de desejos. */
    public static final DeferredItem<InfinitoItem> INFINITO = ITEMS.register("infinito",
            () -> new InfinitoItem(new Item.Properties()
                    .stacksTo(1)
                    .rarity(Rarity.EPIC)
                    .fireResistant()));

    // ---- Extras ----

    public static final DeferredItem<CetroItem> CETRO = ITEMS.register("cetro",
            () -> new CetroItem(new Item.Properties()
                    .stacksTo(1)
                    .rarity(Rarity.EPIC)
                    .fireResistant()));

    public static final DeferredItem<CoroaItem> COROA = ITEMS.register("coroa",
            () -> new CoroaItem(new Item.Properties()
                    .stacksTo(1)
                    .rarity(Rarity.EPIC)
                    .fireResistant()));

    public static final DeferredItem<FrutoProibidoItem> FRUTO_PROIBIDO = ITEMS.register("fruto_proibido",
            () -> new FrutoProibidoItem(new Item.Properties()
                    .rarity(Rarity.EPIC)
                    .food(new FoodProperties.Builder()
                            .nutrition(20)
                            .saturationModifier(1.2F)
                            .alwaysEdible()
                            .build())));

    /** Ovos dos chefes cósmicos. */
    public static final net.neoforged.neoforge.registries.DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> OVO_HEROBRINE = ITEMS.register("herobrine_cosmico_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.HEROBRINE, 0x0b0626, 0x8a4dff, new Item.Properties()));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> OVO_WARDEN = ITEMS.register("warden_cosmico_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.WARDEN, 0x03161a, 0x2fe0d0, new Item.Properties()));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> OVO_STEVE_COSMICO = ITEMS.register("steve_cosmico_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.STEVE_COSMICO, 0x0a1a40, 0xffd24a, new Item.Properties()));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> OVO_NOTCH_COSMICO = ITEMS.register("notch_cosmico_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.NOTCH_COSMICO, 0x03140c, 0x40ff80, new Item.Properties()));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> OVO_GALINHA_COSMICA = ITEMS.register("galinha_cosmica_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.GALINHA_COSMICA, 0x8a6cff, 0xff6fc0, new Item.Properties()));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> OVO_GALINHA_CORROMPIDA = ITEMS.register("galinha_corrompida_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.GALINHA_CORROMPIDA, 0x3a0408, 0xff2020, new Item.Properties()));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> OVO_HEROBRINE_NORMAL = ITEMS.register("herobrine_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.HEROBRINE_NORMAL, 0x00a8a8, 0xffffff, new Item.Properties()));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> OVO_STEVE_NORMAL = ITEMS.register("steve_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.STEVE_NORMAL, 0x00a8a8, 0x463aa5, new Item.Properties()));
    /** O ovo cósmico (o que a Galinha Cósmica taca). */
    public static final net.neoforged.neoforge.registries.DeferredItem<Item> OVO_COSMICO = ITEMS.register("ovo_cosmico", () -> new Item(new Item.Properties()));

    private ModItems() {}
}
