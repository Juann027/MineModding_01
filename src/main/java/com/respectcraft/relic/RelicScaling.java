package com.respectcraft.relic;

import com.respectcraft.RespectCraft;
import com.respectcraft.profile.CharacterAttribute;
import com.respectcraft.scaling.PropertyFormat;
import com.respectcraft.scaling.ScalableProperty;
import com.respectcraft.scaling.ScaledValue;
import com.respectcraft.scaling.ScaledValues;
import com.respectcraft.scaling.ScalingCache;
import com.respectcraft.scaling.ScalingContext;
import com.respectcraft.scaling.ScalingFormula;
import com.respectcraft.scaling.ScalingRegistry;
import com.respectcraft.scaling.ScalingSnapshot;
import com.respectcraft.scaling.ScalingTerm;
import com.respectcraft.scaling.SkillScaling;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;

/**
 * Ponte entre os stats de reliquia e a escala canonica ({@code com.respectcraft.scaling}), Etapa 4.18.1. Cada stat com
 * escala vira ate duas {@link ScalableProperty} do dono {@code RELIC} (id da definicao) no {@link ScalingRegistry}:
 * {@code <stat>/relative} (melhoria relativa na direcao boa) e {@code <stat>/add} (soma na direcao boa), base 0,
 * limitadas. As escalas curtas antigas ({@code scaling: [{attribute, per_point, mode}]}) viram termos canonicos
 * {@code offset(BASE, per_point)} nas mesmas propriedades (mesmo resultado numerico da Etapa 4.14, conferido no
 * {@code RelicSelfTest}); o {@code attribute_scaling} ({@link RelicScalingDef}) acrescenta termos com qualquer formula
 * e condicao canonica.
 *
 * <p>Avaliacao: pelo {@link ScalingCache} (memoria por dono + atributos + condicoes; nada por tick). Ativas usam
 * {@link #snapshot} (atributos fixados na ativacao). Fonte unica: o servidor (gameplay) e a interface (descricao) leem os
 * mesmos valores; o cliente so recebe os numeros prontos do servidor.
 */
public final class RelicScaling {
    /** Limites padrao das escalas curtas (os mesmos da Etapa 4.14: {@code RelicMath.MIN_SCALING/MAX_SCALING}). */
    public static final double LEGACY_MIN = -0.5, LEGACY_MAX = 2.0;
    private static final Map<ResourceLocation, SkillScaling> REGISTERED = new ConcurrentHashMap<>();

    private RelicScaling() {}

    /** Valores das duas camadas de escala de um stat (e os resultados canonicos, para a descricao). */
    public record Scaled(double relative, double add, ScaledValue relativeValue, ScaledValue addValue) {
        public static final Scaled NONE = new Scaled(0, 0, null, null);
        public boolean any() { return relative != 0 || add != 0; }
    }

    public static ResourceLocation relativeId(ResourceLocation def, String stat) { return def.withSuffix("/" + stat + "/relative"); }

    public static ResourceLocation addId(ResourceLocation def, String stat) { return def.withSuffix("/" + stat + "/add"); }

    /** Chave do dono no cache (a mesma do {@code ScalingRegistry}). */
    static String ownerKey(ResourceLocation def) { return "relic:" + def; }

    /** Propriedades canonicas de um stat (vazio = sem escala). */
    public static List<ScalableProperty> properties(ResourceLocation def, RelicStatDef stat) {
        List<ScalingTerm> rel = new ArrayList<>(), add = new ArrayList<>();
        for (RelicStatDef.Scaling s : stat.scaling()) {
            ScalingTerm t = ScalingTerm.flat(s.attribute(), ScalingFormula.offset(CharacterAttribute.BASE, s.perPoint()));
            (s.mode() == RelicStatDef.ScalingMode.ADD ? add : rel).add(t);
        }
        RelicScalingDef canon = stat.attributeScaling().orElse(null);
        if (canon != null) {
            rel.addAll(canon.build(RelicScalingDef.Mode.RELATIVE));
            add.addAll(canon.build(RelicScalingDef.Mode.ADD));
        }
        List<ScalableProperty> out = new ArrayList<>(2);
        if (!rel.isEmpty()) {
            double lo = canon != null && canon.relative().isPresent() ? canon.relative().get().get(0) : LEGACY_MIN;
            double hi = canon != null && canon.relative().isPresent() ? canon.relative().get().get(1) : LEGACY_MAX;
            ScalableProperty.Builder b = ScalableProperty.builder(relativeId(def, stat.id())).format(PropertyFormat.PERCENT).base(0).range(lo, hi);
            rel.forEach(b::term);
            out.add(b.build());
        }
        if (!add.isEmpty()) {
            double span = Math.max(1e-6, stat.ceiling() - stat.floor());
            double lo = canon != null && canon.add().isPresent() ? canon.add().get().get(0) : -span;
            double hi = canon != null && canon.add().isPresent() ? canon.add().get().get(1) : span;
            ScalableProperty.Builder b = ScalableProperty.builder(addId(def, stat.id())).format(PropertyFormat.NUMBER).base(0).range(lo, hi);
            add.forEach(b::term);
            out.add(b.build());
        }
        return out;
    }

    /** Escala canonica inteira de uma definicao (todas as propriedades de todos os stats). */
    public static SkillScaling compile(RelicDefinition def) {
        SkillScaling.Builder b = SkillScaling.builder();
        for (RelicStatDef s : def.stats()) for (ScalableProperty p : properties(def.id(), s)) b.property(p);
        return b.build();
    }

    /** Registra a definicao no {@code ScalingRegistry} (dono {@code RELIC}); chamado por {@link Relics#register}. */
    static void register(RelicDefinition def) {
        SkillScaling scaling = compile(def);
        REGISTERED.put(def.id(), scaling);
        if (scaling.isEmpty()) return;
        try {
            ScalingRegistry.register(ScalingRegistry.OwnerKind.RELIC, def.id(), scaling);
        } catch (IllegalStateException e) {
            RespectCraft.LOGGER.warn("Relic scaling for {} already registered", def.id());
        }
    }

    /** Escala da definicao: a registrada (mesmo objeto do catalogo) ou compilada na hora (definicoes de teste). */
    public static SkillScaling of(RelicDefinition def) {
        SkillScaling reg = REGISTERED.get(def.id());
        return reg != null && Relics.get(def.id()) == def ? reg : compile(def);
    }

    /** Contexto canonico com os atributos da ficha (neutro {@link CharacterAttribute#BASE} sem nascimento) e as condicoes. */
    public static ScalingContext context(Map<CharacterAttribute, Integer> attributes, Collection<ResourceLocation> flags) {
        List<Integer> values = new ArrayList<>(CharacterAttribute.values().length);
        for (CharacterAttribute a : CharacterAttribute.values()) values.add(attributes.getOrDefault(a, CharacterAttribute.BASE));
        return new ScalingContext(values, flags == null ? Set.of() : Set.copyOf(flags));
    }

    /** Valores de toda a definicao no contexto (cache canonico). */
    public static ScaledValues values(RelicDefinition def, ScalingContext ctx) {
        SkillScaling scaling = of(def);
        return scaling.isEmpty() ? ScaledValues.EMPTY : ScalingCache.values(ownerKey(def.id()), scaling, ctx);
    }

    /** Camadas de escala de um stat a partir dos valores ja avaliados da definicao. */
    public static Scaled of(ResourceLocation def, RelicStatDef stat, ScaledValues values) {
        if (values == null || values.isEmpty()) return Scaled.NONE;
        ScaledValue rel = values.get(relativeId(def, stat.id())), add = values.get(addId(def, stat.id()));
        if (rel == null && add == null) return Scaled.NONE;
        return new Scaled(rel == null ? 0 : rel.value(), add == null ? 0 : add.value(), rel, add);
    }

    /** Snapshot canonico da ativacao (atributos fixados; condicoes do alvo podem ser aplicadas depois). */
    public static ScalingSnapshot snapshot(RelicDefinition def, ScalingContext ctx) {
        SkillScaling scaling = of(def);
        return scaling.isEmpty() ? ScalingSnapshot.NONE : new ScalingSnapshot(ownerKey(def.id()), scaling, ctx);
    }

    /** Escala de um stat avulso, sem cache (testes e o formato antigo do {@code RelicMath.effective}). */
    public static Scaled direct(RelicStatDef stat, ScalingContext ctx) {
        ResourceLocation tmp = RespectCraft.id("relic_stat");
        List<ScalableProperty> props = properties(tmp, stat);
        if (props.isEmpty()) return Scaled.NONE;
        SkillScaling.Builder b = SkillScaling.builder();
        props.forEach(b::property);
        return of(tmp, stat, b.build().evaluate(ctx));
    }
}
