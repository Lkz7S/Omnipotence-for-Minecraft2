package com.onipotencia;

import com.onipotencia.entity.HerobrineCosmico;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** "invocar o herobrine cósmico" (ou "2 herobrines cósmicos"), "matar o herobrine cósmico". */
public final class HerobrineCosmicoComando {
    private HerobrineCosmicoComando() {}

    static void comando(ServerPlayer p, Desejos.Pedido d) {
        ServerLevel nivel = p.serverLevel();
        if (!d.ligar() || d.tem(" mat", " kill", " apag", " dispens", " remov", " banir", " bana ", " destru", " elimin", " sumir",
                " some ", " suma ", " mande ", " embora", " dismiss", " banish", " despawn", " desterr", " despid", " desped", " borra")) {
            List<HerobrineCosmico> l = nivel.getEntitiesOfClass(HerobrineCosmico.class, p.getBoundingBox().inflate(4096.0, 2048.0, 4096.0));
            for (HerobrineCosmico c : l) {
                nivel.sendParticles(ParticleTypes.REVERSE_PORTAL, c.getX(), c.getY() + 2, c.getZ(), 200, 1, 2, 1, 0.2);
                nivel.sendParticles(ParticleTypes.END_ROD, c.getX(), c.getY() + 2, c.getZ(), 80, 0.5, 1, 0.5, 0.3);
                c.discard();
            }
            if (l.isEmpty()) Desejos.erro(p, "herobrine_nenhum");
            else Desejos.ok(p, "herobrine_sumiu", l.size());
            return;
        }
        int quantos = 1;
        List<Double> v = d.valores();
        if (!v.isEmpty() && v.get(0) >= 1 && v.get(0) <= 5) quantos = (int) Math.floor(v.get(0));
        Vec3 olhar = p.getViewVector(1.0F);
        Vec3 dir = new Vec3(olhar.x, 0, olhar.z);
        dir = dir.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : dir.normalize();
        Vec3 lado = new Vec3(-dir.z, 0, dir.x);
        int feitos = 0;
        for (int i = 0; i < quantos; i++) {
            Vec3 onde = p.position().add(dir.scale(16)).add(lado.scale((i - (quantos - 1) / 2.0) * 8.0)).add(0, 5, 0);
            HerobrineCosmico c = ModEntities.HEROBRINE.get().create(nivel);
            if (c == null) continue;
            float yaw = (float) (Mth.atan2(-dir.x, dir.z) * Mth.RAD_TO_DEG) + 180.0F;
            c.moveTo(onde.x, onde.y, onde.z, yaw, 0.0F);
            c.setYHeadRot(yaw);
            c.yBodyRot = yaw;
            nivel.addFreshEntity(c);
            nivel.sendParticles(ParticleTypes.PORTAL, onde.x, onde.y + 2, onde.z, 300, 1.5, 2.5, 1.5, 1.0);
            nivel.sendParticles(ParticleTypes.END_ROD, onde.x, onde.y + 2, onde.z, 120, 0.3, 0.3, 0.3, 0.5);
            nivel.sendParticles(ParticleTypes.FLASH, onde.x, onde.y + 2, onde.z, 2, 0.5, 0.5, 0.5, 0);
            feitos++;
        }
        if (feitos == 0) return;
        nivel.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.END_PORTAL_SPAWN, SoundSource.HOSTILE, 3.0F, 0.6F);
        nivel.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 3.0F, 0.5F);
        for (Player q : nivel.getEntitiesOfClass(Player.class, new AABB(p.blockPosition()).inflate(64.0))) {
            q.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0));
        }
        Desejos.ok(p, "herobrine_invocado", feitos);
    }
}
