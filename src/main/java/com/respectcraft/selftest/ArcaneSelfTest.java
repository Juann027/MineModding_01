package com.respectcraft.selftest;

import com.google.gson.JsonParser;
import com.respectcraft.network.RelicNetworking;
import com.respectcraft.relic.RelicRules;
import com.respectcraft.ui.arcane.AbilityCardState;
import com.respectcraft.ui.arcane.ArcaneAnimation;
import com.respectcraft.ui.arcane.ArcaneCatalog;
import com.respectcraft.ui.arcane.ArcaneState;
import com.respectcraft.ui.arcane.ArcaneTheme;
import com.respectcraft.ui.arcane.ArcaneThemes;
import com.respectcraft.ui.arcane.NineSlice;
import com.respectcraft.ui.arcane.RelicLayout;
import com.respectcraft.ui.arcane.RelicSearch;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Arcane UI (Stage 4.17.1), pure rules run by {@code /respectcraft selftest}: nine-slice math (corners at native size,
 * tiled edges, exact coverage, minimum sizes), progress fill, animation frame selection (frame-rate independent,
 * reduced motion, one-shots), interaction states, the shipped catalog and themes (every sprite resolves to a PNG of
 * the catalogued size in the jar, every section has a family, contrast), missing-resource fallback, the relic layout
 * across sizes and both modes, collection search, ability-card binding and the client->server relic request carrying
 * only intent (action, copy id, slot).
 */
final class ArcaneSelfTest {
    private ArcaneSelfTest() {}

    static final List<String> SECTIONS = List.of("overview", "character", "body", "element", "skills", "alerts", "bounty", "quests", "relics", "finishers");

    static void run(List<String> f) {
        nineSlice(f);
        animation(f);
        states(f);
        shipped(f);
        fallback(f);
        layout(f);
        search(f);
        abilityCards(f);
        separation(f);
        onboarding(f);
    }

    /**
     * Arcane Onboarding & Elemental UI (visual milestone after Stage 4.18.0): every core Element resolves its emblem at
     * 16/32/64 from the shipped catalog, profiles really differ between Elements, reveal ceremony never shrinks with
     * rarity, each attribute has its bar, the two button plates are nine-slices, packs override profiles and an Element
     * without data falls back to the naming convention. Presentation only: nothing here reads odds or gameplay values.
     */
    private static void onboarding(List<String> f) {
        ArcaneThemes t = jarThemes();
        com.respectcraft.ui.arcane.ArcanePresentation pr = t.presentation();
        List<String> missing = new ArrayList<>();
        java.util.Set<String> looks = new java.util.HashSet<>();
        for (com.respectcraft.profile.Element e : com.respectcraft.profile.Elements.BUILTIN) {
            com.respectcraft.ui.arcane.ElementVisual v = pr.element(e.id());
            if (v == com.respectcraft.ui.arcane.ElementVisual.DEFAULT || !pr.elements().containsKey(e.id())) missing.add(e.id() + " (no profile)");
            for (int size : com.respectcraft.ui.arcane.ElementVisual.SIZES) {
                String ref = v.emblem(e.id(), size);
                var sp = t.catalog().get(ref);
                if (sp.isEmpty() || sp.get().width() != size || sp.get().height() != size) missing.add(ref);
            }
            looks.add(v.motion() + "/" + v.ring() + "/" + v.particles());
        }
        check(f, missing.isEmpty(), "onboarding: all 18 Elements resolve emblems 16/32/64 and a profile: " + missing);
        check(f, looks.size() >= 14, "onboarding: Element profiles differ (motion/ring/particles), not one recoloured effect (" + looks.size() + ")");
        check(f, pr.element("respectcraft:fire").particles() == com.respectcraft.ui.arcane.ElementVisual.Particles.EMBERS
                && pr.element("respectcraft:gravity").particles() == com.respectcraft.ui.arcane.ElementVisual.Particles.ORBIT
                && pr.element("respectcraft:time").ring() == com.respectcraft.ui.arcane.ElementVisual.Ring.TRIPLE,
                "onboarding: signature motifs (fire embers, gravity orbits, time counter-rotating rings)");
        float last = -1F;
        boolean monotonic = true;
        for (com.respectcraft.profile.ElementRarity r : com.respectcraft.profile.ElementRarity.values()) {
            float in = pr.reveal(r.id(), r.ordinal()).intensity();
            monotonic &= in >= last;
            last = in;
        }
        check(f, monotonic, "onboarding: reveal ceremony grows with rarity (common restrained, mythic richest)");
        var common = pr.reveal("common", 0);
        var mythic = pr.reveal("mythic", 5);
        check(f, common.rays() == 0 && common.orbiters() == 0 && !common.sigil() && mythic.rays() > 0 && mythic.orbiters() > 0 && mythic.stages() > 1,
                "onboarding: common has no rays/orbiters/sigil; mythic has a staged choreography");
        for (com.respectcraft.profile.CharacterAttribute a : com.respectcraft.profile.CharacterAttribute.values()) {
            String base = pr.attribute(a.id());
            check(f, base != null && t.catalog().get(base + "_track").flatMap(ArcaneCatalog.Sprite::nineSlice).isPresent()
                    && t.catalog().get(base + "_track").get().fillRect() != null && t.catalog().has(base + "_fill"),
                    "onboarding: attribute " + a.id() + " has a kit bar");
        }
        for (com.respectcraft.profile.ElementRarity r : com.respectcraft.profile.ElementRarity.values())
            check(f, t.catalog().get("rarity/" + r.id()).flatMap(ArcaneCatalog.Sprite::nineSlice).isPresent(), "onboarding: rarity badge " + r.id());
        check(f, t.catalog().get("onboarding/button_normal").flatMap(ArcaneCatalog.Sprite::nineSlice).isPresent()
                && t.catalog().get("onboarding/button_selected").flatMap(ArcaneCatalog.Sprite::nineSlice).isPresent()
                && t.catalog().get("onboarding/button_selected_ov_tr").map(sp -> sp.anchor() != null).orElse(false)
                && t.catalog().get("onboarding/panel").flatMap(ArcaneCatalog.Sprite::nineSlice).isPresent(),
                "onboarding: button plates and panel are nine-slices, ornament pieces carry anchors");
        for (String o : List.of("portrait_frame", "character_pedestal", "gilded_corner", "header_trim", "birth_crest", "body_male",
                "body_female", "randomize", "back", "confirm"))
            check(f, t.catalog().has("onboarding/" + o), "onboarding: sprite " + o);
        check(f, com.respectcraft.ui.arcane.ElementVisual.nearest(12) == 16 && com.respectcraft.ui.arcane.ElementVisual.nearest(24) == 32
                && com.respectcraft.ui.arcane.ElementVisual.nearest(48) == 64 && com.respectcraft.ui.arcane.ElementVisual.nearest(200) == 64,
                "onboarding: emblem size picks the nearest native size");
        // a pack overrides one profile and adds an Element of its own; an unknown Element falls back to the convention
        String packPres = "{\"elements\":{\"respectcraft:fire\":{\"particles\":\"drops\"},\"testpack:storm\":{\"motion\":\"crackle\"}}}";
        ArcaneThemes mixed = ArcaneThemes.load(List.of("respectcraft", "testpack"), (ns, path) -> {
            if (ns.equals("respectcraft")) return ArcaneSelfTest.class.getResourceAsStream("/assets/respectcraft/" + path);
            if (path.equals("arcane/presentation.json")) return new java.io.ByteArrayInputStream(packPres.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return null;
        });
        var mp = mixed.presentation();
        check(f, mp.element("respectcraft:fire").particles() == com.respectcraft.ui.arcane.ElementVisual.Particles.DROPS
                && mp.element("respectcraft:fire").motion() == pr.element("respectcraft:fire").motion(),
                "onboarding: a pack overrides only the fields it lists");
        check(f, mp.element("testpack:storm").motion() == com.respectcraft.ui.arcane.ElementVisual.Motion.CRACKLE
                && mp.element("testpack:storm").emblem("testpack:storm", 32).equals("testpack:elements/storm_32")
                && mixed.errors().stream().anyMatch(e -> e.contains("testpack:elements/storm_32")),
                "onboarding: addon Element profile uses its namespace's emblems and reports missing art");
        check(f, pr.element("other:unknown") == pr.element(null) && pr.element("other:unknown").emblem("other:unknown", 64).equals("other:elements/unknown_64"),
                "onboarding: Element without a profile uses the default and the naming convention");
    }

    private static void check(List<String> f, boolean ok, String what) {
        if (!ok) f.add("arcane: " + what);
    }

    private static void nineSlice(List<String> f) {
        NineSlice frame = new NineSlice(64, 48, 13, 13, 13, 13, 32, 32);
        float[] area = {0F};
        boolean[] ok = {true};
        frame.forEach(5F, 7F, 200F, 100F, (dx, dy, dw, dh, u, v, uw, vh) -> {
            area[0] += dw * dh;
            boolean corner = (u == 0 || u == 51) && (v == 0 || v == 35);
            if (corner && (dw != uw || dh != vh)) ok[0] = false;            // corners never scaled
            boolean hEdge = (v == 0 || v == 35) && u == 13;
            if (hEdge && (Math.abs(dw - uw) > 0.51F || dh != vh)) ok[0] = false; // edges tiled, not stretched
            if (dx < 5F - 1e-3F || dy < 7F - 1e-3F || dx + dw > 205F + 1e-3F || dy + dh > 107F + 1e-3F) ok[0] = false;
        });
        check(f, ok[0], "nine-slice: corners at native size, edges tiled, patches inside the frame");
        check(f, Math.abs(area[0] - 200F * 100F) < 0.5F, "nine-slice: patches cover the frame exactly (" + area[0] + ")");
        check(f, frame.fitWidth(10F) == 32F && frame.fitHeight(10F) == 32F && frame.fitWidth(80F) == 80F,
                "nine-slice: small frames are raised to the minimum, never squash corners");
        float[] small = {0F};
        frame.forEach(0F, 0F, 10F, 10F, (dx, dy, dw, dh, u, v, uw, vh) -> small[0] += dw * dh);
        check(f, Math.abs(small[0] - 32F * 32F) < 0.5F, "nine-slice: undersized request drawn at the fit size");
        NineSlice bar = NineSlice.of(96, 14, new int[]{12, 0, 12, 0}, null);
        int[] vertical = {0};
        float[] barArea = {0F};
        bar.forEach(0F, 0F, 150F, 14F, (dx, dy, dw, dh, u, v, uw, vh) -> {
            barArea[0] += dw * dh;
            if (dh != 14F) vertical[0]++;
        });
        check(f, vertical[0] == 0 && Math.abs(barArea[0] - 150F * 14F) < 0.5F, "nine-slice: three-slice bar keeps its height and covers the width");
        boolean threw = false;
        try {
            new NineSlice(16, 16, 9, 0, 9, 0, 0, 0);
        } catch (IllegalArgumentException e) {
            threw = true;
        }
        check(f, threw, "nine-slice: insets larger than the texture are refused");
        check(f, NineSlice.fillPixels(72F, 0.5F) == 36 && NineSlice.fillPixels(72F, 2F) == 72 && NineSlice.fillPixels(72F, -1F) == 0
                && NineSlice.fillPixels(72F, Float.NaN) == 0 && NineSlice.fillPixels(0F, 1F) == 0, "progress fill clamps and rounds");
    }

    private static void animation(List<String> f) {
        ArcaneAnimation loop = new ArcaneAnimation(16, 16, 8, 3, true);
        ArcaneAnimation once = new ArcaneAnimation(16, 16, 8, 3, false);
        float step = 3 * ArcaneAnimation.TICK_SECONDS;
        check(f, loop.frame(0F, 0F, 1F, false) == 0 && loop.frame(step * 1.01F, 0F, 1F, false) == 1
                && loop.frame(step * 8.01F, 0F, 1F, false) == 0 && loop.frame(step * 2.01F, 0F, 2F, false) == 4, "animation: loop frames and speed");
        // frame-rate independence: the frame depends only on elapsed time, not on how often it is sampled
        boolean same = true;
        for (int i = 0; i < 200; i++) {
            float t = i * 0.0123F;
            if (loop.frame(t, 0F, 1F, false) != (int) Math.floor(t / step) % 8) same = false;
        }
        check(f, same, "animation: frame is a function of elapsed time only");
        check(f, once.frame(-0.1F, 0F, 1F, false) == -1 && once.frame(0F, 0F, 1F, false) == 0 && once.frame(once.duration() + 0.01F, 0F, 1F, false) == -1,
                "animation: one-shot plays once then draws nothing");
        check(f, loop.frame(1.234F, 0F, 1F, true) == loop.restFrame() && once.frame(0.1F, 0F, 1F, true) == -1,
                "animation: reduced motion = still frame for loops, no one-shots");
        check(f, loop.v(3) == 48 && Math.abs(once.duration() - 1.2F) < 1e-4F, "animation: strip offsets and duration");
    }

    private static void states(List<String> f) {
        check(f, ArcaneState.of(false, true, true, true, true, true, true) == ArcaneState.DISABLED
                && ArcaneState.of(true, true, true, true, true, true, true) == ArcaneState.LOCKED
                && ArcaneState.of(true, false, true, true, true, false, false) == ArcaneState.PRESSED
                && ArcaneState.of(true, false, false, true, true, false, false) == ArcaneState.SELECTED
                && ArcaneState.of(true, false, false, false, true, true, false) == ArcaneState.HOVER
                && ArcaneState.of(true, false, false, false, false, true, false) == ArcaneState.EQUIPPED
                && ArcaneState.of(true, false, false, false, false, false, true) == ArcaneState.EMPTY
                && ArcaneState.of(true, false, false, false, false, false, false) == ArcaneState.NORMAL, "states: precedence");
        List<String> buttons = List.of("normal", "hover", "pressed", "selected", "disabled");
        List<String> sockets = List.of("empty", "hover", "selected", "locked", "equipped");
        boolean ok = true;
        for (ArcaneState s : ArcaneState.values()) ok &= buttons.contains(s.button()) && sockets.contains(s.socket());
        check(f, ok, "states: every state maps to a texture the widget family has");
        check(f, !ArcaneState.LOCKED.interactive() && !ArcaneState.DISABLED.interactive() && ArcaneState.HOVER.interactive(), "states: interactivity");
    }

    static ArcaneThemes jarThemes() {
        return ArcaneThemes.load(List.of(ArcaneCatalog.DEFAULT_NS), (ns, path) -> ArcaneSelfTest.class.getResourceAsStream("/assets/" + ns + "/" + path));
    }

    private static void shipped(List<String> f) {
        ArcaneThemes t = jarThemes();
        check(f, t.errors().isEmpty(), "shipped catalog/themes load without errors: " + t.errors());
        check(f, t.themes().size() == 6 && t.catalog().size() >= 141 + 93, "shipped: 6 theme families and the full catalog (V1 + onboarding) (" + t.themes().size()
                + " themes, " + t.catalog().size() + " sprites)");
        for (String s : SECTIONS) check(f, t.forSection(s, ArcaneThemes.AUTO) != null, "shipped: section " + s + " has a theme");
        check(f, !t.forSection("relics", ArcaneThemes.AUTO).id().equals(t.forSection("quests", ArcaneThemes.AUTO).id()),
                "shipped: sections wear different families");
        // every sprite resolves to a PNG in the jar with the catalogued size
        List<String> bad = new ArrayList<>();
        for (Map.Entry<String, ArcaneCatalog.Sprite> e : t.catalog().all().entrySet()) {
            String tex = e.getValue().texture();
            String path = "/assets/" + tex.replace(':', '/');
            int[] size = pngSize(path);
            if (size == null || size[0] != e.getValue().width() || size[1] != e.getValue().height()) bad.add(e.getKey());
        }
        check(f, bad.isEmpty(), "shipped: sprites missing or with a different size: " + bad);
        for (ArcaneTheme th : t.themes().values()) {
            check(f, ArcaneTheme.contrast(th.palette().text(), th.palette().surface()) >= 7.0, "shipped: text contrast of " + th.id());
            check(f, th.world().surfaceAlpha() < th.screen().surfaceAlpha(), "shipped: WORLD lighter than SCREEN in " + th.id());
        }
    }

    private static int[] pngSize(String path) {
        try (InputStream in = ArcaneSelfTest.class.getResourceAsStream(path)) {
            if (in == null) return null;
            byte[] h = in.readNBytes(24);
            if (h.length < 24 || h[1] != 'P' || h[2] != 'N' || h[3] != 'G') return null;
            int w = ((h[16] & 255) << 24) | ((h[17] & 255) << 16) | ((h[18] & 255) << 8) | (h[19] & 255);
            int hh = ((h[20] & 255) << 24) | ((h[21] & 255) << 16) | ((h[22] & 255) << 8) | (h[23] & 255);
            return new int[]{w, hh};
        } catch (IOException e) {
            return null;
        }
    }

    private static void fallback(List<String> f) {
        ArcaneThemes none = ArcaneThemes.load(List.of("respectcraft"), (ns, path) -> null);
        check(f, !none.ready() && none.theme("anything") == null && none.catalog().size() == 0 && none.errors().isEmpty(),
                "fallback: no resources = not ready, no theme, no error (components draw procedurally)");
        check(f, !ArcaneThemes.EMPTY.ready(), "fallback: EMPTY is not ready");
        // a pack theme pointing at a sprite nobody ships: reported, still loaded, unknown override ignored
        String index = "{\"themes\":[\"broken\"],\"sections\":{\"relics\":\"broken\"}}";
        String theme = "{\"sprites\":{\"frame\":\"frames/nope\",\"material\":\"materials/aged_gold\",\"card\":\"ability-cards/imperial_arcane\","
                + "\"progress\":{\"frame\":\"progress-bars/imperial_arcane_frame\",\"fill\":\"progress-bars/imperial_arcane_fill\"},"
                + "\"pedestal\":\"showcases/imperial_arcane_pedestal\"},"
                + "\"palette\":{\"accent\":\"#e6b76a\",\"accent_soft\":\"#9c6936\",\"text\":\"#ffffff\",\"muted\":\"#dddddd\",\"dim\":\"#888888\",\"glow\":\"#ffffff\",\"surface\":\"#101010\"}}";
        ArcaneThemes mixed = ArcaneThemes.load(List.of("respectcraft", "testpack"), (ns, path) -> {
            if (ns.equals("respectcraft")) return ArcaneSelfTest.class.getResourceAsStream("/assets/respectcraft/" + path);
            if (path.equals("arcane/themes.json")) return stream(index);
            if (path.equals("arcane/themes/broken.json")) return stream(theme);
            return null;
        });
        check(f, mixed.themes().containsKey("testpack:broken") && mixed.errors().stream().anyMatch(e -> e.contains("frames/nope")),
                "fallback: pack theme with a missing sprite is loaded and reported");
        check(f, mixed.forSection("relics", "auto").id().equals("testpack:broken") && mixed.forSection("quests", "auto").id().equals("respectcraft:ancient_codex"),
                "fallback: later namespaces override section families, others keep theirs");
        check(f, mixed.forSection("relics", "nope:nothing").id().equals("testpack:broken")
                && mixed.forSection("relics", "respectcraft:enchanted_crystal").id().equals("respectcraft:enchanted_crystal"),
                "fallback: unknown override ignored, known override applied");
        check(f, mixed.cycle("auto", -1).equals("testpack:broken") && mixed.cycle("testpack:broken", 1).equals("auto"), "fallback: theme selector wraps");
        boolean threw = false;
        try {
            ArcaneTheme.parse("x:y", JsonParser.parseString("{\"sprites\":{}}").getAsJsonObject());
        } catch (RuntimeException e) {
            threw = true;
        }
        check(f, threw, "fallback: theme without a palette is refused");
    }

    private static InputStream stream(String s) {
        return new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8));
    }

    private static void layout(List<String> f) {
        List<String> bad = new ArrayList<>();
        for (float w = RelicLayout.MIN_WIDE; w <= 900F; w += 37F) {
            for (float h = 150F; h <= 460F; h += 29F) {
                for (boolean left : new boolean[]{true, false}) {
                    for (boolean sel : new boolean[]{true, false}) {
                        RelicLayout l = RelicLayout.compute(9F, 30F, w - 18F, h, left, 6, sel);
                        if (!l.valid(9F, 30F, w - 18F, h)) bad.add(w + "x" + h + (left ? " world" : " screen") + (sel ? " sel" : ""));
                    }
                }
            }
        }
        check(f, bad.isEmpty(), "layout: relic regions overlap or leave the plate: " + bad);
        RelicLayout l = RelicLayout.compute(0F, 0F, 520F, 300F, true, 6, true);
        check(f, l.shelfCount() > 0 && l.shelfCount() <= 6, "layout: favorites shelf fits beside the secondary sockets");
        check(f, l.secondary()[2] >= RelicRules.SECONDARY_SLOTS * RelicLayout.SECONDARY_SIZE && l.secondary()[1] > l.primary()[1]
                && l.shelf()[0] >= l.secondary()[0] + l.secondary()[2], "layout: five secondary sockets on their own strip");
        check(f, RelicLayout.gridColumns(200F, 22F, 3F) == 7 && Arrays.equals(RelicLayout.visibleRows(50F, 100F, 25F, 40), new int[]{1, 6})
                && Arrays.equals(RelicLayout.visibleRows(0F, 100F, 25F, 0), new int[]{0, -1}), "layout: grid columns and visible rows");
        check(f, !RelicLayout.wide(300F) && RelicLayout.wide(560F), "layout: narrow plates use sub-views");
    }

    private static void search(List<String> f) {
        check(f, RelicSearch.matches("", "1", "Anything"), "search: empty matches all");
        check(f, RelicSearch.matches("ember", "123", "Ember Ward", "respectcraft:dev/ember"), "search: name");
        check(f, RelicSearch.matches("WARD emb", "123", "Ember Ward"), "search: every word, any order, case");
        check(f, RelicSearch.matches("coracao", "9", "Coração de Pedra"), "search: accents ignored");
        check(f, !RelicSearch.matches("ember frost", "1", "Ember Ward"), "search: all words required");
        check(f, RelicSearch.matches("#0042", "1100420", "X") && !RelicSearch.matches("#77", "1100420", "X")
                && !RelicSearch.matches("0042", "1100420", "X"), "search: #digits match the origin only");
        check(f, RelicSearch.sanitize("ab§c\n" + "x".repeat(80)).length() == RelicSearch.MAX_LENGTH && !RelicSearch.sanitize("a§b").contains("§"),
                "search: sanitized input");
    }

    private static void abilityCards(List<String> f) {
        check(f, AbilityCardState.of(false, true, true, 0, 0, 0, 0, false).phase() == AbilityCardState.Phase.UNKNOWN, "cards: unsynced shows nothing invented");
        check(f, AbilityCardState.of(true, false, true, 500, 0, 0, 3, false).phase() == AbilityCardState.Phase.LOCKED, "cards: locked");
        AbilityCardState cd = AbilityCardState.of(true, true, true, 140, 100, 0, 0, false);
        check(f, cd.phase() == AbilityCardState.Phase.COOLDOWN && cd.cooldownTicks() == 40 && cd.fill() < 0F, "cards: cooldown without invented total");
        AbilityCardState ch = AbilityCardState.of(true, true, true, 140, 100, 1, 3, false);
        check(f, ch.phase() == AbilityCardState.Phase.READY && Math.abs(ch.fill() - 1F / 3F) < 1e-4F, "cards: charges left = ready, fill = charges");
        check(f, AbilityCardState.of(true, true, false, 0, 0, 0, 0, false).phase() == AbilityCardState.Phase.DORMANT
                && AbilityCardState.of(true, true, true, 0, 0, 0, 0, true).phase() == AbilityCardState.Phase.ACTIVE, "cards: dormant and toggled");
        check(f, RelicRules.EQUIP_SLOTS == 8 && RelicRules.PRIMARY_SLOTS == 3, "relic slots still come from the framework (3 primary + 5 secondary)");
    }

    private static void separation(List<String> f) {
        // the UI may only express intent: action, copy id, slot and one small argument (Stage 4.18.0: move source slot,
        // visibility bit or conflict mode); never values (levels, stats, xp, rolls)
        List<String> components = Arrays.stream(RelicNetworking.ActionRequest.class.getRecordComponents()).map(c -> c.getName()).toList();
        check(f, components.equals(List.of("action", "instance", "slot", "arg")), "separation: relic request carries only intent " + components);
    }
}
