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

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("Equipped relic visuals").push("relics");
        SHOW = b.comment("Draw equipped relics on players (gameplay is never affected).").define("show", true);
        DETAIL = b.comment("Visual detail: LOW hides optional elements, HIGH shows everything.").defineEnum("detail", RelicVisualDef.Detail.HIGH);
        PARTICLES = b.comment("Relic particles (also follow the vanilla particle setting).").define("particles", true);
        DISTANCE = b.comment("Multiplier of each relic's render distance.").defineInRange("distanceScale", 1.0, 0.25, 2.0);
        ANIMATE = b.comment("Play the idle animations of relic models (body and K menu showcase).").define("animate", true);
        b.pop();
        SPEC = b.build();
    }

    private RelicClientConfig() {}

    public static boolean show() { return !SPEC.isLoaded() || SHOW.get(); }
    public static RelicVisualDef.Detail detail() { return SPEC.isLoaded() ? DETAIL.get() : RelicVisualDef.Detail.HIGH; }
    public static boolean particles() { return !SPEC.isLoaded() || PARTICLES.get(); }
    public static boolean animate() { return !SPEC.isLoaded() || ANIMATE.get(); }
    public static double distanceScale() { return SPEC.isLoaded() ? DISTANCE.get() : 1.0; }
}
