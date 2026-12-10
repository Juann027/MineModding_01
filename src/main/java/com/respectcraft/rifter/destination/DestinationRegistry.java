package com.respectcraft.rifter.destination;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import com.respectcraft.RespectCraft;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Shared destination registry and resolver (Dimension Rifter Phase 1). Server data only (datapack reload), never sent
 * whole to clients: each player receives a filtered view ({@code RifterService.snapshot}) so secret destinations never
 * leak. Resolution order: providers in registration order (datapack first, procedural second, addons after).
 *
 * <p>Load rules: a destination whose codes are malformed, duplicated or use the reserved {@code PRC} prefix is refused
 * with a log line (never loaded half-broken); unknown requirement/target types refuse the file.
 */
public final class DestinationRegistry extends SimpleJsonResourceReloadListener {
    public static final String DIRECTORY = "rifter_destination";
    private static final Gson GSON = new GsonBuilder().create();

    /** Immutable snapshot of the datapack catalog (replaced atomically on reload). */
    public record Catalog(Map<ResourceLocation, RifterDestination> byId, Map<String, ResourceLocation> byCode, List<String> errors) {
        public static final Catalog EMPTY = new Catalog(Map.of(), Map.of(), List.of());
    }

    private static volatile Catalog catalog = Catalog.EMPTY;
    private static final List<DestinationProvider> PROVIDERS = new CopyOnWriteArrayList<>();

    static {
        PROVIDERS.add(new DatapackProvider());
        PROVIDERS.add(new ProfileProvider());
    }

    private DestinationRegistry() {
        super(GSON, DIRECTORY);
    }

    public static void registerProvider(DestinationProvider provider) {
        for (DestinationProvider p : PROVIDERS) {
            if (p.id().equals(provider.id())) throw new IllegalStateException("Duplicate destination provider " + provider.id());
        }
        PROVIDERS.add(provider);
    }

    public static Catalog catalog() { return catalog; }

    public static void onAddReloadListeners(AddReloadListenerEvent event) { event.addListener(new DestinationRegistry()); }

    public static void onServerStopped(ServerStoppedEvent event) { catalog = Catalog.EMPTY; }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        catalog = parse(files);
        RespectCraft.LOGGER.info("RespectCraft rifter destinations: {} loaded, {} invalid", catalog.byId().size(), catalog.errors().size());
        for (String e : catalog.errors()) RespectCraft.LOGGER.warn("Rifter destination refused: {}", e);
    }

    /** Pure parse (also used by the self-test with in-memory JSON). */
    public static Catalog parse(Map<ResourceLocation, JsonElement> files) {
        Map<ResourceLocation, RifterDestination> byId = new LinkedHashMap<>();
        Map<String, ResourceLocation> byCode = new HashMap<>();
        List<String> errors = new ArrayList<>();
        List<ResourceLocation> ids = new ArrayList<>(files.keySet());
        ids.sort(Comparator.comparing(ResourceLocation::toString));
        for (ResourceLocation id : ids) {
            com.mojang.serialization.DataResult<RifterDestination> result;
            try {
                result = RifterDestination.codec(id).parse(JsonOps.INSTANCE, files.get(id));
            } catch (RuntimeException e) {
                // A broken file must never abort the reload of the others.
                errors.add(id + ": " + e);
                continue;
            }
            if (result.error().isPresent()) {
                errors.add(id + ": " + result.error().get().message());
                continue;
            }
            RifterDestination d = result.getOrThrow();
            if (d.kind() == RifterDestination.Kind.PROCEDURAL) {
                errors.add(id + ": kind procedural is reserved for the procedural provider");
                continue;
            }
            List<String> normalized = new ArrayList<>();
            String codeError = null;
            for (String raw : d.codes()) {
                DestinationCodes.Normalized n = DestinationCodes.normalize(raw);
                if (!n.ok()) codeError = "code '" + raw + "' " + n.failure();
                else if (DestinationCodes.reservedPrefix(n.code())) codeError = "code '" + raw + "' uses a reserved prefix (PRC/RFT)";
                else if (byCode.containsKey(n.code()) || normalized.contains(n.code())) codeError = "code '" + raw + "' already used";
                else normalized.add(n.code());
                if (codeError != null) break;
            }
            if (codeError != null) {
                errors.add(id + ": " + codeError);
                continue;
            }
            RifterDestination stored = new RifterDestination(d.id(), d.kind(), d.display(), d.discovery(), List.copyOf(normalized),
                    d.target(), d.environment(), d.requirements(), d.devOnly(), d.order());
            byId.put(id, stored);
            for (String c : normalized) byCode.put(c, id);
        }
        return new Catalog(Map.copyOf(byId), Map.copyOf(byCode), List.copyOf(errors));
    }

    // ---- resolution --------------------------------------------------------------------------------------------------

    public static Optional<RifterDestination> byId(ResourceLocation id) {
        for (DestinationProvider p : PROVIDERS) {
            Optional<RifterDestination> d = p.byId(id);
            if (d.isPresent()) return d;
        }
        return Optional.empty();
    }

    public static Optional<RifterDestination> byCode(String normalizedCode) {
        for (DestinationProvider p : PROVIDERS) {
            Optional<RifterDestination> d = p.byCode(normalizedCode);
            if (d.isPresent()) return d;
        }
        return Optional.empty();
    }

    /** Every destination a journal may list without being found first (sorted by order, then id). */
    public static List<RifterDestination> listed() {
        List<RifterDestination> all = new ArrayList<>();
        for (DestinationProvider p : PROVIDERS) all.addAll(p.listed());
        all.sort(Comparator.comparingInt(RifterDestination::order).thenComparing(d -> d.id().toString()));
        return all;
    }

    static final class DatapackProvider implements DestinationProvider {
        @Override public ResourceLocation id() { return RespectCraft.id("datapack"); }
        @Override public Collection<RifterDestination> listed() { return catalog.byId().values(); }
        @Override public Optional<RifterDestination> byId(ResourceLocation id) { return Optional.ofNullable(catalog.byId().get(id)); }

        @Override
        public Optional<RifterDestination> byCode(String code) {
            ResourceLocation id = catalog.byCode().get(code);
            return id == null ? Optional.empty() : Optional.ofNullable(catalog.byId().get(id));
        }
    }

    /**
     * Procedural destinations (Phase 2): seed signatures ({@code procedural/<PRC>}) and resolved profiles
     * ({@code rift/<RFT>}). A stored profile (world registry) always wins over a live resolution, so a destination never
     * changes after it was saved. Reads the server's registry through the lifecycle hook (no static world state); with no
     * server (self-test) signatures resolve live and references resolve to nothing.
     */
    static final class ProfileProvider implements DestinationProvider {
        @Override public ResourceLocation id() { return RespectCraft.id("procedural"); }
        @Override public Collection<RifterDestination> listed() { return List.of(); }

        @Nullable
        static com.respectcraft.rifter.worldgen.RiftProfileStore store() {
            var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            return server == null || !server.isSameThread() ? null : com.respectcraft.rifter.worldgen.RiftProfileStore.get(server);
        }

        @Override
        public Optional<RifterDestination> byId(ResourceLocation id) {
            String prc = ProceduralSignatures.codeOf(id);
            if (prc != null) return byCode(prc);
            String rft = ProceduralSignatures.referenceOf(id);
            return rft == null ? Optional.empty() : byCode(rft);
        }

        @Override
        public Optional<RifterDestination> byCode(String code) {
            var catalog = com.respectcraft.rifter.resonance.RifterResonance.catalog();
            var store = store();
            String key = ProceduralSignatures.idFor(code).toString();
            var stored = store == null ? null : store.get(key);
            var reqs = com.respectcraft.rifter.RifterConfig.proceduralRequirements();
            if (stored != null) return Optional.of(ProceduralSignatures.describe(code, stored.profile(), stored.region(), true, catalog, reqs));
            long seed = DestinationCodes.proceduralSeed(code);
            if (seed < 0) return Optional.empty();
            return Optional.of(ProceduralSignatures.describe(code, ProceduralSignatures.signatureProfile(seed, catalog), -1, false, catalog, reqs));
        }
    }
}
