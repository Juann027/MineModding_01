package com.respectcraft.ui.arcane;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One Arcane UI theme family (Stage 4.17.1): Imperial Arcane, Celestial Observatory, Ancient Codex, Obsidian Reliquary,
 * Alchemical Apparatus, Enchanted Crystal, or any family a resource pack adds as
 * {@code assets/<ns>/arcane/themes/<name>.json}. A theme only <b>chooses</b>: sprites by catalog id, a palette by role,
 * and the WORLD/SCREEN presentation numbers. Every component and every section is shared; no screen is duplicated per
 * theme. Pure (Gson only), parsed on the client and validated by the self-test.
 *
 * <p>Optional sprites ({@code corner}, {@code platform}, animations) may be empty: the component then simply skips that
 * layer. Required sprites missing from the catalog make {@link #validate} report errors and the drawing code falls back
 * to the procedural Arcane Interface primitives.
 */
public record ArcaneTheme(String id, String nameKey, Sprites sprites, Palette palette, Presentation world, Presentation screen,
                          Motion motion) {

    /** Sprite ids (catalog references). Empty string = this theme has none. */
    public record Sprites(String frame, String crest, String corner, String material, String inset, String card, String progressFrame,
                          String progressFill, String pedestal, String platform, String ritual, String atmosphere,
                          String ambient, String select, String awaken, String flow, String resonance) {}

    /** Colours by role (ARGB, opaque). */
    public record Palette(int accent, int accentSoft, int text, int muted, int dim, int glow, int surface) {}

    /**
     * WORLD vs SCREEN presentation: surface (material/frame centre) opacity, atmosphere opacity, ornament opacity and
     * whether the large illustrated pieces (corners, platform) are used.
     */
    public record Presentation(float surfaceAlpha, float atmosphereAlpha, float ornamentAlpha, boolean illustrated) {}

    /** Animation speed multiplier and glow strength (0..1); both still obey the player's motion settings. */
    public record Motion(float speed, float glow) {}

    public Presentation presentation(boolean world) { return world ? this.world : screen; }

    /** Sprite ids a theme must have (the rest are optional layers). */
    public List<String> required() {
        return List.of(sprites.frame, sprites.material, sprites.card, sprites.progressFrame, sprites.progressFill, sprites.pedestal);
    }

    /** All non-empty references, required or not. */
    public List<String> references() {
        List<String> out = new ArrayList<>();
        for (String s : List.of(sprites.frame, sprites.crest, sprites.corner, sprites.material, sprites.inset, sprites.card, sprites.progressFrame,
                sprites.progressFill, sprites.pedestal, sprites.platform, sprites.ritual, sprites.atmosphere, sprites.ambient,
                sprites.select, sprites.awaken, sprites.flow, sprites.resonance)) {
            if (s != null && !s.isEmpty()) out.add(s);
        }
        return out;
    }

    /** Problems of this theme against a catalog (missing sprites, frame without nine-slice, low text contrast). */
    public List<String> validate(ArcaneCatalog catalog) {
        List<String> errors = new ArrayList<>();
        for (String r : required()) {
            if (r == null || r.isEmpty()) errors.add(id + ": required sprite not set");
        }
        for (String r : references()) if (!catalog.has(r)) errors.add(id + ": sprite " + r + " not in the catalog");
        catalog.get(sprites.frame).ifPresent(s -> { if (s.nineSlice().isEmpty()) errors.add(id + ": frame " + sprites.frame + " has no nine-slice"); });
        catalog.get(sprites.progressFrame).ifPresent(s -> { if (s.fillRect() == null) errors.add(id + ": progress frame without fillRect"); });
        for (String a : List.of(sprites.ambient, sprites.select, sprites.awaken, sprites.flow, sprites.resonance)) {
            if (!a.isEmpty()) catalog.get(a).ifPresent(s -> { if (s.animation().isEmpty()) errors.add(id + ": " + a + " is not an animation strip"); });
        }
        if (contrast(palette.text, palette.surface) < 7.0) errors.add(id + ": text/surface contrast below 7:1");
        if (contrast(palette.muted, palette.surface) < 4.5) errors.add(id + ": muted/surface contrast below 4.5:1");
        for (Presentation p : List.of(world, screen)) {
            if (p.surfaceAlpha < 0F || p.surfaceAlpha > 1F || p.atmosphereAlpha < 0F || p.atmosphereAlpha > 1F) errors.add(id + ": alpha out of 0..1");
        }
        if (world.atmosphereAlpha > screen.atmosphereAlpha || world.surfaceAlpha > screen.surfaceAlpha)
            errors.add(id + ": WORLD must not be more opaque than SCREEN");
        return errors;
    }

    // ------------------------------------------------------------------------------------------ parsing

    public static ArcaneTheme parse(String id, JsonObject o) {
        JsonObject s = o.has("sprites") ? o.getAsJsonObject("sprites") : new JsonObject();
        JsonObject anim = s.has("animations") ? s.getAsJsonObject("animations") : new JsonObject();
        JsonObject progress = s.has("progress") ? s.getAsJsonObject("progress") : new JsonObject();
        Sprites sprites = new Sprites(str(s, "frame"), str(s, "crest"), str(s, "corner"), str(s, "material"), str(s, "inset"), str(s, "card"),
                str(progress, "frame"), str(progress, "fill"), str(s, "pedestal"), str(s, "platform"), str(s, "ritual"),
                str(s, "atmosphere"), str(anim, "ambient"), str(anim, "select"), str(anim, "awaken"), str(anim, "flow"),
                str(anim, "resonance"));
        JsonObject p = o.getAsJsonObject("palette");
        Palette palette = new Palette(color(p, "accent"), color(p, "accent_soft"), color(p, "text"), color(p, "muted"), color(p, "dim"),
                color(p, "glow"), color(p, "surface"));
        Presentation world = presentation(o.has("world") ? o.getAsJsonObject("world") : new JsonObject(), 0.5F, 0.22F, 0.75F, false);
        Presentation screen = presentation(o.has("screen") ? o.getAsJsonObject("screen") : new JsonObject(), 0.9F, 0.7F, 1F, true);
        JsonObject m = o.has("motion") ? o.getAsJsonObject("motion") : new JsonObject();
        Motion motion = new Motion(clamp(num(m, "speed", 1F), 0.1F, 3F), clamp(num(m, "glow", 0.6F), 0F, 1F));
        String name = o.has("name") ? o.get("name").getAsString() : "gui.respectcraft.arcane.theme." + id.substring(id.indexOf(':') + 1);
        return new ArcaneTheme(id, name, sprites, palette, world, screen, motion);
    }

    private static Presentation presentation(JsonObject o, float surface, float atmos, float orn, boolean illus) {
        return new Presentation(num(o, "surface_alpha", surface), num(o, "atmosphere_alpha", atmos), num(o, "ornament_alpha", orn),
                o.has("illustrated") ? o.get("illustrated").getAsBoolean() : illus);
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
    }

    private static float num(JsonObject o, String key, float def) {
        return o.has(key) ? o.get(key).getAsFloat() : def;
    }

    private static float clamp(float v, float lo, float hi) { return v < lo ? lo : v > hi ? hi : v; }

    private static int color(JsonObject o, String key) {
        if (o == null || !o.has(key)) throw new IllegalArgumentException("palette." + key + " missing");
        return parseColor(o.get(key).getAsString());
    }

    /** {@code #rrggbb} or {@code #aarrggbb} -> ARGB (opaque when no alpha is given). */
    public static int parseColor(String s) {
        String h = s.trim().toLowerCase(Locale.ROOT);
        if (h.startsWith("#")) h = h.substring(1);
        if (h.length() == 6) return 0xFF000000 | Integer.parseUnsignedInt(h, 16);
        if (h.length() == 8) return (int) Long.parseLong(h, 16);
        throw new IllegalArgumentException("bad colour " + s);
    }

    /** WCAG contrast ratio of two opaque colours. */
    public static double contrast(int a, int b) {
        double la = luminance(a), lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private static double luminance(int argb) {
        double r = chan((argb >> 16) & 255), g = chan((argb >> 8) & 255), b = chan(argb & 255);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double chan(int c) {
        double v = c / 255.0;
        return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }
}
