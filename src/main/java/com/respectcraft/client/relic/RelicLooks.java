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
    private record Key(ResourceLocation relic, long seed, int quality, int stage) {}

    private static final int MAX = 256;
    private static final Map<Key, RelicCosmeticDef.Look> CACHE = new LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, RelicCosmeticDef.Look> eldest) { return size() > MAX; }
    };

    private RelicLooks() {}

    public static RelicCosmeticDef.Look of(RelicDefinition def, long cosmeticSeed, double quality) { return of(def, cosmeticSeed, quality, -1); }

    /**
     * Aparencia com o estagio visual de progresso (Etapa 4.18.1): a tinta do estagio puxa gema e cor secundaria na
     * proporcao {@code tint_strength}. So visual; a mesma copia no mesmo estagio da sempre a mesma aparencia.
     */
    public static synchronized RelicCosmeticDef.Look of(RelicDefinition def, long cosmeticSeed, double quality, int stage) {
        int q = (int) Math.round(quality * 100);
        return CACHE.computeIfAbsent(new Key(def.id(), cosmeticSeed, q, stage), k -> {
            RelicCosmeticDef.Look base = def.cosmetic().resolve(cosmeticSeed, q / 100.0);
            com.respectcraft.relic.RelicVisualStage st = com.respectcraft.relic.RelicProgression.stage(def, stage).orElse(null);
            if (st == null || st.tint().isEmpty() || st.tintStrength() <= 0F) return base;
            int tint = st.tint().get();
            return new RelicCosmeticDef.Look(lerp(base.gem(), tint, st.tintStrength()), lerp(base.secondary(), tint, st.tintStrength() * 0.5F),
                    base.hueShift(), base.saturation(), base.brightness(), base.variant(), base.particleScale());
        });
    }

    private static int lerp(int a, int b, float t) {
        int out = a & 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int ca = (a >> shift) & 0xFF, cb = (b >> shift) & 0xFF;
            out |= Math.round(ca + (cb - ca) * t) << shift;
        }
        return out;
    }

    public static synchronized void clear() { CACHE.clear(); }
}
