package com.respectcraft.relic;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.respectcraft.RespectCraft;
import com.respectcraft.profile.CharacterAttribute;
import com.respectcraft.relic.synergy.AttributeScale;
import com.respectcraft.relic.synergy.MemberSelector;
import com.respectcraft.relic.synergy.SlotRole;
import com.respectcraft.relic.synergy.StackingRule;
import com.respectcraft.relic.synergy.SynergyCatalog;
import com.respectcraft.relic.synergy.SynergyCondition;
import com.respectcraft.relic.synergy.SynergyDefinition;
import com.respectcraft.relic.synergy.SynergyEffect;
import com.respectcraft.relic.synergy.SynergyLimits;
import com.respectcraft.relic.synergy.SynergyMember;
import com.respectcraft.relic.synergy.SynergyResult;
import com.respectcraft.relic.synergy.SynergySnapshot;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Sinergias de reliquias no servidor (Etapa 4.18.4): carrega {@code data/<ns>/relic_synergy/<caminho>.json} (id =
 * {@code <ns>:<caminho>}, recarrega com {@code /reload}), converte para o motor puro ({@link com.respectcraft.relic.synergy})
 * e liga o motor ao jogador real. Toda a regra (condicoes, empilhamento, limites, cache) mora no motor puro; aqui so ha
 * JSON -> definicoes, o conjunto EQUIPADO -> {@link SynergySnapshot}, consultas ao mundo e modificadores de atributo.
 *
 * <p>Nenhum id de reliquia aparece neste codigo: relacoes vem dos dados (ids, tags, classificacoes, raridade, maestria,
 * evolucao, especializacao, atributos, Element). Definicao invalida (JSON, tipo/campo desconhecido, reliquia ou atributo
 * inexistente, valores fora dos limites, condicao {@code synergy} dentro de uma sinergia) e recusada INTEIRA com log e o
 * resto carrega. Catalogo = dado do servidor, trocado inteiro a cada reload e esvaziado quando o servidor para.
 */
public final class RelicSynergies extends SimpleJsonResourceReloadListener {
    public static final String DIRECTORY = "relic_synergy";
    /** Prefixo dos modificadores de atributo das sinergias (dentro do prefixo {@code relic/} que o servico ja limpa). */
    public static final String MODIFIER_PREFIX = "relic/synergy/";
    private static final Gson GSON = new GsonBuilder().create();

    /** Definicoes convertidas na ultima leitura (antes da config: dev_only/limites entram no {@link #rebuild}). */
    private record Loaded(List<SynergyDefinition> definitions, List<RelicCondition> externals, List<String> problems) {
        static final Loaded EMPTY = new Loaded(List.of(), List.of(), List.of());
    }

    /** O que o jogo usa: catalogo validado + tabela de condicoes externas (indice = {@link SynergyCondition.External#index}). */
    public record Active(SynergyCatalog catalog, List<RelicCondition> externals) {
        static final Active EMPTY = new Active(SynergyCatalog.EMPTY, List.of());
    }

    private static volatile Loaded loaded = Loaded.EMPTY;
    private static volatile Active active = Active.EMPTY;

    private RelicSynergies() { super(GSON, DIRECTORY); }

    public static Active active() { return active; }

    public static SynergyCatalog catalog() { return active.catalog; }

    public static void onAddReloadListeners(AddReloadListenerEvent event) { event.addListener(new RelicSynergies()); }

    public static void onServerStopped(ServerStoppedEvent event) {
        loaded = Loaded.EMPTY;
        active = Active.EMPTY;
    }

    /** A config do servidor (por mundo) so carrega depois dos datapacks: refaz o catalogo com ela. */
    public static void onServerStarted(ServerStartedEvent event) { rebuild(); }

    /** Depois de {@code /reload} (e no login): recalcula efeitos de quem esta online (catalogo novo = cache invalido). */
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        if (event.getPlayer() != null) return; // login: o RelicService.onLogin ja recalcula
        event.getRelevantPlayers().forEach(p -> {
            if (RelicService.get(p).equippedCount() == 0) return;
            RelicService.refreshModifiers(p);
            RelicService.syncOwner(p);
        });
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        loaded = read(files, Relics::get);
        rebuild();
    }

    /** Monta o catalogo ativo a partir da ultima leitura com a config atual (fixtures de desenvolvimento, limites). */
    public static void rebuild() {
        Loaded l = loaded;
        List<String> problems = new ArrayList<>(l.problems);
        SynergyCatalog c = SynergyCatalog.build(l.definitions, RelicConfig.synergyLimits(problems), RelicConfig.synergyDevFixtures(),
                attributeIds(), problems);
        active = new Active(c, l.externals);
        long dev = c.definitions().stream().filter(SynergyDefinition::devOnly).count();
        RespectCraft.LOGGER.info("RespectCraft relic synergies: {} loaded ({} dev_only), {} refused", c.size(), dev, c.problems().size());
        for (String p : c.problems()) RespectCraft.LOGGER.error("RespectCraft relic synergy refused: {}", p);
    }

    /** Converte e valida tudo com os padroes (sem config): usado pelo {@code /respectcraft selftest}. */
    public static Active parseForTest(Map<ResourceLocation, JsonElement> files, java.util.function.Function<ResourceLocation, RelicDefinition> relics,
                                      boolean includeDev) {
        Loaded l = read(files, relics);
        return new Active(SynergyCatalog.build(l.definitions, SynergyLimits.DEFAULT, includeDev, attributeIds(), l.problems), l.externals);
    }

    static Set<String> attributeIds() {
        Set<String> ids = new HashSet<>();
        for (CharacterAttribute a : CharacterAttribute.values()) ids.add(a.id());
        return ids;
    }

    // ------------------------------------------------------------------ jogador real

    /**
     * O conjunto EQUIPADO (so slots com definicao conhecida), a ficha e o Element como entrada do motor. Estagio do
     * membro = indice do estagio visual + 1 ({@code visualStage} devolve -1 sem estagio; 0 aqui = nenhum, nunca negativo).
     */
    static SynergySnapshot snapshot(List<RelicRules.Equipped> equipped, Map<CharacterAttribute, Integer> attributes, String element) {
        List<SynergyMember> members = new ArrayList<>(equipped.size());
        for (RelicRules.Equipped e : equipped) {
            RelicDefinition def = e.def();
            if (def == null) continue;
            RelicInstance r = e.instance();
            Set<String> specs = new HashSet<>();
            for (String s : RelicProgression.specializations(def, r)) specs.add(s);
            members.add(new SynergyMember(e.slot(), e.category() == RelicSlotCategory.SECONDARY ? SlotRole.SECONDARY : SlotRole.PRIMARY,
                    def.id().toString(), r.instanceId().toString(), def.classification(), Set.copyOf(def.tags()), def.rarity().ordinal(),
                    RelicProgression.level(def, r), RelicProgression.visualStage(def, r) + 1, specs, def.acquisition().devOnly()));
        }
        Map<String, Integer> attrs = new TreeMap<>();
        for (Map.Entry<CharacterAttribute, Integer> a : attributes.entrySet()) attrs.put(a.getKey().id(), a.getValue());
        return new SynergySnapshot(members, attrs, element);
    }

    /** Responde as folhas externas com as condicoes de reliquia que ja existem, sobre o portador (sem "copia propria"). */
    public static SynergyCondition.Externals externals(List<RelicCondition> table, RelicContext ctx) {
        return i -> i >= 0 && i < table.size() && table.get(i).test(ctx);
    }

    /** Operacao vanilla equivalente. */
    static AttributeModifier.Operation operation(SynergyEffect.Operation op) {
        return switch (op) {
            case ADD -> AttributeModifier.Operation.ADD_VALUE;
            case MULTIPLY_BASE -> AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
            case MULTIPLY_TOTAL -> AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL;
        };
    }

    /** Id estavel do modificador de uma mudanca de atributo (um por atributo e operacao). */
    static ResourceLocation modifierId(SynergyResult.AttributeChange c) {
        ResourceLocation a = ResourceLocation.parse(c.attribute());
        return RespectCraft.id(MODIFIER_PREFIX + a.getNamespace() + "/" + a.getPath() + "/" + c.operation().id());
    }

    // ------------------------------------------------------------------ JSON -> motor puro

    /** Erro de leitura com o caminho do campo. */
    private static final class Bad extends RuntimeException {
        Bad(String msg) { super(msg, null, false, false); }
    }

    private static final class Reader {
        final java.util.function.Function<ResourceLocation, RelicDefinition> relics;
        final List<RelicCondition> externals;
        /** O arquivo sendo lido e {@code dev_only}: so ele pode citar relíquias {@code dev_only} pelo id. */
        boolean dev;
        /** Caminho da primeira condicao de vida (health_below/health_above) no {@code when} lido agora, ou null. */
        String healthAt;

        Reader(java.util.function.Function<ResourceLocation, RelicDefinition> relics, List<RelicCondition> externals) {
            this.relics = relics;
            this.externals = externals;
        }

        SynergyDefinition definition(ResourceLocation id, JsonElement json) {
            JsonObject o = object(json, "file");
            keys(o, "file", "dev_only", "when", "effects", "description");
            boolean dev = bool(o, "dev_only", false, "file");
            this.dev = dev;
            this.healthAt = null;
            SynergyCondition when = o.has("when") ? condition(o.get("when"), "when") : SynergyCondition.TRUE;
            JsonArray arr = array(o, "effects", "file");
            List<SynergyEffect> effects = new ArrayList<>();
            for (int i = 0; i < arr.size(); i++) effects.add(effect(arr.get(i), "effects[" + i + "]"));
            return new SynergyDefinition(id.toString(), dev, when, effects);
        }

        SynergyCondition condition(JsonElement json, String at) {
            if (json.isJsonArray()) {
                List<SynergyCondition> list = new ArrayList<>();
                JsonArray a = json.getAsJsonArray();
                if (a.isEmpty()) throw new Bad(at + ": an empty condition list (omit 'when' to always apply)");
                for (int i = 0; i < a.size(); i++) list.add(condition(a.get(i), at + "[" + i + "]"));
                return SynergyCondition.all(list);
            }
            JsonObject o = object(json, at);
            String type = string(o, "type", at);
            switch (type) {
                case "all", "any" -> {
                    keys(o, at, "type", "conditions");
                    JsonArray a = array(o, "conditions", at);
                    List<SynergyCondition> list = new ArrayList<>();
                    for (int i = 0; i < a.size(); i++) list.add(condition(a.get(i), at + ".conditions[" + i + "]"));
                    return type.equals("all") ? new SynergyCondition.All(list) : new SynergyCondition.Any(list);
                }
                case "not" -> {
                    keys(o, at, "type", "condition");
                    if (!o.has("condition")) throw new Bad(at + ": 'not' needs 'condition'");
                    return new SynergyCondition.Not(condition(o.get("condition"), at + ".condition"));
                }
                case "equipped" -> {
                    keys(o, at, withSelector("type", "min", "max"));
                    return new SynergyCondition.Count(selector(o, at), integer(o, "min", 1, at), integer(o, "max", -1, at));
                }
                case "distinct" -> {
                    keys(o, at, withSelector("type", "min"));
                    return new SynergyCondition.Distinct(selector(o, at), integer(o, "min", 2, at));
                }
                case "pair" -> {
                    keys(o, at, "type", "primary", "secondary");
                    return new SynergyCondition.Pair(nested(req(o, "primary", at), at + ".primary"), nested(req(o, "secondary", at), at + ".secondary"));
                }
                case "character_attribute" -> {
                    keys(o, at, "type", "attribute", "min", "max");
                    String attr = characterAttribute(string(o, "attribute", at), at);
                    return new SynergyCondition.Attribute(attr, integer(o, "min", CharacterAttribute.MIN, at), integer(o, "max", CharacterAttribute.MAX, at));
                }
                case "element_is" -> {
                    keys(o, at, "type", "id", "ids");
                    List<String> ids = strings(o, "ids", at);
                    if (o.has("id")) ids = concat(ids, string(o, "id", at));
                    for (String e : ids) ResourceLocation.parse(e);
                    return new SynergyCondition.Element(ids);
                }
                default -> {
                    // condicao de reliquia existente (vida, combate, bioma, Element, atributo...) consultada no servidor
                    var parsed = RelicCondition.CODEC.parse(JsonOps.INSTANCE, o);
                    if (parsed.error().isPresent()) throw new Bad(at + ": " + parsed.error().get().message());
                    RelicCondition c = parsed.getOrThrow();
                    if (RelicCondition.readsSynergy(c)) throw new Bad(at + ": a synergy cannot depend on another synergy (condition 'synergy')");
                    checkRelicRefs(c, at);
                    if (healthAt == null && readsHealth(c)) healthAt = at;
                    int index = externals.indexOf(c);
                    if (index < 0) {
                        index = externals.size();
                        externals.add(c);
                    }
                    return new SynergyCondition.External(index, c.type());
                }
            }
        }

        static final String[] SELECTOR = {"relic", "relics", "tag", "tags", "classification", "classifications", "role",
                "min_rarity", "min_level", "min_stage", "specialization"};

        static String[] withSelector(String... extra) {
            String[] all = new String[SELECTOR.length + extra.length];
            System.arraycopy(SELECTOR, 0, all, 0, SELECTOR.length);
            System.arraycopy(extra, 0, all, SELECTOR.length, extra.length);
            return all;
        }

        static final ResourceLocation MAX_HEALTH = ResourceLocation.withDefaultNamespace("generic.max_health");

        /** A condicao le a fracao de vida (direto ou dentro de {@code not})? */
        static boolean readsHealth(RelicCondition c) {
            return c instanceof RelicCondition.HealthBelow || c instanceof RelicCondition.HealthAbove
                    || (c instanceof RelicCondition.Not n && readsHealth(n.condition()));
        }

        /** Mesma regra do seletor para ids de reliquia dentro de uma condicao de reliquia ({@code equipped_with}, {@code not}). */
        void checkRelicRefs(RelicCondition c, String at) {
            if (c instanceof RelicCondition.Not n) checkRelicRefs(n.condition(), at);
            else if (c instanceof RelicCondition.EquippedWith w && w.relic().isPresent()) relicRef(w.relic().get().toString(), at);
        }

        void relicRef(String r, String at) {
            ResourceLocation rl = ResourceLocation.tryParse(r);
            if (rl == null) throw new Bad(at + ": invalid relic id " + r);
            RelicDefinition def = relics.apply(rl);
            if (def == null) throw new Bad(at + ": unknown relic " + r);
            if (def.acquisition().devOnly() && !dev) throw new Bad(at + ": relic " + r + " is dev_only; only a dev_only synergy may name it");
        }

        /** Seletor nos campos de {@code o} (quem chama confere os campos permitidos). */
        MemberSelector selector(JsonObject o, String at) {
            List<String> relicIds = strings(o, "relics", at);
            if (o.has("relic")) relicIds = concat(relicIds, string(o, "relic", at));
            for (String r : relicIds) relicRef(r, at);
            List<String> tags = strings(o, "tags", at);
            if (o.has("tag")) tags = concat(tags, string(o, "tag", at));
            for (String t : tags) if (!RelicDefinition.validTag(t)) throw new Bad(at + ": invalid tag '" + t + "'");
            List<String> classes = strings(o, "classifications", at);
            if (o.has("classification")) classes = concat(classes, string(o, "classification", at));
            Optional<SlotRole> role = Optional.empty();
            if (o.has("role")) {
                SlotRole r = SlotRole.byId(string(o, "role", at));
                if (r == null) throw new Bad(at + ": role must be 'primary' or 'secondary'");
                role = Optional.of(r);
            }
            int rarity = -1;
            if (o.has("min_rarity")) {
                String id = string(o, "min_rarity", at);
                RelicRarity r = null;
                for (RelicRarity x : RelicRarity.values()) if (x.id().equals(id)) r = x;
                if (r == null) throw new Bad(at + ": unknown rarity " + id);
                rarity = r.ordinal();
            }
            Optional<String> spec = o.has("specialization") ? Optional.of(string(o, "specialization", at)) : Optional.empty();
            return new MemberSelector(relicIds, classes, tags, role, rarity, integer(o, "min_level", 0, at), integer(o, "min_stage", 0, at), spec);
        }

        MemberSelector nested(JsonElement json, String at) {
            JsonObject o = object(json, at);
            keys(o, at, SELECTOR);
            return selector(o, at);
        }

        SynergyEffect effect(JsonElement json, String at) {
            JsonObject o = object(json, at);
            String type = string(o, "type", at);
            SynergyEffect.Kind kind = SynergyEffect.Kind.byId(type);
            if (kind == null) throw new Bad(at + ": unknown effect type '" + type + "' (stat, attribute, flag)");
            return switch (kind) {
                case STAT -> {
                    keys(o, at, "type", "target", "stat", "amount", "scaling", "group", "stacking");
                    MemberSelector target = o.has("target") ? nested(o.get("target"), at + ".target") : MemberSelector.ANY;
                    double amount = number(o, "amount", at);
                    if (amount < 0) throw new Bad(at + ": stat amount must be >= 0 (the synergy layer only improves a stat; cooldown/cost improve by dividing)");
                    yield new SynergyEffect(kind, target, string(o, "stat", at), null, amount, scaling(o, at), str(o, "group", "", at), stacking(o, at));
                }
                case ATTRIBUTE -> {
                    keys(o, at, "type", "attribute", "operation", "amount", "scaling", "group", "stacking");
                    String attr = string(o, "attribute", at);
                    ResourceLocation rl = ResourceLocation.tryParse(attr);
                    if (rl == null || !BuiltInRegistries.ATTRIBUTE.containsKey(rl)) throw new Bad(at + ": unknown attribute " + attr);
                    // revisao de QA: mexer na vida maxima muda a fracao de vida; com uma condicao de vida a sinergia
                    // ligaria e desligaria a si mesma a cada reavaliacao (10 ticks)
                    if (healthAt != null && rl.equals(MAX_HEALTH)) {
                        throw new Bad(at + ": an attribute effect on " + MAX_HEALTH + " cannot be gated by a health condition ("
                                + healthAt + "): changing max health moves the health fraction, so the synergy would switch itself on and off");
                    }
                    String opId = str(o, "operation", "add", at);
                    SynergyEffect.Operation op = SynergyEffect.Operation.byId(opId);
                    if (op == null) throw new Bad(at + ": operation must be add, multiply_base or multiply_total");
                    yield new SynergyEffect(kind, null, rl.toString(), op, number(o, "amount", at), scaling(o, at), str(o, "group", "", at), stacking(o, at));
                }
                case FLAG -> {
                    keys(o, at, "type", "flag");
                    String flag = string(o, "flag", at);
                    if (ResourceLocation.tryParse(flag) == null) throw new Bad(at + ": flag must be a resource id (ns:name)");
                    yield new SynergyEffect(kind, null, flag, null, 0, List.of(), "", null);
                }
            };
        }

        List<AttributeScale> scaling(JsonObject o, String at) {
            if (!o.has("scaling")) return List.of();
            JsonArray a = array(o, "scaling", at);
            List<AttributeScale> out = new ArrayList<>();
            for (int i = 0; i < a.size(); i++) {
                String p = at + ".scaling[" + i + "]";
                JsonObject s = object(a.get(i), p);
                keys(s, p, "attribute", "per_point", "from");
                out.add(new AttributeScale(characterAttribute(string(s, "attribute", p), p), number(s, "per_point", p), integer(s, "from", CharacterAttribute.BASE, p)));
            }
            return out;
        }

        StackingRule stacking(JsonObject o, String at) {
            if (!o.has("stacking")) return StackingRule.DEFAULT;
            String p = at + ".stacking";
            JsonObject s = object(o.get("stacking"), p);
            keys(s, p, "policy", "falloff", "soft_cap", "min", "max");
            String policyId = str(s, "policy", "additive", p);
            StackingRule.Policy policy = StackingRule.Policy.byId(policyId);
            if (policy == null) throw new Bad(p + ": unknown policy '" + policyId + "' (additive, multiplicative, highest, diminishing)");
            double softAt = Double.NaN, softFactor = 0.5;
            if (s.has("soft_cap")) {
                JsonObject c = object(s.get("soft_cap"), p + ".soft_cap");
                keys(c, p + ".soft_cap", "at", "factor");
                softAt = number(c, "at", p + ".soft_cap");
                softFactor = c.has("factor") ? number(c, "factor", p + ".soft_cap") : 0.5;
            }
            return new StackingRule(policy, s.has("falloff") ? number(s, "falloff", p) : 0.5, softAt, softFactor,
                    s.has("min") ? number(s, "min", p) : -1e9, s.has("max") ? number(s, "max", p) : 1e9);
        }

        /** Atributo de personagem pelo id ({@code forca}) ou pelo nome em ingles da interface ({@code strength}), como nas reliquias. */
        static String characterAttribute(String s, String at) {
            var r = RelicStatDef.Scaling.ATTRIBUTE_CODEC.parse(JsonOps.INSTANCE, new com.google.gson.JsonPrimitive(s));
            if (r.error().isPresent()) throw new Bad(at + ": unknown character attribute '" + s + "'");
            return r.getOrThrow().id();
        }

        // -------- auxiliares JSON (mensagens com o caminho do campo)

        static JsonObject object(JsonElement e, String at) {
            if (e == null || !e.isJsonObject()) throw new Bad(at + ": expected an object");
            return e.getAsJsonObject();
        }

        static JsonElement req(JsonObject o, String key, String at) {
            if (!o.has(key)) throw new Bad(at + ": missing '" + key + "'");
            return o.get(key);
        }

        static JsonArray array(JsonObject o, String key, String at) {
            JsonElement e = o.get(key);
            if (e == null || !e.isJsonArray()) throw new Bad(at + ": '" + key + "' must be a list");
            return e.getAsJsonArray();
        }

        static void keys(JsonObject o, String at, String... allowed) {
            Set<String> ok = Set.of(allowed);
            for (String k : o.keySet()) if (!ok.contains(k)) throw new Bad(at + ": unknown field '" + k + "'");
        }

        static String string(JsonObject o, String key, String at) {
            JsonElement e = o.get(key);
            if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString() || e.getAsString().isBlank()) {
                throw new Bad(at + ": '" + key + "' must be a non-empty string");
            }
            return e.getAsString();
        }

        static String str(JsonObject o, String key, String fallback, String at) { return o.has(key) ? string(o, key, at) : fallback; }

        static boolean bool(JsonObject o, String key, boolean fallback, String at) {
            JsonElement e = o.get(key);
            if (e == null) return fallback;
            if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isBoolean()) throw new Bad(at + ": '" + key + "' must be true or false");
            return e.getAsBoolean();
        }

        static double number(JsonObject o, String key, String at) {
            JsonElement e = o.get(key);
            if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) throw new Bad(at + ": '" + key + "' must be a number");
            double v = e.getAsDouble();
            if (!Double.isFinite(v)) throw new Bad(at + ": '" + key + "' must be finite");
            return v;
        }

        static int integer(JsonObject o, String key, int fallback, String at) {
            JsonElement e = o.get(key);
            if (e == null) return fallback;
            if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) throw new Bad(at + ": '" + key + "' must be an integer");
            double v = e.getAsDouble();
            if (v != Math.rint(v) || Math.abs(v) > 1_000_000) throw new Bad(at + ": '" + key + "' must be an integer");
            return (int) v;
        }

        static List<String> strings(JsonObject o, String key, String at) {
            if (!o.has(key)) return List.of();
            JsonArray a = array(o, key, at);
            List<String> out = new ArrayList<>();
            for (JsonElement e : a) {
                if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) throw new Bad(at + ": '" + key + "' must be a list of strings");
                out.add(e.getAsString());
            }
            return out;
        }

        static List<String> concat(List<String> a, String b) {
            List<String> out = new ArrayList<>(a);
            out.add(b);
            return out;
        }
    }

    private static Loaded read(Map<ResourceLocation, JsonElement> files, java.util.function.Function<ResourceLocation, RelicDefinition> relics) {
        List<SynergyDefinition> defs = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        List<RelicCondition> externals = new ArrayList<>();
        Map<ResourceLocation, JsonElement> sorted = new TreeMap<>(files);
        for (Map.Entry<ResourceLocation, JsonElement> e : sorted.entrySet()) {
            List<RelicCondition> mark = new ArrayList<>(externals);
            try {
                defs.add(new Reader(relics, externals).definition(e.getKey(), e.getValue()));
            } catch (RuntimeException ex) { // Bad, ResourceLocationException, JSON fora do formato
                externals.clear();
                externals.addAll(mark); // nada de uma definicao recusada fica na tabela
                problems.add(e.getKey() + ": " + ex.getMessage());
            }
        }
        return new Loaded(defs, List.copyOf(externals), problems);
    }

    // ------------------------------------------------------------------ diagnostico (comandos)

    /** Linhas legiveis do resultado de um jogador (comando {@code relic synergy inspect}). */
    public static List<String> describe(SynergyResult r) {
        List<String> lines = new ArrayList<>();
        lines.add("active: " + (r.active().isEmpty() ? "none" : String.join(", ", r.active())) + (r.dynamic() ? " (reads the world)" : ""));
        Map<Integer, Map<String, Double>> stats = new LinkedHashMap<>(r.statBonus());
        for (Map.Entry<Integer, Map<String, Double>> e : stats.entrySet()) {
            for (Map.Entry<String, Double> s : e.getValue().entrySet()) lines.add(String.format(Locale.ROOT, "slot %d stat %s +%.3f", e.getKey(), s.getKey(), s.getValue()));
        }
        for (SynergyResult.AttributeChange a : r.attributes()) {
            lines.add(String.format(Locale.ROOT, "attribute %s %s %+.3f <- %s", a.attribute(), a.operation().id(), a.amount(), String.join(", ", a.sources())));
        }
        if (!r.flags().isEmpty()) lines.add("flags: " + String.join(", ", new java.util.TreeSet<>(r.flags())));
        return lines;
    }

}
