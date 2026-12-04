package com.respectcraft.scaling;

import com.respectcraft.profile.CharacterAttribute;
import com.respectcraft.profile.CharacterProfile;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.resources.ResourceLocation;

/**
 * O que uma avaliacao de escala le (Etapa 4.16.2): os valores dos atributos do personagem (os mesmos da ficha,
 * {@link CharacterProfile#attribute}, sem sistema paralelo) e as condicoes ativas no momento (flags, ex.: "alvo e
 * aliado"). Imutavel e com igualdade por valor: e a chave do {@link ScalingCache}.
 *
 * <p>Ler so a ficha (e nunca atributos vanilla ja modificados nem outros valores escalados) e o que impede modificador
 * recursivo: uma escala nunca alimenta outra.
 *
 * @param attributes um valor por {@link CharacterAttribute}, na ordem do enum, limitado a {@code [0, MAX_INPUT]}
 * @param flags      condicoes ativas (ids de {@link ScalingConditions} ou de addons), ordenadas
 */
public record ScalingContext(List<Integer> attributes, Set<ResourceLocation> flags) {
    /** Teto de seguranca para valores de atributo vindos de addons/edicao de save. */
    public static final int MAX_INPUT = 1000;
    public static final ScalingContext EMPTY = new ScalingContext(List.of(), Set.of());

    public ScalingContext {
        List<Integer> values = new ArrayList<>(CharacterAttribute.values().length);
        for (int i = 0; i < CharacterAttribute.values().length; i++) {
            int v = attributes != null && i < attributes.size() && attributes.get(i) != null ? attributes.get(i) : 0;
            values.add(Math.max(0, Math.min(MAX_INPUT, v)));
        }
        attributes = List.copyOf(values);
        flags = flags == null || flags.isEmpty() ? Set.of() : java.util.Collections.unmodifiableSet(new TreeSet<>(flags));
    }

    /** Atributos da ficha, sem condicoes. Ficha sem nascimento = todos 0 (nenhum bonus). */
    public static ScalingContext of(CharacterProfile profile) {
        if (profile == null || !profile.born()) return EMPTY;
        return new ScalingContext(profile.attributes(), Set.of());
    }

    /** Contexto com estes valores (testes e addons). */
    public static ScalingContext of(int... values) {
        List<Integer> list = new ArrayList<>();
        for (int v : values) list.add(v);
        return new ScalingContext(list, Set.of());
    }

    public int attribute(CharacterAttribute attribute) { return attributes.get(attribute.ordinal()); }

    public boolean has(ResourceLocation flag) { return flags.contains(flag); }

    /** Copia com estas condicoes a mais. */
    public ScalingContext with(Collection<ResourceLocation> more) {
        if (more == null || more.isEmpty()) return this;
        Set<ResourceLocation> all = new TreeSet<>(flags);
        all.addAll(more);
        return new ScalingContext(attributes, all);
    }

    public ScalingContext with(ResourceLocation... more) { return with(List.of(more)); }

    /** Copia so com estas condicoes (mesmos atributos: snapshot da ativacao + condicao do alvo). */
    public ScalingContext withOnly(Collection<ResourceLocation> only) { return new ScalingContext(attributes, Set.copyOf(only)); }
}
