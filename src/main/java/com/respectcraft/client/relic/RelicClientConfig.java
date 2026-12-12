package com.respectcraft.client.relic;

import com.respectcraft.relic.RelicVisualDef;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Config de cliente do visual das reliquias ({@code respectcraft-relics-client.toml}; Etapa 4.14). So aparencia. */
public final class RelicClientConfig {
    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.BooleanValue SHOW;
    private static final ModConfigSpec.EnumValue<RelicVisualDef.Detail> DETAIL;
    private static final ModConfigSpec.BooleanValue PARTICLES;
    private static final ModConfigSpec.DoubleValue DISTANCE;
    private static final ModConfigSpec.BooleanValue ANIMATE;
    private static final ModConfigSpec.BooleanValue FORGE_CINEMATIC;
    private static final ModConfigSpec.BooleanValue FORGE_CLOSE_ON_FUSION;
    private static final ModConfigSpec.BooleanValue FORGE_AUTO_SKIP;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("Equipped relic visuals").push("relics");
        SHOW = b.comment("Draw equipped relics on players (gameplay is never affected).").define("show", true);
        DETAIL = b.comment("Visual detail: LOW hides optional elements, HIGH shows everything.").defineEnum("detail", RelicVisualDef.Detail.HIGH);
        PARTICLES = b.comment("Relic particles (also follow the vanilla particle setting).").define("particles", true);
        DISTANCE = b.comment("Multiplier of each relic's render distance.").defineInRange("distanceScale", 1.0, 0.25, 2.0);
        ANIMATE = b.comment("Play the idle animations of relic models (body and K menu showcase).").define("animate", true);
        b.pop();
        // Etapa 4.18.3: cinematica da fusao na Arcane Forge (so apresentacao; o resultado ja esta no acervo).
        b.comment("Arcane Forge fusion cinematic (presentation only; the result is already in your vault)").push("forge");
        FORGE_CINEMATIC = b.comment("Draw the relic models converging and the result appearing over the forge.").define("cinematic", true);
        FORGE_CLOSE_ON_FUSION = b.comment("Close the forge screen when a fusion is confirmed, so the cinematic can be watched.")
                .define("closeOnFusion", true);
        FORGE_AUTO_SKIP = b.comment("Skip your own fusion cinematics automatically (the effect and models stop at once).")
                .define("autoSkip", false);
        b.pop();
        SPEC = b.build();
    }

    private RelicClientConfig() {}

    public static boolean show() { return !SPEC.isLoaded() || SHOW.get(); }
    public static RelicVisualDef.Detail detail() { return SPEC.isLoaded() ? DETAIL.get() : RelicVisualDef.Detail.HIGH; }
    public static boolean particles() { return !SPEC.isLoaded() || PARTICLES.get(); }
    public static boolean animate() { return !SPEC.isLoaded() || ANIMATE.get(); }
    public static boolean forgeCinematic() { return !SPEC.isLoaded() || FORGE_CINEMATIC.get(); }
    public static boolean forgeCloseOnFusion() { return !SPEC.isLoaded() || FORGE_CLOSE_ON_FUSION.get(); }
    public static boolean forgeAutoSkip() { return SPEC.isLoaded() && FORGE_AUTO_SKIP.get(); }
    public static double distanceScale() { return SPEC.isLoaded() ? DISTANCE.get() : 1.0; }
}
