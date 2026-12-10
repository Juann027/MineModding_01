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
 * linha no indice, sem Java. Pacotes de conteudo (Etapa 4.17): {@code "packs": ["experimental"]} no indice aponta
 * {@code data/<ns>/relics/packs/<pacote>.json} ({@code {"relics": [...]}}), ligado/desligado por
 * {@link RelicPackConfig}; o core nunca nomeia as reliquias de um pacote. Reliquias de codigo ou de addons: {@link #register} / {@link #bootstrapNamespace}.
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
    /** Pacotes de reliquias: id -> estado (Etapa 4.17). */
    private static final Map<String, Pack> PACKS = new LinkedHashMap<>();

    /** Um pacote de conteudo lido do indice ({@code "packs"}), ligado ou nao, com os ids que ele traz. */
    public record Pack(String id, String name, boolean enabled, List<ResourceLocation> relics) {}
    private static boolean bootstrapped;

    private Relics() {}

    public static synchronized void bootstrap() {
        if (bootstrapped) return;
        bootstrapped = true;
        bootstrapNamespace(RespectCraft.MOD_ID, Relics.class);
        RespectCraft.LOGGER.info("Relics: {} definitions loaded, {} packs{}", REGISTRY.size(), PACKS.size(),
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
        if (index.has("relics")) for (JsonElement e : index.getAsJsonArray("relics")) loadOne(namespace, anchor, base, e.getAsString(), "");
        if (index.has("packs")) for (JsonElement p : index.getAsJsonArray("packs")) {
            String packPath = p.getAsString();
            JsonObject pack = read(anchor, base + "packs/" + packPath + ".json");
            String packId = namespace + ":" + packPath;
            if (pack == null) {
                PROBLEMS.add(packId + ": relic pack file relics/packs/" + packPath + ".json not found");
                continue;
            }
            List<ResourceLocation> ids = new ArrayList<>();
            for (JsonElement e : pack.getAsJsonArray("relics")) ids.add(ResourceLocation.fromNamespaceAndPath(namespace, e.getAsString()));
            boolean on = RelicPackConfig.enabled(packId);
            PACKS.put(packId, new Pack(packId, pack.has("name") ? pack.get("name").getAsString() : packId, on, List.copyOf(ids)));
            if (!on) {
                RespectCraft.LOGGER.info("Relics: pack {} disabled by config ({} relics left out; saved copies are kept)", packId, ids.size());
                continue;
            }
            for (JsonElement e : pack.getAsJsonArray("relics")) loadOne(namespace, anchor, base, e.getAsString(), packId);
        }
    }

    private static void loadOne(String namespace, Class<?> anchor, String base, String path, String packId) {
        ResourceLocation expected = ResourceLocation.fromNamespaceAndPath(namespace, path);
        JsonObject json = read(anchor, base + path + ".json");
        if (json == null) {
            PROBLEMS.add(expected + ": file relics/" + path + ".json not found");
            return;
        }
        RelicDefinition.CODEC.parse(JsonOps.INSTANCE, json).resultOrPartial(msg -> PROBLEMS.add(expected + ": " + msg))
                .ifPresent(def -> {
                    if (!def.id().equals(expected)) PROBLEMS.add(expected + ": 'id' is " + def.id() + " (must match the index path)");
                    else register(def.withDesign(new RelicDefinition.Design(def.design().status(), packId)));
                });
    }

    /** Pacotes conhecidos (ligados e desligados), na ordem do indice. */
    public static synchronized List<Pack> packs() { return List.copyOf(PACKS.values()); }

    /** Pacote que listava este id, mesmo desligado (para explicar uma copia sem definicao). */
    public static synchronized Pack packOf(ResourceLocation relic) {
        for (Pack p : PACKS.values()) if (p.relics().contains(relic)) return p;
        return null;
    }

    /** Definicoes de um pacote ligado. */
    public static List<RelicDefinition> inPack(String packId) {
        List<RelicDefinition> out = new ArrayList<>();
        for (RelicDefinition d : REGISTRY.values()) if (d.design().pack().equals(packId)) out.add(d);
        return out;
    }

    public static synchronized RelicDefinition register(RelicDefinition def) {
        String problem = def.problem();
        if (problem != null) {
            PROBLEMS.add(def.id() + ": " + problem);
            return def;
        }
        if (REGISTRY.putIfAbsent(def.id(), def) != null) PROBLEMS.add(def.id() + ": duplicate relic id");
        else RelicScaling.register(def); // Etapa 4.18.1: escala canonica (dono RELIC no ScalingRegistry)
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
