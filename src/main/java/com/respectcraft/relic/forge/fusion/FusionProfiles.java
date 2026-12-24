package com.respectcraft.relic.forge.fusion;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.respectcraft.RespectCraft;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * Catalogo dos perfis de fusao (Etapa 4.18.3). Lido do jar ({@link #MANIFEST}) nos dois lados, uma vez, como
 * {@code ForgeAnchors}: o servidor precisa dos tempos, o cliente de tudo. Perfil desconhecido cai no
 * {@link #DEFAULT} (a fusao nunca falha por causa da apresentacao). Erros de leitura ficam em {@link #problems()}
 * (conferidos no self-test).
 */
public final class FusionProfiles {
    private FusionProfiles() {}

    public static final String MANIFEST = "/assets/respectcraft/arcane_forge/fusion_profiles.json";
    public static final ResourceLocation DEFAULT = RespectCraft.id("arcane");

    private static Map<ResourceLocation, FusionProfile> loaded;
    private static final List<String> PROBLEMS = new ArrayList<>();

    public static synchronized Map<ResourceLocation, FusionProfile> all() {
        if (loaded == null) loaded = load();
        return loaded;
    }

    public static Collection<FusionProfile> values() { return all().values(); }

    /** Perfil pelo id; desconhecido = o padrao (ou o neutro, se nem o padrao existir). */
    public static FusionProfile get(ResourceLocation id) {
        FusionProfile p = id == null ? null : all().get(id);
        if (p != null) return p;
        p = all().get(DEFAULT);
        return p != null ? p : FusionProfile.neutral(DEFAULT);
    }

    public static boolean has(ResourceLocation id) { return all().containsKey(id); }

    public static synchronized List<String> problems() {
        all();
        return List.copyOf(PROBLEMS);
    }

    private static Map<ResourceLocation, FusionProfile> load() {
        Map<ResourceLocation, FusionProfile> out = new LinkedHashMap<>();
        try (InputStream in = FusionProfiles.class.getResourceAsStream(MANIFEST)) {
            if (in == null) {
                PROBLEMS.add("missing " + MANIFEST);
                return Collections.unmodifiableMap(out);
            }
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject profiles = root.getAsJsonObject("profiles");
            for (Map.Entry<String, JsonElement> e : profiles.entrySet()) {
                ResourceLocation id = ResourceLocation.tryParse(e.getKey());
                if (id == null) {
                    PROBLEMS.add("bad profile id " + e.getKey());
                    continue;
                }
                try {
                    JsonObject o = e.getValue().getAsJsonObject();
                    // "extends": parte de outro perfil ja lido (ordem do arquivo); sem ele, do neutro.
                    FusionProfile base = FusionProfile.neutral(id);
                    if (o.has("extends")) {
                        FusionProfile parent = out.get(ResourceLocation.parse(o.get("extends").getAsString()));
                        if (parent == null) throw new IllegalArgumentException("extends an unknown or later profile");
                        base = new FusionProfile(id, parent.family(), parent.beats(), parent.pattern(), parent.radius(), parent.height(),
                                parent.turns(), parent.primary(), parent.secondary(), parent.accent(), parent.sigil(), parent.rings(),
                                parent.beams(), parent.particle(), parent.particleAccent(), parent.density(), parent.flash(),
                                parent.intensity(), parent.sounds());
                    }
                    out.put(id, FusionProfile.parse(id, o, base));
                } catch (RuntimeException ex) {
                    PROBLEMS.add(id + ": " + ex.getMessage());
                }
            }
        } catch (Exception ex) {
            PROBLEMS.add("unreadable " + MANIFEST + ": " + ex);
        }
        if (!PROBLEMS.isEmpty()) RespectCraft.LOGGER.warn("Arcane Forge fusion profiles: {}", PROBLEMS);
        return Collections.unmodifiableMap(out);
    }
}
