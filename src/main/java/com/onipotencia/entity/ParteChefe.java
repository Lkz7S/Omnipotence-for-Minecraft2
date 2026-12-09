package com.onipotencia.entity;

import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.entity.PartEntity;

/**
 * Uma parte de um chefe gigante (pernas, corpo, cabeça, braços). O jogo só procura entidades perto do centro delas; num
 * gigante de 35 blocos de largura, um golpe na perna podia não "achar" o Warden. As partes são sempre conferidas (como as
 * do Ender Dragon), e todo dano nelas vai para o chefe.
 */
public class ParteChefe extends PartEntity<ChefeCosmico> {
    private final EntityDimensions tamanho;

    public ParteChefe(ChefeCosmico pai, float largura, float altura) {
        super(pai);
        this.tamanho = EntityDimensions.scalable(largura, altura);
        this.refreshDimensions();
        this.noPhysics = true;
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return tamanho != null ? tamanho : super.getDimensions(pose);
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean hurt(DamageSource fonte, float dano) {
        return !this.isInvulnerableTo(fonte) && this.getParent().hurt(fonte, dano);
    }

    @Override
    public boolean is(Entity e) {
        return this == e || this.getParent() == e;
    }

    @Override
    public ItemStack getPickResult() {
        return this.getParent().getPickResult();
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder construtor) {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
