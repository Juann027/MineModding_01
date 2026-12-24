package com.respectcraft.relic.forge;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.respectcraft.relic.RelicRequirement;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * Receita da Arcane Forge (Etapa 4.18.2). <b>Dados</b>: {@code data/<ns>/arcane_forge/<caminho>.json}, listada no
 * {@code index.json} do namespace (lida do jar nos dois lados, como as definicoes de reliquia). Nao ha razao de XP,
 * heranca ou consumo universais: cada receita declara tudo (direcao do dono, {@code docs/RELIC_EVOLUTION_ROADMAP.md} §3).
 *
 * <pre>
 * { "id": "respectcraft:dev/forge/mastery_infusion", "mode": "evolve", "dev_only": true,
 *   "inputs": [
 *     { "role": "primary", "requirement": { "relic": "respectcraft:dev/mastery/prism_path", "unprotected": false } },
 *     { "role": "donor", "requirement": { "relic": "respectcraft:dev/mastery/prism_path" }, "consume": true, "xp": true }
 *   ],
 *   "output": { "xp_ratio": 0.5, "rolls": "keep", "specializations": "keep" } }
 * </pre>
 *
 * <p><b>Modos.</b> {@code evolve}: exatamente um {@code primary}, que nunca e consumido e mantem a identidade (id,
 * origem, sementes, rolagens intrinsecas, flags) salvo o que a receita mudar explicitamente; {@code output.relic}
 * opcional transforma a definicao. {@code create}: uma copia nova de {@code output.relic} (identidade derivada da
 * semente do plano: a previa mostra exatamente o que sai).
 *
 * <p><b>Ingrediente.</b> {@code requirement} = {@link RelicRequirement} (o mesmo contrato da 4.18.1); {@code consume}
 * (padrao {@code false}: retido); {@code xp} (contribui XP com {@code output.xp_ratio}); {@code weight} (peso nas
 * rolagens {@code weighted}; 0 = nao contribui); {@code specializations} (contribui caminhos no modo {@code union}).
 * Regras fixas de seguranca (nao configuraveis): copia protegida nunca e consumida; equipada nunca e consumida sem
 * {@code allow_equipped}; a mesma copia nao entra duas vezes.
 *
 * <p><b>Apresentacao</b> (Etapa 4.18.3, opcional): {@code "presentation": { "profile": "respectcraft:cosmic", "scale": 1.6 }}
 * escolhe o perfil da cena de fusao e o tamanho dela ({@link Presentation}). Nao muda nada da transacao.
 */
public record ForgeRecipe(ResourceLocation id, Mode mode, List<Input> inputs, Output output, boolean devOnly, boolean allowEquipped,
                          String name, Presentation presentation) {
    public static final int MAX_INPUTS = 6;

    public enum Mode {
        EVOLVE, CREATE;
        public static final Codec<Mode> CODEC = Codec.STRING.comapFlatMap(s -> switch (s.toLowerCase(Locale.ROOT)) {
            case "evolve" -> DataResult.success(EVOLVE);
            case "create" -> DataResult.success(CREATE);
            default -> DataResult.error(() -> "forge mode must be evolve or create: " + s);
        }, m -> m.name().toLowerCase(Locale.ROOT));
    }

    public enum Role {
        PRIMARY, DONOR, CATALYST, MATERIAL;
        public static final Codec<Role> CODEC = Codec.STRING.comapFlatMap(s -> {
            for (Role r : values()) if (r.id().equals(s.toLowerCase(Locale.ROOT))) return DataResult.success(r);
            return DataResult.error(() -> "forge role must be primary, donor, catalyst or material: " + s);
        }, Role::id);
        public String id() { return name().toLowerCase(Locale.ROOT); }
    }

    /**
     * Rolagens intrinsecas do resultado. {@code KEEP}: as do primario (evolve) ou do primeiro ingrediente com peso (create);
     * {@code WEIGHTED}: media ponderada das qualidades dos ingredientes com peso que tem o stat; {@code BEST}: a melhor
     * qualidade entre eles; {@code NEW}: rolagem nova controlada pela semente do plano (so quando a receita pede).
     */
    public enum Rolls {
        KEEP, WEIGHTED, BEST, NEW;
        public static final Codec<Rolls> CODEC = lower(values(), "forge rolls");
    }

    /** Stat do resultado que nenhum ingrediente tem: {@code MINIMUM} (qualidade 0, nunca sorteia) ou {@code NEW} (semente do plano). */
    public enum Missing {
        MINIMUM, NEW;
        public static final Codec<Missing> CODEC = lower(values(), "forge missing");
    }

    /** {@code KEEP}: as do primario; {@code NONE}: nenhuma; {@code UNION}: as do primario + as validas dos contribuintes. */
    public enum Specs {
        KEEP, NONE, UNION;
        public static final Codec<Specs> CODEC = lower(values(), "forge specializations");
    }

    public record Input(Role role, RelicRequirement requirement, boolean consume, boolean xp, double weight, boolean specializations) {
        public static final Codec<Input> CODEC = RecordCodecBuilder.<Input>create(i -> i.group(
                Role.CODEC.fieldOf("role").forGetter(Input::role),
                RelicRequirement.CODEC.optionalFieldOf("requirement", RelicRequirement.ANY).forGetter(Input::requirement),
                Codec.BOOL.optionalFieldOf("consume", false).forGetter(Input::consume),
                Codec.BOOL.optionalFieldOf("xp", false).forGetter(Input::xp),
                Codec.DOUBLE.optionalFieldOf("weight", 0.0).forGetter(Input::weight),
                Codec.BOOL.optionalFieldOf("specializations", false).forGetter(Input::specializations)
        ).apply(i, Input::new)).validate(in -> Double.isFinite(in.weight()) && in.weight() >= 0 && in.weight() <= 100
                ? DataResult.success(in) : DataResult.error(() -> "forge input weight must be in [0, 100]"));
    }

    /**
     * @param relic        definicao do resultado (create: obrigatoria; evolve: transforma o primario)
     * @param xpRatio      fracao da XP dos ingredientes com {@code xp} que chega ao resultado (0..1)
     * @param crossDefinition aceita XP de outra definicao
     * @param keepXp       evolve: o primario mantem a XP que tinha (padrao true)
     * @param fixed        qualidade fixa (0..1) de stats do resultado, por id (sobrepoe a heranca)
     */
    public record Output(Optional<ResourceLocation> relic, double xpRatio, boolean crossDefinition, boolean keepXp, Rolls rolls,
                         Missing missing, Map<String, Double> fixed, Specs specializations) {
        public static final Output DEFAULT = new Output(Optional.empty(), 0, false, true, Rolls.KEEP, Missing.MINIMUM, Map.of(), Specs.KEEP);
        public static final Codec<Output> CODEC = RecordCodecBuilder.<Output>create(i -> i.group(
                ResourceLocation.CODEC.optionalFieldOf("relic").forGetter(Output::relic),
                Codec.DOUBLE.optionalFieldOf("xp_ratio", 0.0).forGetter(Output::xpRatio),
                Codec.BOOL.optionalFieldOf("cross_definition", false).forGetter(Output::crossDefinition),
                Codec.BOOL.optionalFieldOf("keep_xp", true).forGetter(Output::keepXp),
                Rolls.CODEC.optionalFieldOf("rolls", Rolls.KEEP).forGetter(Output::rolls),
                Missing.CODEC.optionalFieldOf("missing", Missing.MINIMUM).forGetter(Output::missing),
                Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("fixed", Map.of()).forGetter(Output::fixed),
                Specs.CODEC.optionalFieldOf("specializations", Specs.KEEP).forGetter(Output::specializations)
        ).apply(i, Output::new)).validate(o -> {
            if (!Double.isFinite(o.xpRatio()) || o.xpRatio() < 0 || o.xpRatio() > 1) return DataResult.error(() -> "forge xp_ratio must be in [0, 1]");
            for (double q : o.fixed().values()) if (!Double.isFinite(q) || q < 0 || q > 1) return DataResult.error(() -> "forge fixed quality must be in [0, 1]");
            return DataResult.success(o);
        });
    }

    /**
     * Apresentacao da fusao (Etapa 4.18.3): perfil de {@code arcane_forge/fusion_profiles.json} e escala do tempo da cena
     * (0.5 = receita simples e curta ... 3 = fusao excepcional e longa). <b>So visual</b>: o resultado ja esta gravado
     * antes da cena; perfil desconhecido cai no padrao.
     */
    public record Presentation(ResourceLocation profile, double scale) {
        public static final Presentation DEFAULT = new Presentation(com.respectcraft.relic.forge.fusion.FusionProfiles.DEFAULT, 1.0);
        public static final Codec<Presentation> CODEC = RecordCodecBuilder.<Presentation>create(i -> i.group(
                ResourceLocation.CODEC.optionalFieldOf("profile", DEFAULT.profile()).forGetter(Presentation::profile),
                Codec.DOUBLE.optionalFieldOf("scale", 1.0).forGetter(Presentation::scale)
        ).apply(i, Presentation::new)).validate(p -> Double.isFinite(p.scale())
                && p.scale() >= com.respectcraft.relic.forge.fusion.FusionTimeline.MIN_SCALE
                && p.scale() <= com.respectcraft.relic.forge.fusion.FusionTimeline.MAX_SCALE
                ? DataResult.success(p) : DataResult.error(() -> "forge presentation scale must be in [0.5, 3]"));
    }

    public static final Codec<ForgeRecipe> CODEC = RecordCodecBuilder.<ForgeRecipe>create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("id").forGetter(ForgeRecipe::id),
            Mode.CODEC.fieldOf("mode").forGetter(ForgeRecipe::mode),
            Input.CODEC.listOf().fieldOf("inputs").forGetter(ForgeRecipe::inputs),
            Output.CODEC.optionalFieldOf("output", Output.DEFAULT).forGetter(ForgeRecipe::output),
            Codec.BOOL.optionalFieldOf("dev_only", false).forGetter(ForgeRecipe::devOnly),
            Codec.BOOL.optionalFieldOf("allow_equipped", false).forGetter(ForgeRecipe::allowEquipped),
            Codec.STRING.optionalFieldOf("name", "").forGetter(ForgeRecipe::name),
            Presentation.CODEC.optionalFieldOf("presentation", Presentation.DEFAULT).forGetter(ForgeRecipe::presentation)
    ).apply(i, ForgeRecipe::new)).validate(r -> {
        String problem = r.problem();
        return problem == null ? DataResult.success(r) : DataResult.error(() -> r.id() + ": " + problem);
    });

    public ForgeRecipe {
        inputs = List.copyOf(inputs);
        if (name == null) name = "";
        if (presentation == null) presentation = Presentation.DEFAULT;
    }

    /** Primeiro problema estrutural (null = valida). Conferido no Codec e no self-test. */
    public String problem() {
        if (inputs.isEmpty() || inputs.size() > MAX_INPUTS) return "a recipe needs 1.." + MAX_INPUTS + " inputs";
        long primaries = inputs.stream().filter(in -> in.role() == Role.PRIMARY).count();
        if (mode == Mode.EVOLVE) {
            if (primaries != 1) return "evolve needs exactly one primary input";
            if (primaryIndex() != 0) return "the primary input must come first";
            if (inputs.get(0).consume()) return "the primary input of an evolve recipe is never consumed";
        } else {
            if (output.relic().isEmpty()) return "create needs output.relic";
            if (primaries > 1) return "at most one primary input";
        }
        return null;
    }

    public int primaryIndex() {
        for (int k = 0; k < inputs.size(); k++) if (inputs.get(k).role() == Role.PRIMARY) return k;
        return -1;
    }

    public String translationKey() { return "forge." + id.getNamespace() + "." + id.getPath().replace('/', '.'); }

    private static <E extends Enum<E>> Codec<E> lower(E[] values, String what) {
        return Codec.STRING.comapFlatMap(s -> {
            for (E e : values) if (e.name().equalsIgnoreCase(s)) return DataResult.success(e);
            return DataResult.error(() -> what + ": unknown value " + s);
        }, e -> e.name().toLowerCase(Locale.ROOT));
    }
}
