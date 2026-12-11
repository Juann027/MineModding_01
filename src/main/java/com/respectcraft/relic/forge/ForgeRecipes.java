package com.respectcraft.relic.forge;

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
 * Catalogo de receitas da Arcane Forge (Etapa 4.18.2). Lido do jar nos dois lados ({@code data/<ns>/arcane_forge/index.json}
 * + um arquivo por receita), como {@code Relics}: o cliente filtra candidatos e escreve os requisitos sem pacote extra; o
 * servidor confere tudo de novo. Addons: {@link #bootstrapNamespace} com a propria classe ou {@link #register}.
 * Receita com ingrediente/resultado de definicao desconhecida (pacote desligado) continua no catalogo; o plano a recusa.
 */
public final class ForgeRecipes {
    private ForgeRecipes() {}

    private static final Map<ResourceLocation, ForgeRecipe> REGISTRY = new LinkedHashMap<>();
    private static final List<String> PROBLEMS = new ArrayList<>();
    private static boolean bootstrapped;

    public static synchronized void bootstrap() {
        if (bootstrapped) return;
        bootstrapped = true;
        bootstrapNamespace(RespectCraft.MOD_ID, ForgeRecipes.class);
        RespectCraft.LOGGER.info("Arcane Forge: {} recipes loaded{}", REGISTRY.size(),
                PROBLEMS.isEmpty() ? "" : " (" + PROBLEMS.size() + " problems: " + PROBLEMS + ")");
    }

    public static synchronized void bootstrapNamespace(String namespace, Class<?> anchor) {
        String base = "/data/" + namespace + "/arcane_forge/";
        JsonObject index = read(anchor, base + "index.json");
        if (index == null) {
            PROBLEMS.add(namespace + ": arcane_forge/index.json not found");
            return;
        }
        if (!index.has("recipes")) return;
        for (JsonElement e : index.getAsJsonArray("recipes")) {
            String path = e.getAsString();
            ResourceLocation expected = ResourceLocation.fromNamespaceAndPath(namespace, path);
            JsonObject json = read(anchor, base + path + ".json");
            if (json == null) {
                PROBLEMS.add(expected + ": file arcane_forge/" + path + ".json not found");
                continue;
            }
            ForgeRecipe.CODEC.parse(JsonOps.INSTANCE, json).resultOrPartial(msg -> PROBLEMS.add(expected + ": " + msg)).ifPresent(r -> {
                if (!r.id().equals(expected)) PROBLEMS.add(expected + ": 'id' is " + r.id() + " (must match the index path)");
                else register(r);
            });
        }
    }

    public static synchronized ForgeRecipe register(ForgeRecipe recipe) {
        String problem = recipe.problem();
        if (problem != null) throw new IllegalArgumentException(recipe.id() + ": " + problem);
        REGISTRY.put(recipe.id(), recipe);
        return recipe;
    }

    public static synchronized ForgeRecipe get(ResourceLocation id) { return id == null ? null : REGISTRY.get(id); }

    public static synchronized Collection<ForgeRecipe> all() { return Collections.unmodifiableCollection(new ArrayList<>(REGISTRY.values())); }

    public static synchronized List<String> problems() { return List.copyOf(PROBLEMS); }

    private static JsonObject read(Class<?> anchor, String path) {
        try (InputStream in = anchor.getResourceAsStream(path)) {
            if (in == null) return null;
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception ex) {
            PROBLEMS.add(path + ": " + ex.getMessage());
            return null;
        }
    }
}
