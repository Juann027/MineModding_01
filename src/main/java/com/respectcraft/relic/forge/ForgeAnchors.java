package com.respectcraft.relic.forge;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * Ancoras de efeito da Arcane Forge para a cinematica futura (Etapa 4.18.3). <b>Configuraveis</b>:
 * {@code assets/respectcraft/arcane_forge/anchors.json} liga cada ancora a um osso vazio do modelo ({@code bone}) e da um
 * ponto de repouso em blocos ({@code offset}, a partir do centro do chao da metade de baixo, com a frente para o norte).
 * O modelo final do dono pode renomear/mover ossos editando so esse arquivo. O servidor usa so o ponto de repouso
 * ({@link #point}); pose animada, se for preciso, so no cliente. Nada aqui desenha ou dispara efeito nesta etapa.
 */
public final class ForgeAnchors {
    private ForgeAnchors() {}

    /** Ancoras exigidas (o self-test confere que o manifesto e o modelo placeholder tem todas). */
    public static final List<String> REQUIRED = List.of("fx_core", "fx_ingredient_origin", "fx_orbit_center", "fx_convergence",
            "fx_impact", "fx_result", "fx_ground_sigil");

    public static final String MANIFEST = "/assets/respectcraft/arcane_forge/anchors.json";

    public record Anchor(String name, String bone, double x, double y, double z) {}

    private static Map<String, Anchor> loaded;

    public static synchronized Map<String, Anchor> all() {
        if (loaded == null) loaded = load();
        return loaded;
    }

    public static Anchor get(String name) { return all().get(name); }

    /** Ponto de repouso da ancora relativo ao canto do bloco de baixo, girado pela frente da bancada (null = desconhecida). */
    public static Vec3 point(String name, Direction facing) {
        Anchor a = get(name);
        if (a == null) return null;
        double x = a.x(), z = a.z();
        double rx, rz;
        switch (facing) {
            case SOUTH -> { rx = -x; rz = -z; }
            case EAST -> { rx = -z; rz = x; }
            case WEST -> { rx = z; rz = -x; }
            default -> { rx = x; rz = z; }
        }
        return new Vec3(0.5 + rx, a.y(), 0.5 + rz);
    }

    private static Map<String, Anchor> load() {
        Map<String, Anchor> out = new LinkedHashMap<>();
        try (InputStream in = ForgeAnchors.class.getResourceAsStream(MANIFEST)) {
            if (in != null) {
                JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                JsonObject anchors = root.getAsJsonObject("anchors");
                for (Map.Entry<String, JsonElement> e : anchors.entrySet()) {
                    JsonObject o = e.getValue().getAsJsonObject();
                    var off = o.getAsJsonArray("offset");
                    out.put(e.getKey(), new Anchor(e.getKey(), o.has("bone") ? o.get("bone").getAsString() : e.getKey(),
                            off.get(0).getAsDouble(), off.get(1).getAsDouble(), off.get(2).getAsDouble()));
                }
            }
        } catch (Exception ex) {
            com.respectcraft.RespectCraft.LOGGER.warn("Arcane Forge anchors manifest unreadable: {}", ex.toString());
        }
        return java.util.Collections.unmodifiableMap(out);
    }
}
