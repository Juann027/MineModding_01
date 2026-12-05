package com.respectcraft.relic.ability;

import com.respectcraft.relic.RelicAbilityDef;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/**
 * Evento despachado para habilidades reativas (Etapa 4.14). {@link #amount} pode ser alterado por handlers de
 * {@link RelicAbilityDef.Trigger#DAMAGE_TAKEN} (mitigacao); o framework devolve o valor ao evento do NeoForge e nunca
 * deixa abaixo de zero.
 */
public final class RelicTrigger {
    public final RelicAbilityDef.Trigger kind;
    public final DamageSource source;
    /** Do ponto de vista do portador: quem ele atingiu/matou ou quem o atingiu (pode ser nulo). */
    public final LivingEntity other;
    public final float original;
    private float amount;

    public RelicTrigger(RelicAbilityDef.Trigger kind, DamageSource source, LivingEntity other, float amount) {
        this.kind = kind;
        this.source = source;
        this.other = other;
        this.original = amount;
        this.amount = amount;
    }

    public float amount() { return amount; }

    public void setAmount(float value) { amount = Math.max(0F, Math.min(original, value)); }
}
