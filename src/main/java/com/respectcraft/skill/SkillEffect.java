package com.respectcraft.skill;

import net.minecraft.resources.ResourceLocation;

/**
 * Efeito de uma habilidade. So dados; quem aplica e o servidor ({@link SkillService}, {@code NeedsService} pela
 * Emocao).
 *
 * @param kind   o que o efeito altera
 * @param target id do atributo vanilla ({@code minecraft:generic.attack_damage}), da necessidade, da finalizacao ou
 *               do efeito do Calamidade_Awakening
 * @param amount valor (soma para atributo/humor)
 */
public record SkillEffect(Kind kind, String target, double amount) {
    public enum Kind {
        /** Soma ao atributo vanilla. */
        ATTRIBUTE_ADD,
        /** Multiplica a base do atributo vanilla ({@code +0.05} = +5%). */
        ATTRIBUTE_MULTIPLY,
        /** Soma ao alvo do humor (unidades de Needs). */
        MOOD_BONUS,
        /** Libera uma finalizacao (target = id da finalizacao). */
        FINISHER,
        /**
         * Etapa 4.10, so infraestrutura: efeito visual do Calamidade_Awakening ligado a habilidade (target = id do
         * efeito registrado com {@code Effects.register}). Nenhuma habilidade usa ainda e {@code SkillService} nao o
         * aplica (sem atributo, necessidade ou humor); quem o comecar no futuro passa por {@code fx}.
         */
        VISUAL_FX,
        /**
         * Etapa 4.16: passiva condicional ou modificador de mecanica (target = id registrado em
         * {@code PassiveEffects}, amount = intensidade/parametro).
         */
        PASSIVE,
        /**
         * Etapa 4.16: habilidade ativa utilizavel pelo jogador (target = id registrado em {@code ActiveSkills}).
         */
        ACTIVE_SKILL
    }

    public static SkillEffect add(ResourceLocation attribute, double amount) {
        return new SkillEffect(Kind.ATTRIBUTE_ADD, attribute.toString(), amount);
    }

    public static SkillEffect multiply(ResourceLocation attribute, double amount) {
        return new SkillEffect(Kind.ATTRIBUTE_MULTIPLY, attribute.toString(), amount);
    }

    public static SkillEffect mood(int bonus) {
        return new SkillEffect(Kind.MOOD_BONUS, "humor", bonus);
    }

    public static SkillEffect finisher(ResourceLocation finisher) {
        return new SkillEffect(Kind.FINISHER, finisher.toString(), 1);
    }

    /** Referencia a um efeito do Calamidade (Etapa 4.10; nao aplicado em nenhuma habilidade ainda). */
    public static SkillEffect visualFx(ResourceLocation effect) {
        return new SkillEffect(Kind.VISUAL_FX, effect.toString(), 0);
    }

    /** Passiva registrada em {@code PassiveEffects} (Etapa 4.16). */
    public static SkillEffect passive(ResourceLocation passiveId, double amount) {
        return new SkillEffect(Kind.PASSIVE, passiveId.toString(), amount);
    }

    /** Habilidade ativa registrada em {@code ActiveSkills} (Etapa 4.16). */
    public static SkillEffect activeSkill(ResourceLocation activeSkillId) {
        return new SkillEffect(Kind.ACTIVE_SKILL, activeSkillId.toString(), 1);
    }

    /** Id do efeito do Calamidade, quando este e um {@link Kind#VISUAL_FX} valido. */
    public java.util.Optional<ResourceLocation> visualFxId() {
        return kind == Kind.VISUAL_FX ? java.util.Optional.ofNullable(ResourceLocation.tryParse(target))
                : java.util.Optional.empty();
    }

    /** Id da passiva, quando este e um {@link Kind#PASSIVE} valido. */
    public java.util.Optional<ResourceLocation> passiveId() {
        return kind == Kind.PASSIVE ? java.util.Optional.ofNullable(ResourceLocation.tryParse(target))
                : java.util.Optional.empty();
    }

    /** Id da habilidade ativa, quando este e um {@link Kind#ACTIVE_SKILL} valido. */
    public java.util.Optional<ResourceLocation> activeSkillId() {
        return kind == Kind.ACTIVE_SKILL ? java.util.Optional.ofNullable(ResourceLocation.tryParse(target))
                : java.util.Optional.empty();
    }

    /** Id da finalizacao, quando este e um {@link Kind#FINISHER} valido. */
    public java.util.Optional<ResourceLocation> finisherId() {
        return kind == Kind.FINISHER ? java.util.Optional.ofNullable(ResourceLocation.tryParse(target))
                : java.util.Optional.empty();
    }
}
