package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;

/**
 * Ponto de extensao de criacao/fusao (Etapa 4.18.0), campo opcional {@code material} da definicao. Nada consome isto
 * ainda: a Arcane Forge (Etapa 4.18.2) e a fusao cinematografica (4.18.3) vao ler {@code tags} (grupos de ingrediente
 * para receitas, ex.: {@code "cosmic_gem"}) e {@code set} (conjunto que, completo, forma um artefato). Uma reliquia
 * primaria ou secundaria completa tambem pode ser ingrediente futuro: basta declarar {@code tags}.
 *
 * @param tags grupos de ingrediente (texto livre, minusculo)
 * @param set  conjunto ao qual pertence (id livre), se houver
 */
public record RelicMaterialDef(List<String> tags, Optional<String> set) {
    public static final RelicMaterialDef NONE = new RelicMaterialDef(List.of(), Optional.empty());

    public static final Codec<RelicMaterialDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.listOf().optionalFieldOf("tags", List.of()).forGetter(RelicMaterialDef::tags),
            Codec.STRING.optionalFieldOf("set").forGetter(RelicMaterialDef::set)
    ).apply(i, RelicMaterialDef::new));

    public RelicMaterialDef { tags = List.copyOf(tags); }

    public boolean declared() { return !tags.isEmpty() || set.isPresent(); }
}
