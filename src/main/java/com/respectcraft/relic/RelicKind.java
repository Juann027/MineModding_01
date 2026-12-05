package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.List;
import java.util.Locale;

/**
 * Classificacao de MATERIAL de uma definicao (Etapa 4.18.0), separada da elegibilidade de encaixe ({@link RelicEquipDef}).
 * Campo {@code kind} da definicao; sem campo = {@link #COMPLETE} (compativel com as definicoes da 4.17).
 *
 * <ul>
 *   <li>{@link #COMPLETE}: reliquia completa e funcional.</li>
 *   <li>{@link #FUNCTIONAL_MATERIAL}: funciona sozinha (equipavel) e tambem e ingrediente de criacao/fusao futura
 *       (ex.: seis gemas funcionais que, juntas, formam um artefato).</li>
 *   <li>{@link #FRAGMENT}: pedaco de reliquia; por padrao nao equipa (a definicao pode declarar encaixes).</li>
 *   <li>{@link #CRAFTING_MATERIAL}: so criacao — nunca ocupa encaixe nem tem habilidade (validado na definicao).</li>
 *   <li>{@link #FUSION_CATALYST}: catalisador de fusao; por padrao nao equipa.</li>
 * </ul>
 *
 * Nenhuma receita existe ainda (Arcane Forge = Etapa 4.18.2): {@link #ingredient()} so marca o ponto de extensao.
 */
public enum RelicKind {
    COMPLETE(true), FUNCTIONAL_MATERIAL(true), FRAGMENT(false), CRAFTING_MATERIAL(false), FUSION_CATALYST(false);

    /** Sem campo {@code equip}: equipa nas duas categorias (true) ou em nenhuma (false). */
    private final boolean equippableByDefault;

    RelicKind(boolean equippableByDefault) { this.equippableByDefault = equippableByDefault; }

    public static final Codec<RelicKind> CODEC = Codec.STRING.comapFlatMap(s -> {
        for (RelicKind k : values()) if (k.id().equalsIgnoreCase(s)) return DataResult.success(k);
        return DataResult.error(() -> "unknown relic kind '" + s + "'");
    }, RelicKind::id);

    public String id() { return name().toLowerCase(Locale.ROOT); }

    public String translationKey() { return "relic.respectcraft.kind." + id(); }

    /** Encaixes quando a definicao nao declara {@code equip}. */
    public List<RelicSlotCategory> defaultSlots() {
        return equippableByDefault ? List.of(RelicSlotCategory.PRIMARY, RelicSlotCategory.SECONDARY) : List.of();
    }

    /** Pode declarar encaixes? Material so de criacao nunca. */
    public boolean mayEquip() { return this != CRAFTING_MATERIAL; }

    /** Pode ter habilidades/efeitos? Material so de criacao nunca. */
    public boolean mayHaveAbilities() { return this != CRAFTING_MATERIAL; }

    /** E material (aparece no filtro de materiais e serve de ingrediente por natureza). */
    public boolean material() { return this != COMPLETE; }

    /** Ingrediente de criacao/fusao por natureza (uma completa so com {@code material.tags}). */
    public boolean ingredient() { return this != COMPLETE; }
}
