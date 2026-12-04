package com.respectcraft.client.relic;

import com.respectcraft.relic.RelicCosmeticDef;
import com.respectcraft.relic.RelicDefinition;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * Cache visual das aparencias resolvidas (Etapa 4.14): a mesma copia (tipo + semente cosmetica) da sempre a mesma
 * aparencia; o cache so evita recalcular o HSV a cada quadro. Limitado e limpo no logout.
 */
public final class RelicLooks {
    private record Key(ResourceLocation relic, long seed, int quality) {}

    private static final int MAX = 256;
    private static final Map<Key, RelicCosmeticDef.Look> CACHE = new LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, RelicCosmeticDef.Look> eldest) { return size() > MAX; }
    };

    private RelicLooks() {}

    public static synchronized RelicCosmeticDef.Look of(RelicDefinition def, long cosmeticSeed, double quality) {
        int q = (int) Math.round(quality * 100);
        return CACHE.computeIfAbsent(new Key(def.id(), cosmeticSeed, q), k -> def.cosmetic().resolve(cosmeticSeed, q / 100.0));
    }

    public static synchronized void clear() { CACHE.clear(); }
}
