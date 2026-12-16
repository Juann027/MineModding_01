package com.respectcraft.unlock.rules;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Validated set of unlockables (Stage 4.19). Built once per data reload; a definition with a problem is left out and its
 * problem is reported, the rest loads. Rules checked here (the reader already checked field shapes):
 * <ul>
 *   <li>known category (only {@code finisher} in this stage) and a target the category accepts ({@link Targets});</li>
 *   <li>at most one unlockable per target (two locks on the same content would make the outcome order-dependent);</li>
 *   <li>{@code unlock} requirements name loaded unlockables, without cycles; requirement trees stay small;</li>
 *   <li>{@code dev_only} definitions load only when {@code includeDev} is on (server config, off by default).</li>
 * </ul>
 */
public final class UnlockCatalog {
    /** Categories with a real consumer. A new one is added only together with the system that reads it. */
    public static final List<String> CATEGORIES = List.of("finisher");
    public static final int MAX_DEFINITIONS = 1024;
    public static final int MAX_NODES = 32;
    public static final int MAX_DEPTH = 6;

    public static final UnlockCatalog EMPTY = new UnlockCatalog(Map.of(), Map.of(), List.of());

    /** Accepts or refuses a target of a category: null = accepted, otherwise the reason. */
    @FunctionalInterface
    public interface Targets {
        String problem(String category, String target);
    }

    private final Map<String, Unlockable> byId;
    private final Map<String, Unlockable> byTarget;
    private final List<String> problems;

    private UnlockCatalog(Map<String, Unlockable> byId, Map<String, Unlockable> byTarget, List<String> problems) {
        this.byId = byId;
        this.byTarget = byTarget;
        this.problems = problems;
    }

    public static UnlockCatalog build(List<Unlockable> definitions, boolean includeDev, Targets targets, List<String> earlierProblems) {
        List<String> problems = new ArrayList<>(earlierProblems);
        Map<String, Unlockable> kept = new LinkedHashMap<>();
        Map<String, String> targetOwner = new HashMap<>();
        for (Unlockable u : definitions) {
            if (u.devOnly() && !includeDev) continue;
            if (kept.size() >= MAX_DEFINITIONS) {
                problems.add(u.id() + ": more than " + MAX_DEFINITIONS + " unlockables");
                continue;
            }
            if (kept.containsKey(u.id())) {
                problems.add(u.id() + ": duplicate id");
                continue;
            }
            if (!CATEGORIES.contains(u.category())) {
                problems.add(u.id() + ": category: unknown category " + u.category() + " (known: " + String.join(", ", CATEGORIES) + ")");
                continue;
            }
            String tp = targets.problem(u.category(), u.target());
            if (tp != null) {
                problems.add(u.id() + ": target: " + tp);
                continue;
            }
            String key = u.category() + "|" + u.target();
            if (targetOwner.containsKey(key)) {
                problems.add(u.id() + ": target: " + u.target() + " is already locked by " + targetOwner.get(key));
                continue;
            }
            int[] nodes = {0};
            String shape = shape(u.requires(), 1, nodes, "requires");
            if (shape != null) {
                problems.add(u.id() + ": " + shape);
                continue;
            }
            kept.put(u.id(), u);
            targetOwner.put(key, u.id());
        }
        // cycles first (every member of a cycle is refused), then unlock references: drop definitions whose reference is
        // missing until nothing changes, since a dropped one may be referenced by another.
        List<String> cyclic = new ArrayList<>();
        for (String id : kept.keySet()) if (reaches(id, id, kept, new HashSet<>())) cyclic.add(id);
        for (String id : cyclic) {
            problems.add(id + ": requires: circular unlock requirement");
            kept.remove(id);
        }
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Unlockable u : List.copyOf(kept.values())) {
                for (String ref : references(u.requires())) {
                    if (!kept.containsKey(ref)) {
                        problems.add(u.id() + ": requires: unlock " + ref + " is not loaded");
                        kept.remove(u.id());
                        changed = true;
                        break;
                    }
                }
            }
        }
        Map<String, Unlockable> byTarget = new HashMap<>();
        for (Unlockable u : kept.values()) byTarget.put(u.category() + "|" + u.target(), u);
        return new UnlockCatalog(Collections.unmodifiableMap(kept), Collections.unmodifiableMap(byTarget), List.copyOf(problems));
    }

    private static String shape(List<UnlockRequirement> list, int depth, int[] nodes, String path) {
        if (depth > MAX_DEPTH) return path + ": nested deeper than " + MAX_DEPTH;
        for (int i = 0; i < list.size(); i++) {
            UnlockRequirement r = list.get(i);
            String at = path + "[" + i + "]";
            if (++nodes[0] > MAX_NODES) return at + ": more than " + MAX_NODES + " requirements";
            if (r instanceof UnlockRequirement.All a) {
                if (a.of().isEmpty()) return at + ".of: empty list";
                String s = shape(a.of(), depth + 1, nodes, at + ".of");
                if (s != null) return s;
            } else if (r instanceof UnlockRequirement.Any a) {
                if (a.of().isEmpty()) return at + ".of: empty list";
                String s = shape(a.of(), depth + 1, nodes, at + ".of");
                if (s != null) return s;
            }
        }
        return null;
    }

    static List<String> references(List<UnlockRequirement> list) {
        List<String> out = new ArrayList<>();
        for (UnlockRequirement r : list) {
            if (r instanceof UnlockRequirement.Unlock u) out.add(u.id());
            else if (r instanceof UnlockRequirement.All a) out.addAll(references(a.of()));
            else if (r instanceof UnlockRequirement.Any a) out.addAll(references(a.of()));
        }
        return out;
    }

    /** Does {@code from} reach {@code target} through unlock references (at least one step)? */
    private static boolean reaches(String from, String target, Map<String, Unlockable> all, Set<String> seen) {
        Unlockable u = all.get(from);
        if (u == null) return false;
        for (String next : references(u.requires())) {
            if (next.equals(target)) return true;
            if (seen.add(next) && reaches(next, target, all, seen)) return true;
        }
        return false;
    }

    public Unlockable get(String id) { return byId.get(id); }

    /** The unlockable that locks this content, or null (content is free). */
    public Unlockable lockFor(String category, String target) { return byTarget.get(category + "|" + target); }

    public List<Unlockable> definitions() { return List.copyOf(byId.values()); }

    public List<String> problems() { return problems; }

    public int size() { return byId.size(); }

    public long devCount() { return byId.values().stream().filter(Unlockable::devOnly).count(); }
}
