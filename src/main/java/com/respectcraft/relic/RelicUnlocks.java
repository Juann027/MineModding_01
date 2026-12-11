package com.respectcraft.relic;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Regras puras de desbloqueio de habilidades de reliquia (Etapa 4.18.1). Uma so funcao para o servidor (tecla, pacote
 * direto, passivas, reativas — {@code RelicService}) e para a descricao (menu K): o {@code unlock_level} antigo e o
 * bloco {@code requires} ({@link RelicUnlock}) juntos.
 */
public final class RelicUnlocks {
    private RelicUnlocks() {}

    /** Progresso de uma copia para as regras (nivel e especializacoes efetivas), com as condicoes do portador. */
    public static RelicUnlock.Progress progress(RelicDefinition def, RelicInstance instance, Predicate<List<RelicCondition>> conditions) {
        return new RelicUnlock.Progress(RelicProgression.level(def, instance), RelicProgression.specializations(def, instance), conditions);
    }

    public static RelicUnlock.Status status(RelicDefinition def, RelicAbilityDef ability, RelicUnlock.Progress p) {
        return status(def, ability, p, 0, new HashSet<>(Set.of(ability.id())));
    }

    static RelicUnlock.Status status(RelicDefinition def, RelicAbilityDef ability, RelicUnlock.Progress p, int depth, Set<String> visiting) {
        if (p.level() < ability.unlockLevel()) return RelicUnlock.Status.LEVEL;
        return ability.requires().evaluate(def, p, depth, visiting);
    }

    public static boolean unlocked(RelicDefinition def, RelicAbilityDef ability, RelicUnlock.Progress p) {
        return status(def, ability, p).unlocked();
    }

    /**
     * Habilidade de tecla para a copia: as de tecla LIBERADAS, na ordem da definicao; normal = a primeira, alternativa
     * (Shift) = a segunda (senao a primeira). {@code null} = nenhuma liberada. Para definicoes sem requisitos e o mesmo
     * comportamento da Etapa 4.14 (a ordem das habilidades nao muda).
     */
    public static RelicAbilityDef keyed(RelicDefinition def, RelicUnlock.Progress p, boolean alternate) {
        RelicAbilityDef first = null, second = null;
        for (RelicAbilityDef a : def.abilities()) {
            if (!a.activation().keyed() || !unlocked(def, a, p)) continue;
            if (first == null) first = a;
            else if (second == null) second = a;
        }
        return alternate && second != null ? second : first;
    }

    /** Primeira habilidade de tecla trancada (para explicar a recusa), ou {@code null}. */
    public static RelicAbilityDef firstLockedKeyed(RelicDefinition def, RelicUnlock.Progress p) {
        for (RelicAbilityDef a : def.abilities()) if (a.activation().keyed() && !unlocked(def, a, p)) return a;
        return null;
    }

    /** Nivel minimo declarado (o maior entre {@code unlock_level} e {@code requires.level}), para rotulos. */
    public static int minLevel(RelicAbilityDef ability) { return Math.max(ability.unlockLevel(), ability.requires().level()); }

    /** Problemas de desbloqueio de uma definicao: ids conhecidos e nenhum ciclo entre habilidades exigidas. */
    static String problem(RelicDefinition def) {
        for (RelicAbilityDef a : def.abilities()) {
            if (a.requires().trivial()) continue;
            String s = a.requires().problem(def, a, 0);
            if (s != null) return s;
        }
        for (RelicAbilityDef a : def.abilities()) if (cycle(def, a.id(), new HashSet<>(), 0)) return "ability " + a.id() + ": circular requirement";
        return null;
    }

    private static boolean cycle(RelicDefinition def, String id, Set<String> path, int depth) {
        if (!path.add(id)) return true;
        if (depth > RelicUnlock.MAX_DEPTH + 1) return true;
        RelicAbilityDef a = def.ability(id).orElse(null);
        if (a != null) for (String next : RelicUnlock.required(a.requires())) if (cycle(def, next, path, depth + 1)) return true;
        path.remove(id);
        return false;
    }
}
