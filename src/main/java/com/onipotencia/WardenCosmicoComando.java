package com.onipotencia;

import com.onipotencia.entity.WardenCosmico;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** "invocar o warden cósmico" (ele sai do chão uns 90 blocos à sua frente), "matar o warden cósmico". */
public final class WardenCosmicoComando {
    private WardenCosmicoComando() {}

    static void comando(ServerPlayer p, Desejos.Pedido d) {
        ServerLevel nivel = p.serverLevel();
        if (!d.ligar() || d.tem(" mat", " kill", " apag", " dispens", " remov", " banir", " bana ", " destru", " elimin", " sumir",
                " some ", " suma ", " mande ", " embora", " dismiss", " banish", " despawn", " desterr", " despid", " desped", " borra")) {
            List<WardenCosmico> l = nivel.getEntitiesOfClass(WardenCosmico.class, p.getBoundingBox().inflate(4096.0, 2048.0, 4096.0));
            for (WardenCosmico w : l) {
                nivel.sendParticles(ParticleTypes.SCULK_SOUL, w.getX(), w.getY() + 60, w.getZ(), 400, 15, 50, 15, 0.1);
                w.discard();
            }
            if (l.isEmpty()) Desejos.erro(p, "warden_nenhum");
            else Desejos.ok(p, "warden_sumiu", l.size());
            return;
        }
        int quantos = 1;
        List<Double> v = d.valores();
        if (!v.isEmpty() && v.get(0) >= 1 && v.get(0) <= 3) quantos = (int) Math.floor(v.get(0));
        Vec3 olhar = p.getViewVector(1.0F);
        Vec3 dir = new Vec3(olhar.x, 0, olhar.z);
        dir = dir.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : dir.normalize();
        Vec3 lado = new Vec3(-dir.z, 0, dir.x);
        int feitos = 0;
        for (int i = 0; i < quantos; i++) {
            Vec3 onde = p.position().add(dir.scale(90)).add(lado.scale((i - (quantos - 1) / 2.0) * 70.0));
            int y = nivel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(onde.x), Mth.floor(onde.z));
            WardenCosmico w = ModEntities.WARDEN.get().create(nivel);
            if (w == null) continue;
            float yaw = (float) (Mth.atan2(-dir.x, dir.z) * Mth.RAD_TO_DEG) + 180.0F;
            w.moveTo(onde.x, y, onde.z, yaw, 0.0F);
            w.setYHeadRot(yaw);
            w.yBodyRot = yaw;
            w.finalizeSpawn(nivel, nivel.getCurrentDifficultyAt(w.blockPosition()), MobSpawnType.COMMAND, null);
            nivel.addFreshEntity(w);
            feitos++;
        }
        if (feitos > 0) Desejos.ok(p, "warden_invocado", feitos);
    }
}
