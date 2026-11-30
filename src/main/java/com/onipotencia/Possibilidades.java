package com.onipotencia;

import com.onipotencia.api.ProvedorDePossibilidades;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * A 9ª dimensão: a da possibilidade pura. Um lugar não tem um estado só: tem a lista de tudo o que poderia ser
 * (os outros jeitos do mesmo bloco, o que ele é nas outras fatias, o que já foi na história, o que vira na 7ª
 * dimensão, como seria representado na 8ª, os parentes dele, e o que outros mods disserem).
 * Quem está na superposição vê tudo isso ao mesmo tempo; ao interagir, colapsa e escolhe um.
 */
public final class Possibilidades {
    private Possibilidades() {}

    private static final List<ProvedorDePossibilidades> PROVEDORES = new CopyOnWriteArrayList<>();

    public static void registrar(ProvedorDePossibilidades p) {
        if (p != null) PROVEDORES.add(p);
    }

    /** No cliente o ClientSetup põe aqui as camadas que ele conhece. */
    public interface CamadasDoCliente {
        Collection<BlockState> em(long pos);
    }

    public static CamadasDoCliente cliente = pos -> List.of();

    public static List<BlockState> de(Level nivel, BlockPos pos, BlockState atual, int max) {
        LinkedHashSet<BlockState> out = new LinkedHashSet<>();
        long lp = pos.asLong();
        boolean entrou = Visao.entrar();
        try {
            // os outros jeitos do mesmo bloco (virado, aceso, crescido...)
            for (Property<?> p : atual.getProperties()) {
                out.add(proximo(atual, p));
                if (out.size() >= 2) break;
            }
            // o que ele é nas outras camadas
            if (nivel.isClientSide()) {
                out.addAll(cliente.em(lp));
            } else {
                Camadas c = Camadas.seCarregada(nivel);
                if (c != null) {
                    for (Long2ObjectMap.Entry<Long2ObjectOpenHashMap<BlockState>> e : c.camadas.long2ObjectEntrySet()) {
                        BlockState s = e.getValue().get(lp);
                        if (s != null) out.add(s);
                    }
                    out.addAll(c.historiaDe(lp, 2));
                }
            }
            if (!atual.isAir()) {
                for (int d = 1; d <= 2; d++) out.add(Reorganizacao.de(atual, d));
                for (int n = 1; n <= 2; n++) {
                    Representacoes.Rep r = Representacoes.gerar(atual.getBlock(), n * 4 + 1);
                    if (r != null && r.aparencia() != null) out.add(Reorganizacao.copiar(atual, r.aparencia()));
                }
                BlockState f = Reorganizacao.familiar(atual.getBlock(), lp);
                if (f != null) out.add(Reorganizacao.copiar(atual, f));
            }
            for (ProvedorDePossibilidades p : PROVEDORES) {
                try {
                    List<BlockState> l = p.possiveis(nivel, pos, atual);
                    if (l != null) out.addAll(l);
                } catch (Throwable ignored) {
                    // um provedor de outro mod com erro não derruba nada
                }
            }
        } finally {
            Visao.sair(entrou);
        }
        out.remove(atual);
        out.remove(null);
        List<BlockState> l = new ArrayList<>(out);
        return l.size() > max ? l.subList(0, max) : l;
    }

    private static <T extends Comparable<T>> BlockState proximo(BlockState s, Property<T> p) {
        List<T> valores = new ArrayList<>(p.getPossibleValues());
        int i = valores.indexOf(s.getValue(p));
        return s.setValue(p, valores.get((i + 1) % valores.size()));
    }

    /** Colapsa a superposição: o bloco vira uma das possibilidades (a escolhida, se for válida, senão uma ao acaso). */
    public static void colapsar(ServerPlayer p, BlockPos pos, BlockState escolhido) {
        ServerLevel nivel = p.serverLevel();
        BlockState atual = Hiperespaco.blocoVisto(p, pos);
        List<BlockState> possiveis = de(nivel, pos, atual, 8);
        if (possiveis.isEmpty()) {
            Desejos.erro(p, "nove_sem_possibilidades");
            return;
        }
        BlockState s = escolhido != null && possiveis.contains(escolhido) ? escolhido
                : possiveis.get(nivel.random.nextInt(possiveis.size()));
        if (!Hiperespaco.escrever(p, pos, s)) return;
        nivel.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 20, 0.4, 0.4, 0.4, 0.05);
        nivel.sendParticles(ParticleTypes.WITCH, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 12, 0.4, 0.4, 0.4, 0.02);
        nivel.playSound(null, pos, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.BLOCKS, 1.0F, 1.6F);
        p.displayClientMessage(Desejos.msg("nove_colapsou", s.getBlock().getName(), possiveis.size())
                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }
}
