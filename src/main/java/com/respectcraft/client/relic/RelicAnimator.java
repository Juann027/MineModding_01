package com.respectcraft.client.relic;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.respectcraft.RespectCraft;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;

/**
 * Animacao de repouso das reliquias (Etapa 4.17), so no cliente: le o clip Bedrock/GeckoLib ({@code .animation.json}
 * do pacote) uma vez por recarga de recursos e aplica a pose num modelo do cache do GeckoLib SO durante o desenho
 * ({@link #pose} antes, {@link Applied#restore} depois), sem animatable nem controller. Tempo = relogio do cliente em
 * segundos + fase da copia: reequipar, abrir o menu ou trocar de slot nunca reiniciam o loop.
 *
 * <p>Suporta canais {@code rotation}/{@code position}/{@code scale} com keyframes numericos (tempo -> [x, y, z] ou
 * {@code {"post": [...]}}), interpolacao linear; molang e {@code catmullrom} nao sao suportados (o validador do pacote
 * avisa). Convencoes do GeckoLib 4.9.3: rotacao com X e Y invertidos, posicao com X invertido, somadas ao repouso.
 */
public final class RelicAnimator {
    private record Key(float t, float x, float y, float z) {}

    private record Channel(String bone, int kind, Key[] keys) {}

    /** Clip carregado: canais e duracao (s). */
    public record Clip(float length, boolean loop, List<Channel> channels) {}

    private static final Map<String, Optional<Clip>> CLIPS = new HashMap<>();
    private static final Map<GeoBone, float[]> REST = new WeakHashMap<>();

    private RelicAnimator() {}

    public static synchronized void clear() {
        CLIPS.clear();
        REST.clear();
    }

    public static synchronized Clip clip(ResourceLocation file, String name) {
        return CLIPS.computeIfAbsent(file + "#" + name, k -> Optional.ofNullable(load(file, name))).orElse(null);
    }

    private static Clip load(ResourceLocation file, String name) {
        var res = Minecraft.getInstance().getResourceManager().getResource(file);
        if (res.isEmpty()) {
            RespectCraft.LOGGER.warn("Relic animation {} not found", file);
            return null;
        }
        try (var reader = new InputStreamReader(res.get().open(), StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            JsonObject anim = root.getAsJsonObject("animations").getAsJsonObject(name);
            if (anim == null) {
                RespectCraft.LOGGER.warn("Relic animation {}: clip {} not found", file, name);
                return null;
            }
            float length = anim.has("animation_length") ? anim.get("animation_length").getAsFloat() : 0F;
            boolean loop = anim.has("loop") && anim.get("loop").isJsonPrimitive()
                    && (anim.get("loop").getAsJsonPrimitive().isBoolean() ? anim.get("loop").getAsBoolean() : true);
            List<Channel> channels = new ArrayList<>();
            JsonObject bones = anim.has("bones") ? anim.getAsJsonObject("bones") : new JsonObject();
            for (var bone : bones.entrySet()) {
                JsonObject b = bone.getValue().getAsJsonObject();
                String[] kinds = {"rotation", "position", "scale"};
                for (int k = 0; k < kinds.length; k++) {
                    if (!b.has(kinds[k])) continue;
                    Key[] keys = keys(b.get(kinds[k]), k == 2 ? 1F : 0F);
                    if (keys.length == 0) continue;
                    channels.add(new Channel(bone.getKey(), k, keys));
                    for (Key key : keys) length = Math.max(length, key.t());
                }
            }
            return new Clip(Math.max(0.05F, length), loop, List.copyOf(channels));
        } catch (Exception e) {
            RespectCraft.LOGGER.warn("Relic animation {}: unreadable ({})", file, e.toString());
            return null;
        }
    }

    private static Key[] keys(JsonElement e, float neutral) {
        List<Key> out = new ArrayList<>();
        if (e.isJsonArray() || e.isJsonPrimitive()) {
            float[] v = vec(e, neutral);
            if (v != null) out.add(new Key(0F, v[0], v[1], v[2]));
        } else if (e.isJsonObject()) {
            for (var entry : e.getAsJsonObject().entrySet()) {
                float t;
                try {
                    t = Float.parseFloat(entry.getKey());
                } catch (NumberFormatException ex) {
                    continue;
                }
                JsonElement val = entry.getValue();
                if (val.isJsonObject()) {
                    JsonObject o = val.getAsJsonObject();
                    val = o.has("post") ? o.get("post") : o.has("vector") ? o.get("vector") : o.get("pre");
                }
                float[] v = val == null ? null : vec(val, neutral);
                if (v != null) out.add(new Key(t, v[0], v[1], v[2]));
            }
        }
        out.sort((a, b) -> Float.compare(a.t(), b.t()));
        return out.toArray(Key[]::new);
    }

    private static float[] vec(JsonElement e, float neutral) {
        try {
            if (e.isJsonPrimitive()) {
                float f = e.getAsFloat();
                return new float[]{f, f, f};
            }
            var a = e.getAsJsonArray();
            return new float[]{a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
        } catch (Exception ex) {
            return null; // molang: nao suportado
        }
    }

    /** Pose aplicada a um modelo compartilhado: devolve o modelo ao repouso. */
    public static final class Applied {
        private final List<GeoBone> bones = new ArrayList<>();

        public void restore() {
            for (GeoBone b : bones) {
                float[] r = REST.get(b);
                if (r == null) continue;
                b.setRotX(r[0]);
                b.setRotY(r[1]);
                b.setRotZ(r[2]);
                b.setPosX(r[3]);
                b.setPosY(r[4]);
                b.setPosZ(r[5]);
                b.setScaleX(r[6]);
                b.setScaleY(r[7]);
                b.setScaleZ(r[8]);
            }
            bones.clear();
        }
    }

    private static final Applied SHARED = new Applied();

    /**
     * Aplica o clip no tempo {@code seconds} (thread de render). Sempre chame {@link Applied#restore} depois de
     * desenhar: o modelo e o mesmo para todas as copias.
     */
    public static synchronized Applied pose(BakedGeoModel model, Clip clip, double seconds) {
        Applied applied = SHARED;
        applied.bones.clear();
        if (clip == null) return applied;
        float t = clip.loop() ? (float) (seconds % clip.length()) : (float) Math.min(seconds, clip.length());
        for (Channel ch : clip.channels()) {
            GeoBone bone = model.getBone(ch.bone()).orElse(null);
            if (bone == null) continue;
            float[] rest = REST.computeIfAbsent(bone, b -> new float[]{b.getRotX(), b.getRotY(), b.getRotZ(),
                    b.getPosX(), b.getPosY(), b.getPosZ(), b.getScaleX(), b.getScaleY(), b.getScaleZ()});
            if (!applied.bones.contains(bone)) applied.bones.add(bone);
            float[] v = sample(ch.keys(), t);
            switch (ch.kind()) {
                case 0 -> {
                    bone.setRotX(rest[0] - (float) Math.toRadians(v[0]));
                    bone.setRotY(rest[1] - (float) Math.toRadians(v[1]));
                    bone.setRotZ(rest[2] + (float) Math.toRadians(v[2]));
                }
                case 1 -> {
                    bone.setPosX(rest[3] - v[0]);
                    bone.setPosY(rest[4] + v[1]);
                    bone.setPosZ(rest[5] + v[2]);
                }
                default -> {
                    bone.setScaleX(rest[6] * v[0]);
                    bone.setScaleY(rest[7] * v[1]);
                    bone.setScaleZ(rest[8] * v[2]);
                }
            }
        }
        return applied;
    }

    private static final float[] OUT = new float[3];

    private static float[] sample(Key[] keys, float t) {
        if (keys.length == 1 || t <= keys[0].t()) return set(keys[0]);
        for (int i = 1; i < keys.length; i++) {
            Key b = keys[i];
            if (t <= b.t()) {
                Key a = keys[i - 1];
                float span = b.t() - a.t();
                float k = span <= 1e-6F ? 1F : (t - a.t()) / span;
                OUT[0] = a.x() + (b.x() - a.x()) * k;
                OUT[1] = a.y() + (b.y() - a.y()) * k;
                OUT[2] = a.z() + (b.z() - a.z()) * k;
                return OUT;
            }
        }
        return set(keys[keys.length - 1]);
    }

    private static float[] set(Key k) {
        OUT[0] = k.x();
        OUT[1] = k.y();
        OUT[2] = k.z();
        return OUT;
    }
}
