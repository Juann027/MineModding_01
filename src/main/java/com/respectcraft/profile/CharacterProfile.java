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
 * @param traits        ids dos {@link BirthTrait} sorteados no nascimento (Etapa 4.5; vazio em fichas anteriores)
 * @param birthElement   id completo do {@link Element} sorteado no nascimento (Etapa 4.14; vazio antes do nascimento,
 *                       em fichas anteriores a Etapa 4.7 e enquanto uma migracao estiver pendente)
 * @param currentElement id do Element ativo. Hoje sempre igual ao de nascimento; existe para a futura troca
 *                       no fim de jogo (nao implementada). Vazio = o de nascimento.
 * @param elementMigration migracao pendente de uma Speciality antiga ({@link CoreRebirthMigration}): id da raridade a
 *                       preservar, {@code any}, ou vazio. Resolvida pelo servidor no login.
 */
public record CharacterProfile(boolean born, String origin, List<Integer> attributes, int rerolls, int rollCount,
                               int skillPoints, int levelRewarded, List<String> skills, List<String> traits,
                               String birthElement, String currentElement, String elementMigration) {
    /** Limite de tracos guardados/enviados (protege o pacote; o sorteio usa {@link BirthTrait#PER_BIRTH}). */
    public static final int MAX_TRAITS = 8;
    public static final CharacterProfile DEFAULT = new CharacterProfile(false, "", defaultAttributes(), 0, 0, 0, 0, List.of(), List.of());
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
            // Etapa 4.5: fichas antigas nao tem o campo e carregam sem tracos (estado neutro).
            Codec.STRING.listOf().optionalFieldOf("birth_traits", List.of()).forGetter(CharacterProfile::traits),
            // Etapa 4.14: Elements. Fichas sem nenhum dos campos continuam com a origem social legada.
            Codec.STRING.optionalFieldOf("birth_element", "").forGetter(CharacterProfile::birthElement),
            Codec.STRING.optionalFieldOf("current_element", "").forGetter(CharacterProfile::currentElement),
            Codec.STRING.optionalFieldOf("element_migration", "").forGetter(CharacterProfile::elementMigration),
            // Campos aposentados (ate 0.5.7): so lidos, para a migracao; nunca mais gravados.
            Codec.STRING.optionalFieldOf("birth_speciality", "").forGetter(p -> ""),
            Codec.STRING.optionalFieldOf("current_speciality", "").forGetter(p -> "")
    ).apply(i, CharacterProfile::fromSave));

    /**
     * Leitura do save com a migracao do Core Rebirth ({@link CoreRebirthMigration}): habilidades removidas saem e
     * devolvem os pontos, tracos removidos viram Perfectly Average e uma Speciality antiga vira migracao pendente
     * (so a raridade e preservada). Idempotente: uma ficha ja migrada passa sem mudanca.
     */
    private static CharacterProfile fromSave(boolean born, String origin, List<Integer> attributes, int rerolls,
            int rollCount, int skillPoints, int levelRewarded, List<String> skills, List<String> traits,
            String birthElement, String currentElement, String elementMigration, String legacyBirth, String legacyCurrent) {
        int refund = CoreRebirthMigration.refundFor(skills);
        List<String> keptSkills = refund == 0 ? skills : CoreRebirthMigration.withoutRemovedSkills(skills);
        String pending = elementMigration;
        if (pending.isEmpty()) pending = CoreRebirthMigration.pendingFor(birthElement, legacyBirth, legacyCurrent);
        return new CharacterProfile(born, origin, attributes, rerolls, rollCount, skillPoints + refund, levelRewarded,
                keptSkills, CoreRebirthMigration.migrateTraits(traits), birthElement, currentElement, pending);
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
            List<String> traits = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(MAX_TRAITS)).decode(buf);
            String birthElement = ByteBufCodecs.stringUtf8(MAX_ID_LENGTH).decode(buf);
            String currentElement = ByteBufCodecs.stringUtf8(MAX_ID_LENGTH).decode(buf);
            String migration = ByteBufCodecs.stringUtf8(MAX_ID_LENGTH).decode(buf);
            return new CharacterProfile(born, origin, attributes, rerolls, rollCount, points, level, skills, traits,
                    birthElement, currentElement, migration);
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
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(MAX_TRAITS)).encode(buf, p.traits());
            ByteBufCodecs.stringUtf8(MAX_ID_LENGTH).encode(buf, p.birthElement());
            ByteBufCodecs.stringUtf8(MAX_ID_LENGTH).encode(buf, p.currentElement());
            ByteBufCodecs.stringUtf8(MAX_ID_LENGTH).encode(buf, p.elementMigration());
        }
    };

    public CharacterProfile {
        attributes = normalize(attributes);
        skills = List.copyOf(new LinkedHashSet<>(skills));
        // Sem duplicatas; ids desconhecidos ficam guardados (versao futura), mas so os conhecidos aparecem.
        traits = traits == null ? List.of() : new ArrayList<>(new LinkedHashSet<>(traits)).stream()
                .filter(t -> t != null && !t.isEmpty()).limit(MAX_TRAITS).toList();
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
    }

    /** Ficha sem Element (anterior a Etapa 4.7, ou ainda sem nascimento). */
    public CharacterProfile(boolean born, String origin, List<Integer> attributes, int rerolls, int rollCount,
                            int skillPoints, int levelRewarded, List<String> skills, List<String> traits) {
        this(born, origin, attributes, rerolls, rollCount, skillPoints, levelRewarded, skills, traits, "", "", "");
    }

    /** Ficha sem migracao pendente. */
    public CharacterProfile(boolean born, String origin, List<Integer> attributes, int rerolls, int rollCount,
                            int skillPoints, int levelRewarded, List<String> skills, List<String> traits,
                            String birthElement, String currentElement) {
        this(born, origin, attributes, rerolls, rollCount, skillPoints, levelRewarded, skills, traits, birthElement,
                currentElement, "");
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

    /** Element ativo (hoje igual ao de nascimento); null como em {@link #birthElementOrNull}. */
    public Element elementOrNull() { return Element.byId(currentElement); }

    /** Ja nasceu e tem um resultado conhecido para mostrar: uma Element ou, em ficha antiga, a origem legada. */
    public boolean hasBirthResult() { return born && (elementOrNull() != null || originOrNull() != null); }

    /** Pode pedir o (unico) novo giro? */
    public boolean canReroll() { return born && rerolls > 0; }

    public boolean hasSkill(String id) { return skills.contains(id); }

    public Set<String> skillSet() { return new LinkedHashSet<>(skills); }

    /** Tracos de nascimento conhecidos por esta versao (vazio em fichas anteriores a Etapa 4.5). */
    public List<BirthTrait> birthTraits() {
        List<BirthTrait> list = new ArrayList<>();
        for (String id : traits) {
            BirthTrait trait = BirthTrait.byId(id);
            if (trait != null) list.add(trait);
        }
        return List.copyOf(list);
    }

    /**
     * Nascimento confirmado: ja nasceu e nao ha mais novo giro (gastou o unico ou confirmou com Continuar).
     * Fichas antigas com o novo giro guardado continuam podendo usa-lo uma vez.
     */
    public boolean birthConfirmed() { return born && rerolls == 0; }

    /** Confirma o resultado atual: o novo giro restante e descartado (nao volta mais). */
    public CharacterProfile confirmBirth() {
        return new CharacterProfile(born, origin, attributes, 0, rollCount, skillPoints, levelRewarded, skills, traits,
                birthElement, currentElement, elementMigration);
    }

    public CharacterProfile withBirth(BirthRoulette.Result result, int rerollsLeft) {
        List<Integer> values = new ArrayList<>();
        for (int value : result.attributes()) values.add(value);
        int startPoints = BirthRoulette.startingSkillPoints(result.attributes()[CharacterAttribute.INTELIGENCIA.ordinal()]);
        List<String> traitIds = new ArrayList<>();
        for (BirthTrait trait : result.traits()) traitIds.add(trait.id());
        // Re-girar devolve os pontos gastos: as habilidades sao zeradas junto com os atributos. Os tracos do
        // giro anterior sao substituidos pelos novos (nunca somados). Nascimento novo nao tem origem social: a
        // Element sorteada vale para o nascimento e como ativa.
        String element = result.element().id();
        return new CharacterProfile(true, "", values, rerollsLeft, rollCount + 1,
                startPoints + Math.max(0, levelRewarded), levelRewarded, List.of(), traitIds, element, element, "");
    }

    /** Uma Speciality antiga espera virar Element ({@link CoreRebirthMigration}). */
    public boolean hasPendingElementMigration() { return born && !elementMigration.isEmpty(); }

    /**
     * Conclui a migracao: grava o Element sorteado (de nascimento e ativo) e mais nada. Atributos, tracos,
     * habilidades, pontos, origem e o novo giro ficam intactos; {@code rollCount} nao anda (nao foi um giro).
     */
    public CharacterProfile withMigratedElement(Element element) {
        return new CharacterProfile(born, origin, attributes, rerolls, rollCount, skillPoints, levelRewarded, skills,
                traits, element.id(), element.id(), "");
    }

    /**
     * Troca de corpo durante a criacao: num resultado <b>ainda nao confirmado</b> (nasceu e ainda tem o novo giro),
     * cada traco que nao pode sair para o corpo novo vira um traco elegivel de mesma polaridade
     * ({@link BirthTrait#coherentWith}). Nao sorteia, nao muda quantidade, Element, origem, atributos, pontos nem o novo
     * giro. Resultado confirmado (ou sem nascimento) fica intacto: traco gravado nunca e apagado por elegibilidade.
     * Devolve a mesma instancia quando nada muda.
     */
    public CharacterProfile withTraitsCoherentWith(BirthTrait.Body body) {
        if (!born || birthConfirmed()) return this;
        List<String> next = new ArrayList<>();
        boolean changed = false;
        for (String id : traits) {
            BirthTrait trait = BirthTrait.byId(id);
            BirthTrait coherent = trait == null ? null : BirthTrait.coherentWith(trait, body, rollCount);
            changed |= coherent != trait;
            next.add(coherent == null ? id : coherent.id());
        }
        if (!changed) return this;
        return new CharacterProfile(born, origin, attributes, rerolls, rollCount, skillPoints, levelRewarded, skills, next,
                birthElement, currentElement, elementMigration);
    }

    public CharacterProfile withSkills(List<String> newSkills, int newPoints) {
        return new CharacterProfile(born, origin, attributes, rerolls, rollCount, newPoints, levelRewarded, newSkills, traits,
                birthElement, currentElement, elementMigration);
    }

    public CharacterProfile withPoints(int newPoints, int newLevelRewarded) {
        return new CharacterProfile(born, origin, attributes, rerolls, rollCount, newPoints, newLevelRewarded, skills, traits,
                birthElement, currentElement, elementMigration);
    }
}
