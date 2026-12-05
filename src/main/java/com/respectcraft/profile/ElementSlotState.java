package com.respectcraft.profile;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Progresso de UM espaco elemental (Etapa 4.16): a arvore de qual Element ele guarda, os nos desbloqueados nela e
 * os pontos de habilidade efetivamente pagos por eles. O reembolso de uma troca de Element devolve exatamente
 * {@link #invested} (o que foi pago, mesmo que o custo dos nos mude depois). Nada de progresso de Elements
 * abandonados: quando o Element do espaco muda, o estado inteiro vira {@link #empty(String)}. Imutavel e puro.
 *
 * @param element  id completo do Element dono desta arvore ({@code ""} = espaco vazio)
 * @param skills   ids dos nos elementais desbloqueados (todos desta arvore)
 * @param invested pontos de habilidade pagos por {@code skills} (sempre {@code >= 0}; 0 sem nos)
 */
public record ElementSlotState(String element, List<String> skills, int invested) {
    public static final ElementSlotState EMPTY = new ElementSlotState("", List.of(), 0);
    /** Limite de nos por arvore na rede/save. */
    public static final int MAX_SKILLS = 128;

    public static final Codec<ElementSlotState> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("element", "").forGetter(ElementSlotState::element),
            Codec.STRING.listOf().optionalFieldOf("skills", List.of()).forGetter(ElementSlotState::skills),
            Codec.INT.optionalFieldOf("invested", 0).forGetter(ElementSlotState::invested)
    ).apply(i, ElementSlotState::new));

    public static final StreamCodec<ByteBuf, ElementSlotState> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(Element.MAX_ID_LENGTH), ElementSlotState::element,
            ByteBufCodecs.stringUtf8(256).apply(ByteBufCodecs.list(MAX_SKILLS)), ElementSlotState::skills,
            ByteBufCodecs.VAR_INT, ElementSlotState::invested,
            ElementSlotState::new);

    public ElementSlotState {
        element = element == null || element.length() > Element.MAX_ID_LENGTH ? "" : element;
        List<String> clean = new ArrayList<>();
        if (skills != null) for (String s : new LinkedHashSet<>(skills)) if (s != null && !s.isEmpty()) clean.add(s);
        // Espaco vazio nao tem nos nem pontos investidos.
        skills = element.isEmpty() ? List.of() : List.copyOf(clean);
        invested = skills.isEmpty() ? 0 : Math.max(0, invested);
    }

    public static ElementSlotState empty(String element) { return new ElementSlotState(element, List.of(), 0); }

    public boolean isEmpty() { return element.isEmpty(); }

    public boolean owns(String skill) { return skills.contains(skill); }

    /** Mais um no comprado nesta arvore, pagando {@code cost}. */
    public ElementSlotState withUnlocked(String skill, int cost) {
        List<String> next = new ArrayList<>(skills);
        next.add(skill);
        return new ElementSlotState(element, next, invested + Math.max(0, cost));
    }
}
