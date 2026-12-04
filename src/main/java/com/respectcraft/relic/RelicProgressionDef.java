package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;

/**
 * Progresso opcional de uma copia (Etapa 4.14): experiencia propria, curva de niveis, patentes (ranks) e fontes de XP
 * ligadas a mecanica da reliquia. Reliquia sem este bloco e completa desde a descoberta (a interface nao mostra barra).
 *
 * <p>Anti-farm: cada fonte tem minimo por evento, intervalo minimo entre premios e teto por minuto
 * ({@link RelicProgression#award}); XP causada por efeitos de reliquias nunca gera XP (guarda de recursao no servico).
 * Desmontar duplicatas, fusao, despertar e nova rolagem sao pontos de extensao futuros (nada destrutivo agora).
 *
 * @param maxLevel nivel maximo
 * @param baseXp   XP do nivel 1 para o 2
 * @param growth   crescimento por nivel (XP do nivel k = base * growth^(k-1))
 * @param ranks    patentes por nivel (rotulo {@code relic.respectcraft.rank.<id>})
 * @param sources  fontes de XP por id (ex.: {@code damage_prevented}, {@code ability_used}, {@code enemy_hit})
 */
public record RelicProgressionDef(int maxLevel, double baseXp, double growth, List<Rank> ranks, Map<String, Source> sources) {
    public record Rank(String id, int level) {
        public static final Codec<Rank> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Rank::id),
                Codec.INT.fieldOf("level").forGetter(Rank::level)).apply(i, Rank::new));
        public String translationKey() { return "relic.respectcraft.rank." + id; }
    }

    /**
     * Fonte de XP: {@code perUnit} por unidade do evento (dano evitado, uso...), so com pelo menos {@code minAmount},
     * no maximo um premio a cada {@code cooldownTicks} e no maximo {@code capPerMinute} XP por minuto de jogo.
     */
    public record Source(double perUnit, double minAmount, int cooldownTicks, int capPerMinute) {
        public static final Codec<Source> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("xp_per_unit", 1.0).forGetter(Source::perUnit),
                Codec.DOUBLE.optionalFieldOf("min_amount", 0.0).forGetter(Source::minAmount),
                Codec.INT.optionalFieldOf("cooldown_ticks", 20).forGetter(Source::cooldownTicks),
                Codec.INT.optionalFieldOf("cap_per_minute", 60).forGetter(Source::capPerMinute)).apply(i, Source::new));
    }

    public static final Codec<RelicProgressionDef> CODEC = RecordCodecBuilder.<RelicProgressionDef>create(i -> i.group(
            Codec.INT.optionalFieldOf("max_level", 10).forGetter(RelicProgressionDef::maxLevel),
            Codec.DOUBLE.optionalFieldOf("base_xp", 50.0).forGetter(RelicProgressionDef::baseXp),
            Codec.DOUBLE.optionalFieldOf("growth", 1.3).forGetter(RelicProgressionDef::growth),
            Rank.CODEC.listOf().optionalFieldOf("ranks", List.of()).forGetter(RelicProgressionDef::ranks),
            Codec.unboundedMap(Codec.STRING, Source.CODEC).optionalFieldOf("sources", Map.of()).forGetter(RelicProgressionDef::sources)
    ).apply(i, RelicProgressionDef::new)).validate(p -> p.problem() == null ? DataResult.success(p) : DataResult.error(p::problem));

    public RelicProgressionDef {
        ranks = List.copyOf(ranks);
        sources = Map.copyOf(sources);
    }

    public String problem() {
        if (maxLevel < 1 || maxLevel > 100) return "progression.max_level must be in [1, 100]";
        if (!(baseXp > 0) || growth < 1 || growth > 3) return "progression: base_xp > 0 and growth in [1, 3]";
        for (Rank r : ranks) if (r.level() < 1 || r.level() > maxLevel) return "progression: rank " + r.id() + " outside [1, max_level]";
        for (var e : sources.entrySet()) {
            Source s = e.getValue();
            if (s.perUnit() < 0 || s.cooldownTicks() < 0 || s.capPerMinute() < 0) return "progression source " + e.getKey() + ": negative values";
        }
        return null;
    }
}
