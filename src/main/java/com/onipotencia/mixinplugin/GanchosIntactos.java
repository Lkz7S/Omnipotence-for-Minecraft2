package com.onipotencia.mixinplugin;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Plugin dos mixins da Onipotência: os ganchos continuam inteiros.
 *
 * O pig2mod (Pig2) entra, na abertura do jogo, nos mixins de todos os outros mods que ainda não foram aplicados e apaga
 * cada método @Inject que mira uma classe do Minecraft (na Onipotência são 66: a vida e a morte, a transcendência, o
 * atravessar paredes, as câmeras...). Ele faz isso no começo da preparação (a configuração dele vem primeiro).
 *
 * A preparação de cada configuração chama getMixins() do plugin dela logo antes de validar os mixins; aqui, nessa hora,
 * cada mixin da Onipotência é comparado com a cópia que o próprio Mixin guardou dele ao ler o arquivo (a "cópia de
 * validação", feita antes de qualquer outro mod mexer), e todo método que sumiu volta. Sem ninguém mexendo, nada muda.
 *
 * Não pode tocar em classes do Minecraft (elas ainda não receberam os mixins): só Mixin, ASM e Java.
 */
public final class GanchosIntactos implements IMixinConfigPlugin {
    private static final Logger LOGGER = LoggerFactory.getLogger("Onipotência");
    private String pacote = "com.onipotencia.mixin.";

    @Override
    public void onLoad(String mixinPackage) {
        if (mixinPackage != null) pacote = mixinPackage.endsWith(".") ? mixinPackage : mixinPackage + ".";
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
        // nada
    }

    @Override
    public List<String> getMixins() {
        try {
            int n = devolver();
            if (n > 0) {
                System.setProperty("onipotencia.ganchosDevolvidos", String.valueOf(n));
                LOGGER.warn("[Onipotência] Outro mod tinha arrancado {} ganchos (@Inject) dos mixins da Onipotência; eles foram devolvidos.", n);
            }
        } catch (Throwable t) {
            LOGGER.debug("[Onipotência] Conferência dos ganchos não rodou: {}", t.toString());
        }
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        // nada
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        // nada
    }

    // ---------------------------------------------------------------------

    /** Devolve os métodos que sumiram dos mixins desta configuração. Retorna quantos voltaram. */
    private int devolver() throws ReflectiveOperationException {
        Object transformador = MixinEnvironment.getCurrentEnvironment().getActiveTransformer();
        if (transformador == null) return 0;
        Object processador = ler(transformador, "processor");
        Object pendentes = ler(processador, "pendingConfigs");
        if (!(pendentes instanceof List<?> configs)) return 0;
        int total = 0;
        for (Object config : new ArrayList<>(configs)) {
            Object pac = ler(config, "mixinPackage");
            if (!(pac instanceof String s) || !s.equals(pacote)) continue;
            Object mixins = ler(config, "mixins");
            if (!(mixins instanceof List<?> lista)) continue;
            for (Object info : lista) {
                try {
                    total += devolverNoMixin(info);
                } catch (Throwable t) {
                    LOGGER.debug("[Onipotência] Mixin {} não conferido: {}", info, t.toString());
                }
            }
        }
        return total;
    }

    private static int devolverNoMixin(Object info) throws ReflectiveOperationException {
        Object estado = ler(info, "pendingState");
        if (estado == null) return 0; // já validado: ninguém mexe mais
        Object o = ler(estado, "classNode");
        Object c = ler(estado, "validationClassNode");
        if (!(o instanceof ClassNode atual) || !(c instanceof ClassNode copia) || atual.methods == null || copia.methods == null) return 0;
        Map<String, MethodNode> existentes = new HashMap<>();
        for (MethodNode m : atual.methods) existentes.put(m.name + m.desc, m);
        if (existentes.size() >= copia.methods.size()) return 0;
        // a mesma ordem do arquivo, com os que faltam copiados de volta
        List<MethodNode> refeita = new ArrayList<>(copia.methods.size());
        int voltaram = 0;
        for (MethodNode m : copia.methods) {
            MethodNode ja = existentes.remove(m.name + m.desc);
            if (ja != null) {
                refeita.add(ja);
                continue;
            }
            MethodNode novo = new MethodNode(Opcodes.ASM9, m.access, m.name, m.desc, m.signature,
                    m.exceptions == null ? null : m.exceptions.toArray(new String[0]));
            m.accept(novo);
            refeita.add(novo);
            voltaram++;
        }
        refeita.addAll(existentes.values()); // (algo que só existe no atual: fica)
        if (voltaram > 0) {
            atual.methods.clear();
            atual.methods.addAll(refeita);
        }
        return voltaram;
    }

    private static Object ler(Object alvo, String nome) throws ReflectiveOperationException {
        for (Class<?> c = alvo.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(nome);
                f.setAccessible(true);
                return f.get(alvo);
            } catch (NoSuchFieldException ignored) {
                // a classe de cima
            }
        }
        throw new NoSuchFieldException(nome);
    }
}
