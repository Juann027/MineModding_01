package com.respectcraft.relic.ability;

import com.respectcraft.relic.RelicCosmeticDef;
import com.respectcraft.relic.RelicDefinition;
import com.respectcraft.relic.RelicInstance;
import com.respectcraft.relic.RelicQuality;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import org.joml.Vector3f;

/** Particulas vanilla simples das habilidades de reliquia (Etapa 4.14), na cor cosmetica da copia. Servidor. */
final class RelicFx {
    private RelicFx() {}

    static DustParticleOptions dust(RelicDefinition def, RelicInstance instance, float size) {
        RelicCosmeticDef.Look look = def.cosmetic().resolve(instance.cosmeticSeed(), RelicQuality.aggregate(def, instance.rolls()));
        int c = look.gem();
        return new DustParticleOptions(new Vector3f(((c >> 16) & 255) / 255F, ((c >> 8) & 255) / 255F, (c & 255) / 255F), size);
    }

    static void ring(ServerLevel level, DustParticleOptions dust, double x, double y, double z, double radius, int points) {
        for (int i = 0; i < points; i++) {
            double a = i * Math.PI * 2 / points;
            level.sendParticles(dust, x + Math.cos(a) * radius, y, z + Math.sin(a) * radius, 1, 0, 0.02, 0, 0);
        }
    }
}
