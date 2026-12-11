package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * Requisito sobre UMA copia de reliquia (Etapa 4.18.1, contrato para a Arcane Forge da Etapa 4.18.2): tipo, classificacao
 * de material, nivel, patente, qualidade intrinseca e especializacao. So leitura e puro ({@link #test}); a forja vai usar
 * o mesmo Codec nos ingredientes das receitas. Nada aqui consome, transfere ou sorteia.
 *
 * <pre>
 * { "relic": "respectcraft:dev/mastery/crystal", "kind": "complete", "min_level": 5, "rank": "adept",
 *   "min_quality": 0.6, "specialization": "offense", "same_definition_as": "target" }
 * </pre>
 */
public record RelicRequirement(Optional<ResourceLocation> relic, Optional<RelicKind> kind, int minLevel, Optional<String> rank,
                               double minQuality, Optional<String> specialization, boolean unprotected) {
    public static final Codec<RelicRequirement> CODEC = RecordCodecBuilder.<RelicRequirement>create(i -> i.group(
            ResourceLocation.CODEC.optionalFieldOf("relic").forGetter(RelicRequirement::relic),
            RelicKind.CODEC.optionalFieldOf("kind").forGetter(RelicRequirement::kind),
            Codec.INT.optionalFieldOf("min_level", 1).forGetter(RelicRequirement::minLevel),
            Codec.STRING.optionalFieldOf("rank").forGetter(RelicRequirement::rank),
            Codec.DOUBLE.optionalFieldOf("min_quality", 0.0).forGetter(RelicRequirement::minQuality),
            Codec.STRING.optionalFieldOf("specialization").forGetter(RelicRequirement::specialization),
            Codec.BOOL.optionalFieldOf("unprotected", true).forGetter(RelicRequirement::unprotected)
    ).apply(i, RelicRequirement::new)).validate(r -> r.minLevel() >= 1 && r.minLevel() <= RelicProgressionDef.MAX_LEVEL
            && r.minQuality() >= 0 && r.minQuality() <= 1 ? DataResult.success(r) : DataResult.error(() -> "relic requirement: min_level in [1,100], min_quality in [0,1]"));

    public static final RelicRequirement ANY = new RelicRequirement(Optional.empty(), Optional.empty(), 1, Optional.empty(), 0, Optional.empty(), false);

    /** Primeiro motivo de recusa (ou {@code OK}). */
    public enum Result {
        OK, UNKNOWN_DEFINITION, WRONG_RELIC, WRONG_KIND, LEVEL, RANK, QUALITY, SPECIALIZATION, PROTECTED;
        public boolean ok() { return this == OK; }
        public String id() { return name().toLowerCase(Locale.ROOT); }
    }

    public Result test(RelicDefinition def, RelicInstance instance) {
        if (def == null) return Result.UNKNOWN_DEFINITION;
        if (relic.isPresent() && !relic.get().equals(def.id())) return Result.WRONG_RELIC;
        if (kind.isPresent() && kind.get() != def.kind()) return Result.WRONG_KIND;
        int level = RelicProgression.level(def, instance);
        if (level < minLevel) return Result.LEVEL;
        if (rank.isPresent() && def.progression().map(p -> level < p.rankLevel(rank.get())).orElse(true)) return Result.RANK;
        if (RelicQuality.aggregate(def, instance.rolls()) + 1e-9 < minQuality) return Result.QUALITY;
        if (specialization.isPresent() && !RelicProgression.specializations(def, instance).contains(specialization.get())) return Result.SPECIALIZATION;
        if (unprotected && instance.protectedFlag()) return Result.PROTECTED;
        return Result.OK;
    }

    /** Todos os requisitos (um por ingrediente) contra as copias na mesma ordem; primeira recusa. */
    public static Result testAll(List<RelicRequirement> reqs, List<RelicDefinition> defs, List<RelicInstance> copies) {
        if (reqs.size() != copies.size() || defs.size() != copies.size()) return Result.UNKNOWN_DEFINITION;
        for (int k = 0; k < reqs.size(); k++) {
            Result r = reqs.get(k).test(defs.get(k), copies.get(k));
            if (!r.ok()) return r;
        }
        return Result.OK;
    }
}
