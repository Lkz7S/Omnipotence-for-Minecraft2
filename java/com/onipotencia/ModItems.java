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

    private ModItems() {}
}
