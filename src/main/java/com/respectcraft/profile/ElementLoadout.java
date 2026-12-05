package com.respectcraft.profile;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Parte elemental da ficha (Etapa 4.16, campo {@code elemental} do Codec de {@link CharacterProfile}; nome estavel):
 * os dois espacos elementais, as habilidades ativas equipadas e a finalizacao elemental escolhida. Imutavel e puro;
 * altere so por {@link CharacterProfile} / {@code ProfileService}.
 *
 * <p>Regras garantidas aqui e em {@link #bind}: espaco secundario trancado fica vazio; o mesmo Element nunca ocupa os
 * dois espacos; o espaco primario guarda sempre a arvore do Element ativo ({@code current_element}); uma arvore que
 * deixou de ser a do espaco e apagada <b>com reembolso integral</b> do que foi investido; habilidades equipadas e a
 * finalizacao escolhida so apontam para nos desbloqueados.
 *
 * @param secondaryUnlocked o espaco secundario ja foi liberado (progressao de fim de jogo, futura)
 * @param primary           arvore do Element primario
 * @param secondary         arvore do Element secundario ({@link ElementSlotState#EMPTY} enquanto trancado/vazio)
 * @param equipped          {@link #ACTIVE_SLOTS} ids de habilidades ativas equipadas ({@code ""} = vazio)
 * @param finisher          no de finalizacao elemental escolhido ({@code ""} = sorteio comum)
 */
public record ElementLoadout(boolean secondaryUnlocked, ElementSlotState primary, ElementSlotState secondary,
                             List<String> equipped, String finisher) {
    /** Espacos de habilidade ativa (teclas). */
    public static final int ACTIVE_SLOTS = 3;
    public static final ElementLoadout EMPTY = new ElementLoadout(false, ElementSlotState.EMPTY, ElementSlotState.EMPTY,
            List.of(), "");

    public static final Codec<ElementLoadout> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("secondary_unlocked", false).forGetter(ElementLoadout::secondaryUnlocked),
            ElementSlotState.CODEC.optionalFieldOf("primary", ElementSlotState.EMPTY).forGetter(ElementLoadout::primary),
            ElementSlotState.CODEC.optionalFieldOf("secondary", ElementSlotState.EMPTY).forGetter(ElementLoadout::secondary),
            Codec.STRING.listOf().optionalFieldOf("equipped", List.of()).forGetter(ElementLoadout::equipped),
            Codec.STRING.optionalFieldOf("finisher", "").forGetter(ElementLoadout::finisher)
    ).apply(i, ElementLoadout::new));

    public static final StreamCodec<ByteBuf, ElementLoadout> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, ElementLoadout::secondaryUnlocked,
            ElementSlotState.STREAM_CODEC, ElementLoadout::primary,
            ElementSlotState.STREAM_CODEC, ElementLoadout::secondary,
            ByteBufCodecs.stringUtf8(256).apply(ByteBufCodecs.list(ACTIVE_SLOTS)), ElementLoadout::equipped,
            ByteBufCodecs.stringUtf8(256), ElementLoadout::finisher,
            ElementLoadout::new);

    public ElementLoadout {
        primary = primary == null ? ElementSlotState.EMPTY : primary;
        secondary = secondary == null || !secondaryUnlocked ? ElementSlotState.EMPTY : secondary;
        // Equipadas: exatamente ACTIVE_SLOTS entradas, so nos desbloqueados, sem repetir o mesmo no.
        List<String> slots = new ArrayList<>();
        for (int i = 0; i < ACTIVE_SLOTS; i++) {
            String id = equipped != null && i < equipped.size() && equipped.get(i) != null ? equipped.get(i) : "";
            boolean owned = primary.owns(id) || secondary.owns(id);
            slots.add(!id.isEmpty() && owned && !slots.contains(id) ? id : "");
        }
        equipped = List.copyOf(slots);
        finisher = finisher == null || !(primary.owns(finisher) || secondary.owns(finisher)) ? "" : finisher;
    }

    public ElementSlotState slot(ElementSlot slot) { return slot == ElementSlot.PRIMARY ? primary : secondary; }

    /** Espaco disponivel para o jogador agora (o primario sempre; o secundario so liberado). */
    public boolean available(ElementSlot slot) { return slot == ElementSlot.PRIMARY || secondaryUnlocked; }

    public ElementLoadout with(ElementSlot slot, ElementSlotState state) {
        return slot == ElementSlot.PRIMARY ? new ElementLoadout(secondaryUnlocked, state, secondary, equipped, finisher)
                : new ElementLoadout(secondaryUnlocked, primary, state, equipped, finisher);
    }

    public boolean owns(String skill) { return skill != null && !skill.isEmpty() && (primary.owns(skill) || secondary.owns(skill)); }

    /** Espaco cuja arvore tem este no, ou null. */
    public ElementSlot slotOf(String skill) {
        if (primary.owns(skill)) return ElementSlot.PRIMARY;
        if (secondary.owns(skill)) return ElementSlot.SECONDARY;
        return null;
    }

    /** Espaco que guarda este Element, ou null. */
    public ElementSlot slotOfElement(String element) {
        if (element == null || element.isEmpty()) return null;
        if (element.equals(primary.element())) return ElementSlot.PRIMARY;
        if (element.equals(secondary.element())) return ElementSlot.SECONDARY;
        return null;
    }

    /** Todos os nos elementais desbloqueados (dos dois espacos). */
    public List<String> allSkills() {
        List<String> all = new ArrayList<>(primary.skills());
        all.addAll(secondary.skills());
        return all;
    }

    public ElementLoadout withEquipped(int index, String skill) {
        if (index < 0 || index >= ACTIVE_SLOTS) return this;
        List<String> next = new ArrayList<>(equipped);
        // Equipar algo que ja estava em outro espaco move a habilidade (nunca duplica).
        for (int i = 0; i < next.size(); i++) if (skill != null && !skill.isEmpty() && skill.equals(next.get(i))) next.set(i, "");
        next.set(index, skill == null ? "" : skill);
        return new ElementLoadout(secondaryUnlocked, primary, secondary, next, finisher);
    }

    public ElementLoadout withFinisher(String skill) {
        return new ElementLoadout(secondaryUnlocked, primary, secondary, equipped, skill == null ? "" : skill);
    }

    public ElementLoadout withSecondaryUnlocked(boolean unlocked) {
        return new ElementLoadout(unlocked, primary, secondary, equipped, finisher);
    }

    /** Roleta girada de novo: pontos sao recalculados do zero, entao as arvores so esvaziam (sem reembolso extra). */
    public ElementLoadout afterBirthReset() {
        return new ElementLoadout(secondaryUnlocked, ElementSlotState.EMPTY, ElementSlotState.empty(secondary.element()),
                List.of(), "");
    }

    /** Resultado de {@link #bind}: a parte elemental coerente e os pontos devolvidos por arvores apagadas. */
    public record Bound(ElementLoadout loadout, int refund) {}

    /**
     * Amarra a parte elemental ao Element ativo da ficha. Arvore primaria de outro Element (troca, migracao, ficha
     * sem nascimento) e arvore secundaria duplicada/trancada sao apagadas com reembolso integral de {@code invested}.
     * Idempotente: aplicar de novo devolve 0.
     */
    public static Bound bind(ElementLoadout loadout, String currentElement, boolean born) {
        ElementLoadout l = loadout == null ? EMPTY : loadout;
        String target = born && currentElement != null ? currentElement : "";
        int refund = 0;
        ElementSlotState primary = l.primary();
        if (!primary.element().equals(target)) {
            refund += primary.invested();
            primary = ElementSlotState.empty(target);
        }
        ElementSlotState secondary = l.secondary();
        if (!secondary.isEmpty() && (!born || secondary.element().equals(target))) {
            refund += secondary.invested();
            secondary = ElementSlotState.EMPTY;
        }
        if (primary == l.primary() && secondary == l.secondary()) return new Bound(l, 0);
        return new Bound(new ElementLoadout(l.secondaryUnlocked(), primary, secondary, l.equipped(), l.finisher()), refund);
    }
}
