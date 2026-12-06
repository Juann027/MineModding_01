package com.respectcraft.ui.arcane;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Everything the Arcane UI reads from resources (Stage 4.17.1), as one immutable snapshot: the merged sprite catalog of
 * every namespace, the theme families and which family each K-menu section wears.
 *
 * <p>Files per namespace (all optional except in {@code respectcraft}):
 * <ul>
 *   <li>{@code assets/<ns>/arcane/catalog.json} - sprites (generated for the core kit);</li>
 *   <li>{@code assets/<ns>/arcane/themes.json} - index: {@code themes} (names of {@code arcane/themes/<name>.json}),
 *       optional {@code default} and {@code sections} (section id -> theme id); later namespaces override sections;</li>
 *   <li>{@code assets/<ns>/arcane/themes/<name>.json} - one {@link ArcaneTheme};</li>
 *   <li>{@code assets/<ns>/arcane/presentation.json} - {@link ArcanePresentation} (Element visuals, reveals, attribute bars).</li>
 * </ul>
 * A resource pack adds a family with a theme file plus an index line; no Java. Pure: the client feeds it from the
 * resource manager on reload, the self-test from the jar.
 */
public final class ArcaneThemes {
    /** Opens {@code assets/<ns>/<path>}, or returns null when absent. */
    @FunctionalInterface
    public interface Source {
        InputStream open(String namespace, String path) throws IOException;
    }

    public static final String AUTO = "auto";
    public static final String CORE_DEFAULT = "respectcraft:imperial_arcane";

    private final ArcaneCatalog catalog;
    private final Map<String, ArcaneTheme> themes;
    private final Map<String, String> sections;
    private final String defaultId;
    private final List<String> errors;
    private final ArcanePresentation presentation;

    private ArcaneThemes(ArcaneCatalog catalog, Map<String, ArcaneTheme> themes, Map<String, String> sections, String defaultId,
                         List<String> errors, ArcanePresentation presentation) {
        this.catalog = catalog;
        this.presentation = presentation;
        this.themes = Collections.unmodifiableMap(themes);
        this.sections = Collections.unmodifiableMap(sections);
        this.defaultId = defaultId;
        this.errors = List.copyOf(errors);
    }

    /** Nothing loaded (before the first reload, or a broken pack): every component uses its procedural fallback. */
    public static final ArcaneThemes EMPTY = new ArcaneThemes(new ArcaneCatalog(), new LinkedHashMap<>(), new LinkedHashMap<>(),
            CORE_DEFAULT, List.of(), ArcanePresentation.EMPTY);

    public static ArcaneThemes load(Collection<String> namespaces, Source source) {
        List<String> errors = new ArrayList<>();
        ArcaneCatalog catalog = new ArcaneCatalog();
        Map<String, ArcaneTheme> themes = new LinkedHashMap<>();
        Map<String, String> sections = new LinkedHashMap<>();
        String def = CORE_DEFAULT;
        ArcanePresentation presentation = new ArcanePresentation();
        // core first, then the others alphabetically (stable override order)
        List<String> order = new ArrayList<>(new TreeSet<>(namespaces));
        if (order.remove(ArcaneCatalog.DEFAULT_NS)) order.add(0, ArcaneCatalog.DEFAULT_NS);
        for (String ns : order) {
            JsonObject cat = read(source, ns, "arcane/catalog.json", errors);
            if (cat != null) catalog.addAll(ns, cat, errors);
            JsonObject pres = read(source, ns, "arcane/presentation.json", errors);
            if (pres != null) presentation.add(ns, pres, errors);
            JsonObject index = read(source, ns, "arcane/themes.json", errors);
            if (index == null) continue;
            if (index.has("themes")) {
                for (JsonElement e : index.getAsJsonArray("themes")) {
                    String name = e.getAsString();
                    String id = ns + ":" + name;
                    JsonObject t = read(source, ns, "arcane/themes/" + name + ".json", errors);
                    if (t == null) {
                        errors.add(id + ": theme file missing");
                        continue;
                    }
                    try {
                        themes.put(id, ArcaneTheme.parse(id, t));
                    } catch (RuntimeException ex) {
                        errors.add(id + ": " + ex.getMessage());
                    }
                }
            }
            // ids sem namespace no indice de um pacote sao temas desse pacote (o nucleo continua "respectcraft:")
            if (index.has("default")) def = local(ns, index.get("default").getAsString());
            if (index.has("sections")) {
                for (Map.Entry<String, JsonElement> e : index.getAsJsonObject("sections").entrySet())
                    sections.put(e.getKey(), local(ns, e.getValue().getAsString()));
            }
        }
        for (ArcaneTheme t : themes.values()) errors.addAll(t.validate(catalog));
        errors.addAll(presentation.validate(catalog));
        if (!themes.isEmpty() && !themes.containsKey(def)) {
            errors.add("default theme " + def + " not loaded");
            def = themes.keySet().iterator().next();
        }
        return new ArcaneThemes(catalog, themes, sections, def, errors, presentation);
    }

    private static JsonObject read(Source source, String ns, String path, List<String> errors) {
        try (InputStream in = source.open(ns, path)) {
            if (in == null) return null;
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException | RuntimeException ex) {
            errors.add(ns + ":" + path + ": " + ex.getMessage());
            return null;
        }
    }

    public ArcaneCatalog catalog() { return catalog; }
    /** Element visual profiles, rarity reveal profiles and attribute bars (onboarding & elemental kit). */
    public ArcanePresentation presentation() { return presentation; }
    public Map<String, ArcaneTheme> themes() { return themes; }
    public List<String> errors() { return errors; }
    public boolean ready() { return !themes.isEmpty(); }
    public String defaultId() { return defaultId; }

    /** Theme by id; unknown ids fall back to the default (null only when nothing is loaded). */
    public ArcaneTheme theme(String id) {
        ArcaneTheme t = themes.get(ArcaneCatalog.qualify(id));
        return t != null ? t : themes.get(defaultId);
    }

    /**
     * Theme a section wears: the player's override (a theme id, from the Display panel) when it exists, else the
     * section map, else the default. {@code override} = {@link #AUTO} or empty keeps the per-section families.
     */
    private static String local(String ns, String ref) {
        return ref.indexOf(':') >= 0 ? ref : ns + ":" + ref;
    }

    public ArcaneTheme forSection(String sectionId, String override) {
        if (override != null && !override.isEmpty() && !AUTO.equals(override) && themes.containsKey(ArcaneCatalog.qualify(override)))
            return themes.get(ArcaneCatalog.qualify(override));
        String mapped = sections.get(sectionId);
        return theme(mapped != null ? mapped : defaultId);
    }

    /** Next value of the Display selector: {@code auto}, then each theme id in load order, wrapping. */
    public String cycle(String current, int dir) {
        List<String> values = new ArrayList<>();
        values.add(AUTO);
        values.addAll(themes.keySet());
        int i = values.indexOf(current == null || current.isEmpty() ? AUTO : current.indexOf(':') < 0 && !AUTO.equals(current)
                ? ArcaneCatalog.qualify(current) : current);
        if (i < 0) i = 0;
        return values.get(Math.floorMod(i + dir, values.size()));
    }
}
