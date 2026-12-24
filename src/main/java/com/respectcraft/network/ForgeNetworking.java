package com.respectcraft.network;

import com.respectcraft.RespectCraft;
import com.respectcraft.network.RelicNetworking.RelicView;
import com.respectcraft.relic.forge.ForgeRecipe;
import com.respectcraft.relic.forge.ForgeService;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Pacotes da Arcane Forge (Etapa 4.18.2). O cliente so manda intencoes ({@link Request}: posicao da bancada, receita e
 * ids de copias do proprio acervo); o servidor responde com o estado da bancada ({@link Status}), a previa calculada por
 * ele ({@link Preview}, com a impressao que a confirmacao tem de devolver) e o resultado de cada acao ({@link Result}).
 * O acervo continua chegando pelos pacotes do Relic Framework. A animacao vai no pacote vanilla do block entity.
 */
public final class ForgeNetworking {
    private ForgeNetworking() {}

    /** Intencoes. Numeros na rede: novas acoes so no fim. */
    public static final int ACTION_REFRESH = 0, ACTION_PREVIEW = 1, ACTION_CONFIRM = 2, ACTION_CANCEL = 3;

    private static final StreamCodec<FriendlyByteBuf, List<UUID>> IDS = StreamCodec.of((buf, list) -> {
        buf.writeVarInt(list.size());
        for (UUID id : list) UUIDUtil.STREAM_CODEC.encode(buf, id);
    }, buf -> {
        int n = buf.readVarInt();
        if (n < 0 || n > ForgeRecipe.MAX_INPUTS) throw new IllegalArgumentException("too many forge inputs: " + n);
        List<UUID> out = new ArrayList<>(n);
        for (int k = 0; k < n; k++) out.add(UUIDUtil.STREAM_CODEC.decode(buf));
        return List.copyOf(out);
    });

    public record Request(BlockPos pos, int action, String recipe, List<UUID> inputs, long digest) implements CustomPacketPayload {
        public static final Type<Request> TYPE = new Type<>(RespectCraft.id("forge_request"));
        public static final StreamCodec<FriendlyByteBuf, Request> STREAM_CODEC = StreamCodec.of((buf, r) -> {
            buf.writeBlockPos(r.pos);
            buf.writeVarInt(r.action);
            buf.writeUtf(r.recipe, 256);
            IDS.encode(buf, r.inputs);
            buf.writeLong(r.digest);
        }, buf -> new Request(buf.readBlockPos(), buf.readVarInt(), buf.readUtf(256), IDS.decode(buf), buf.readLong()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** {@code status}: 0 = livre, 1 = este jogador opera, 2 = outro jogador opera, 3 = apresentando um commit. */
    public record Status(BlockPos pos, int status, int phase) implements CustomPacketPayload {
        public static final Type<Status> TYPE = new Type<>(RespectCraft.id("forge_status"));
        public static final StreamCodec<FriendlyByteBuf, Status> STREAM_CODEC = StreamCodec.of((buf, s) -> {
            buf.writeBlockPos(s.pos);
            buf.writeVarInt(s.status);
            buf.writeVarInt(s.phase);
        }, buf -> new Status(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /**
     * Previa do servidor. {@code refusal} = ordinal de {@code ForgePlanner.Refusal}; {@code input} = ingrediente que
     * recusou (-1 = geral); {@code detail} = ordinal de {@code RelicRequirement.Result}; {@code result} = copia resultante
     * como o painel a mostra (stats efetivos calculados pelo servidor).
     */
    public record Preview(BlockPos pos, String recipe, List<UUID> inputs, int refusal, int input, int detail, Optional<RelicView> result,
                          boolean newIdentity, List<UUID> consumed, List<UUID> retained, int xpGained, int levelBefore, int levelAfter,
                          long overflow, long digest) implements CustomPacketPayload {
        public static final Type<Preview> TYPE = new Type<>(RespectCraft.id("forge_preview"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Preview> STREAM_CODEC = StreamCodec.of((buf, p) -> {
            buf.writeBlockPos(p.pos);
            buf.writeUtf(p.recipe, 256);
            IDS.encode(buf, p.inputs);
            buf.writeVarInt(p.refusal);
            buf.writeVarInt(p.input + 1);
            buf.writeVarInt(p.detail);
            buf.writeBoolean(p.result.isPresent());
            p.result.ifPresent(v -> RelicView.CODEC.encode(buf, v));
            buf.writeBoolean(p.newIdentity);
            IDS.encode(buf, p.consumed);
            IDS.encode(buf, p.retained);
            buf.writeVarInt(p.xpGained);
            buf.writeVarInt(p.levelBefore);
            buf.writeVarInt(p.levelAfter);
            buf.writeVarLong(Math.max(0, p.overflow));
            buf.writeLong(p.digest);
        }, buf -> new Preview(buf.readBlockPos(), buf.readUtf(256), IDS.decode(buf), buf.readVarInt(), buf.readVarInt() - 1, buf.readVarInt(),
                buf.readBoolean() ? Optional.of(RelicView.CODEC.decode(buf)) : Optional.empty(), buf.readBoolean(), IDS.decode(buf),
                IDS.decode(buf), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarLong(), buf.readLong()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Result(BlockPos pos, boolean ok, Component message, Optional<UUID> result) implements CustomPacketPayload {
        public static final Type<Result> TYPE = new Type<>(RespectCraft.id("forge_result"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Result> STREAM_CODEC = StreamCodec.of((buf, r) -> {
            buf.writeBlockPos(r.pos);
            buf.writeBoolean(r.ok);
            ComponentSerialization.STREAM_CODEC.encode(buf, r.message);
            buf.writeBoolean(r.result.isPresent());
            r.result.ifPresent(id -> UUIDUtil.STREAM_CODEC.encode(buf, id));
        }, buf -> new Result(buf.readBlockPos(), buf.readBoolean(), ComponentSerialization.STREAM_CODEC.decode(buf),
                buf.readBoolean() ? Optional.of(UUIDUtil.STREAM_CODEC.decode(buf)) : Optional.empty()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /**
     * Etapa 4.18.3: cena de uma fusao ja aplicada, para quem acompanha o chunk da bancada. So apresentacao (o cliente
     * nunca decide nada com ela).
     */
    public record Scene(com.respectcraft.relic.forge.fusion.FusionScene scene) implements CustomPacketPayload {
        public static final Type<Scene> TYPE = new Type<>(RespectCraft.id("forge_scene"));
        public static final StreamCodec<FriendlyByteBuf, Scene> STREAM_CODEC = com.respectcraft.relic.forge.fusion.FusionScene.CODEC
                .map(Scene::new, Scene::scene);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("2");
        // Lambdas (nunca method reference) para o servidor dedicado nao carregar classes de cliente.
        registrar.playToClient(Status.TYPE, Status.STREAM_CODEC, (payload, context) -> ForgeClientCache.status(payload));
        registrar.playToClient(Preview.TYPE, Preview.STREAM_CODEC, (payload, context) -> ForgeClientCache.preview(payload));
        registrar.playToClient(Result.TYPE, Result.STREAM_CODEC, (payload, context) -> ForgeClientCache.result(payload));
        registrar.playToClient(Scene.TYPE, Scene.STREAM_CODEC, (payload, context) -> ForgeClientCache.scene(payload));
        registrar.playToServer(Request.TYPE, Request.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) ForgeService.handle(player, payload);
        });
    }
}
