package com.respectcraft.unlock;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.respectcraft.RespectCraft;
import com.respectcraft.finisher.FinisherDef;
import com.respectcraft.finisher.FinisherTargeting;
import com.respectcraft.finisher.Finishers;
import com.respectcraft.skill.Skills;
import com.respectcraft.unlock.rules.UnlockCatalog;
import com.respectcraft.unlock.rules.UnlockRequirement;
import com.respectcraft.unlock.rules.Unlockable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Loads unlockables from data packs (Stage 4.19): {@code data/<ns>/unlockable/<path>.json}, id = {@code <ns>:<path>},
 * reloaded by {@code /reload}. Reading here (JSON shape, field paths, skill and entity ids); the catalog rules (category,
 * target, one lock per target, references, cycles, limits, {@code dev_only}) live in the pure
 * {@link UnlockCatalog}. A broken file is refused with a message naming the field and the rest loads.
 *
 * <p>File format:
 * <pre>{@code
 * {
 *   "category": "finisher",              // only category in this stage
 *   "target": "respectcraft:combo",      // a common (GENERIC) finisher
 *   "requires": [                        // optional; implicit all. Empty or absent = explicit grants only
 *     {"type": "quest", "id": "respectcraft:journey/a_journey_begins"},
 *     {"type": "any", "of": [{"type": "skill", "id": "..."}, {"type": "boss_defeat", "entity": "minecraft:wither"}]}
 *   ],
 *   "dev_only": false,                   // optional; dev fixtures load only with the server config on
 *   "description": "admin note"          // optional
 * }
 * }</pre>
 */
public final class Unlockables extends SimpleJsonResourceReloadListener {
    public static final String DIRECTORY = "unlockable";
    public static final String CATEGORY_FINISHER = "finisher";
    private static final Gson GSON = new GsonBuilder().create();

    private record Loaded(List<Unlockable> definitions, List<String> problems) {
        static final Loaded EMPTY = new Loaded(List.of(), List.of());
    }

    private static volatile Loaded loaded = Loaded.EMPTY;
    private static volatile UnlockCatalog catalog = UnlockCatalog.EMPTY;

    private Unlockables() { super(GSON, DIRECTORY); }

    /** The active catalog (empty before the first load and after the server stops). */
    public static UnlockCatalog catalog() { return catalog; }

    public static void onAddReloadListeners(AddReloadListenerEvent event) { event.addListener(new Unlockables()); }

    public static void onServerStopped(ServerStoppedEvent event) {
        loaded = Loaded.EMPTY;
        catalog = UnlockCatalog.EMPTY;
    }

    /** The per-world server config loads after the data packs: rebuild with it (dev fixtures). */
    public static void onServerStarted(ServerStartedEvent event) { rebuild(); }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        loaded = read(files);
        rebuild();
    }

    /** Builds the active catalog from the last read with the current config. */
    public static void rebuild() {
        Loaded l = loaded;
        UnlockCatalog c = UnlockCatalog.build(l.definitions, UnlockConfig.devFixtures(), Unlockables::targetProblem, l.problems);
        catalog = c;
        RespectCraft.LOGGER.info("RespectCraft unlockables: {} loaded ({} dev_only), {} refused", c.size(), c.devCount(), c.problems().size());
        for (String p : c.problems()) RespectCraft.LOGGER.error("RespectCraft unlockable refused: {}", p);
    }

    /** Reads and validates with an explicit dev switch (no config): used by the probe and the self-check. */
    public static UnlockCatalog parseForTest(Map<ResourceLocation, JsonElement> files, boolean includeDev) {
        Loaded l = read(files);
        return UnlockCatalog.build(l.definitions, includeDev, Unlockables::targetProblem, l.problems);
    }

    /**
     * Which content a category accepts as a target. Finishers: a registered finisher of the common (GENERIC) category.
     * Boss-exclusive and NPC-exclusive finishers keep their own rules (boss profile, NPC pool) and are not lockable in
     * this stage (pending decision).
     */
    static String targetProblem(String category, String target) {
        if (!category.equals(CATEGORY_FINISHER)) return "category " + category + " has no targets";
        ResourceLocation id = ResourceLocation.tryParse(target);
        FinisherDef def = id == null ? null : Finishers.get(id);
        if (def == null) return "unknown finisher " + target;
        if (def.targeting().category() != FinisherTargeting.Category.GENERIC) {
            return "finisher " + target + " is " + def.targeting().category().name().toLowerCase(java.util.Locale.ROOT)
                    + "; only common (generic) finishers can be locked in this stage";
        }
        return null;
    }

    // ------------------------------------------------------------------ JSON

    /** Read error with the field path. */
    private static final class Bad extends RuntimeException {
        Bad(String msg) { super(msg, null, false, false); }
    }

    private static Loaded read(Map<ResourceLocation, JsonElement> files) {
        List<Unlockable> defs = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        for (Map.Entry<ResourceLocation, JsonElement> e : new TreeMap<>(files).entrySet()) {
            try {
                defs.add(definition(e.getKey(), e.getValue()));
            } catch (RuntimeException ex) { // Bad, ResourceLocationException, unexpected JSON shape
                problems.add(e.getKey() + ": " + ex.getMessage());
            }
        }
        return new Loaded(defs, problems);
    }

    static Unlockable definition(ResourceLocation id, JsonElement json) {
        JsonObject o = object(json, "file");
        keys(o, "file", "category", "target", "requires", "dev_only", "description");
        String category = string(o, "category", "file");
        String target = id(string(o, "target", "file"), "target");
        List<UnlockRequirement> requires = o.has("requires") ? list(o, "requires", "requires") : List.of();
        boolean dev = bool(o, "dev_only", false, "file");
        String description = o.has("description") ? string(o, "description", "file") : "";
        if (description.length() > 256) throw new Bad("description: longer than 256 characters");
        return new Unlockable(id.toString(), category, target, requires, dev, description);
    }

    private static List<UnlockRequirement> list(JsonObject o, String key, String at) {
        JsonElement e = o.get(key);
        if (e == null || !e.isJsonArray()) throw new Bad(at + ": must be a list");
        JsonArray a = e.getAsJsonArray();
        List<UnlockRequirement> out = new ArrayList<>();
        for (int i = 0; i < a.size(); i++) out.add(requirement(a.get(i), at + "[" + i + "]"));
        return out;
    }

    private static UnlockRequirement requirement(JsonElement json, String at) {
        JsonObject o = object(json, at);
        String type = string(o, "type", at);
        switch (type) {
            case "skill" -> {
                keys(o, at, "type", "id");
                String skill = id(string(o, "id", at), at + ".id");
                if (Skills.get(skill) == null) throw new Bad(at + ".id: unknown skill " + skill);
                return new UnlockRequirement.Skill(skill);
            }
            case "quest" -> {
                keys(o, at, "type", "id");
                // quests reload in their own listener (order not guaranteed): checked by /respectcraft unlock validate
                return new UnlockRequirement.Quest(id(string(o, "id", at), at + ".id"));
            }
            case "boss_defeat", "boss_execution" -> {
                keys(o, at, "type", "entity");
                String entity = id(string(o, "entity", at), at + ".entity");
                if (!BuiltInRegistries.ENTITY_TYPE.containsKey(ResourceLocation.parse(entity))) throw new Bad(at + ".entity: unknown entity type " + entity);
                return type.equals("boss_defeat") ? new UnlockRequirement.BossDefeat(entity) : new UnlockRequirement.BossExecution(entity);
            }
            case "unlock" -> {
                keys(o, at, "type", "id");
                return new UnlockRequirement.Unlock(id(string(o, "id", at), at + ".id"));
            }
            case "all", "any" -> {
                keys(o, at, "type", "of");
                List<UnlockRequirement> of = list(o, "of", at + ".of");
                return type.equals("all") ? new UnlockRequirement.All(of) : new UnlockRequirement.Any(of);
            }
            default -> throw new Bad(at + ".type: unknown requirement type '" + type
                    + "' (skill, quest, boss_defeat, boss_execution, unlock, all, any)");
        }
    }

    /** Normalized {@code namespace:path} (a missing namespace becomes {@code minecraft}, as everywhere in data packs). */
    private static String id(String s, String at) {
        ResourceLocation rl = ResourceLocation.tryParse(s);
        if (rl == null) throw new Bad(at + ": invalid id '" + s + "'");
        return rl.toString();
    }

    private static JsonObject object(JsonElement e, String at) {
        if (e == null || !e.isJsonObject()) throw new Bad(at + ": expected an object");
        return e.getAsJsonObject();
    }

    private static void keys(JsonObject o, String at, String... allowed) {
        Set<String> ok = Set.of(allowed);
        for (String k : o.keySet()) if (!ok.contains(k)) throw new Bad(at + ": unknown field '" + k + "'");
    }

    private static String string(JsonObject o, String key, String at) {
        JsonElement e = o.get(key);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString() || e.getAsString().isBlank()) {
            throw new Bad(at + ": '" + key + "' must be a non-empty string");
        }
        return e.getAsString();
    }

    private static boolean bool(JsonObject o, String key, boolean fallback, String at) {
        JsonElement e = o.get(key);
        if (e == null) return fallback;
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isBoolean()) throw new Bad(at + ": '" + key + "' must be true or false");
        return e.getAsBoolean();
    }
}
