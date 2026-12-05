package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/**
 * Definicao compartilhada de um TIPO de reliquia (Etapa 4.14). Dados puros, lidos de
 * {@code data/<ns>/relics/<caminho>.json} (listados em {@code data/<ns>/relics/index.json}) por {@link Relics}, ou
 * registrados em codigo. Cada copia individual e uma {@link RelicInstance} independente.
 *
 * <p>Textos: nome {@code relic.<ns>.<caminho com '.'>}, descricao {@code ...desc}, lore {@code ...lore}, habilidades
 * {@code ...ability.<id>} e {@code ...ability.<id>.desc} ({@code en_us.json}).
 *
 * @param id              id estavel (gravado em toda copia; nao renomear)
 * @param version         versao da definicao: copias antigas sao migradas ({@link RelicMigration}) quando ela sobe
 * @param rarity          dificuldade de obter o tipo
 * @param classification  categoria livre ({@code offense}, {@code defense}, {@code mobility}, ...): filtros e sinergias
 * @param stats           propriedades sorteaveis
 * @param abilities       habilidades
 * @param stacking        copias equipadas do mesmo tipo
 * @param equipConditions condicoes para equipar
 * @param synergies       sinergias com outras reliquias equipadas
 * @param progression     progresso opcional da copia
 * @param acquisition     como o tipo e obtido
 * @param origin          convencao da realidade de origem
 * @param cosmetic        variacao cosmetica por copia
 * @param visual          icone e elementos fisicos no jogador
 * @param qualityBands    faixas de qualidade (padrao {@link RelicQuality#DEFAULT_BANDS})
 * @param conditionalBonuses modificadores condicionais de stats (JSON {@code conditional})
 */
public record RelicDefinition(ResourceLocation id, int version, RelicRarity rarity, String classification,
                              List<RelicStatDef> stats, List<RelicAbilityDef> abilities, RelicStacking stacking,
                              List<RelicCondition> equipConditions, List<RelicSynergy> synergies,
                              Optional<RelicProgressionDef> progression, RelicAcquisitionDef acquisition,
                              RelicOriginDef origin, RelicCosmeticDef cosmetic, RelicVisualDef visual,
                              List<RelicQuality.Band> qualityBands, List<RelicConditionalBonus> conditionalBonuses,
                              Design design) {
    /**
     * Estado de projeto do tipo (Etapa 4.17), mostrado com honestidade no menu K e nos comandos: {@code functional}
     * (mecanica final), {@code prototype} (mecanica real, numeros provisorios), {@code placeholder} (efeito simples
     * provisorio; a mecanica do conceito nao existe) ou {@code concept} (sem efeito). {@code pack} = pacote de conteudo
     * que trouxe a reliquia ({@code ""} = definicao do proprio namespace), usado para desligar o pacote inteiro.
     */
    public record Design(String status, String pack) {
        public static final Design FUNCTIONAL = new Design("functional", "");
        public static final Codec<Design> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.optionalFieldOf("status", "functional").forGetter(Design::status),
                Codec.STRING.optionalFieldOf("pack", "").forGetter(Design::pack)).apply(i, Design::new));

        public boolean implemented() { return "functional".equals(status) || "prototype".equals(status); }
    }

    public RelicDefinition(ResourceLocation id, int version, RelicRarity rarity, String classification,
                           List<RelicStatDef> stats, List<RelicAbilityDef> abilities, RelicStacking stacking,
                           List<RelicCondition> equipConditions, List<RelicSynergy> synergies,
                           Optional<RelicProgressionDef> progression, RelicAcquisitionDef acquisition,
                           RelicOriginDef origin, RelicCosmeticDef cosmetic, RelicVisualDef visual,
                           List<RelicQuality.Band> qualityBands, List<RelicConditionalBonus> conditionalBonuses) {
        this(id, version, rarity, classification, stats, abilities, stacking, equipConditions, synergies, progression,
                acquisition, origin, cosmetic, visual, qualityBands, conditionalBonuses, Design.FUNCTIONAL);
    }

    // RecordCodecBuilder aceita no maximo 16 campos: o "design" entra por um segundo MapCodec (Codec.mapPair).
    private static final com.mojang.serialization.MapCodec<RelicDefinition> CORE = RecordCodecBuilder.<RelicDefinition>mapCodec(i -> i.group(
            ResourceLocation.CODEC.fieldOf("id").forGetter(RelicDefinition::id),
            Codec.INT.optionalFieldOf("version", 1).forGetter(RelicDefinition::version),
            RelicRarity.CODEC.optionalFieldOf("rarity", RelicRarity.COMMON).forGetter(RelicDefinition::rarity),
            Codec.STRING.optionalFieldOf("classification", "artifact").forGetter(RelicDefinition::classification),
            RelicStatDef.CODEC.listOf().optionalFieldOf("stats", List.of()).forGetter(RelicDefinition::stats),
            RelicAbilityDef.CODEC.listOf().optionalFieldOf("abilities", List.of()).forGetter(RelicDefinition::abilities),
            RelicStacking.CODEC.optionalFieldOf("stacking", RelicStacking.DEFAULT).forGetter(RelicDefinition::stacking),
            RelicCondition.CODEC.listOf().optionalFieldOf("equip_conditions", List.of()).forGetter(RelicDefinition::equipConditions),
            RelicSynergy.CODEC.listOf().optionalFieldOf("synergies", List.of()).forGetter(RelicDefinition::synergies),
            RelicProgressionDef.CODEC.optionalFieldOf("progression").forGetter(RelicDefinition::progression),
            RelicAcquisitionDef.CODEC.optionalFieldOf("acquisition", RelicAcquisitionDef.DEV).forGetter(RelicDefinition::acquisition),
            RelicOriginDef.CODEC.optionalFieldOf("origin", RelicOriginDef.DEFAULT).forGetter(RelicDefinition::origin),
            RelicCosmeticDef.CODEC.optionalFieldOf("cosmetic", RelicCosmeticDef.DEFAULT).forGetter(RelicDefinition::cosmetic),
            RelicVisualDef.CODEC.optionalFieldOf("visual", RelicVisualDef.NONE).forGetter(RelicDefinition::visual),
            RelicQuality.Band.CODEC.listOf().optionalFieldOf("quality_bands", RelicQuality.DEFAULT_BANDS).forGetter(RelicDefinition::qualityBands),
            RelicConditionalBonus.CODEC.listOf().optionalFieldOf("conditional", List.of()).forGetter(RelicDefinition::conditionalBonuses)
    ).apply(i, RelicDefinition::new));

    public static final Codec<RelicDefinition> CODEC = Codec.mapPair(CORE, Design.CODEC.optionalFieldOf("design", Design.FUNCTIONAL))
            .xmap(p -> p.getFirst().withDesign(p.getSecond()), d -> com.mojang.datafixers.util.Pair.of(d, d.design()))
            .codec().validate(d -> d.problem() == null ? DataResult.success(d) : DataResult.error(d::problem));

    public RelicDefinition withDesign(Design d) {
        return new RelicDefinition(id, version, rarity, classification, stats, abilities, stacking, equipConditions, synergies,
                progression, acquisition, origin, cosmetic, visual, qualityBands, conditionalBonuses, d);
    }

    public RelicDefinition {
        stats = List.copyOf(stats);
        abilities = List.copyOf(abilities);
        equipConditions = List.copyOf(equipConditions);
        synergies = List.copyOf(synergies);
        qualityBands = List.copyOf(qualityBands);
        conditionalBonuses = List.copyOf(conditionalBonuses);
    }

    /** Coerencia entre as partes (ids unicos, stats referenciados existem...). {@code null} = ok. */
    public String problem() {
        if (version < 1) return "version must be >= 1";
        Set<String> statIds = new HashSet<>();
        for (RelicStatDef s : stats) if (!statIds.add(s.id())) return "duplicate stat id " + s.id();
        Set<String> abilityIds = new HashSet<>();
        for (RelicAbilityDef a : abilities) {
            if (!abilityIds.add(a.id())) return "duplicate ability id " + a.id();
            if (a.cooldownStat().isPresent() && !statIds.contains(a.cooldownStat().get())) return "ability " + a.id() + ": unknown cooldown_stat";
            if (a.chargesStat().isPresent() && !statIds.contains(a.chargesStat().get())) return "ability " + a.id() + ": unknown charges_stat";
            int max = progression.map(RelicProgressionDef::maxLevel).orElse(1);
            if (a.unlockLevel() > max) return "ability " + a.id() + ": unlock_level above the max level";
        }
        for (RelicSynergy s : synergies) if (!statIds.contains(s.stat())) return "synergy: unknown stat " + s.stat();
        for (RelicConditionalBonus c : conditionalBonuses) if (!statIds.contains(c.stat())) return "conditional: unknown stat " + c.stat();
        if (qualityBands.isEmpty() || qualityBands.stream().noneMatch(b -> b.min() <= 0)) return "quality_bands must start at 0";
        Set<String> elementIds = new HashSet<>();
        for (RelicVisualDef.Element e : visual.elements()) if (!elementIds.add(e.id())) return "duplicate visual element " + e.id();
        return null;
    }

    public Optional<RelicStatDef> stat(String id) {
        for (RelicStatDef s : stats) if (s.id().equals(id)) return Optional.of(s);
        return Optional.empty();
    }

    public Optional<RelicAbilityDef> ability(String id) {
        for (RelicAbilityDef a : abilities) if (a.id().equals(id)) return Optional.of(a);
        return Optional.empty();
    }

    public String translationKey() { return "relic." + id.getNamespace() + "." + id.getPath().replace('/', '.'); }
    public String abilityKey(String ability) { return translationKey() + ".ability." + ability; }
}
