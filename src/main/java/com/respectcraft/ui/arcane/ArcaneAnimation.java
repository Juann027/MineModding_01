package com.respectcraft.ui.arcane;

/**
 * Frame selection of the Arcane UI sprite strips (Stage 4.17.1): frames stacked vertically, timing in game ticks per frame
 * (catalog {@code ticksPerFrame}), driven by real time in seconds so it is frame-rate independent. GUI textures are not
 * animated by {@code .png.mcmeta} (that only works for atlas sprites), so the UI samples the strip itself.
 *
 * <p>Looping strips with reduced motion rest on a fixed frame (no flicker); one-shot strips are skipped entirely
 * ({@code -1}: draw nothing) with reduced motion and after they finish.
 */
public record ArcaneAnimation(int frameWidth, int frameHeight, int frames, int ticksPerFrame, boolean loop) {
    public static final float TICK_SECONDS = 0.05F;

    public ArcaneAnimation {
        if (frames <= 0 || frameWidth <= 0 || frameHeight <= 0 || ticksPerFrame <= 0) throw new IllegalArgumentException("animation");
    }

    /** Length of one pass in seconds. */
    public float duration() { return frames * ticksPerFrame * TICK_SECONDS; }

    /**
     * Frame index for {@code now}; {@code start} = when a one-shot began (ignored for loops except as the phase).
     * {@code speed} multiplies the rate (theme motion). Returns -1 when nothing should be drawn.
     */
    public int frame(float now, float start, float speed, boolean reducedMotion) {
        if (reducedMotion) return loop ? restFrame() : -1;
        float t = (now - start) * Math.max(0.01F, speed);
        if (t < 0F) return loop ? 0 : -1;
        int f = (int) Math.floor(t / (ticksPerFrame * TICK_SECONDS));
        if (loop) return Math.floorMod(f, frames);
        return f >= frames ? -1 : f;
    }

    /** Still frame used with reduced motion: the middle of the strip (the clearest pose in every kit strip). */
    public int restFrame() { return frames / 2; }

    /** Source V offset (pixels) of a frame in the vertical strip. */
    public int v(int frame) { return Math.max(0, frame) * frameHeight; }
}
