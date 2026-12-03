package com.respectcraft.skill.active;

import com.respectcraft.profile.Element;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * Definicao reutilizavel de uma habilidade ativa elemental ou de addon (Etapa 4.16).
 * Suporta cooldown individual, timeline de conjuracao, animacao do jogador, VFX do Calamidade, selecao de alvos,
 * condicoes de ativacao e cancelamento seguro.
 */
public final class ActiveSkillDef {
    public enum Targeting {
        /** Apenas o proprio conjurador. */
        SELF,
        /** Alvo unico mais proximo na linha de visao. */
        LINE_OF_SIGHT,
        /** Cone frontal a partir do olhar do conjurador ({@code radius} = angulo em graus do meio-cone). */
        CONE,
        /** Area circular em volta do conjurador. */
        RADIUS_AOE
    }

    public enum CancelReason {
        DEATH,
        HURT,
        FINISHER,
        ELEMENT_REPLACED,
        DIMENSION_CHANGE,
        LOGOUT,
        SERVER_STOPPING,
        MANUAL
    }

    /** Condicao extra no servidor (vazio = permitido; presente = chave/mensagem de bloqueio). */
    @FunctionalInterface
    public interface Condition {
        Optional<String> check(ServerPlayer caster, ActiveSkillDef def);

        Condition NONE = (caster, def) -> Optional.empty();
        Condition ON_GROUND = (caster, def) -> caster.onGround() ? Optional.empty() : Optional.of("not_on_ground");
    }

    /** Comportamento da timeline no servidor (inicio, ticks intermediarios, execucao principal e cancelamento). */
    public interface Handler {
        default void onStart(CastContext ctx) {}
        default void onTick(CastContext ctx, int elapsedTick) {}
        void onExecute(CastContext ctx, List<LivingEntity> targets);
        default void onCancel(CastContext ctx, CancelReason reason) {}
    }

    public record CastContext(ServerPlayer caster, ActiveSkillDef def, long startTick) {}

    private final ResourceLocation id;
    private final String elementId;
    private final ResourceLocation requiredSkill;
    private final int cooldownTicks;
    private final int castTicks;
    private final int executeTick;
    private final boolean interruptOnHurt;
    private final Targeting targeting;
    private final double range;
    private final double radius;
    private final ResourceLocation animation;
    private final ResourceLocation fxId;
    private final Condition condition;
    private final Handler handler;

    private ActiveSkillDef(Builder b) {
        this.id = Objects.requireNonNull(b.id, "id");
        String norm = b.elementId == null || b.elementId.isEmpty() ? "" : Element.normalizeId(b.elementId);
        if (b.elementId != null && !b.elementId.isEmpty() && norm == null) {
            throw new IllegalArgumentException("Element id invalido na habilidade ativa " + id + ": " + b.elementId);
        }
        this.elementId = norm == null ? "" : norm;
        this.requiredSkill = b.requiredSkill;
        this.cooldownTicks = Math.max(0, b.cooldownTicks);
        this.castTicks = Math.max(0, b.castTicks);
        this.executeTick = Math.max(0, Math.min(this.castTicks, b.executeTick));
        this.interruptOnHurt = b.interruptOnHurt;
        this.targeting = Objects.requireNonNull(b.targeting, "targeting");
        this.range = Math.max(0.0, b.range);
        this.radius = Math.max(0.0, b.radius);
        this.animation = b.animation;
        this.fxId = b.fxId;
        this.condition = b.condition == null ? Condition.NONE : b.condition;
        this.handler = Objects.requireNonNull(b.handler, "handler");
    }

    public ResourceLocation id() { return id; }
    public String elementId() { return elementId; }
    public ResourceLocation requiredSkill() { return requiredSkill; }
    public int cooldownTicks() { return cooldownTicks; }
    public int castTicks() { return castTicks; }
    public int executeTick() { return executeTick; }
    public boolean interruptOnHurt() { return interruptOnHurt; }
    public Targeting targeting() { return targeting; }
    public double range() { return range; }
    public double radius() { return radius; }
    public ResourceLocation animation() { return animation; }
    public ResourceLocation fxId() { return fxId; }
    public Condition condition() { return condition; }
    public Handler handler() { return handler; }

    public String translationKey() { return "activeskill." + id.getNamespace() + "." + id.getPath().replace('/', '.'); }

    public static Builder builder(ResourceLocation id) { return new Builder(id); }

    public static final class Builder {
        private final ResourceLocation id;
        private String elementId = "";
        private ResourceLocation requiredSkill;
        private int cooldownTicks = 60;
        private int castTicks = 0;
        private int executeTick = 0;
        private boolean interruptOnHurt = false;
        private Targeting targeting = Targeting.RADIUS_AOE;
        private double range = 4.0;
        private double radius = 4.0;
        private ResourceLocation animation;
        private ResourceLocation fxId;
        private Condition condition = Condition.NONE;
        private Handler handler;

        private Builder(ResourceLocation id) { this.id = id; }

        public Builder element(String elementId) { this.elementId = elementId; return this; }
        public Builder element(Element element) { this.elementId = element.id(); return this; }
        public Builder requiredSkill(ResourceLocation skillId) { this.requiredSkill = skillId; return this; }
        public Builder cooldownTicks(int ticks) { this.cooldownTicks = ticks; return this; }
        public Builder castTicks(int totalTicks, int executeTick) {
            this.castTicks = totalTicks;
            this.executeTick = executeTick;
            return this;
        }
        public Builder interruptOnHurt(boolean interrupt) { this.interruptOnHurt = interrupt; return this; }
        public Builder targeting(Targeting targeting, double range, double radius) {
            this.targeting = targeting;
            this.range = range;
            this.radius = radius;
            return this;
        }
        public Builder animation(ResourceLocation animId) { this.animation = animId; return this; }
        public Builder fx(ResourceLocation fxId) { this.fxId = fxId; return this; }
        public Builder condition(Condition condition) { this.condition = condition; return this; }
        public Builder handler(Handler handler) { this.handler = handler; return this; }

        public ActiveSkillDef build() { return new ActiveSkillDef(this); }
    }
}
