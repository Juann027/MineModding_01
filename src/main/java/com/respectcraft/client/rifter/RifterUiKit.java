package com.respectcraft.client.rifter;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.respectcraft.RespectCraft;
import java.io.Reader;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Client only: the Arcane Dimensional UI kit as data (Dimension Rifter Phase 1). Reads the three manifests imported by
 * {@code tools/rifter/import_assets.py} ({@code assets/respectcraft/dimension_rifter/assets.json}, {@code layouts.json},
 * {@code animations.json}) on every resource reload; each sprite is its own texture under
 * {@code textures/gui/dimension_rifter/<asset id>.png}. Nothing is hard-coded about the art: rectangles, nine-slice
 * margins, colours, animation frames and reduced-motion stills come from the manifests. A missing or broken manifest
 * leaves the kit empty and the screen draws a plain fallback (logged once per reload).
 */
public final class RifterUiKit {
    private RifterUiKit() {}

    public record Sprite(String id, ResourceLocation texture, int width, int height, @Nullable int[] nine, boolean tile) {}

    public record Element(String key, int x, int y, int w, int h, @Nullable String asset, boolean text, String align,
                          int color, boolean flipX, boolean flipY, boolean tileClip, @Nullable String animation,
                          boolean interactive) {
        public boolean contains(double mx, double my) { return mx >= x && my >= y && mx < x + w && my < y + h; }
    }

    public record Layout(int width, int height, Map<String, Element> elements, @Nullable int[] scrollClip,
                         Map<String, Map<String, Element>> states) {
        @Nullable public Element get(String key) { return elements.get(key); }

        /** Element as overridden by a named state ({@code granted}/{@code denied}), else the base element. */
        @Nullable public Element get(String state, String key) {
            Map<String, Element> over = states.get(state);
            Element e = over == null ? null : over.get(key);
            return e != null ? e : elements.get(key);
        }
    }

    public record Animation(String id, String asset, int frameWidth, int frameHeight, List<int[]> frames, int frameMs,
                            int totalMs, boolean loop, @Nullable String still) {
        /** Frame for {@code elapsed} ms since the transition; -1 = a finished one-shot (hide it). */
        public int frame(long elapsed) {
            if (frames.isEmpty() || frameMs <= 0) return -1;
            long f = Math.max(0, elapsed) / frameMs;
            if (loop) return (int) (f % frames.size());
            return elapsed >= totalMs ? -1 : (int) Math.min(f, frames.size() - 1);
        }
    }

    private static Map<String, Sprite> sprites = Map.of();
    private static Map<String, Layout> layouts = Map.of();
    private static Map<String, Animation> animations = Map.of();

    public static boolean ready() { return !sprites.isEmpty() && !layouts.isEmpty(); }

    @Nullable public static Sprite sprite(@Nullable String id) { return id == null ? null : sprites.get(id); }

    @Nullable public static Animation animation(@Nullable String id) { return id == null ? null : animations.get(id); }

    /** {@code section} = navigation/discovery/journal/authorization; {@code compact} below the standard width. */
    @Nullable public static Layout layout(String section, boolean compact) { return layouts.get(section + (compact ? "/compact" : "/standard")); }

    public static void reload(ResourceManager manager) {
        try {
            JsonObject assets = read(manager, "assets.json");
            JsonObject lays = read(manager, "layouts.json");
            JsonObject anims = read(manager, "animations.json");
            Map<String, Sprite> s = new HashMap<>();
            for (Map.Entry<String, JsonElement> e : assets.getAsJsonObject("assets").entrySet()) {
                JsonObject o = e.getValue().getAsJsonObject();
                JsonArray size = o.getAsJsonArray("size");
                int[] nine = o.has("nine_slice") ? ints(o.getAsJsonArray("nine_slice")) : null;
                s.put(e.getKey(), new Sprite(e.getKey(), RespectCraft.id("textures/gui/dimension_rifter/" + e.getKey() + ".png"),
                        size.get(0).getAsInt(), size.get(1).getAsInt(), nine, o.has("tile") && o.get("tile").getAsBoolean()));
            }
            Map<String, Layout> l = new HashMap<>();
            for (Map.Entry<String, JsonElement> sec : lays.getAsJsonObject("layouts").entrySet()) {
                JsonObject so = sec.getValue().getAsJsonObject();
                for (String variant : new String[]{"standard", "compact"}) {
                    if (!so.has(variant)) continue;
                    JsonObject lo = so.getAsJsonObject(variant);
                    Map<String, Map<String, Element>> states = new HashMap<>();
                    if (so.has("authorization_states")) {
                        for (Map.Entry<String, JsonElement> st : so.getAsJsonObject("authorization_states").entrySet()) {
                            JsonObject v = st.getValue().getAsJsonObject();
                            if (v.has(variant)) states.put(st.getKey(), elements(v.getAsJsonObject(variant)));
                        }
                    }
                    JsonArray size = lo.getAsJsonArray("size");
                    int[] clip = lo.has("scroll_clip") && lo.get("scroll_clip").isJsonArray() ? ints(lo.getAsJsonArray("scroll_clip")) : null;
                    l.put(sec.getKey() + "/" + variant, new Layout(size.get(0).getAsInt(), size.get(1).getAsInt(),
                            elements(lo.getAsJsonObject("elements")), clip, Map.copyOf(states)));
                }
            }
            Map<String, Animation> a = new HashMap<>();
            for (Map.Entry<String, JsonElement> e : anims.getAsJsonObject("animations").entrySet()) {
                JsonObject o = e.getValue().getAsJsonObject();
                JsonArray fs = o.getAsJsonArray("frame_size");
                List<int[]> rects = new java.util.ArrayList<>();
                for (JsonElement r : o.getAsJsonArray("source_rects")) rects.add(ints(r.getAsJsonArray()));
                a.put(e.getKey(), new Animation(e.getKey(), o.get("asset").getAsString(), fs.get(0).getAsInt(), fs.get(1).getAsInt(),
                        List.copyOf(rects), o.get("frame_ms").getAsInt(), o.get("total_ms").getAsInt(), o.get("loop").getAsBoolean(),
                        o.has("reduced_motion_asset") && !o.get("reduced_motion_asset").isJsonNull() ? o.get("reduced_motion_asset").getAsString() : null));
            }
            sprites = Map.copyOf(s);
            layouts = Map.copyOf(l);
            animations = Map.copyOf(a);
        } catch (Exception ex) {
            sprites = Map.of();
            layouts = Map.of();
            animations = Map.of();
            RespectCraft.LOGGER.error("Dimension Rifter UI kit failed to load; the Rifter screen uses its plain fallback", ex);
        }
    }

    private static Map<String, Element> elements(JsonObject els) {
        Map<String, Element> out = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : els.entrySet()) {
            JsonObject o = e.getValue().getAsJsonObject();
            int[] r = ints(o.getAsJsonArray("rect"));
            boolean text = o.has("kind") && "dynamic_text".equals(o.get("kind").getAsString());
            out.put(e.getKey(), new Element(e.getKey(), r[0], r[1], r[2], r[3], str(o, "asset"), text,
                    o.has("align") ? o.get("align").getAsString() : "left", color(str(o, "color")),
                    bool(o, "flip_x"), bool(o, "flip_y"), "tile_and_clip".equals(str(o, "mode")), str(o, "animation"),
                    bool(o, "interactive")));
        }
        return out;
    }

    private static JsonObject read(ResourceManager manager, String file) throws Exception {
        try (Reader r = manager.openAsReader(RespectCraft.id("dimension_rifter/" + file))) {
            return JsonParser.parseReader(r).getAsJsonObject();
        }
    }

    @Nullable private static String str(JsonObject o, String k) { return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : null; }

    private static boolean bool(JsonObject o, String k) { return o.has(k) && o.get(k).getAsBoolean(); }

    private static int[] ints(JsonArray a) {
        int[] out = new int[a.size()];
        for (int i = 0; i < out.length; i++) out[i] = a.get(i).getAsInt();
        return out;
    }

    static int color(@Nullable String hex) {
        if (hex == null || !hex.startsWith("#") || hex.length() != 7) return 0xFFF4E6CF;
        try {
            return 0xFF000000 | Integer.parseInt(hex.substring(1), 16);
        } catch (NumberFormatException e) {
            return 0xFFF4E6CF;
        }
    }
}
