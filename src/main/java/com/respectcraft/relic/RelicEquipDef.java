package com.respectcraft.relic;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

/**
 * Elegibilidade de encaixe de uma definicao (Etapa 4.18.0), campo opcional {@code equip}. Independente da
 * classificacao de material ({@link RelicKind}): sem campo, o padrao vem do {@code kind} (completa/material funcional =
 * primaria + secundaria; fragmento, catalisador e material so de criacao = nenhuma).
 *
 * <pre>
 * "equip": "primary" | "secondary" | "both" | "none"            (atalho)
 * "equip": {
 *   "slots": ["secondary", "primary"],                            (ordem = preferencia do botao Equip; [] = nunca)
 *   "primary":   { "stacking": {...}, "conditions": [...] },      (opcional: regras so desta categoria)
 *   "secondary": { "stacking": {...}, "conditions": [...] }
 * }
 * </pre>
 *
 * As categorias tem politica de empilhamento e condicoes independentes: sem override, vale o {@code stacking} e as
 * {@code equip_conditions} da definicao; com override, a categoria usa o proprio {@code stacking} e SOMA as proprias
 * condicoes as gerais.
 *
 * @param slots     categorias permitidas, na ordem de preferencia (sem repeticao)
 * @param primary   regras so da categoria primaria
 * @param secondary regras so da categoria secundaria
 */
public record RelicEquipDef(List<RelicSlotCategory> slots, Rules primary, Rules secondary) {
    /** Regras de uma categoria: empilhamento proprio (opcional) e condicoes extras. */
    public record Rules(Optional<RelicStacking> stacking, List<RelicCondition> conditions) {
        public static final Rules NONE = new Rules(Optional.empty(), List.of());
        public static final Codec<Rules> CODEC = RecordCodecBuilder.create(i -> i.group(
                RelicStacking.CODEC.optionalFieldOf("stacking").forGetter(Rules::stacking),
                RelicCondition.CODEC.listOf().optionalFieldOf("conditions", List.of()).forGetter(Rules::conditions)
        ).apply(i, Rules::new));

        public Rules { conditions = List.copyOf(conditions); }
    }

    public RelicEquipDef {
        slots = List.copyOf(new LinkedHashSet<>(slots));
        if (primary == null) primary = Rules.NONE;
        if (secondary == null) secondary = Rules.NONE;
    }

    public static RelicEquipDef of(RelicSlotCategory... slots) { return new RelicEquipDef(List.of(slots), Rules.NONE, Rules.NONE); }

    private static final Codec<RelicEquipDef> FULL = RecordCodecBuilder.create(i -> i.group(
            RelicSlotCategory.CODEC.listOf().optionalFieldOf("slots", List.of(RelicSlotCategory.PRIMARY, RelicSlotCategory.SECONDARY))
                    .forGetter(RelicEquipDef::slots),
            Rules.CODEC.optionalFieldOf("primary", Rules.NONE).forGetter(RelicEquipDef::primary),
            Rules.CODEC.optionalFieldOf("secondary", Rules.NONE).forGetter(RelicEquipDef::secondary)
    ).apply(i, RelicEquipDef::new));

    private static final Codec<RelicEquipDef> SHORT = Codec.STRING.comapFlatMap(s -> switch (s.toLowerCase(java.util.Locale.ROOT)) {
        case "primary" -> DataResult.success(of(RelicSlotCategory.PRIMARY));
        case "secondary" -> DataResult.success(of(RelicSlotCategory.SECONDARY));
        case "both" -> DataResult.success(of(RelicSlotCategory.PRIMARY, RelicSlotCategory.SECONDARY));
        case "none" -> DataResult.success(of());
        default -> DataResult.error(() -> "equip must be primary, secondary, both, none or an object");
    }, e -> e.slots().isEmpty() ? "none" : e.slots().size() == 2 ? "both" : e.slots().get(0).id());

    public static final Codec<RelicEquipDef> CODEC = Codec.either(SHORT, FULL)
            .xmap(e -> e.map(a -> a, b -> b), e -> e.primary == Rules.NONE && e.secondary == Rules.NONE
                    && (e.slots.size() < 2 || e.slots.get(0) == RelicSlotCategory.PRIMARY) ? Either.left(e) : Either.right(e));

    public Rules rules(RelicSlotCategory category) { return category == RelicSlotCategory.PRIMARY ? primary : secondary; }

    public boolean allows(RelicSlotCategory category) { return slots.contains(category); }

    /** Problemas de coerencia; {@code null} = ok. */
    public String problem() {
        for (RelicSlotCategory c : RelicSlotCategory.values()) {
            Optional<RelicStacking> s = rules(c).stacking();
            if (s.isPresent() && s.get().problem() != null) return "equip." + c.id() + "." + s.get().problem();
            if (s.isPresent() && s.get().allowedCopies() > c.count) return "equip." + c.id() + ".stacking.max_copies above the " + c.count + " slots";
        }
        return null;
    }

    /** Copia com as categorias informadas (teste/ferramentas). */
    public RelicEquipDef withSlots(List<RelicSlotCategory> next) { return new RelicEquipDef(new ArrayList<>(next), primary, secondary); }
}
