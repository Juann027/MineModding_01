package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;

/**
 * Qualidade intrinseca de uma copia (Etapa 4.14): quao favoraveis sao as rolagens DELA, separado da raridade do tipo
 * ({@link RelicRarity}) e do progresso ({@link RelicProgression}). Por propriedade: {@code q} em [0, 1] na direcao boa
 * (1 = melhor valor possivel, inclusive para recarga/custo, onde menor e melhor). Agregada: media ponderada pelo
 * {@link RelicStatDef#weight} (stats fixos e de peso 0 nao contam). Faixas, rotulos e cores configuraveis por definicao.
 */
public final class RelicQuality {
    private RelicQuality() {}

    /** Faixa de qualidade: vale a partir de {@code min} (0..1). Rotulo em {@code relic.respectcraft.quality.<id>}. */
    public record Band(String id, double min, int color) {
        public static final Codec<Band> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Band::id),
                Codec.DOUBLE.fieldOf("min").forGetter(Band::min),
                RelicCodecs.COLOR.optionalFieldOf("color", 0xFFE8F6FF).forGetter(Band::color)
        ).apply(i, Band::new));

        public String translationKey() { return "relic.respectcraft.quality." + id; }
    }

    /** Faixas padrao (representativas, nao finais). */
    public static final List<Band> DEFAULT_BANDS = List.of(
            new Band("flawed", 0.0, 0xFF8C9AA6),
            new Band("standard", 0.25, 0xFFE8F6FF),
            new Band("fine", 0.5, 0xFF6BE3A0),
            new Band("superior", 0.7, 0xFF4FA8FF),
            new Band("exceptional", 0.85, 0xFFB07CFF),
            new Band("perfect", 0.97, 0xFFFFD86B));

    /** Qualidade agregada (0..1). Sem stats que contem: 1 (a copia e "a reliquia", sem variacao). */
    public static double aggregate(RelicDefinition def, Map<String, RelicInstance.Roll> rolls) {
        double sum = 0, weights = 0;
        for (RelicStatDef stat : def.stats()) {
            if (stat.fixed() || stat.weight() <= 0) continue;
            RelicInstance.Roll roll = rolls.get(stat.id());
            if (roll == null) continue;
            sum += stat.weight() * stat.qualityOf(roll.value());
            weights += stat.weight();
        }
        return weights <= 0 ? 1.0 : sum / weights;
    }

    public static Band band(List<Band> bands, double quality) {
        Band best = bands.get(0);
        for (Band b : bands) if (quality + 1e-9 >= b.min() && b.min() >= best.min()) best = b;
        return best;
    }

    /** Porcentagem inteira 0..100 exibida ao jogador. */
    public static int percent(double quality) {
        return (int) Math.floor(Math.max(0, Math.min(1, quality)) * 100 + 1e-6);
    }
}
