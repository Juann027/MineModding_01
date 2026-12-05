package com.respectcraft.relic;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Migracao de copias quando a definicao muda de versao (Etapa 4.14). Regras: rolagens existentes NUNCA sao sorteadas de
 * novo nem alteradas; stats novos recebem a rolagem deterministica da semente da propria copia (a mesma que ela teria
 * tido desde o inicio); rolagens de stats removidos ficam gravadas (ignoradas) para um eventual retorno. Copia de
 * definicao desconhecida fica intacta (nunca e apagada). Mudancas de intervalo nao reescrevem valores: o limite de
 * seguranca ({@link RelicStatDef#clampEffective}) vale no valor efetivo.
 */
public final class RelicMigration {
    private RelicMigration() {}

    public static boolean needed(RelicDefinition def, RelicInstance instance) {
        if (instance.defVersion() != def.version()) return true;
        for (RelicStatDef s : def.stats()) if (!instance.rolls().containsKey(s.id())) return true;
        return false;
    }

    public static RelicInstance migrate(RelicDefinition def, RelicInstance instance) {
        if (!needed(def, instance)) return instance;
        Map<String, RelicInstance.Roll> rolls = new LinkedHashMap<>(instance.rolls());
        Map<String, Double> groups = new HashMap<>();
        for (RelicStatDef s : def.stats()) {
            if (!rolls.containsKey(s.id())) rolls.put(s.id(), RelicRng.roll(s, instance.seed(), groups));
        }
        return instance.withRolls(Math.max(def.version(), instance.defVersion()), rolls);
    }
}
