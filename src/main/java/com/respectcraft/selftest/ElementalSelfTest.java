package com.respectcraft.selftest;

import com.respectcraft.RespectCraft;
import com.respectcraft.finisher.FinisherParticipants;
import com.respectcraft.finisher.Finishers;
import com.respectcraft.network.GameplayNetworking;
import com.respectcraft.profile.BirthRoulette;
import com.respectcraft.profile.CharacterProfile;
import com.respectcraft.profile.ElementLoadout;
import com.respectcraft.profile.ElementSlot;
import com.respectcraft.profile.ElementSlotState;
import com.respectcraft.profile.Elements;
import com.respectcraft.skill.ElementalSkills;
import com.respectcraft.skill.SkillDef;
import com.respectcraft.skill.SkillEffect;
import com.respectcraft.skill.SkillKind;
import com.respectcraft.skill.SkillPrerequisite;
import com.respectcraft.skill.Skills;
import com.respectcraft.skill.active.ActiveSkillRules;
import com.respectcraft.skill.active.ActiveSkills;
import com.respectcraft.skill.passive.PassiveEffects;
import com.respectcraft.skill.passive.PassiveRules;
import com.respectcraft.skill.passive.PassiveStacking;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;

/**
 * Autoteste direcionado da Etapa 4.16 (Elemental Skill Framework): desbloqueios, pre-requisitos, passivas e
 * evolucoes, habilidades ativas, finalizacoes elementais, substituicao com reembolso atomico, isolamento de dois
 * espacos elementais, persistencia/migracao e protecao contra duplicacao de pontos.
 */
final class ElementalSelfTest {
    private ElementalSelfTest() {}

    static void run(List<String> f) {
        unlocksAndPrerequisites(f);
        passivesAndEvolution(f);
        activeSkills(f);
        elementalFinishers(f);
        replacementAndRefund(f);
        dualElementIsolation(f);
        persistenceAndMigration(f);
    }

    private static void check(List<String> f, boolean ok, String what) {
        if (!ok) f.add("4.16/" + what);
    }

    private static CharacterProfile fireProfile(int points) {
        return new CharacterProfile(true, "", List.of(5, 5, 5, 5, 5, 5), 0, 1, points, 5,
                List.of(Skills.PUNHOS.id().toString()), Elements.FIRE.id(), Elements.FIRE.id());
    }

    private static void unlocksAndPrerequisites(List<String> f) {
        check(f, Skills.conventional().size() == 15, "catalogo convencional preservado (15; Labia saiu na 4.16.2)");
        check(f, Skills.ofElement(Elements.FIRE.id()).size() == 5, "arvore de Fire (5 nos, Ember Ward experimental)");
        CharacterProfile water = new CharacterProfile(true, "", List.of(5, 5, 5, 5, 5, 5), 0, 1, 10, 5,
                List.of(), Elements.WATER.id(), Elements.WATER.id());
        check(f, "element".equals(Skills.purchaseBlocker(ElementalSkills.FIRE_HEAT_RESISTANCE, water, 10)),
                "no de Fire bloqueado sem Element Fire");
        check(f, Skills.purchaseBlocker(Skills.PUNHOS, water, 10) == null,
                "arvore convencional livre independente do Element");

        CharacterProfile fire = fireProfile(10);
        check(f, Skills.purchaseBlocker(ElementalSkills.FIRE_HEAT_RESISTANCE, fire, 10) == null,
                "raiz de Fire compravel com Fire");
        check(f, "requisito".equals(Skills.purchaseBlocker(ElementalSkills.FIRE_FLAME_ABSORPTION, fire, 10)),
                "evolucao exige pai Heat Resistance");
        CharacterProfile withRoot = fire.withElementalSkill(ElementSlot.PRIMARY,
                ElementalSkills.FIRE_HEAT_RESISTANCE.id().toString(), 1);
        check(f, Skills.purchaseBlocker(ElementalSkills.FIRE_FLAME_ABSORPTION, withRoot, 10) == null,
                "Flame Absorption liberada apos Heat Resistance");

        // Pre-requisito customizado (addon-style, fora do registro global).
        SkillDef levelGated = SkillDef.elemental(RespectCraft.id("test/level_gate"), Elements.FIRE, SkillKind.PASSIVE)
                .cost(1).pos(0, 0).prerequisite(SkillPrerequisite.minLevel(20)).build();
        check(f, "level".equals(Skills.purchaseBlocker(levelGated, fire, 10)), "pre-requisito customizado bloqueia");
        check(f, Skills.purchaseBlocker(levelGated, fire, 25) == null, "pre-requisito customizado libera");
    }

    private static void passivesAndEvolution(List<String> f) {
        // Regras de acumulacao (Dual Element)
        check(f, Math.abs(PassiveRules.combine(PassiveStacking.HIGHEST, List.of(0.3, 0.5), 0) - 0.5) < 1e-6, "stacking HIGHEST");
        check(f, Math.abs(PassiveRules.combine(PassiveStacking.ADDITIVE, List.of(0.3, 0.4), 0.6) - 0.6) < 1e-6, "stacking ADDITIVE com teto");
        check(f, Math.abs(PassiveRules.combine(PassiveStacking.MULTIPLICATIVE, List.of(0.5, 0.5), 0) - 0.75) < 1e-6, "stacking MULTIPLICATIVE");

        // Heat Resistance sozinha -> 50% reducao, sem absorcao
        CharacterProfile withHeat = fireProfile(10).withElementalSkill(ElementSlot.PRIMARY,
                ElementalSkills.FIRE_HEAT_RESISTANCE.id().toString(), 1);
        Map<net.minecraft.resources.ResourceLocation, Double> p1 = PassiveRules.activePassives(withHeat);
        check(f, p1.containsKey(PassiveEffects.FIRE_RESISTANCE_ID) && !p1.containsKey(PassiveEffects.FIRE_ABSORPTION_ID),
                "Heat Resistance ativa sozinha");
        var resOutcome = PassiveRules.resolveFireDamage(10F, p1.get(PassiveEffects.FIRE_RESISTANCE_ID), 0.0, true);
        check(f, Math.abs(resOutcome.finalDamage() - 5F) < 1e-5 && resOutcome.healAmount() == 0F && !resOutcome.cancelDamage(),
                "Heat Resistance reduz dano de fogo em 50%");

        // Evolucao para Flame Absorption -> substitui Heat Resistance (nunca ambas simultaneas!)
        CharacterProfile withAbsorb = withHeat.withElementalSkill(ElementSlot.PRIMARY,
                ElementalSkills.FIRE_FLAME_ABSORPTION.id().toString(), 2);
        Map<net.minecraft.resources.ResourceLocation, Double> p2 = PassiveRules.activePassives(withAbsorb);
        check(f, !p2.containsKey(PassiveEffects.FIRE_RESISTANCE_ID) && p2.containsKey(PassiveEffects.FIRE_ABSORPTION_ID),
                "Flame Absorption substitui Heat Resistance sem aplicacao simultanea");
        check(f, Skills.replacedBy(ElementalSkills.FIRE_HEAT_RESISTANCE, withAbsorb) == ElementalSkills.FIRE_FLAME_ABSORPTION,
                "replacedBy aponta para Flame Absorption");
        var absReady = PassiveRules.resolveFireDamage(10F, 0.0, p2.get(PassiveEffects.FIRE_ABSORPTION_ID), true);
        check(f, absReady.cancelDamage() && absReady.finalDamage() == 0F && Math.abs(absReady.healAmount() - 5F) < 1e-5,
                "Flame Absorption cancela dano de fogo e converte em cura");
        var absCooldown = PassiveRules.resolveFireDamage(10F, 0.0, p2.get(PassiveEffects.FIRE_ABSORPTION_ID), false);
        check(f, absCooldown.cancelDamage() && absCooldown.finalDamage() == 0F && absCooldown.healAmount() == 0F,
                "Flame Absorption em cadencia evita loop de cura");
    }

    private static void activeSkills(List<String> f) {
        CharacterProfile base = fireProfile(10);
        check(f, "locked".equals(ActiveSkillRules.castBlocker(ActiveSkills.FLAME_BURST, base, false, false, 0, 100)),
                "ativa bloqueada sem desbloqueio");
        CharacterProfile unlocked = base
                .withElementalSkill(ElementSlot.PRIMARY, ElementalSkills.FIRE_HEAT_RESISTANCE.id().toString(), 1)
                .withElementalSkill(ElementSlot.PRIMARY, ElementalSkills.FIRE_FLAME_BURST.id().toString(), 2);
        check(f, ActiveSkillRules.castBlocker(ActiveSkills.FLAME_BURST, unlocked, false, false, 0, 100) == null,
                "Flame Burst pronta para ativacao");
        check(f, "cooldown".equals(ActiveSkillRules.castBlocker(ActiveSkills.FLAME_BURST, unlocked, false, false, 200, 150)),
                "cooldown individual bloqueia");
        check(f, ActiveSkillRules.remainingCooldown(200, 150) == 50 && ActiveSkillRules.remainingCooldown(100, 150) == 0,
                "calculo de cooldown restante");
        check(f, "in_finisher".equals(ActiveSkillRules.castBlocker(ActiveSkills.FLAME_BURST, unlocked, true, false, 0, 100)),
                "ativa bloqueada durante finalizacao");
        check(f, "busy".equals(ActiveSkillRules.castBlocker(ActiveSkills.FLAME_BURST, unlocked, false, true, 0, 100)),
                "ativa bloqueada durante outra conjuracao");

        // Geometria de alvos
        check(f, ActiveSkillRules.inRadius(0, 0, 0, 3, 0, 0, 4.0) && !ActiveSkillRules.inRadius(0, 0, 0, 5, 0, 0, 4.0),
                "targeting RADIUS_AOE");
        double cos45 = Math.cos(Math.toRadians(45.0));
        check(f, ActiveSkillRules.inCone(0, 0, 0, 0, 0, 1, 0, 0, 3, 5.0, cos45)
                && !ActiveSkillRules.inCone(0, 0, 0, 0, 0, 1, 0, 0, -3, 5.0, cos45),
                "targeting CONE");

        // Sync de cooldown (StreamCodec)
        var sync = new GameplayNetworking.ActiveSkillStateSync(Map.of(ActiveSkills.FLAME_BURST_ID, 75));
        ByteBuf buf = Unpooled.buffer();
        GameplayNetworking.ActiveSkillStateSync.STREAM_CODEC.encode(buf, sync);
        var decoded = GameplayNetworking.ActiveSkillStateSync.STREAM_CODEC.decode(buf);
        check(f, Integer.valueOf(75).equals(decoded.cooldowns().get(ActiveSkills.FLAME_BURST_ID)),
                "ActiveSkillStateSync StreamCodec");
    }

    private static void elementalFinishers(List<String> f) {
        var rng = BirthRoulette.newRandom();
        check(f, Finishers.INFERNO_VERDICT.isElemental()
                && Elements.FIRE.id().equals(Finishers.INFERNO_VERDICT.requiredElement()),
                "Inferno Verdict exige Fire");
        // Sem Element Fire: recusada mesmo com a habilidade
        check(f, !Finishers.meetsRequirements(Finishers.INFERNO_VERDICT, s -> true, e -> false),
                "finalizacao elemental recusada sem Element");
        // Com Fire, mas sem habilidade: recusada
        check(f, !Finishers.meetsRequirements(Finishers.INFERNO_VERDICT, s -> false, Elements.FIRE.id()::equals),
                "finalizacao elemental recusada sem habilidade");
        // Com Fire e habilidade: elegivel e preferida quando selecionada
        check(f, Finishers.meetsRequirements(Finishers.INFERNO_VERDICT, s -> true, Elements.FIRE.id()::equals),
                "finalizacao elemental liberada com Element + habilidade");
        var picked = Finishers.pickFor(Finishers.all(), FinisherParticipants.Kind.MOB, null,
                s -> s.equals(ElementalSkills.FIRE_INFERNO_VERDICT.id()),
                Elements.FIRE.id()::equals, Finishers.INFERNO_VERDICT_ID, rng, d -> true);
        check(f, picked.isPresent() && picked.get() == Finishers.INFERNO_VERDICT,
                "finalizacao elemental selecionada tem preferencia");
        // Convencionais preservadas sem nenhum Element
        var conv = Finishers.pickFor(Finishers.all(), FinisherParticipants.Kind.MOB, null,
                s -> false, e -> false, null, rng, d -> true);
        check(f, conv.isPresent() && !conv.get().isElemental(), "finalizacoes convencionais independentes de Element");
    }

    private static void replacementAndRefund(List<String> f) {
        // Investe 1 + 2 + 2 + 3 = 8 SP na arvore de Fire, equipa ativa e seleciona finisher
        CharacterProfile fire = fireProfile(10)
                .withElementalSkill(ElementSlot.PRIMARY, ElementalSkills.FIRE_HEAT_RESISTANCE.id().toString(), 1)
                .withElementalSkill(ElementSlot.PRIMARY, ElementalSkills.FIRE_FLAME_ABSORPTION.id().toString(), 2)
                .withElementalSkill(ElementSlot.PRIMARY, ElementalSkills.FIRE_FLAME_BURST.id().toString(), 2)
                .withElementalSkill(ElementSlot.PRIMARY, ElementalSkills.FIRE_INFERNO_VERDICT.id().toString(), 3);
        fire = fire.withElementalLoadout(fire.elemental()
                .withEquipped(0, ElementalSkills.FIRE_FLAME_BURST.id().toString())
                .withFinisher(ElementalSkills.FIRE_INFERNO_VERDICT.id().toString()));
        check(f, fire.skillPoints() == 2 && fire.elemental().primary().invested() == 8, "SP investidos contabilizados (8)");

        // Substitui Fire -> Water
        var r1 = fire.replaceElement(ElementSlot.PRIMARY, Elements.WATER.id());
        check(f, r1.succeeded() && r1.refundedPoints() == 8 && r1.removedSkills().size() == 4,
                "substituicao reembolsa 100% (8 SP) e remove 4 nos");
        CharacterProfile water = r1.profile();
        check(f, water.skillPoints() == 10, "SP restaurados para 10");
        check(f, water.currentElement().equals(Elements.WATER.id()) && water.birthElement().equals(Elements.FIRE.id()),
                "currentElement atualizado e birthElement preservado");
        check(f, water.skills().equals(fire.skills()) && water.attributes().equals(fire.attributes())
                && water.levelRewarded() == fire.levelRewarded(),
                "habilidades convencionais, atributos e nivel preservados");
        check(f, water.elemental().primary().skills().isEmpty() && water.elemental().primary().invested() == 0,
                "arvore nova comeca vazia");
        check(f, water.elemental().equipped().get(0).isEmpty() && water.elemental().finisher().isEmpty(),
                "ativas equipadas e finalizacao da arvore substituida limpas");

        // Protecao contra duplicacao: repetir pedido com Water nao devolve nada
        var rRepeat = water.replaceElement(ElementSlot.PRIMARY, Elements.WATER.id());
        check(f, !rRepeat.succeeded() && rRepeat.outcome() == CharacterProfile.ReplaceOutcome.SAME_ELEMENT
                && rRepeat.refundedPoints() == 0 && rRepeat.profile().skillPoints() == 10,
                "pedido repetido com mesmo Element nunca duplica pontos");

        // Voltar para Fire no futuro comeca sem desbloqueios (nao armazena progresso abandonado)
        var rBack = water.replaceElement(ElementSlot.PRIMARY, Elements.FIRE.id());
        check(f, rBack.succeeded() && rBack.refundedPoints() == 0 && rBack.profile().elemental().primary().skills().isEmpty(),
                "recuperar Element antigo exige desbloquear novamente");
    }

    private static void dualElementIsolation(List<String> f) {
        CharacterProfile p = fireProfile(15);
        // Secundario trancado inicialmente
        var locked = p.replaceElement(ElementSlot.SECONDARY, Elements.WATER.id());
        check(f, !locked.succeeded() && locked.outcome() == CharacterProfile.ReplaceOutcome.SLOT_LOCKED,
                "espaco secundario trancado inicialmente");

        // Libera secundario e impede duplicar Fire nos dois espacos
        p = p.withSecondaryUnlocked(true);
        var dup = p.replaceElement(ElementSlot.SECONDARY, Elements.FIRE.id());
        check(f, !dup.succeeded() && dup.outcome() == CharacterProfile.ReplaceOutcome.DUPLICATE_ELEMENT,
                "duplicacao do mesmo Element nos dois espacos recusada");

        // Equipa Water no secundario, investe 3 SP em Fire (primario) e 4 SP simulados em Water (secundario)
        p = p.replaceElement(ElementSlot.SECONDARY, Elements.WATER.id()).profile();
        p = p.withElementalSkill(ElementSlot.PRIMARY, ElementalSkills.FIRE_HEAT_RESISTANCE.id().toString(), 1)
                .withElementalSkill(ElementSlot.PRIMARY, ElementalSkills.FIRE_FLAME_BURST.id().toString(), 2)
                .withElementalSkill(ElementSlot.SECONDARY, "respectcraft:element/water/test_node", 4);
        p = p.withElementalLoadout(p.elemental()
                .withEquipped(0, ElementalSkills.FIRE_FLAME_BURST.id().toString())
                .withEquipped(1, "respectcraft:element/water/test_node"));
        check(f, p.skillPoints() == 8 && p.hasElement(Elements.FIRE.id()) && p.hasElement(Elements.WATER.id()),
                "dois Elements ativos simultaneamente");

        // Substituir primario (Fire -> Earth) reembolsa SO os 3 SP de Fire e mantem Water (4 SP) intacto!
        var repPrimary = p.replaceElement(ElementSlot.PRIMARY, Elements.EARTH.id());
        CharacterProfile after = repPrimary.profile();
        check(f, repPrimary.succeeded() && repPrimary.refundedPoints() == 3 && after.skillPoints() == 11,
                "trocar primario reembolsa so o primario (3 SP)");
        check(f, after.elemental().secondary().element().equals(Elements.WATER.id())
                && after.elemental().secondary().invested() == 4
                && after.hasSkill("respectcraft:element/water/test_node"),
                "secundario permanece intacto ao trocar primario");
        check(f, after.elemental().equipped().get(0).isEmpty()
                && "respectcraft:element/water/test_node".equals(after.elemental().equipped().get(1)),
                "ativa do primario removida e ativa do secundario preservada");

        // Trancar secundario devolve os 4 SP dele
        CharacterProfile relocked = after.withSecondaryUnlocked(false);
        check(f, !relocked.elemental().secondaryUnlocked() && relocked.skillPoints() == 15
                && relocked.elemental().secondary().isEmpty(),
                "trancar secundario reembolsa seus pontos");
    }

    private static void persistenceAndMigration(List<String> f) {
        // Save legado (sem campo "elemental"): carrega com primario amarrado ao current_element e 0 reembolso espurio
        CompoundTag legacy = new CompoundTag();
        legacy.putBoolean("born", true);
        legacy.putInt("roll_count", 1);
        legacy.putInt("skill_points", 5);
        legacy.putString("birth_element", Elements.FIRE.id());
        legacy.putString("current_element", Elements.FIRE.id());
        CharacterProfile loadedLegacy = CharacterProfile.CODEC.parse(NbtOps.INSTANCE, legacy).getOrThrow();
        check(f, loadedLegacy.skillPoints() == 5
                && Elements.FIRE.id().equals(loadedLegacy.elemental().primary().element())
                && !loadedLegacy.elemental().secondaryUnlocked(),
                "migracao de save sem campo elemental");

        // Roundtrip Codec + StreamCodec com dois espacos e habilidades elementais
        CharacterProfile full = fireProfile(10)
                .withSecondaryUnlocked(true)
                .replaceElement(ElementSlot.SECONDARY, Elements.ICE.id()).profile()
                .withElementalSkill(ElementSlot.PRIMARY, ElementalSkills.FIRE_HEAT_RESISTANCE.id().toString(), 1)
                .withElementalSkill(ElementSlot.PRIMARY, ElementalSkills.FIRE_FLAME_BURST.id().toString(), 2);
        full = full.withElementalLoadout(full.elemental()
                .withEquipped(0, ElementalSkills.FIRE_FLAME_BURST.id().toString()));
        Tag encoded = CharacterProfile.CODEC.encodeStart(NbtOps.INSTANCE, full).getOrThrow();
        CharacterProfile fromNbt = CharacterProfile.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow();
        check(f, fromNbt.equals(full), "CharacterProfile.CODEC roundtrip com elemental");

        ByteBuf buf = Unpooled.buffer();
        CharacterProfile.STREAM_CODEC.encode(buf, full);
        CharacterProfile fromNet = CharacterProfile.STREAM_CODEC.decode(buf);
        check(f, fromNet.equals(full), "CharacterProfile.STREAM_CODEC roundtrip com elemental");

        // Integridade contra arvore primaria orfa (save corrompido/editado): reembolso idempotente
        var orphanLoadout = new ElementLoadout(false,
                new ElementSlotState(Elements.WATER.id(), List.of("respectcraft:element/water/orphan"), 6),
                ElementSlotState.EMPTY, List.of(), "");
        var bound1 = ElementLoadout.bind(orphanLoadout, Elements.FIRE.id(), true);
        var bound2 = ElementLoadout.bind(bound1.loadout(), Elements.FIRE.id(), true);
        check(f, bound1.refund() == 6 && bound2.refund() == 0
                && Elements.FIRE.id().equals(bound1.loadout().primary().element()),
                "bind de arvore orfa reembolsa uma unica vez (idempotente)");
    }
}
