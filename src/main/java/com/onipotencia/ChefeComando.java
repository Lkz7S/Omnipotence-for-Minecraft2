package com.onipotencia;

import com.onipotencia.entity.ChefeCosmico;
import com.onipotencia.entity.SteveCosmico;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** "invocar o steve cósmico", "invocar o notch cósmico", "invocar a galinha cósmica" (e "matar ..." para mandar embora). */
public final class ChefeComando {
    private ChefeComando() {}

    static void steve(ServerPlayer p, Desejos.Pedido d) {
        invocar(p, d, ModEntities.STEVE_COSMICO.get(), SteveCosmico.class, 60.0, 2, "steve");
    }

    static void notch(ServerPlayer p, Desejos.Pedido d) {
        invocar(p, d, ModEntities.NOTCH_COSMICO.get(), com.onipotencia.entity.NotchCosmico.class, 10.0, 2, "notch");
    }

    static void galinha(ServerPlayer p, Desejos.Pedido d) {
        invocar(p, d, ModEntities.GALINHA_COSMICA.get(), com.onipotencia.entity.GalinhaCosmica.class, 14.0, 3, "galinha");
    }

    private static <T extends ChefeCosmico> void invocar(ServerPlayer p, Desejos.Pedido d, EntityType<T> tipo, Class<T> classe, double dist,
                                                         int max, String chave) {
        ServerLevel nivel = p.serverLevel();
        if (!d.ligar() || d.tem(" mat", " kill", " apag", " dispens", " remov", " banir", " bana ", " destru", " elimin", " sumir",
                " some ", " suma ", " mande ", " embora", " dismiss", " banish", " despawn", " desterr", " despid", " desped", " borra")) {
            List<T> l = nivel.getEntitiesOfClass(classe, p.getBoundingBox().inflate(4096.0, 2048.0, 4096.0));
            for (T c : l) {
                nivel.sendParticles(ParticleTypes.REVERSE_PORTAL, c.getX(), c.getY() + c.getBbHeight() / 2, c.getZ(), 300, c.getBbWidth() / 2,
                        c.getBbHeight() / 2, c.getBbWidth() / 2, 0.2);
                c.discard();
            }
            if (l.isEmpty()) Desejos.erro(p, chave + "_nenhum");
            else Desejos.ok(p, chave + "_sumiu", l.size());
            return;
        }
        int quantos = 1;
        List<Double> v = d.valores();
        if (!v.isEmpty() && v.get(0) >= 1 && v.get(0) <= max) quantos = (int) Math.floor(v.get(0));
        Vec3 olhar = p.getViewVector(1.0F);
        Vec3 dir = new Vec3(olhar.x, 0, olhar.z);
        dir = dir.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : dir.normalize();
        Vec3 lado = new Vec3(-dir.z, 0, dir.x);
        int feitos = 0;
        for (int i = 0; i < quantos; i++) {
            Vec3 onde = p.position().add(dir.scale(dist)).add(lado.scale((i - (quantos - 1) / 2.0) * dist * 0.6));
            int y = nivel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(onde.x), Mth.floor(onde.z));
            T c = tipo.create(nivel);
            if (c == null) continue;
            float yaw = (float) (Mth.atan2(-dir.x, dir.z) * Mth.RAD_TO_DEG) + 180.0F;
            c.moveTo(onde.x, y, onde.z, yaw, 0.0F);
            c.setYHeadRot(yaw);
            c.yBodyRot = yaw;
            c.finalizeSpawn(nivel, nivel.getCurrentDifficultyAt(c.blockPosition()), MobSpawnType.COMMAND, null);
            nivel.addFreshEntity(c);
            LightningBolt r = EntityType.LIGHTNING_BOLT.create(nivel);
            if (r != null) {
                r.moveTo(onde.x, y, onde.z);
                r.setVisualOnly(true);
                nivel.addFreshEntity(r);
            }
            nivel.sendParticles(ParticleTypes.END_ROD, onde.x, y + c.getBbHeight() / 2, onde.z, 200, c.getBbWidth() / 2, c.getBbHeight() / 2,
                    c.getBbWidth() / 2, 0.3);
            feitos++;
        }
        if (feitos == 0) return;
        nivel.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.END_PORTAL_SPAWN, SoundSource.HOSTILE, 3.0F, 0.6F);
        Desejos.ok(p, chave + "_invocado", feitos);
    }
}
