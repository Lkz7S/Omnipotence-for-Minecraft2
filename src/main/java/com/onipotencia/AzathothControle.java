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
 * O Onipotente no controle de Azathoth (a forma verdadeira dele).
 *
 * - Controlar (tecla Z, ou "controlar Azathoth"): a tela fica toda preta, porque Azathoth é cego.
 *   WASD, espaço e shift movem a massa inteira (Ctrl: mais rápido); o seu corpo fica parado onde estava.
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
        CONTROLES.put(p.getUUID(), new Vontade(nivel.dimension()));
        enviar(p, true);
        Desejos.ok(p, "azathoth_controle_on");
        p.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 1.0F, 0.5F);
    }

    public static void soltar(ServerPlayer p, boolean avisar) {
        boolean estava = CONTROLES.remove(p.getUUID()) != null;
        enviar(p, false);
        if (!avisar) return;
        if (estava) Desejos.ok(p, "azathoth_controle_off");
        else Desejos.erro(p, "azathoth_controle_nao");
    }

    /** Todos que controlam o Azathoth deste mundo voltam a ver. */
    private static void soltarTodos(ServerLevel nivel) {
        MinecraftServer server = nivel.getServer();
        Iterator<Map.Entry<UUID, Vontade>> it = CONTROLES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Vontade> e = it.next();
            if (e.getValue().mundo != nivel.dimension()) continue;
            it.remove();
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p != null) enviar(p, false);
        }
    }

    /** Azathoth foi dispensado (ou trocado) neste mundo. */
    static void aoSumir(ServerLevel nivel) {
        soltarTodos(nivel);
        GOLPES.removeIf(g -> g.mundo == nivel.dimension());
    }

    @SubscribeEvent
    public static void aoSair(PlayerEvent.PlayerLoggedOutEvent event) {
        CONTROLES.remove(event.getEntity().getUUID());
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
        mover(nivel, s, r);
        if (s.despertar >= 0) despertando(nivel, s, r, tempo);
    }

    private static void mover(ServerLevel nivel, Azathoth.Ser s, double r) {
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
        if (v != null && quem != null && s.despertar < 0) {
            if (server.getTickCount() - v.ultimo > 40) {
                v.frente = 0;
                v.lado = 0;
                v.subir = 0;
            }
            double vel = Math.max(0.8, r * 0.006) * (v.correr ? 3.0 : 1.0);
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
        }
        // a massa é pesada: acelera e freia devagar
        s.vx += (ax - s.vx) * 0.12;
        s.vy += (ay - s.vy) * 0.12;
        s.vz += (az - s.vz) * 0.12;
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
        double r = s.raioAgora(agora);
        if (r < 1) return;
        double mordida = Mth.clamp(r * 0.03, 5.0, 40.0);
        RandomSource rnd = nivel.random;
        Vec3 c = new Vec3(s.x, s.y, s.z);
        List<Golpe> novos = new ArrayList<>();

        // seres ao alcance (ele não escolhe: pega o que estiver por perto)
        List<Entity> seres = new ArrayList<>();
        double alcance = r * 4.5;
        for (Entity e : Fim.todas(nivel)) {
            if (!(e instanceof LivingEntity) || Azathoth.poupado(e) || Fim.marcado(e)) continue;
            if (e.position().distanceToSqr(c) < alcance * alcance) seres.add(e);
        }
        Collections.shuffle(seres, new java.util.Random(rnd.nextLong()));
        for (int i = 0; i < Math.min(5, seres.size()); i++) {
            Entity e = seres.get(i);
            novos.add(new Golpe(nivel.dimension(), e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ(), Math.max(3.0, mordida * 0.4),
                    agora + VIAGEM + rnd.nextInt(6), e));
        }
        // e o chão em volta
        int chao = 0;
        for (int tentativa = 0; tentativa < 40 && chao < 7; tentativa++) {
            double ang = rnd.nextDouble() * Math.PI * 2, dist = r * (1.15 + 2.2 * rnd.nextDouble());
            int x = Mth.floor(s.x + Math.cos(ang) * dist), z = Mth.floor(s.z + Math.sin(ang) * dist);
            if (!nivel.hasChunk(x >> 4, z >> 4)) continue;
            int y = nivel.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
            if (y < nivel.getMinBuildHeight()) continue;
            novos.add(new Golpe(nivel.dimension(), x + 0.5, y + 0.5, z + 0.5, mordida, agora + VIAGEM + rnd.nextInt(8), null));
            chao++;
        }
        if (novos.isEmpty()) return;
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
        p.playNotifySound(SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 0.6F, 0.5F);
        if (porDesejo) Desejos.ok(p, "azathoth_devorando", novos.size());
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
        if (g.alvo != null && g.alvo.level() == nivel && !Azathoth.poupado(g.alvo) && g.alvo.distanceToSqr(c) < 64 * 64) {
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
            if (!(e instanceof LivingEntity) || e instanceof ArmorStand || e.isRemoved() || Fim.marcado(e) || Fim.intocavel(e)) continue;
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
