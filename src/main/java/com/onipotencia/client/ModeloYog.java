package com.onipotencia.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.GZIPInputStream;

/**
 * O modelo 3D do Yog-Sothoth (o kraken.glb do usuário, sem o pedaço de céu e reduzido para 60 mil triângulos pelo MeshLab, preservando a textura).
 *
 * Arquivo assets/onipotencia/modelos/yog_sothoth.bin (gzip): "YOG2", nV, nT, posições (3 floats por vértice, já
 * centradas), peso de movimento (1 byte por vértice: 0 no corpo e na esfera, 255 nas pontas dos tentáculos),
 * triângulos (3 ints) e a UV de cada canto (6 uint16 por triângulo).
 *
 * Os tentáculos do próprio modelo ondulam: cada vértice é empurrado por ondas suaves no espaço (vizinhos andam juntos,
 * então o tentáculo dobra em vez de rasgar); o corpo e a esfera ficam parados.
 */
final class ModeloYog {
    final int nv, nt;
    private final float[] pos, peso, uv;
    private final int[] tri;
    private final float[] px, py, pz;

    private ModeloYog(int nv, int nt, float[] pos, float[] peso, int[] tri, float[] uv) {
        this.nv = nv;
        this.nt = nt;
        this.pos = pos;
        this.peso = peso;
        this.tri = tri;
        this.uv = uv;
        px = new float[nv];
        py = new float[nv];
        pz = new float[nv];
    }

    static ModeloYog ler(InputStream entrada) throws IOException {
        DataInputStream d = new DataInputStream(new BufferedInputStream(new GZIPInputStream(entrada), 1 << 16));
        byte[] m = new byte[4];
        d.readFully(m);
        if (m[0] != 'Y' || m[1] != 'O' || m[2] != 'G' || m[3] != '2') throw new IOException("não é um modelo YOG2");
        int nv = d.readInt(), nt = d.readInt();
        if (nv <= 0 || nt <= 0 || nv > 2_000_000 || nt > 4_000_000) throw new IOException("tamanho estranho: " + nv + "/" + nt);
        float[] pos = new float[nv * 3];
        for (int i = 0; i < pos.length; i++) pos[i] = d.readFloat();
        float[] peso = new float[nv];
        for (int i = 0; i < nv; i++) peso[i] = d.readUnsignedByte() / 255.0F;
        int[] tri = new int[nt * 3];
        for (int i = 0; i < tri.length; i++) {
            int v = d.readInt();
            if (v < 0 || v >= nv) throw new IOException("índice fora: " + v);
            tri[i] = v;
        }
        float[] uv = new float[nt * 6];
        for (int i = 0; i < uv.length; i++) uv[i] = d.readUnsignedShort() / 65535.0F;
        return new ModeloYog(nv, nt, pos, peso, tri, uv);
    }

    /**
     * Desenha no lugar: cada ponto do modelo vira (ox, oy, oz) + ponto * escala (em blocos). O modelo já olha para +Z
     * (para quem chega ao domínio), como na imagem.
     */
    void desenhar(Matrix4f m, VertexConsumer vc, double tempo, float escala, float achatar, float ox, float oy, float oz, int cor) {
        float t = (float) tempo;
        float a = 0.05F; // amplitude da onda (unidades do modelo: ~11 blocos)
        for (int i = 0; i < nv; i++) {
            float x = pos[i * 3], y = pos[i * 3 + 1], z = pos[i * 3 + 2];
            float w = peso[i];
            if (w > 0.0F) {
                float k = w * w * a;
                float dx = k * (float) Math.sin(t * 0.55F + 4.1F * y + 3.3F * z);
                float dy = k * 0.7F * (float) Math.sin(t * 0.47F + 3.7F * x + 2.9F * z + 1.3F);
                float dz = k * (float) Math.sin(t * 0.39F + 3.1F * x + 4.3F * y + 2.6F);
                x += dx;
                y += dy;
                z += dz;
            }
            px[i] = ox + x * escala;
            py[i] = oy + y * escala;
            pz[i] = oz + z * escala * achatar;
        }
        int r = (cor >> 16) & 255, g = (cor >> 8) & 255, b = cor & 255;
        for (int j = 0; j < nt; j++) {
            for (int c = 0; c < 3; c++) {
                int v = tri[j * 3 + c];
                vc.addVertex(m, px[v], py[v], pz[v]).setColor(r, g, b, 255).setUv(uv[j * 6 + c * 2], uv[j * 6 + c * 2 + 1]);
            }
        }
    }
}
