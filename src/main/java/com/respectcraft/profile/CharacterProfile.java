package com.respectcraft.profile;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Ficha do personagem (persistida, copiada na morte): nascimento, atributos e habilidades compradas.
 * Imutavel; altere so por {@link ProfileService}. Nomes de campos do Codec sao estaveis.
 *
 * @param born          a roleta de nascimento ja foi girada
 * @param origin        id de {@link BirthOrigin}: so fichas anteriores a Etapa 4.7 (origem social legada, mantida
 *                      como esta); vazio em nascimentos novos e antes do nascimento
 * @param attributes    um valor por {@link CharacterAttribute}, na ordem do enum
 * @param rerolls       novas tentativas de roleta restantes
 * @param rollCount     quantas vezes a roleta ja girou (a tela anima quando muda)
 * @param skillPoints   pontos de habilidade disponiveis
 * @param levelRewarded maior nivel de XP vanilla que ja rendeu pontos
 * @param skills        ids das habilidades compradas
 * @param birthElement   id completo do {@link Element} sorteado no nascimento (Etapa 4.14; vazio antes do nascimento,
 *                       em fichas anteriores a Etapa 4.7 e enquanto uma migracao estiver pendente)
 * @param currentElement id do Element ativo. Hoje sempre igual ao de nascimento; existe para a futura troca
 *                       no fim de jogo (nao implementada). Vazio = o de nascimento.
 * @param elementMigration migracao pendente de uma Speciality antiga ({@link CoreRebirthMigration}): id da raridade a
 *                       preservar, {@code any}, ou vazio. Resolvida pelo servidor no login.
 */
public record CharacterProfile(boolean born, String origin, List<Integer> attributes, int rerolls, int rollCount,
                               int skillPoints, int levelRewarded, List<String> skills,
                               String birthElement, String currentElement, String elementMigration,
                               ElementLoadout elemental) {
    public static final CharacterProfile DEFAULT = new CharacterProfile(false, "", defaultAttributes(), 0, 0, 0, 0, List.of());
    /** Limite do id de Element na rede. */
    private static final int MAX_ID_LENGTH = Element.MAX_ID_LENGTH;

    public static final Codec<CharacterProfile> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("born", false).forGetter(CharacterProfile::born),
            // Ids de origem aposentados sao convertidos na leitura (LegacyOriginIds).
            Codec.STRING.xmap(LegacyOriginIds::migrate, id -> id).optionalFieldOf("origin", "").forGetter(CharacterProfile::origin),
            Codec.INT.listOf().optionalFieldOf("attributes", defaultAttributes()).forGetter(CharacterProfile::attributes),
            Codec.INT.optionalFieldOf("rerolls", 0).forGetter(CharacterProfile::rerolls),
            Codec.INT.optionalFieldOf("roll_count", 0).forGetter(CharacterProfile::rollCount),
            Codec.INT.optionalFieldOf("skill_points", 0).forGetter(CharacterProfile::skillPoints),
            Codec.INT.optionalFieldOf("level_rewarded", 0).forGetter(CharacterProfile::levelRewarded),
            Codec.STRING.listOf().optionalFieldOf("skills", List.of()).forGetter(CharacterProfile::skills),
            // Etapa 4.14: Elements. Fichas sem nenhum dos campos continuam com a origem social legada.
            Codec.STRING.optionalFieldOf("birth_element", "").forGetter(CharacterProfile::birthElement),
            Codec.STRING.optionalFieldOf("current_element", "").forGetter(CharacterProfile::currentElement),
            Codec.STRING.optionalFieldOf("element_migration", "").forGetter(CharacterProfile::elementMigration),
            // Etapa 4.16: arvores elementais, espaco secundario, habilidades ativas equipadas e finalizacao escolhida.
            ElementLoadout.CODEC.optionalFieldOf("elemental", ElementLoadout.EMPTY).forGetter(CharacterProfile::elemental),
            // Campos aposentados (ate 0.5.7): so lidos, para a migracao; nunca mais gravados.
            Codec.STRING.optionalFieldOf("birth_speciality", "").forGetter(p -> ""),
            Codec.STRING.optionalFieldOf("current_speciality", "").forGetter(p -> "")
            // "birth_traits" (Etapas 4.5 a 4.14) nao e mais declarado: o Codec ignora o campo na leitura e a ficha
            // volta a ser gravada sem ele (tracos descartados com seguranca, Etapa 4.14.1).
    ).apply(i, CharacterProfile::fromSave));

    /**
     * Leitura do save com a migracao do Core Rebirth ({@link CoreRebirthMigration}): habilidades removidas saem e
     * devolvem os pontos e uma Speciality antiga vira migracao pendente (so a raridade e preservada). Tracos de
     * nascimento gravados sao ignorados (nao ha campo para eles). Nada e sorteado aqui. Idempotente.
     */
    private static CharacterProfile fromSave(boolean born, String origin, List<Integer> attributes, int rerolls,
            int rollCount, int skillPoints, int levelRewarded, List<String> skills,
            String birthElement, String currentElement, String elementMigration, ElementLoadout elemental,
            String legacyBirth, String legacyCurrent) {
        int refund = CoreRebirthMigration.refundFor(skills);
        List<String> keptSkills = refund == 0 ? skills : CoreRebirthMigration.withoutRemovedSkills(skills);
        String pending = elementMigration;
        if (pending.isEmpty()) pending = CoreRebirthMigration.pendingFor(birthElement, legacyBirth, legacyCurrent);
        String activeElement = (currentElement == null || currentElement.isEmpty()) ? (birthElement == null ? "" : birthElement) : currentElement;
        ElementLoadout.Bound bound = ElementLoadout.bind(elemental, activeElement, born);
        return new CharacterProfile(born, origin, attributes, rerolls, rollCount,
                skillPoints + refund + bound.refund(), levelRewarded,
                keptSkills, birthElement, currentElement, pending, bound.loadout());
    }

    public static final StreamCodec<ByteBuf, CharacterProfile> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public CharacterProfile decode(ByteBuf buf) {
            boolean born = ByteBufCodecs.BOOL.decode(buf);
            String origin = ByteBufCodecs.STRING_UTF8.decode(buf);
            List<Integer> attributes = ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(16)).decode(buf);
            int rerolls = ByteBufCodecs.VAR_INT.decode(buf);
            int rollCount = ByteBufCodecs.VAR_INT.decode(buf);
            int points = ByteBufCodecs.VAR_INT.decode(buf);
            int level = ByteBufCodecs.VAR_INT.decode(buf);
            List<String> skills = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(512)).decode(buf);
            String birthElement = ByteBufCodecs.stringUtf8(MAX_ID_LENGTH).decode(buf);
            String currentElement = ByteBufCodecs.stringUtf8(MAX_ID_LENGTH).decode(buf);
            String migration = ByteBufCodecs.stringUtf8(MAX_ID_LENGTH).decode(buf);
            ElementLoadout elemental = ElementLoadout.STREAM_CODEC.decode(buf);
            return new CharacterProfile(born, origin, attributes, rerolls, rollCount, points, level, skills,
                    birthElement, currentElement, migration, elemental);
        }

        @Override
        public void encode(ByteBuf buf, CharacterProfile p) {
            ByteBufCodecs.BOOL.encode(buf, p.born());
            ByteBufCodecs.STRING_UTF8.encode(buf, p.origin());
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(16)).encode(buf, p.attributes());
            ByteBufCodecs.VAR_INT.encode(buf, p.rerolls());
            ByteBufCodecs.VAR_INT.encode(buf, p.rollCount());
            ByteBufCodecs.VAR_INT.encode(buf, p.skillPoints());
            ByteBufCodecs.VAR_INT.encode(buf, p.levelRewarded());
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(512)).encode(buf, p.skills());
            ByteBufCodecs.stringUtf8(MAX_ID_LENGTH).encode(buf, p.birthElement());
            ByteBufCodecs.stringUtf8(MAX_ID_LENGTH).encode(buf, p.currentElement());
            ByteBufCodecs.stringUtf8(MAX_ID_LENGTH).encode(buf, p.elementMigration());
            ElementLoadout.STREAM_CODEC.encode(buf, p.elemental());
        }
    };

    public CharacterProfile {
        attributes = normalize(attributes);
        skills = List.copyOf(new LinkedHashSet<>(skills));
        // Regra da Etapa 3.1: no maximo um novo giro, e so depois do nascimento (fichas antigas sao corrigidas).
        rerolls = born ? Math.max(0, Math.min(BirthRoulette.FREE_REROLLS, rerolls)) : 0;
        skillPoints = Math.max(0, skillPoints);
        levelRewarded = Math.max(0, levelRewarded);
        origin = origin == null ? "" : origin;
        birthElement = birthElement == null || birthElement.length() > MAX_ID_LENGTH ? "" : birthElement;
        currentElement = currentElement == null || currentElement.length() > MAX_ID_LENGTH ? "" : currentElement;
        // Sem troca registrada, a Element ativa e a de nascimento.
        if (currentElement.isEmpty()) currentElement = birthElement;
        // Migracao so faz sentido sem Element e com nascimento; id invalido vira "chances normais".
        elementMigration = elementMigration == null || !born || !birthElement.isEmpty() ? ""
                : elementMigration.isEmpty() || CoreRebirthMigration.rarityOf(elementMigration) != null
                        || CoreRebirthMigration.ANY_RARITY.equals(elementMigration) ? elementMigration : CoreRebirthMigration.ANY_RARITY;
        // Etapa 4.16: amarra o espaco primario ao Element ativo e garante invariantes do espaco secundario.
        elemental = ElementLoadout.bind(elemental, currentElement, born).loadout();
    }

    /** Ficha sem Element (anterior a Etapa 4.7, ou ainda sem nascimento). */
    public CharacterProfile(boolean born, String origin, List<Integer> attributes, int rerolls, int rollCount,
                            int skillPoints, int levelRewarded, List<String> skills) {
        this(born, origin, attributes, rerolls, rollCount, skillPoints, levelRewarded, skills, "", "", "", ElementLoadout.EMPTY);
    }

    /** Ficha sem migracao pendente e sem progresso elemental. */
    public CharacterProfile(boolean born, String origin, List<Integer> attributes, int rerolls, int rollCount,
                            int skillPoints, int levelRewarded, List<String> skills,
                            String birthElement, String currentElement) {
        this(born, origin, attributes, rerolls, rollCount, skillPoints, levelRewarded, skills, birthElement,
                currentElement, "", ElementLoadout.EMPTY);
    }

    /** Ficha sem progresso elemental (compatibilidade com construtores da 4.14). */
    public CharacterProfile(boolean born, String origin, List<Integer> attributes, int rerolls, int rollCount,
                            int skillPoints, int levelRewarded, List<String> skills,
                            String birthElement, String currentElement, String elementMigration) {
        this(born, origin, attributes, rerolls, rollCount, skillPoints, levelRewarded, skills, birthElement,
                currentElement, elementMigration, ElementLoadout.EMPTY);
    }

    private static List<Integer> defaultAttributes() {
        List<Integer> list = new ArrayList<>();
        for (int i = 0; i < CharacterAttribute.values().length; i++) list.add(CharacterAttribute.BASE);
        return List.copyOf(list);
    }

    /** Lista com exatamente um valor valido por atributo (dados antigos ou corrompidos sao corrigidos). */
    private static List<Integer> normalize(List<Integer> raw) {
        List<Integer> list = new ArrayList<>();
        for (int i = 0; i < CharacterAttribute.values().length; i++) {
            list.add(raw != null && i < raw.size() && raw.get(i) != null
                    ? CharacterAttribute.clamp(raw.get(i)) : CharacterAttribute.BASE);
        }
        return List.copyOf(list);
    }

    public int attribute(CharacterAttribute attribute) { return attributes.get(attribute.ordinal()); }

    /** Origem social legada (so fichas anteriores a Etapa 4.7); null em nascimentos novos. */
    public BirthOrigin originOrNull() { return BirthOrigin.byId(origin); }

    /** Element sorteado no nascimento; null em fichas antigas, antes do nascimento ou com id desconhecido. */
    public Element birthElementOrNull() { return Element.byId(birthElement); }

    /** Element primario ativo; null como em {@link #birthElementOrNull}. */
    public Element elementOrNull() { return Element.byId(currentElement); }

    /** Element secundario ativo (null se trancado, vazio ou desconhecido). */
    public Element secondaryElementOrNull() {
        return elemental.secondaryUnlocked() ? Element.byId(elemental.secondary().element()) : null;
    }

    /** Element equipado no espaco indicado, ou null. */
    public Element elementOf(ElementSlot slot) {
        return slot == ElementSlot.PRIMARY ? elementOrNull() : secondaryElementOrNull();
    }

    /** O jogador tem este Element equipado em qualquer espaco disponivel (primario ou secundario liberado)? */
    public boolean hasElement(String elementId) {
        String key = Element.normalizeId(elementId);
        if (key == null || !born) return false;
        return elemental.slotOfElement(key) != null;
    }

    /** Ja nasceu e tem um resultado conhecido para mostrar: uma Element ou, em ficha antiga, a origem legada. */
    public boolean hasBirthResult() { return born && (elementOrNull() != null || originOrNull() != null); }

    /** Pode pedir o (unico) novo giro? */
    public boolean canReroll() { return born && rerolls > 0; }

    /** Possui a habilidade (convencional ou de qualquer espaco elemental ativo)? */
    public boolean hasSkill(String id) { return skills.contains(id) || elemental.owns(id); }

    /** Todas as habilidades compradas (convencionais + elementais ativas). */
    public List<String> allSkills() {
        List<String> all = new ArrayList<>(skills);
        all.addAll(elemental.allSkills());
        return List.copyOf(all);
    }

    /** Conjunto de todas as habilidades compradas (convencionais + elementais ativas). */
    public Set<String> skillSet() {
        Set<String> set = new LinkedHashSet<>(skills);
        set.addAll(elemental.allSkills());
        return set;
    }

    /**
     * Nascimento confirmado: ja nasceu e nao ha mais novo giro (gastou o unico ou confirmou com Continuar).
     * Fichas antigas com o novo giro guardado continuam podendo usa-lo uma vez.
     */
    public boolean birthConfirmed() { return born && rerolls == 0; }

    /** Confirma o resultado atual: o novo giro restante e descartado (nao volta mais). */
    public CharacterProfile confirmBirth() {
        return new CharacterProfile(born, origin, attributes, 0, rollCount, skillPoints, levelRewarded, skills,
                birthElement, currentElement, elementMigration, elemental);
    }

    public CharacterProfile withBirth(BirthRoulette.Result result, int rerollsLeft) {
        List<Integer> values = new ArrayList<>();
        for (int value : result.attributes()) values.add(value);
        int startPoints = BirthRoulette.startingSkillPoints(result.attributes()[CharacterAttribute.INTELIGENCIA.ordinal()]);
        // Re-girar devolve os pontos gastos: as habilidades sao zeradas junto com os atributos. Nascimento novo nao
        // tem origem social: o Element sorteado vale para o nascimento e como ativo.
        String element = result.element().id();
        return new CharacterProfile(true, "", values, rerollsLeft, rollCount + 1,
                startPoints + Math.max(0, levelRewarded), levelRewarded, List.of(), element, element, "",
                elemental.afterBirthReset());
    }

    /** Uma Speciality antiga espera virar Element ({@link CoreRebirthMigration}). */
    public boolean hasPendingElementMigration() { return born && !elementMigration.isEmpty(); }

    /**
     * Conclui a migracao: grava o Element sorteado (de nascimento e ativo) e mais nada. Atributos,
     * habilidades, pontos, origem e o novo giro ficam intactos; {@code rollCount} nao anda (nao foi um giro).
     */
    public CharacterProfile withMigratedElement(Element element) {
        return new CharacterProfile(born, origin, attributes, rerolls, rollCount, skillPoints, levelRewarded, skills,
                element.id(), element.id(), "", elemental);
    }

    public CharacterProfile withSkills(List<String> newSkills, int newPoints) {
        return new CharacterProfile(born, origin, attributes, rerolls, rollCount, newPoints, levelRewarded, newSkills,
                birthElement, currentElement, elementMigration, elemental);
    }

    /** Compra um no elemental no espaco indicado, registrando o custo pago para reembolso integral futuro. */
    public CharacterProfile withElementalSkill(ElementSlot slot, String skillId, int cost) {
        ElementSlotState updated = elemental.slot(slot).withUnlocked(skillId, cost);
        return new CharacterProfile(born, origin, attributes, rerolls, rollCount,
                Math.max(0, skillPoints - cost), levelRewarded, skills,
                birthElement, currentElement, elementMigration, elemental.with(slot, updated));
    }

    public CharacterProfile withElementalLoadout(ElementLoadout nextLoadout) {
        return new CharacterProfile(born, origin, attributes, rerolls, rollCount, skillPoints, levelRewarded, skills,
                birthElement, currentElement, elementMigration, nextLoadout);
    }

    /** Libera ou tranca o espaco secundario (trancar devolve os pontos investidos nele). */
    public CharacterProfile withSecondaryUnlocked(boolean unlocked) {
        if (unlocked == elemental.secondaryUnlocked()) return this;
        int refund = unlocked ? 0 : elemental.secondary().invested();
        return new CharacterProfile(born, origin, attributes, rerolls, rollCount,
                skillPoints + refund, levelRewarded, skills,
                birthElement, currentElement, elementMigration, elemental.withSecondaryUnlocked(unlocked));
    }

    public CharacterProfile withPoints(int newPoints, int newLevelRewarded) {
        return new CharacterProfile(born, origin, attributes, rerolls, rollCount, newPoints, newLevelRewarded, skills,
                birthElement, currentElement, elementMigration, elemental);
    }

    /** Resultado da substituicao atomica de Element ({@link #replaceElement}). */
    public enum ReplaceOutcome {
        REPLACED,
        NOT_BORN,
        SLOT_LOCKED,
        INVALID_ELEMENT,
        SAME_ELEMENT,
        DUPLICATE_ELEMENT
    }

    public record ReplaceResult(ReplaceOutcome outcome, CharacterProfile profile, int refundedPoints,
                                List<String> removedSkills) {
        public boolean succeeded() { return outcome == ReplaceOutcome.REPLACED; }
    }

    /**
     * Operacao pura e atomica de substituicao de Element (Etapa 4.16):
     * remove todos os desbloqueios da arvore substituida, reembolsa 100% dos Skill Points efetivamente investidos
     * nela, limpa habilidades ativas equipadas e finalizacao daquela arvore, preserva atributos, nivel, habilidades
     * convencionais e o outro espaco elemental intactos. Repetir o pedido com o mesmo Element devolve
     * {@link ReplaceOutcome#SAME_ELEMENT} sem alterar pontos (resistente a duplicacao).
     */
    public ReplaceResult replaceElement(ElementSlot slot, String rawNewElementId) {
        if (!born) return new ReplaceResult(ReplaceOutcome.NOT_BORN, this, 0, List.of());
        if (slot == null || !elemental.available(slot)) {
            return new ReplaceResult(ReplaceOutcome.SLOT_LOCKED, this, 0, List.of());
        }
        String newElement;
        if (rawNewElementId == null || rawNewElementId.isEmpty()) {
            if (slot == ElementSlot.PRIMARY) return new ReplaceResult(ReplaceOutcome.INVALID_ELEMENT, this, 0, List.of());
            newElement = "";
        } else {
            newElement = Element.normalizeId(rawNewElementId);
            if (newElement == null) return new ReplaceResult(ReplaceOutcome.INVALID_ELEMENT, this, 0, List.of());
        }
        ElementSlotState current = elemental.slot(slot);
        if (newElement.equals(current.element())) {
            return new ReplaceResult(ReplaceOutcome.SAME_ELEMENT, this, 0, List.of());
        }
        ElementSlot other = slot == ElementSlot.PRIMARY ? ElementSlot.SECONDARY : ElementSlot.PRIMARY;
        if (!newElement.isEmpty() && newElement.equals(elemental.slot(other).element())) {
            return new ReplaceResult(ReplaceOutcome.DUPLICATE_ELEMENT, this, 0, List.of());
        }
        int refund = current.invested();
        List<String> removed = List.copyOf(current.skills());
        ElementLoadout nextLoadout = elemental.with(slot, ElementSlotState.empty(newElement));
        String nextCurrent = slot == ElementSlot.PRIMARY ? newElement : currentElement;
        CharacterProfile next = new CharacterProfile(born, origin, attributes, rerolls, rollCount,
                skillPoints + refund, levelRewarded, skills,
                birthElement, nextCurrent, elementMigration, nextLoadout);
        return new ReplaceResult(ReplaceOutcome.REPLACED, next, refund, removed);
    }
}
