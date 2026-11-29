package com.onipotencia;

import com.onipotencia.block.CorPortal;
import com.onipotencia.block.PortalBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Portais onipotentes: uma moldura com superfície animada que leva para qualquer lugar
 * (coordenadas, outra dimensão, a 4ª dimensão, um jogador, o spawn). No destino aparece o portal de volta.
 */
public final class Portais {

    /** Um portal aberto. min/max = a superfície; dest = onde quem entra aparece. par = o portal de volta (-1 = nenhum). */
    public record Portal(int id, String dim, BlockPos min, BlockPos max, String eixo,
                         String destDim, double dx, double dy, double dz, float yaw, int par, String cor) {

        public CompoundTag salvar() {
            CompoundTag t = new CompoundTag();
            t.putInt("id", id);
            t.putString("dim", dim);
            t.putLong("min", min.asLong());
            t.putLong("max", max.asLong());
            t.putString("eixo", eixo);
            t.putString("dest_dim", destDim);
            t.putDouble("dx", dx);
            t.putDouble("dy", dy);
            t.putDouble("dz", dz);
            t.putFloat("yaw", yaw);
            t.putInt("par", par);
            t.putString("cor", cor);
            return t;
        }

        public static Portal carregar(CompoundTag t) {
            if (!t.contains("id")) return null;
            return new Portal(t.getInt("id"), t.getString("dim"), BlockPos.of(t.getLong("min")), BlockPos.of(t.getLong("max")),
                    t.getString("eixo"), t.getString("dest_dim"), t.getDouble("dx"), t.getDouble("dy"), t.getDouble("dz"),
                    t.getFloat("yaw"), t.getInt("par"), t.getString("cor"));
        }

        public boolean contem(String dimensao, BlockPos pos) {
            return dim.equals(dimensao)
                    && pos.getX() >= min.getX() && pos.getX() <= max.getX()
                    && pos.getY() >= min.getY() && pos.getY() <= max.getY()
                    && pos.getZ() >= min.getZ() && pos.getZ() <= max.getZ();
        }

        public Portal comDestino(String novaDim, double x, double y, double z, float novoYaw, int novoPar) {
            return new Portal(id, dim, min, max, eixo, novaDim, x, y, z, novoYaw, novoPar, cor);
        }

        public double distancia2(BlockPos pos) {
            double cx = (min.getX() + max.getX()) / 2.0 - pos.getX();
            double cy = (min.getY() + max.getY()) / 2.0 - pos.getY();
            double cz = (min.getZ() + max.getZ()) / 2.0 - pos.getZ();
            return cx * cx + cy * cy + cz * cz;
        }
    }

    /** Para onde o portal leva. */
    private record Destino(ServerLevel nivel, BlockPos pos, Component nome) {}

    private record Viagem(Entity entidade, Portal portal) {}

    private static final List<Viagem> FILA = new ArrayList<>();
    private static final Map<UUID, Long> ESPERA = new HashMap<>();

    private Portais() {}

    private static ResourceKey<Level> chave(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl == null ? null : ResourceKey.create(Registries.DIMENSION, rl);
    }

    // =====================================================================
    // Pedidos
    // =====================================================================

    public static void comando(ServerPlayer p, Desejos.Pedido d) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        if (!d.ligar() || d.tem(" fech", " close", " cerr", " apag", " remov", " destru", " desfaz", " erase", " delete",
                " destroy", " borr", " quit", " sumir", " some ")) {
            fechar(p, d);
            return;
        }
        if (d.tem(" lista", " listar", " quantos", " list ", " cuantos", " mostrar", " show ")) {
            listar(p);
            return;
        }
        if (d.tem(" destino", " redirecion", " mudar para", " mude para", " mude o", " mudar o", " change", " redirect",
                " cambiar", " cambia")) {
            redirecionar(p, d);
            return;
        }
        criar(p, d);
    }

    private static int[] tamanho(Desejos.Pedido d) {
        if (d.tem(" colossal", " titan", " imens", " immense")) return new int[]{15, 21};
        if (d.tem(" gigant", " giant", " huge", " enorme")) return new int[]{9, 13};
        if (d.tem(" grande", " big ", " large")) return new int[]{5, 7};
        if (d.tem(" pequen", " small", " tiny", " mini")) return new int[]{2, 3};
        return new int[]{3, 4};
    }

    private static void criar(ServerPlayer p, Desejos.Pedido d) {
        MinecraftServer server = p.getServer();
        Destino destino = destino(p, d);
        if (destino == null) return;
        MundoOnipotente mundo = MundoOnipotente.get(server);
        int[] t = tamanho(d);
        int w = t[0], h = t[1];
        CorPortal cor = CorPortal.doTexto(d.texto());
        if (cor == null) cor = CorPortal.ROXO;
        BlockState moldura = Blocks.CRYING_OBSIDIAN.defaultBlockState();
        if (d.tem(" sem moldura", " sem borda", " no frame", " without frame", " sin marco", " sin borde")) {
            moldura = null;
        } else if (d.tem(" moldura", " frame", " marco", " borda", " borde")) {
            Block b = Alvos.blocoCitado(d.texto(), d.idioma());
            if (b != null) moldura = b.defaultBlockState();
        }
        boolean volta = !d.tem(" so de ida", " sem volta", " one way", " solo ida", " sin vuelta");

        Direction frente = p.getDirection();
        ServerLevel aqui = p.serverLevel();
        BlockPos baseA = p.blockPosition().relative(frente, 3 + w / 4);
        int idA = mundo.proximoPortal++;
        int idB = volta ? mundo.proximoPortal++ : -1;

        // Onde você aparece ao sair do portal B (ou direto no destino, se for só de ida)
        BlockPos chegadaB = destino.pos();
        BlockPos[] caixaA = construir(aqui, baseA, frente, w, h, cor, moldura);
        BlockPos chegadaA = baseA.relative(frente.getOpposite(), 2);

        Portal a = new Portal(idA, aqui.dimension().location().toString(), caixaA[0], caixaA[1], eixo(frente),
                destino.nivel().dimension().location().toString(),
                chegadaB.getX() + 0.5, chegadaB.getY(), chegadaB.getZ() + 0.5, frente.toYRot(), idB, cor.getSerializedName());
        mundo.portais.put(idA, a);

        if (volta) {
            BlockPos baseB = chegadaB.relative(frente.getOpposite(), 2);
            BlockPos[] caixaB = construir(destino.nivel(), baseB, frente, w, h, cor, moldura);
            Portal b = new Portal(idB, destino.nivel().dimension().location().toString(), caixaB[0], caixaB[1], eixo(frente),
                    aqui.dimension().location().toString(),
                    chegadaA.getX() + 0.5, chegadaA.getY(), chegadaA.getZ() + 0.5, frente.getOpposite().toYRot(), idA,
                    cor.getSerializedName());
            mundo.portais.put(idB, b);
            efeito(destino.nivel(), baseB);
        }
        mundo.setDirty();
        efeito(aqui, baseA);
        Desejos.ok(p, volta ? "portal_aberto" : "portal_aberto_ida", destino.nome());
    }

    private static String eixo(Direction frente) {
        return frente.getClockWise().getAxis() == Direction.Axis.Z ? "z" : "x";
    }

    /** Monta a moldura e a superfície. Devolve {min, max} da superfície. */
    private static BlockPos[] construir(ServerLevel nivel, BlockPos baseCentro, Direction frente, int w, int h,
                                        CorPortal cor, BlockState moldura) {
        Direction lado = frente.getClockWise();
        Direction.Axis eixo = lado.getAxis();
        BlockPos canto = baseCentro.relative(lado, -(w / 2));
        BlockState superficie = ModBlocks.PORTAL.get().defaultBlockState()
                .setValue(PortalBlock.AXIS, eixo)
                .setValue(PortalBlock.COR, cor);
        for (int i = -1; i <= w; i++) {
            for (int j = -1; j <= h; j++) {
                BlockPos pos = canto.relative(lado, i).above(j);
                boolean dentro = i >= 0 && i < w && j >= 0 && j < h;
                if (dentro) {
                    nivel.setBlock(pos, superficie, Block.UPDATE_CLIENTS);
                    // espaço livre na frente e atrás, para dar para entrar
                    for (BlockPos vizinho : new BlockPos[]{pos.relative(frente), pos.relative(frente.getOpposite())}) {
                        BlockState s = nivel.getBlockState(vizinho);
                        if (!s.isAir() && !s.is(ModBlocks.PORTAL.get()) && s.getDestroySpeed(nivel, vizinho) >= 0) {
                            nivel.setBlock(vizinho, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                        }
                    }
                } else if (moldura != null) {
                    nivel.setBlock(pos, moldura, Block.UPDATE_ALL);
                }
            }
        }
        BlockPos fim = canto.relative(lado, w - 1).above(h - 1);
        BlockPos min = new BlockPos(Math.min(canto.getX(), fim.getX()), Math.min(canto.getY(), fim.getY()), Math.min(canto.getZ(), fim.getZ()));
        BlockPos max = new BlockPos(Math.max(canto.getX(), fim.getX()), Math.max(canto.getY(), fim.getY()), Math.max(canto.getZ(), fim.getZ()));
        return new BlockPos[]{min, max};
    }

    private static void efeito(ServerLevel nivel, BlockPos pos) {
        nivel.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5, 120, 1.0, 1.5, 1.0, 0.2);
        nivel.playSound(null, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, SoundEvents.END_PORTAL_SPAWN,
                SoundSource.BLOCKS, 0.6F, 1.2F);
    }

    // =====================================================================
    // Para onde?
    // =====================================================================

    private static Destino destino(ServerPlayer p, Desejos.Pedido d) {
        MinecraftServer server = p.getServer();
        if (server == null) return null;

        for (ServerPlayer outro : Alvos.jogadoresCitados(p, d.texto())) {
            if (outro == p) continue;
            ServerLevel n = outro.serverLevel();
            BlockPos pos = Dimensoes.lugarPerto(n, outro.getBlockX() + 2, outro.getBlockY(), outro.getBlockZ());
            return new Destino(n, pos, outro.getDisplayName());
        }

        if (d.tem(" spawn", " cama", " home", " bed ", " minha casa", " my house", " mi casa", " inicio", " ponto de partida")) {
            ServerLevel n = server.getLevel(p.getRespawnDimension());
            BlockPos base = p.getRespawnPosition();
            if (n == null || base == null) {
                n = server.overworld();
                base = n.getSharedSpawnPos();
            }
            return new Destino(n, Dimensoes.lugarPerto(n, base.getX(), base.getY(), base.getZ()), Desejos.msg("portal_dest_spawn"));
        }

        ResourceKey<Level> dim = Dimensoes.doTexto(p, d.texto());
        boolean quarta = d.tem(" quarta dimens", " 4 dimens", " 4a dimens", " fourth dimension", " 4th dimension",
                " cuarta dimension", " 4d ");
        if (dim == null && quarta) {
            Integer w = Dimensoes.wDe(p.level().dimension());
            int alvoW = (w == null ? 0 : w) + 1;
            if (alvoW > Dimensoes.W_MAX) alvoW = Dimensoes.W_MIN;
            if (alvoW == 0) alvoW = 1;
            dim = Dimensoes.chaveW(alvoW);
        }
        List<Double> v = d.valores();
        boolean numerosSaoCoordenadas = v.size() >= 2;
        if (dim == null && !numerosSaoCoordenadas) {
            Desejos.erro(p, "portal_para_onde");
            return null;
        }
        if (dim == null) dim = p.level().dimension();
        ServerLevel nivel = server.getLevel(dim);
        if (nivel == null) {
            Desejos.erro(p, "dim_nao_existe", Component.literal(dim.location().toString()));
            return null;
        }
        if (Dimensoes.destruida(server, dim)) {
            Desejos.erro(p, "dim_destruida_bloqueada", Dimensoes.nome(server, dim));
            return null;
        }

        int x, y, z;
        boolean temY = false;
        int limite = 29_999_000;
        if (numerosSaoCoordenadas && !(Dimensoes.wDe(dim) != null && v.size() < 2)) {
            List<Double> c = v;
            // "w 2 100 200": o primeiro número é a camada W
            if (Dimensoes.wDe(dim) != null && d.tem(" w ") && c.size() >= 3) c = c.subList(1, c.size());
            if (c.size() >= 3) {
                x = (int) Math.max(-limite, Math.min(limite, c.get(0)));
                y = (int) Math.max(-2048, Math.min(4096, c.get(1)));
                z = (int) Math.max(-limite, Math.min(limite, c.get(2)));
                temY = true;
            } else {
                x = (int) Math.max(-limite, Math.min(limite, c.get(0)));
                z = (int) Math.max(-limite, Math.min(limite, c.get(1)));
                y = 64;
            }
        } else {
            ResourceKey<Level> de = p.level().dimension();
            double fator = 1.0;
            if (dim == Level.NETHER && de != Level.NETHER) fator = 1.0 / 8.0;
            if (de == Level.NETHER && dim != Level.NETHER) fator = 8.0;
            x = (int) Math.floor(p.getX() * fator);
            z = (int) Math.floor(p.getZ() * fator);
            y = p.getBlockY();
            if (dim == Level.END) {
                x = 0;
                z = 60;
            }
            Integer vaga = Dimensoes.vagaDe(dim);
            if (vaga != null) {
                Dimensoes.prepararVaga(nivel, vaga);
                x = 8;
                z = 8;
            }
        }
        if (!temY) {
            if (dim == Level.NETHER) y = 64;
            else {
                int topo = nivel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                y = topo > nivel.getMinBuildHeight() ? topo : 64;
            }
        }
        BlockPos pos = Dimensoes.lugarPerto(nivel, x, y, z);
        Component nome = Desejos.msg("portal_dest", Dimensoes.nome(server, dim), pos.getX(), pos.getY(), pos.getZ());
        return new Destino(nivel, pos, nome);
    }

    // =====================================================================
    // Fechar, redirecionar, listar
    // =====================================================================

    /** O portal que você está olhando, ou o mais perto (até 64 blocos). */
    private static Portal mirado(ServerPlayer p) {
        MundoOnipotente mundo = MundoOnipotente.get(p.getServer());
        String dim = p.level().dimension().location().toString();
        HitResult hit = p.pick(96.0, 0.0F, false);
        if (hit instanceof BlockHitResult b && hit.getType() != HitResult.Type.MISS) {
            BlockPos pos = b.getBlockPos();
            for (Portal pt : mundo.portais.values()) {
                if (pt.contem(dim, pos) || pt.contem(dim, pos.relative(b.getDirection().getOpposite()))
                        || pt.contem(dim, pos.relative(b.getDirection()))) return pt;
            }
        }
        Portal melhor = null;
        double dist = 64.0 * 64.0;
        for (Portal pt : mundo.portais.values()) {
            if (!pt.dim().equals(dim)) continue;
            double d2 = pt.distancia2(p.blockPosition());
            if (d2 < dist) {
                dist = d2;
                melhor = pt;
            }
        }
        return melhor;
    }

    private static void fechar(ServerPlayer p, Desejos.Pedido d) {
        MinecraftServer server = p.getServer();
        MundoOnipotente mundo = MundoOnipotente.get(server);
        if (d.tem(" todos", " todas", " all ", " every", " todo ")) {
            int n = mundo.portais.size();
            for (Portal pt : new ArrayList<>(mundo.portais.values())) apagarSuperficie(server, pt);
            mundo.portais.clear();
            mundo.setDirty();
            Desejos.ok(p, "portais_fechados", n);
            return;
        }
        Portal pt = mirado(p);
        if (pt == null) {
            Desejos.erro(p, "portal_nenhum");
            return;
        }
        int n = remover(server, pt);
        Desejos.ok(p, "portais_fechados", n);
    }

    /** Fecha um portal e o par dele. Devolve quantos fechou. */
    private static int remover(MinecraftServer server, Portal pt) {
        MundoOnipotente mundo = MundoOnipotente.get(server);
        int n = 0;
        if (mundo.portais.remove(pt.id()) != null) {
            apagarSuperficie(server, pt);
            n++;
        }
        if (pt.par() >= 0) {
            Portal par = mundo.portais.remove(pt.par());
            if (par != null) {
                apagarSuperficie(server, par);
                n++;
            }
        }
        mundo.setDirty();
        return n;
    }

    private static void apagarSuperficie(MinecraftServer server, Portal pt) {
        ResourceKey<Level> k = chave(pt.dim());
        ServerLevel nivel = k == null ? null : server.getLevel(k);
        if (nivel == null) return;
        for (BlockPos pos : BlockPos.betweenClosed(pt.min(), pt.max())) {
            if (nivel.getBlockState(pos).is(ModBlocks.PORTAL.get())) nivel.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        nivel.sendParticles(ParticleTypes.REVERSE_PORTAL, (pt.min().getX() + pt.max().getX()) / 2.0 + 0.5,
                (pt.min().getY() + pt.max().getY()) / 2.0, (pt.min().getZ() + pt.max().getZ()) / 2.0 + 0.5, 80, 1.0, 1.5, 1.0, 0.1);
    }

    private static void redirecionar(ServerPlayer p, Desejos.Pedido d) {
        MinecraftServer server = p.getServer();
        MundoOnipotente mundo = MundoOnipotente.get(server);
        Portal pt = mirado(p);
        if (pt == null) {
            Desejos.erro(p, "portal_nenhum");
            return;
        }
        Destino destino = destino(p, d);
        if (destino == null) return;
        // o portal de volta antigo some; um novo aparece no destino novo
        if (pt.par() >= 0) {
            Portal velho = mundo.portais.remove(pt.par());
            if (velho != null) apagarSuperficie(server, velho);
        }
        ResourceKey<Level> kA = chave(pt.dim());
        ServerLevel nivelA = kA == null ? null : server.getLevel(kA);
        BlockPos centroA = new BlockPos((pt.min().getX() + pt.max().getX()) / 2, pt.min().getY(), (pt.min().getZ() + pt.max().getZ()) / 2);
        // o lado em que você está é o lado de entrada; quem volta aparece desse lado
        Direction ladoJogador;
        if (pt.eixo().equals("x")) ladoJogador = p.getZ() < centroA.getZ() + 0.5 ? Direction.NORTH : Direction.SOUTH;
        else ladoJogador = p.getX() < centroA.getX() + 0.5 ? Direction.WEST : Direction.EAST;
        Direction frente = ladoJogador.getOpposite();
        int w = (pt.eixo().equals("z") ? pt.max().getZ() - pt.min().getZ() : pt.max().getX() - pt.min().getX()) + 1;
        int h = pt.max().getY() - pt.min().getY() + 1;
        CorPortal cor = CorPortal.ROXO;
        for (CorPortal c : CorPortal.values()) if (c.getSerializedName().equals(pt.cor())) cor = c;

        int idB = mundo.proximoPortal++;
        BlockPos chegadaB = destino.pos();
        BlockPos baseB = chegadaB.relative(frente.getOpposite(), 2);
        BlockState moldura = Blocks.CRYING_OBSIDIAN.defaultBlockState();
        BlockPos[] caixaB = construir(destino.nivel(), baseB, frente, w, h, cor, moldura);
        BlockPos chegadaA = centroA.relative(ladoJogador, 2);
        Portal novoA = pt.comDestino(destino.nivel().dimension().location().toString(),
                chegadaB.getX() + 0.5, chegadaB.getY(), chegadaB.getZ() + 0.5, frente.toYRot(), idB);
        Portal b = new Portal(idB, destino.nivel().dimension().location().toString(), caixaB[0], caixaB[1], pt.eixo(),
                pt.dim(), chegadaA.getX() + 0.5, chegadaA.getY(), chegadaA.getZ() + 0.5, ladoJogador.toYRot(), pt.id(), pt.cor());
        mundo.portais.put(novoA.id(), novoA);
        mundo.portais.put(idB, b);
        mundo.setDirty();
        if (nivelA != null) efeito(nivelA, centroA);
        efeito(destino.nivel(), baseB);
        Desejos.ok(p, "portal_redirecionado", destino.nome());
    }

    private static void listar(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        MundoOnipotente mundo = MundoOnipotente.get(server);
        if (mundo.portais.isEmpty()) {
            Desejos.erro(p, "portal_nenhum");
            return;
        }
        Desejos.responder(p, Desejos.msg("portais_lista", mundo.portais.size()).withStyle(ChatFormatting.GOLD));
        for (Portal pt : mundo.portais.values()) {
            ResourceKey<Level> de = chave(pt.dim());
            ResourceKey<Level> para = chave(pt.destDim());
            Component nomeDe = de == null ? Component.literal(pt.dim()) : Dimensoes.nome(server, de);
            Component nomePara = para == null ? Component.literal(pt.destDim()) : Dimensoes.nome(server, para);
            Desejos.responder(p, Desejos.msg("portais_item", pt.id(), nomeDe, pt.min().getX(), pt.min().getY(), pt.min().getZ(),
                    nomePara, (int) pt.dx(), (int) pt.dy(), (int) pt.dz()).withStyle(ChatFormatting.GRAY));
        }
    }

    // =====================================================================
    // Atravessar
    // =====================================================================

    /** Chamado pelo bloco do portal quando algo encosta nele. A viagem acontece no fim do tick. */
    public static void tocar(Entity e, ServerLevel nivel, BlockPos pos) {
        if (e.isPassenger() || e.isVehicle() || !e.isAlive()) return;
        long agora = nivel.getGameTime();
        Long ate = ESPERA.get(e.getUUID());
        if (ate != null && agora < ate) return;
        MundoOnipotente mundo = MundoOnipotente.getSeCarregado();
        if (mundo == null) return;
        String dim = nivel.dimension().location().toString();
        for (Portal pt : mundo.portais.values()) {
            if (pt.contem(dim, pos)) {
                ESPERA.put(e.getUUID(), agora + 40);
                FILA.add(new Viagem(e, pt));
                return;
            }
        }
    }

    @SubscribeEvent
    public static void aoTick(ServerTickEvent.Post event) {
        if (FILA.isEmpty()) return;
        MinecraftServer server = event.getServer();
        List<Viagem> agora = new ArrayList<>(FILA);
        FILA.clear();
        for (Viagem v : agora) {
            Entity e = v.entidade();
            if (e.isRemoved()) continue;
            Portal pt = v.portal();
            ResourceKey<Level> k = chave(pt.destDim());
            ServerLevel destino = k == null ? null : server.getLevel(k);
            if (destino == null || Dimensoes.destruida(server, k)) continue;
            if (e.level() instanceof ServerLevel origem) {
                origem.sendParticles(ParticleTypes.REVERSE_PORTAL, e.getX(), e.getY() + 1.0, e.getZ(), 40, 0.3, 0.8, 0.3, 0.1);
            }
            UUID id = e.getUUID();
            if (e instanceof ServerPlayer sp) {
                sp.teleportTo(destino, pt.dx(), pt.dy(), pt.dz(), pt.yaw(), sp.getXRot());
                sp.resetFallDistance();
            } else {
                e.teleportTo(destino, pt.dx(), pt.dy(), pt.dz(), Set.of(), pt.yaw(), e.getXRot());
            }
            ESPERA.put(id, destino.getGameTime() + 40);
            destino.sendParticles(ParticleTypes.REVERSE_PORTAL, pt.dx(), pt.dy() + 1.0, pt.dz(), 40, 0.3, 0.8, 0.3, 0.1);
            destino.playSound(null, pt.dx(), pt.dy(), pt.dz(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8F, 0.6F);
        }
    }

    @SubscribeEvent
    public static void aoDesligar(ServerStoppingEvent event) {
        FILA.clear();
        ESPERA.clear();
    }
}
