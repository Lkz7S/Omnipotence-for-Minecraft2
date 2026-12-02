package com.onipotencia;

import com.onipotencia.network.AzathothAcaoPayload;
import com.onipotencia.network.AzathothControlePayload;
import com.onipotencia.network.AzathothGolpesPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Azathoth vivo: vagando sozinho, e o Onipotente virando ele (a forma verdadeira dele).
 *
 * - Sozinho (sem ninguém no controle), ele vaga pelo território em volta de onde foi invocado, com a ponta dos
 *   tentáculos raspando no chão e o peito virado para onde vai: devora tudo pelo caminho (menos o Onipotente). "Azathoth, pare" o deixa
 *   parado; "Azathoth, vague" o solta de novo (com o território em volta de você).
 * - O coração dele é uma entidade de verdade, com uma caixa de colisão pequena (entity/AzathothCoracao).
 * - Controlar (tecla Z, ou "controlar Azathoth"): você vira ele. O seu corpo vai para o coração dele, e a câmera é a dele
 *   (F5: da cabeça, de trás, de frente). WASD, espaço e shift o movem para onde você olha (Ctrl: mais rápido), e o corpo
 *   se inclina para onde você olha. B fecha os olhos (tela preta: ele é cego). Soltar (Z) devolve a sua forma humana,
 *   do lado dele.
 * - Devorar ao acaso (clique esquerdo, ou "Azathoth, devore"): tentáculos saem para pontos do chão e seres ao acaso em
 *   volta dele e comem tudo o que alcançam (o que é comido deixa de existir).
 * - Acordar (segurar o clique direito por 3 segundos, ou "acordar Azathoth"): o ataque supremo.
 *   Os olhos dele se abrem (quem controlava volta a ver), e uma onda sai do centro e atravessa o mundo inteiro.
 *   Todo ser deste mundo deixa de existir (o Fim), até os que estão em chunks descarregados. Só o Onipotente fica.
 *   Depois ele volta a dormir, e o sonho recomeça.
 */
public final class AzathothControle {
    private AzathothControle() {}

    public static final int CONTROLAR = 0, MOVER = 1, DEVORAR = 2, ACORDAR = 3, SOLTAR = 4;
    /** Tiques que um tentáculo leva até chegar na comida. */
    private static final int VIAGEM = 20;

    private static final class Vontade {
        final ResourceKey<Level> mundo;
        float frente, lado, subir;
        boolean correr;
        int ultimo;
        long recarga;
        /** Podia voar antes de virar Azathoth (para devolver como estava). */
        boolean voavaAntes;

        Vontade(ResourceKey<Level> mundo) {
            this.mundo = mundo;
        }
    }

    private static final Map<UUID, Vontade> CONTROLES = new HashMap<>();

    // =====================================================================
    // Entrada (pacote do cliente)
    // =====================================================================

    public static void acao(ServerPlayer p, AzathothAcaoPayload a) {
        if (!Hiperespaco.onipotente(p)) return;
        Vontade v = CONTROLES.get(p.getUUID());
        switch (a.acao()) {
            case CONTROLAR -> {
                if (v != null) soltar(p, true);
                else controlar(p);
            }
            case SOLTAR -> soltar(p, true);
            case MOVER -> {
                if (v == null || p.getServer() == null) return;
                v.frente = limpar(a.frente());
                v.lado = limpar(a.lado());
                v.subir = limpar(a.subir());
                v.correr = a.correr();
                v.ultimo = p.getServer().getTickCount();
            }
            case DEVORAR -> {
                if (v != null) devorarAoAcaso(p, false);
            }
            case ACORDAR -> {
                if (v != null) acordar(p);
            }
            default -> {
            }
        }
    }

    private static float limpar(float v) {
        return Float.isFinite(v) ? Mth.clamp(v, -1.0F, 1.0F) : 0.0F;
    }

    public static boolean controlando(ServerPlayer p) {
        return CONTROLES.containsKey(p.getUUID());
    }

    private static void enviar(ServerPlayer p, boolean ativo) {
        try {
            PacketDistributor.sendToPlayer(p, new AzathothControlePayload(ativo));
        } catch (Throwable ignored) {
            // sem conexão (entrando ou saindo)
        }
    }

    public static void controlar(ServerPlayer p) {
        ServerLevel nivel = p.serverLevel();
        Azathoth.Ser s = Azathoth.unico(nivel);
        if (s == null) {
            Desejos.erro(p, "azathoth_nenhum");
            enviar(p, false);
            return;
        }
        if (s.despertar >= 0) {
            Desejos.erro(p, "azathoth_ja_acordando");
            enviar(p, false);
            return;
        }
        Vontade v = new Vontade(nivel.dimension());
        v.voavaAntes = p.getAbilities().mayfly;
        CONTROLES.put(p.getUUID(), v);
        // o seu corpo vai para o coração dele
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        p.teleportTo(s.x, s.y - p.getEyeHeight(), s.z);
        p.resetFallDistance();
        enviar(p, true);
        Desejos.ok(p, "azathoth_controle_on");
        p.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 1.0F, 0.5F);
    }

    public static void soltar(ServerPlayer p, boolean avisar) {
        Vontade v = CONTROLES.remove(p.getUUID());
        enviar(p, false);
        if (v != null) voltarAoCorpo(p, v);
        if (!avisar) return;
        if (v != null) Desejos.ok(p, "azathoth_controle_off");
        else Desejos.erro(p, "azathoth_controle_nao");
    }

    /** A forma humana de volta: do lado de fora dele, olhando para ele. */
    private static void voltarAoCorpo(ServerPlayer p, Vontade v) {
        p.noPhysics = false;
        p.resetFallDistance();
        if (!v.voavaAntes && !p.isCreative() && !p.isSpectator()) {
            p.getAbilities().mayfly = false;
            p.getAbilities().flying = false;
            p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOW_FALLING, 600, 0, false, false));
        }
        p.onUpdateAbilities();
        if (!(p.level() instanceof ServerLevel nivel) || p.level().dimension() != v.mundo) return;
        Azathoth.Ser s = Azathoth.unico(nivel);
        if (s == null) return;
        double r = s.raioAgora(nivel.getGameTime());
        Vec3 olhar = p.getViewVector(1.0F);
        Vec3 tras = new Vec3(-olhar.x, 0, -olhar.z);
        tras = tras.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : tras.normalize();
        double fora = r * 0.9 + 10;
        double y = Mth.clamp(s.y, nivel.getMinBuildHeight() + 2, nivel.getMaxBuildHeight() + 64);
        p.teleportTo(s.x + tras.x * fora, y, s.z + tras.z * fora);
    }

    /** Todos que controlam o Azathoth deste mundo voltam à forma humana. */
    private static void soltarTodos(ServerLevel nivel) {
        MinecraftServer server = nivel.getServer();
        List<Map.Entry<UUID, Vontade>> saem = new ArrayList<>();
        for (Map.Entry<UUID, Vontade> e : CONTROLES.entrySet()) if (e.getValue().mundo == nivel.dimension()) saem.add(e);
        for (Map.Entry<UUID, Vontade> e : saem) {
            CONTROLES.remove(e.getKey());
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p == null) continue;
            enviar(p, false);
            voltarAoCorpo(p, e.getValue());
        }
    }

    /** Quem é Azathoth agora fica no coração dele (sem colidir com nada, sem cair). */
    @SubscribeEvent
    public static void aoTickDoJogador(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Vontade v = CONTROLES.get(p.getUUID());
        if (v == null) return;
        p.noPhysics = true;
        p.resetFallDistance();
        p.setDeltaMovement(Vec3.ZERO);
        if (!p.getAbilities().flying) {
            p.getAbilities().mayfly = true;
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        }
        if (!(p.level() instanceof ServerLevel nivel) || nivel.dimension() != v.mundo) return;
        Azathoth.Ser s = Azathoth.unico(nivel);
        if (s == null) {
            soltar(p, false);
            return;
        }
        // o cliente põe o corpo no coração (suave); se ficou longe demais, o servidor põe
        double r = s.raioAgora(nivel.getGameTime());
        double longe = Math.max(16.0, r * 0.25);
        if (p.distanceToSqr(s.x, s.y - p.getEyeHeight(), s.z) > longe * longe) p.teleportTo(s.x, s.y - p.getEyeHeight(), s.z);
    }

    /** Azathoth foi dispensado (ou trocado) neste mundo. */
    static void aoSumir(ServerLevel nivel) {
        soltarTodos(nivel);
        GOLPES.removeIf(g -> g.mundo == nivel.dimension());
    }

    @SubscribeEvent
    public static void aoSair(PlayerEvent.PlayerLoggedOutEvent event) {
        Vontade v = CONTROLES.remove(event.getEntity().getUUID());
        // sai do jogo do lado de fora dele (e entra de novo assim)
        if (v != null && event.getEntity() instanceof ServerPlayer p) voltarAoCorpo(p, v);
    }

    @SubscribeEvent
    public static void aoMudarDeMundo(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && controlando(p)) soltar(p, false);
    }

    @SubscribeEvent
    public static void aoRenascer(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && controlando(p)) soltar(p, false);
    }

    @SubscribeEvent
    public static void aoParar(ServerStoppedEvent event) {
        CONTROLES.clear();
        GOLPES.clear();
    }

    // =====================================================================
    // A cada tique (chamado por Azathoth para cada um que existe)
    // =====================================================================

    /** Está mexendo (andando, sendo controlado ou acordando): os clientes recebem a posição mais vezes. */
    static boolean agitado(ServerLevel nivel, Azathoth.Ser s) {
        if (s.despertar >= 0) return true;
        if (Math.abs(s.vx) + Math.abs(s.vy) + Math.abs(s.vz) > 1.0E-3) return true;
        for (Vontade v : CONTROLES.values()) if (v.mundo == nivel.dimension()) return true;
        return false;
    }

    static void viver(ServerLevel nivel, Azathoth.Ser s, double r, long tempo) {
        mover(nivel, s, r, tempo);
        coracao(nivel, s, tempo);
        if (s.despertar >= 0) {
            despertando(nivel, s, r, tempo);
            return;
        }
        // sozinho, ele mesmo estica os tentáculos atrás de comida de tempos em tempos (sem ninguém mandar)
        if (s.vagar && !controlado(nivel) && tempo >= s.proximoGolpe) {
            s.proximoGolpe = tempo + 100 + nivel.random.nextInt(140);
            if (lancarGolpes(nivel, s, 3, 4) > 0) {
                nivel.playSound(null, s.x, s.y, s.z, SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, (float) Math.min(64.0, r / 8.0), 0.45F);
            }
        }
    }

    private static boolean controlado(ServerLevel nivel) {
        for (Vontade v : CONTROLES.values()) if (v.mundo == nivel.dimension()) return true;
        return false;
    }

    /** O coração (a caixa de colisão): segue o centro a cada tique; se não existe e o chunk do centro está carregado, nasce um. */
    private static void coracao(ServerLevel nivel, Azathoth.Ser s, long tempo) {
        Entity atual = s.coracao == null ? null : nivel.getEntity(s.coracao);
        if (atual != null && !atual.isRemoved()) {
            double y = s.y - com.onipotencia.entity.AzathothCoracao.ALTURA / 2.0;
            if (atual.distanceToSqr(s.x, y, s.z) > 0.01) atual.setPos(s.x, y, s.z);
            return;
        }
        if (tempo % 10 != 0) return;
        if (!nivel.hasChunk(Mth.floor(s.x) >> 4, Mth.floor(s.z) >> 4)) return;
        com.onipotencia.entity.AzathothCoracao novo = ModEntities.AZATHOTH.get().create(nivel);
        if (novo == null) return;
        novo.moveTo(s.x, s.y - com.onipotencia.entity.AzathothCoracao.ALTURA / 2.0, s.z);
        s.coracao = novo.getUUID();
        nivel.addFreshEntity(novo);
    }

    private static void mover(ServerLevel nivel, Azathoth.Ser s, double r, long tempo) {
        MinecraftServer server = nivel.getServer();
        ServerPlayer quem = null;
        Vontade v = null;
        for (Map.Entry<UUID, Vontade> e : CONTROLES.entrySet()) {
            if (e.getValue().mundo != nivel.dimension()) continue;
            quem = server.getPlayerList().getPlayer(e.getKey());
            v = e.getValue();
            break;
        }
        double ax = 0, ay = 0, az = 0;
        // para onde ele quer olhar, e com que pressa ele vira
        double ex = s.ax, ey = s.ay, ez = s.az, giro = 0.02, acel = 0.03;
        if (s.despertar >= 0) {
            // acordando: ele para
        } else if (v != null && quem != null) {
            if (server.getTickCount() - v.ultimo > 40) {
                v.frente = 0;
                v.lado = 0;
                v.subir = 0;
            }
            // (no máximo 8 blocos por tique: mais que isso o jogo acha que o corpo dentro dele está trapaceando)
            double vel = Math.min(8.0, Math.max(0.8, r * 0.006) * (v.correr ? 3.0 : 1.0));
            double f = v.frente, l = v.lado;
            double tam = Math.sqrt(f * f + l * l);
            if (tam > 1) {
                f /= tam;
                l /= tam;
            }
            double yaw = quem.getYRot() * Mth.DEG_TO_RAD;
            double sen = Math.sin(yaw), cos = Math.cos(yaw);
            // o mesmo jeito que o jogo transforma as teclas em movimento (Entity#getInputVector)
            ax = (l * cos - f * sen) * vel;
            az = (f * cos + l * sen) * vel;
            ay = v.subir * vel;
            // o corpo se inclina para onde você olha
            Vec3 olhar = quem.getViewVector(1.0F);
            ex = olhar.x;
            ey = olhar.y;
            ez = olhar.z;
            giro = 0.12;
            acel = 0.12;
        } else if (s.vagar) {
            // sozinho: escolhe um lugar do território e vai, devagar, devorando o caminho
            RandomSource rnd = nivel.random;
            double dx = s.alvoX - s.x, dz = s.alvoZ - s.z;
            if (tempo >= s.trocaAlvo || dx * dx + dz * dz < (r * 0.3) * (r * 0.3)) {
                double territorio = Math.max(1200.0, r * 3.0);
                Entity presa = rnd.nextInt(10) < 6 ? presa(nivel, s, territorio * 1.5) : null;
                if (presa != null) {
                    // vai atrás de onde tem vida (bichos, aldeões, jogadores... menos o Onipotente)
                    s.alvoX = presa.getX();
                    s.alvoZ = presa.getZ();
                } else {
                    double ang = rnd.nextDouble() * Math.PI * 2, d = territorio * Math.sqrt(rnd.nextDouble());
                    s.alvoX = s.casaX + Math.cos(ang) * d;
                    s.alvoZ = s.casaZ + Math.sin(ang) * d;
                }
                s.trocaAlvo = tempo + 400 + rnd.nextInt(600);
                dx = s.alvoX - s.x;
                dz = s.alvoZ - s.z;
            }
            double l = Math.sqrt(dx * dx + dz * dz);
            double vel = 0.35 + r * 0.0016;
            if (l > 1) {
                ax = dx / l * vel;
                az = dz / l * vel;
                ex = dx / l;
                ey = -0.15;
                ez = dz / l;
            }
            // as pontas dos tentáculos raspam no chão (e vão comendo)
            int bx = Mth.floor(s.x), bz = Mth.floor(s.z);
            if (nivel.hasChunk(bx >> 4, bz >> 4)) {
                double chao = Math.max(nivel.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz), nivel.getSeaLevel());
                double alvoY = chao + r * Azathoth.PAIRA;
                ay = Mth.clamp((alvoY - s.y) * 0.01, -vel, vel);
            }
        }
        // a massa é pesada: acelera e freia devagar
        s.vx += (ax - s.vx) * acel;
        s.vy += (ay - s.vy) * acel;
        s.vz += (az - s.vz) * acel;
        // ele vira devagar
        double el = Math.sqrt(ex * ex + ey * ey + ez * ez);
        if (el > 1.0E-6) {
            s.ax += (ex / el - s.ax) * giro;
            s.ay += (ey / el - s.ay) * giro;
            s.az += (ez / el - s.az) * giro;
            s.normalizarEixo();
        }
        if (Math.abs(s.vx) + Math.abs(s.vy) + Math.abs(s.vz) < 1.0E-3) {
            s.vx = 0;
            s.vy = 0;
            s.vz = 0;
            return;
        }
        s.x += s.vx;
        s.y = Mth.clamp(s.y + s.vy, nivel.getMinBuildHeight() - r, nivel.getMaxBuildHeight() + r * 4);
        s.z += s.vz;
        Azathoth.dados(nivel).setDirty();
    }

    /** Um ser vivo ao acaso perto do território (não o Onipotente): para onde ele vai quando caça. */
    private static Entity presa(ServerLevel nivel, Azathoth.Ser s, double alcance) {
        List<Entity> vivos = new ArrayList<>();
        for (Entity e : Fim.todas(nivel)) {
            if (!(e instanceof LivingEntity) || Azathoth.poupado(e) || Fim.acabou(e)) continue;
            double dx = e.getX() - s.casaX, dz = e.getZ() - s.casaZ;
            if (dx * dx + dz * dz < alcance * alcance) vivos.add(e);
        }
        if (vivos.isEmpty()) return null;
        List<Entity> chefes = new ArrayList<>();
        for (Entity e : vivos) if (chefe(e)) chefes.add(e);
        List<Entity> de = chefes.isEmpty() ? vivos : chefes; // havendo um chefe por perto, ele vai atrás do chefe
        return de.get(nivel.random.nextInt(de.size()));
    }

    /** Um chefe: a etiqueta de chefe (c:bosses, que os mods usam) ou muita vida. */
    static boolean chefe(Entity e) {
        if (e.getType().is(net.neoforged.neoforge.common.Tags.EntityTypes.BOSSES)) return true;
        return e instanceof LivingEntity l && l.getMaxHealth() >= 150.0F;
    }

    // =====================================================================
    // Devorar ao acaso
    // =====================================================================

    private static final class Golpe {
        final ResourceKey<Level> mundo;
        final double x, y, z, raio;
        final long chega;
        final Entity alvo;
        final int meio, lado, total;
        int idx;
        boolean comeu;

        Golpe(ResourceKey<Level> mundo, double x, double y, double z, double raio, long chega, Entity alvo) {
            this.mundo = mundo;
            this.x = x;
            this.y = y;
            this.z = z;
            this.raio = raio;
            this.chega = chega;
            this.alvo = alvo;
            this.meio = Mth.ceil(raio);
            this.lado = meio * 2 + 1;
            this.total = lado * lado * lado;
        }
    }

    private static final List<Golpe> GOLPES = new ArrayList<>();

    public static void devorarPorDesejo(ServerPlayer p) {
        devorarAoAcaso(p, true);
    }

    static void devorarAoAcaso(ServerPlayer p, boolean porDesejo) {
        ServerLevel nivel = p.serverLevel();
        Azathoth.Ser s = Azathoth.unico(nivel);
        if (s == null) {
            Desejos.erro(p, "azathoth_nenhum");
            return;
        }
        long agora = nivel.getGameTime();
        Vontade v = CONTROLES.get(p.getUUID());
        if (v != null && !porDesejo) {
            if (agora < v.recarga) return;
            v.recarga = agora + 16;
        }
        int n = lancarGolpes(nivel, s, 5, 7);
        if (n == 0) return;
        p.playNotifySound(SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 0.6F, 0.5F);
        if (porDesejo) Desejos.ok(p, "azathoth_devorando", n);
    }

    /** Tentáculos saem atrás de comida: até "seresMax" seres por perto e "chaoMax" pontos do chão. Devolve quantos saíram. */
    static int lancarGolpes(ServerLevel nivel, Azathoth.Ser s, int seresMax, int chaoMax) {
        long agora = nivel.getGameTime();
        double r = s.raioAgora(agora);
        if (r < 1) return 0;
        double mordida = Mth.clamp(r * 0.03, 5.0, 40.0);
        RandomSource rnd = nivel.random;
        Vec3 c = new Vec3(s.x, s.y, s.z);
        List<Golpe> novos = new ArrayList<>();

        // seres ao alcance (ele não escolhe: pega o que estiver por perto)
        List<Entity> seres = new ArrayList<>();
        double alcance = r * 2.6;
        for (Entity e : Fim.todas(nivel)) {
            if (!(e instanceof LivingEntity) || Azathoth.poupado(e) || Fim.acabou(e)) continue;
            if (e.position().distanceToSqr(c) < alcance * alcance) seres.add(e);
        }
        Collections.shuffle(seres, new java.util.Random(rnd.nextLong()));
        // ele sente o mais forte primeiro: os chefes (de qualquer mod) vêm antes, do mais forte para o mais fraco
        seres.sort((a, b) -> {
            boolean ca = chefe(a), cb = chefe(b);
            if (ca != cb) return ca ? -1 : 1;
            return ca ? Float.compare(((LivingEntity) b).getMaxHealth(), ((LivingEntity) a).getMaxHealth()) : 0;
        });
        for (int i = 0; i < Math.min(seresMax, seres.size()); i++) {
            Entity e = seres.get(i);
            novos.add(new Golpe(nivel.dimension(), e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ(), Math.max(3.0, mordida * 0.4),
                    agora + VIAGEM + rnd.nextInt(6), e));
        }
        // e o chão em volta
        int chao = 0;
        for (int tentativa = 0; tentativa < 40 && chao < chaoMax; tentativa++) {
            double ang = rnd.nextDouble() * Math.PI * 2, dist = r * (0.5 + 1.6 * rnd.nextDouble());
            int x = Mth.floor(s.x + Math.cos(ang) * dist), z = Mth.floor(s.z + Math.sin(ang) * dist);
            if (!nivel.hasChunk(x >> 4, z >> 4)) continue;
            int y = nivel.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
            if (y < nivel.getMinBuildHeight()) continue;
            novos.add(new Golpe(nivel.dimension(), x + 0.5, y + 0.5, z + 0.5, mordida, agora + VIAGEM + rnd.nextInt(8), null));
            chao++;
        }
        if (novos.isEmpty()) return 0;
        GOLPES.addAll(novos);

        double[] d = new double[novos.size() * AzathothGolpesPayload.CAMPOS];
        for (int i = 0; i < novos.size(); i++) {
            Golpe g = novos.get(i);
            int k = i * AzathothGolpesPayload.CAMPOS;
            d[k] = g.x;
            d[k + 1] = g.y;
            d[k + 2] = g.z;
            d[k + 3] = g.raio;
            d[k + 4] = g.chega;
        }
        AzathothGolpesPayload pc = new AzathothGolpesPayload(d);
        for (ServerPlayer q : nivel.players()) PacketDistributor.sendToPlayer(q, pc);
        return novos.size();
    }

    /** Os tentáculos que chegaram mordem; o chão em volta de cada mordida some aos poucos (sem travar o servidor). */
    static void tickGolpes(MinecraftServer server) {
        if (GOLPES.isEmpty()) return;
        int orcamento = 40000;
        Iterator<Golpe> it = GOLPES.iterator();
        while (it.hasNext()) {
            Golpe g = it.next();
            ServerLevel nivel = server.getLevel(g.mundo);
            if (nivel == null) {
                it.remove();
                continue;
            }
            if (nivel.getGameTime() < g.chega) continue;
            if (!g.comeu) {
                g.comeu = true;
                morder(nivel, g);
            }
            double r2 = g.raio * g.raio, dentro2 = (g.raio * 0.72) * (g.raio * 0.72);
            int min = nivel.getMinBuildHeight(), max = nivel.getMaxBuildHeight() - 1;
            while (orcamento > 0 && g.idx < g.total) {
                int i = g.idx++;
                orcamento--;
                int dx = i % g.lado - g.meio, dy = (i / g.lado) % g.lado - g.meio, dz = i / (g.lado * g.lado) - g.meio;
                double d2 = dx * dx + dy * dy + dz * dz;
                if (d2 > r2) continue;
                double bx = g.x + dx, by = g.y + dy, bz = g.z + dz;
                if (d2 > dentro2) {
                    // a beira da mordida é irregular
                    double lim = g.raio * (0.86 + 0.14 * FormaAzathoth.perlin(bx * 0.18, by * 0.18, bz * 0.18));
                    if (d2 > lim * lim) continue;
                }
                BlockPos b = BlockPos.containing(bx, by, bz);
                if (b.getY() < min || b.getY() > max || !nivel.hasChunkAt(b)) continue;
                Azathoth.devorarBloco(nivel, b);
            }
            if (g.idx >= g.total) it.remove();
            if (orcamento <= 0) break;
        }
    }

    private static void morder(ServerLevel nivel, Golpe g) {
        DamageSource fonte = Aniquilacao.fonteSemAtacante(nivel, Aniquilacao.AZATHOTH);
        double alcance = g.raio * 1.4 + 1.0;
        Vec3 c = new Vec3(g.x, g.y, g.z);
        for (Entity e : nivel.getEntities((Entity) null, AABB.ofSize(c, alcance * 2, alcance * 2, alcance * 2), e -> true)) {
            if (Azathoth.poupado(e) || e.getBoundingBox().getCenter().distanceToSqr(c) > alcance * alcance) continue;
            Azathoth.devorar(nivel, e, fonte);
        }
        // o ser que ele pegou não escapa correndo
        if (g.alvo != null && g.alvo.level() == nivel && !Azathoth.poupado(g.alvo) && g.alvo.distanceToSqr(c) < 512 * 512) {
            Azathoth.devorar(nivel, g.alvo, fonte);
        }
        nivel.sendParticles(ParticleTypes.SQUID_INK, g.x, g.y, g.z, 60, g.raio * 0.4, g.raio * 0.4, g.raio * 0.4, 0.05);
        nivel.sendParticles(ParticleTypes.REVERSE_PORTAL, g.x, g.y, g.z, 80, g.raio * 0.5, g.raio * 0.5, g.raio * 0.5, 0.2);
        nivel.playSound(null, g.x, g.y, g.z, SoundEvents.WARDEN_ATTACK_IMPACT, SoundSource.HOSTILE, 4.0F, 0.4F);
        nivel.playSound(null, g.x, g.y, g.z, SoundEvents.GENERIC_EAT, SoundSource.HOSTILE, 4.0F, 0.3F);
    }

    // =====================================================================
    // Acordar: o ataque supremo
    // =====================================================================

    public static void acordarPorDesejo(ServerPlayer p) {
        acordar(p);
    }

    static void acordar(ServerPlayer p) {
        ServerLevel nivel = p.serverLevel();
        Azathoth.Ser s = Azathoth.unico(nivel);
        if (s == null) {
            Desejos.erro(p, "azathoth_nenhum");
            return;
        }
        if (s.despertar >= 0) {
            Desejos.erro(p, "azathoth_ja_acordando");
            return;
        }
        s.despertar = nivel.getGameTime();
        s.apagados = 0;
        // ele abre os olhos: quem o controlava volta a ver
        soltarTodos(nivel);
        for (ServerPlayer q : nivel.players()) {
            q.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
            q.connection.send(new ClientboundSetTitleTextPacket(Desejos.msg("azathoth_acordou").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)));
            q.connection.send(new ClientboundSetSubtitleTextPacket(Desejos.msg("azathoth_acordou_sub")
                    .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC)));
            q.playNotifySound(SoundEvents.WARDEN_EMERGE, SoundSource.HOSTILE, 1.0F, 0.5F);
            q.playNotifySound(SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.HOSTILE, 1.0F, 0.5F);
            q.playNotifySound(SoundEvents.END_PORTAL_SPAWN, SoundSource.HOSTILE, 1.0F, 0.4F);
        }
        Azathoth.sincronizar(nivel);
    }

    private static void despertando(ServerLevel nivel, Azathoth.Ser s, double r, long tempo) {
        long t = tempo - s.despertar;
        int abrir = FormaAzathoth.ABRIR, onda = FormaAzathoth.ONDA;
        if (t < abrir) {
            // os olhos abrindo: o mundo inteiro ouve o coração dele
            if (t % 20 == 10) {
                for (ServerPlayer q : nivel.players()) q.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 1.0F, 0.45F);
            }
            if (t == abrir / 2) {
                for (ServerPlayer q : nivel.players()) q.playNotifySound(SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 1.0F, 0.4F);
            }
            return;
        }
        if (t == abrir) {
            for (ServerPlayer q : nivel.players()) {
                q.playNotifySound(SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 1.0F, 0.5F);
                q.playNotifySound(SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.0F, 0.5F);
                q.playNotifySound(SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 1.0F, 0.4F);
            }
        }
        boolean fim = t >= abrir + onda;
        double frente = FormaAzathoth.frente(r, t - abrir);
        Vec3 c = new Vec3(s.x, s.y, s.z);
        DamageSource fonte = Aniquilacao.fonteSemAtacante(nivel, Aniquilacao.DESPERTAR);
        for (Entity e : Fim.todas(nivel)) {
            if (!(e instanceof LivingEntity) || e instanceof ArmorStand || Fim.acabou(e) || (e.isRemoved() && !Fim.noMundo(e)) || Fim.intocavel(e)) continue;
            // a onda passa por ele; no fim, quem sobrou em qualquer lugar deste mundo também
            if (!fim && e.position().distanceToSqr(c) > frente * frente) continue;
            Vec3 p = e.position();
            if (Fim.acabar(e, fonte)) {
                s.apagados++;
                nivel.sendParticles(ParticleTypes.END_ROD, p.x, p.y + 0.8, p.z, 6, 0.3, 0.5, 0.3, 0.02);
            }
        }
        if (fim) terminar(nivel, s);
    }

    /** O sonho deste mundo acabou: a era muda (quem estava longe, em chunks descarregados, não volta) e ele dorme de novo. */
    private static void terminar(ServerLevel nivel, Azathoth.Ser s) {
        s.despertar = -1;
        Fim.novaEra(nivel);
        Azathoth.dados(nivel).setDirty();
        Azathoth.sincronizar(nivel);
        for (ServerPlayer q : nivel.players()) {
            q.sendSystemMessage(Desejos.msg("azathoth_fim", s.apagados).withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
        }
    }
}
