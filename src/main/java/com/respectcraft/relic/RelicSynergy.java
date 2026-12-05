package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * Sinergia (Etapa 4.14): quando OUTRA reliquia equipada combina (por id ou classificacao), um stat desta melhora
 * {@code bonus} (fracao, na direcao boa). O total de sinergias de um stat e limitado em {@link RelicMath#MAX_SYNERGY}.
 */
public record RelicSynergy(Optional<ResourceLocation> with, Optional<String> classification, String stat, double bonus) {
    public static final Codec<RelicSynergy> CODEC = RecordCodecBuilder.<RelicSynergy>create(i -> i.group(
            ResourceLocation.CODEC.optionalFieldOf("with").forGetter(RelicSynergy::with),
            Codec.STRING.optionalFieldOf("classification").forGetter(RelicSynergy::classification),
            Codec.STRING.fieldOf("stat").forGetter(RelicSynergy::stat),
            Codec.DOUBLE.fieldOf("bonus").forGetter(RelicSynergy::bonus)
    ).apply(i, RelicSynergy::new)).validate(s -> (s.with().isPresent() || s.classification().isPresent()) && s.bonus() > 0 && s.bonus() <= RelicMath.MAX_SYNERGY
            ? DataResult.success(s) : DataResult.error(() -> "synergy: needs 'with' or 'classification' and 0 < bonus <= " + RelicMath.MAX_SYNERGY));
}
