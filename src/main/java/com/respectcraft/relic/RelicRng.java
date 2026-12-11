package com.respectcraft.relic;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.UUID;

/**
 * Geracao de copias e rolagens (Etapa 4.14). Puro e deterministico a partir das sementes; quem chama com uma semente
 * nova e SO o servidor ({@code RelicAcquisition}), uma vez, quando a copia nasce. Gerador: {@link SplittableRandom}
 * (modulo java.base; nunca {@code RandomGenerator.of(...)} com algoritmo nomeado, ver CLAUDE.md, roleta).
 *
 * <p>Cada stat tem um stream proprio derivado de {@code seed + id do stat}: acrescentar um stat numa versao nova da
 * definicao nao muda as rolagens dos stats que ja existiam. Grupos de correlacao usam um stream do grupo.
 */
public final class RelicRng {
    private RelicRng() {}

    /** Fonte de sementes do servidor (uma nova por chamada; sem estado estatico). */
    public static SplittableRandom newSource() { return new SplittableRandom(); }

    /** Copia nova: identidade, origem, sementes e rolagens (tudo independente). */
    public static RelicInstance generate(RelicDefinition def, SplittableRandom source, RelicInstance.Acquisition acquired) {
        UUID id = new UUID(source.nextLong(), source.nextLong());
        long seed = source.nextLong();
        long cosmetic = source.nextLong();
        String origin = def.origin().generate(new SplittableRandom(source.nextLong()));
        return new RelicInstance(id, def.id(), def.version(), origin, seed, cosmetic, rollAll(def, seed), 0, Map.of(), acquired, 0);
    }

    public static Map<String, RelicInstance.Roll> rollAll(RelicDefinition def, long seed) {
        Map<String, RelicInstance.Roll> rolls = new LinkedHashMap<>();
        Map<String, Double> groups = new HashMap<>();
        for (RelicStatDef stat : def.stats()) rolls.put(stat.id(), roll(stat, seed, groups));
        return rolls;
    }

    /** Rolagem de um stat (mesma semente = mesmo resultado). */
    public static RelicInstance.Roll roll(RelicStatDef stat, long seed, Map<String, Double> groups) {
        if (stat.fixed()) return new RelicInstance.Roll(1.0, stat.min());
        double q = stat.distribution().sample(new SplittableRandom(mix(seed, "stat:" + stat.id())));
        if (stat.group().isPresent() && stat.correlation() > 0) {
            String g = stat.group().get();
            double shared = groups.computeIfAbsent(g, k -> stat.distribution().sample(new SplittableRandom(mix(seed, "group:" + k))));
            q = q + (shared - q) * stat.correlation();
        }
        double value = stat.valueOf(q);
        return new RelicInstance.Roll(stat.qualityOf(value), value);
    }

    /** Mistura estavel (String.hashCode e especificado; o resto e o finalizador do SplitMix64). */
    public static long mix(long seed, String salt) {
        long z = seed ^ (0x9E3779B97F4A7C15L * (salt.hashCode() + 0x632BE59BD9B4E019L));
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
