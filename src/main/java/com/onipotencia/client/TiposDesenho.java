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

    /** O shader de posição, textura e cor (o jogo não tem um "shard" pronto para ele). */
    private static final ShaderStateShard TEX_COR_SHADER = new ShaderStateShard(net.minecraft.client.renderer.GameRenderer::getPositionTexColorShader);

    // ---- Com textura (posição, cor, textura): os universos, as estrelas e a galáxia do Yog-Sothoth ----

    private static final java.util.Map<net.minecraft.resources.ResourceLocation, RenderType> TEX_BRILHO = new java.util.HashMap<>();
    private static final java.util.Map<net.minecraft.resources.ResourceLocation, RenderType> TEX_TRANSLUCIDA = new java.util.HashMap<>();

    /** Textura somada à tela (o preto não aparece): estrelas, galáxias. */
    public static RenderType texturaBrilho(net.minecraft.resources.ResourceLocation tex) {
        return TEX_BRILHO.computeIfAbsent(tex, t -> create("onipotencia_textura_brilho_" + t.getPath(), DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS, 65536, false, true,
                CompositeState.builder()
                        .setShaderState(TEX_COR_SHADER)
                        .setTextureState(new TextureStateShard(t, false, false))
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false)));
    }

    private static final java.util.Map<net.minecraft.resources.ResourceLocation, RenderType> TEX_SOLIDA = new java.util.HashMap<>();

    /** Triângulos com textura, sólidos (escondem o que está atrás): o modelo 3D do Yog-Sothoth. */
    public static RenderType texturaSolida(net.minecraft.resources.ResourceLocation tex) {
        return TEX_SOLIDA.computeIfAbsent(tex, t -> create("onipotencia_modelo_" + t.getPath(), DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.TRIANGLES, 262144, false, false,
                CompositeState.builder()
                        .setShaderState(TEX_COR_SHADER)
                        .setTextureState(new TextureStateShard(t, true, true))
                        .setTransparencyState(NO_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_DEPTH_WRITE)
                        .createCompositeState(false)));
    }

    /** Textura com transparência normal (o alfa da imagem): os universos. */
    public static RenderType texturaTranslucida(net.minecraft.resources.ResourceLocation tex) {
        return TEX_TRANSLUCIDA.computeIfAbsent(tex, t -> create("onipotencia_textura_" + t.getPath(), DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS, 65536, false, true,
                CompositeState.builder()
                        .setShaderState(TEX_COR_SHADER)
                        .setTextureState(new TextureStateShard(t, false, false))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false)));
    }
}
