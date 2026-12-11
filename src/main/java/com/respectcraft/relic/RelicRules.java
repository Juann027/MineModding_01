package com.respectcraft.relic;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Regras puras do inventario de reliquias. Etapa 4.18.0 (decisao do dono): exatamente TRES encaixes primarios (slots
 * 0..2, I-III) e CINCO secundarios (slots 3..7, i-v) — oito equipadas no maximo, nao configuravel. A definicao decide
 * em quais categorias pode entrar ({@link RelicDefinition#slots()}); cada categoria tem empilhamento e condicoes
 * proprios. Possuir varias copias (inclusive do mesmo tipo) e sempre permitido.
 */
public final class RelicRules {
    public static final int PRIMARY_SLOTS = RelicSlotCategory.PRIMARY.count, SECONDARY_SLOTS = RelicSlotCategory.SECONDARY.count;
    /** Slots de equipamento: 3 primarios + 5 secundarios (nao configuravel). */
    public static final int EQUIP_SLOTS = PRIMARY_SLOTS + SECONDARY_SLOTS;
    /** Formato anterior (Etapas 4.14 a 4.17.1): tres slots, migrados na mesma ordem para os primarios I-III. */
    public static final int LEGACY_SLOTS = 3;
    /** Capacidade padrao do acervo (config do servidor; nunca abaixo de {@link #MIN_STORAGE}). */
    public static final int DEFAULT_STORAGE = 36, MIN_STORAGE = 9, MAX_STORAGE = 270;
    /** Teclas de habilidade de reliquia (a N-esima reliquia equipada com habilidade de tecla, na ordem dos slots). */
    public static final int ABILITY_KEYS = 5;

    private RelicRules() {}

    /** Resultado de uma operacao. Novos valores so no FIM (ordem estavel). */
    public enum Result {
        OK, SLOTS_FULL, BAD_SLOT, ALREADY_EQUIPPED, UNIQUE_EQUIPPED, MAX_COPIES, EXCLUSIVE_GROUP, CONDITIONS,
        UNKNOWN_DEFINITION, NOT_FOUND, STORAGE_FULL, INVENTORY_FULL, NOT_A_RELIC, STALE, PROTECTED, ON_COOLDOWN,
        NO_CHARGES, NOT_ACTIVE, LOCKED, BLOCKED,
        /** Etapa 4.18.0: a definicao nao equipa em lugar nenhum (material so de criacao, fragmento sem encaixe). */
        NOT_EQUIPPABLE,
        /** Etapa 4.18.0: equipa, mas nao nesta categoria (ex.: so secundaria num slot primario). */
        WRONG_CATEGORY;

        public boolean ok() { return this == OK; }
        public String translationKey() { return "msg.respectcraft.relic." + name().toLowerCase(Locale.ROOT); }
    }

    /** Uma reliquia equipada (definicao pode faltar: copia de tipo desconhecido continua ocupando o slot). */
    public record Equipped(int slot, RelicDefinition def, RelicInstance instance) {
        public RelicSlotCategory category() { return RelicSlotCategory.of(slot); }
    }

    /**
     * Slot alvo: {@code slot >= 0} = ele mesmo; {@code -1} = o primeiro livre da primeira categoria permitida pela
     * definicao (ordem de preferencia do {@code equip.slots}); {@code -1} de volta = nenhum livre.
     */
    public static int resolveSlot(RelicDefinition def, int slot, List<Equipped> equipped) {
        if (slot >= 0) return slot;
        if (def == null) return -1;
        for (RelicSlotCategory c : def.slots()) {
            int free = firstFree(c, equipped);
            if (free >= 0) return free;
        }
        return -1;
    }

    /**
     * Pode equipar {@code candidate} no {@code slot} ({@code -1} = primeiro livre permitido)? {@code equipped} = o que
     * esta equipado agora (o ocupante do slot alvo sai numa troca e nao conta). {@code conditionsMet} = condicoes da
     * definicao para a categoria do slot alvo ({@link RelicDefinition#equipConditions(RelicSlotCategory)}), ja avaliadas.
     *
     * <p>Empilhamento: {@code unique} vale para o equipamento inteiro (uma copia do tipo, em qualquer categoria); as outras
     * politicas contam copias dentro da categoria, com o {@code max_copies} da categoria. Grupo exclusivo vale para o
     * equipamento inteiro.
     */
    public static Result canEquip(RelicDefinition def, RelicInstance candidate, int slot, List<Equipped> equipped, boolean conditionsMet) {
        if (def == null) return Result.UNKNOWN_DEFINITION;
        if (!def.equippable()) return Result.NOT_EQUIPPABLE;
        if (slot < -1 || slot >= EQUIP_SLOTS) return Result.BAD_SLOT;
        if (slot == -1 && autoSlot(def, candidate, equipped, c -> conditionsMet) >= 0) return Result.OK;
        int target = resolveSlot(def, slot, equipped);
        if (target < 0) return Result.SLOTS_FULL;
        RelicSlotCategory cat = RelicSlotCategory.of(target);
        if (!def.allows(cat)) return Result.WRONG_CATEGORY;
        RelicStacking stacking = def.stacking(cat);
        int copies = 0;
        for (Equipped e : equipped) {
            if (e.slot() == target) continue;
            if (e.instance().instanceId().equals(candidate.instanceId())) return Result.ALREADY_EQUIPPED;
            if (e.def() == null) continue;
            RelicSlotCategory other = e.category();
            RelicStacking theirs = other == null ? e.def().stacking() : e.def().stacking(other);
            if (e.def().id().equals(def.id())) {
                if (stacking.policy() == RelicStacking.Policy.UNIQUE || theirs.policy() == RelicStacking.Policy.UNIQUE) return Result.UNIQUE_EQUIPPED;
                if (other == cat) copies++;
            }
            if (stacking.exclusiveGroup().isPresent() && !e.def().id().equals(def.id())
                    && stacking.exclusiveGroup().equals(theirs.exclusiveGroup())) return Result.EXCLUSIVE_GROUP;
        }
        if (copies + 1 > Math.min(stacking.allowedCopies(), cat.count)) return Result.MAX_COPIES;
        if (!conditionsMet) return Result.CONDITIONS;
        return Result.OK;
    }

    /**
     * Etapa 4.18.1.1: portador em criativo ou espectador nao ganha XP de progresso por jogo, salvo o override de
     * desenvolvimento ({@code creative_xp}). Regra pura (no {@code RelicMasterySelfTest}).
     */
    public static boolean gameModeEarnsXp(boolean creative, boolean spectator, boolean devOverride) {
        return devOverride || (!creative && !spectator);
    }

    /**
     * Encaixe automatico (botao Equip, {@code slot = -1}): o primeiro livre da primeira categoria, na ordem de preferencia
     * da definicao, em que a copia realmente pode entrar (ex.: primarias no limite de copias = tenta as secundarias).
     * {@code -1} = nenhuma.
     */
    public static int autoSlot(RelicDefinition def, RelicInstance candidate, List<Equipped> equipped,
                               java.util.function.Predicate<RelicSlotCategory> conditionsMet) {
        if (def == null || !def.equippable()) return -1;
        for (RelicSlotCategory c : def.slots()) {
            int free = firstFree(c, equipped);
            if (free >= 0 && canEquip(def, candidate, free, equipped, conditionsMet.test(c)).ok()) return free;
        }
        return -1;
    }

    /** Primeiro slot livre de qualquer categoria (primarios antes). */
    public static int firstFree(List<Equipped> equipped) {
        for (RelicSlotCategory c : RelicSlotCategory.values()) {
            int free = firstFree(c, equipped);
            if (free >= 0) return free;
        }
        return -1;
    }

    public static int firstFree(RelicSlotCategory category, List<Equipped> equipped) {
        boolean[] used = new boolean[EQUIP_SLOTS];
        for (Equipped e : equipped) if (e.slot() >= 0 && e.slot() < EQUIP_SLOTS) used[e.slot()] = true;
        for (int k = category.first; k < category.first + category.count; k++) if (!used[k]) return k;
        return -1;
    }

    /** Lista sem o slot informado (para validar trocas e movimentos). */
    public static List<Equipped> without(List<Equipped> equipped, int slot) {
        List<Equipped> out = new ArrayList<>(equipped.size());
        for (Equipped e : equipped) if (e.slot() != slot) out.add(e);
        return out;
    }

    /**
     * Valida mover a copia do slot {@code from} para {@code to} (troca se ocupado, as duas validadas). Condicoes ja
     * avaliadas para as categorias de destino de cada uma.
     */
    public static Result canMove(List<Equipped> equipped, int from, int to, boolean movingConditions, boolean swappedConditions) {
        if (from < 0 || from >= EQUIP_SLOTS || to < 0 || to >= EQUIP_SLOTS) return Result.BAD_SLOT;
        if (from == to) return Result.OK;
        Equipped a = null, b = null;
        for (Equipped e : equipped) {
            if (e.slot() == from) a = e;
            if (e.slot() == to) b = e;
        }
        if (a == null) return Result.NOT_FOUND;
        List<Equipped> rest = without(without(equipped, from), to);
        Result ra = canEquip(a.def(), a.instance(), to, rest, movingConditions);
        if (!ra.ok() || b == null) return ra;
        List<Equipped> withA = new ArrayList<>(rest);
        withA.add(new Equipped(to, a.def(), a.instance()));
        return canEquip(b.def(), b.instance(), from, withA, swappedConditions);
    }

    /**
     * Teclas de habilidade (Etapa 4.18.0): a tecla {@code key} (0-based) aciona a {@code key}-esima reliquia equipada que
     * tem habilidade de tecla, na ordem dos slots (primarios I-III primeiro, depois i-v). Slots sem ativa nunca gastam
     * uma tecla. {@code -1} = nenhuma.
     */
    public static int slotForKey(int key, boolean[] keyedBySlot) {
        if (key < 0) return -1;
        int n = 0;
        for (int s = 0; s < keyedBySlot.length && s < EQUIP_SLOTS; s++) {
            if (!keyedBySlot[s]) continue;
            if (n++ == key) return s;
        }
        return -1;
    }

    /** Tecla que aciona o slot ({@code -1} = nenhuma: sem ativa ou alem das {@link #ABILITY_KEYS}). */
    public static int keyForSlot(int slot, boolean[] keyedBySlot) {
        if (slot < 0 || slot >= keyedBySlot.length || !keyedBySlot[slot]) return -1;
        int n = 0;
        for (int s = 0; s < slot; s++) if (keyedBySlot[s]) n++;
        return n < ABILITY_KEYS ? n : -1;
    }

    /** Quantas copias da fila pendente cabem agora no acervo. */
    public static int pendingToStore(int storageSize, int capacity, int pending) {
        return Math.max(0, Math.min(pending, capacity - storageSize));
    }
}
