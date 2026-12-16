package com.respectcraft.relic.synergy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Limites de seguranca do motor (Etapa 4.18.4). Os padroes sao de DESENVOLVIMENTO, conservadores, documentados e
 * configuraveis no servidor; nao sao balanceamento de producao (os valores finais sao decisao pendente do Juan). Eles
 * valem DEPOIS do empilhamento de cada grupo e de novo no total do alvo, entao nenhuma combinacao de definicoes
 * ultrapassa estes valores (nada de multiplicador sem limite, recarga negativa, velocidade invalida, NaN/infinito).
 *
 * <p>Atributos do jogador: cada atributo tem o proprio teto de {@code add} e o proprio teto multiplicativo
 * ({@link #attributeCaps()}); um atributo sem entrada usa {@link #maxAttributeAdd()} / {@link #maxAttributeMultiply()}.
 * O teto multiplicativo vale para o FATOR COMBINADO da camada de sinergia num atributo:
 * {@code (1 + multiply_base) * (1 + multiply_total)} fica sempre em {@code [1 + MIN_MULTIPLY, 1 + teto]}, ou seja,
 * entre 10% e {@code 1 + teto} do valor sem sinergia, por mais operacoes que se somem.
 *
 * @param maxStatBonus         total da camada de sinergia num stat (fracao, simetrico). O {@code RelicMath} ainda aplica
 *                             o proprio teto e os limites do stat.
 * @param maxAttributeAdd      |soma| de modificadores {@code add} num atributo sem teto proprio
 * @param maxAttributeMultiply fator multiplicativo combinado maximo (menos 1) num atributo sem teto proprio
 * @param maxDefinitions       definicoes no catalogo
 * @param maxEffects           efeitos por definicao
 * @param maxConditionNodes    nos de condicao por definicao
 * @param maxConditionDepth    profundidade da arvore de condicoes
 * @param maxScalingTerms      escalas por efeito
 * @param attributeCaps        tetos por atributo (id completo, ex.: {@code minecraft:generic.armor})
 */
public record SynergyLimits(double maxStatBonus, double maxAttributeAdd, double maxAttributeMultiply, int maxDefinitions,
                            int maxEffects, int maxConditionNodes, int maxConditionDepth, int maxScalingTerms,
                            Map<String, AttributeCap> attributeCaps) {

    /** Teto de um atributo: |soma de add| e fator multiplicativo combinado maximo (menos 1). */
    public record AttributeCap(double add, double multiply) {
        public String problem() {
            if (!(Double.isFinite(add) && add > 0 && add <= 1024)) return "add cap must be in (0, 1024]";
            if (!(Double.isFinite(multiply) && multiply > 0 && multiply <= 10)) return "multiply cap must be in (0, 10]";
            return null;
        }
    }

    /**
     * Tetos conservadores por atributo (Etapa 4.18.4, revisao de QA). Pensados para que nenhuma sinergia mude o jogo
     * de forma extrema; sao padroes de desenvolvimento e ficam como decisao pendente do Juan.
     */
    public static final Map<String, AttributeCap> DEFAULT_CAPS = caps(
            "minecraft:generic.movement_speed", 0.03, 0.3,
            "minecraft:generic.flying_speed", 0.02, 0.3,
            "minecraft:generic.attack_speed", 1.0, 0.5,
            "minecraft:generic.attack_damage", 4.0, 0.5,
            "minecraft:generic.armor", 8.0, 0.5,
            "minecraft:generic.armor_toughness", 4.0, 0.5,
            "minecraft:generic.max_health", 10.0, 0.5,
            "minecraft:generic.knockback_resistance", 0.3, 0.3,
            "minecraft:generic.attack_knockback", 1.0, 0.5,
            "minecraft:generic.luck", 2.0, 0.5,
            "minecraft:generic.jump_strength", 0.1, 0.2,
            "minecraft:generic.step_height", 0.5, 0.5,
            "minecraft:generic.scale", 0.25, 0.25,
            "minecraft:generic.gravity", 0.02, 0.25,
            "minecraft:generic.safe_fall_distance", 3.0, 0.5,
            "minecraft:generic.fall_damage_multiplier", 0.5, 0.5,
            "minecraft:generic.oxygen_bonus", 2.0, 0.5,
            "minecraft:player.block_interaction_range", 1.0, 0.25,
            "minecraft:player.entity_interaction_range", 1.0, 0.25,
            "minecraft:player.block_break_speed", 0.5, 0.5);

    public static final SynergyLimits DEFAULT = new SynergyLimits(0.5, 5.0, 0.5, 1024, 16, 48, 6, 4, DEFAULT_CAPS);

    /** Piso dos multiplicativos: o atributo nunca cai a zero ou abaixo por sinergia (fator combinado >= 0,1). */
    public static final double MIN_MULTIPLY = -0.9;

    public SynergyLimits {
        attributeCaps = attributeCaps == null ? Map.of() : Collections.unmodifiableMap(new TreeMap<>(attributeCaps));
    }

    /** Sem tetos por atributo: todo atributo usa os tetos gerais. */
    public SynergyLimits(double maxStatBonus, double maxAttributeAdd, double maxAttributeMultiply, int maxDefinitions,
                         int maxEffects, int maxConditionNodes, int maxConditionDepth, int maxScalingTerms) {
        this(maxStatBonus, maxAttributeAdd, maxAttributeMultiply, maxDefinitions, maxEffects, maxConditionNodes,
                maxConditionDepth, maxScalingTerms, Map.of());
    }

    public SynergyLimits withAttributeCaps(Map<String, AttributeCap> caps) {
        return new SynergyLimits(maxStatBonus, maxAttributeAdd, maxAttributeMultiply, maxDefinitions, maxEffects,
                maxConditionNodes, maxConditionDepth, maxScalingTerms, caps);
    }

    public String problem() {
        if (!(maxStatBonus > 0 && maxStatBonus <= 5)) return "max_stat_bonus must be in (0, 5]";
        if (!(maxAttributeAdd > 0 && maxAttributeAdd <= 1024)) return "max_attribute_add must be in (0, 1024]";
        if (!(maxAttributeMultiply > 0 && maxAttributeMultiply <= 10)) return "max_attribute_multiply must be in (0, 10]";
        if (maxDefinitions < 1 || maxEffects < 1 || maxConditionNodes < 1 || maxConditionDepth < 1 || maxScalingTerms < 0) return "limits must be positive";
        for (Map.Entry<String, AttributeCap> e : attributeCaps.entrySet()) {
            String p = e.getValue() == null ? "missing cap" : e.getValue().problem();
            if (p != null) return "attribute_caps " + e.getKey() + ": " + p;
        }
        return null;
    }

    public double maxAdd(String attribute) {
        AttributeCap c = attributeCaps.get(attribute);
        return c != null ? c.add() : maxAttributeAdd;
    }

    public double maxMultiply(String attribute) {
        AttributeCap c = attributeCaps.get(attribute);
        return c != null ? c.multiply() : maxAttributeMultiply;
    }

    /** Teto do |amount| de UM efeito na validacao (add ou um multiplicativo isolado). */
    public double maxEffect(String attribute, SynergyEffect.Operation op) {
        return op == SynergyEffect.Operation.ADD ? maxAdd(attribute) : maxMultiply(attribute);
    }

    public double clampStat(double v) { return Double.isFinite(v) ? Math.max(-maxStatBonus, Math.min(maxStatBonus, v)) : 0; }

    /** {@code add} num atributo: simetrico no teto do atributo. */
    public double clampAdd(String attribute, double v) {
        if (!Double.isFinite(v)) return 0;
        double cap = maxAdd(attribute);
        return Math.max(-cap, Math.min(cap, v));
    }

    /**
     * Prende os dois multiplicativos de um atributo juntos. Devolve {@code [multiply_base, multiply_total]} com
     * {@code (1+b)*(1+t)} em {@code [1+MIN_MULTIPLY, 1+teto]} e cada um, sozinho, em {@code [MIN_MULTIPLY, teto]}.
     */
    public double[] clampMultipliers(String attribute, double base, double total) {
        double cap = maxMultiply(attribute);
        double b = Double.isFinite(base) ? Math.max(MIN_MULTIPLY, Math.min(cap, base)) : 0;
        double t = Double.isFinite(total) ? total : 0;
        double lo = Math.max(MIN_MULTIPLY, (1 + MIN_MULTIPLY) / (1 + b) - 1);
        double hi = Math.min(cap, (1 + cap) / (1 + b) - 1);
        t = Math.max(lo, Math.min(hi, t));
        return new double[]{b, t};
    }

    /**
     * Le a lista de configuracao {@code attribute_caps}: cada entrada e {@code id=add,multiply} (o multiplicativo e
     * opcional; sem ele vale {@code fallbackMultiply}). Entradas invalidas sao ignoradas e relatadas.
     */
    public static Map<String, AttributeCap> parseCaps(List<String> entries, double fallbackMultiply, List<String> problems) {
        Map<String, AttributeCap> out = new TreeMap<>();
        if (entries == null) return out;
        for (String raw : entries) {
            String s = raw == null ? "" : raw.trim();
            int eq = s.indexOf('=');
            String id = eq > 0 ? s.substring(0, eq).trim().toLowerCase(Locale.ROOT) : "";
            if (id.isEmpty() || id.indexOf(':') <= 0) {
                problems.add("attribute_caps \"" + s + "\": expected <namespace:attribute>=<add>[,<multiply>]");
                continue;
            }
            String[] parts = s.substring(eq + 1).split(",", -1);
            try {
                if (parts.length > 2) throw new NumberFormatException("too many values");
                double add = Double.parseDouble(parts[0].trim());
                double mul = parts.length > 1 ? Double.parseDouble(parts[1].trim()) : fallbackMultiply;
                AttributeCap cap = new AttributeCap(add, mul);
                String p = cap.problem();
                if (p != null) { problems.add("attribute_caps " + id + ": " + p); continue; }
                if (out.put(id, cap) != null) problems.add("attribute_caps " + id + ": declared twice (last one wins)");
            } catch (NumberFormatException ex) {
                problems.add("attribute_caps \"" + s + "\": expected <namespace:attribute>=<add>[,<multiply>]");
            }
        }
        return out;
    }

    /** Forma de configuracao dos tetos ({@code id=add,multiply}), na ordem dos ids. */
    public static List<String> formatCaps(Map<String, AttributeCap> caps) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, AttributeCap> e : new TreeMap<>(caps).entrySet()) {
            out.add(e.getKey() + "=" + num(e.getValue().add()) + "," + num(e.getValue().multiply()));
        }
        return out;
    }

    private static String num(double v) {
        return v == Math.rint(v) && Math.abs(v) < 1e15 ? String.valueOf((long) v) : String.valueOf(v);
    }

    private static Map<String, AttributeCap> caps(Object... kv) {
        Map<String, AttributeCap> m = new TreeMap<>();
        for (int i = 0; i < kv.length; i += 3) m.put((String) kv[i], new AttributeCap((Double) kv[i + 1], (Double) kv[i + 2]));
        return Collections.unmodifiableMap(m);
    }
}
