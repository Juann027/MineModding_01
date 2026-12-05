package com.respectcraft.scaling;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Memoria das avaliacoes (Etapa 4.16.2). Como a avaliacao e pura sobre {@code (dono, atributos, condicoes)}, o
 * resultado so muda quando a ficha ou as condicoes mudam: o servidor nao recalcula nada por tick nem por golpe
 * repetido. Nao guarda estado de mundo (so resultados de funcoes puras); limpa ao parar o servidor e quando passa de
 * {@link #MAX_ENTRIES}.
 */
public final class ScalingCache {
    public static final int MAX_ENTRIES = 4096;
    private record Key(String owner, SkillScaling scaling, ScalingContext context) {}
    private static final Map<Key, ScaledValues> CACHE = new ConcurrentHashMap<>();
    private static volatile long hits, misses;

    private ScalingCache() {}

    /** Valores de {@code scaling} (identificado por {@code owner}) para o contexto, memorizados. */
    public static ScaledValues values(String owner, SkillScaling scaling, ScalingContext ctx) {
        if (scaling == null || scaling.isEmpty()) return ScaledValues.EMPTY;
        Key key = new Key(owner, scaling, ctx);
        ScaledValues cached = CACHE.get(key);
        if (cached != null) {
            hits++;
            return cached;
        }
        misses++;
        ScaledValues computed = scaling.evaluate(ctx);
        if (CACHE.size() >= MAX_ENTRIES) CACHE.clear();
        CACHE.put(key, computed);
        return computed;
    }

    public static void clear() { CACHE.clear(); }

    public static int size() { return CACHE.size(); }

    public static long hits() { return hits; }

    public static long misses() { return misses; }
}
