package com.onipotencia.item;

import net.minecraft.world.item.Item;

/**
 * A base dos itens da Onipotência. Ela existe por um motivo só: o pig2mod (Pig2) reescreve, no carregamento, toda classe
 * de outro mod que estende Item diretamente, e troca o mundo que use()/inventoryTick() recebem por um mundo falso (ou pela
 * primeira dimensão que ele viu). Com uma classe no meio, os itens não são mais "filhos diretos" de Item e ficam intactos.
 */
public class ItemDaOnipotencia extends Item {
    public ItemDaOnipotencia(Properties propriedades) {
        super(propriedades);
    }
}
