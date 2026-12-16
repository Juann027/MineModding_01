package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.respectcraft.profile.CharacterAttribute;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * Condicao reutilizavel (Etapa 4.14) para equipar uma reliquia, ativar uma habilidade ou manter um passivo ligado.
 * Pura: avaliada sobre um {@link RelicContext}. JSON: objeto com {@code type}. Tipos: {@code health_below},
 * {@code health_above} ({@code fraction}), {@code sneaking}, {@code sprinting}, {@code moving}, {@code airborne},
 * {@code in_water}, {@code dimension} ({@code id}), {@code biome} ({@code id} ou {@code tag}), {@code time}
 * ({@code day}/{@code night}), {@code nearby_entities} ({@code radius}, {@code min}, {@code hostile_only}),
 * {@code attribute} ({@code attribute}, {@code min}), {@code equipped_with} ({@code relic} ou {@code classification}),
 * {@code element} ({@code id}), {@code synergy} ({@code id} de uma sinergia ativa ou {@code flag}; Etapa 4.18.4, nunca
 * dentro de uma sinergia), {@code not} ({@code condition}). Gatilhos por evento (dano recebido/causado, abate, queda, pulo) nao sao condicoes:
 * ficam em {@link RelicAbilityDef#trigger}.
 */
public sealed interface RelicCondition {
    boolean test(RelicContext ctx);

    String type();

    static boolean all(List<RelicCondition> conditions, RelicContext ctx) {
        for (RelicCondition c : conditions) if (!c.test(ctx)) return false;
        return true;
    }

    record HealthBelow(double fraction) implements RelicCondition {
        public boolean test(RelicContext ctx) { return ctx.healthFraction() < fraction; }
        public String type() { return "health_below"; }
    }

    record HealthAbove(double fraction) implements RelicCondition {
        public boolean test(RelicContext ctx) { return ctx.healthFraction() > fraction; }
        public String type() { return "health_above"; }
    }

    record Flag(String type) implements RelicCondition {
        public boolean test(RelicContext ctx) {
            return switch (type) {
                case "sneaking" -> ctx.sneaking();
                case "sprinting" -> ctx.sprinting();
                case "moving" -> ctx.moving();
                case "airborne" -> ctx.airborne();
                case "in_water" -> ctx.inWater();
                default -> false;
            };
        }
    }

    record Dimension(ResourceLocation id) implements RelicCondition {
        public boolean test(RelicContext ctx) { return id.equals(ctx.dimension()); }
        public String type() { return "dimension"; }
    }

    record Biome(Optional<ResourceLocation> id, Optional<ResourceLocation> tag) implements RelicCondition {
        public boolean test(RelicContext ctx) {
            return id.map(i -> i.equals(ctx.biome())).orElse(true) && tag.map(ctx::biomeIn).orElse(true);
        }
        public String type() { return "biome"; }
    }

    record Time(boolean day) implements RelicCondition {
        public boolean test(RelicContext ctx) { return ctx.daytime() == day; }
        public String type() { return "time"; }
    }

    record Nearby(double radius, int min, boolean hostileOnly) implements RelicCondition {
        public boolean test(RelicContext ctx) { return ctx.nearbyEntities(Math.min(radius, 32), hostileOnly) >= min; }
        public String type() { return "nearby_entities"; }
    }

    record AttributeAtLeast(CharacterAttribute attribute, int min) implements RelicCondition {
        public boolean test(RelicContext ctx) { return ctx.attribute(attribute) >= min; }
        public String type() { return "attribute"; }
    }

    record EquippedWith(Optional<ResourceLocation> relic, Optional<String> classification) implements RelicCondition {
        public boolean test(RelicContext ctx) { return ctx.equippedWith(relic.orElse(null), classification.orElse(null)); }
        public String type() { return "equipped_with"; }
    }

    /** Etapa 4.17: o portador tem este Element ativo (Elemental Skill Framework; id completo, ex. respectcraft:water). */
    record ElementIs(ResourceLocation id) implements RelicCondition {
        @Override public boolean test(RelicContext ctx) { return id.toString().equals(ctx.element()); }
        public String type() { return "element"; }
    }

    /**
     * Etapa 4.18.4: uma sinergia ativa ({@code id}) ou uma marca de sinergia ({@code flag}) no portador. Ponto de
     * integracao de efeitos por EVENTO: uma habilidade reativa com esta condicao so dispara enquanto a sinergia vale.
     */
    record SynergyIs(Optional<ResourceLocation> id, Optional<String> flag) implements RelicCondition {
        public boolean test(RelicContext ctx) {
            if (id.isEmpty() && flag.isEmpty()) return false;
            return ctx.synergy(id.orElse(null), flag.orElse(null));
        }
        public String type() { return "synergy"; }
    }

    /** Usa a condicao {@code synergy} em algum ponto da arvore? (sinergias nao podem; evita dependencia/ciclo). */
    static boolean readsSynergy(RelicCondition c) {
        return c instanceof SynergyIs || (c instanceof Not n && readsSynergy(n.condition()));
    }

    record Not(RelicCondition condition) implements RelicCondition {
        public boolean test(RelicContext ctx) { return !condition.test(ctx); }
        public String type() { return "not"; }
    }

    List<String> FLAGS = List.of("sneaking", "sprinting", "moving", "airborne", "in_water");

    private static MapCodec<? extends RelicCondition> codecFor(String type) {
        if (FLAGS.contains(type)) return MapCodec.unit(new Flag(type));
        return switch (type) {
            case "health_below" -> Codec.DOUBLE.fieldOf("fraction").xmap(HealthBelow::new, HealthBelow::fraction);
            case "health_above" -> Codec.DOUBLE.fieldOf("fraction").xmap(HealthAbove::new, HealthAbove::fraction);
            case "dimension" -> ResourceLocation.CODEC.fieldOf("id").xmap(Dimension::new, Dimension::id);
            case "element" -> ResourceLocation.CODEC.fieldOf("id").xmap(ElementIs::new, ElementIs::id);
            case "biome" -> RecordCodecBuilder.<Biome>mapCodec(i -> i.group(
                    ResourceLocation.CODEC.optionalFieldOf("id").forGetter(Biome::id),
                    ResourceLocation.CODEC.optionalFieldOf("tag").forGetter(Biome::tag)).apply(i, Biome::new));
            case "time" -> Codec.STRING.fieldOf("of").xmap(s -> new Time(!s.equalsIgnoreCase("night")), t -> t.day() ? "day" : "night");
            case "nearby_entities" -> RecordCodecBuilder.<Nearby>mapCodec(i -> i.group(
                    Codec.DOUBLE.optionalFieldOf("radius", 8.0).forGetter(Nearby::radius),
                    Codec.INT.optionalFieldOf("min", 1).forGetter(Nearby::min),
                    Codec.BOOL.optionalFieldOf("hostile_only", true).forGetter(Nearby::hostileOnly)).apply(i, Nearby::new));
            case "attribute" -> RecordCodecBuilder.<AttributeAtLeast>mapCodec(i -> i.group(
                    RelicStatDef.Scaling.ATTRIBUTE_CODEC.fieldOf("attribute").forGetter(AttributeAtLeast::attribute),
                    Codec.INT.fieldOf("min").forGetter(AttributeAtLeast::min)).apply(i, AttributeAtLeast::new));
            case "equipped_with" -> RecordCodecBuilder.<EquippedWith>mapCodec(i -> i.group(
                    ResourceLocation.CODEC.optionalFieldOf("relic").forGetter(EquippedWith::relic),
                    Codec.STRING.optionalFieldOf("classification").forGetter(EquippedWith::classification)).apply(i, EquippedWith::new));
            case "synergy" -> RecordCodecBuilder.<SynergyIs>mapCodec(i -> i.group(
                    ResourceLocation.CODEC.optionalFieldOf("id").forGetter(SynergyIs::id),
                    Codec.STRING.optionalFieldOf("flag").forGetter(SynergyIs::flag)).apply(i, SynergyIs::new))
                    .flatXmap(c -> c.id().isPresent() != c.flag().isPresent() ? DataResult.success(c)
                            : DataResult.<SynergyIs>error(() -> "synergy condition needs exactly one of 'id' or 'flag'"), DataResult::success);
            case "not" -> RecordCodecBuilder.<Not>mapCodec(i -> i.group(
                    Codec.lazyInitialized(() -> RelicCondition.CODEC).fieldOf("condition").forGetter(Not::condition)).apply(i, Not::new));
            default -> null;
        };
    }

    Codec<String> TYPE_CODEC = Codec.STRING.validate(t -> codecFor(t) != null ? DataResult.success(t)
            : DataResult.error(() -> "unknown relic condition type '" + t + "'"));

    Codec<RelicCondition> CODEC = TYPE_CODEC.dispatch("type", RelicCondition::type, RelicCondition::codecFor);
}
