package com.respectcraft.skill.passive;

import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/**
 * Definicao de uma passiva condicional ou modificador de mecanica (Etapa 4.16). Registrada em
 * {@link PassiveEffects} (Core e addons). Orientada a eventos: nenhum processamento por tick e necessario.
 */
public final class PassiveDef {
    /** Gancho para dano recebido pelo jogador (pode alterar o valor, cancelar ou converter em cura). */
    @FunctionalInterface
    public interface IncomingDamageHook {
        void onIncomingDamage(IncomingContext ctx);
    }

    /** Gancho para dano causado pelo jogador (modificadores de combate, aplicar efeitos ao acertar). */
    @FunctionalInterface
    public interface OutgoingDamageHook {
        void onOutgoingDamage(OutgoingContext ctx);
    }

    public static final class IncomingContext {
        public final ServerPlayer player;
        public final DamageSource source;
        public final double amount;
        private float damage;
        private boolean canceled;
        private float heal;

        public IncomingContext(ServerPlayer player, DamageSource source, float initialDamage, double amount) {
            this.player = player;
            this.source = source;
            this.damage = initialDamage;
            this.amount = amount;
        }

        public float damage() { return damage; }
        public void setDamage(float damage) { this.damage = Math.max(0F, damage); }
        public boolean canceled() { return canceled; }
        public void cancel() { this.canceled = true; this.damage = 0F; }
        public float heal() { return heal; }
        public void addHeal(float heal) { if (heal > 0F) this.heal += heal; }
    }

    public static final class OutgoingContext {
        public final ServerPlayer attacker;
        public final LivingEntity target;
        public final DamageSource source;
        public final double amount;
        private float damage;

        public OutgoingContext(ServerPlayer attacker, LivingEntity target, DamageSource source, float initialDamage, double amount) {
            this.attacker = attacker;
            this.target = target;
            this.source = source;
            this.damage = initialDamage;
            this.amount = amount;
        }

        public float damage() { return damage; }
        public void setDamage(float damage) { this.damage = Math.max(0F, damage); }
    }

    private final ResourceLocation id;
    private final PassiveStacking stacking;
    private final int priority;
    private final double maxAmount;
    private final Predicate<ServerPlayer> environment;
    private final IncomingDamageHook incomingHook;
    private final OutgoingDamageHook outgoingHook;

    private PassiveDef(Builder b) {
        this.id = Objects.requireNonNull(b.id, "id");
        this.stacking = Objects.requireNonNull(b.stacking, "stacking");
        this.priority = b.priority;
        this.maxAmount = b.maxAmount;
        this.environment = b.environment;
        this.incomingHook = b.incomingHook;
        this.outgoingHook = b.outgoingHook;
    }

    public ResourceLocation id() { return id; }
    public PassiveStacking stacking() { return stacking; }
    public int priority() { return priority; }
    public double maxAmount() { return maxAmount; }
    public boolean environmentApplies(ServerPlayer player) { return environment == null || environment.test(player); }
    public IncomingDamageHook incomingHook() { return incomingHook; }
    public OutgoingDamageHook outgoingHook() { return outgoingHook; }

    public String translationKey() { return "passive." + id.getNamespace() + "." + id.getPath().replace('/', '.'); }

    public static Builder builder(ResourceLocation id) { return new Builder(id); }

    public static final class Builder {
        private final ResourceLocation id;
        private PassiveStacking stacking = PassiveStacking.HIGHEST;
        private int priority = 0;
        private double maxAmount = 0.0;
        private Predicate<ServerPlayer> environment;
        private IncomingDamageHook incomingHook;
        private OutgoingDamageHook outgoingHook;

        private Builder(ResourceLocation id) { this.id = id; }

        public Builder stacking(PassiveStacking stacking) { this.stacking = stacking; return this; }
        public Builder priority(int priority) { this.priority = priority; return this; }
        public Builder maxAmount(double maxAmount) { this.maxAmount = maxAmount; return this; }
        public Builder environment(Predicate<ServerPlayer> env) { this.environment = env; return this; }
        public Builder onIncomingDamage(IncomingDamageHook hook) { this.incomingHook = hook; return this; }
        public Builder onOutgoingDamage(OutgoingDamageHook hook) { this.outgoingHook = hook; return this; }

        public PassiveDef build() { return new PassiveDef(this); }
    }
}
