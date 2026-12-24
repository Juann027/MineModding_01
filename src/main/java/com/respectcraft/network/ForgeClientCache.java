package com.respectcraft.network;

import java.util.Optional;
import net.minecraft.core.BlockPos;

/**
 * Cache do cliente da Arcane Forge (Etapa 4.18.2): ultimo estado, previa e resultado da bancada aberta. So exibicao;
 * limpo no logout e ao abrir outra bancada. O servidor recalcula tudo na confirmacao.
 */
public final class ForgeClientCache {
    private ForgeClientCache() {}

    private static ForgeNetworking.Status status;
    private static ForgeNetworking.Preview preview;
    private static ForgeNetworking.Result result;
    private static int version;

    public static synchronized void status(ForgeNetworking.Status s) { status = s; version++; }
    public static synchronized void preview(ForgeNetworking.Preview p) { preview = p; version++; }
    public static synchronized void result(ForgeNetworking.Result r) { result = r; version++; }

    /**
     * Etapa 4.18.3: cena de fusao recebida. Entregue ao tocador do cliente por um gancho registrado pelo lado do cliente
     * ({@code client.forge.FusionScenes}); no servidor dedicado o gancho nunca e registrado e o pacote nem chega.
     */
    private static java.util.function.Consumer<com.respectcraft.relic.forge.fusion.FusionScene> sceneSink = s -> { };

    public static synchronized void sceneSink(java.util.function.Consumer<com.respectcraft.relic.forge.fusion.FusionScene> sink) {
        sceneSink = sink;
    }

    public static void scene(ForgeNetworking.Scene s) {
        java.util.function.Consumer<com.respectcraft.relic.forge.fusion.FusionScene> sink;
        synchronized (ForgeClientCache.class) { sink = sceneSink; }
        sink.accept(s.scene());
    }

    public static synchronized Optional<ForgeNetworking.Status> status(BlockPos pos) {
        return status != null && status.pos().equals(pos) ? Optional.of(status) : Optional.empty();
    }

    public static synchronized Optional<ForgeNetworking.Preview> preview(BlockPos pos) {
        return preview != null && preview.pos().equals(pos) ? Optional.of(preview) : Optional.empty();
    }

    /** Resultado mais recente desta bancada (consumido pela tela uma vez). */
    public static synchronized Optional<ForgeNetworking.Result> takeResult(BlockPos pos) {
        if (result == null || !result.pos().equals(pos)) return Optional.empty();
        ForgeNetworking.Result r = result;
        result = null;
        return Optional.of(r);
    }

    public static synchronized void clearPreview() { preview = null; version++; }

    public static synchronized int version() { return version; }

    public static synchronized void clear() {
        status = null;
        preview = null;
        result = null;
        version++;
    }
}
