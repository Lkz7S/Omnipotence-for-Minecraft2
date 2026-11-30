package com.onipotencia;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Velocidades no estilo das wikis de powerscaling (m/s, Mach, % da luz):
 * de Imóvel até Massivamente FTL+, mais Velocidade Infinita e Imensurável.
 *
 * - No mundo do jogo você anda/voa com a velocidade pedida até um teto (o terreno não carrega mais rápido que isso).
 * - Para o resto (escapar de um buraco negro, por exemplo) vale a velocidade de verdade.
 */
public final class Velocidades {
    private Velocidades() {}

    public static final double C = 299792458.0;
    public static final double SOM = 343.0;
    /** Teto do movimento dentro do jogo: 60 blocos por tick (1200 m/s). */
    public static final double TETO_NO_JOGO = 1200.0;

    public static final int FINITA = 0, INFINITA = 1, IMENSURAVEL = 2;

    /** Uma faixa da tabela: chave de tradução, de quanto até quanto (m/s) e o valor usado quando você pede pelo nome. */
    public record Faixa(String chave, double min, double max, double pedido, String[] nomes) {}

    public static final List<Faixa> TABELA = new ArrayList<>();
    private static final List<String[]> NOMES_ORDENADOS = new ArrayList<>(); // {nome, índice}

    private static void f(String chave, double min, double max, double pedido, String... nomes) {
        TABELA.add(new Faixa(chave, min, max, pedido, nomes));
    }

    static {
        f("imovel", 0, 0, 0, "imovel", "immobile", "inmovil", "parado total");
        f("abaixo_media", 0, 5, 5, "abaixo da media", "abaixo da media humana", "below average", "below average human",
                "debajo del promedio");
        f("humano_medio", 5, 7.7, 7.7, "humano medio", "humano normal", "average human", "humano promedio");
        f("atletico", 7.7, 10.03, 10.03, "atletico", "atleta", "athletic", "athletic human");
        f("pico_humano", 10.03, 12.43, 12.43, "pico humano", "peak human", "maximo humano");
        f("sobre_humano", 12.43, 34.3, 34.3, "sobre humano", "sobrehumano", "superhumano", "super humano", "superhuman");
        f("subsonico", 34.3, 171.5, 171.5, "subsonico", "subsonica", "subsonic", "mais rapido que o olho",
                "faster than the eye", "mas rapido que el ojo");
        f("subsonico_mais", 171.5, 308.7, 308.7, "subsonico mais", "subsonica mais", "subsonic plus", "subsonico plus");
        f("transonico", 308.7, 377.3, 377.3, "transonico", "transonica", "transonic");
        f("supersonico", 377.3, 857.5, 857.5, "supersonico", "supersonica", "supersonic");
        f("supersonico_mais", 857.5, 1715, 1715, "supersonico mais", "supersonica mais", "supersonic plus");
        f("hipersonico", 1715, 3430, 3430, "hipersonico", "hipersonica", "hypersonic");
        f("hipersonico_mais", 3430, 8575, 8575, "hipersonico mais", "hipersonica mais", "hypersonic plus");
        f("alto_hipersonico", 8575, 17150, 17150, "altamente hipersonico", "alto hipersonico", "high hypersonic",
                "altamente hipersonica");
        f("alto_hipersonico_mais", 17150, 34300, 34300, "altamente hipersonico mais", "alto hipersonico mais",
                "high hypersonic plus");
        f("massivo_hipersonico", 34300, 343000, 343000, "massivamente hipersonico", "massivo hipersonico",
                "massively hypersonic", "masivamente hipersonico");
        f("massivo_hipersonico_mais", 343000, 2997925, 2997925, "massivamente hipersonico mais", "massively hypersonic plus",
                "masivamente hipersonico mas");
        f("sub_relativistico", 2997925, 14989621.4, 14989621.4, "sub relativistico", "subrelativistico", "sub relativistic",
                "subrelativistic");
        f("sub_relativistico_mais", 14989621.4, 2.998e7, 2.998e7, "sub relativistico mais", "subrelativistico mais",
                "sub relativistic plus", "subrelativistic plus");
        f("relativistico", 2.998e7, 1.499e8, 1.499e8, "relativistico", "relativistica", "relativistic");
        f("relativistico_mais", 1.499e8, C, C * 0.999999, "relativistico mais", "relativistica mais", "relativistic plus");
        f("luz", C, C, C, "velocidade da luz", "speed of light", "velocidad de la luz", "luz", "light speed", "lightspeed");
        f("ftl", C, 2.998e9, 2.998e9, "ftl", "mais rapido que a luz", "faster than light", "mas rapido que la luz");
        f("ftl_mais", 2.998e9, 2.998e10, 2.998e10, "ftl mais", "ftl plus");
        f("massivo_ftl", 2.998e10, 2.998e11, 2.998e11, "massivamente ftl", "massively ftl", "masivamente ftl");
        f("massivo_ftl_mais", 2.998e11, Double.MAX_VALUE, 2.998e12, "massivamente ftl mais", "massively ftl plus",
                "masivamente ftl mas");
        for (int i = 0; i < TABELA.size(); i++) {
            for (String n : TABELA.get(i).nomes()) NOMES_ORDENADOS.add(new String[]{n, String.valueOf(i)});
        }
        NOMES_ORDENADOS.sort(Comparator.comparingInt((String[] a) -> -a[0].length()));
    }

    // =====================================================================
    // Consultas
    // =====================================================================

    public static int nivel(Player p) {
        return p.getData(ModAttachments.VELOCIDADE_NIVEL);
    }

    /** A velocidade de verdade (m/s). Sem nada pedido: a normal do jogo (andando, correndo ou voando). */
    public static double real(Player p) {
        if (nivel(p) >= INFINITA) return Double.POSITIVE_INFINITY;
        double v = p.getData(ModAttachments.VELOCIDADE);
        if (v >= 0) return v;
        if (p.getAbilities().flying) return p.isSprinting() ? 21.6 : 10.9;
        return p.isSprinting() ? 5.6 : 4.3;
    }

    public static Faixa faixa(double v) {
        if (v <= 0) return TABELA.get(0);
        for (int i = 1; i < TABELA.size(); i++) {
            Faixa f = TABELA.get(i);
            if (f.chave().equals("luz")) {
                if (v == C) return f;
                continue;
            }
            if (v > f.min() && v <= f.max()) return f;
        }
        return TABELA.get(TABELA.size() - 1);
    }

    public static MutableComponent nomeDaFaixa(double v, int nivel) {
        if (nivel >= IMENSURAVEL) return Desejos.msg("vel_imensuravel");
        if (nivel == INFINITA) return Desejos.msg("vel_infinita");
        return Desejos.msg("vel_" + faixa(v).chave());
    }

    /** "857.5 m/s · Mach 2.5 · 0.000286% da luz" */
    private static String detalhes(double v) {
        String mach = Desejos.formatar(arredondar(v / SOM));
        double pct = v / C * 100.0;
        String luz = pct >= 1 ? Desejos.formatar(arredondar(pct)) + "%" : String.format(java.util.Locale.ROOT, "%.3g%%", pct);
        if (v >= C) luz = Desejos.formatar(arredondar(v / C)) + "c";
        return "Mach " + mach + " · " + luz;
    }

    private static double arredondar(double v) {
        if (v == 0 || Double.isInfinite(v)) return v;
        double escala = Math.pow(10, 3 - Math.ceil(Math.log10(Math.abs(v))));
        return Math.round(v * escala) / escala;
    }

    // =====================================================================
    // Pedido
    // =====================================================================

    /** O pedido fala de uma velocidade de verdade (número, unidade, nome da tabela)? Senão é só o efeito de velocidade. */
    public static boolean ehPedido(Desejos.Pedido d) {
        if (!d.valores().isEmpty() || d.nivel() > Numeros.FINITO) return true;
        if (d.tem(" mach", " luz", " light", " imensur", " immeasur", " inmensur", " normal", " ftl")) return true;
        return acharFaixa(" " + d.texto() + " ") >= 0;
    }

    private static int acharFaixa(String t) {
        for (String[] n : NOMES_ORDENADOS) {
            if (t.contains(" " + n[0] + " ")) return Integer.parseInt(n[1]);
        }
        return -1;
    }

    public static void comando(ServerPlayer p, Desejos.Pedido d) {
        String t = " " + d.texto() + " ";
        if (!d.ligar() || d.tem(" normal ", " padrao", " default", " original")) {
            definir(p, -1, FINITA, null);
            Desejos.ok(p, "velocidade_normal");
            return;
        }
        if (d.tem(" imensur", " immeasur", " inmensur", " incomensur")) {
            definir(p, Double.POSITIVE_INFINITY, IMENSURAVEL, null);
            anunciar(p);
            return;
        }
        if (d.nivel() >= Numeros.INFINITO || d.tem(" infinit", " infinite")) {
            definir(p, Double.POSITIVE_INFINITY, INFINITA, null);
            anunciar(p);
            return;
        }
        Double v = null;
        String literal = null;
        Double numero = d.valores().isEmpty() ? null : d.valores().get(0);
        Double mach = Numeros.depois(d.texto(), "mach");
        if (mach != null) {
            v = mach * SOM;
        } else if (numero != null && (d.tem(" luz", " light", " c ") )) {
            boolean porcento = d.tem(" cento", " percent", " porciento", " porcentagem");
            v = porcento ? numero / 100.0 * C : numero * C;
        } else if (numero != null && d.tem(" km h ", " kmh", " km por hora", " quilometros por hora", " kilometros por hora",
                " kilometers per hour", " km/h")) {
            v = numero / 3.6;
        } else if (numero != null && d.tem(" mph", " milhas", " miles per hour", " millas")) {
            v = numero * 0.44704;
        } else if (numero != null) {
            v = numero;
            literal = d.literal();
        } else {
            int i = acharFaixa(t);
            if (i >= 0) v = TABELA.get(i).pedido();
        }
        if (v == null) {
            Desejos.erro(p, "velocidade_qual");
            return;
        }
        definir(p, Math.max(0, v), FINITA, literal);
        anunciar(p);
    }

    public static void definir(ServerPlayer p, double v, int nivel, String literal) {
        p.setData(ModAttachments.VELOCIDADE, v);
        p.setData(ModAttachments.VELOCIDADE_NIVEL, nivel);
        p.setData(ModAttachments.VELOCIDADE_TEXTO, literal == null ? "" : literal);
        Poderes.sincronizarCliente(p);
        if (nivel == FINITA && v < 0) {
            AttributeInstance andar = p.getAttribute(Attributes.MOVEMENT_SPEED);
            if (andar != null) andar.setBaseValue(0.1);
            p.getAbilities().setFlyingSpeed(0.05F);
            p.onUpdateAbilities();
            return;
        }
        aplicar(p);
    }

    private static void anunciar(ServerPlayer p) {
        int n = nivel(p);
        double v = p.getData(ModAttachments.VELOCIDADE);
        String t = p.getData(ModAttachments.VELOCIDADE_TEXTO);
        MutableComponent numero = n >= IMENSURAVEL ? Component.literal("—")
                : n == INFINITA ? Component.literal("∞") : Component.literal((t.isEmpty() ? Desejos.formatar(v) : t) + " m/s");
        String extra = n >= INFINITA ? "" : " (" + detalhes(v) + ")";
        Desejos.ok(p, "velocidade_definida", nomeDaFaixa(v, n), numero, extra);
        if (n >= IMENSURAVEL) {
            Desejos.responder(p, Desejos.msg("vel_imensuravel_dica").withStyle(ChatFormatting.LIGHT_PURPLE));
        } else if (n >= INFINITA || v > TETO_NO_JOGO) {
            Desejos.responder(p, Desejos.msg("velocidade_teto", Desejos.formatar(TETO_NO_JOGO / 20.0)).withStyle(ChatFormatting.GRAY));
        }
    }

    /**
     * Velocidade imensurável: cada toque no W, A, S ou D é um salto instantâneo de 24 blocos para aquele lado
     * (segurando, os saltos se repetem; funciona até com o tempo parado). frente/lado: -1, 0 ou 1.
     */
    public static void piscar(ServerPlayer p, int frente, int lado) {
        if (nivel(p) < IMENSURAVEL || (frente == 0 && lado == 0)) return;
        long agora = System.currentTimeMillis(); // o relógio real: com o tempo parado o do jogo não anda
        Long ultimo = ULTIMO_SALTO.get(p.getUUID());
        if (ultimo != null && agora - ultimo < 90) return;
        ULTIMO_SALTO.put(p.getUUID(), agora);
        float yaw = p.getYRot() * ((float) Math.PI / 180F);
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);   // para onde você olha
        double lx = Math.cos(yaw), lz = Math.sin(yaw);    // esquerda
        double dx = fx * frente + lx * lado, dz = fz * frente + lz * lado;
        double n = Math.sqrt(dx * dx + dz * dz);
        if (n < 1.0E-4) return;
        dx /= n;
        dz /= n;
        net.minecraft.server.level.ServerLevel nivel = p.serverLevel();
        net.minecraft.world.phys.Vec3 de = p.position();
        double dist = 24;
        net.minecraft.world.phys.Vec3 ate = null;
        // procura um lugar livre no caminho (se tiver parede, para antes; se for chão, sobe por cima)
        for (double d = dist; d >= 2 && ate == null; d -= 1) {
            double x = de.x + dx * d, z = de.z + dz * d;
            for (int sobe = 0; sobe <= 6 && ate == null; sobe++) {
                double y = de.y + sobe;
                net.minecraft.world.phys.AABB caixa = p.getBoundingBox().move(x - de.x, y - de.y, z - de.z);
                if (nivel.noCollision(p, caixa)) ate = new net.minecraft.world.phys.Vec3(x, y, z);
            }
        }
        if (ate == null) return;
        nivel.sendParticles(net.minecraft.core.particles.ParticleTypes.REVERSE_PORTAL, de.x, de.y + 1, de.z, 25, 0.3, 0.6, 0.3, 0.05);
        p.teleportTo(ate.x, ate.y, ate.z);
        p.resetFallDistance();
        nivel.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD, ate.x, ate.y + 1, ate.z, 15, 0.3, 0.6, 0.3, 0.02);
        nivel.playSound(null, ate.x, ate.y, ate.z, net.minecraft.sounds.SoundEvents.ENDERMAN_TELEPORT,
                net.minecraft.sounds.SoundSource.PLAYERS, 0.4F, 1.8F);
    }

    private static final java.util.Map<java.util.UUID, Long> ULTIMO_SALTO = new java.util.HashMap<>();

    /** Coloca a velocidade no andar (atributo) e no voar (habilidade). */
    public static void aplicar(ServerPlayer p) {
        int n = nivel(p);
        double v = p.getData(ModAttachments.VELOCIDADE);
        AttributeInstance andar = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (n == FINITA && v < 0) return; // normal: não mexe (o "voar rápido" continua valendo)
        double noJogo = n >= INFINITA ? TETO_NO_JOGO : Math.min(v, TETO_NO_JOGO);
        double porTick = noJogo / 20.0;
        // imensurável: no chão você não "corre", você salta de ponto em ponto (cada toque no W/A/S/D)
        if (andar != null) andar.setBaseValue(n >= IMENSURAVEL ? 0.1 : porTick / 2.159);
        p.getAbilities().setFlyingSpeed((float) (porTick / 10.9));
        p.onUpdateAbilities();
    }
}
