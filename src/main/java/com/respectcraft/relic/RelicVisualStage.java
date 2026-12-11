package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Estagio visual de uma copia pelo progresso (Etapa 4.18.1): so apresentacao, nunca jogabilidade. O servidor resolve o
 * estagio ({@link RelicProgression#visualStage}) e manda so o indice no visual publico; o cliente aplica sobre os
 * elementos ja definidos em {@code visual} (sem PNG por copia, sem modelo novo):
 * <ul>
 *   <li>{@code elements}: ids dos elementos visuais desenhados neste estagio (vazio = todos) — troca de variante de
 *       modelo/textura/animacao entre elementos ja declarados;</li>
 *   <li>{@code emissive}: multiplicador do brilho (0..3); {@code scale}: multiplicador da escala (0,5..2);
 *       {@code spin}: multiplicador do giro (0..4);</li>
 *   <li>{@code tint} + {@code tint_strength}: mistura a cor da gema com esta cor (0..1).</li>
 * </ul>
 * Requisitos (todos): {@code level}, {@code rank}, {@code specialization}. O ultimo estagio da lista com os requisitos
 * cumpridos vence. Visibilidade cosmetica continua do dono: reliquia escondida nunca reaparece por subir de nivel.
 */
public record RelicVisualStage(String id, int level, Optional<String> rank, Optional<String> specialization, List<String> elements,
                               float emissive, float scale, float spin, Optional<Integer> tint, float tintStrength) {
    public static final Codec<RelicVisualStage> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(RelicVisualStage::id),
            Codec.INT.optionalFieldOf("level", 1).forGetter(RelicVisualStage::level),
            Codec.STRING.optionalFieldOf("rank").forGetter(RelicVisualStage::rank),
            Codec.STRING.optionalFieldOf("specialization").forGetter(RelicVisualStage::specialization),
            Codec.STRING.listOf().optionalFieldOf("elements", List.of()).forGetter(RelicVisualStage::elements),
            Codec.FLOAT.optionalFieldOf("emissive", 1F).forGetter(RelicVisualStage::emissive),
            Codec.FLOAT.optionalFieldOf("scale", 1F).forGetter(RelicVisualStage::scale),
            Codec.FLOAT.optionalFieldOf("spin", 1F).forGetter(RelicVisualStage::spin),
            RelicCodecs.COLOR.optionalFieldOf("tint").forGetter(RelicVisualStage::tint),
            Codec.FLOAT.optionalFieldOf("tint_strength", 0.5F).forGetter(RelicVisualStage::tintStrength)
    ).apply(i, RelicVisualStage::new));

    public RelicVisualStage {
        if (rank == null) rank = Optional.empty();
        if (specialization == null) specialization = Optional.empty();
        if (tint == null) tint = Optional.empty();
        elements = List.copyOf(elements);
    }

    String problem(int maxLevel, Set<String> ranks, Set<String> specs) {
        String w = "visual stage " + id + ": ";
        if (!id.matches("[a-z0-9_]+")) return w + "id must be [a-z0-9_]+";
        if (level < 1 || level > maxLevel) return w + "level must be in [1, max_level]";
        if (rank.isPresent() && !ranks.contains(rank.get())) return w + "unknown rank " + rank.get();
        if (specialization.isPresent() && !specs.contains(specialization.get())) return w + "unknown specialization " + specialization.get();
        if (!(emissive >= 0 && emissive <= 3)) return w + "emissive must be in [0, 3]";
        if (!(scale >= 0.5F && scale <= 2F)) return w + "scale must be in [0.5, 2]";
        if (!(spin >= 0 && spin <= 4)) return w + "spin must be in [0, 4]";
        if (!(tintStrength >= 0 && tintStrength <= 1)) return w + "tint_strength must be in [0, 1]";
        return null;
    }

    /** Elemento desenhado neste estagio? */
    public boolean draws(String element) { return elements.isEmpty() || elements.contains(element); }

    /** Requisitos cumpridos para este nivel e estas especializacoes. */
    public boolean reached(RelicProgressionDef def, int lvl, Set<String> chosen) {
        if (lvl < level) return false;
        if (rank.isPresent() && lvl < def.rankLevel(rank.get())) return false;
        return specialization.isEmpty() || chosen.contains(specialization.get());
    }
}
