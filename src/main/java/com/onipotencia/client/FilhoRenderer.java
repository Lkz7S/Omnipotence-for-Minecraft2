package com.onipotencia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.onipotencia.entity.FilhoAzathoth;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Desenha o Filho de Azathoth (a geometria é client/DesenhoFilho): o corpo, os poderes, o andar, o dano e a morte. */
public class FilhoRenderer extends EntityRenderer<FilhoAzathoth> {
    public FilhoRenderer(EntityRendererProvider.Context contexto) {
        super(contexto);
        this.shadowRadius = 3.5F;
    }

    @Override
    public ResourceLocation getTextureLocation(FilhoAzathoth entidade) {
        return TextureAtlas.LOCATION_BLOCKS;
    }

    @Override
    public void render(FilhoAzathoth e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int luz) {
        float corpo = Mth.rotLerp(pt, e.yBodyRotO, e.yBodyRot);
        double rad = corpo * Mth.DEG_TO_RAD, cos = Math.cos(rad), sen = Math.sin(rad);
        double ex = Mth.lerp(pt, e.xo, e.getX()), ey = Mth.lerp(pt, e.yo, e.getY()), ez = Mth.lerp(pt, e.zo, e.getZ());
        Vec3 camMundo = this.entityRenderDispatcher.camera.getPosition();
        Vec3 cam = local(camMundo.x - ex, camMundo.y - ey, camMundo.z - ez, cos, sen);
        Entity alvo = e.alvoVisto();
        Vec3 alvoLocal = null;
        if (alvo != null) {
            Vec3 a = alvo.getPosition(pt);
            alvoLocal = local(a.x - ex, a.y + alvo.getBbHeight() * 0.4 - ey, a.z - ez, cos, sen);
        }
        Vector3f esqM = this.entityRenderDispatcher.camera.getLeftVector(), cimaM = this.entityRenderDispatcher.camera.getUpVector();
        Vec3 esq = local(esqM.x(), esqM.y(), esqM.z(), cos, sen), cima = local(cimaM.x(), cimaM.y(), cimaM.z(), cos, sen);
        // a luz do lugar (o dia escurecendo também)
        double ceu = LightTexture.sky(luz) / 15.0 * (1.0 - e.level().getSkyDarken() / 15.0);
        double claro = Math.max(LightTexture.block(luz) / 15.0, ceu);
        double dano = e.hurtTime > 0 ? Mth.clamp((e.hurtTime - pt) / 10.0, 0.0, 1.0) : 0.0;
        double morte = e.deathTime > 0 ? Mth.clamp((e.deathTime + pt) / 20.0, 0.0, 1.0) : 0.0;
        boolean perto = cam.lengthSqr() < 72.0 * 72.0;
        DesenhoFilho.Estado est = new DesenhoFilho.Estado((e.tickCount + pt) / 20.0, e.walkAnimation.position(pt),
                Math.min(1.0F, e.walkAnimation.speed(pt)), e.acao(), e.faseDaAcao(pt), alvoLocal, cam, claro, dano, morte, perto);

        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(-corpo));
        Matrix4f m = ps.last().pose();
        DesenhoFilho.solido(m, buf.getBuffer(TiposDesenho.SOLIDO), est);
        DesenhoFilho.brilho(m, buf.getBuffer(TiposDesenho.BRILHO), est, esq, cima);
        ps.popPose();
        super.render(e, yaw, pt, ps, buf, luz);
    }

    /** Do mundo para o jeito dele (virado para +z). */
    private static Vec3 local(double x, double y, double z, double cos, double sen) {
        return new Vec3(x * cos + z * sen, y, -x * sen + z * cos);
    }
}
