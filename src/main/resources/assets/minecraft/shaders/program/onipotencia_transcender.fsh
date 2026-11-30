#version 150

// Transcendência da Onipotência: a realidade em volta de quem transcendeu respira e se separa nas bordas.
// Ondas lentas na imagem, cores abrindo (aberração cromática) para fora do centro e uma vinheta
// roxa/dourada pulsando. Forca vai de 0 (nada) a 1 (logo depois de transcender algo novo).

uniform sampler2D DiffuseSampler;
uniform vec2 OutSize;
uniform float Forca;
uniform float Tempo;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec2 uv = texCoord;
    vec2 c = uv - 0.5;
    float r = length(c);
    vec2 dir = r > 0.0001 ? c / r : vec2(0.0);

    // a realidade respirando: ondas lentas, mais fortes longe do centro (o meio da tela fica limpo)
    float borda = smoothstep(0.12, 0.75, r);
    float onda = sin(uv.y * 16.0 + Tempo * 1.6) * cos(uv.x * 12.0 - Tempo * 1.2);
    float onda2 = sin((uv.x + uv.y) * 22.0 - Tempo * 2.3);
    vec2 desloc = vec2(onda, onda2) * 0.004 * Forca * borda;

    // as cores se separam para fora
    float ab = 0.012 * Forca * borda * (0.75 + 0.25 * sin(Tempo * 3.0));
    float vr = texture(DiffuseSampler, clamp(uv + desloc + dir * ab, 0.0, 1.0)).r;
    float vg = texture(DiffuseSampler, clamp(uv + desloc, 0.0, 1.0)).g;
    float vb = texture(DiffuseSampler, clamp(uv + desloc - dir * ab, 0.0, 1.0)).b;
    vec3 cor = vec3(vr, vg, vb);

    // vinheta roxa com brilho dourado pulsando
    float pulso = 0.5 + 0.5 * sin(Tempo * 1.8);
    vec3 tinta = mix(vec3(0.50, 0.20, 0.95), vec3(1.00, 0.82, 0.35), pulso * 0.4);
    float v = smoothstep(0.38, 0.9, r);
    cor = mix(cor, cor * 0.55 + tinta * 0.45, v * 0.6 * Forca);

    // linhas finas de luz atravessando a borda (como fendas na realidade)
    float fenda = smoothstep(0.985, 1.0, sin(atan(c.y, c.x) * 9.0 + Tempo * 0.7)) * v * Forca;
    cor += tinta * fenda * 0.5;

    fragColor = vec4(cor, 1.0);
}
