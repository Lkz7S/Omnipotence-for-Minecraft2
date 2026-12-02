#version 150

// Lente gravitacional do buraco negro da Onipotência.
// Cada pixel em volta do buraco negro mostra o que está "um pouco mais para dentro" (a luz faz a curva):
// a sombra parece maior, o fundo se curva em volta dela, o disco dobra na borda e o espaço gira (arrasto),
// com as cores separando um pouco na beirada (a realidade "rasgando").

uniform sampler2D DiffuseSampler;
uniform vec2 OutSize;
uniform float CentroX;
uniform float CentroY;
uniform float Raio;
uniform float Forca;
uniform float Tempo;

in vec2 texCoord;

out vec4 fragColor;

vec2 lente(vec2 d, float r, float e, float aspecto, vec2 c) {
    // imagem principal de uma lente gravitacional: beta = theta - e^2 / theta
    vec2 fonte = d * (1.0 - (e * e) / (r * r));
    // arrasto do espaço-tempo: gira, mas só fora da sombra aparente
    float sombra = (Raio + sqrt(Raio * Raio + 4.0 * e * e)) * 0.5;
    float q = clamp((r - sombra) / (sombra * 0.6), 0.0, 1.0);
    q = q * q * (3.0 - 2.0 * q);
    float giro = Forca * 0.9 * (e / r) * (e / r) * q;
    float s = sin(giro);
    float co = cos(giro);
    fonte = vec2(fonte.x * co - fonte.y * s, fonte.x * s + fonte.y * co);
    // longe do buraco o efeito some suavemente
    float alcance = Raio * 18.0;
    float m = clamp(1.0 - (r - Raio) / (alcance - Raio), 0.0, 1.0);
    m = m * m * (3.0 - 2.0 * m);
    vec2 dFinal = mix(d, fonte, m);
    return c + dFinal / vec2(aspecto, 1.0);
}

// 1 dentro da tela, caindo a 0 na borda: o que viria de fora da tela não é esticado (antes a borda virava listras)
float naTela(vec2 uv) {
    vec2 b = min(uv, vec2(1.0) - uv);
    return smoothstep(0.0, 0.03, min(b.x, b.y));
}

void main() {
    vec4 original = texture(DiffuseSampler, texCoord);
    if (Forca <= 0.0 || Raio <= 0.0) {
        fragColor = original;
        return;
    }
    float aspecto = OutSize.x / OutSize.y;
    vec2 c = vec2(CentroX, CentroY);
    vec2 d = (texCoord - c) * vec2(aspecto, 1.0);
    float r = length(d);
    if (r < Raio) {
        // dentro da sombra desenhada: fica o que foi desenhado (o preto e o disco passando na frente)
        fragColor = original;
        return;
    }
    float e = Raio * (0.85 + 0.15 * Forca);
    vec2 ur = lente(d, r, e, aspecto, c);
    vec2 ug = lente(d, r, e * 1.015, aspecto, c);
    vec2 ub = lente(d, r, e * 1.03, aspecto, c);
    float cr = texture(DiffuseSampler, clamp(ur, vec2(0.001), vec2(0.999))).r;
    float cg = texture(DiffuseSampler, clamp(ug, vec2(0.001), vec2(0.999))).g;
    float cb = texture(DiffuseSampler, clamp(ub, vec2(0.001), vec2(0.999))).b;
    vec3 cor = mix(original.rgb, vec3(cr, cg, cb), naTela(ur) * naTela(ub));
    // ondulação fraquinha do espaço-tempo em volta
    float onda = sin(r * 40.0 / max(Raio, 0.001) - Tempo * 4.0) * 0.5 + 0.5;
    cor *= 1.0 - 0.06 * Forca * onda * smoothstep(Raio * 8.0, Raio * 2.0, r);
    fragColor = vec4(cor, 1.0);
}
