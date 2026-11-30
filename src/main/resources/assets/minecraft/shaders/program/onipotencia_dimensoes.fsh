#version 150

// As dimensões espaciais de cima, na tela:
//  Camada (4D/5D): o mundo um pouco transparente e frio, com a borda "vazando" para a fatia vizinha.
//  Giro (6D): a imagem torce em volta do centro, como se girasse num círculo minúsculo.
//  Mergulho (7D): a imagem dobra para dentro (uma esfera em cada ponto).
//  Superposicao (9D): várias imagens do mesmo mundo ao mesmo tempo, separando as cores.
//  Axioma (10D): as leis mudaram — o mundo puxa para o vermelho, com "linhas de regra" passando.
//  Fora (11D): o mundo visto de fora — claro, quase sem cor, com a grade de um arquivo aberto.
//  Pausa (11D): a existência parada — tudo cinza-azulado e imóvel.

uniform sampler2D DiffuseSampler;
uniform vec2 OutSize;
uniform float Camada;
uniform float Giro;
uniform float Mergulho;
uniform float Superposicao;
uniform float Tempo;
uniform float Axioma;
uniform float Fora;
uniform float Pausa;

in vec2 texCoord;

out vec4 fragColor;

vec3 amostra(vec2 uv) {
    return texture(DiffuseSampler, clamp(uv, 0.001, 0.999)).rgb;
}

void main() {
    vec2 uv = texCoord;
    vec2 c = uv - 0.5;
    float aspecto = OutSize.x / max(OutSize.y, 1.0);
    vec2 ca = vec2(c.x * aspecto, c.y);
    float r = length(ca);

    // 6D: torção (mais forte longe do centro, o meio fica nítido)
    float ang = Giro * 1.6 * smoothstep(0.05, 0.75, r) * sin(Tempo * 0.7 + r * 6.0);
    float s = sin(ang), co = cos(ang);
    ca = vec2(ca.x * co - ca.y * s, ca.x * s + ca.y * co);

    // 7D: dobra para dentro (barril pulsando)
    float dobra = 1.0 - Mergulho * 0.22 * (1.0 - r) * (0.75 + 0.25 * sin(Tempo * 2.2));
    ca *= dobra;

    vec2 base = vec2(ca.x / aspecto, ca.y) + 0.5;
    vec3 cor = amostra(base);

    // 9D: várias versões do mundo, deslocadas e com as cores separadas
    if (Superposicao > 0.001) {
        vec2 d1 = vec2(cos(Tempo * 0.9), sin(Tempo * 1.1)) * 0.012 * Superposicao;
        vec2 d2 = vec2(cos(Tempo * 1.3 + 2.1), sin(Tempo * 0.8 + 1.3)) * 0.018 * Superposicao;
        vec3 a = vec3(amostra(base + d1).r, amostra(base - d1).g, amostra(base + d2).b);
        vec3 b = amostra(base - d2);
        cor = mix(cor, (cor + a + b) / 3.0, 0.55 * Superposicao);
    }

    // 4D/5D: um pouco transparente (mistura com um "vazio" frio), mais nas bordas
    if (Camada > 0.001) {
        float borda = smoothstep(0.25, 0.85, r);
        vec3 vazio = vec3(0.55, 0.75, 0.95);
        float lum = dot(cor, vec3(0.299, 0.587, 0.114));
        vec3 fria = mix(vec3(lum), cor, 0.65) * vec3(0.9, 1.0, 1.1);
        cor = mix(cor, fria, Camada);
        cor = mix(cor, vazio, Camada * 0.25 * (0.35 + borda));
        // a fatia vizinha "vaza" pela borda
        vec2 eco = base + normalize(ca + 0.0001) * 0.02 * Camada;
        cor = mix(cor, amostra(eco), 0.2 * Camada * borda);
    }

    // 10D: as leis mudaram
    if (Axioma > 0.001) {
        float lum = dot(cor, vec3(0.299, 0.587, 0.114));
        vec3 rubro = vec3(lum * 1.3, lum * 0.32, lum * 0.38);
        cor = mix(cor, rubro, 0.38 * Axioma);
        float linha = smoothstep(0.992, 1.0, sin((uv.y * 1.7 + uv.x * 0.3 + Tempo * 0.04) * 140.0));
        cor += vec3(0.55, 0.06, 0.06) * linha * 0.22 * Axioma;
    }

    // vinheta suave enquanto algo dimensional acontece
    float forca = max(max(Giro, Mergulho), max(max(Camada, Axioma) * 0.6, Superposicao * 0.6));
    cor *= 1.0 - forca * 0.35 * smoothstep(0.45, 1.0, r);

    // 11D: de fora do mundo
    if (Fora > 0.001) {
        float lum = dot(cor, vec3(0.299, 0.587, 0.114));
        cor = mix(cor, vec3(lum) * 1.1 + 0.1, 0.55 * Fora);
        vec2 cel = fract(uv * OutSize / 48.0);
        float grade = max(step(cel.x, 0.03), step(cel.y, 0.03));
        cor = mix(cor, vec3(1.0), grade * 0.07 * Fora);
        cor = mix(cor, vec3(1.0), Fora * 0.35 * smoothstep(0.4, 1.0, r));
    }

    // existência pausada
    if (Pausa > 0.001) {
        float lum = dot(cor, vec3(0.299, 0.587, 0.114));
        cor = mix(cor, vec3(lum) * vec3(0.88, 0.94, 1.06), 0.8 * Pausa);
    }

    fragColor = vec4(cor, 1.0);
}
