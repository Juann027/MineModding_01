package com.respectcraft.ui.arcane;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Presentation contracts of the Arcane Onboarding & Elemental UI (visual milestone after Stage 4.18.0), merged from
 * {@code assets/<ns>/arcane/presentation.json} of every namespace (core first, later namespaces override per key):
 * <ul>
 *   <li>{@code elements}: Element id -> {@link ElementVisual} (optional {@code "default"} profile for unlisted ones);</li>
 *   <li>{@code rarities}: rarity id -> {@link RarityReveal};</li>
 *   <li>{@code attributes}: attribute id -> sprite base of its bar ({@code <base>_track} nine-slice + {@code <base>_fill}).</li>
 * </ul>
 * Pure; nothing gameplay-related is read from here (odds and values are always the server's).
 */
public final class ArcanePresentation {
    private ElementVisual fallback = ElementVisual.DEFAULT;
    private final Map<String, ElementVisual> elements = new HashMap<>();
    private final Map<String, RarityReveal> rarities = new HashMap<>();
    private final Map<String, String> attributes = new HashMap<>();

    public static final ArcanePresentation EMPTY = new ArcanePresentation();

    /** Profile of an Element id (never null: default profile when unlisted). */
    public ElementVisual element(String elementId) {
        ElementVisual v = elementId == null ? null : elements.get(elementId);
        return v != null ? v : fallback;
    }

    public Map<String, ElementVisual> elements() { return Collections.unmodifiableMap(elements); }

    /** Reveal profile of a rarity id/ordinal (built-in default when the data has none). */
    public RarityReveal reveal(String rarityId, int ordinal) {
        RarityReveal r = rarities.get(rarityId);
        return r != null ? r : RarityReveal.defaults(ordinal);
    }

    /** Sprite base of an attribute bar, or null (the bar falls back to the procedural one). */
    public String attribute(String attributeId) { return attributes.get(attributeId); }

    void add(String namespace, JsonObject root, List<String> errors) {
        if (root.has("elements") && root.get("elements").isJsonObject()) {
            JsonObject list = root.getAsJsonObject("elements");
            if (list.has("default")) {
                try {
                    fallback = ElementVisual.parse(list.getAsJsonObject("default"), fallback);
                } catch (RuntimeException ex) {
                    errors.add(namespace + ": presentation default element: " + ex.getMessage());
                }
            }
            for (Map.Entry<String, JsonElement> e : list.entrySet()) {
                if (e.getKey().equals("default")) continue;
                String id = ArcaneCatalog.qualify(e.getKey());
                try {
                    elements.put(id, ElementVisual.parse(e.getValue().getAsJsonObject(), elements.getOrDefault(id, fallback)));
                } catch (RuntimeException ex) {
                    errors.add(namespace + ": presentation element " + id + ": " + ex.getMessage());
                }
            }
        }
        if (root.has("rarities") && root.get("rarities").isJsonObject()) {
            String[] order = {"common", "uncommon", "rare", "epic", "legendary", "mythic"};
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("rarities").entrySet()) {
                int ordinal = java.util.Arrays.asList(order).indexOf(e.getKey());
                try {
                    RarityReveal base = rarities.getOrDefault(e.getKey(), RarityReveal.defaults(Math.max(0, ordinal)));
                    rarities.put(e.getKey(), RarityReveal.parse(e.getValue().getAsJsonObject(), base));
                } catch (RuntimeException ex) {
                    errors.add(namespace + ": presentation rarity " + e.getKey() + ": " + ex.getMessage());
                }
            }
        }
        if (root.has("attributes") && root.get("attributes").isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("attributes").entrySet())
                attributes.put(e.getKey(), e.getValue().getAsString().indexOf(':') >= 0 ? e.getValue().getAsString()
                        : namespace + ":" + e.getValue().getAsString());
        }
    }

    /** Problems against the catalog: listed Elements whose emblems (all three sizes) or attribute bars are missing. */
    List<String> validate(ArcaneCatalog catalog) {
        List<String> out = new java.util.ArrayList<>();
        for (Map.Entry<String, ElementVisual> e : elements.entrySet())
            for (int s : ElementVisual.SIZES)
                if (!catalog.has(e.getValue().emblem(e.getKey(), s))) out.add("emblem " + e.getValue().emblem(e.getKey(), s) + " missing");
        for (Map.Entry<String, String> e : attributes.entrySet())
            if (!catalog.has(e.getValue() + "_track") || !catalog.has(e.getValue() + "_fill")) out.add("attribute bar " + e.getValue() + " missing");
        return out;
    }
}
