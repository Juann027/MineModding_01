package com.respectcraft.network;

import com.respectcraft.RespectCraft;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Dimension Rifter packets (Phase 1). Minimal and on demand: the client sends only an intent ({@link Request}); the server
 * answers with a filtered per-player {@link Snapshot} (on open and whenever something the screen shows changed) and a
 * {@link Result} for each finished action. The workstation animation travels in the vanilla block-entity update packet,
 * not here. Secret destinations are never in a snapshot until discovered; undiscovered signals carry a masked id.
 */
public final class RifterNetworking {
    private RifterNetworking() {}

    public static final int MAX_ARG = 64;

    /** Client intents. Numbers go over the network: new actions only at the end. */
    public static final int ACTION_REFRESH = 0, ACTION_TRAVEL = 1, ACTION_RETURN = 2, ACTION_SCAN = 3, ACTION_AUTHORIZE = 4,
            ACTION_FAVORITE = 5, ACTION_CANCEL = 6;

    public record Request(BlockPos pos, int action, String arg) implements CustomPacketPayload {
        public static final Type<Request> TYPE = new Type<>(RespectCraft.id("rifter_request"));
        public static final StreamCodec<FriendlyByteBuf, Request> STREAM_CODEC = StreamCodec.of((buf, r) -> {
            buf.writeBlockPos(r.pos);
            buf.writeVarInt(r.action);
            buf.writeUtf(r.arg, MAX_ARG);
        }, buf -> new Request(buf.readBlockPos(), buf.readVarInt(), buf.readUtf(MAX_ARG)));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Requirement line: state 0 = unmet, 1 = met, 2 = cannot be checked yet. */
    public record Req(Component text, int state) {}

    /** View flags. */
    public static final int F_DISCOVERED = 1, F_UNLOCKED = 2, F_VISITED = 4, F_FAVORITE = 8, F_SECRET = 16, F_DEV = 32,
            F_HERE = 64, F_MASKED = 128, F_PROCEDURAL = 256;

    /**
     * One journal/destination entry as this player may see it. Empty components mean "unknown" (never invented);
     * {@code stability}/{@code danger} are -1 when unknown. {@code availability} = ordinal of {@code RifterService.Availability}.
     */
    public record View(String id, int kind, int flags, Component name, Component description, String art, String sky,
                       String code, int availability, Component reason, List<Req> requirements, Component temperature,
                       Component gravity, Component atmosphere, Component summary, int stability, int danger, int visits,
                       long discoveredAt, String keyItem) {
        public boolean has(int flag) { return (flags & flag) != 0; }
    }

    /**
     * {@code status}: 0 = free, 1 = this player operates it, 2 = another player operates it. {@code stageTicks}: expected
     * length of the current session stage in ticks (from the server config), -1 when open-ended (chunk preparation).
     */
    public record Snapshot(BlockPos pos, Component current, Component returnLabel, boolean canReturn, int status, int session,
                           int stage, int stageTicks, String sessionDestination, boolean cooldown, int scans, List<View> entries)
            implements CustomPacketPayload {
        public static final Type<Snapshot> TYPE = new Type<>(RespectCraft.id("rifter_snapshot"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Snapshot> STREAM_CODEC = StreamCodec.of(Snapshot::write, Snapshot::read);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

        private static void comp(RegistryFriendlyByteBuf buf, Component c) { ComponentSerialization.STREAM_CODEC.encode(buf, c); }
        private static Component comp(RegistryFriendlyByteBuf buf) { return ComponentSerialization.STREAM_CODEC.decode(buf); }

        static void write(RegistryFriendlyByteBuf buf, Snapshot s) {
            buf.writeBlockPos(s.pos);
            comp(buf, s.current);
            comp(buf, s.returnLabel);
            buf.writeBoolean(s.canReturn);
            buf.writeVarInt(s.status);
            buf.writeVarInt(s.session);
            buf.writeVarInt(s.stage);
            buf.writeVarInt(s.stageTicks + 1);
            buf.writeUtf(s.sessionDestination, 256);
            buf.writeBoolean(s.cooldown);
            buf.writeVarInt(s.scans);
            buf.writeVarInt(s.entries.size());
            for (View v : s.entries) {
                buf.writeUtf(v.id, 256);
                buf.writeVarInt(v.kind);
                buf.writeVarInt(v.flags);
                comp(buf, v.name);
                comp(buf, v.description);
                buf.writeUtf(v.art, 128);
                buf.writeUtf(v.sky, 128);
                buf.writeUtf(v.code, 32);
                buf.writeVarInt(v.availability);
                comp(buf, v.reason);
                buf.writeVarInt(v.requirements.size());
                for (Req r : v.requirements) {
                    comp(buf, r.text);
                    buf.writeVarInt(r.state);
                }
                comp(buf, v.temperature);
                comp(buf, v.gravity);
                comp(buf, v.atmosphere);
                comp(buf, v.summary);
                buf.writeVarInt(v.stability + 1);
                buf.writeVarInt(v.danger + 1);
                buf.writeVarInt(v.visits);
                buf.writeLong(v.discoveredAt);
                buf.writeUtf(v.keyItem, 256);
            }
        }

        static Snapshot read(RegistryFriendlyByteBuf buf) {
            BlockPos pos = buf.readBlockPos();
            Component current = comp(buf), ret = comp(buf);
            boolean canReturn = buf.readBoolean();
            int status = buf.readVarInt(), session = buf.readVarInt(), stage = buf.readVarInt();
            int stageTicks = buf.readVarInt() - 1;
            String dest = buf.readUtf(256);
            boolean cooldown = buf.readBoolean();
            int scans = buf.readVarInt();
            int n = Math.min(buf.readVarInt(), 1024);
            List<View> entries = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                String id = buf.readUtf(256);
                int kind = buf.readVarInt(), flags = buf.readVarInt();
                Component name = comp(buf), desc = comp(buf);
                String art = buf.readUtf(128), sky = buf.readUtf(128), code = buf.readUtf(32);
                int availability = buf.readVarInt();
                Component reason = comp(buf);
                int rn = Math.min(buf.readVarInt(), 64);
                List<Req> reqs = new ArrayList<>(rn);
                for (int j = 0; j < rn; j++) reqs.add(new Req(comp(buf), buf.readVarInt()));
                Component temp = comp(buf), grav = comp(buf), atmo = comp(buf), summary = comp(buf);
                int stability = buf.readVarInt() - 1, danger = buf.readVarInt() - 1, visits = buf.readVarInt();
                long discovered = buf.readLong();
                String key = buf.readUtf(256);
                entries.add(new View(id, kind, flags, name, desc, art, sky, code, availability, reason, List.copyOf(reqs), temp,
                        grav, atmo, summary, stability, danger, visits, discovered, key));
            }
            return new Snapshot(pos, current, ret, canReturn, status, session, stage, stageTicks, dest, cooldown, scans, List.copyOf(entries));
        }
    }

    /** Result kinds (network numbers: new kinds only at the end). */
    public static final int RESULT_TRAVEL = 0, RESULT_SCAN = 1, RESULT_AUTHORIZE = 2, RESULT_RETURN = 3, RESULT_INFO = 4;

    public record Result(int kind, boolean ok, Component message, String destination) implements CustomPacketPayload {
        public static final Type<Result> TYPE = new Type<>(RespectCraft.id("rifter_result"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Result> STREAM_CODEC = StreamCodec.of((buf, r) -> {
            buf.writeVarInt(r.kind);
            buf.writeBoolean(r.ok);
            ComponentSerialization.STREAM_CODEC.encode(buf, r.message);
            buf.writeUtf(r.destination, 256);
        }, buf -> new Result(buf.readVarInt(), buf.readBoolean(), ComponentSerialization.STREAM_CODEC.decode(buf), buf.readUtf(256)));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(Request.TYPE, Request.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) com.respectcraft.rifter.RifterService.handle(player, payload);
        });
        // Server -> client handlers call the client cache through lambdas (the client class never loads on a server).
        registrar.playToClient(Snapshot.TYPE, Snapshot.STREAM_CODEC, (payload, context) -> RifterClientCache.accept(payload));
        registrar.playToClient(Result.TYPE, Result.STREAM_CODEC, (payload, context) -> RifterClientCache.accept(payload));
    }

    public static void send(ServerPlayer player, CustomPacketPayload payload) {
        PacketDistributor.sendToPlayer(player, payload);
    }
}
