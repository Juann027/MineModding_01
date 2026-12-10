package com.respectcraft.relic;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Planejamento de transferencia de XP e de uso de duplicatas (Etapa 4.18.1) — SO LEITURA. Contrato para a Arcane Forge
 * (Etapa 4.18.2): a forja vai chamar {@link #plan} para mostrar a previa e, depois da confirmacao, aplicar o plano na
 * transacao atomica dela. Aqui nada e consumido, gravado, apagado ou sorteado, e nao existe razao de conversao
 * permanente: quem chama passa a {@link Policy} (a economia definitiva aguarda decisao do dono).
 *
 * <p>Regras fixas (seguranca, nao economia): doador e alvo distintos, conhecidos e da mesma definicao (salvo
 * {@code crossDefinition}); nunca a mesma copia duas vezes; copia protegida ({@code PROTECTED}) ou equipada nao doa;
 * o alvo nunca passa do nivel maximo — o excesso e informado ({@code overflow}), nunca descartado em silencio; a
 * qualidade intrinseca, as sementes e as especializacoes do alvo nao mudam.
 */
public final class RelicTransfer {
    private RelicTransfer() {}

    /**
     * Politica da transferencia (decidida por quem chama).
     *
     * @param ratio            fracao da XP do doador que chega ao alvo (0..1)
     * @param crossDefinition  aceita doador de outra definicao
     * @param allowEquipped    aceita doador equipado
     */
    public record Policy(double ratio, boolean crossDefinition, boolean allowEquipped) {
        public Policy {
            if (!Double.isFinite(ratio) || ratio < 0 || ratio > 1) throw new IllegalArgumentException("ratio must be in [0, 1]");
        }
    }

    public enum Refusal {
        OK, NO_TARGET, TARGET_UNKNOWN, TARGET_NO_PROGRESSION, TARGET_MAX_LEVEL, DONOR_UNKNOWN, SAME_COPY, DUPLICATE_DONOR,
        DIFFERENT_DEFINITION, DONOR_PROTECTED, DONOR_EQUIPPED, NOTHING_TO_TRANSFER;
        public boolean ok() { return this == OK; }
        public String id() { return name().toLowerCase(Locale.ROOT); }
    }

    /** Um doador como a forja o ve: definicao (nula se desconhecida), copia e se esta equipada. */
    public record Donor(RelicDefinition def, RelicInstance instance, boolean equipped) {}

    /**
     * Plano: XP que chegaria ao alvo, nivel antes/depois, excesso que nao caberia e o primeiro motivo de recusa.
     * {@code accepted} = doadores aceitos na ordem.
     */
    public record Plan(Refusal refusal, int gained, int levelBefore, int levelAfter, long overflow, List<UUID> accepted) {
        public boolean ok() { return refusal.ok(); }
    }

    public static Plan plan(RelicDefinition targetDef, RelicInstance target, List<Donor> donors, Policy policy) {
        if (target == null) return new Plan(Refusal.NO_TARGET, 0, 0, 0, 0, List.of());
        if (targetDef == null) return new Plan(Refusal.TARGET_UNKNOWN, 0, 0, 0, 0, List.of());
        RelicProgressionDef p = targetDef.progression().orElse(null);
        if (p == null) return new Plan(Refusal.TARGET_NO_PROGRESSION, 0, 1, 1, 0, List.of());
        int before = RelicProgression.level(p, target.xp());
        if (target.xp() >= RelicProgression.maxXp(p)) return new Plan(Refusal.TARGET_MAX_LEVEL, 0, before, before, 0, List.of());
        Set<UUID> seen = new HashSet<>();
        List<UUID> accepted = new ArrayList<>();
        long total = 0;
        for (Donor d : donors) {
            Refusal r = check(targetDef, target, d, policy, seen);
            if (!r.ok()) return new Plan(r, 0, before, before, 0, List.of());
            accepted.add(d.instance().instanceId());
            total += (long) Math.floor(d.instance().xp() * policy.ratio());
        }
        if (total <= 0) return new Plan(Refusal.NOTHING_TO_TRANSFER, 0, before, before, 0, List.copyOf(accepted));
        int after = RelicProgression.addXp(p, target.xp(), total);
        long overflow = (long) target.xp() + total - after;
        return new Plan(Refusal.OK, after - target.xp(), before, RelicProgression.level(p, after), overflow, List.copyOf(accepted));
    }

    private static Refusal check(RelicDefinition targetDef, RelicInstance target, Donor d, Policy policy, Set<UUID> seen) {
        if (d == null || d.instance() == null || d.def() == null) return Refusal.DONOR_UNKNOWN;
        if (d.instance().instanceId().equals(target.instanceId())) return Refusal.SAME_COPY;
        if (!seen.add(d.instance().instanceId())) return Refusal.DUPLICATE_DONOR;
        if (!policy.crossDefinition() && !d.def().id().equals(targetDef.id())) return Refusal.DIFFERENT_DEFINITION;
        if (d.instance().protectedFlag()) return Refusal.DONOR_PROTECTED;
        if (d.equipped() && !policy.allowEquipped()) return Refusal.DONOR_EQUIPPED;
        return Refusal.OK;
    }
}
