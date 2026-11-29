package com.onipotencia;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Descobre em quem o poder deve agir, pelo texto:
 * - "desse mob", "this", "ese"            -> a criatura para onde você está olhando
 * - "Steve" (nome de um jogador online)   -> esse jogador
 * - "dos monstros", "monsters", "monstruos" -> todos os hostis num raio de 64 blocos
 * - "de todos", "everyone", "todos"       -> todas as criaturas num raio de 64 blocos (menos você)
 * - nada disso                            -> você mesmo (ou, se o poder não serve em você, quem você olha)
 */
public final class Alvos {
    private Alvos() {}

    public record Resultado(List<Entity> alvos, Component descricao, boolean proprio) {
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
    public static Resultado escolher(ServerPlayer p, String textoNormalizado, boolean permitirProprio) {
        List<Entity> lista = new ArrayList<>();

        List<ServerPlayer> citados = jogadoresCitados(p, textoNormalizado);
        citados.remove(p);
        if (!citados.isEmpty()) {
            lista.addAll(citados);
            Component nomes = citados.size() == 1 ? citados.get(0).getDisplayName() : Component.literal(String.valueOf(citados.size()));
            return new Resultado(lista, nomes, false);
        }

        if (mirado(textoNormalizado)) {
            Entity alvo = entidadeMirada(p, 128.0);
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
        Entity alvo = entidadeMirada(p, 128.0);
        if (alvo != null) lista.add(alvo);
        return new Resultado(lista, alvo == null ? Component.literal("?") : alvo.getDisplayName(), false);
    }
}
