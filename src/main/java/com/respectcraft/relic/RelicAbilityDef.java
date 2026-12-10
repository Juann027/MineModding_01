package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * Uma habilidade de reliquia (Etapa 4.14): so dados. O comportamento vem do handler registrado para {@link #type} em
 * {@code relic.ability.RelicAbilityTypes} (tipos genericos reutilizaveis ou mecanicas proprias de reliquias excepcionais).
 * O framework cuida de evento, rede, persistencia, recarga, cargas, modos, condicoes e desbloqueio por nivel; o handler
 * so faz a mecanica.
 *
 * @param id             id estavel dentro da reliquia (estado gravado usa este id; nao renomear)
 * @param type           handler ({@code respectcraft:attribute_bonus}, {@code respectcraft:resonance}, ...)
 * @param activation     passiva, ativa (tecla), reativa (evento), alternavel (tecla liga/desliga)
 * @param trigger        evento das reativas
 * @param conditions     condicoes para ativar/manter (todas precisam valer)
 * @param cooldownStat   stat com a recarga em segundos (opcional)
 * @param chargesStat    stat com o numero de cargas (opcional; com cargas, a recarga vale por carga)
 * @param unlockLevel    nivel da copia que libera a habilidade (1 = desde a descoberta)
 * @param modes          modos alternaveis (Shift + tecla troca); vazio = sem modos
 * @param exclusiveGroup grupo exclusivo de habilidade: de varias reliquias equipadas, so a primeira do grupo age
 * @param params         parametros do handler (texto; numeros como texto)
 * @param playerAnimation animacao do jogador (Animation Manager) ao ativar, opcional
 * @param requires       Etapa 4.18.1: requisitos de desbloqueio alem do nivel (patente, especializacao, outras
 *                       habilidades, condicoes, compostos) — {@link RelicUnlock}; conferidos so no servidor
 * @param icon           Etapa 4.17.1: textura 16x16 do cartao de habilidade no menu K (opcional; sem ela o cartao usa o
 *                       icone do kit pelo tipo de ativacao). So visual.
 */
public record RelicAbilityDef(String id, ResourceLocation type, Activation activation, Optional<Trigger> trigger,
                              List<RelicCondition> conditions, Optional<String> cooldownStat, Optional<String> chargesStat,
                              int unlockLevel, List<String> modes, Optional<String> exclusiveGroup,
                              Map<String, String> params, Optional<ResourceLocation> playerAnimation, Optional<ResourceLocation> icon,
                              RelicUnlock requires) {
    /** Construtor do formato anterior a Etapa 4.18.1 (sem {@code requires}). */
    public RelicAbilityDef(String id, ResourceLocation type, Activation activation, Optional<Trigger> trigger,
                           List<RelicCondition> conditions, Optional<String> cooldownStat, Optional<String> chargesStat,
                           int unlockLevel, List<String> modes, Optional<String> exclusiveGroup,
                           Map<String, String> params, Optional<ResourceLocation> playerAnimation, Optional<ResourceLocation> icon) {
        this(id, type, activation, trigger, conditions, cooldownStat, chargesStat, unlockLevel, modes, exclusiveGroup, params,
                playerAnimation, icon, RelicUnlock.NONE);
    }

    public enum Activation {
        PASSIVE, ACTIVE, REACTIVE, TOGGLE;
        public static final Codec<Activation> CODEC = Codec.STRING.comapFlatMap(s -> {
            for (Activation a : values()) if (a.name().equalsIgnoreCase(s)) return DataResult.success(a);
            return DataResult.error(() -> "unknown activation '" + s + "'");
        }, a -> a.name().toLowerCase(Locale.ROOT));

        /** Usa a tecla de habilidade de reliquia. */
        public boolean keyed() { return this == ACTIVE || this == TOGGLE; }
    }

    /** Eventos das habilidades reativas (despachados pelo framework, nunca por handler proprio). */
    public enum Trigger {
        DAMAGE_TAKEN, DAMAGE_DEALT, KILL, FALL, JUMP;
        public static final Codec<Trigger> CODEC = Codec.STRING.comapFlatMap(s -> {
            for (Trigger t : values()) if (t.name().equalsIgnoreCase(s)) return DataResult.success(t);
            return DataResult.error(() -> "unknown trigger '" + s + "'");
        }, t -> t.name().toLowerCase(Locale.ROOT));
    }

    public static final Codec<RelicAbilityDef> CODEC = RecordCodecBuilder.<RelicAbilityDef>create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(RelicAbilityDef::id),
            ResourceLocation.CODEC.fieldOf("type").forGetter(RelicAbilityDef::type),
            Activation.CODEC.fieldOf("activation").forGetter(RelicAbilityDef::activation),
            Trigger.CODEC.optionalFieldOf("trigger").forGetter(RelicAbilityDef::trigger),
            RelicCondition.CODEC.listOf().optionalFieldOf("conditions", List.of()).forGetter(RelicAbilityDef::conditions),
            Codec.STRING.optionalFieldOf("cooldown_stat").forGetter(RelicAbilityDef::cooldownStat),
            Codec.STRING.optionalFieldOf("charges_stat").forGetter(RelicAbilityDef::chargesStat),
            Codec.INT.optionalFieldOf("unlock_level", 1).forGetter(RelicAbilityDef::unlockLevel),
            Codec.STRING.listOf().optionalFieldOf("modes", List.of()).forGetter(RelicAbilityDef::modes),
            Codec.STRING.optionalFieldOf("exclusive_group").forGetter(RelicAbilityDef::exclusiveGroup),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("params", Map.of()).forGetter(RelicAbilityDef::params),
            ResourceLocation.CODEC.optionalFieldOf("player_animation").forGetter(RelicAbilityDef::playerAnimation),
            ResourceLocation.CODEC.optionalFieldOf("icon").forGetter(RelicAbilityDef::icon),
            RelicUnlock.CODEC.optionalFieldOf("requires", RelicUnlock.NONE).forGetter(RelicAbilityDef::requires)
    ).apply(i, RelicAbilityDef::new)).validate(a -> a.problem() == null ? DataResult.success(a) : DataResult.error(a::problem));

    public RelicAbilityDef {
        conditions = List.copyOf(conditions);
        modes = List.copyOf(modes);
        params = Map.copyOf(params);
        if (requires == null) requires = RelicUnlock.NONE;
    }

    public String problem() {
        if (!id.matches("[a-z0-9_]+")) return "ability id '" + id + "' must be [a-z0-9_]+";
        if (activation == Activation.REACTIVE && trigger.isEmpty()) return "ability " + id + ": reactive needs a trigger";
        if (activation != Activation.REACTIVE && trigger.isPresent()) return "ability " + id + ": only reactive abilities take a trigger";
        if (unlockLevel < 1) return "ability " + id + ": unlock_level must be >= 1";
        if (params.size() > 32) return "ability " + id + ": at most 32 params";
        if (modes.size() > 8) return "ability " + id + ": at most 8 modes";
        return null;
    }

    public double param(String key, double fallback) {
        String v = params.get(key);
        if (v == null) return fallback;
        try {
            return Double.parseDouble(v);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public String param(String key, String fallback) { return params.getOrDefault(key, fallback); }

    /** Chaves do estado gravado na copia (recarga, cargas, alternavel, modo). */
    public String cooldownKey() { return "cd:" + id; }
    public String chargesKey() { return "ch:" + id; }
    public String rechargeKey() { return "rc:" + id; }
    public String toggleKey() { return "tg:" + id; }
    public String modeKey() { return "md:" + id; }
}
