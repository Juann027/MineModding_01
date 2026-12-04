package com.respectcraft.relic;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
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
 * Catalogo dos tipos de reliquia (Etapa 4.14), preenchido no construtor do mod nos DOIS lados (o cliente precisa das
 * definicoes para nome, dicas, menu e visual). Fonte principal: JSONs do jar em {@code data/<ns>/relics/}, listados em
 * {@code data/<ns>/relics/index.json} ({@code {"relics": ["dev/resonance_prism", ...]}}); reliquia nova = um JSON + uma
 * linha no indice, sem Java. Reliquias de codigo ou de addons: {@link #register} / {@link #bootstrapNamespace}.
 * Problemas de validacao ficam em {@link #problems()} (log, {@code /respectcraft relic validate} e {@code SelfTest}): uma
 * definicao invalida e recusada inteira, nunca carregada pela metade.
 *
 * <p>Ids das reliquias de desenvolvimento ({@code respectcraft:dev/...}) sao estaveis enquanto existirem copias delas.
 */
public final class Relics {
    public static final ResourceLocation RESONANCE_PRISM = RespectCraft.id("dev/resonance_prism");
    public static final ResourceLocation KINETIC_AEGIS = RespectCraft.id("dev/kinetic_aegis");
    public static final ResourceLocation STRIDE_BAND = RespectCraft.id("dev/stride_band");
    /** Pool so de desenvolvimento (nenhuma fonte de sobrevivencia usa). */
    public static final ResourceLocation DEV_POOL = RespectCraft.id("dev");

    private static final Map<ResourceLocation, RelicDefinition> REGISTRY = new LinkedHashMap<>();
    private static final List<String> PROBLEMS = new ArrayList<>();
    private static boolean bootstrapped;

    private Relics() {}

    public static synchronized void bootstrap() {
        if (bootstrapped) return;
        bootstrapped = true;
        bootstrapNamespace(RespectCraft.MOD_ID, Relics.class);
        RespectCraft.LOGGER.info("Relics: {} definitions loaded{}", REGISTRY.size(),
                PROBLEMS.isEmpty() ? "" : " (" + PROBLEMS.size() + " problems: " + PROBLEMS + ")");
    }

    /** Le o indice e as definicoes de um namespace a partir do jar da classe dada (addons chamam com a propria classe). */
    public static synchronized void bootstrapNamespace(String namespace, Class<?> anchor) {
        String base = "/data/" + namespace + "/relics/";
        JsonObject index = read(anchor, base + "index.json");
        if (index == null) {
            PROBLEMS.add(namespace + ": relics/index.json not found");
            return;
        }
        for (JsonElement e : index.getAsJsonArray("relics")) {
            String path = e.getAsString();
            ResourceLocation expected = ResourceLocation.fromNamespaceAndPath(namespace, path);
            JsonObject json = read(anchor, base + path + ".json");
            if (json == null) {
                PROBLEMS.add(expected + ": file relics/" + path + ".json not found");
                continue;
            }
            RelicDefinition.CODEC.parse(JsonOps.INSTANCE, json).resultOrPartial(msg -> PROBLEMS.add(expected + ": " + msg))
                    .ifPresent(def -> {
                        if (!def.id().equals(expected)) PROBLEMS.add(expected + ": 'id' is " + def.id() + " (must match the index path)");
                        else register(def);
                    });
        }
    }

    public static synchronized RelicDefinition register(RelicDefinition def) {
        String problem = def.problem();
        if (problem != null) {
            PROBLEMS.add(def.id() + ": " + problem);
            return def;
        }
        if (REGISTRY.putIfAbsent(def.id(), def) != null) PROBLEMS.add(def.id() + ": duplicate relic id");
        return def;
    }

    public static RelicDefinition get(ResourceLocation id) { return id == null ? null : REGISTRY.get(id); }

    public static Collection<RelicDefinition> all() { return Collections.unmodifiableCollection(REGISTRY.values()); }

    public static synchronized List<String> problems() { return List.copyOf(PROBLEMS); }

    private static JsonObject read(Class<?> anchor, String path) {
        try (InputStream in = anchor.getResourceAsStream(path)) {
            if (in == null) return null;
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            PROBLEMS.add(path + ": unreadable JSON (" + e.getMessage() + ")");
            return null;
        }
    }
}
