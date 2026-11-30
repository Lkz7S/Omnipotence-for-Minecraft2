package com.onipotencia;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pedidos da 8ª dimensão (a da representação):
 * "na oitava dimensão, a pedra parece vidro", "representação 12 da pedra", "a pedra soa como lã",
 * "a pedra solta diamante", "a pedra sem colisão", "esse bloco invisível", "representação original da pedra".
 */
public final class Oitava {
    private Oitava() {}

    private static final String[] APARENCIA = {" parecer ", " parece ", " pareca ", " aparencia de ", " aparencia ", " look like ",
            " looks like ", " parezca ", " parecerse a ", " parecer um ", " parecer uma "};
    private static final String[] SOM = {" soar como ", " soa como ", " soe como ", " som de ", " sound like ", " sounds like ",
            " suene como ", " suena como ", " sonido de "};
    private static final String[] DROP = {" dropar ", " dropa ", " drope ", " soltar ", " solta ", " solte ", " drop ", " drops ",
            " suelte ", " suelta ", " soltar "};
    private static final String[] FIM = {" e ", ",", " soa", " soe", " som ", " drop", " solt", " sem colis", " sound", " suen",
            " parec", " no collision", " sin colis", " and "};

    /** O que vem depois de uma das palavras, até a próxima parte do pedido. */
    private static String depois(String t, String[] chaves) {
        for (String k : chaves) {
            int i = t.indexOf(k);
            if (i < 0) continue;
            String r = t.substring(i + k.length());
            int fim = r.length();
            for (String f : FIM) {
                int j = r.indexOf(f);
                if (j > 0 && j < fim) fim = j;
            }
            return " " + r.substring(0, fim).trim() + " ";
        }
        return null;
    }

    private static int primeiraChave(String t) {
        int menor = t.length();
        for (String[] grupo : new String[][]{APARENCIA, SOM, DROP, {" represent", " sem colis", " no collision", " sin colis",
                " invisiv", " invisib", " solid", " original"}}) {
            for (String k : grupo) {
                int i = t.indexOf(k);
                if (i >= 0 && i < menor) menor = i;
            }
        }
        return menor;
    }

    private static BlockState blocoDoNome(String texto, Desejos.Idioma id) {
        String t = " " + texto.trim() + " ";
        if (t.contains(" agua ") || t.contains(" water ")) return Blocks.WATER.defaultBlockState();
        if (t.contains(" lava ")) return Blocks.LAVA.defaultBlockState();
        if (t.contains(" ar ") || t.contains(" air ") || t.contains(" nada ") || t.contains(" nothing ") || t.contains(" aire ")) {
            return Blocks.AIR.defaultBlockState();
        }
        Block b = Alvos.blocoCitado(texto, id);
        return b == null ? null : b.defaultBlockState();
    }

    public static void comando(ServerPlayer p, Desejos.Pedido d) {
        MinecraftServer server = p.serverLevel().getServer();
        ServerLevel nivel = p.serverLevel();
        String t = " " + d.texto() + " ";
        // de quem: esse bloco (só ele) ou um tipo de bloco (todos)
        String sujeito = t.substring(0, Math.max(0, primeiraChave(t)));
        boolean esse = Alvos.mirado(sujeito) || d.tem(" esse bloco", " este bloco", " this block", " ese bloque", " isso ", " this ");
        Block tipo = null;
        BlockPos lugar = null;
        HitResult hit = p.pick(64, 0, false);
        if (!esse) {
            BlockState s = blocoDoNome(sujeito.replace(" representacao ", " ").replace(" oitava ", " "), d.idioma());
            if (s == null) {
                // "representação 12 da pedra": o bloco vem depois
                int i = t.indexOf(" represent");
                if (i >= 0) {
                    String dep = t.substring(i).replaceAll("\\d+", " ");
                    BlockState s2 = blocoDoNome(dep.replace(" representacao ", " ").replace(" original ", " "), d.idioma());
                    if (s2 != null && !s2.isAir()) s = s2;
                }
            }
            if (s != null && !s.isAir()) tipo = s.getBlock();
        }
        if (tipo == null) {
            if (hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK) {
                if (esse) lugar = b.getBlockPos();
                else tipo = nivel.getBlockState(b.getBlockPos()).getBlock();
            } else {
                Desejos.erro(p, "oito_qual_bloco");
                return;
            }
        }
        Block original = tipo != null ? tipo : nivel.getBlockState(lugar).getBlock();
        Camadas camadas = Camadas.de(nivel);
        Representacoes.Rep atual = lugar != null ? camadas.repPos.get(lugar.asLong()) : Representacoes.tipos().get(original);
        Representacoes.Rep nova;
        boolean remover = d.tem(" original", " normal", " padrao", " remover", " tirar", " default", " remove");
        List<Double> nums = Desejos.valores(d.texto().replaceAll("(oitava|8a|8|eighth|octava)\\s*dimens\\w*", " "));
        if (remover && !d.tem(" colisao normal", " normal collision")) {
            nova = null;
        } else if (d.tem(" represent") && !nums.isEmpty() && depois(t, APARENCIA) == null && depois(t, SOM) == null
                && depois(t, DROP) == null) {
            int n = (int) Math.max(0, Math.min(nums.get(0), Representacoes.QUANTAS));
            nova = n == 0 ? null : Representacoes.gerar(original, n);
        } else {
            nova = atual == null ? Representacoes.NENHUMA : atual;
            String ap = depois(t, APARENCIA);
            if (ap != null) {
                BlockState s = blocoDoNome(ap, d.idioma());
                if (s != null) nova = nova.comAparencia(s.getBlock() == original ? null : s);
            }
            if (d.tem(" invisiv", " invisib")) nova = nova.comAparencia(Blocks.AIR.defaultBlockState());
            String so = depois(t, SOM);
            if (so != null) {
                BlockState s = blocoDoNome(so, d.idioma());
                if (s != null && !s.isAir()) nova = nova.comSom(s.getBlock());
            }
            String dr = depois(t, DROP);
            if (dr != null) {
                Item it = Alvos.itemCitado(dr, d.idioma());
                if (it == null) {
                    BlockState s = blocoDoNome(dr, d.idioma());
                    if (s != null) it = s.getBlock().asItem();
                }
                if (it != null && it != Items.AIR) nova = nova.comDrop(it);
                else if (dr.contains(" nada ") || dr.contains(" nothing ")) nova = nova.comDrop(Items.AIR);
            }
            if (d.tem(" sem colis", " no collision", " sin colis", " atravessav", " intangiv", " fantasma")) nova = nova.comColisao(Representacoes.SEM_COLISAO);
            else if (d.tem(" solid", " colisao total", " full collision")) nova = nova.comColisao(Representacoes.SOLIDA);
            else if (d.tem(" colisao normal", " normal collision")) nova = nova.comColisao(Representacoes.NORMAL);
            if (nova == atual || nova == Representacoes.NENHUMA) {
                // nada reconhecido: mostra a atual e as opções
                Desejos.ok(p, "oito_atual", Representacoes.descrever(original, atual));
                Desejos.responder(p, Desejos.msg("oito_dica").withStyle(ChatFormatting.GRAY));
                return;
            }
        }
        if (nova != null && nova.vazia()) nova = null;
        if (lugar != null) {
            if (nova == null) camadas.repPos.remove(lugar.asLong());
            else camadas.repPos.put(lugar.asLong(), nova);
            camadas.setDirty();
        } else {
            Map<Block, Representacoes.Rep> m = new HashMap<>(Representacoes.tipos());
            if (nova == null) m.remove(original);
            else m.put(original, nova);
            Leis.definirRepresentacoesDeTipo(server, m);
        }
        Hiperespaco.ATIVO = true;
        Hiperespaco.enviarRepresentacoesParaTodos(server);
        nivel.playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 0.8F);
        if (nova == null) Desejos.ok(p, "oito_original", original.getName());
        else Desejos.ok(p, lugar != null ? "oito_lugar" : "oito_tipo", original.getName(), Representacoes.descrever(original, nova));
    }
}
