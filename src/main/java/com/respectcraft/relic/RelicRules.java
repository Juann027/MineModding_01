package com.respectcraft.relic;

import java.util.List;
import java.util.Locale;

/**
 * Regras puras do inventario de reliquias (Etapa 4.14). Requisito fixo: no maximo TRES reliquias equipadas ao mesmo
 * tempo ({@link #EQUIP_SLOTS}); possuir varias (inclusive varias copias do mesmo tipo) e sempre permitido.
 */
public final class RelicRules {
    /** Slots de equipamento: exatamente tres (nao configuravel). */
    public static final int EQUIP_SLOTS = 3;
    /** Capacidade padrao do acervo (config do servidor; nunca abaixo de {@link #MIN_STORAGE}). */
    public static final int DEFAULT_STORAGE = 36, MIN_STORAGE = 9, MAX_STORAGE = 270;

    private RelicRules() {}

    public enum Result {
        OK, SLOTS_FULL, BAD_SLOT, ALREADY_EQUIPPED, UNIQUE_EQUIPPED, MAX_COPIES, EXCLUSIVE_GROUP, CONDITIONS,
        UNKNOWN_DEFINITION, NOT_FOUND, STORAGE_FULL, INVENTORY_FULL, NOT_A_RELIC, STALE, PROTECTED, ON_COOLDOWN,
        NO_CHARGES, NOT_ACTIVE, LOCKED, BLOCKED;

        public boolean ok() { return this == OK; }
        public String translationKey() { return "msg.respectcraft.relic." + name().toLowerCase(Locale.ROOT); }
    }

    /** Uma reliquia equipada (definicao pode faltar: copia de tipo desconhecido continua ocupando o slot). */
    public record Equipped(int slot, RelicDefinition def, RelicInstance instance) {}

    /**
     * Pode equipar {@code candidate} no {@code slot} ({@code -1} = primeiro livre)? {@code equipped} = o que esta
     * equipado agora (o ocupante do slot alvo sai numa troca e nao conta). Condicoes de equipar ja avaliadas.
     */
    public static Result canEquip(RelicDefinition def, RelicInstance candidate, int slot, List<Equipped> equipped, boolean conditionsMet) {
        if (def == null) return Result.UNKNOWN_DEFINITION;
        if (slot < -1 || slot >= EQUIP_SLOTS) return Result.BAD_SLOT;
        int target = slot >= 0 ? slot : firstFree(equipped);
        if (target < 0) return Result.SLOTS_FULL;
        int copies = 0;
        for (Equipped e : equipped) {
            if (e.slot() == target) continue;
            if (e.instance().instanceId().equals(candidate.instanceId())) return Result.ALREADY_EQUIPPED;
            if (e.def() == null) continue;
            if (e.def().id().equals(def.id())) {
                if (def.stacking().policy() == RelicStacking.Policy.UNIQUE) return Result.UNIQUE_EQUIPPED;
                copies++;
            }
            if (def.stacking().exclusiveGroup().isPresent() && !e.def().id().equals(def.id())
                    && def.stacking().exclusiveGroup().equals(e.def().stacking().exclusiveGroup())) return Result.EXCLUSIVE_GROUP;
        }
        if (copies + 1 > def.stacking().allowedCopies()) return Result.MAX_COPIES;
        if (!conditionsMet) return Result.CONDITIONS;
        return Result.OK;
    }

    public static int firstFree(List<Equipped> equipped) {
        boolean[] used = new boolean[EQUIP_SLOTS];
        for (Equipped e : equipped) if (e.slot() >= 0 && e.slot() < EQUIP_SLOTS) used[e.slot()] = true;
        for (int k = 0; k < EQUIP_SLOTS; k++) if (!used[k]) return k;
        return -1;
    }
}
