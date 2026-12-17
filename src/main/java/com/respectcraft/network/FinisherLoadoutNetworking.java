package com.respectcraft.network;

import com.respectcraft.RespectCraft;
import com.respectcraft.finisher.loadout.FinisherLoadoutRules;
import com.respectcraft.finisher.loadout.FinisherLoadoutService;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Finisher Selection &amp; Loadout (roadmap item 4). Server to client: the player's own loadout ({@link Sync}: login,
 * respawn, change, refresh) and a Manual choice ({@link Offer}). Client to server: intentions only ({@link Request}:
 * mode, preset entry, clear, refresh; {@link Choice}: the answer to an offer). The server re-checks everything
 * ({@code FinisherLoadoutService}); the client never decides which finisher plays.
 */
public final class FinisherLoadoutNetworking {
    private FinisherLoadoutNetworking() {}

    public static final int ACTION_REFRESH = 0, ACTION_MODE = 1, ACTION_TOGGLE = 2, ACTION_CLEAR = 3;

    /** Status of one loadout-eligible finisher for this player (UI only). */
    public static final int STATUS_AVAILABLE = 0, STATUS_LOCKED = 1, STATUS_NEEDS_SKILL = 2, STATUS_NEEDS_ELEMENT = 3;

    private static final int MAX_ENTRIES = 256;

    public record Entry(String id, int status) {
        public static final StreamCodec<ByteBuf, Entry> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(256), Entry::id, ByteBufCodecs.VAR_INT, Entry::status, Entry::new);
    }

    public record Sync(int mode, List<String> preset, List<Entry> entries) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(RespectCraft.id("finisher_loadout_sync"));
        public static final StreamCodec<ByteBuf, Sync> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Sync::mode,
                ByteBufCodecs.stringUtf8(256).apply(ByteBufCodecs.list(16)), Sync::preset,
                Entry.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_ENTRIES)), Sync::entries,
                Sync::new);

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Request(int action, int mode, String id) implements CustomPacketPayload {
        public static final Type<Request> TYPE = new Type<>(RespectCraft.id("finisher_loadout_request"));
        public static final StreamCodec<ByteBuf, Request> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Request::action, ByteBufCodecs.VAR_INT, Request::mode,
                ByteBufCodecs.stringUtf8(256), Request::id, Request::new);

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Manual mode: the attacker picks one of {@code options} for {@code victim} within {@code ticks}. */
    public record Offer(int token, String victim, List<String> options, int ticks) implements CustomPacketPayload {
        public static final Type<Offer> TYPE = new Type<>(RespectCraft.id("finisher_choice_offer"));
        public static final StreamCodec<ByteBuf, Offer> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Offer::token, ByteBufCodecs.stringUtf8(64), Offer::victim,
                ByteBufCodecs.stringUtf8(256).apply(ByteBufCodecs.list(FinisherLoadoutRules.MAX_OPTIONS)), Offer::options,
                ByteBufCodecs.VAR_INT, Offer::ticks, Offer::new);

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** The answer to an {@link Offer}; an empty id cancels (no invite is sent). */
    public record Choice(int token, String id) implements CustomPacketPayload {
        public static final Type<Choice> TYPE = new Type<>(RespectCraft.id("finisher_choice"));
        public static final StreamCodec<ByteBuf, Choice> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Choice::token, ByteBufCodecs.stringUtf8(256), Choice::id, Choice::new);

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(Sync.TYPE, Sync.STREAM_CODEC, (payload, context) -> FinisherLoadoutClientCache.set(payload));
        // Lambda that calls the client class (side separation): only resolved on the client when an offer arrives.
        registrar.playToClient(Offer.TYPE, Offer.STREAM_CODEC,
                (payload, context) -> com.respectcraft.client.finisher.FinisherChoiceClient.offer(payload));
        registrar.playToServer(Request.TYPE, Request.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) FinisherLoadoutService.handle(player, payload);
        });
        registrar.playToServer(Choice.TYPE, Choice.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) FinisherLoadoutService.choice(player, payload);
        });
    }

    static List<Entry> cap(List<Entry> entries) { return entries.size() > MAX_ENTRIES ? entries.subList(0, MAX_ENTRIES) : entries; }

    public static Sync sync(int mode, List<String> preset, List<Entry> entries) { return new Sync(mode, preset, cap(entries)); }
}
