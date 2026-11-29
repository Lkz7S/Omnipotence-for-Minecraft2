package com.onipotencia;

import com.onipotencia.entity.Estrela;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;

/**
 * "supernova": cria uma estrela gigante no céu, ela incha, colapsa e explode (2500 de dano em quem a onda pegar).
 * "crie uma estrela": só a estrela, brilhando ("exploda a estrela" depois faz a supernova).
 * Números: "supernova 100" (raio da estrela), "supernova área 800" (até onde a onda vai), "supernova dano 9999".
 */
public final class Supernovas {
    private Supernovas() {}

    public static void comando(ServerPlayer p, Desejos.Pedido d) {
        ServerLevel nivel = p.serverLevel();
        List<? extends Estrela> estrelas = nivel.getEntities(ModEntities.ESTRELA.get(), e -> e.distanceToSqr(p) < 2048.0 * 2048.0);

        if (!d.ligar() || d.tem(" apag", " remov", " sumir", " some ", " delete", " erase", " borra")) {
            for (Estrela e : estrelas) e.discard();
            if (estrelas.isEmpty()) Desejos.erro(p, "estrela_nenhuma");
            else Desejos.ok(p, "estrela_sumiu", estrelas.size());
            return;
        }

        boolean explodir = d.tem(" supernova", " hipernova", " hypernova", " explod", " explos", " explot");
        Double raio = Numeros.depois(d.texto(), "tamanho", "raio", "size", "radius", "tamano", "radio");
        Double area = Numeros.depois(d.texto(), "area", "explosao", "alcance", "explosion", "onda", "wave", "reach");
        Double dano = Numeros.depois(d.texto(), "dano", "damage", "dano de");
        for (Double v : d.valores()) {
            if (v.equals(raio) || v.equals(area) || v.equals(dano)) continue;
            if (raio == null) raio = v;
            else if (area == null) area = v;
        }

        // já tem uma estrela: "exploda a estrela" / "supernova" faz ela explodir
        if (explodir && !estrelas.isEmpty() && raio == null) {
            Estrela e = estrelas.stream().min(Comparator.comparingDouble(x -> x.distanceToSqr(p))).get();
            if (e.fase() < Estrela.INSTAVEL) {
                e.explodir(area != null ? area : -1, dano != null ? dano.floatValue() : null);
                Desejos.ok(p, "estrela_explodindo", Desejos.formatar(e.explosao()));
                return;
            }
        }

        double r = raio != null ? raio : (d.tem(" gigante", " giant", " enorme", " huge", " hiper", " hyper") ? 110 : 64);
        if (r > 400) Desejos.responder(p, Desejos.msg("estrela_limite", 400).withStyle(ChatFormatting.GRAY));
        r = Math.max(2, Math.min(r, 400));
        double a = area != null ? area : r * 5.0;
        float danoFinal = dano != null ? (float) Math.min(dano, Float.MAX_VALUE) : 2500.0F;

        Estrela estrela = ModEntities.ESTRELA.get().create(nivel);
        if (estrela == null) return;
        estrela.configurar(r, a, danoFinal, explodir, p.getUUID());
        Vec3 olhar = p.getViewVector(1.0F);
        Vec3 frente = new Vec3(olhar.x, 0, olhar.z);
        frente = frente.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : frente.normalize();
        double longe = r * 1.6 + 30;
        Vec3 pos = p.position().add(frente.scale(longe)).add(0, r + 25, 0);
        estrela.moveTo(pos.x, pos.y, pos.z, 0, 0);
        nivel.addFreshEntity(estrela);
        nivel.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.AMBIENT, 4.0F, 0.5F);
        if (explodir) Desejos.ok(p, "supernova_vai", Desejos.formatar(r), Desejos.formatar(estrela.explosao()), Desejos.formatar(danoFinal));
        else Desejos.ok(p, "estrela_criada", Desejos.formatar(r));
    }
}
