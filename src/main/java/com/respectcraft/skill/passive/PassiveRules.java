package com.respectcraft.skill.passive;

import com.respectcraft.profile.CharacterProfile;
import com.respectcraft.skill.SkillDef;
import com.respectcraft.skill.SkillEffect;
import com.respectcraft.skill.Skills;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * Regras puras de resolucao de passivas (Etapa 4.16): acumulacao entre dois Elements, evolucao/substituicao e
 * conversao de dano recebido. Testavel no {@code SelfTest} sem servidor.
 */
public final class PassiveRules {
    /** Cadencia minima (em ticks) entre curas por absorcao de dano para impedir loops/spam em fogo/lava. */
    public static final int ABSORPTION_COOLDOWN_TICKS = 10;

    private PassiveRules() {}

    /** Combina uma lista de intensidades segundo a regra de acumulacao explicita. */
    public static double combine(PassiveStacking stacking, List<Double> values, double maxAmount) {
        if (values == null || values.isEmpty()) return 0.0;
        double result = switch (stacking) {
            case HIGHEST, OVERRIDE -> {
                double max = Double.NEGATIVE_INFINITY;
                for (double v : values) if (v > max) max = v;
                yield max == Double.NEGATIVE_INFINITY ? 0.0 : max;
            }
            case ADDITIVE -> {
                double sum = 0.0;
                for (double v : values) sum += v;
                yield sum;
            }
            case MULTIPLICATIVE -> {
                double keep = 1.0;
                for (double v : values) keep *= Math.max(0.0, 1.0 - Math.max(0.0, Math.min(1.0, v)));
                yield 1.0 - keep;
            }
        };
        if (maxAmount > 0.0 && result > maxAmount) return maxAmount;
        return result;
    }

    /**
     * Coleta todos os efeitos {@link SkillEffect.Kind#PASSIVE} efetivamente ativos na ficha (respeitando
     * substituicoes evolutivas via {@link Skills#effectiveSkills}) e combina valores repetidos segundo o
     * {@link PassiveStacking} de cada {@link PassiveDef}.
     */
    public static Map<ResourceLocation, Double> activePassives(CharacterProfile profile) {
        Map<ResourceLocation, List<Double>> grouped = new LinkedHashMap<>();
        for (SkillDef skill : Skills.effectiveSkills(profile)) {
            for (SkillEffect effect : skill.effects()) {
                var id = effect.passiveId();
                if (id.isEmpty()) continue;
                grouped.computeIfAbsent(id.get(), k -> new ArrayList<>()).add(effect.amount());
            }
        }
        Map<ResourceLocation, Double> resolved = new LinkedHashMap<>();
        for (var entry : grouped.entrySet()) {
            PassiveDef def = PassiveEffects.get(entry.getKey());
            PassiveStacking stacking = def != null ? def.stacking() : PassiveStacking.HIGHEST;
            double max = def != null ? def.maxAmount() : 0.0;
            resolved.put(entry.getKey(), combine(stacking, entry.getValue(), max));
        }
        return resolved;
    }

    /** Resultado puro da resolucao de dano de fogo recebido. */
    public record FireDamageOutcome(float finalDamage, float healAmount, boolean cancelDamage) {}

    /**
     * Regra pura para dano de fogo com Heat Resistance / Flame Absorption.
     * Se absorcao estiver ativa, ela substitui a resistencia: dano e cancelado (0) e convertido em cura
     * (respeitando a cadencia {@link #ABSORPTION_COOLDOWN_TICKS} para evitar loops de cura).
     * Nunca aplica resistencia e absorcao juntas.
     */
    public static FireDamageOutcome resolveFireDamage(float incomingDamage, double resistanceRatio,
                                                      double absorptionRatio, boolean absorptionReady) {
        if (incomingDamage <= 0F) return new FireDamageOutcome(0F, 0F, false);
        if (absorptionRatio > 0.0) {
            float heal = absorptionReady ? (float) (incomingDamage * absorptionHealRatio(absorptionRatio)) : 0F;
            return new FireDamageOutcome(0F, heal, true);
        }
        if (resistanceRatio > 0.0) {
            float reduced = (float) (incomingDamage * (1.0 - resistanceReduction(resistanceRatio)));
            return new FireDamageOutcome(reduced, 0F, reduced <= 0F);
        }
        return new FireDamageOutcome(incomingDamage, 0F, false);
    }

    /**
     * Etapa 4.16.2: fracao do dano que sobra depois de reducoes independentes (cada uma limitada a 0..1), combinadas
     * multiplicativamente: {@code (1 - a) * (1 - b) ...}. Nunca negativa; reducoes invalidas contam como 0.
     */
    public static double keepAfterReduction(double... reductions) {
        double keep = 1.0;
        for (double r : reductions) {
            if (!Double.isFinite(r)) continue;
            keep *= 1.0 - Math.max(0.0, Math.min(1.0, r));
        }
        return Math.max(0.0, keep);
    }

    /** Fracao do dano retirada por uma resistencia de intensidade {@code ratio} (0..1). A mesma no dano e no painel. */
    public static double resistanceReduction(double ratio) {
        return Math.max(0.0, Math.min(1.0, ratio));
    }

    /** Fracao do dano absorvido que vira cura (0..2). A mesma no dano e no painel. */
    public static double absorptionHealRatio(double ratio) {
        return Math.max(0.0, Math.min(2.0, ratio));
    }
}
