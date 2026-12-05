package com.respectcraft.client.anomalous;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.respectcraft.RespectCraft;
import com.respectcraft.anomalous.AnomalousPaint;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.neoforged.neoforge.event.AddPackFindersEvent;

/**
 * Texturas Anomalous (Etapa 4.15.6) geradas no cliente, na hora, a partir da instalacao do proprio jogador. O jar
 * publico nao leva nenhum PNG da Mojang: leva so o {@code asset-manifest.json} do dono (destino, origem, operacao).
 * Este pacote embutido (obrigatorio, no fundo da pilha: pacotes do jogador continuam podendo trocar as texturas)
 * responde por cada {@code respectcraft:textures/...anomalous_*.png} do manifesto: le a origem no Programmer Art da
 * instalacao (pacote embutido {@code programmer_art}, sem ativa-lo), senao no vanilla, aplica
 * {@link AnomalousPaint} (ajuste do gerador + 10% de dessaturacao, uma vez so) e devolve o PNG; o {@code .mcmeta} da
 * origem (agua animada) vai junto. Nada e gravado em disco; o Programmer Art nunca e ligado para o jogo todo.
 *
 * <p>Alguns destinos tambem sao servidos num segundo caminho que o vanilla espera (placa: o material da
 * {@code WoodType} {@code respectcraft:anomalous_oak} e {@code entity/signs/anomalous_oak}).
 */
public final class AnomalousTexturePack implements PackResources {
    public static final String ID = "respectcraft_anomalous_textures";
    static final String MANIFEST = "/assets/respectcraft/anomalous/asset-manifest.json";
    private static final String GRASS_OVERLAY = "textures/block/grass_block_side_overlay.png";
    /** destino servido -> destino do manifesto. */
    static final Map<String, String> ALIASES = Map.of(
            "textures/entity/signs/anomalous_oak.png", "textures/entity/time_warp/signs/anomalous_oak_sign.png");

    record Entry(String source, AnomalousPaint.Op op) {}

    private static volatile Map<String, Entry> entries;
    private static final Map<String, byte[]> CACHE = new ConcurrentHashMap<>();
    /** Marca de "nao existe" no cache (ex.: textura sem .mcmeta). */
    private static final byte[] NONE = new byte[0];
    private static boolean warnedMissing;

    private final PackLocationInfo location;
    @Nullable private PackResources programmerArt;
    private boolean programmerArtTried;

    AnomalousTexturePack(PackLocationInfo location) {
        this.location = location;
    }

    /** Liga o pacote na lista do cliente (barramento do mod). */
    public static void onAddPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) return;
        PackLocationInfo info = new PackLocationInfo(ID, Component.translatable("pack.respectcraft.anomalous_textures"),
                PackSource.BUILT_IN, Optional.empty());
        Pack.ResourcesSupplier supplier = new Pack.ResourcesSupplier() {
            @Override
            public PackResources openPrimary(PackLocationInfo loc) { return new AnomalousTexturePack(loc); }

            @Override
            public PackResources openFull(PackLocationInfo loc, Pack.Metadata metadata) { return new AnomalousTexturePack(loc); }
        };
        Pack pack = Pack.readMetaAndCreate(info, supplier, PackType.CLIENT_RESOURCES,
                new PackSelectionConfig(true, Pack.Position.BOTTOM, true));
        if (pack != null) event.addRepositorySource(consumer -> consumer.accept(pack));
    }

    /** Destinos do manifesto (sem a barra inicial: {@code textures/block/time_warp/anomalous_dirt.png}). */
    static Map<String, Entry> entries() {
        Map<String, Entry> e = entries;
        if (e != null) return e;
        synchronized (AnomalousTexturePack.class) {
            if (entries != null) return entries;
            Map<String, Entry> map = new LinkedHashMap<>();
            try (InputStream in = AnomalousTexturePack.class.getResourceAsStream(MANIFEST)) {
                if (in == null) throw new IOException("missing " + MANIFEST);
                JsonArray all = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonArray();
                for (JsonElement el : all) {
                    JsonObject o = el.getAsJsonObject();
                    String texture = o.get("texture").getAsString().replaceFirst("^assets/respectcraft/", "");
                    String source = o.get("source").getAsString().replaceFirst("^assets/minecraft/", "");
                    map.put(texture, new Entry(source, AnomalousPaint.Op.byId(o.get("operation").getAsString())));
                }
            } catch (IOException | RuntimeException ex) {
                RespectCraft.LOGGER.error("RespectCraft: Anomalous texture manifest unreadable", ex);
            }
            // Extra fora do manifesto: o barco Anomalous precisa da textura de entidade (mesma receita: copia + filtro).
            map.put("textures/entity/boat/anomalous_oak.png", new Entry("textures/entity/boat/oak.png", AnomalousPaint.Op.COPY));
            for (Map.Entry<String, String> alias : ALIASES.entrySet()) {
                Entry target = map.get(alias.getValue());
                if (target != null) map.put(alias.getKey(), target);
            }
            entries = Map.copyOf(map);
            return entries;
        }
    }

    // ------------------------------------------------------------------------------------------------ origem

    @Nullable
    private synchronized PackResources programmerArt() {
        if (!programmerArtTried) {
            programmerArtTried = true;
            Pack pack = Minecraft.getInstance().getResourcePackRepository().getPack("programmer_art");
            if (pack != null) {
                try {
                    programmerArt = pack.open();
                } catch (RuntimeException ex) {
                    RespectCraft.LOGGER.warn("RespectCraft: Programmer Art unavailable, Anomalous textures fall back to vanilla", ex);
                }
            } else {
                RespectCraft.LOGGER.warn("RespectCraft: Programmer Art not in this installation, Anomalous textures fall back to vanilla");
            }
        }
        return programmerArt;
    }

    /** Programmer Art primeiro (como o script), senao o vanilla da instalacao. */
    @Nullable
    private byte[] readSource(String path) throws IOException {
        ResourceLocation rl = ResourceLocation.withDefaultNamespace(path);
        PackResources pa = programmerArt();
        IoSupplier<InputStream> s = pa == null ? null : pa.getResource(PackType.CLIENT_RESOURCES, rl);
        if (s == null) s = Minecraft.getInstance().getVanillaPackResources().getResource(PackType.CLIENT_RESOURCES, rl);
        if (s == null) return null;
        try (InputStream in = s.get()) {
            return in.readAllBytes();
        }
    }

    private static int[] argb(NativeImage img) {
        int w = img.getWidth(), h = img.getHeight();
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int abgr = img.getPixelRGBA(x, y);
                px[y * w + x] = (abgr & 0xFF00FF00) | ((abgr & 0xFF) << 16) | ((abgr >> 16) & 0xFF);
            }
        }
        return px;
    }

    private static void write(NativeImage img, int[] px) {
        int w = img.getWidth();
        for (int i = 0; i < px.length; i++) {
            int argb = px[i];
            img.setPixelRGBA(i % w, i / w, (argb & 0xFF00FF00) | ((argb & 0xFF) << 16) | ((argb >> 16) & 0xFF));
        }
    }

    @Nullable
    private byte[] generate(String target) throws IOException {
        byte[] cached = CACHE.get(target);
        if (cached != null) return cached == NONE ? null : cached;
        boolean meta = target.endsWith(".mcmeta");
        String png = meta ? target.substring(0, target.length() - ".mcmeta".length()) : target;
        Entry e = entries().get(png);
        if (e == null) return null;
        byte[] out;
        if (meta) {
            out = readSource(e.source() + ".mcmeta");
        } else {
            byte[] src = readSource(e.source());
            if (src == null) {
                if (!warnedMissing) {
                    warnedMissing = true;
                    RespectCraft.LOGGER.warn("RespectCraft: Anomalous texture source {} missing from this installation", e.source());
                }
                return null;
            }
            try (NativeImage img = NativeImage.read(new ByteArrayInputStream(src))) {
                int[] overlay = null;
                if (e.op() == AnomalousPaint.Op.GRASS_SIDE_COMPOSITE) {
                    byte[] ov = readSource(GRASS_OVERLAY);
                    if (ov == null) return null;
                    try (NativeImage o = NativeImage.read(new ByteArrayInputStream(ov))) {
                        overlay = argb(o);
                    }
                }
                write(img, AnomalousPaint.build(argb(img), img.getWidth(), e.op(), overlay));
                out = img.asByteArray();
            }
        }
        CACHE.put(target, out == null ? NONE : out);
        return out;
    }

    private static boolean serves(String path) {
        String png = path.endsWith(".mcmeta") ? path.substring(0, path.length() - ".mcmeta".length()) : path;
        return entries().containsKey(png);
    }

    private IoSupplier<InputStream> supplier(String path) {
        return () -> {
            byte[] b = generate(path);
            if (b == null) throw new IOException("Anomalous texture unavailable: " + path);
            return new ByteArrayInputStream(b);
        };
    }

    // ------------------------------------------------------------------------------------------------ PackResources

    @Nullable
    @Override
    public IoSupplier<InputStream> getRootResource(String... elements) {
        return null;
    }

    @Nullable
    @Override
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
        if (type != PackType.CLIENT_RESOURCES || !RespectCraft.MOD_ID.equals(location.getNamespace())) return null;
        String path = location.getPath();
        if (!serves(path)) return null;
        try {
            if (generate(path) == null) return null;
        } catch (IOException ex) {
            RespectCraft.LOGGER.warn("RespectCraft: Anomalous texture {} failed", path, ex);
            return null;
        }
        return supplier(path);
    }

    @Override
    public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
        if (type != PackType.CLIENT_RESOURCES || !RespectCraft.MOD_ID.equals(namespace)) return;
        String prefix = path.endsWith("/") ? path : path + "/";
        for (String target : entries().keySet()) {
            if (!target.startsWith(prefix)) continue;
            IoSupplier<InputStream> s = getResource(type, RespectCraft.id(target));
            if (s != null) output.accept(RespectCraft.id(target), s);
            IoSupplier<InputStream> m = getResource(type, RespectCraft.id(target + ".mcmeta"));
            if (m != null) output.accept(RespectCraft.id(target + ".mcmeta"), m);
        }
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return type == PackType.CLIENT_RESOURCES ? Set.of(RespectCraft.MOD_ID) : Set.of();
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T> T getMetadataSection(MetadataSectionSerializer<T> deserializer) {
        if (deserializer == PackMetadataSection.TYPE) {
            return (T) new PackMetadataSection(Component.translatable("pack.respectcraft.anomalous_textures.description"),
                    SharedConstants.getCurrentVersion().getPackVersion(PackType.CLIENT_RESOURCES), Optional.empty());
        }
        return null;
    }

    @Override
    public PackLocationInfo location() {
        return location;
    }

    @Override
    public boolean isHidden() {
        return true;
    }

    @Override
    public synchronized void close() {
        if (programmerArt != null) programmerArt.close();
        programmerArt = null;
        programmerArtTried = false;
    }
}
