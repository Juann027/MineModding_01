package com.respectcraft.scaling;

import com.respectcraft.profile.CharacterAttribute;
import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Condicao de um termo ou de uma propriedade (Etapa 4.16.2). Pura sobre o {@link ScalingContext} (atributos + flags),
 * para que o resultado possa ser memorizado. Condicoes do mundo (alvo aliado, em chamas, vida baixa) chegam como
 * flags, calculadas no servidor por {@link ScalingConditions#flagsFor}.
 *
 * @param id             id estavel (diagnostico)
 * @param translationKey texto da condicao no menu K e no Body & Status
 * @param test           avaliacao
 * @param flag           a flag que a satisfaz, quando for uma condicao de flag (a descricao mostra o valor "com a
 *                       condicao"); null nas outras
 */
public record ScalingCondition(ResourceLocation id, String translationKey, Predicate<ScalingContext> test,
                               ResourceLocation flag, Object[] args) {
    public ScalingCondition {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(test, "test");
        args = args == null ? new Object[0] : args.clone();
    }

    public boolean test(ScalingContext ctx) { return test.test(ctx); }

    public Component describe() { return Component.translatableWithFallback(translationKey, id.toString(), args); }

    /** Verdadeira quando a flag esta presente no contexto. Texto: {@code scaling.condition.<ns>.<path>}. */
    public static ScalingCondition flag(ResourceLocation flag) {
        return new ScalingCondition(flag, "scaling.condition." + flag.getNamespace() + "." + flag.getPath().replace('/', '.'),
                ctx -> ctx.has(flag), flag, null);
    }

    /** Limiar de atributo: {@code atributo >= valor}. */
    public static ScalingCondition attributeAtLeast(CharacterAttribute attribute, int value) {
        return new ScalingCondition(ResourceLocation.fromNamespaceAndPath("respectcraft", "attribute_at_least/" + attribute.id() + "/" + value),
                "scaling.condition.respectcraft.attribute_at_least", ctx -> ctx.attribute(attribute) >= value, null,
                new Object[]{Component.translatable("attribute.respectcraft." + attribute.id()), value});
    }

    /** Negacao (ex.: "alvo nao e aliado"). */
    public static ScalingCondition not(ScalingCondition c) {
        return new ScalingCondition(c.id().withSuffix("/not"), "scaling.condition.respectcraft.not",
                ctx -> !c.test(ctx), null, new Object[]{c.describe()});
    }
}
