package com.respectcraft.relic.forge.fusion;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * Perfil de apresentacao de uma fusao da Arcane Forge (Etapa 4.18.3, Cinematic Relic Fusion). <b>Dados</b>: cada
 * receita aponta um perfil ({@code presentation.profile}); os perfis ficam em
 * {@code assets/<ns>/arcane_forge/fusion_profiles.json} (lidos do jar nos dois lados, como as ancoras). Um perfil e
 * <b>so visual</b>: nada aqui decide resultado, consumo, tempo de transacao ou recompensa. O servidor so usa os tempos
 * (para a bancada trocar de fase no mesmo ritmo da cena).
 *
 * <p>Cada familia tem uma coreografia propria ({@link Pattern}), nao so cor: trajetoria, sigilo do chao, estilo dos
 * feixes, particulas e sons mudam juntos. Um perfil pode trocar qualquer parte da familia.
 */
public record FusionProfile(ResourceLocation id, Family family, Map<Beat, Integer> beats, Pattern pattern, double radius, double height,
                            double turns, int primary, int secondary, int accent, Sigil sigil, int rings, BeamStyle beams,
                            String particle, String particleAccent, double density, double flash, double intensity,
                            Map<Beat, Sound> sounds) {

    /** Momentos da cena, na ordem. {@code IMPACT} e curto e abre a revelacao. */
    public enum Beat {
        PRESENT, CONVERGE, RESONATE, IMPACT, REVEAL, LINGER;
        public String id() { return name().toLowerCase(Locale.ROOT); }
    }

    /** Familias do roadmap (§4). A familia da os padroes; o perfil pode trocar cada parte. */
    public enum Family {
        ARCANE(Pattern.RING, Sigil.RUNES, BeamStyle.THREAD),
        COSMIC(Pattern.CONSTELLATION, Sigil.STAR, BeamStyle.ARC),
        TEMPORAL(Pattern.CLOCKWORK, Sigil.CLOCK, BeamStyle.THREAD),
        DIVINE(Pattern.ASCEND, Sigil.HALO, BeamStyle.PILLAR),
        DEMONIC(Pattern.VORTEX, Sigil.PENTAGRAM, BeamStyle.LIGHTNING),
        TECHNOLOGICAL(Pattern.GRID, Sigil.CIRCUIT, BeamStyle.LIGHTNING),
        NATURAL(Pattern.BLOOM, Sigil.ROOTS, BeamStyle.ARC),
        ABYSSAL(Pattern.SINK, Sigil.VOID, BeamStyle.ARC),
        COMEDIC(Pattern.BOUNCE, Sigil.RUNES, BeamStyle.NONE);

        public final Pattern pattern;
        public final Sigil sigil;
        public final BeamStyle beams;

        Family(Pattern pattern, Sigil sigil, BeamStyle beams) {
            this.pattern = pattern;
            this.sigil = sigil;
            this.beams = beams;
        }

        public String id() { return name().toLowerCase(Locale.ROOT); }
    }

    /** Coreografia das relíquias (trajetoria ate a convergencia). Ver {@link FusionChoreography}. */
    public enum Pattern {
        RING, CONSTELLATION, CLOCKWORK, ASCEND, VORTEX, GRID, BLOOM, SINK, BOUNCE;
        public String id() { return name().toLowerCase(Locale.ROOT); }
    }

    /** Desenho do sigilo no chao. */
    public enum Sigil {
        RUNES, STAR, CLOCK, HALO, PENTAGRAM, CIRCUIT, ROOTS, VOID, NONE;
        public String id() { return name().toLowerCase(Locale.ROOT); }
    }

    /** Feixes das relíquias ate a convergencia durante a ressonancia. */
    public enum BeamStyle {
        THREAD, ARC, LIGHTNING, PILLAR, NONE;
        public String id() { return name().toLowerCase(Locale.ROOT); }
    }

    /** Som de um momento (id do registro de sons; o cliente ignora id desconhecido). */
    public record Sound(ResourceLocation id, float volume, float pitch) {}

    /** Limites dos tempos (ticks) de um momento. */
    public static final int MIN_BEAT = 1, MAX_BEAT = 200;

    public int beat(Beat b) { return beats.getOrDefault(b, 1); }

    public int total() {
        int t = 0;
        for (Beat b : Beat.values()) t += beat(b);
        return t;
    }

    public String translationKey() { return "forge.fusion." + id.getNamespace() + "." + id.getPath().replace('/', '.'); }

    // ------------------------------------------------------------------------------------------------ leitura

    /** Le um perfil; {@code base} da os valores ausentes (a familia completa o resto). Erro = {@link IllegalArgumentException}. */
    public static FusionProfile parse(ResourceLocation id, JsonObject o, FusionProfile base) {
        Family family = base.family;
        if (o.has("family")) family = lookup(Family.values(), o.get("family").getAsString(), "family");
        boolean familyChanged = family != base.family;
        Map<Beat, Integer> beats = new EnumMap<>(base.beats);
        if (o.has("beats")) {
            JsonObject b = o.getAsJsonObject("beats");
            for (Map.Entry<String, JsonElement> e : b.entrySet()) {
                Beat beat = lookup(Beat.values(), e.getKey(), "beat");
                int v = e.getValue().getAsInt();
                if (v < MIN_BEAT || v > MAX_BEAT) throw new IllegalArgumentException("beat " + e.getKey() + " must be in [" + MIN_BEAT + ", " + MAX_BEAT + "]");
                beats.put(beat, v);
            }
        }
        Pattern pattern = o.has("pattern") ? lookup(Pattern.values(), o.get("pattern").getAsString(), "pattern")
                : familyChanged ? family.pattern : base.pattern;
        Sigil sigil = o.has("sigil") ? lookup(Sigil.values(), o.get("sigil").getAsString(), "sigil")
                : familyChanged ? family.sigil : base.sigil;
        BeamStyle beamStyle = o.has("beams") ? lookup(BeamStyle.values(), o.get("beams").getAsString(), "beams")
                : familyChanged ? family.beams : base.beams;
        int[] colors = {base.primary, base.secondary, base.accent};
        if (o.has("colors")) {
            var arr = o.getAsJsonArray("colors");
            for (int k = 0; k < Math.min(3, arr.size()); k++) colors[k] = color(arr.get(k).getAsString());
        }
        String particle = base.particle, particleAccent = base.particleAccent;
        double density = base.density;
        if (o.has("particles")) {
            JsonObject p = o.getAsJsonObject("particles");
            if (p.has("primary")) particle = p.get("primary").getAsString();
            if (p.has("accent")) particleAccent = p.get("accent").getAsString();
            if (p.has("density")) density = range(p.get("density").getAsDouble(), 0, 3, "particles.density");
        }
        Map<Beat, Sound> sounds = new EnumMap<>(Beat.class);
        sounds.putAll(base.sounds);
        if (o.has("sounds")) {
            JsonObject s = o.getAsJsonObject("sounds");
            for (Map.Entry<String, JsonElement> e : s.entrySet()) {
                Beat beat = lookup(Beat.values(), e.getKey(), "sound beat");
                if (e.getValue().isJsonNull()) {
                    sounds.remove(beat);
                    continue;
                }
                if (e.getValue().isJsonPrimitive()) {
                    sounds.put(beat, new Sound(rl(e.getValue().getAsString()), 1F, 1F));
                } else {
                    JsonObject so = e.getValue().getAsJsonObject();
                    sounds.put(beat, new Sound(rl(so.get("id").getAsString()),
                            (float) range(so.has("volume") ? so.get("volume").getAsDouble() : 1.0, 0, 4, "sound volume"),
                            (float) range(so.has("pitch") ? so.get("pitch").getAsDouble() : 1.0, 0.5, 2, "sound pitch")));
                }
            }
        }
        return new FusionProfile(id, family, Map.copyOf(beats), pattern,
                o.has("radius") ? range(o.get("radius").getAsDouble(), 0.2, 2.5, "radius") : base.radius,
                o.has("height") ? range(o.get("height").getAsDouble(), -1, 2, "height") : base.height,
                o.has("turns") ? range(o.get("turns").getAsDouble(), 0, 6, "turns") : base.turns,
                colors[0], colors[1], colors[2], sigil,
                o.has("rings") ? (int) range(o.get("rings").getAsInt(), 0, 4, "rings") : base.rings,
                beamStyle, particle, particleAccent, density,
                o.has("flash") ? range(o.get("flash").getAsDouble(), 0, 1, "flash") : base.flash,
                o.has("intensity") ? range(o.get("intensity").getAsDouble(), 0.25, 2, "intensity") : base.intensity,
                Map.copyOf(sounds));
    }

    /** Valores neutros de onde todo perfil parte (familia arcana, ~6,5 s). */
    public static FusionProfile neutral(ResourceLocation id) {
        Map<Beat, Integer> beats = new EnumMap<>(Beat.class);
        beats.put(Beat.PRESENT, 16);
        beats.put(Beat.CONVERGE, 30);
        beats.put(Beat.RESONATE, 24);
        beats.put(Beat.IMPACT, 6);
        beats.put(Beat.REVEAL, 34);
        beats.put(Beat.LINGER, 40);
        return new FusionProfile(id, Family.ARCANE, Map.copyOf(beats), Pattern.RING, 0.9, 0.1, 1.25, 0xFFB58CFF, 0xFFF3D27A,
                0xFFFFFFFF, Sigil.RUNES, 2, BeamStyle.THREAD, "minecraft:enchant", "minecraft:end_rod", 1.0, 0.6, 1.0, Map.of());
    }

    private static int color(String s) {
        String h = s.startsWith("#") ? s.substring(1) : s;
        if (h.length() != 6 && h.length() != 8) throw new IllegalArgumentException("color must be #rrggbb or #aarrggbb: " + s);
        long v = Long.parseLong(h, 16);
        return h.length() == 6 ? (int) (0xFF000000L | v) : (int) v;
    }

    private static ResourceLocation rl(String s) {
        ResourceLocation r = ResourceLocation.tryParse(s);
        if (r == null) throw new IllegalArgumentException("bad id: " + s);
        return r;
    }

    private static double range(double v, double min, double max, String what) {
        if (!Double.isFinite(v) || v < min || v > max) throw new IllegalArgumentException(what + " must be in [" + min + ", " + max + "]");
        return v;
    }

    private static <E extends Enum<E>> E lookup(E[] values, String s, String what) {
        for (E e : values) if (e.name().equalsIgnoreCase(s)) return e;
        throw new IllegalArgumentException("unknown " + what + ": " + s);
    }
}
