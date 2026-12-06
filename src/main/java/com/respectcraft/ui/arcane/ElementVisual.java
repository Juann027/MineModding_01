package com.respectcraft.ui.arcane;

import com.google.gson.JsonObject;
import java.util.Locale;

/**
 * Visual profile of one Element (Arcane Onboarding & Elemental UI, visual milestone after Stage 4.18.0): which emblem it
 * wears and how its manifestation moves in the Element section, the Birth Roulette reveal and the badges. <b>Visual
 * only</b>: nothing here is a gameplay property (no weakness, affinity, resistance or ability), and an Element without a
 * profile still draws (default profile + emblem by naming convention + the Element's own colour).
 *
 * <p>Data: {@code assets/<ns>/arcane/presentation.json}, block {@code elements}, keyed by the full Element id. A field
 * left out keeps the default. The emblem is a sprite base reference ({@code <ns>:elements/<path>} by default); the
 * catalog holds {@code <base>_16}, {@code _32} and {@code _64}, and {@link #emblem(int)} picks the closest size that
 * exists. Adding or replacing an emblem never touches screen code: a catalog entry (and optionally a profile) is enough.
 *
 * @param emblem        sprite base reference (without the size suffix); empty = naming convention
 * @param accent        ARGB accent of the manifestation; 0 = the Element's registered colour
 * @param secondary     ARGB of the second motif colour (sparks, inner ring); 0 = a lighter accent
 * @param motion        how the emblem itself moves
 * @param ring          ring arrangement behind the emblem
 * @param ringSpeed     degrees per second of the main ring (sign = direction)
 * @param particles     particle motif around the emblem
 * @param particleCount motes on screen at once (bounded, 0..24)
 * @param glow          glow intensity (0..1.5)
 * @param scale         presentation scale of the emblem in the manifestation (0.6..1.4)
 */
public record ElementVisual(String emblem, int accent, int secondary, Motion motion, Ring ring, float ringSpeed, Particles particles,
                            int particleCount, float glow, float scale) {

    /** Movement of the emblem. */
    public enum Motion { PULSE, RISE, FALL, SWAY, FLICKER, CRACKLE, ORBIT, HOVER, STILL }

    /** Rings behind the emblem (the existing rune ring sprite, never a new texture). */
    public enum Ring { NONE, SINGLE, DOUBLE, COUNTER, TRIPLE, BROKEN }

    /** Procedural motes around the emblem: bounded, deterministic per time, no allocation per frame. */
    public enum Particles { NONE, EMBERS, DROPS, DUST, FLAKES, SPARKS, SHARDS, BUBBLES, MOTES, ASH, VOID, ORBIT, RUNES }

    public static final ElementVisual DEFAULT = new ElementVisual("", 0, 0, Motion.PULSE, Ring.SINGLE, 12F, Particles.MOTES, 8, 0.8F, 1F);

    public static final int[] SIZES = {16, 32, 64};

    /** Sprite reference of the emblem for an Element id at the nearest catalog size to {@code size}. */
    public String emblem(String elementId, int size) {
        return base(elementId) + "_" + nearest(size);
    }

    /** Base reference: the profile's or {@code <ns>:elements/<path>}. */
    public String base(String elementId) {
        if (!emblem.isEmpty()) return emblem;
        int colon = elementId.indexOf(':');
        String ns = colon < 0 ? ArcaneCatalog.DEFAULT_NS : elementId.substring(0, colon);
        String path = colon < 0 ? elementId : elementId.substring(colon + 1);
        return ns + ":elements/" + path;
    }

    /** 16, 32 or 64: the smallest native size that is at least {@code size}, else 64. */
    public static int nearest(int size) {
        for (int s : SIZES) if (size <= s) return s;
        return 64;
    }

    public int accentOr(int elementColor) { return accent != 0 ? accent : elementColor | 0xFF000000; }

    /** Parses a profile object over {@code base} (fields left out keep the base's value). */
    static ElementVisual parse(JsonObject o, ElementVisual base) {
        String emblem = o.has("emblem") ? o.get("emblem").getAsString() : base.emblem;
        int accent = o.has("accent") ? ArcaneTheme.parseColor(o.get("accent").getAsString()) : base.accent;
        int secondary = o.has("secondary") ? ArcaneTheme.parseColor(o.get("secondary").getAsString()) : base.secondary;
        Motion motion = o.has("motion") ? Motion.valueOf(o.get("motion").getAsString().toUpperCase(Locale.ROOT)) : base.motion;
        Ring ring = o.has("ring") ? Ring.valueOf(o.get("ring").getAsString().toUpperCase(Locale.ROOT)) : base.ring;
        float speed = o.has("ring_speed") ? o.get("ring_speed").getAsFloat() : base.ringSpeed;
        Particles particles = o.has("particles") ? Particles.valueOf(o.get("particles").getAsString().toUpperCase(Locale.ROOT)) : base.particles;
        int count = o.has("particle_count") ? o.get("particle_count").getAsInt() : base.particleCount;
        float glow = o.has("glow") ? o.get("glow").getAsFloat() : base.glow;
        float scale = o.has("scale") ? o.get("scale").getAsFloat() : base.scale;
        return new ElementVisual(emblem, accent, secondary, motion, ring, Math.max(-180F, Math.min(180F, speed)), particles,
                Math.max(0, Math.min(24, count)), Math.max(0F, Math.min(1.5F, glow)), Math.max(0.6F, Math.min(1.4F, scale)));
    }
}
