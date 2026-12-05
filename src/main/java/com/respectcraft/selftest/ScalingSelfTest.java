package com.respectcraft.selftest;

import com.respectcraft.RespectCraft;
import com.respectcraft.profile.CharacterAttribute;
import com.respectcraft.profile.CharacterProfile;
import com.respectcraft.profile.ElementSlot;
import com.respectcraft.profile.Elements;
import com.respectcraft.scaling.EvaluationPolicy;
import com.respectcraft.scaling.PropertyFormat;
import com.respectcraft.scaling.ScalableProperty;
import com.respectcraft.scaling.ScaledValue;
import com.respectcraft.scaling.ScaledValues;
import com.respectcraft.scaling.ScalingCache;
import com.respectcraft.scaling.ScalingCondition;
import com.respectcraft.scaling.ScalingConditions;
import com.respectcraft.scaling.ScalingContext;
import com.respectcraft.scaling.ScalingEvaluator;
import com.respectcraft.scaling.ScalingFormula;
import com.respectcraft.scaling.ScalingFormulas;
import com.respectcraft.scaling.ScalingInput;
import com.respectcraft.scaling.ScalingRegistry;
import com.respectcraft.scaling.ScalingSnapshot;
import com.respectcraft.scaling.ScalingTerm;
import com.respectcraft.scaling.ScalingText;
import com.respectcraft.scaling.SkillProperties;
import com.respectcraft.scaling.SkillScaling;
import com.respectcraft.skill.ElementalSkills;
import com.respectcraft.skill.FireScaling;
import com.respectcraft.skill.SkillBranch;
import com.respectcraft.skill.SkillDef;
import com.respectcraft.skill.SkillEffect;
import com.respectcraft.skill.SkillService;
import com.respectcraft.skill.Skills;
import com.respectcraft.skill.active.ActiveSkills;
import com.respectcraft.skill.passive.PassiveEffects;
import com.respectcraft.skill.passive.PassiveRules;
import com.respectcraft.status.StatusCategory;
import com.respectcraft.status.StatusContext;
import com.respectcraft.status.StatusEntry;
import com.respectcraft.status.StatusProviders;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;

/**
 * Etapa 4.16.2: Attribute Scaling Framework. Formulas e limites, varios atributos, limiares inteiros, condicoes
 * (aliados), cache, snapshot de ativacao, passivas evolutivas preservadas, troca de Element, dois espacos, textos do
 * menu K/Body & Status (mesma avaliacao) e a migracao da Labia. So regras puras e a ficha (sem jogador).
 */
final class ScalingSelfTest {
    private ScalingSelfTest() {}

    private static final double EPS = 1e-6;

    static void run(List<String> f) {
        formulas(f);
        limits(f);
        fireExamples(f);
        conditionsAndCache(f);
        customAndEffects(f);
        passivesAndElements(f);
        descriptions(f);
        legacy(f);
    }

    private static void check(List<String> f, boolean ok, String what) {
        if (!ok) f.add("4.16.2/scaling: " + what);
    }

    private static boolean near(double a, double b) { return Math.abs(a - b) < EPS; }

    /** Atributos na ordem do enum: Forca, Agilidade, Vigor, Inteligencia, Carisma, Sorte. */
    private static ScalingContext attrs(int forca, int agi, int vigor, int intel, int carisma, int sorte) {
        return ScalingContext.of(forca, agi, vigor, intel, carisma, sorte);
    }

    private static void formulas(List<String> f) {
        check(f, near(ScalingFormula.linear(0.5).apply(4), 2.0), "linear");
        check(f, near(ScalingFormula.perPointAbove(3, 0.5).apply(7), 2.0)
                && near(ScalingFormula.perPointAbove(3, 0.5).apply(1), 0.0), "pontos acima do pivô (sem penalidade abaixo)");
        check(f, near(ScalingFormula.power(0, 1.0, 0.5).apply(9), 3.0), "potência (raiz)");
        var dim = ScalingFormula.diminishing(0, 0.4, 5);
        check(f, near(dim.apply(5), 0.2) && dim.apply(1000) < 0.4 && dim.apply(10) > dim.apply(5), "retorno decrescente");
        var steps = ScalingFormula.steps(8, 2, 5, 1);
        check(f, near(steps.apply(4), 0) && near(steps.apply(5), 1) && near(steps.apply(7.9), 1) && near(steps.apply(8), 2)
                && steps.thresholds().size() == 2 && steps.thresholds().get(0).atLeast() == 5, "limiares ordenados");
        check(f, near(ScalingFormula.constant(0.1).apply(99), 0.1), "constante");
        var mixed = ScalingInput.weighted(CharacterAttribute.FORCA, 0.6, CharacterAttribute.INTELIGENCIA, 0.4);
        check(f, near(mixed.value(attrs(10, 0, 0, 5, 0, 0)), 8.0) && mixed.attributes().size() == 2,
                "entrada ponderada com dois atributos");
    }

    private static void limits(List<String> f) {
        ResourceLocation id = RespectCraft.id("selftest/limit");
        ScalableProperty capped = ScalableProperty.builder(id).format(PropertyFormat.PERCENT).base(0.10).range(0.10, 0.25)
                .term(ScalingTerm.flat(CharacterAttribute.CARISMA, ScalingFormula.linear(0.05))).build();
        ScaledValue v = ScalingEvaluator.evaluate(capped, attrs(0, 0, 0, 0, 10, 0));
        check(f, near(v.value(), 0.25) && near(v.uncapped(), 0.60) && v.cappedAtMax(), "teto");
        ScalableProperty nan = ScalableProperty.builder(id).base(5).range(0, 10)
                .term(ScalingTerm.flat(CharacterAttribute.FORCA, x -> Double.NaN))
                .term(ScalingTerm.flat(CharacterAttribute.FORCA, x -> Double.POSITIVE_INFINITY)).build();
        check(f, near(ScalingEvaluator.evaluate(nan, attrs(5, 0, 0, 0, 0, 0)).value(), 5), "NaN/infinito viram bônus 0");
        ScalableProperty unbounded = ScalableProperty.builder(id).base(1)
                .term(ScalingTerm.flat(CharacterAttribute.FORCA, x -> 1e300)).build();
        check(f, ScalingEvaluator.evaluate(unbounded, attrs(5, 0, 0, 0, 0, 0)).value() <= ScalableProperty.HARD_LIMIT,
                "limite absoluto (nunca sem limite)");
        ScalableProperty integer = ScalableProperty.builder(id).format(PropertyFormat.COUNT).base(1).range(0, 3).integer()
                .term(ScalingTerm.flat(CharacterAttribute.FORCA, ScalingFormula.linear(0.3))).build();
        check(f, ScalingEvaluator.evaluate(integer, attrs(3, 0, 0, 0, 0, 0)).value() == 1.0
                && ScalingEvaluator.evaluate(integer, attrs(4, 0, 0, 0, 0, 0)).value() == 2.0
                && ScalingEvaluator.evaluate(integer, attrs(100, 0, 0, 0, 0, 0)).value() == 3.0, "inteiro (piso) e teto");
        ScalableProperty floor = ScalableProperty.builder(id).base(10).min(4)
                .term(ScalingTerm.percent(CharacterAttribute.INTELIGENCIA, ScalingFormula.linear(-0.2))).build();
        ScaledValue fl = ScalingEvaluator.evaluate(floor, attrs(0, 0, 0, 5, 0, 0));
        check(f, near(fl.value(), 4) && fl.flooredAtMin(), "piso com bônus percentual negativo");
        check(f, ScalingContext.of(5000, -3).attribute(CharacterAttribute.FORCA) == ScalingContext.MAX_INPUT
                && ScalingContext.of(5000, -3).attribute(CharacterAttribute.AGILIDADE) == 0, "entrada saneada");
        // Formula que chama o avaliador de novo: bloqueada pela profundidade, devolve a base.
        ScalableProperty[] self = new ScalableProperty[1];
        self[0] = ScalableProperty.builder(id).base(2).range(0, 100)
                .term(ScalingTerm.flat(CharacterAttribute.FORCA, x -> ScalingEvaluator.evaluate(self[0], ScalingContext.EMPTY).value() + 1)).build();
        double rec = ScalingEvaluator.evaluate(self[0], attrs(1, 0, 0, 0, 0, 0)).value();
        check(f, Double.isFinite(rec) && rec <= 100, "recursão contida (profundidade limitada) = " + rec);
        boolean rejected;
        try {
            ScalableProperty.builder(id).range(5, 1).build();
            rejected = false;
        } catch (IllegalArgumentException e) {
            rejected = true;
        }
        check(f, rejected, "min > max recusado");
        check(f, ScalingRegistry.validate().isEmpty(), "escalas registradas válidas: " + ScalingRegistry.validate());
    }

    private static void fireExamples(List<String> f) {
        // Dano com dois atributos: 6 + 0.5*(F-3) + 0.35*(I-3), entre 3 e 12.
        ScaledValues burst = FireScaling.FLAME_BURST.evaluate(attrs(7, 3, 3, 5, 3, 3));
        check(f, near(burst.value(SkillProperties.DAMAGE, 0), 6 + 2 + 0.7), "Flame Burst: dano com Força + Inteligência");
        check(f, near(FireScaling.FLAME_BURST.evaluate(attrs(10, 3, 3, 10, 3, 3)).value(SkillProperties.DAMAGE, 0), 11.95)
                && near(FireScaling.FLAME_BURST.evaluate(ScalingContext.of(40, 3, 3, 40, 3, 3)).value(SkillProperties.DAMAGE, 0), 12),
                "Flame Burst: dano máximo e teto 12");
        check(f, near(FireScaling.FLAME_BURST.evaluate(attrs(1, 1, 1, 1, 1, 1)).value(SkillProperties.DAMAGE, 0), 6),
                "Flame Burst: atributo baixo não penaliza");
        // Alvos inteiros por limiar de Carisma.
        int[] expected = {3, 4, 4, 4, 5, 5, 5};
        for (int c = 4; c <= 10; c++) {
            int targets = FireScaling.FLAME_BURST.evaluate(attrs(3, 3, 3, 3, c, 3)).intValue(SkillProperties.MAX_TARGETS, -1);
            check(f, targets == expected[c - 4], "Flame Burst: alvos com Carisma " + c + " = " + targets);
        }
        // Recarga: -30% * y/(y+4) da base, arredondada, entre 60 e 100 ticks.
        int cd = FireScaling.FLAME_BURST.evaluate(attrs(3, 3, 3, 10, 3, 3)).intValue(SkillProperties.COOLDOWN, -1);
        check(f, cd == Math.round(100 * (1 - 0.30 * 7 / 11.0)), "Flame Burst: recarga com retorno decrescente = " + cd);
        check(f, ActiveSkills.FLAME_BURST.cooldownTicks(ScaledValues.EMPTY) == 100
                && ActiveSkills.FLAME_BURST.cooldownTicks(FireScaling.FLAME_BURST.evaluate(attrs(3, 3, 3, 3, 3, 3))) == 100
                && near(ActiveSkills.FLAME_BURST.range(FireScaling.FLAME_BURST.evaluate(attrs(3, 10, 3, 3, 3, 3))), 6.75),
                "Flame Burst: motor lê recarga e alcance escalados");
        // Reducao percentual defensiva: 10% + 2%/ponto de Carisma acima de 3, teto 25%.
        ScaledValues ward = FireScaling.EMBER_WARD.evaluate(attrs(3, 3, 3, 3, 7, 3));
        check(f, near(ward.value(SkillProperties.DAMAGE_REDUCTION, 0), 0.18), "Ember Ward: 18% com Carisma 7");
        check(f, near(FireScaling.EMBER_WARD.evaluate(attrs(3, 3, 3, 3, 10, 3)).value(SkillProperties.DAMAGE_REDUCTION, 0), 0.24)
                && FireScaling.EMBER_WARD.get(SkillProperties.DAMAGE_REDUCTION).max() == 0.25, "Ember Ward: teto 25%");
        // Finalizacao: propriedades proprias com limiares.
        ScaledValues verdict = FireScaling.INFERNO_VERDICT.evaluate(attrs(9, 3, 3, 3, 8, 3));
        check(f, verdict.intValue(SkillProperties.BURN_DURATION, -1) == 7 && verdict.intValue(SkillProperties.MAX_TARGETS, -1) == 4
                && near(verdict.value(SkillProperties.RADIUS, 0), 2.5), "Inferno Verdict: queima, alvos e raio");
        check(f, ScalingRegistry.get(ScalingRegistry.OwnerKind.FINISHER, com.respectcraft.finisher.Finishers.INFERNO_VERDICT_ID)
                == FireScaling.INFERNO_VERDICT && com.respectcraft.finisher.Finishers.INFERNO_VERDICT.scaling() == FireScaling.INFERNO_VERDICT,
                "Inferno Verdict: escala registrada na finalização");
    }

    private static void conditionsAndCache(List<String> f) {
        ScalingContext base = attrs(3, 3, 3, 3, 7, 3);
        ScaledValue ally = FireScaling.FLAME_BURST.evaluate(base).get(SkillProperties.ALLY_DAMAGE_REDUCTION);
        check(f, !ally.applies() && FireScaling.FLAME_BURST.evaluate(base).applied(SkillProperties.ALLY_DAMAGE_REDUCTION, 0) == 0,
                "aliado: redução fora da condição não age");
        ScaledValues withAlly = FireScaling.FLAME_BURST.evaluate(base.with(ScalingConditions.TARGET_ALLY));
        check(f, near(withAlly.applied(SkillProperties.ALLY_DAMAGE_REDUCTION, 0), 0.5 + 0.28),
                "aliado: dano reduzido em 78% com Carisma 7");
        check(f, near(PassiveRules.keepAfterReduction(0.18, 0.27), 0.82 * 0.73) && PassiveRules.keepAfterReduction(2, Double.NaN) == 0,
                "reduções combinadas multiplicativamente e limitadas");
        ScaledValues wardAlly = FireScaling.EMBER_WARD.evaluate(base.with(ScalingConditions.TARGET_ALLY));
        check(f, near(wardAlly.applied(SkillProperties.ALLY_DAMAGE_REDUCTION, 0), 0.15 + 0.12)
                && FireScaling.EMBER_WARD.evaluate(base).applied(SkillProperties.ALLY_DAMAGE_REDUCTION, -1) == -1,
                "Ember Ward: proteção extra só contra aliados");
        ScalingCondition threshold = ScalingCondition.attributeAtLeast(CharacterAttribute.VIGOR, 6);
        ScalableProperty gated = ScalableProperty.builder(RespectCraft.id("selftest/gated")).base(1).range(0, 5)
                .term(ScalingTerm.flat(CharacterAttribute.VIGOR, ScalingFormula.constant(2)).when(threshold)).build();
        check(f, ScalingEvaluator.evaluate(gated, attrs(0, 0, 5, 0, 0, 0)).value() == 1
                && ScalingEvaluator.evaluate(gated, attrs(0, 0, 6, 0, 0, 0)).value() == 3, "condição por limiar de atributo");
        // Cache: mesmo contexto = mesmo resultado (sem recalculo); atributos ou condicoes novos = entrada nova.
        String owner = "selftest:cache";
        ScaledValues a = ScalingCache.values(owner, FireScaling.FLAME_BURST, base);
        ScaledValues b = ScalingCache.values(owner, FireScaling.FLAME_BURST, attrs(3, 3, 3, 3, 7, 3));
        ScaledValues c = ScalingCache.values(owner, FireScaling.FLAME_BURST, base.with(ScalingConditions.TARGET_ALLY));
        check(f, a == b && a != c && ScalingCache.size() <= ScalingCache.MAX_ENTRIES, "cache por ficha e condições");
        // Snapshot de ativacao: atributos fixados; so as condicoes do alvo mudam.
        ScalingSnapshot snap = ScalingRegistry.snapshot(ScalingRegistry.OwnerKind.ACTIVE, ActiveSkills.FLAME_BURST_ID, base);
        check(f, near(snap.values().value(SkillProperties.DAMAGE, 0), 6)
                && near(snap.against(Set.of(ScalingConditions.TARGET_ALLY)).applied(SkillProperties.ALLY_DAMAGE_REDUCTION, 0), 0.78)
                && FireScaling.FLAME_BURST.get(SkillProperties.DAMAGE).policy() == EvaluationPolicy.ON_ACTIVATION,
                "snapshot de ativação");
        check(f, ScalingRegistry.snapshot(ScalingRegistry.OwnerKind.ACTIVE, RespectCraft.id("nope"), base) == ScalingSnapshot.NONE
                && ScalingContext.of((CharacterProfile) CharacterProfile.DEFAULT).equals(ScalingContext.EMPTY),
                "sem escala/sem nascimento = nenhum bônus");
    }

    private static void customAndEffects(List<String> f) {
        // Formula de addon registrada por id.
        ResourceLocation formulaId = RespectCraft.id("selftest/triple");
        if (ScalingFormulas.get(formulaId) == null) ScalingFormulas.register(formulaId, x -> 3 * x);
        ScalableProperty custom = ScalableProperty.builder(RespectCraft.id("selftest/custom")).base(1).range(0, 100)
                .term(ScalingTerm.custom(ScalingInput.of(CharacterAttribute.SORTE), formulaId, ScalingTerm.Mode.FLAT))
                .term(ScalingTerm.custom(ScalingInput.of(CharacterAttribute.SORTE), RespectCraft.id("selftest/missing"), ScalingTerm.Mode.FLAT))
                .build();
        check(f, near(ScalingEvaluator.evaluate(custom, attrs(0, 0, 0, 0, 0, 4)).value(), 13), "fórmula registrada; desconhecida = 0");
        // Modificador de atributo de habilidade escalado (SkillProperties.effect(i)), definicao isolada fora do catalogo.
        ResourceLocation skillId = RespectCraft.id("selftest/scaled_modifier");
        SkillDef def = new SkillDef(skillId, SkillBranch.COMBATE, List.of(), 1, 9, 9, SkillDef.iconTexture("swords"),
                List.of(SkillEffect.add(ResourceLocation.withDefaultNamespace("generic.max_health"), 2)));
        check(f, near(SkillService.effectAmount(def, 0, attrs(0, 0, 9, 0, 0, 0)), 2), "efeito sem escala usa o valor fixo");
        SkillScaling isolated = SkillScaling.of(ScalableProperty.builder(SkillProperties.effect(0)).base(2).range(2, 6)
                .term(ScalingTerm.flat(CharacterAttribute.VIGOR, ScalingFormula.perPointAbove(3, 0.5))).build());
        check(f, near(SkillService.effectAmount(def, 0, attrs(0, 0, 9, 0, 0, 0), isolated), 5)
                && near(SkillService.effectAmount(def, 0, attrs(0, 0, 3, 0, 0, 0), isolated), 2), "modificador convencional escalado");
        // A mesma propriedade em varias habilidades: cada dono define a propria relacao (Carisma -> reducao, alvos, aliados).
        check(f, FireScaling.EMBER_WARD.get(SkillProperties.DAMAGE_REDUCTION).attributes().equals(Set.of(CharacterAttribute.CARISMA))
                && FireScaling.FLAME_BURST.get(SkillProperties.MAX_TARGETS).attributes().equals(Set.of(CharacterAttribute.CARISMA))
                && FireScaling.FLAME_BURST.get(SkillProperties.DAMAGE).attributes().size() == 2, "relações definidas por habilidade");
    }

    private static CharacterProfile fire(int carisma, int points) {
        return new CharacterProfile(true, "", List.of(5, 5, 5, 5, carisma, 5), 0, 1, points, 5,
                List.of(), Elements.FIRE.id(), Elements.FIRE.id());
    }

    private static void passivesAndElements(List<String> f) {
        CharacterProfile p = fire(7, 10)
                .withElementalSkill(ElementSlot.PRIMARY, ElementalSkills.FIRE_HEAT_RESISTANCE.id().toString(), 1)
                .withElementalSkill(ElementSlot.PRIMARY, ElementalSkills.FIRE_EMBER_WARD.id().toString(), 1);
        Map<ResourceLocation, Double> active = PassiveRules.activePassives(p);
        check(f, active.get(PassiveEffects.FIRE_RESISTANCE_ID) == 0.50 && PassiveEffects.FIRE_RESISTANCE.scaling().isEmpty(),
                "Heat Resistance continua 50% fixo");
        check(f, active.containsKey(PassiveEffects.EMBER_WARD_ID)
                && near(ScalingRegistry.values(ScalingRegistry.OwnerKind.PASSIVE, PassiveEffects.EMBER_WARD_ID, p)
                        .value(SkillProperties.DAMAGE_REDUCTION, 0), 0.18), "Ember Ward ativa com 18% (Carisma 7)");
        CharacterProfile evolved = p.withElementalSkill(ElementSlot.PRIMARY, ElementalSkills.FIRE_FLAME_ABSORPTION.id().toString(), 2);
        Map<ResourceLocation, Double> after = PassiveRules.activePassives(evolved);
        check(f, !after.containsKey(PassiveEffects.FIRE_RESISTANCE_ID) && after.get(PassiveEffects.FIRE_ABSORPTION_ID) == 0.50
                && after.containsKey(PassiveEffects.EMBER_WARD_ID), "evolução: Flame Absorption substitui Heat Resistance; Ember Ward segue");
        var fireOutcome = PassiveRules.resolveFireDamage(10F, 0.0, after.get(PassiveEffects.FIRE_ABSORPTION_ID), true);
        check(f, fireOutcome.cancelDamage() && fireOutcome.healAmount() == 5F, "Flame Absorption inalterada");
        // Troca de Element: a passiva escalada some e o ponto volta.
        var replaced = evolved.replaceElement(ElementSlot.PRIMARY, Elements.WATER.id());
        check(f, replaced.succeeded() && replaced.refundedPoints() == 4
                && !PassiveRules.activePassives(replaced.profile()).containsKey(PassiveEffects.EMBER_WARD_ID),
                "troca de Element remove a escala e reembolsa (4 SP)");
        // Dois espacos: Fire no secundario continua escalando pelos mesmos atributos, avaliada uma vez.
        CharacterProfile dual = new CharacterProfile(true, "", List.of(5, 5, 5, 5, 7, 5), 0, 1, 10, 5, List.of(),
                Elements.WATER.id(), Elements.WATER.id()).withSecondaryUnlocked(true);
        dual = dual.replaceElement(ElementSlot.SECONDARY, Elements.FIRE.id()).profile()
                .withElementalSkill(ElementSlot.SECONDARY, ElementalSkills.FIRE_HEAT_RESISTANCE.id().toString(), 1)
                .withElementalSkill(ElementSlot.SECONDARY, ElementalSkills.FIRE_EMBER_WARD.id().toString(), 1);
        check(f, PassiveRules.activePassives(dual).keySet().stream().filter(PassiveEffects.EMBER_WARD_ID::equals).count() == 1
                && near(ScalingRegistry.values(ScalingRegistry.OwnerKind.PASSIVE, PassiveEffects.EMBER_WARD_ID, dual)
                        .value(SkillProperties.DAMAGE_REDUCTION, 0), 0.18), "espaço secundário: escala igual, sem bônus duplicado");
    }

    private static void collectKeys(Component c, List<String> out) {
        if (c.getContents() instanceof TranslatableContents t) {
            out.add(t.getKey());
            for (Object arg : t.getArgs()) if (arg instanceof Component inner) collectKeys(inner, out);
        }
        for (Component sibling : c.getSiblings()) collectKeys(sibling, out);
    }

    private static List<String> keys(List<Component> lines) {
        List<String> out = new ArrayList<>();
        for (Component c : lines) collectKeys(c, out);
        return out;
    }

    private static void descriptions(List<String> f) {
        List<String> ward = keys(ScalingText.describe(FireScaling.EMBER_WARD, attrs(3, 3, 3, 3, 7, 3)));
        check(f, ward.contains("scaling.respectcraft.value_base") && ward.contains("scaling.respectcraft.scales_with")
                && ward.contains("scaling.respectcraft.maximum") && ward.contains("attribute.respectcraft.carisma")
                && ward.contains("scaling.respectcraft.only_when_inactive"), "descrição: base, atributo, teto e condição = " + ward);
        List<String> burst = keys(ScalingText.describe(FireScaling.FLAME_BURST, attrs(3, 3, 3, 3, 5, 3)));
        check(f, burst.contains("scaling.respectcraft.threshold_reached") && burst.contains("scaling.respectcraft.threshold"),
                "descrição: limiares atingidos e por atingir");
        check(f, PropertyFormat.PERCENT.format(0.18).equals("18%") && PropertyFormat.TICKS_AS_SECONDS.format(81).equals("4.05 s")
                && PropertyFormat.COUNT.format(4).equals("4") && PropertyFormat.PERCENT.formatDelta(-0.1).equals("-10%"),
                "formatos");
        // Body & Status: mesma avaliacao; ativa nao equipada = indisponivel; passiva escalada com a linha de reducao.
        CharacterProfile p = fire(7, 10)
                .withElementalSkill(ElementSlot.PRIMARY, ElementalSkills.FIRE_HEAT_RESISTANCE.id().toString(), 1)
                .withElementalSkill(ElementSlot.PRIMARY, ElementalSkills.FIRE_EMBER_WARD.id().toString(), 1)
                .withElementalSkill(ElementSlot.PRIMARY, ElementalSkills.FIRE_FLAME_BURST.id().toString(), 2);
        List<StatusEntry> rows = StatusProviders.collect(StatusContext.ofProfile(p));
        StatusEntry burstRow = rows.stream().filter(e -> e.category() == StatusCategory.MODIFIER
                && e.label().getContents() instanceof TranslatableContents t && t.getKey().equals(ElementalSkills.FIRE_FLAME_BURST.translationKey()))
                .findFirst().orElse(null);
        check(f, burstRow != null && burstRow.value().getContents() instanceof TranslatableContents t
                && t.getKey().equals("status.respectcraft.value.unavailable"), "status: ativa não equipada indisponível");
        CharacterProfile equipped = p.withElementalLoadout(p.elemental().withEquipped(0, ElementalSkills.FIRE_FLAME_BURST.id().toString()));
        StatusEntry eqRow = StatusProviders.collect(StatusContext.ofProfile(equipped)).stream()
                .filter(e -> e.category() == StatusCategory.MODIFIER && e.label().getContents() instanceof TranslatableContents t
                        && t.getKey().equals(ElementalSkills.FIRE_FLAME_BURST.translationKey())).findFirst().orElse(null);
        check(f, eqRow != null && keys(List.of(eqRow.value())).contains("scaling.respectcraft.value") && eqRow.conditional(),
                "status: ativa equipada com valor efetivo e condição de aliado");
        boolean wardRow = rows.stream().anyMatch(e -> e.category() == StatusCategory.RESISTANCE && e.group().equals("all")
                && e.conditional() && e.value().getString().equals("-18%"));
        check(f, wardRow, "status: Ember Ward -18% condicional (mesmo valor do dano)");
    }

    private static void legacy(List<String> f) {
        check(f, Skills.get("respectcraft:malandragem/labia") == null
                && Skills.TIGRINHO.parents().equals(List.of(Skills.JEITINHO.id())), "Lábia removida; Tigrinho depende de Jeitinho");
        CompoundTag old = new CompoundTag();
        old.putBoolean("born", true);
        old.putInt("skill_points", 2);
        net.minecraft.nbt.ListTag skills = new net.minecraft.nbt.ListTag();
        for (String id : List.of(Skills.JEITINHO.id().toString(), "respectcraft:malandragem/labia", Skills.TIGRINHO.id().toString())) {
            skills.add(net.minecraft.nbt.StringTag.valueOf(id));
        }
        old.put("skills", skills);
        CharacterProfile loaded = CharacterProfile.CODEC.parse(NbtOps.INSTANCE, old).getOrThrow();
        check(f, loaded.skillPoints() == 3 && !loaded.hasSkill("respectcraft:malandragem/labia")
                && loaded.hasSkill(Skills.TIGRINHO.id().toString()), "Lábia: 1 ponto devolvido, Tigrinho mantido");
        CompoundTag saved = (CompoundTag) CharacterProfile.CODEC.encodeStart(NbtOps.INSTANCE, loaded).getOrThrow();
        CharacterProfile again = CharacterProfile.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
        check(f, again.skillPoints() == 3 && again.equals(loaded), "Lábia: reembolso uma vez só");
    }
}
