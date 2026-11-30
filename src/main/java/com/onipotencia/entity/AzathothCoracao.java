package com.onipotencia.entity;

import com.onipotencia.Azathoth;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;

/**
 * O coração de Azathoth: uma entidade de verdade, com uma caixa de colisão pequena, no centro da massa.
 *
 * Ela segue o centro dele a cada tique (quem decide onde ele está é a presença, em Azathoth). Nada a fere, /kill não
 * a tira, e ela não é salva com o chunk: se sumir (o chunk descarregou, ou algum poder a apagou), Azathoth faz outra.
 * É nela que o Onipotente fica quando vira Azathoth. O desenho dele inteiro é feito pelo cliente (AzathothCliente).
 */
public class AzathothCoracao extends Entity {
    public static final float TAMANHO = 4.0F;

    public AzathothCoracao(EntityType<? extends AzathothCoracao> tipo, Level nivel) {
        super(tipo, nivel);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.setInvulnerable(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder construtor) {
    }

    @Override
    public void tick() {
        super.tick();
        this.noPhysics = true;
        this.setDeltaMovement(0, 0, 0);
        if (!(this.level() instanceof ServerLevel nivel)) return;
        Azathoth.Ser s = Azathoth.unico(nivel);
        if (s == null || (s.coracaoId() != null && !s.coracaoId().equals(this.getUUID()))) {
            this.discard(); // ele foi embora (ou já tem outro coração)
            return;
        }
        this.setPos(s.x, s.y - TAMANHO / 2.0, s.z);
    }

    @Override
    public boolean hurt(DamageSource fonte, float dano) {
        return false;
    }

    @Override
    public void kill() {
        // nada: o coração de Azathoth não morre por comando
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public PushReaction getPistonPushReaction() {
        return PushReaction.IGNORE;
    }

    @Override
    public boolean displayFireAnimation() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distancia2) {
        return distancia2 < 1024.0 * 1024.0;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
