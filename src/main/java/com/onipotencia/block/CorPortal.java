package com.onipotencia.block;

import net.minecraft.util.StringRepresentable;

/** Cores do portal onipotente (a textura é tingida com essa cor). */
public enum CorPortal implements StringRepresentable {
    ROXO("roxo", 0xA040FF),
    AZUL("azul", 0x3080FF),
    CIANO("ciano", 0x30E8FF),
    VERDE("verde", 0x40FF70),
    DOURADO("dourado", 0xFFC830),
    LARANJA("laranja", 0xFF8A20),
    VERMELHO("vermelho", 0xFF3030),
    ROSA("rosa", 0xFF60D0),
    BRANCO("branco", 0xF4F4FF),
    PRETO("preto", 0x30283C);

    private final String nome;
    private final int rgb;

    CorPortal(String nome, int rgb) {
        this.nome = nome;
        this.rgb = rgb;
    }

    public int rgb() {
        return rgb;
    }

    @Override
    public String getSerializedName() {
        return nome;
    }

    /** Cor citada no texto (português, inglês ou espanhol), ou null. */
    public static CorPortal doTexto(String textoNormalizado) {
        String t = " " + textoNormalizado + " ";
        String[][] palavras = {
                {"ROXO", " roxo", " roxa", " purple", " violet", " morado", " morada", " violeta", " lilas", " lila "},
                {"AZUL", " azul", " blue"},
                {"CIANO", " ciano", " cyan", " cian ", " turquesa", " turquoise"},
                {"VERDE", " verde", " green"},
                {"DOURADO", " dourad", " ouro ", " gold", " amarelo", " amarela", " yellow", " dorado", " amarillo"},
                {"LARANJA", " laranja", " orange", " naranja"},
                {"VERMELHO", " vermelh", " red ", " rojo", " roja"},
                {"ROSA", " rosa ", " pink", " rosado"},
                {"BRANCO", " branco", " branca", " white", " blanco", " blanca"},
                {"PRETO", " preto", " preta", " black", " negro", " negra", " sombrio", " escuro"}};
        for (String[] linha : palavras) {
            for (int i = 1; i < linha.length; i++) if (t.contains(linha[i])) return valueOf(linha[0]);
        }
        return null;
    }
}
