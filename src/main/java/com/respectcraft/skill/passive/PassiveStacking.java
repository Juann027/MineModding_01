package com.respectcraft.skill.passive;

/**
 * Regras explicitas de acumulacao quando duas passivas de mesmo tipo coexistem (ex.: Primary + Secondary Element
 * ativos ao mesmo tempo, Etapa 4.16). Puro.
 */
public enum PassiveStacking {
    /** Usa apenas o maior valor entre as fontes ativas. */
    HIGHEST,
    /** Soma os valores (limitado a {@code maxAmount} quando {@code > 0}). */
    ADDITIVE,
    /** Combina reducoes multiplicativamente: {@code 1 - prod(1 - v)}. */
    MULTIPLICATIVE,
    /** Apenas a fonte de maior prioridade (ou maior valor no empate) atua. */
    OVERRIDE
}
