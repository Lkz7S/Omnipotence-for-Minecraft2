package com.onipotencia;

import com.onipotencia.entity.FilhoAzathoth;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** "invocar o filho de Azathoth" (ou "2 filhos de Azathoth"), "matar os filhos de Azathoth". */
public final class FilhoDeAzathoth {
    private FilhoDeAzathoth() {}

    static void comando(ServerPlayer p, Desejos.Pedido d) {
        ServerLevel nivel = p.serverLevel();
        if (!d.ligar() || d.tem(" mat", " kill", " apag", " dispens", " remov", " banir", " bana ", " destru", " elimin", " sumir",
                " some ", " suma ", " mande ", " embora", " dismiss", " banish", " despawn", " desterr", " despid", " desped", " borra")) {
            List<FilhoAzathoth> l = nivel.getEntitiesOfClass(FilhoAzathoth.class, p.getBoundingBox().inflate(4096.0, 2048.0, 4096.0));
            for (FilhoAzathoth f : l) {
                nivel.sendParticles(ParticleTypes.SQUID_INK, f.getX(), f.getY() + 6, f.getZ(), 120, 3, 5, 3, 0.1);
                f.discard();
            }
            if (l.isEmpty()) Desejos.erro(p, "filho_nenhum");
            else Desejos.ok(p, "filho_sumiu", l.size());
            return;
        }
        int quantos = 1;
        List<Double> v = d.valores();
        if (!v.isEmpty() && v.get(0) >= 1 && v.get(0) <= 10) quantos = (int) Math.floor(v.get(0));
        Vec3 olhar = p.getViewVector(1.0F);
        Vec3 dir = new Vec3(olhar.x, 0, olhar.z);
        dir = dir.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : dir.normalize();
        Vec3 lado = new Vec3(-dir.z, 0, dir.x);
        int feitos = 0;
        for (int i = 0; i < quantos; i++) {
            double desvio = (i - (quantos - 1) / 2.0) * 12.0;
            Vec3 onde = p.position().add(dir.scale(20)).add(lado.scale(desvio));
            BlockPos chao = nivel.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(onde));
            FilhoAzathoth f = ModEntities.FILHO.get().create(nivel);
            if (f == null) continue;
            // nasce de frente para quem o chamou
            float yaw = (float) (Mth.atan2(-dir.x, dir.z) * Mth.RAD_TO_DEG) + 180.0F;
            f.moveTo(onde.x, chao.getY(), onde.z, yaw, 0.0F);
            f.setYHeadRot(yaw);
            f.yBodyRot = yaw;
            nivel.addFreshEntity(f);
            nivel.sendParticles(ParticleTypes.SQUID_INK, onde.x, chao.getY() + 1, onde.z, 200, 3, 1, 3, 0.15);
            nivel.sendParticles(ParticleTypes.LAVA, onde.x, chao.getY() + 1, onde.z, 60, 3, 0.5, 3, 0.0);
            nivel.sendParticles(ParticleTypes.EXPLOSION_EMITTER, onde.x, chao.getY() + 2, onde.z, 1, 0, 0, 0, 0);
            feitos++;
        }
        if (feitos == 0) return;
        nivel.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 3.0F, 0.4F);
        nivel.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_EMERGE, SoundSource.HOSTILE, 3.0F, 0.5F);
        for (Player q : nivel.getEntitiesOfClass(Player.class, new AABB(p.blockPosition()).inflate(64.0))) {
            if (!Hiperespaco.onipotente(q)) q.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0));
        }
        Desejos.ok(p, "filho_invocado", feitos);
    }
}
