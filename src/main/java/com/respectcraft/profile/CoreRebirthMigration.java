package com.respectcraft.profile;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Migracao de fichas salvas ate a versao 0.5.7 para o Core Rebirth (Etapa 4.14). So o Codec da ficha usa isto, na
 * leitura; a ficha volta a ser gravada ja migrada (idempotente). Puro: sem classes do Minecraft.
 *
 * <p>Estrategia explicita (nenhum id antigo e associado a um Element especifico):
 * <ul>
 *   <li><b>Speciality antiga</b> ({@code birth_speciality}/{@code current_speciality}): so a <b>raridade</b> e
 *   preservada. A ficha fica com uma migracao pendente ({@code element_migration} = id da raridade) e o servidor
 *   sorteia, no proximo login, um Element <b>da mesma raridade</b> ({@link ProfileService}). Atributos, tracos,
 *   habilidades, pontos, nivel recompensado e o novo giro ficam como estavam. Id antigo desconhecido = sorteio com
 *   as chances normais ({@link #ANY_RARITY}).</li>
 *   <li><b>Habilidades removidas</b> (as ligadas a necessidades removidas): saem da ficha e o custo volta como
 *   pontos de habilidade.</li>
 *   <li><b>Tracos removidos</b>: viram {@code average} (Perfectly Average), sem efeito, como eles.</li>
 * </ul>
 * Os ids abaixo existem so como alias de leitura: nunca entram em catalogo, traducao, sorteio ou interface.
 */
public final class CoreRebirthMigration {
    /** Migracao pendente sem raridade conhecida: sorteio com as chances normais. */
    public static final String ANY_RARITY = "any";

    /** Raridade de cada Speciality aposentada (so para preservar a raridade; o Element e sorteado de novo). */
    private static final Map<String, ElementRarity> LEGACY_SPECIALITY_RARITY = Map.ofEntries(
            Map.entry("vanilla", ElementRarity.COMMON), Map.entry("voyeurs", ElementRarity.COMMON),
            Map.entry("exhibitionists", ElementRarity.COMMON), Map.entry("foot_worshippers", ElementRarity.COMMON),
            Map.entry("ropebound", ElementRarity.UNCOMMON), Map.entry("spitters", ElementRarity.UNCOMMON),
            Map.entry("showers_of_gold", ElementRarity.RARE), Map.entry("bootstompers", ElementRarity.RARE),
            Map.entry("dominants", ElementRarity.RARE), Map.entry("latex_royals", ElementRarity.RARE),
            Map.entry("scatborn", ElementRarity.EPIC), Map.entry("cuckholders", ElementRarity.EPIC),
            Map.entry("humiliationists", ElementRarity.EPIC), Map.entry("ultra_gooner", ElementRarity.LEGENDARY),
            Map.entry("island_guy", ElementRarity.MYTHIC));

    /** Habilidades removidas e o custo devolvido. */
    private static final Map<String, Integer> REMOVED_SKILL_REFUNDS = Map.of(
            "respectcraft:sobrevivencia/bexiga_de_aco", 1,
            "respectcraft:sobrevivencia/intestino_preso", 2);

    /** Tracos removidos; cada um vira {@link #REPLACEMENT_TRAIT}. */
    private static final Set<String> REMOVED_TRAITS = Set.of(
            "heavy_loader", "loadless", "hung", "tiny_dick", "fertile", "infertile");
    public static final String REPLACEMENT_TRAIT = "average";

    private CoreRebirthMigration() {}

    /**
     * Migracao pendente para uma ficha que so tem a Speciality antiga: id da raridade a preservar, {@link #ANY_RARITY}
     * para um id antigo desconhecido, ou vazio quando nao ha o que migrar (ja tem Element ou nunca teve Speciality).
     */
    public static String pendingFor(String element, String legacyBirth, String legacyCurrent) {
        if (element != null && !element.isEmpty()) return "";
        String legacy = legacyCurrent != null && !legacyCurrent.isEmpty() ? legacyCurrent : legacyBirth;
        if (legacy == null || legacy.isEmpty()) return "";
        ElementRarity rarity = LEGACY_SPECIALITY_RARITY.get(legacy);
        return rarity == null ? ANY_RARITY : rarity.id();
    }

    /** Raridade de uma migracao pendente; null = chances normais. */
    public static ElementRarity rarityOf(String pending) {
        return pending == null || pending.isEmpty() || ANY_RARITY.equals(pending) ? null : ElementRarity.byId(pending);
    }

    public static boolean isRemovedSkill(String id) { return REMOVED_SKILL_REFUNDS.containsKey(id); }

    /** Pontos devolvidos pelas habilidades removidas presentes na lista. */
    public static int refundFor(List<String> skills) {
        int refund = 0;
        for (String id : new LinkedHashSet<>(skills)) refund += REMOVED_SKILL_REFUNDS.getOrDefault(id, 0);
        return refund;
    }

    public static List<String> withoutRemovedSkills(List<String> skills) {
        List<String> out = new ArrayList<>();
        for (String id : skills) if (!isRemovedSkill(id)) out.add(id);
        return out;
    }

    public static boolean isRemovedTrait(String id) { return REMOVED_TRAITS.contains(id); }

    /** Tracos com os removidos trocados por {@link #REPLACEMENT_TRAIT} (sem duplicatas, ordem mantida). */
    public static List<String> migrateTraits(List<String> traits) {
        if (traits == null) return List.of();
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String id : traits) out.add(isRemovedTrait(id) ? REPLACEMENT_TRAIT : id);
        return new ArrayList<>(out);
    }
}
