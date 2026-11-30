package com.onipotencia;

import com.onipotencia.item.CetroItem;
import com.onipotencia.network.RaioPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Os raios do Cetro da Onipotência. Quatro jeitos de mandar (tecla V com o cetro na mão troca):
 * - Relâmpago: um raio enorme cai do céu exatamente onde você mira.
 * - Tempestade: uma chuva de raios cai em volta do ponto por 2 segundos e meio.
 * - Corrente: o raio sai do cetro, acerta a criatura mais perto da mira e salta de uma para outra (até 8).
 * - Descarga: um arco contínuo do cetro até a mira por 1,5 segundo; ele segue a sua mira e queima o que está no caminho.
 *
 * Aqui fica o que o raio faz (dano, fogo, os efeitos de raio do próprio jogo: creeper carregado, porco que vira piglin...).
 * O desenho é do cliente (RaiosCliente): um raio de verdade, com ramos, piscadas, clarão no céu e o trovão chegando
 * atrasado conforme a distância (a velocidade do som).
 */
public final class Raios {
    private Raios() {}

    public enum Modo {
        RELAMPAGO("relampago", ChatFormatting.YELLOW),
        TEMPESTADE("tempestade", ChatFormatting.AQUA),
        CORRENTE("corrente", ChatFormatting.LIGHT_PURPLE),
        DESCARGA("descarga", ChatFormatting.WHITE);

        final String id;
        final ChatFormatting cor;

        Modo(String id, ChatFormatting cor) {
            this.id = id;
            this.cor = cor;
        }

        public Component nome() {
            return Component.translatable("raio_modo.onipotencia." + id).withStyle(cor, ChatFormatting.BOLD);
        }
    }

    private static final String TAG_MODO = "raio_modo";
    private static final double ALCANCE = 160.0;

    public static Modo modo(ItemStack stack) {
        int i = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getInt(TAG_MODO);
        Modo[] todos = Modo.values();
        return todos[Math.floorMod(i, todos.length)];
    }

    /** A tecla do cetro: o próximo jeito de mandar raios (e o poder do cetro passa a ser o raio). */
    public static void trocarModo(ServerPlayer p) {
        InteractionHand mao = p.getMainHandItem().getItem() instanceof CetroItem ? InteractionHand.MAIN_HAND
                : p.getOffhandItem().getItem() instanceof CetroItem ? InteractionHand.OFF_HAND : null;
        if (mao == null) return;
        ItemStack stack = p.getItemInHand(mao);
        boolean jaEraRaio = CetroItem.getPoder(stack) == CetroItem.Poder.RAIO;
        Modo novo = jaEraRaio ? Modo.values()[(modo(stack).ordinal() + 1) % Modo.values().length] : modo(stack);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(TAG_MODO, novo.ordinal()));
        CetroItem.setPoder(stack, CetroItem.Poder.RAIO);
        p.displayClientMessage(Component.translatable("msg.onipotencia.raio_modo", novo.nome()), true);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.PLAYERS, 0.6F, 1.6F);
    }

    // =====================================================================
    // Usar (clique direito com o poder Raio)
    // =====================================================================

    /** Manda os raios do jeito escolhido. Devolve a espera até o próximo uso (tiques). */
    public static int usar(ServerPlayer p, ItemStack stack, InteractionHand mao) {
        ServerLevel nivel = p.serverLevel();
        Mira m = mira(p, ALCANCE);
        switch (modo(stack)) {
            case RELAMPAGO -> {
                relampago(nivel, p, m.ponto(), 1.0F, 26.0F, 3.5, true);
                return 12;
            }
            case TEMPESTADE -> {
                tempestade(nivel, p, m.ponto());
                return 60;
            }
            case CORRENTE -> {
                corrente(nivel, p, ponta(p, mao), m);
                return 24;
            }
            case DESCARGA -> {
                DESCARGAS.add(new Descarga(p.getUUID(), nivel.dimension(), mao, 30));
                return 40;
            }
        }
        return 10;
    }

    /** Onde você está mirando: o primeiro bloco ou criatura na frente do olho (sem passar pelos blocos). */
    public record Mira(Vec3 ponto, Entity alvo) {}

    public static Mira mira(ServerPlayer p, double alcance) {
        Vec3 olho = p.getEyePosition();
        Vec3 dir = p.getViewVector(1.0F);
        Vec3 fim = olho.add(dir.scale(alcance));
        HitResult bloco = p.level().clip(new ClipContext(olho, fim, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
        Vec3 ate = bloco.getType() == HitResult.Type.MISS ? fim : bloco.getLocation();
        AABB caixa = p.getBoundingBox().expandTowards(ate.subtract(olho)).inflate(1.0);
        EntityHitResult e = ProjectileUtil.getEntityHitResult(p, olho, ate, caixa,
                x -> !x.isSpectator() && x.isPickable() && !Fim.intocavel(x), olho.distanceToSqr(ate));
        if (e != null) return new Mira(e.getLocation(), e.getEntity());
        return new Mira(ate, null);
    }

    /** A ponta do cetro, na mão de quem segura (de onde saem a corrente e a descarga). */
    public static Vec3 ponta(ServerPlayer p, InteractionHand mao) {
        Vec3 olhar = p.getViewVector(1.0F);
        Vec3 direita = olhar.cross(new Vec3(0, 1, 0));
        direita = direita.lengthSqr() < 1.0E-6 ? new Vec3(1, 0, 0) : direita.normalize();
        boolean destro = p.getMainArm() == HumanoidArm.RIGHT;
        double lado = (mao == InteractionHand.MAIN_HAND) == destro ? 1 : -1;
        return p.getEyePosition().add(olhar.scale(0.9)).add(direita.scale(0.38 * lado)).add(0, -0.32, 0);
    }

    // =====================================================================
    // Os quatro jeitos
    // =====================================================================

    /** Um raio do céu até o ponto. */
    public static void relampago(ServerLevel nivel, ServerPlayer quem, Vec3 ponto, float espessura, float dano, double area, boolean fogo) {
        RandomSource rnd = nivel.random;
        double ang = rnd.nextDouble() * Math.PI * 2, desvio = 8 + rnd.nextDouble() * 18;
        Vec3 ceu = new Vec3(ponto.x + Math.cos(ang) * desvio, ponto.y + 110 + rnd.nextDouble() * 50, ponto.z + Math.sin(ang) * desvio);
        enviar(nivel, ponto, 1024, ceu, ponto, rnd.nextLong(), RaioPayload.CEU, espessura);
        if (dano > 0) {
            atingir(nivel, quem, ponto, area, dano, true);
            if (fogo) fogo(nivel, ponto, espessura >= 1.0F ? 3 : 1);
        }
        nivel.sendParticles(ParticleTypes.FLASH, ponto.x, ponto.y + 0.5, ponto.z, 1, 0, 0, 0, 0);
        nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK, ponto.x, ponto.y + 0.3, ponto.z, 40, 0.8, 0.4, 0.8, 0.6);
        nivel.sendParticles(ParticleTypes.LARGE_SMOKE, ponto.x, ponto.y + 0.4, ponto.z, 12, 0.6, 0.3, 0.6, 0.02);
    }

    /** Só o desenho (o Julgamento usa: quem é julgado já morre de outro jeito). */
    public static void visual(ServerLevel nivel, Vec3 ponto) {
        relampago(nivel, null, ponto, 0.8F, 0, 0, false);
    }

    private static void tempestade(ServerLevel nivel, ServerPlayer quem, Vec3 centro) {
        RandomSource rnd = nivel.random;
        long agora = nivel.getGameTime();
        UUID dono = quem.getUUID();
        for (int i = 0; i < 14; i++) {
            long quando = agora + (i == 0 ? 0 : 2 + rnd.nextInt(48));
            double ang = rnd.nextDouble() * Math.PI * 2, d = i == 0 ? 0 : 3 + rnd.nextDouble() * 13;
            double x = centro.x + Math.cos(ang) * d, z = centro.z + Math.sin(ang) * d;
            float esp = 0.55F + rnd.nextFloat() * 0.4F;
            boolean comFogo = rnd.nextInt(3) == 0;
            PENDENTES.add(new Pendente(nivel.dimension(), quando, () -> {
                int bx = Mth.floor(x), bz = Mth.floor(z);
                double y = nivel.hasChunk(bx >> 4, bz >> 4) ? nivel.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz) : centro.y;
                ServerPlayer q = nivel.getServer().getPlayerList().getPlayer(dono);
                relampago(nivel, q, new Vec3(x, y, z), esp, 14.0F, 2.5, comFogo);
            }));
        }
    }

    private static void corrente(ServerLevel nivel, ServerPlayer quem, Vec3 ponta, Mira m) {
        // a primeira: a criatura mirada, ou a mais perto da mira
        Entity primeira = m.alvo() instanceof LivingEntity ? m.alvo() : maisPerto(nivel, quem, m.ponto(), 6.0, new HashSet<>());
        long agora = nivel.getGameTime();
        RandomSource rnd = nivel.random;
        if (primeira == null) {
            // ninguém: o arco vai até a mira e se perde no chão
            enviar(nivel, ponta, 256, ponta, m.ponto(), rnd.nextLong(), RaioPayload.ARCO, 0.8F);
            atingir(nivel, quem, m.ponto(), 1.5, 8.0F, false);
            nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK, m.ponto().x, m.ponto().y, m.ponto().z, 20, 0.3, 0.3, 0.3, 0.5);
            return;
        }
        Set<Entity> ja = new HashSet<>();
        List<Entity> cadeia = new ArrayList<>();
        Entity atual = primeira;
        while (atual != null && cadeia.size() < 8) {
            cadeia.add(atual);
            ja.add(atual);
            atual = maisPerto(nivel, quem, atual.getBoundingBox().getCenter(), 12.0, ja);
        }
        UUID dono = quem.getUUID();
        Vec3 de = ponta;
        float dano = 18.0F;
        for (int i = 0; i < cadeia.size(); i++) {
            Entity e = cadeia.get(i);
            Vec3 origem = de;
            float d = dano;
            PENDENTES.add(new Pendente(nivel.dimension(), agora + i * 2L, () -> {
                if (e.isRemoved()) return;
                Vec3 para = e.getBoundingBox().getCenter();
                enviar(nivel, para, 256, origem, para, nivel.random.nextLong(), RaioPayload.ARCO, 0.8F);
                ServerPlayer q = nivel.getServer().getPlayerList().getPlayer(dono);
                ferir(nivel, q, e, d, 3.0F);
                nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK, para.x, para.y, para.z, 16, 0.3, 0.4, 0.3, 0.4);
            }));
            de = e.getBoundingBox().getCenter();
            dano *= 0.85F;
        }
    }

    private static Entity maisPerto(ServerLevel nivel, ServerPlayer quem, Vec3 de, double raio, Set<Entity> ja) {
        Entity melhor = null;
        double md = raio * raio;
        for (Entity e : nivel.getEntities(quem, AABB.ofSize(de, raio * 2, raio * 2, raio * 2), e -> e instanceof LivingEntity)) {
            if (ja.contains(e) || !e.isAlive() || Fim.intocavel(e) || e.isSpectator()) continue;
            double d = e.getBoundingBox().getCenter().distanceToSqr(de);
            if (d < md) {
                md = d;
                melhor = e;
            }
        }
        return melhor;
    }

    // ---------------- A descarga (contínua, segue a mira) ----------------

    private static final class Descarga {
        final UUID quem;
        final ResourceKey<Level> mundo;
        final InteractionHand mao;
        int resta;

        Descarga(UUID quem, ResourceKey<Level> mundo, InteractionHand mao, int resta) {
            this.quem = quem;
            this.mundo = mundo;
            this.mao = mao;
            this.resta = resta;
        }
    }

    private static final List<Descarga> DESCARGAS = new ArrayList<>();

    private static void descarregar(MinecraftServer server, Descarga d) {
        ServerPlayer p = server.getPlayerList().getPlayer(d.quem);
        if (p == null || p.level().dimension() != d.mundo || !(p.getItemInHand(d.mao).getItem() instanceof CetroItem)) {
            d.resta = 0;
            return;
        }
        ServerLevel nivel = p.serverLevel();
        Vec3 de = ponta(p, d.mao);
        Mira m = mira(p, 64.0);
        Vec3 ate = m.ponto();
        enviar(nivel, de, 256, de, ate, nivel.random.nextLong(), RaioPayload.DESCARGA, 0.9F);
        // queima o que estiver no caminho
        Vec3 seg = ate.subtract(de);
        double comp = seg.length();
        AABB caixa = new AABB(de, ate).inflate(1.5);
        for (Entity e : nivel.getEntities(p, caixa, e -> e instanceof LivingEntity)) {
            if (Fim.intocavel(e) || !e.isAlive()) continue;
            Vec3 c = e.getBoundingBox().getCenter();
            double t = comp < 1.0E-6 ? 0 : Mth.clamp(c.subtract(de).dot(seg) / (comp * comp), 0.0, 1.0);
            if (c.distanceToSqr(de.add(seg.scale(t))) > 1.6 * 1.6) continue;
            ferir(nivel, p, e, 5.0F, 2.0F);
        }
        nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK, ate.x, ate.y, ate.z, 6, 0.2, 0.2, 0.2, 0.4);
        if (nivel.random.nextInt(12) == 0) fogo(nivel, ate, 1);
    }

    // =====================================================================
    // O que o raio faz
    // =====================================================================

    private static DamageSource fonte(ServerLevel nivel, ServerPlayer quem) {
        return Aniquilacao.fonte(nivel, DamageTypes.LIGHTNING_BOLT, null, quem);
    }

    /** Um raio que cai num ponto: tudo perto leva o raio do jogo (com os efeitos dele) e mais o dano do cetro. */
    private static void atingir(ServerLevel nivel, ServerPlayer quem, Vec3 ponto, double area, float dano, boolean doJogo) {
        LightningBolt raio = doJogo ? EntityType.LIGHTNING_BOLT.create(nivel) : null;
        if (raio != null) {
            raio.moveTo(ponto);
            raio.setCause(quem);
        }
        AABB caixa = new AABB(ponto.x - area, ponto.y - area, ponto.z - area, ponto.x + area, ponto.y + area * 2 + 3, ponto.z + area);
        for (Entity e : nivel.getEntities(quem, caixa, Entity::isAlive)) {
            if (Fim.intocavel(e)) continue;
            if (raio != null) {
                if (EventHooks.onEntityStruckByLightning(e, raio)) continue;
                e.thunderHit(nivel, raio);
            }
            if (!e.isRemoved() && e.isAlive()) ferir(nivel, quem, e, dano, 5.0F);
        }
    }

    private static void ferir(ServerLevel nivel, ServerPlayer quem, Entity e, float dano, float fogo) {
        e.invulnerableTime = 0;
        e.hurt(fonte(nivel, quem), dano);
        if (fogo > 0 && !e.fireImmune()) e.igniteForSeconds(fogo);
    }

    private static void fogo(ServerLevel nivel, Vec3 ponto, int quantos) {
        if (!nivel.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK)) return;
        BlockPos base = BlockPos.containing(ponto);
        for (int i = 0; i < quantos; i++) {
            BlockPos pos = i == 0 ? base : base.offset(nivel.random.nextInt(3) - 1, nivel.random.nextInt(3) - 1, nivel.random.nextInt(3) - 1);
            if (!nivel.isLoaded(pos) || !nivel.getBlockState(pos).isAir()) continue;
            BlockState f = BaseFireBlock.getState(nivel, pos);
            if (f.canSurvive(nivel, pos)) nivel.setBlockAndUpdate(pos, f);
        }
    }

    private static void enviar(ServerLevel nivel, Vec3 perto, double raio, Vec3 de, Vec3 para, long semente, int estilo, float espessura) {
        double[] d = {de.x, de.y, de.z, para.x, para.y, para.z, (double) (semente & 0xFFFFFFFFFFFFL), estilo, espessura};
        PacketDistributor.sendToPlayersNear(nivel, null, perto.x, perto.y, perto.z, raio, new RaioPayload(d));
    }

    // =====================================================================
    // O tempo (tempestade e corrente vêm aos poucos; a descarga dura)
    // =====================================================================

    private record Pendente(ResourceKey<Level> mundo, long quando, Runnable acao) {}

    private static final List<Pendente> PENDENTES = new ArrayList<>();

    @SubscribeEvent
    public static void aoTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (!PENDENTES.isEmpty()) {
            List<Pendente> agora = new ArrayList<>();
            Iterator<Pendente> it = PENDENTES.iterator();
            while (it.hasNext()) {
                Pendente p = it.next();
                ServerLevel nivel = server.getLevel(p.mundo());
                if (nivel == null) {
                    it.remove();
                    continue;
                }
                if (nivel.getGameTime() >= p.quando()) {
                    agora.add(p);
                    it.remove();
                }
            }
            for (Pendente p : agora) {
                try {
                    p.acao().run();
                } catch (Throwable ignored) {
                    // um raio que falhou não derruba o servidor
                }
            }
        }
        if (!DESCARGAS.isEmpty()) {
            Iterator<Descarga> it = DESCARGAS.iterator();
            while (it.hasNext()) {
                Descarga d = it.next();
                if (d.resta % 2 == 0) descarregar(server, d);
                if (--d.resta <= 0) it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void aoParar(ServerStoppedEvent event) {
        PENDENTES.clear();
        DESCARGAS.clear();
    }
}
