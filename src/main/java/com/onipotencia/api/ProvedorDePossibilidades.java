package com.onipotencia.api;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * Para a 9ª dimensão (a da possibilidade pura): em vez de um estado só, um lugar tem a lista de tudo o que poderia
 * ser. Outros mods podem registrar o seu (EspacoSuperior.registrarProvedor) para dizer o que os blocos deles podem ser.
 */
@FunctionalInterface
public interface ProvedorDePossibilidades {
    /** Estados que este lugar poderia ter (pode devolver uma lista vazia). Chamado na thread do jogo. */
    List<BlockState> possiveis(Level nivel, BlockPos pos, BlockState atual);
}
