#version 150

// A presença de Azathoth na tela: a imagem ondula devagar (a realidade respirando), as cores se separam,
// o espaço em volta dele incha e encolhe, a luz dele se soma à tela e as bordas escurecem num violeta que pulsa.

uniform sampler2D DiffuseSampler;
uniform vec2 OutSize;
uniform float Forca;
uniform float Tempo;
uniform float CentroX;
uniform float CentroY;
uniform float RaioTela;
uniform float NaTela;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    float aspecto = OutSize.x / OutSize.y;
    vec2 uv = texCoord;
    vec2 meio = uv - 0.5;
    float respira = 0.5 + 0.5 * sin(Tempo * 0.55);

    vec2 onda = vec2(sin(uv.y * 18.0 + Tempo * 0.9) + 0.4 * sin(uv.y * 41.0 - Tempo * 1.7),
                     cos(uv.x * 15.0 - Tempo * 0.7) + 0.4 * cos(uv.x * 37.0 + Tempo * 1.3));

    vec2 c = vec2(CentroX, CentroY);
    vec2 dc = (uv - c) * vec2(aspecto, 1.0);
    float r = length(dc);
    float raio = max(RaioTela, 0.02);
    float perto = NaTela * clamp(1.0 - (r - raio) / (raio * 2.5), 0.0, 1.0);
    float intensidade = Forca * (0.6 + 0.4 * respira) + perto * 0.5;

    vec2 desloc = onda * 0.0035 * intensidade;
    if (r > 0.0001) {
        desloc += (dc / r) / vec2(aspecto, 1.0) * perto * 0.012 * sin(Tempo * 0.6 + r * 20.0);
    }
    vec2 base = clamp(uv + desloc, vec2(0.001), vec2(0.999));

    vec2 separa = meio * 0.012 * intensidade + desloc * 0.5;
    float cr = texture(DiffuseSampler, clamp(base + separa, vec2(0.001), vec2(0.999))).r;
    float cg = texture(DiffuseSampler, base).g;
    float cb = texture(DiffuseSampler, clamp(base - separa, vec2(0.001), vec2(0.999))).b;
    vec3 cor = vec3(cr, cg, cb);

    float luz = NaTela * exp(-max(r - raio * 0.8, 0.0) / (raio * 0.9)) * 0.22 * (0.7 + 0.3 * respira);
    cor += vec3(0.85, 0.35, 1.0) * luz;

    float borda = smoothstep(0.35, 0.95, length(meio * vec2(aspecto, 1.0)));
    cor = mix(cor, cor * vec3(0.45, 0.25, 0.55), borda * Forca * (0.5 + 0.5 * respira));

    fragColor = vec4(cor, 1.0);
}
