package com.respectcraft.selftest;

import com.respectcraft.profile.CharacterProfile;
import com.respectcraft.profile.ElementSlot;
import com.respectcraft.profile.Elements;
import com.respectcraft.skill.ElementalSkills;
import com.respectcraft.skill.SkillService;
import com.respectcraft.skill.Skills;
import com.respectcraft.status.StatusCategory;
import com.respectcraft.status.StatusContext;
import com.respectcraft.status.StatusEntry;
import com.respectcraft.status.StatusProviders;
import com.respectcraft.status.StatusRules;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/**
 * Etapa 4.16.1: painel Body & Status. Confere a precedencia de mitigacao, os valores efetivos das passivas antes e
 * depois da evolucao, a troca de Element, o espaco secundario e os modificadores — sempre pelo mesmo caminho do
 * painel ({@link StatusProviders#collect}), so com a ficha (sem jogador).
 */
final class StatusSelfTest {
    private StatusSelfTest() {}

    static void run(List<String> f) {
        rules(f);
        passivesAndEvolution(f);
        replacementAndSecondary(f);
        modifiers(f);
    }

    private static void check(List<String> f, boolean ok, String what) {
        if (!ok) f.add("4.16.1/status: " + what);
    }

    private static StatusEntry entry(StatusCategory category, String group) {
        return StatusEntry.mitigation(category, group, Component.literal(category.name())).build();
    }

    private static void rules(List<String> f) {
        List<StatusEntry> r = StatusRules.resolve(List.of(entry(StatusCategory.RESISTANCE, "fire"),
                entry(StatusCategory.ABSORPTION, "fire"), entry(StatusCategory.RESISTANCE, "fall")));
        check(f, r.size() == 2 && r.stream().noneMatch(e -> e.category() == StatusCategory.RESISTANCE && e.group().equals("fire")),
                "absorção supera resistência no mesmo tipo de dano");
        check(f, r.stream().anyMatch(e -> e.group().equals("fall")), "outro tipo de dano não é afetado");
        List<StatusEntry> r2 = StatusRules.resolve(List.of(entry(StatusCategory.ABSORPTION, "fire"),
                entry(StatusCategory.IMMUNITY, "fire"), entry(StatusCategory.RESISTANCE, StatusRules.ALL)));
        check(f, r2.size() == 2 && r2.stream().anyMatch(e -> e.category() == StatusCategory.IMMUNITY)
                        && r2.stream().noneMatch(e -> e.category() == StatusCategory.ABSORPTION),
                "imunidade supera absorção; resistência geral continua");
        check(f, StatusRules.percent(0.5).equals("50%") && StatusRules.percent(0.125).equals("12.5%")
                && StatusRules.signed(4).equals("+4") && StatusRules.signed(-0.5).equals("-0.5"), "formatação");
        check(f, StatusRules.duration(65 * 20).equals("1:05") && StatusRules.duration(StatusEntry.INFINITE).equals("∞"),
                "duração");
        check(f, StatusRules.vanillaResistanceReduction(0) == 0.2 && StatusRules.vanillaResistanceReduction(4) == 1.0,
                "Resistance vanilla (20% por nível)");
    }

    private static CharacterProfile profile(String element) {
        return new CharacterProfile(true, "", List.of(5, 5, 5, 5, 5, 5), 0, 1, 20, 5,
                List.of(Skills.PUNHOS.id().toString()), element, element);
    }

    private static List<StatusEntry> collect(CharacterProfile p) {
        return StatusProviders.collect(StatusContext.ofProfile(p));
    }

    private static boolean has(List<StatusEntry> list, StatusCategory category, String group) {
        return list.stream().anyMatch(e -> e.category() == category && e.group().equals(group));
    }

    private static StatusEntry passiveRow(List<StatusEntry> list, String skillKey) {
        for (StatusEntry e : list) {
            if (e.category() == StatusCategory.PASSIVE && e.label().getContents() instanceof TranslatableContents t
                    && t.getKey().equals(skillKey)) return e;
        }
        return null;
    }

    private static void passivesAndEvolution(List<String> f) {
        CharacterProfile none = profile(Elements.FIRE.id());
        check(f, !has(collect(none), StatusCategory.RESISTANCE, "fire"), "sem passiva, sem resistência a fogo");

        CharacterProfile heat = none.withElementalSkill(ElementSlot.PRIMARY, ElementalSkills.FIRE_HEAT_RESISTANCE.id().toString(), 1);
        List<StatusEntry> s1 = collect(heat);
        StatusEntry res = s1.stream().filter(e -> e.category() == StatusCategory.RESISTANCE && e.group().equals("fire")).findFirst().orElse(null);
        check(f, res != null && res.value().getString().equals("-50%"), "Heat Resistance mostra -50% de dano de fogo");
        check(f, !has(s1, StatusCategory.ABSORPTION, "fire"), "Heat Resistance não mostra absorção");
        check(f, passiveRow(s1, ElementalSkills.FIRE_HEAT_RESISTANCE.translationKey()) != null, "Heat Resistance listada nas passivas");

        CharacterProfile absorb = heat.withElementalSkill(ElementSlot.PRIMARY, ElementalSkills.FIRE_FLAME_ABSORPTION.id().toString(), 2);
        List<StatusEntry> s2 = collect(absorb);
        check(f, has(s2, StatusCategory.ABSORPTION, "fire"), "Flame Absorption mostra absorção de fogo");
        check(f, !has(s2, StatusCategory.RESISTANCE, "fire"), "resistência superada some depois da evolução");
        check(f, passiveRow(s2, ElementalSkills.FIRE_FLAME_ABSORPTION.translationKey()) != null
                        && passiveRow(s2, ElementalSkills.FIRE_HEAT_RESISTANCE.translationKey()) == null,
                "só a passiva evoluída aparece como ativa");
        StatusEntry abs = s2.stream().filter(e -> e.category() == StatusCategory.ABSORPTION).findFirst().orElse(null);
        check(f, abs != null && abs.value().getContents() instanceof TranslatableContents t && t.getArgs().length == 1
                && "50%".equals(String.valueOf(t.getArgs()[0])), "absorção converte 50% em cura (valor efetivo)");
        // Ativa e finalizacao nao sao passivas.
        CharacterProfile burst = absorb.withElementalSkill(ElementSlot.PRIMARY, ElementalSkills.FIRE_FLAME_BURST.id().toString(), 2);
        check(f, passiveRow(collect(burst), ElementalSkills.FIRE_FLAME_BURST.translationKey()) == null, "ativa não aparece como passiva");
    }

    private static void replacementAndSecondary(List<String> f) {
        CharacterProfile fire = profile(Elements.FIRE.id())
                .withElementalSkill(ElementSlot.PRIMARY, ElementalSkills.FIRE_HEAT_RESISTANCE.id().toString(), 1)
                .withElementalSkill(ElementSlot.PRIMARY, ElementalSkills.FIRE_FLAME_ABSORPTION.id().toString(), 2);
        CharacterProfile water = fire.replaceElement(ElementSlot.PRIMARY, Elements.WATER.id()).profile();
        List<StatusEntry> s = collect(water);
        check(f, !has(s, StatusCategory.ABSORPTION, "fire") && !has(s, StatusCategory.RESISTANCE, "fire")
                && s.stream().noneMatch(e -> e.category() == StatusCategory.PASSIVE), "Element substituído não deixa passiva obsoleta");

        CharacterProfile dual = profile(Elements.WATER.id()).withSecondaryUnlocked(true);
        dual = dual.replaceElement(ElementSlot.SECONDARY, Elements.FIRE.id()).profile()
                .withElementalSkill(ElementSlot.SECONDARY, ElementalSkills.FIRE_HEAT_RESISTANCE.id().toString(), 1);
        List<StatusEntry> sd = collect(dual);
        StatusEntry row = passiveRow(sd, ElementalSkills.FIRE_HEAT_RESISTANCE.translationKey());
        boolean secondary = row != null && row.source().getContents() instanceof TranslatableContents t
                && t.getKey().equals("status.respectcraft.source.element_slot") && t.getArgs().length == 3
                && t.getArgs()[2] instanceof Component slot && slot.getContents() instanceof TranslatableContents st
                && st.getKey().equals(ElementSlot.SECONDARY.translationKey());
        check(f, has(sd, StatusCategory.RESISTANCE, "fire") && secondary, "passiva do espaço secundário com a origem certa");
        CharacterProfile swapped = dual.replaceElement(ElementSlot.SECONDARY, Elements.ICE.id()).profile();
        check(f, !has(collect(swapped), StatusCategory.RESISTANCE, "fire"), "troca do secundário remove a passiva antiga");
    }

    private static void modifiers(List<String> f) {
        CharacterProfile p = profile(Elements.FIRE.id());
        List<StatusEntry> s = collect(p);
        double attack = 0;
        for (SkillService.Modifier m : SkillService.modifiers(p)) {
            if (m.attribute().getPath().equals("generic.attack_damage")
                    && m.operation() == net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE) attack += m.amount();
        }
        String expected = StatusRules.signed(attack);
        check(f, attack != 0 && s.stream().anyMatch(e -> e.category() == StatusCategory.MODIFIER
                        && e.label().getContents() instanceof TranslatableContents t && t.getKey().equals("attribute.name.generic.attack_damage")
                        && e.value().getString().equals(expected)),
                "modificador de ataque igual à soma aplicada pelo SkillService (" + expected + ")");
        check(f, collect(CharacterProfile.DEFAULT).isEmpty(), "personagem não nascido: painel vazio sem jogador");
    }
}
