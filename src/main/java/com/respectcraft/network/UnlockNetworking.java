package com.respectcraft.network;

import com.respectcraft.RespectCraft;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Unlock sync (Stage 4.19), server to client, always for one player: the ids of the player's own grants. Sent at login,
 * respawn, dimension change, reload and when the grants change; never per tick. Read-only on the client
 * ({@link UnlockClientCache}); the server never trusts it.
 */
public final class UnlockNetworking {
    private UnlockNetworking() {}

    public static final int MAX_IDS = 2048;

    public record Sync(List<String> granted) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(RespectCraft.id("unlock_sync"));
        public static final StreamCodec<ByteBuf, Sync> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(256).apply(ByteBufCodecs.list(MAX_IDS)), Sync::granted, Sync::new);

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(Sync.TYPE, Sync.STREAM_CODEC, (payload, context) -> UnlockClientCache.set(payload.granted()));
    }

    public static void send(ServerPlayer player, List<String> granted) {
        PacketDistributor.sendToPlayer(player, new Sync(granted.size() > MAX_IDS ? granted.subList(0, MAX_IDS) : granted));
    }
}
