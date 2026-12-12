package com.respectcraft.relic;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.respectcraft.RespectCraft;
import com.respectcraft.finisher.BossDefeatEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Regras de recompensa de reliquia por dados (Etapa 4.18.4): {@code data/<ns>/relic_reward/<caminho>.json}. Ligam uma
 * FONTE de jogo (derrota de chefe com credito, conquista/descoberta de exploracao) a uma reliquia ou a um pool, com
 * chance. Infraestrutura apenas: o mod nao traz nenhuma regra de sobrevivencia (a economia e o elenco de reliquias sao
 * decisoes do Juan). Regras:
 * <ul>
 *   <li>uma regra de jogo NUNCA entrega reliquia {@code dev_only} (recusada no carregamento; pools ignoram dev_only);</li>
 *   <li>uma regra {@code dev_only} nunca dispara por evento real: so pelo comando {@code /respectcraft relic reward test};</li>
 *   <li>a copia sai por {@link RelicAcquisition#grant} (instancia, rolagens, origem {@code reward:<regra>} e acervo).</li>
 * </ul>
 */
public final class RelicRewards extends SimpleJsonResourceReloadListener {
    public static final String DIRECTORY = "relic_reward";
    private static final Gson GSON = new GsonBuilder().create();

    /** Fonte de jogo da regra. */
    public record Source(String type, Optional<ResourceLocation> id, boolean finisherOnly) {
        public static final List<String> TYPES = List.of("boss_defeat", "advancement");
        public static final Codec<Source> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("type").forGetter(Source::type),
                ResourceLocation.CODEC.optionalFieldOf("id").forGetter(Source::id),
                Codec.BOOL.optionalFieldOf("finisher_only", false).forGetter(Source::finisherOnly)).apply(i, Source::new));
    }

    /**
     * @param source  quando
     * @param relic   tipo fixo (ou {@code pool})
     * @param pool    pool de aquisicao sorteado com pesos (ou {@code relic})
     * @param chance  chance por evento (0..1)
     * @param devOnly exemplo/fixture: so pelo comando de teste
     */
    public record Rule(ResourceLocation id, Source source, Optional<ResourceLocation> relic, Optional<ResourceLocation> pool,
                       double chance, boolean devOnly) {
        static final Codec<Rule> FILE_CODEC = RecordCodecBuilder.create(i -> i.group(
                Source.CODEC.fieldOf("source").forGetter(Rule::source),
                ResourceLocation.CODEC.optionalFieldOf("relic").forGetter(Rule::relic),
                ResourceLocation.CODEC.optionalFieldOf("pool").forGetter(Rule::pool),
                Codec.doubleRange(0, 1).optionalFieldOf("chance", 1.0).forGetter(Rule::chance),
                Codec.BOOL.optionalFieldOf("dev_only", false).forGetter(Rule::devOnly)
        ).apply(i, (s, r, p, c, d) -> new Rule(null, s, r, p, c, d)));

        Rule withId(ResourceLocation next) { return new Rule(next, source, relic, pool, chance, devOnly); }

        /** Erro; {@code null} = ok. */
        String problem(Function<ResourceLocation, RelicDefinition> relics) {
            if (!Source.TYPES.contains(source.type())) return "unknown source type " + source.type() + " " + Source.TYPES;
            if (source.type().equals("advancement") && source.id().isEmpty()) return "advancement source needs id";
            if (relic.isPresent() == pool.isPresent()) return "needs exactly one of 'relic' or 'pool'";
            if (relic.isPresent()) {
                RelicDefinition def = relics.apply(relic.get());
                if (def == null) return "unknown relic " + relic.get();
                if (def.acquisition().devOnly() && !devOnly) return "relic " + relic.get() + " is dev_only: it cannot be a gameplay reward (mark the rule dev_only to keep it as a test example)";
            }
            return null;
        }
    }

    public record Catalog(List<Rule> rules, List<String> problems) {
        public static final Catalog EMPTY = new Catalog(List.of(), List.of());
    }

    private static volatile Catalog catalog = Catalog.EMPTY;

    private RelicRewards() { super(GSON, DIRECTORY); }

    public static Catalog catalog() { return catalog; }

    public static void onAddReloadListeners(AddReloadListenerEvent event) { event.addListener(new RelicRewards()); }

    public static void onServerStopped(ServerStoppedEvent event) { catalog = Catalog.EMPTY; }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        catalog = parse(files, Relics::get);
        RespectCraft.LOGGER.info("RespectCraft relic rewards: {} loaded, {} refused", catalog.rules().size(), catalog.problems().size());
        for (String p : catalog.problems()) RespectCraft.LOGGER.error("RespectCraft relic reward refused: {}", p);
    }

    public static Catalog parse(Map<ResourceLocation, JsonElement> files, Function<ResourceLocation, RelicDefinition> relics) {
        List<Rule> rules = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        for (Map.Entry<ResourceLocation, JsonElement> e : new TreeMap<>(files).entrySet()) {
            var r = Rule.FILE_CODEC.parse(JsonOps.INSTANCE, e.getValue());
            if (r.error().isPresent()) {
                problems.add(e.getKey() + ": " + r.error().get().message());
                continue;
            }
            Rule rule = r.getOrThrow().withId(e.getKey());
            String p = rule.problem(relics);
            if (p != null) problems.add(e.getKey() + ": " + p);
            else rules.add(rule);
        }
        return new Catalog(List.copyOf(rules), List.copyOf(problems));
    }

    public static Optional<Rule> rule(ResourceLocation id) {
        for (Rule r : catalog.rules()) if (r.id().equals(id)) return Optional.of(r);
        return Optional.empty();
    }

    /** Entrega a recompensa de uma regra (sem rolar a chance quando {@code force}). Devolve o tipo entregue. */
    public static Optional<RelicDefinition> fire(ServerPlayer player, Rule rule, boolean force) {
        if (!force && player.getRandom().nextDouble() >= rule.chance()) return Optional.empty();
        String source = "reward:" + rule.id();
        if (rule.relic().isPresent()) {
            RelicDefinition def = Relics.get(rule.relic().get());
            if (def == null) return Optional.empty();
            RelicAcquisition.grant(player, def, source);
            return Optional.of(def);
        }
        // pool: regra de jogo nunca sorteia dev_only; a de teste (dev_only) pode
        return RelicAcquisition.grantFromPool(player, rule.pool().orElseThrow(), rule.devOnly(), source);
    }

    private static void dispatch(ServerPlayer player, String type, ResourceLocation id, boolean finisher) {
        if (player.isSpectator()) return;
        for (Rule r : catalog.rules()) {
            if (r.devOnly() || !r.source().type().equals(type)) continue; // exemplos de teste nunca disparam no jogo
            if (r.source().id().isPresent() && !r.source().id().get().equals(id)) continue;
            if (r.source().finisherOnly() && !finisher) continue;
            fire(player, r, false);
        }
    }

    public static void onBossDefeat(BossDefeatEvent event) {
        event.getCredited().ifPresent(p -> dispatch(p, "boss_defeat", BuiltInRegistries.ENTITY_TYPE.getKey(event.getBoss().getType()),
                event.getMethod() == BossDefeatEvent.Method.FINISHER));
    }

    public static void onAdvancement(AdvancementEvent.AdvancementEarnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) dispatch(p, "advancement", event.getAdvancement().id(), false);
    }
}
