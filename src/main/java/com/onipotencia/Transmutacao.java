package com.onipotencia;

import com.onipotencia.network.CamadaPayload;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Transmutação: qualquer bloco em qualquer outro (inclusive de outros mods), e manipulação de entidades.
 *
 * "transforme esse bloco em ouro" (o que você olha), "transforme o bloco na minha mão em diamante",
 * "a água vira lava", "transforme toda a pedra num raio de 30 em ar", "transforme tudo num raio de 5 em vidro",
 * "transforme esse zumbi em vaca", "transforme os esqueletos em aldeões", "transforme o dragão em galinha",
 * "transforme esse zumbi em pedra", "duplique esse mob 3 vezes" (qualquer entidade, de qualquer mod: copia o NBT todo).
 *
 * Respeita a camada da realidade onde você está (noutra fatia de 4D, a transmutação acontece só lá).
 */
public final class Transmutacao {
    private Transmutacao() {}

    public static final int RAIO_MAXIMO = 256;

    private static final String[] SEPARADORES = {" vira ", " virar ", " virem ", " viram ", " vire ", " se torna ", " se tornar ",
            " se tornam ", " se tornem ", " becomes ", " become ", " turn into ", " turns into ", " into ", " se convierte en ",
            " se convierten en ", " se vuelve ", " se vuelven ", " em ", " en "};
    /** Só se não tiver nenhum dos de cima ("convert stone to glass"). */
    private static final String[] SEPARADORES_FRACOS = {" para ", " to ", " in "};
    private static final Pattern RAIO = Pattern.compile(
            "\\s(?:num|em um|no|dentro de um|de|within a|in a|en un|a)?\\s*(?:raio|radius|radio)\\s*(?:de|of)?\\s*(\\d+(?:\\.\\d+)?)\\s*(?:blocos?|blocks?|bloques?)?");
    private static final Pattern BLOCOS = Pattern.compile("\\s(\\d+(?:\\.\\d+)?)\\s*(?:blocos?|blocks?|bloques?)\\b");
    private static final String[] VERBOS = {"transmutar", "transmute", "transmuta", "transmutem", "transformar", "transforme",
            "transforma", "transformem", "transform", "converter", "converta", "converte", "convert", "convertir", "convierte",
            "convierta", "turn", "faca", "faz", "haga", "haz", "make", "quero", "que", "a", "o", "as", "os", "the", "el", "la", "los",
            "las", "um", "uma", "un", "una", "all", "por", "favor", "please", "agora", "now"};

    /** A frase fala de uma dimensão do jogo ("transformar o nether em gelo"): isso é a regra de terreno, não a transmutação. */
    public static boolean ehRegraDeDimensao(String comEspacos) {
        for (String w : new String[]{" nether ", " end ", " overworld ", " dimensao ", " dimension ", " mundo normal ", " vazio ",
                " celestial ", " o mundo ", " the world "}) {
            if (comEspacos.contains(w)) return true;
        }
        return comEspacos.contains(" mortal ");
    }

    private static boolean tem(String t, String... w) {
        for (String s : w) if (t.contains(s)) return true;
        return false;
    }

    private static BlockState blocoDoNome(String texto, Desejos.Idioma id) {
        String t = " " + texto.trim() + " ";
        if (tem(t, " agua ", " water ")) return Blocks.WATER.defaultBlockState();
        if (tem(t, " lava ")) return Blocks.LAVA.defaultBlockState();
        if (tem(t, " ar ", " air ", " nada ", " nothing ", " aire ", " vazio ", " empty ")) return Blocks.AIR.defaultBlockState();
        Block b = Alvos.blocoCitado(texto, id);
        return b == null ? null : b.defaultBlockState();
    }

    public static void comando(ServerPlayer p, Desejos.Pedido d) {
        String t = " " + d.texto() + " ";
        Integer raio = null;
        Matcher mr = RAIO.matcher(t);
        if (mr.find()) {
            raio = (int) Math.min(RAIO_MAXIMO, Double.parseDouble(mr.group(1)));
            t = t.substring(0, mr.start()) + " " + t.substring(mr.end());
        } else {
            Matcher mb = BLOCOS.matcher(t);
            if (mb.find()) {
                raio = (int) Math.min(RAIO_MAXIMO, Double.parseDouble(mb.group(1)));
                t = t.substring(0, mb.start()) + " " + t.substring(mb.end());
            }
        }
        // o último separador divide "o que" de "em que"
        int corte = -1;
        String sep = null;
        for (String s : SEPARADORES) {
            int i = t.lastIndexOf(s);
            if (i > corte) {
                corte = i;
                sep = s;
            }
        }
        if (corte < 0) {
            for (String s : SEPARADORES_FRACOS) {
                int i = t.lastIndexOf(s);
                if (i > corte) {
                    corte = i;
                    sep = s;
                }
            }
        }
        if (corte < 0) {
            Desejos.erro(p, "transmutar_como");
            return;
        }
        String esquerda = limpar(t.substring(0, corte));
        String direita = " " + t.substring(corte + sep.length()).trim() + " ";
        EntityType<?> paraMob = null;
        Alvos.Citado cm = Alvos.tipoCitado(direita.trim(), d.idioma());
        if (cm != null) paraMob = cm.tipo();
        BlockState paraBloco = blocoDoNome(direita, d.idioma());
        if (paraMob != null && paraBloco != null && !paraBloco.isAir()) {
            // "vaca" é mais criatura do que bloco; se a palavra do bloco for maior, ganha o bloco
            if (Alvos.blocoCitado(direita.trim(), d.idioma()) != null && direita.contains(" bloco")) paraMob = null;
            else paraBloco = null;
        }

        // ---- da mão ----
        if (tem(" " + esquerda + " ", " mao ", " hand ", " mano ", " segurando ", " holding ", " sosteniendo ", " na minha mao ")) {
            transmutarMao(p, direita, paraBloco, d);
            return;
        }
        if (paraBloco == null && paraMob == null) {
            Desejos.erro(p, "transmutar_para_que");
            return;
        }
        // ---- uma criatura ----
        Alvos.Citado deMob = Alvos.tipoCitado(esquerda, d.idioma());
        boolean demonstrativo = Alvos.mirado(" " + esquerda + " ");
        boolean falaDeBloco = tem(" " + esquerda + " ", " bloco ", " block ", " bloque ");
        if (deMob != null || (demonstrativo && !falaDeBloco && Alvos.entidadeMirada(p, 64) != null)) {
            Alvos.Resultado r = Alvos.escolher(p, esquerda, false, d.idioma());
            if (r.vazio()) {
                Desejos.semAlvo(p, r);
                return;
            }
            converterEntidades(p, r.alvos(), paraMob, paraBloco);
            return;
        }
        // ---- blocos ----
        ServerLevel nivel = p.serverLevel();
        HitResult hit = p.pick(128, 0, false);
        BlockPos mirado = hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK ? b.getBlockPos() : null;
        boolean tudo = tem(" " + esquerda + " ", " tudo ", " everything ", " todo ", " todos os blocos ", " all blocks ", " qualquer ");
        BlockState de = tudo ? null : blocoDoNome(esquerda, d.idioma());
        if (!tudo && de == null) {
            if (mirado == null) {
                Desejos.erro(p, "transmutar_qual_bloco");
                return;
            }
            // só um bloco: o que você está olhando
            if (paraMob != null) {
                Hiperespaco.escrever(p, mirado, Blocks.AIR.defaultBlockState());
                Entity e = paraMob.create(nivel);
                if (e != null) {
                    e.moveTo(mirado.getX() + 0.5, mirado.getY(), mirado.getZ() + 0.5, p.getYRot() + 180, 0);
                    finalizar(nivel, e);
                    nivel.addFreshEntity(e);
                    copiarFatia(p, e);
                }
                efeito(nivel, mirado);
                Desejos.ok(p, "transmutado_um", paraMob.getDescription());
                return;
            }
            BlockState velho = Hiperespaco.blocoVisto(p, mirado);
            BlockState novo = Reorganizacao.copiar(velho, paraBloco);
            if (Hiperespaco.escrever(p, mirado, novo)) {
                efeito(nivel, mirado);
                Desejos.ok(p, "transmutado_um", paraBloco.getBlock().getName());
            }
            return;
        }
        if (paraBloco == null) {
            Desejos.erro(p, "transmutar_bloco_em_mob");
            return;
        }
        int r = raio != null ? Math.max(1, raio) : (tudo ? 6 : (tem(" " + esquerda + " ", " toda ", " todo ", " todos ", " todas ", " all ") ? 32 : 16));
        BlockPos centro = mirado != null && raio == null && !tudo && r <= 16 && de != null ? mirado : p.blockPosition();
        TRABALHOS.add(new Trabalho(p, nivel, centro, r, de == null ? null : de.getBlock(), paraBloco));
        Desejos.ok(p, "transmutando", r, de == null ? Desejos.msg("transmutar_tudo") : de.getBlock().getName(), paraBloco.getBlock().getName());
    }

    private static String limpar(String esquerda) {
        StringBuilder sb = new StringBuilder();
        for (String w : esquerda.trim().split(" ")) {
            if (w.isEmpty()) continue;
            boolean verbo = false;
            for (String v : VERBOS) if (w.equals(v)) verbo = true;
            if (!verbo || sb.length() > 0 && !w.equals("que")) sb.append(w).append(' ');
        }
        return sb.toString().trim();
    }

    private static void transmutarMao(ServerPlayer p, String direita, BlockState paraBloco, Desejos.Pedido d) {
        ItemStack mao = p.getMainHandItem();
        if (mao.isEmpty()) {
            Desejos.erro(p, "transmutar_mao_vazia");
            return;
        }
        Item alvo = Alvos.itemCitado(direita.trim(), d.idioma());
        if (alvo == null && paraBloco != null && !paraBloco.isAir()) alvo = paraBloco.getBlock().asItem();
        if (alvo == null && paraBloco != null && paraBloco.isAir()) alvo = Items.AIR;
        if (alvo == null) {
            Desejos.erro(p, "transmutar_para_que");
            return;
        }
        ItemStack novo = alvo == Items.AIR ? ItemStack.EMPTY : new ItemStack(alvo, Math.min(mao.getCount(), new ItemStack(alvo).getMaxStackSize()));
        p.setItemInHand(InteractionHand.MAIN_HAND, novo);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.2F);
        p.serverLevel().sendParticles(ParticleTypes.ENCHANT, p.getX(), p.getY() + 1.2, p.getZ(), 30, 0.4, 0.4, 0.4, 0.5);
        Desejos.ok(p, "transmutado_mao", novo.isEmpty() ? Desejos.msg("transmutar_nada") : novo.getHoverName());
    }

    // =====================================================================
    // Entidades: conversão e duplicação
    // =====================================================================

    private static void finalizar(ServerLevel nivel, Entity e) {
        if (e instanceof Mob m) {
            try {
                EventHooks.finalizeMobSpawn(m, nivel, nivel.getCurrentDifficultyAt(m.blockPosition()), MobSpawnType.CONVERSION, null);
            } catch (Throwable ignored) {
                // alguns mobs de outros mods não gostam: nasce sem isso
            }
        }
    }

    private static void copiarFatia(Entity de, Entity para) {
        Coordenadas c = Hiperespaco.de(de);
        if (c != null && !c.naFatiaBase()) {
            Coordenadas n = new Coordenadas();
            n.w = c.fw();
            n.v = c.fv();
            n.posto = de instanceof Player ? 3 : c.posto;
            Hiperespaco.definir(para, n);
        }
    }

    private static void converterEntidades(ServerPlayer p, List<Entity> alvos, EntityType<?> paraMob, BlockState paraBloco) {
        ServerLevel nivel = p.serverLevel();
        int n = 0, recusados = 0;
        for (Entity velho : alvos) {
            if (velho instanceof Player || velho.isRemoved()) {
                recusados++;
                continue;
            }
            if (Blindagem.protegido(velho) || Transcendencia.naoMorre(Transcendencia.leis(velho))) {
                recusados++;
                continue;
            }
            BlockPos pos = velho.blockPosition();
            if (paraMob != null) {
                Entity novo = paraMob.create(nivel);
                if (novo == null) continue;
                novo.moveTo(velho.getX(), velho.getY(), velho.getZ(), velho.getYRot(), velho.getXRot());
                if (velho.hasCustomName()) {
                    novo.setCustomName(velho.getCustomName());
                    novo.setCustomNameVisible(velho.isCustomNameVisible());
                }
                finalizar(nivel, novo);
                if (novo instanceof Mob m && velho instanceof Mob vm && vm.isPersistenceRequired()) m.setPersistenceRequired();
                if (novo instanceof LivingEntity nv && velho instanceof LivingEntity ov && ov.getMaxHealth() > 0) {
                    float frac = Math.max(0.05F, Math.min(1.0F, ov.getHealth() / ov.getMaxHealth()));
                    if (!Float.isNaN(frac)) nv.setHealth(nv.getMaxHealth() * frac);
                }
                nivel.addFreshEntity(novo);
                copiarFatia(velho, novo);
            } else if (paraBloco != null) {
                int altura = Math.max(1, (int) Math.ceil(velho.getBbHeight()));
                for (int y = 0; y < Math.min(altura, 4); y++) {
                    BlockPos b = pos.above(y);
                    if (Hiperespaco.blocoVisto(p, b).canBeReplaced()) Hiperespaco.escrever(p, b, paraBloco);
                }
            }
            efeito(nivel, pos);
            velho.discard();
            n++;
        }
        if (n == 0) Desejos.erro(p, recusados > 0 ? "transmutar_recusou" : "transmutar_falhou");
        else Desejos.ok(p, "convertidos", n, paraMob != null ? paraMob.getDescription() : paraBloco.getBlock().getName());
    }

    private static final String[] PALAVRAS_DE_ITEM = {" item", " itens", " espada", " objeto", " isso na mao", " stack", " pilha",
            " mao ", " hand ", " mano ", " ferramenta", " tool", " sword", " na minha mao"};

    /** "duplique esse zumbi", "duplique os porcos 3 vezes" (qualquer entidade, de qualquer mod). Sem criatura: o item da mão. */
    public static void duplicar(ServerPlayer p, Desejos.Pedido d) {
        if (d.tem(PALAVRAS_DE_ITEM)) {
            Desejos.duplicar(p, d);
            return;
        }
        Alvos.Resultado r = Alvos.escolher(p, d.texto(), false, d.idioma());
        if (r.vazio()) {
            if (!p.getMainHandItem().isEmpty()) Desejos.duplicar(p, d);
            else Desejos.semAlvo(p, r);
            return;
        }
        int vezes = (int) Math.max(1, Math.min(d.valor(1), 100));
        ServerLevel nivel = p.serverLevel();
        int feitos = 0, recusados = 0;
        for (Entity e : r.alvos()) {
            if (e instanceof Player) {
                recusados++;
                continue;
            }
            for (int i = 0; i < vezes && feitos < 300; i++) {
                double ang = (i + 1) * 2.39996, dist = 0.8 + 0.35 * i;
                Entity c = copiar(e, nivel, Math.cos(ang) * dist, Math.sin(ang) * dist);
                if (c != null) feitos++;
            }
            efeito(nivel, e.blockPosition());
        }
        if (feitos == 0) Desejos.erro(p, recusados > 0 ? "duplicar_jogador" : "duplicar_falhou");
        else Desejos.ok(p, "duplicados", feitos);
    }

    /** Copia uma entidade inteira pelo NBT (vale para entidades de outros mods): só troca os UUIDs. */
    public static Entity copiar(Entity e, ServerLevel nivel, double dx, double dz) {
        CompoundTag tag = new CompoundTag();
        boolean ok;
        try {
            ok = e.isPassenger() ? e.saveAsPassenger(tag) : e.save(tag);
        } catch (Throwable t) {
            return null;
        }
        if (!ok) return null;
        tirarUuids(tag);
        Entity copia = EntityType.loadEntityRecursive(tag, nivel, en -> {
            en.moveTo(e.getX() + dx, e.getY(), e.getZ() + dz, e.getYRot(), e.getXRot());
            return en;
        });
        if (copia == null) return null;
        return nivel.tryAddFreshEntityWithPassengers(copia) ? copia : null;
    }

    private static void tirarUuids(CompoundTag t) {
        t.remove("UUID");
        ListTag passageiros = t.getList("Passengers", Tag.TAG_COMPOUND);
        for (int i = 0; i < passageiros.size(); i++) tirarUuids(passageiros.getCompound(i));
    }

    private static void efeito(ServerLevel nivel, BlockPos pos) {
        nivel.sendParticles(ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 40, 0.4, 0.6, 0.4, 0.6);
        nivel.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 20, 0.3, 0.5, 0.3, 0.05);
        nivel.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0F, 0.8F);
    }

    // =====================================================================
    // Transmutação em área (aos poucos, para não travar)
    // =====================================================================

    private static final List<Trabalho> TRABALHOS = new ArrayList<>();

    private static final class Trabalho {
        final ServerPlayer dono;
        final ServerLevel nivel;
        final BlockPos centro;
        final int raio;
        final Block de;
        final BlockState para;
        final int minY, maxY;
        int x, y, z, feitos;
        final boolean pequeno;

        Trabalho(ServerPlayer dono, ServerLevel nivel, BlockPos centro, int raio, Block de, BlockState para) {
            this.dono = dono;
            this.nivel = nivel;
            this.centro = centro;
            this.raio = raio;
            this.de = de;
            this.para = para;
            this.minY = Math.max(nivel.getMinBuildHeight(), centro.getY() - raio);
            this.maxY = Math.min(nivel.getMaxBuildHeight() - 1, centro.getY() + raio);
            this.x = -raio;
            this.y = minY;
            this.z = -raio;
            this.pequeno = raio <= 8;
        }

        /** true = terminou. */
        boolean passo() {
            int olhados = 0, trocados = 0;
            long r2 = (long) raio * raio;
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            Coordenadas co = Hiperespaco.de(dono);
            boolean naCamada = co != null && !co.escreveNoMundo();
            long chave = 0;
            if (naCamada) {
                if (co.temFase()) return true;
                chave = co.prof > 0 ? Camadas.profundidade(co.prof) : co.chaveFatia();
            }
            LongArrayList lotePos = new LongArrayList();
            IntArrayList loteIds = new IntArrayList();
            Camadas camadas = naCamada ? Camadas.de(nivel) : null;
            while (x <= raio) {
                long dx2 = (long) x * x;
                if (dx2 + (long) z * z <= r2) {
                    int cx = centro.getX() + x, cz = centro.getZ() + z;
                    if (nivel.hasChunkAt(m.set(cx, centro.getY(), cz))) {
                        for (; y <= maxY; y++) {
                            long dy = y - centro.getY();
                            if (dx2 + (long) z * z + dy * dy > r2) continue;
                            m.set(cx, y, cz);
                            BlockState real = nivel.getBlockState(m);
                            BlockState atual = naCamada ? Visao.paraEntidade(dono, co, m.asLong(), real) : real;
                            olhados++;
                            if (atual.isAir() || (de != null && atual.getBlock() != de) || atual.getBlock() == para.getBlock()) continue;
                            if (de == null && atual.getDestroySpeed(nivel, m) < 0) continue; // "tudo" não mexe em bedrock e portais
                            BlockState novo = Reorganizacao.copiar(atual, para);
                            if (naCamada) {
                                BlockState guardar = Camadas.tipo(chave) == Camadas.FATIA && novo == real ? null : novo;
                                camadas.escrever(chave, m.asLong(), guardar);
                                lotePos.add(m.asLong());
                                loteIds.add(guardar == null ? -1 : Block.getId(guardar));
                            } else {
                                nivel.setBlock(m, novo, pequeno ? Block.UPDATE_ALL : Block.UPDATE_CLIENTS);
                            }
                            trocados++;
                            feitos++;
                            if (olhados > 200_000 || trocados > 12_000) {
                                y++;
                                enviar(chave, lotePos, loteIds);
                                return false;
                            }
                        }
                    }
                }
                y = minY;
                z++;
                if (z > raio) {
                    z = -raio;
                    x++;
                }
                if (olhados > 200_000) {
                    enviar(chave, lotePos, loteIds);
                    return false;
                }
            }
            enviar(chave, lotePos, loteIds);
            return true;
        }

        private void enviar(long chave, LongArrayList pos, IntArrayList ids) {
            if (pos.isEmpty()) return;
            Hiperespaco.ATIVO = true;
            PacketDistributor.sendToPlayersInDimension(nivel, new CamadaPayload(chave, true, false, pos.toLongArray(), ids.toIntArray()));
        }
    }

    @SubscribeEvent
    public static void aoTick(ServerTickEvent.Post event) {
        if (TRABALHOS.isEmpty()) return;
        Iterator<Trabalho> it = TRABALHOS.iterator();
        int feitosNesteTick = 0;
        while (it.hasNext() && feitosNesteTick < 2) {
            Trabalho t = it.next();
            boolean fim;
            try {
                fim = t.dono.isRemoved() || t.passo();
            } catch (Throwable e) {
                fim = true;
            }
            feitosNesteTick++;
            if (fim) {
                it.remove();
                if (!t.dono.isRemoved()) {
                    t.dono.displayClientMessage(Desejos.msg("transmutado_area", t.feitos).withStyle(ChatFormatting.LIGHT_PURPLE), false);
                    t.nivel.playSound(null, t.dono.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 1.0F);
                }
            }
        }
    }
}
