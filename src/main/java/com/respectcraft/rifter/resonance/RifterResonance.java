package com.respectcraft.rifter.resonance;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.respectcraft.RespectCraft;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Datapack side of the Material Resonance Registry (Dimension Rifter Phase 2): loads {@code rifter_material},
 * {@code rifter_archetype} and {@code rifter_biome_family} into an immutable {@link ResonanceCatalog} (replaced atomically
 * on reload; server data, like the destination catalog) and matches item stacks to material definitions.
 *
 * <p>Matching: an item id listed by a definition wins over a tag match; among several, the highest {@code priority} wins,
 * then the lowest id. Each item maps to at most one definition, so a stack is never counted twice. The item → definition
 * cache is cleared on reload and when tags change.
 */
public final class RifterResonance {
    private RifterResonance() {}

    public static final String MATERIALS = "rifter_material", ARCHETYPES = "rifter_archetype", FAMILIES = "rifter_biome_family";
    private static final Gson GSON = new GsonBuilder().create();
    private static volatile ResonanceCatalog catalog = ResonanceCatalog.EMPTY;
    private static final Map<Item, String> MATCH = new ConcurrentHashMap<>();
    private static final String NONE = "";

    public static ResonanceCatalog catalog() { return catalog; }

    public static void onAddReloadListeners(AddReloadListenerEvent event) { event.addListener(new Listener()); }

    public static void onTagsUpdated(TagsUpdatedEvent event) { MATCH.clear(); }

    public static void onServerStopped(ServerStoppedEvent event) {
        catalog = ResonanceCatalog.EMPTY;
        MATCH.clear();
    }

    /** Material definition of a stack, or null. */
    @Nullable
    public static MaterialDefinition match(ItemStack stack) {
        if (stack.isEmpty()) return null;
        String id = MATCH.computeIfAbsent(stack.getItem(), item -> resolve(item, stack));
        return id.isEmpty() ? null : catalog.materials().get(id);
    }

    @SuppressWarnings("deprecation")
    private static String resolve(Item item, ItemStack stack) {
        String itemId = BuiltInRegistries.ITEM.getKey(item).toString();
        MaterialDefinition best = null;
        boolean bestDirect = false;
        for (MaterialDefinition d : catalog.materials().values()) {
            boolean direct = d.items().contains(itemId);
            boolean tagged = !direct && d.tags().stream().anyMatch(t -> {
                ResourceLocation rl = ResourceLocation.tryParse(t);
                return rl != null && item.builtInRegistryHolder().is(TagKey.create(Registries.ITEM, rl));
            });
            if (!direct && !tagged) continue;
            if (best == null || (direct && !bestDirect) || (direct == bestDirect && d.priority() > best.priority())) {
                best = d;
                bestDirect = direct;
            }
        }
        return best == null ? NONE : best.id();
    }

    static final class Listener extends SimplePreparableReloadListener<Map<String, Map<String, JsonElement>>> {
        @Override
        protected Map<String, Map<String, JsonElement>> prepare(ResourceManager manager, ProfilerFiller profiler) {
            Map<String, Map<String, JsonElement>> out = new LinkedHashMap<>();
            for (String dir : new String[]{MATERIALS, ARCHETYPES, FAMILIES}) {
                Map<ResourceLocation, JsonElement> raw = new HashMap<>();
                SimpleJsonResourceReloadListener.scanDirectory(manager, dir, GSON, raw);
                Map<String, JsonElement> byId = new HashMap<>();
                raw.forEach((k, v) -> byId.put(k.toString(), v));
                out.put(dir, byId);
            }
            return out;
        }

        @Override
        protected void apply(Map<String, Map<String, JsonElement>> data, ResourceManager manager, ProfilerFiller profiler) {
            catalog = ResonanceCatalog.parse(data.get(MATERIALS), data.get(ARCHETYPES), data.get(FAMILIES));
            MATCH.clear();
            RespectCraft.LOGGER.info("RespectCraft rifter resonance: {} materials, {} archetypes, {} biome families, {} invalid",
                    catalog.materials().size(), catalog.archetypes().size(), catalog.families().size(), catalog.errors().size());
            for (String e : catalog.errors()) RespectCraft.LOGGER.warn("Rifter resonance definition refused: {}", e);
        }
    }
}
