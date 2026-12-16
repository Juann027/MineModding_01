package com.respectcraft.relic.synergy;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Um efeito persistente de uma sinergia ativa (Etapa 4.18.4). Tres tipos genericos cobrem as categorias pedidas sem
 * codigo por reliquia:
 * <ul>
 *   <li>{@link Kind#STAT}: camada de sinergia num stat de reliquia dos membros {@code target} (fracao na direcao boa).
 *       Recarga e custo sao stats "menor e melhor": bonus positivo DIVIDE ({@code v / (1 + k)}), entao nunca chegam a zero
 *       ou ficam negativos. Modificar uma habilidade = mudar o stat que ela le (dano, alcance, cargas, recarga, custo).</li>
 *   <li>{@link Kind#ATTRIBUTE}: modificador transitorio de atributo do jogador (defesa, ataque, velocidade, vida...).</li>
 *   <li>{@link Kind#FLAG}: marca nomeada enquanto a sinergia vale; habilidades (inclusive as reativas, por evento)
 *       consultam pela condicao de reliquia {@code synergy}. E o ponto de integracao para efeitos por evento: o efeito
 *       por evento continua sendo uma habilidade com gatilho (com a protecao de recursao que ja existe).</li>
 * </ul>
 *
 * @param kind      tipo
 * @param target    membros que recebem um efeito {@code stat} (ignorado nos outros)
 * @param key       stat (STAT), id do atributo (ATTRIBUTE) ou nome da marca (FLAG)
 * @param operation operacao do atributo (ATTRIBUTE)
 * @param amount    valor base
 * @param scaling   escalas por atributo da ficha somadas ao valor base
 * @param group     grupo de empilhamento ({@code ""} = so este efeito desta sinergia)
 * @param stacking  como combinar com outras contribuicoes do mesmo alvo e grupo
 */
public record SynergyEffect(Kind kind, MemberSelector target, String key, Operation operation, double amount,
                            List<AttributeScale> scaling, String group, StackingRule stacking) {
    public enum Kind {
        STAT, ATTRIBUTE, FLAG;

        public String id() { return name().toLowerCase(Locale.ROOT); }

        public static Kind byId(String id) {
            for (Kind k : values()) if (k.id().equals(id)) return k;
            return null;
        }
    }

    /** Operacoes de atributo (mesmos significados das vanilla). */
    public enum Operation {
        ADD("add"), MULTIPLY_BASE("multiply_base"), MULTIPLY_TOTAL("multiply_total");

        private final String id;

        Operation(String id) { this.id = id; }

        public String id() { return id; }

        public static Operation byId(String id) {
            for (Operation o : values()) if (o.id.equals(id)) return o;
            return null;
        }
    }

    public SynergyEffect {
        scaling = List.copyOf(scaling);
        group = group == null ? "" : group;
        if (target == null) target = MemberSelector.ANY;
        if (operation == null) operation = Operation.ADD;
        if (stacking == null) stacking = StackingRule.DEFAULT;
    }

    /** Valor deste efeito para o portador (base + escalas); nao finito vira {@code NaN} (descartado pelo motor). */
    public double value(SynergySnapshot s) {
        double v = amount;
        for (AttributeScale sc : scaling) v += sc.apply(s);
        return Double.isFinite(v) ? v : Double.NaN;
    }

    public Optional<String> flag() { return kind == Kind.FLAG ? Optional.of(key) : Optional.empty(); }

    public String problem(SynergyLimits limits) {
        if (kind == null) return "effect: unknown type";
        if (key == null || key.isBlank()) return "effect " + kind.id() + ": missing " + (kind == Kind.STAT ? "stat" : kind == Kind.ATTRIBUTE ? "attribute" : "flag");
        if (kind != Kind.FLAG && (!Double.isFinite(amount))) return "effect: amount must be finite";
        if (kind == Kind.STAT && Math.abs(amount) > limits.maxStatBonus()) return "effect stat: |amount| above " + limits.maxStatBonus();
        if (kind == Kind.ATTRIBUTE) {
            if (operation == null) return "effect attribute: missing operation";
            double cap = limits.maxEffect(key, operation);
            if (Math.abs(amount) > cap) return "effect attribute: |amount| above " + cap + " for " + operation.id();
        }
        if (scaling.size() > limits.maxScalingTerms()) return "effect: more than " + limits.maxScalingTerms() + " scaling terms";
        for (AttributeScale sc : scaling) {
            String p = sc.problem();
            if (p != null) return p;
        }
        String t = target.problem();
        if (t != null) return t;
        return stacking.problem();
    }
}
