package com.onipotencia.api;

import com.onipotencia.Coordenadas;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.Event;

/**
 * Avisa a todos os mods (no NeoForge.EVENT_BUS) que uma entidade mudou de lugar nas dimensões espaciais acima da 3ª.
 * Outros mods podem ouvir isto para saber que o jogador não está só em 3D (e, por exemplo, não mirar nele de outra fatia).
 */
public class MudancaDimensionalEvent extends Event {
    private final Entity entidade;
    private final Coordenadas antes, depois;

    public MudancaDimensionalEvent(Entity entidade, Coordenadas antes, Coordenadas depois) {
        this.entidade = entidade;
        this.antes = antes;
        this.depois = depois;
    }

    public Entity getEntidade() {
        return entidade;
    }

    public boolean ehJogador() {
        return entidade instanceof Player;
    }

    /** Cópias: mudar estes objetos não muda nada. Use EspacoSuperior para mudar. */
    public Coordenadas getAntes() {
        return antes.copia();
    }

    public Coordenadas getDepois() {
        return depois.copia();
    }
}
