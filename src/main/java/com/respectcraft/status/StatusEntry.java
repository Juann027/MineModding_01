package com.respectcraft.status;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.network.chat.Component;

/**
 * Uma linha do painel Body & Status (Etapa 4.16.1). So exibicao: os valores vem dos sistemas de gameplay (passivas,
 * modificadores de atributo, efeitos vanilla, consumiveis), nunca de uma conta paralela.
 *
 * @param category    o que a linha e
 * @param group       tipo de dano disputado por resistencia/imunidade/absorcao ({@code "fire"}, {@code "fall"},
 *                    {@code "all"}...; vazio para as outras categorias). Traducao em {@link #groupLabel}.
 * @param label       nome curto (ex.: "Fire damage", "Heat Resistance", "Speed II")
 * @param value       valor efetivo ja formatado (ex.: "-50%", "+4", "Immune")
 * @param source      de onde vem (ex.: "Fire · Primary"); pode ser vazio
 * @param color       cor de destaque (ARGB)
 * @param ticksLeft   duracao restante em ticks; {@link #NO_DURATION} ou {@link #INFINITE}
 * @param harmful     debuff/penalidade (o painel usa tom de alerta)
 * @param conditional so vale sob uma condicao (o painel marca)
 * @param details     linhas extras da dica
 */
public record StatusEntry(StatusCategory category, String group, Component label, Component value, Component source,
                          int color, int ticksLeft, boolean harmful, boolean conditional, List<Component> details) {
    public static final int NO_DURATION = -1;
    public static final int INFINITE = Integer.MAX_VALUE;

    public StatusEntry {
        Objects.requireNonNull(category, "category");
        group = group == null ? "" : group;
        label = label == null ? Component.empty() : label;
        value = value == null ? Component.empty() : value;
        source = source == null ? Component.empty() : source;
        details = details == null ? List.of() : List.copyOf(details);
    }

    /** Nome traduzido de um tipo de dano ({@code status.respectcraft.damage.<grupo>}, com o id como reserva). */
    public static Component groupLabel(String group) {
        return Component.translatableWithFallback("status.respectcraft.damage." + group, group);
    }

    public static Builder builder(StatusCategory category, Component label, Component value) {
        return new Builder(category, label, value);
    }

    /** Linha de mitigacao de um tipo de dano (o rotulo e o nome do tipo). */
    public static Builder mitigation(StatusCategory category, String group, Component value) {
        return new Builder(category, groupLabel(group), value).group(group);
    }

    public static final class Builder {
        private final StatusCategory category;
        private final Component label, value;
        private String group = "";
        private Component source = Component.empty();
        private int color = 0xFFD8C9A3;
        private int ticks = NO_DURATION;
        private boolean harmful, conditional;
        private final List<Component> details = new ArrayList<>();

        private Builder(StatusCategory category, Component label, Component value) {
            this.category = category;
            this.label = label;
            this.value = value;
        }

        public Builder group(String group) { this.group = group; return this; }
        public Builder source(Component source) { this.source = source; return this; }
        public Builder color(int argb) { this.color = argb; return this; }
        public Builder ticks(int ticks) { this.ticks = ticks; return this; }
        public Builder harmful(boolean harmful) { this.harmful = harmful; return this; }
        public Builder conditional(boolean conditional) { this.conditional = conditional; return this; }
        public Builder detail(Component line) { if (line != null) details.add(line); return this; }

        public StatusEntry build() {
            return new StatusEntry(category, group, label, value, source, color, ticks, harmful, conditional, details);
        }
    }
}
