package com.onipotencia;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;

/**
 * Números do jeito que o jogador pediu.
 *
 * Níveis:
 *  0 = finito (literal: 2000000000000000 é 2000000000000000, 1e1000 é 1e1000)
 *  1 = infinito (∞): atravessa armadura, totem, resistência finita e o modo criativo
 *  2 = transfinito (ℵ): maior que o infinito; se algo segurar o dano ou a morte, a morte acontece mesmo assim
 *  3 = Infinito Absoluto (Ω): não é dano, é apagar: vida zerada direto no código, morte forçada e remoção
 */
public final class Numeros {
    public static final int FINITO = 0, INFINITO = 1, TRANSFINITO = 2, ABSOLUTO = 3;

    private Numeros() {}

    private static final String[] TRANSFINITOS = {
            " transfinit", " aleph", " alefe", " alef ", " omega", "alem do infinito", "alem de infinito",
            "mais que infinito", "mais que o infinito", "maior que infinito", "maior que o infinito",
            "acima do infinito", "alem do infinito", "pos infinito", "beyond infinity", "more than infinity",
            "greater than infinity", "above infinity", "bigger than infinity", "mas que infinito",
            "mas que el infinito", "mas alla del infinito", "mayor que el infinito", "mayor que infinito"};

    /** Nível de um pedido (texto normalizado + os números que ele tem). */
    public static int nivel(String texto, List<Double> valores) {
        String t = " " + texto + " ";
        if (t.contains("absolut")) return ABSOLUTO;
        for (String s : TRANSFINITOS) if (t.contains(s)) return TRANSFINITO;
        for (Double v : valores) if (v != null && v == Double.POSITIVE_INFINITY) return INFINITO;
        return FINITO;
    }

    /** Nível de uma palavra solta ("transfinito", "absoluto", "infinito"...). 0 = não é. */
    public static int nivelDaPalavra(String w) {
        if (w == null) return 0;
        if (w.startsWith("absolut")) return ABSOLUTO;
        if (w.startsWith("transfinit") || w.equals("aleph") || w.equals("alefe") || w.equals("alef") || w.equals("omega")) return TRANSFINITO;
        Double v = Desejos.valor(w);
        return v != null && v == Double.POSITIVE_INFINITY ? INFINITO : 0;
    }

    /** Como o número aparece: Infinito Absoluto, Transfinito, ∞ ou o número literal. */
    public static MutableComponent mostrar(double valor, int nivel, String literal) {
        if (nivel >= ABSOLUTO) return Desejos.msg("num_absoluto").withStyle(ChatFormatting.LIGHT_PURPLE);
        if (nivel == TRANSFINITO) return Desejos.msg("num_transfinito").withStyle(ChatFormatting.DARK_PURPLE);
        if (nivel == INFINITO || valor == Double.POSITIVE_INFINITY) return Component.literal("∞");
        if (literal != null && !literal.isEmpty()) return Component.literal(literal);
        return Component.literal(Desejos.formatar(valor));
    }

    /**
     * O número que vem logo depois de uma palavra: depois("dilúvio raio 300 altura 40", "raio") = 300.
     * As chaves valem pelo começo da palavra ("alt" pega altura/alto). null se não tiver.
     */
    public static Double depois(String texto, String... chaves) {
        String[] w = texto.split(" ");
        for (int i = 0; i < w.length; i++) {
            for (String c : chaves) {
                if (!w[i].startsWith(c)) continue;
                for (int j = i + 1; j < Math.min(w.length, i + 4); j++) {
                    Double v = Desejos.valor(w[j]);
                    if (v != null) return v;
                }
            }
        }
        return null;
    }

    // =====================================================================
    // Contas exatas (quando cabem) com o texto
    // =====================================================================

    /** Até 60 dígitos o número aparece inteiro; acima disso, em notação 1.5e400 (sem arredondar a mantissa). */
    public static String bonito(BigDecimal b) {
        if (b.signum() == 0) return "0";
        BigDecimal a = b.stripTrailingZeros();
        String sinal = a.signum() < 0 ? "-" : "";
        a = a.abs();
        int inteiros = a.precision() - a.scale();
        if (inteiros <= 60 && a.scale() <= 10) {
            return sinal + a.toPlainString();
        }
        String digitos = a.unscaledValue().toString();
        String mantissa = digitos.length() > 1 ? digitos.charAt(0) + "." + digitos.substring(1) : digitos;
        return sinal + mantissa + "e" + (inteiros - 1);
    }

    private static BigDecimal exato(String s) {
        if (s == null || s.contains("^") || s.contains("∞") || s.contains("×")) return null;
        try {
            BigDecimal b = new BigDecimal(s);
            // expoentes absurdos ficam como texto (não vale a pena montar um número de bilhões de dígitos)
            if (Math.abs((long) b.precision() - b.scale()) > 100000) return null;
            return b;
        } catch (NumberFormatException | ArithmeticException e) {
            return null;
        }
    }

    /** "2" × "1000000" = "2000000". */
    public static String vezes(String a, String b) {
        if ("∞".equals(a) || "∞".equals(b)) return "∞";
        BigDecimal x = exato(a), y = exato(b);
        if (x != null && y != null) return bonito(x.multiply(y));
        return a + "×" + b;
    }

    /** "10" elevado a "100" = "1e100" (exato quando dá); senão fica "base^expoente". */
    public static String potencia(String base, String expoente) {
        if ("∞".equals(base) || "∞".equals(expoente)) return "∞";
        BigDecimal b = exato(base), e = exato(expoente);
        if (b != null && e != null) {
            try {
                BigInteger n = e.toBigIntegerExact();
                if (n.signum() >= 0 && n.compareTo(BigInteger.valueOf(5000)) <= 0) {
                    BigDecimal r = b.pow(n.intValue());
                    if (r.precision() <= 20000) return bonito(r);
                }
            } catch (ArithmeticException ignored) {
                // expoente com casas decimais: fica como texto
            }
        }
        return base + "^" + expoente;
    }
}
