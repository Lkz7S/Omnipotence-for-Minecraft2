package com.onipotencia;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Descobre em quem o poder deve agir, pelo texto:
 * - "desse mob", "this", "ese"            -> a criatura para onde você está olhando
 * - "Steve" (nome de um jogador online)   -> esse jogador
 * - "zumbi" / "dos zumbis" / "zombies"    -> o zumbi mais perto / todos os zumbis num raio de 64 blocos
 * - "dos monstros", "monsters", "monstruos" -> todos os hostis num raio de 64 blocos
 * - "de todos", "everyone", "todos"       -> todas as criaturas num raio de 64 blocos (menos você)
 * - nada disso                            -> você mesmo (ou, se o poder não serve em você, quem você olha)
 */
public final class Alvos {
    private Alvos() {}

    /** @param porTipo o texto citou um tipo de criatura (para a mensagem "nenhum zumbi por perto") */
    public record Resultado(List<Entity> alvos, Component descricao, boolean proprio, boolean porTipo) {
        Resultado(List<Entity> alvos, Component descricao, boolean proprio) {
            this(alvos, descricao, proprio, false);
        }

        public boolean vazio() {
            return alvos.isEmpty();
        }
    }

    private static boolean tem(String texto, String... pedacos) {
        String t = " " + texto + " ";
        for (String p : pedacos) if (t.contains(p)) return true;
        return false;
    }

    public static boolean mirado(String texto) {
        return tem(texto, " desse ", " dessa ", " deste ", " desta ", " esse ", " essa ", " este ", " esta ",
                " aquele ", " aquela ", " daquele ", " daquela ", " olhando ", " this ", " that ", " looking ",
                " ese ", " esa ", " aquel ", " mirando ", " de este ", " de ese ");
    }

    public static boolean monstros(String texto) {
        return tem(texto, "monstr", " mob", "inimig", "enem", "hostil", "hostile");
    }

    public static boolean todos(String texto) {
        return tem(texto, " todos ", " todas ", " tudo ", " all ", " everyone ", " everything ", " todo ", " geral ");
    }

    /** Jogadores online cujo nome aparece no texto (normalizado). */
    public static List<ServerPlayer> jogadoresCitados(ServerPlayer quem, String texto) {
        List<ServerPlayer> out = new ArrayList<>();
        if (quem.getServer() == null) return out;
        String t = " " + texto + " ";
        for (ServerPlayer outro : quem.getServer().getPlayerList().getPlayers()) {
            String nome = Desejos.normalizar(outro.getGameProfile().getName());
            if (!nome.isEmpty() && t.contains(" " + nome + " ")) out.add(outro);
        }
        return out;
    }

    /** Tipo de criatura citado no texto e se veio no plural ("zumbis", "zombies", "golens de ferro"). */
    public record Citado(EntityType<?> tipo, boolean plural) {}

    /**
     * Procura no texto o nome de uma criatura: pelo nome traduzido (no idioma do jogo) ou pelo id em inglês.
     * Só palavras inteiras (singular ou plural), e o nome mais comprido ganha ("aldeão zumbi" > "zumbi").
     */
    public static Citado tipoCitado(String textoNormalizado, Desejos.Idioma id) {
        List<String> texto = Desejos.tokens(textoNormalizado, id);
        if (texto.isEmpty()) return null;
        List<String> plurais = new ArrayList<>();
        for (String w : textoNormalizado.split(" ")) {
            String s = Desejos.singular(w, id);
            if (!s.equals(w)) plurais.add(s);
        }
        EntityType<?> melhor = null;
        int tamanho = 0;
        boolean plural = false;
        for (EntityType<?> tipo : BuiltInRegistries.ENTITY_TYPE) {
            if (tipo == EntityType.PLAYER || tipo == EntityType.GIANT || !DefaultAttributes.hasSupplier(tipo)) continue;
            List<List<String>> nomes = List.of(
                    Desejos.tokens(Desejos.normalizar(tipo.getDescription().getString()), id),
                    Desejos.tokens(BuiltInRegistries.ENTITY_TYPE.getKey(tipo).getPath().replace('_', ' '), Desejos.Idioma.EN));
            for (List<String> nome : nomes) {
                if (nome.isEmpty() || nome.size() <= tamanho) continue;
                int inicio = Collections.indexOfSubList(texto, nome);
                if (inicio < 0) continue;
                melhor = tipo;
                tamanho = nome.size();
                plural = false;
                for (String w : nome) if (plurais.contains(w)) plural = true;
            }
        }
        return melhor == null ? null : new Citado(melhor, plural);
    }

    /**
     * Bloco citado no texto ("esfera de vidro", "torre de pedra", "pirâmide de ouro" = bloco de ouro),
     * pelo nome traduzido ou pelo id em inglês. Prefere blocos inteiros e o nome mais comprido.
     */
    public static Block blocoCitado(String textoNormalizado, Desejos.Idioma id) {
        List<String> texto = Desejos.tokens(textoNormalizado, id);
        if (texto.isEmpty()) return null;
        Block melhor = null;
        int tamanho = 0;
        int qualidade = -1;
        for (Block b : BuiltInRegistries.BLOCK) {
            if (b.defaultBlockState().isAir()) continue;
            ResourceLocation rl = BuiltInRegistries.BLOCK.getKey(b);
            if (rl.getNamespace().equals(Onipotencia.MODID)) continue;
            boolean inteiro;
            try {
                inteiro = b.defaultBlockState().isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            } catch (Throwable t) {
                inteiro = false;
            }
            List<String> traduzido = Desejos.tokens(Desejos.normalizar(b.getName().getString()), id);
            List<String> ingles = Desejos.tokens(rl.getPath().replace('_', ' '), Desejos.Idioma.EN);
            List<List<String>> nomes = List.of(traduzido, ingles, semPalavraBloco(traduzido), semPalavraBloco(ingles));
            for (int k = 0; k < nomes.size(); k++) {
                List<String> nome = nomes.get(k);
                if (nome.isEmpty() || nome.size() < tamanho) continue;
                if (Collections.indexOfSubList(texto, nome) < 0) continue;
                int q = (inteiro ? 2 : 0) + (k < 2 ? 1 : 0);
                if (nome.size() > tamanho || q > qualidade) {
                    melhor = b;
                    tamanho = nome.size();
                    qualidade = q;
                }
            }
        }
        return melhor;
    }

    /** Item citado no texto (pelo nome traduzido ou pelo id em inglês); o nome mais comprido ganha. */
    public static net.minecraft.world.item.Item itemCitado(String textoNormalizado, Desejos.Idioma id) {
        List<String> texto = Desejos.tokens(textoNormalizado, id);
        if (texto.isEmpty()) return null;
        net.minecraft.world.item.Item melhor = null;
        int tamanho = 0;
        for (net.minecraft.world.item.Item it : BuiltInRegistries.ITEM) {
            if (it == net.minecraft.world.item.Items.AIR) continue;
            ResourceLocation rl = BuiltInRegistries.ITEM.getKey(it);
            List<String> traduzido = Desejos.tokens(Desejos.normalizar(it.getDescription().getString()), id);
            List<String> ingles = Desejos.tokens(rl.getPath().replace('_', ' '), Desejos.Idioma.EN);
            for (List<String> nome : List.of(traduzido, ingles)) {
                if (nome.isEmpty() || nome.size() <= tamanho) continue;
                if (Collections.indexOfSubList(texto, nome) < 0) continue;
                melhor = it;
                tamanho = nome.size();
            }
        }
        return melhor;
    }

    private static List<String> semPalavraBloco(List<String> nome) {
        List<String> out = new ArrayList<>();
        for (String w : nome) if (!w.equals("bloco") && !w.equals("block") && !w.equals("bloque")) out.add(w);
        return out.size() == nome.size() ? List.of() : out;
    }

    /** Todas as criaturas de um tipo num raio. */
    public static List<Entity> doTipo(ServerPlayer p, EntityType<?> tipo, double raio) {
        return p.serverLevel().getEntities((Entity) null, p.getBoundingBox().inflate(raio),
                e -> e != p && e.getType() == tipo && e.isAlive());
    }

    /** A criatura desse tipo para onde você está olhando, ou a mais perto. */
    public static Entity umDoTipo(ServerPlayer p, EntityType<?> tipo, double raio) {
        Entity mirado = entidadeNaMira(p, raio);
        if (mirado != null && mirado.getType() == tipo) return mirado;
        Entity melhor = null;
        double dist = Double.MAX_VALUE;
        for (Entity e : doTipo(p, tipo, raio)) {
            double d = e.distanceToSqr(p);
            if (d < dist) {
                dist = d;
                melhor = e;
            }
        }
        return melhor;
    }

    /**
     * Para onde você está olhando, com tolerância: se a mira não pegou ninguém exatamente,
     * escolhe a criatura visível mais perto do centro da tela (até uns 10 graus de diferença).
     */
    public static Entity entidadeNaMira(ServerPlayer p, double alcance) {
        Entity exato = entidadeMirada(p, alcance);
        if (exato != null) return exato;
        Vec3 olho = p.getEyePosition();
        Vec3 dir = p.getViewVector(1.0F);
        Entity melhor = null;
        double melhorCos = 0.985;
        double raio = Math.min(alcance, 96.0);
        for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(raio),
                x -> x != p && x.isAlive() && !x.isSpectator())) {
            Vec3 ate = e.getBoundingBox().getCenter().subtract(olho);
            double dist = ate.length();
            if (dist < 0.01 || dist > raio) continue;
            double cos = ate.dot(dir) / dist;
            if (cos > melhorCos && p.hasLineOfSight(e)) {
                melhorCos = cos;
                melhor = e;
            }
        }
        return melhor;
    }

    public static Entity entidadeMirada(ServerPlayer p, double alcance) {
        Vec3 olho = p.getEyePosition();
        Vec3 dir = p.getViewVector(1.0F);
        HitResult bloco = p.level().clip(new ClipContext(olho, olho.add(dir.scale(alcance)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
        double limite = bloco.getType() == HitResult.Type.MISS ? alcance : bloco.getLocation().distanceTo(olho);
        AABB caixa = p.getBoundingBox().expandTowards(dir.scale(limite)).inflate(1.0);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p, olho, olho.add(dir.scale(limite)), caixa,
                e -> e != p && !e.isSpectator() && e.isPickable(), limite * limite);
        return hit == null ? null : hit.getEntity();
    }

    /**
     * @param textoNormalizado texto do pedido, já normalizado
     * @param permitirProprio  se o poder pode agir em quem pediu (ex: gravidade, resistência)
     */
    public static Resultado escolher(ServerPlayer p, String textoNormalizado, boolean permitirProprio, Desejos.Idioma id) {
        List<Entity> lista = new ArrayList<>();

        List<ServerPlayer> citados = jogadoresCitados(p, textoNormalizado);
        citados.remove(p);
        if (!citados.isEmpty()) {
            lista.addAll(citados);
            Component nomes = citados.size() == 1 ? citados.get(0).getDisplayName() : Component.literal(String.valueOf(citados.size()));
            return new Resultado(lista, nomes, false);
        }

        Citado citado = tipoCitado(textoNormalizado, id);
        if (citado != null) {
            if (citado.plural() || todos(textoNormalizado)) lista.addAll(doTipo(p, citado.tipo(), 64.0));
            else {
                Entity um = umDoTipo(p, citado.tipo(), 64.0);
                if (um != null) lista.add(um);
            }
            Component nome = lista.size() == 1 ? lista.get(0).getDisplayName() : citado.tipo().getDescription();
            return new Resultado(lista, nome, false, true);
        }

        if (mirado(textoNormalizado)) {
            Entity alvo = entidadeNaMira(p, 128.0);
            if (alvo != null) lista.add(alvo);
            return new Resultado(lista, alvo == null ? Component.literal("?") : alvo.getDisplayName(), false);
        }

        boolean monstros = monstros(textoNormalizado);
        if (monstros || todos(textoNormalizado)) {
            List<LivingEntity> perto = p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(64.0),
                    e -> e != p && e.isAlive() && (!monstros || e instanceof Enemy)
                            && !(e instanceof Player outro && ModAttachments.get(outro).onipotente()));
            lista.addAll(perto);
            return new Resultado(lista, Component.literal(String.valueOf(perto.size())), false);
        }

        if (permitirProprio) {
            lista.add(p);
            return new Resultado(lista, p.getDisplayName(), true);
        }
        Entity alvo = entidadeNaMira(p, 128.0);
        if (alvo != null) lista.add(alvo);
        return new Resultado(lista, alvo == null ? Component.literal("?") : alvo.getDisplayName(), false);
    }
}
