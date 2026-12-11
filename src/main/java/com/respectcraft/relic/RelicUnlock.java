package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Requisitos de desbloqueio de uma habilidade de reliquia (Etapa 4.18.1), campo {@code requires} de
 * {@link RelicAbilityDef} (o antigo {@code unlock_level} continua valendo junto). Todos precisam valer:
 * <pre>
 * "requires": { "level": 5, "rank": "adept", "specialization": ["offense"], "not_specialization": ["utility"],
 *               "abilities": ["spark"], "conditions": [ { "type": "time", "of": "night" } ],
 *               "any_of": [ { "rank": "master" }, { "specialization": ["defense"] } ] }
 * </pre>
 * {@code specialization} = ao menos um dos caminhos; {@code abilities} = essas habilidades da mesma reliquia
 * desbloqueadas; {@code conditions} = condicoes do portador agora (habilidade "indisponivel ate"); {@code any_of} =
 * composto (ao menos um dos sub-requisitos). O servidor confere em toda passagem (tecla, pacote direto, passivas,
 * reativas): habilidade bloqueada nunca age.
 */
public record RelicUnlock(int level, Optional<String> rank, List<String> specialization, List<String> notSpecialization,
                          List<String> abilities, List<RelicCondition> conditions, List<RelicUnlock> anyOf) {
    public static final RelicUnlock NONE = new RelicUnlock(1, Optional.empty(), List.of(), List.of(), List.of(), List.of(), List.of());
    /** Profundidade maxima de {@code any_of} e de cadeias de habilidades exigidas. */
    public static final int MAX_DEPTH = 4;

    public static final Codec<RelicUnlock> CODEC = Codec.recursive("relic_unlock", self -> RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("level", 1).forGetter(RelicUnlock::level),
            Codec.STRING.optionalFieldOf("rank").forGetter(RelicUnlock::rank),
            Codec.STRING.listOf().optionalFieldOf("specialization", List.of()).forGetter(RelicUnlock::specialization),
            Codec.STRING.listOf().optionalFieldOf("not_specialization", List.of()).forGetter(RelicUnlock::notSpecialization),
            Codec.STRING.listOf().optionalFieldOf("abilities", List.of()).forGetter(RelicUnlock::abilities),
            RelicCondition.CODEC.listOf().optionalFieldOf("conditions", List.of()).forGetter(RelicUnlock::conditions),
            self.listOf().optionalFieldOf("any_of", List.of()).forGetter(RelicUnlock::anyOf)
    ).apply(i, RelicUnlock::new)));

    public RelicUnlock {
        if (rank == null) rank = Optional.empty();
        specialization = List.copyOf(specialization);
        notSpecialization = List.copyOf(notSpecialization);
        abilities = List.copyOf(abilities);
        conditions = List.copyOf(conditions);
        anyOf = List.copyOf(anyOf);
    }

    public boolean trivial() { return this.equals(NONE); }

    /** Primeiro motivo de bloqueio (ordem: nivel, patente, especializacao, habilidade, condicoes). */
    public enum Status {
        UNLOCKED, LEVEL, RANK, SPECIALIZATION, ABILITY, CONDITIONS, ANY_OF;
        public boolean unlocked() { return this == UNLOCKED; }
        public String translationKey() { return "gui.respectcraft.holo.relics.lock." + name().toLowerCase(Locale.ROOT); }
    }

    /**
     * Estado de progresso de uma copia visto pelas regras de desbloqueio: nivel, especializacoes efetivas e as condicoes
     * do portador agora ({@code conditions} = null: sem portador — fora do mundo, so os requisitos de progresso contam
     * e condicoes sao tratadas como satisfeitas para a descricao).
     */
    public record Progress(int level, Set<String> specializations, Predicate<List<RelicCondition>> conditions) {}

    public Status evaluate(RelicDefinition def, Progress p, int depth, Set<String> visiting) {
        RelicProgressionDef prog = def.progression().orElse(null);
        if (p.level() < level) return Status.LEVEL;
        if (rank.isPresent() && (prog == null || p.level() < prog.rankLevel(rank.get()))) return Status.RANK;
        if (!specialization.isEmpty() && specialization.stream().noneMatch(p.specializations()::contains)) return Status.SPECIALIZATION;
        if (notSpecialization.stream().anyMatch(p.specializations()::contains)) return Status.SPECIALIZATION;
        for (String a : abilities) {
            RelicAbilityDef other = def.ability(a).orElse(null);
            if (other == null || depth >= MAX_DEPTH || !visiting.add(a)) return Status.ABILITY;
            boolean ok = RelicUnlocks.status(def, other, p, depth + 1, visiting).unlocked();
            visiting.remove(a);
            if (!ok) return Status.ABILITY;
        }
        if (!conditions.isEmpty() && p.conditions() != null && !p.conditions().test(conditions)) return Status.CONDITIONS;
        if (!anyOf.isEmpty()) {
            if (depth >= MAX_DEPTH) return Status.ANY_OF;
            boolean any = false;
            for (RelicUnlock u : anyOf) if (u.evaluate(def, p, depth + 1, visiting).unlocked()) { any = true; break; }
            if (!any) return Status.ANY_OF;
        }
        return Status.UNLOCKED;
    }

    /** Coerencia com a definicao (ids conhecidos, sem ciclos, profundidade). {@code null} = ok. */
    String problem(RelicDefinition def, RelicAbilityDef owner, int depth) {
        if (depth > MAX_DEPTH) return "ability " + owner.id() + ": requires nested deeper than " + MAX_DEPTH;
        int max = def.progression().map(RelicProgressionDef::maxLevel).orElse(1);
        if (level < 1 || level > max) return "ability " + owner.id() + ": requires.level must be in [1, max_level]";
        Set<String> specs = def.progression().flatMap(RelicProgressionDef::specializations).map(RelicSpecializationDef::ids).orElse(Set.of());
        if (rank.isPresent() && def.progression().map(pr -> pr.rankById(rank.get()).isEmpty()).orElse(true)) {
            return "ability " + owner.id() + ": requires unknown rank " + rank.get();
        }
        for (String s : specialization) if (!specs.contains(s)) return "ability " + owner.id() + ": requires unknown specialization " + s;
        for (String s : notSpecialization) if (!specs.contains(s)) return "ability " + owner.id() + ": excludes unknown specialization " + s;
        for (String a : abilities) {
            if (a.equals(owner.id()) || def.ability(a).isEmpty()) return "ability " + owner.id() + ": requires unknown/self ability " + a;
        }
        for (RelicUnlock u : anyOf) {
            String s = u.problem(def, owner, depth + 1);
            if (s != null) return s;
        }
        return null;
    }

    /** Habilidades exigidas (diretas e dentro de {@code any_of}), para a deteccao de ciclos. */
    void collectAbilities(Set<String> out) {
        out.addAll(abilities);
        for (RelicUnlock u : anyOf) u.collectAbilities(out);
    }

    static Set<String> required(RelicUnlock u) {
        Set<String> out = new HashSet<>();
        u.collectAbilities(out);
        return out;
    }
}
