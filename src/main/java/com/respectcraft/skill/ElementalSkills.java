package com.respectcraft.skill;

import com.respectcraft.RespectCraft;
import com.respectcraft.finisher.Finishers;
import com.respectcraft.profile.Elements;
import com.respectcraft.skill.active.ActiveSkills;
import com.respectcraft.skill.passive.PassiveEffects;

/**
 * Arvores de habilidades elementais do Core (Etapa 4.16).
 *
 * <p>Contem o primeiro exemplo funcional (Fire) para validar toda a arquitetura elemental: passiva inicial, passiva
 * evolutiva com substituicao, habilidade ativa e finalizacao exclusiva. As demais arvores serao preenchidas em
 * etapas futuras. Addons registram suas proprias arvores chamando {@link Skills#register(SkillDef)} com
 * {@link SkillDef#elemental}.
 */
public final class ElementalSkills {
    // ------------------------------------------------------------- Fire (exemplo funcional 4.16)

    /** Passiva inicial: reduz em 50% o dano recebido de fontes de fogo aplicaveis. */
    public static final SkillDef FIRE_HEAT_RESISTANCE = Skills.register(
            SkillDef.elemental(RespectCraft.id("element/fire/heat_resistance"), Elements.FIRE, SkillKind.PASSIVE)
                    .cost(1).pos(0, 0).iconName("mountain")
                    .effect(SkillEffect.passive(PassiveEffects.FIRE_RESISTANCE_ID, 0.50))
                    .build());

    /**
     * Passiva evolutiva: requer Heat Resistance e a substitui integralmente, convertendo dano de fogo aplicavel
     * em cura (sem aplicacao simultanea e protegido contra loops de cura).
     */
    public static final SkillDef FIRE_FLAME_ABSORPTION = Skills.register(
            SkillDef.elemental(RespectCraft.id("element/fire/flame_absorption"), Elements.FIRE, SkillKind.PASSIVE)
                    .cost(2).pos(1, -1).iconName("mountain")
                    .parent(FIRE_HEAT_RESISTANCE)
                    .replaces(FIRE_HEAT_RESISTANCE)
                    .effect(SkillEffect.passive(PassiveEffects.FIRE_ABSORPTION_ID, 0.50))
                    .build());

    /**
     * Etapa 4.16.2 (experimental): passiva de validacao do Attribute Scaling Framework — reducao de dano percentual
     * por Carisma enquanto em chamas, com protecao extra contra aliados ({@link FireScaling#EMBER_WARD}).
     */
    public static final SkillDef FIRE_EMBER_WARD = Skills.register(
            SkillDef.elemental(RespectCraft.id("element/fire/ember_ward"), Elements.FIRE, SkillKind.PASSIVE)
                    .cost(1).pos(1, 0).iconName("shield")
                    .parent(FIRE_HEAT_RESISTANCE)
                    .effect(SkillEffect.passive(PassiveEffects.EMBER_WARD_ID, 1.0))
                    .build());

    /** Habilidade ativa simples de Fire: rajada frontal de chamas com cooldown, animacao e VFX no Calamidade. */
    public static final SkillDef FIRE_FLAME_BURST = Skills.register(
            SkillDef.elemental(ActiveSkills.FLAME_BURST_SKILL_ID, Elements.FIRE, SkillKind.ACTIVE)
                    .cost(2).pos(1, 1).iconName("swords")
                    .parent(FIRE_HEAT_RESISTANCE)
                    .effect(SkillEffect.activeSkill(ActiveSkills.FLAME_BURST_ID))
                    .build());

    /** Finalizacao demonstrativa exclusiva de Fire. */
    public static final SkillDef FIRE_INFERNO_VERDICT = Skills.register(
            SkillDef.elemental(RespectCraft.id("element/fire/inferno_verdict"), Elements.FIRE, SkillKind.FINISHER)
                    .cost(3).pos(2, 0).iconName("skull")
                    .parent(FIRE_FLAME_ABSORPTION)
                    .parent(FIRE_FLAME_BURST)
                    .effect(SkillEffect.finisher(Finishers.INFERNO_VERDICT_ID))
                    .build());

    private ElementalSkills() {}

    public static void bootstrap() {
        PassiveEffects.bootstrap();
        ActiveSkills.bootstrap();
    }
}
