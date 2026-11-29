package com.onipotencia.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;

/**
 * Tipos de desenho próprios (só cor, sem textura):
 * BRILHO = luz somada (fogo, disco de acreção), sem esconder nada atrás;
 * ESCURO = sombra transparente (a luz sendo engolida);
 * SOLIDO = cor sólida que esconde o que está atrás (o horizonte de eventos, o corpo da estrela).
 */
public final class TiposDesenho extends RenderType {
    private TiposDesenho(String nome, VertexFormat formato, VertexFormat.Mode modo, int tamanho, boolean a, boolean b,
                         Runnable antes, Runnable depois) {
        super(nome, formato, modo, tamanho, a, b, antes, depois);
    }

    public static final RenderType BRILHO = create("onipotencia_brilho", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 262144, false, true,
            CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));

    public static final RenderType ESCURO = create("onipotencia_escuro", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 65536, false, true,
            CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));

    public static final RenderType SOLIDO = create("onipotencia_solido", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 262144, false, false,
            CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(NO_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_DEPTH_WRITE)
                    .createCompositeState(false));
}
