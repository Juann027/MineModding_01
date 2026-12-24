package com.respectcraft.client.forge;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Config de cliente das cenas de fusao da Arcane Forge ({@code respectcraft-forge-client.toml}; Etapa 4.18.3). So
 * aparencia: nenhuma opcao muda o resultado de uma fusao (ele ja esta no acervo quando a cena comeca). Movimento reduzido
 * e alto contraste vem do menu K ({@code HoloConfig}), para valer igual no mod inteiro.
 */
public final class ForgeClientConfig {
    public enum Quality {
        LOW(0.35F), MEDIUM(0.7F), HIGH(1F);
        public final float particles;
        Quality(float particles) { this.particles = particles; }
    }

    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.BooleanValue SCENES;
    private static final ModConfigSpec.EnumValue<Quality> QUALITY;
    private static final ModConfigSpec.BooleanValue FLASHES;
    private static final ModConfigSpec.BooleanValue SOUNDS;
    private static final ModConfigSpec.BooleanValue WATCH;
    private static final ModConfigSpec.BooleanValue LABEL;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("Arcane Forge fusion scenes (visual only: the result is already in your vault when a scene starts)").push("fusion");
        SCENES = b.comment("Play the fusion cinematic over the Arcane Forge. Off = only the workstation's own animation.")
                .define("scenes", true);
        QUALITY = b.comment("Detail preset: LOW = few particles and plain rings; HIGH = everything.").defineEnum("quality", Quality.HIGH);
        FLASHES = b.comment("Bright flash at the moment of impact (turn off if flashing lights bother you).").define("flashes", true);
        SOUNDS = b.comment("Play the fusion sounds.").define("sounds", true);
        WATCH = b.comment("Close the Arcane Forge screen when your own fusion starts, so you can watch it.").define("watch", true);
        LABEL = b.comment("Show the result's name and quality above the workstation during the reveal.").define("label", true);
        b.pop();
        SPEC = b.build();
    }

    private ForgeClientConfig() {}

    public static boolean scenes() { return !SPEC.isLoaded() || SCENES.get(); }
    public static Quality quality() { return SPEC.isLoaded() ? QUALITY.get() : Quality.HIGH; }
    public static boolean flashes() { return !SPEC.isLoaded() || FLASHES.get(); }
    public static boolean sounds() { return !SPEC.isLoaded() || SOUNDS.get(); }
    public static boolean watch() { return !SPEC.isLoaded() || WATCH.get(); }
    public static boolean label() { return !SPEC.isLoaded() || LABEL.get(); }
}
