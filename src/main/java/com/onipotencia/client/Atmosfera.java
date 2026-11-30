package com.onipotencia.client;

import com.onipotencia.Axiomas;
import com.onipotencia.Coordenadas;
import com.onipotencia.Hiperespaco;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Vector3f;

/**
 * O "clima" de cada dimensão de cima, para elas parecerem lugares de verdade, como o Nether e o End:
 * cor da névoa e do céu, distância da névoa, partículas no ar, sons de fundo, o título ao chegar e a câmera
 * inclinando para onde a gravidade puxa (10ª dimensão).
 *
 *  4ª  turquesa, poeira de luz (END_ROD), um zumbido de farol
 *  5ª  violeta, partículas de portal, o som do portal
 *  6ª  âmbar/sépia (o passado), cinzas, sinos distantes
 *  7ª  azul profundo e névoa perto (você está DENTRO de uma esfera), bolhas, o conduíte
 *  8ª  rosa claro, letras de encantamento (representações), ametista
 *  9ª  arco-íris mudando, poeira de todas as cores, ecos
 * 10ª  carmesim (as leis), esporos que "caem" para onde a gravidade manda; sem luz: escuridão
 * 11ª  branco: o vazio de fora do mundo
 */
public final class Atmosfera {
    private Atmosfera() {}

    private static int dim = 3;
    private static int anterior = 3;
    /** 0 = mundo normal, 1 = clima da dimensão inteiro. */
    private static float mistura = 0;
    private static float r = 1, g = 1, b = 1;
    private static float longe = 1;
    private static float giroCamera = 0;
    private static int proximoSom = 100;

    /** Qual dimensão o clima mostra agora. */
    public static int dimensao() {
        return dim;
    }

    private static float[] cor(int d, float tempo) {
        return switch (d) {
            case 4 -> new float[]{0.22F, 0.78F, 0.82F};
            case 5 -> new float[]{0.55F, 0.28F, 0.88F};
            case 6 -> new float[]{0.86F, 0.62F, 0.30F};
            case 7 -> new float[]{0.04F, 0.14F, 0.42F};
            case 8 -> new float[]{0.97F, 0.72F, 0.88F};
            case 9 -> {
                float h = (tempo * 0.004F) % 1.0F;
                int rgb = Mth.hsvToRgb(h, 0.45F, 0.95F);
                yield new float[]{((rgb >> 16) & 255) / 255F, ((rgb >> 8) & 255) / 255F, (rgb & 255) / 255F};
            }
            case 10 -> Axiomas.tem(Axiomas.LUZ_NAO_EXISTE) ? new float[]{0.0F, 0.0F, 0.0F} : new float[]{0.58F, 0.05F, 0.09F};
            case 11 -> new float[]{0.96F, 0.96F, 1.0F};
            default -> new float[]{1, 1, 1};
        };
    }

    private static float distancia(int d) {
        return switch (d) {
            case 4 -> 0.75F;
            case 5 -> 0.65F;
            case 6 -> 0.6F;
            case 7 -> 0.28F;
            case 8 -> 0.85F;
            case 9 -> 0.7F;
            case 10 -> Axiomas.tem(Axiomas.LUZ_NAO_EXISTE) ? 0.08F : 0.5F;
            case 11 -> 1.6F;
            default -> 1.0F;
        };
    }

    /** A cada tick do cliente. */
    public static void aoTick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            dim = 3;
            mistura = 0;
            return;
        }
        Coordenadas c = Hiperespaco.de(mc.player);
        int agora = c == null ? 3 : c.dimensaoOcupada();
        if (agora != dim) {
            anterior = dim;
            dim = agora;
            if (agora > 3) chegou(mc, agora);
        }
        float alvo = dim > 3 ? 1 : 0;
        mistura += (alvo - mistura) * 0.06F;
        if (Math.abs(alvo - mistura) < 0.002F) mistura = alvo;
        float[] k = cor(dim > 3 ? dim : anterior, mc.level.getGameTime());
        r += (k[0] - r) * 0.08F;
        g += (k[1] - g) * 0.08F;
        b += (k[2] - b) * 0.08F;
        longe += (distancia(dim > 3 ? dim : anterior) - longe) * 0.06F;
        if (dim > 3 && !mc.isPaused()) {
            particulas(mc, dim);
            if (--proximoSom <= 0) {
                som(mc, dim);
                proximoSom = 120 + mc.level.random.nextInt(200);
            }
        }
    }

    private static void chegou(Minecraft mc, int d) {
        mc.gui.setTimes(10, 50, 20);
        mc.gui.setTitle(Component.translatable("onipotencia.dim.titulo." + d));
        mc.gui.setSubtitle(Component.translatable("onipotencia.dim.sub." + d));
        proximoSom = 5;
    }

    private static void particulas(Minecraft mc, int d) {
        RandomSource rnd = mc.level.random;
        Vec3 o = mc.player.position();
        int quantas = d == 7 ? 6 : (d == 11 ? 2 : 3);
        for (int i = 0; i < quantas; i++) {
            double x = o.x + (rnd.nextDouble() - 0.5) * 24, y = o.y + (rnd.nextDouble() - 0.3) * 12, z = o.z + (rnd.nextDouble() - 0.5) * 24;
            ParticleOptions p;
            double vx = 0, vy = 0, vz = 0;
            switch (d) {
                case 4 -> p = ParticleTypes.END_ROD;
                case 5 -> {
                    p = rnd.nextBoolean() ? ParticleTypes.PORTAL : ParticleTypes.REVERSE_PORTAL;
                    vx = (rnd.nextDouble() - 0.5) * 0.4;
                    vy = (rnd.nextDouble() - 0.5) * 0.4;
                    vz = (rnd.nextDouble() - 0.5) * 0.4;
                }
                case 6 -> p = rnd.nextInt(3) == 0 ? ParticleTypes.WHITE_ASH : ParticleTypes.ASH;
                case 7 -> p = rnd.nextInt(4) == 0 ? ParticleTypes.NAUTILUS : ParticleTypes.UNDERWATER;
                case 8 -> {
                    p = rnd.nextInt(3) == 0 ? ParticleTypes.GLOW : ParticleTypes.ENCHANT;
                    vy = 0.3;
                }
                case 9 -> {
                    int rgb = Mth.hsvToRgb(rnd.nextFloat(), 0.8F, 1.0F);
                    p = rnd.nextInt(4) == 0 ? ParticleTypes.WITCH
                            : new DustParticleOptions(new Vector3f(((rgb >> 16) & 255) / 255F, ((rgb >> 8) & 255) / 255F, (rgb & 255) / 255F), 1.2F);
                }
                case 10 -> {
                    p = ParticleTypes.CRIMSON_SPORE;
                    Vec3 v = Axiomas.vetorAtual().scale(0.15);
                    vx = v.x;
                    vy = v.y;
                    vz = v.z;
                }
                case 11 -> p = ParticleTypes.WHITE_ASH;
                default -> {
                    return;
                }
            }
            mc.level.addParticle(p, x, y, z, vx, vy, vz);
        }
    }

    private static void som(Minecraft mc, int d) {
        SoundEvent s;
        float tom;
        switch (d) {
            case 4 -> {
                s = SoundEvents.BEACON_AMBIENT;
                tom = 0.6F;
            }
            case 5 -> {
                s = SoundEvents.PORTAL_AMBIENT;
                tom = 0.5F;
            }
            case 6 -> {
                s = SoundEvents.BELL_RESONATE;
                tom = 0.5F;
            }
            case 7 -> {
                s = SoundEvents.CONDUIT_AMBIENT;
                tom = 0.7F;
            }
            case 8 -> {
                s = SoundEvents.AMETHYST_BLOCK_CHIME;
                tom = 0.8F;
            }
            case 9 -> {
                s = SoundEvents.AMETHYST_BLOCK_CHIME;
                tom = 1.6F;
            }
            case 10 -> {
                s = SoundEvents.RESPAWN_ANCHOR_AMBIENT;
                tom = 0.5F;
            }
            case 11 -> {
                s = SoundEvents.BEACON_AMBIENT;
                tom = 1.8F;
            }
            default -> {
                return;
            }
        }
        Vec3 o = mc.player.position();
        mc.getSoundManager().play(new SimpleSoundInstance(s, SoundSource.AMBIENT, 0.35F, tom + mc.level.random.nextFloat() * 0.1F,
                mc.level.random, o.x, o.y, o.z));
    }

    // ---------------- Névoa e céu ----------------

    @SubscribeEvent
    public static void corDaNevoa(ViewportEvent.ComputeFogColor event) {
        if (mistura <= 0.001F) return;
        float m = mistura * 0.85F;
        event.setRed(Mth.lerp(m, event.getRed(), r));
        event.setGreen(Mth.lerp(m, event.getGreen(), g));
        event.setBlue(Mth.lerp(m, event.getBlue(), b));
    }

    @SubscribeEvent
    public static void nevoa(ViewportEvent.RenderFog event) {
        if (mistura <= 0.001F || event.getType() != FogType.NONE) return;
        float fator = Mth.lerp(mistura, 1.0F, longe);
        if (Math.abs(fator - 1.0F) < 0.01F) return;
        float far = event.getFarPlaneDistance() * fator;
        event.setFarPlaneDistance(far);
        event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), far * 0.6F));
        event.setCanceled(true);
    }

    /** O céu e as nuvens (mixin em ClientLevel). */
    public static Vec3 ceu(Vec3 v, float forca) {
        if (mistura <= 0.001F) return v;
        float m = mistura * forca;
        return new Vec3(Mth.lerp(m, v.x, r), Mth.lerp(m, v.y, g), Mth.lerp(m, v.z, b));
    }

    /** 10ª dimensão: a câmera tomba um pouco para o lado em que a gravidade puxa. */
    @SubscribeEvent
    public static void camera(ViewportEvent.ComputeCameraAngles event) {
        float alvo = 0;
        if (dim == 10) {
            int s = Axiomas.sentido;
            if (s >= Axiomas.NORTE && s <= Axiomas.OESTE) {
                Vec3 gv = Axiomas.vetorAtual();
                double yaw = Math.toRadians(event.getYaw());
                // vetor "direita" da câmera
                double dx = -Math.cos(yaw), dz = -Math.sin(yaw);
                alvo = (float) ((gv.x * dx + gv.z * dz) * 25.0);
            } else if (s == Axiomas.CIMA) {
                Minecraft mc = Minecraft.getInstance();
                alvo = mc.level == null ? 0 : (float) Math.sin(mc.level.getGameTime() * 0.05) * 6.0F;
            }
        }
        giroCamera += (alvo - giroCamera) * 0.08F;
        if (Math.abs(giroCamera) > 0.01F) event.setRoll(event.getRoll() + giroCamera);
    }
}
