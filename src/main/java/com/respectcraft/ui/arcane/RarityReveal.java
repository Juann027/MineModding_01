package com.respectcraft.ui.arcane;

import com.google.gson.JsonObject;

/**
 * Presentation profile of a result reveal per rarity (Arcane Onboarding & Elemental UI): how much ceremony the Birth
 * Roulette and the Element section put around a revealed Element. Common and Uncommon stay restrained, Rare and Epic add
 * localized magic, Legendary and Mythic get their own choreography (light rays, orbiting sparks, a counter-rotating sigil
 * and a longer, staged reveal). <b>Presentation only</b>: the rarity and the result always come from the server; this
 * never decides or changes anything.
 *
 * <p>Data: {@code assets/<ns>/arcane/presentation.json}, block {@code rarities}, keyed by the rarity id; the built-in
 * {@link #defaults} apply to rarities without an entry (addon rarities do not exist: the enum is closed).
 *
 * @param rings    expanding rings released at the reveal (0..4)
 * @param burst    sparks of the reveal burst (0..60, the menu particle system caps the total)
 * @param flash    glow flash peak (0..1; scaled down by the screen-effect settings, never a full-screen flash)
 * @param duration seconds of the choreography
 * @param orbiters sparks orbiting the emblem while the result stays on screen (0..8)
 * @param rays     light rays behind the emblem (0..12)
 * @param sigil    counter-rotating sigil ring behind the emblem
 * @param stages   reveal beats (1 = at once; 2-3 = staged pulses before the emblem settles)
 */
public record RarityReveal(int rings, int burst, float flash, float duration, int orbiters, int rays, boolean sigil, int stages) {

    /** Built-in profiles in {@code ElementRarity} order (common .. mythic). */
    public static RarityReveal defaults(int rarityOrdinal) {
        return switch (rarityOrdinal) {
            case 0 -> new RarityReveal(0, 10, 0.15F, 0.8F, 0, 0, false, 1);
            case 1 -> new RarityReveal(1, 14, 0.2F, 0.9F, 0, 0, false, 1);
            case 2 -> new RarityReveal(1, 22, 0.35F, 1.2F, 2, 0, true, 1);
            case 3 -> new RarityReveal(2, 30, 0.45F, 1.5F, 3, 4, true, 2);
            case 4 -> new RarityReveal(3, 42, 0.6F, 2.2F, 5, 8, true, 3);
            default -> new RarityReveal(4, 54, 0.7F, 2.8F, 8, 12, true, 3);
        };
    }

    /** A rough "amount of ceremony" used by the self-test (higher rarities never get less than lower ones). */
    public float intensity() {
        return rings * 2F + burst / 10F + flash * 4F + duration + orbiters + rays * 0.5F + (sigil ? 1F : 0F) + stages;
    }

    static RarityReveal parse(JsonObject o, RarityReveal base) {
        int rings = o.has("rings") ? o.get("rings").getAsInt() : base.rings;
        int burst = o.has("burst") ? o.get("burst").getAsInt() : base.burst;
        float flash = o.has("flash") ? o.get("flash").getAsFloat() : base.flash;
        float duration = o.has("duration") ? o.get("duration").getAsFloat() : base.duration;
        int orbiters = o.has("orbiters") ? o.get("orbiters").getAsInt() : base.orbiters;
        int rays = o.has("rays") ? o.get("rays").getAsInt() : base.rays;
        boolean sigil = o.has("sigil") ? o.get("sigil").getAsBoolean() : base.sigil;
        int stages = o.has("stages") ? o.get("stages").getAsInt() : base.stages;
        return new RarityReveal(clamp(rings, 0, 4), clamp(burst, 0, 60), Math.max(0F, Math.min(1F, flash)),
                Math.max(0.2F, Math.min(5F, duration)), clamp(orbiters, 0, 8), clamp(rays, 0, 12), sigil, clamp(stages, 1, 3));
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
}
