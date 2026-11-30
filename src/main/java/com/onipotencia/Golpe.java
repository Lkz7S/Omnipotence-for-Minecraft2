package com.onipotencia;

import com.onipotencia.entity.Corpo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A força do próprio golpe (dano e empurrão da mão) e a destruição que cada clique causa.
 */
public final class Golpe {
    /** Maior raio de cratera por clique (para o jogo não travar). */
    public static final double RAIO_MAXIMO = 32.0;

    private static final Map<UUID, Long> ESPERA = new HashMap<>();

    private Golpe() {}

    public static double forca(Player p) {
        return p.getData(ModAttachments.FORCA);
    }

    public static double destruicao(Player p) {
        return p.getData(ModAttachments.DESTRUICAO);
    }

    /** Dano que vale para o golpe: o do item (se foi mudado) ou a força da mão. -1 = o normal do jogo. */
    public static double danoTotal(Player p) {
        double item = Poderes.lerDano(p.getMainHandItem());
        if (item >= 0) return item;
        double f = forca(p);
        return f > 0 ? f : -1;
    }

    /** Nível do golpe: o do item (se o dano dele foi mudado) ou o da força da mão. */
    public static int nivel(Player p) {
        if (Transcendencia.tem(p, Transcendencia.ANIQUILADOR)) return Numeros.ABSOLUTO; // estado ANIQUILADOR
        int item = Poderes.nivelDano(p.getMainHandItem());
        if (item >= 0) return item;
        return forca(p) > 0 ? p.getData(ModAttachments.FORCA_NIVEL) : Numeros.FINITO;
    }

    public static net.minecraft.network.chat.MutableComponent mostrarForca(Player p) {
        String t = p.getData(ModAttachments.FORCA_TEXTO);
        return Numeros.mostrar(forca(p), p.getData(ModAttachments.FORCA_NIVEL), t.isEmpty() ? null : t);
    }

    public static void definirForca(ServerPlayer p, double valor, boolean ajustarEmpurrao, int nivel, String literal) {
        double v = nivel >= Numeros.INFINITO ? Double.POSITIVE_INFINITY : valor;
        int n = v <= 0 ? Numeros.FINITO : (nivel >= Numeros.INFINITO ? nivel : (Double.isInfinite(v) ? Numeros.INFINITO : Numeros.FINITO));
        gravarForca(p, v, ajustarEmpurrao);
        p.setData(ModAttachments.FORCA_NIVEL, n);
        p.setData(ModAttachments.FORCA_TEXTO, v > 0 && n == Numeros.FINITO && literal != null ? literal : "");
    }

    public static void definirForca(ServerPlayer p, double valor, boolean ajustarEmpurrao) {
        definirForca(p, valor, ajustarEmpurrao, Double.isInfinite(valor) ? Numeros.INFINITO : Numeros.FINITO, null);
    }

    private static void gravarForca(ServerPlayer p, double valor, boolean ajustarEmpurrao) {
        p.setData(ModAttachments.FORCA, Math.max(0.0, valor));
        if (ajustarEmpurrao) {
            double emp = valor <= 0 ? 0.0 : Math.min(10.0, Math.log10(valor + 1.0) * 1.5);
            p.setData(ModAttachments.EMPURRAO, emp);
        }
        aplicar(p);
    }

    public static void definirEmpurrao(ServerPlayer p, double valor) {
        p.setData(ModAttachments.EMPURRAO, Math.max(0.0, Math.min(valor, 100.0)));
        aplicar(p);
    }

    public static void definirDestruicao(ServerPlayer p, double raio) {
        p.setData(ModAttachments.DESTRUICAO, Math.max(0.0, Math.min(raio, RAIO_MAXIMO)));
        Poderes.sincronizarCliente(p);
    }

    /** Coloca a força e o empurrão nos atributos (ao mudar, ao entrar e ao renascer). */
    public static void aplicar(ServerPlayer p) {
        double f = forca(p);
        AttributeInstance dano = p.getAttribute(Attributes.ATTACK_DAMAGE);
        if (dano != null) dano.setBaseValue(f > 0 ? f : 1.0);
        double emp = p.getData(ModAttachments.EMPURRAO);
        AttributeInstance kb = p.getAttribute(Attributes.ATTACK_KNOCKBACK);
        if (kb != null) kb.setBaseValue(emp > 0 ? emp : 0.0);
        Poderes.sincronizarCliente(p);
    }

    // =====================================================================
    // Destruição ao clicar
    // =====================================================================

    /** O cliente avisou que você clicou: abre uma cratera onde você está mirando. */
    public static void golpear(ServerPlayer p) {
        double raio = destruicao(p);
        if (raio <= 0 || !ModAttachments.get(p).onipotente()) return;
        ServerLevel nivel = p.serverLevel();
        long agora = nivel.getGameTime();
        Long ate = ESPERA.get(p.getUUID());
        if (ate != null && agora < ate) return;
        ESPERA.put(p.getUUID(), agora + 5);

        Vec3 olho = p.getEyePosition();
        HitResult bloco = p.pick(160.0, 0.0F, false);
        Entity mirado = Alvos.entidadeMirada(p, 160.0);
        Vec3 centro = null;
        if (mirado != null && (bloco.getType() == HitResult.Type.MISS
                || mirado.position().distanceToSqr(olho) < bloco.getLocation().distanceToSqr(olho))) {
            centro = mirado.position().add(0, mirado.getBbHeight() / 2.0, 0);
        } else if (bloco.getType() != HitResult.Type.MISS) {
            centro = bloco.getLocation();
        }
        if (centro == null) return;
        destruir(p, nivel, centro, raio);
    }

    public static void destruir(ServerPlayer p, ServerLevel nivel, Vec3 centro, double raio) {
        raio = Math.max(0.5, Math.min(raio, RAIO_MAXIMO));
        int r = (int) Math.ceil(raio + 1);
        BlockPos c = BlockPos.containing(centro);
        RandomSource sorte = nivel.getRandom();
        int minY = nivel.getMinBuildHeight();
        int maxY = nivel.getMaxBuildHeight();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                int y = c.getY() + dy;
                if (y < minY || y >= maxY) continue;
                for (int dz = -r; dz <= r; dz++) {
                    double d2 = dx * dx + dy * dy + dz * dz;
                    // borda irregular, como uma cratera de verdade
                    double limite = raio + (sorte.nextDouble() - 0.5) * Math.min(2.0, raio * 0.3);
                    if (d2 > limite * limite) continue;
                    m.set(c.getX() + dx, y, c.getZ() + dz);
                    BlockState s = nivel.getBlockState(m);
                    if (s.isAir() || s.getDestroySpeed(nivel, m) < 0) continue;
                    boolean borda = d2 > (raio - 1.5) * (raio - 1.5);
                    nivel.setBlock(m, Blocks.AIR.defaultBlockState(), borda ? Block.UPDATE_ALL : Block.UPDATE_CLIENTS);
                }
            }
        }

        double forca = forca(p);
        float dano = (float) Math.min(forca > 0 ? forca : 6.0 * raio, Float.MAX_VALUE);
        AABB caixa = new AABB(centro, centro).inflate(raio + 2.0);
        for (Entity e : nivel.getEntities(p, caixa)) {
            if (e instanceof ItemEntity) continue;
            if (e instanceof Corpo corpo && p.getUUID().equals(corpo.getDono())) continue;
            double dist = e.position().distanceTo(centro);
            if (dist > raio + 2.0) continue;
            if (e instanceof LivingEntity vivo) vivo.hurt(p.damageSources().playerAttack(p), dano);
            Vec3 dir = e.position().subtract(centro);
            if (dir.lengthSqr() < 1.0E-4) dir = new Vec3(0, 1, 0);
            dir = dir.normalize();
            double empurrao = Math.min(4.0, 0.6 + raio * 0.15);
            e.push(dir.x * empurrao, 0.4 + empurrao * 0.3, dir.z * empurrao);
            e.hurtMarked = true;
        }

        nivel.sendParticles(ParticleTypes.EXPLOSION_EMITTER, centro.x, centro.y, centro.z, 1, 0, 0, 0, 0);
        nivel.sendParticles(ParticleTypes.EXPLOSION, centro.x, centro.y, centro.z, (int) Math.min(80, 6 + raio * 4),
                raio * 0.5, raio * 0.5, raio * 0.5, 0.1);
        nivel.sendParticles(ParticleTypes.LARGE_SMOKE, centro.x, centro.y, centro.z, (int) Math.min(120, 10 + raio * 6),
                raio * 0.6, raio * 0.4, raio * 0.6, 0.05);
        nivel.playSound(null, centro.x, centro.y, centro.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS,
                (float) Math.min(8.0, 2.0 + raio * 0.3), 0.6F + sorte.nextFloat() * 0.2F);
    }
}
