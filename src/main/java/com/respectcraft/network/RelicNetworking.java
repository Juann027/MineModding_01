package com.respectcraft.network;

import com.respectcraft.RespectCraft;
import com.respectcraft.relic.RelicInstance;
import com.respectcraft.relic.RelicRules;
import com.respectcraft.relic.RelicService;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Pacotes das reliquias (Etapa 4.14). O dono recebe o acervo inteiro so quando ele muda (login, respawn, troca de
 * dimensao, acao, gasto de recarga) — nunca a cada tick; os outros jogadores recebem so o estado PUBLICO do que esta
 * equipado e visivel (tipo, semente cosmetica, qualidade) e pulsos de ativacao. Valores de jogo vem calculados do
 * servidor; o cliente so exibe e manda intencoes.
 */
public final class RelicNetworking {
    private RelicNetworking() {}

    /** Camadas do valor efetivo de um stat (calculadas no servidor): valor depois de cada camada, e o total limitado. */
    public record StatView(String id, float intrinsic, float progression, float scaling, float conditional, float synergy,
                           float total, boolean clamped, float next) {
        /** Etapa 4.18.1: {@code next} = total previsto no nivel seguinte (mesma formula do servidor), NaN = sem previsao. */
        public StatView(String id, float intrinsic, float progression, float scaling, float conditional, float synergy, float total, boolean clamped) {
            this(id, intrinsic, progression, scaling, conditional, synergy, total, clamped, Float.NaN);
        }
        public boolean hasNext() { return Float.isFinite(next); }

        static final StreamCodec<ByteBuf, StatView> CODEC = StreamCodec.of((raw, s) -> {
            FriendlyByteBuf b = new FriendlyByteBuf(raw);
            b.writeUtf(s.id(), 64);
            b.writeFloat(s.intrinsic()); b.writeFloat(s.progression()); b.writeFloat(s.scaling());
            b.writeFloat(s.conditional()); b.writeFloat(s.synergy()); b.writeFloat(s.total());
            b.writeBoolean(s.clamped());
            b.writeFloat(s.next());
        }, raw -> {
            FriendlyByteBuf b = new FriendlyByteBuf(raw);
            return new StatView(b.readUtf(64), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(),
                    b.readFloat(), b.readBoolean(), b.readFloat());
        });
    }

    /**
     * Estado de uma habilidade: liberada, condicoes, recarga (fim em ticks do relogio de jogo), cargas, modo e alternavel.
     */
    public record AbilityView(String id, boolean unlocked, boolean conditionsMet, long cooldownUntil, int charges, int maxCharges,
                              int mode, boolean toggled, int lock) {
        /** Etapa 4.18.1: {@code lock} = ordinal de {@code RelicUnlock.Status} (0 = liberada), avaliado no servidor. */
        public com.respectcraft.relic.RelicUnlock.Status lockStatus() {
            var all = com.respectcraft.relic.RelicUnlock.Status.values();
            return lock >= 0 && lock < all.length ? all[lock] : com.respectcraft.relic.RelicUnlock.Status.LEVEL;
        }

        static final StreamCodec<ByteBuf, AbilityView> CODEC = StreamCodec.of((raw, a) -> {
            FriendlyByteBuf b = new FriendlyByteBuf(raw);
            b.writeUtf(a.id(), 64);
            b.writeBoolean(a.unlocked()); b.writeBoolean(a.conditionsMet());
            b.writeVarLong(Math.max(0, a.cooldownUntil()));
            b.writeVarInt(a.charges()); b.writeVarInt(a.maxCharges()); b.writeVarInt(a.mode());
            b.writeBoolean(a.toggled());
            b.writeVarInt(a.lock());
        }, raw -> {
            FriendlyByteBuf b = new FriendlyByteBuf(raw);
            return new AbilityView(b.readUtf(64), b.readBoolean(), b.readBoolean(), b.readVarLong(), b.readVarInt(), b.readVarInt(),
                    b.readVarInt(), b.readBoolean(), b.readVarInt());
        });
    }

    /**
     * Uma copia como o dono a ve: dados gravados + qualidade, nivel e valores efetivos do servidor. {@code levelXp}/
     * {@code nextLevelXp} = XP TOTAL para chegar ao nivel atual/seguinte (a XP da copia esta em {@code instance.xp()}).
     * Etapa 4.18.1: {@code maxLevel} (0 = sem progresso), {@code gateLevel} (nivel do portao fechado que segura a barra,
     * 0 = nenhum), {@code visualStage} (-1 = base) e {@code specChecks} ({@code RelicSpecializationDef.Check} por caminho,
     * na ordem da definicao).
     */
    public record RelicView(RelicInstance instance, boolean known, float quality, int level, int levelXp, int nextLevelXp,
                            List<StatView> stats, List<AbilityView> abilities, int maxLevel, int gateLevel, int visualStage,
                            List<Integer> specChecks) {
        public RelicView(RelicInstance instance, boolean known, float quality, int level, int levelXp, int nextLevelXp,
                         List<StatView> stats, List<AbilityView> abilities) {
            this(instance, known, quality, level, levelXp, nextLevelXp, stats, abilities, 0, 0, -1, List.of());
        }

        public com.respectcraft.relic.RelicSpecializationDef.Check specCheck(int index) {
            var all = com.respectcraft.relic.RelicSpecializationDef.Check.values();
            int o = index >= 0 && index < specChecks.size() ? specChecks.get(index) : 1;
            return o >= 0 && o < all.length ? all[o] : com.respectcraft.relic.RelicSpecializationDef.Check.UNKNOWN;
        }

        static final StreamCodec<ByteBuf, RelicView> CODEC = StreamCodec.of((raw, v) -> {
            RelicInstance.STREAM_CODEC.encode(raw, v.instance());
            FriendlyByteBuf b = new FriendlyByteBuf(raw);
            b.writeBoolean(v.known()); b.writeFloat(v.quality()); b.writeVarInt(v.level());
            b.writeVarInt(v.levelXp()); b.writeVarInt(v.nextLevelXp());
            b.writeVarInt(v.stats().size());
            for (StatView s : v.stats()) StatView.CODEC.encode(raw, s);
            b.writeVarInt(v.abilities().size());
            for (AbilityView a : v.abilities()) AbilityView.CODEC.encode(raw, a);
            b.writeVarInt(v.maxLevel()); b.writeVarInt(v.gateLevel()); b.writeVarInt(v.visualStage() + 1);
            b.writeVarInt(v.specChecks().size());
            for (int c : v.specChecks()) b.writeByte(c);
        }, raw -> {
            RelicInstance inst = RelicInstance.STREAM_CODEC.decode(raw);
            FriendlyByteBuf b = new FriendlyByteBuf(raw);
            boolean known = b.readBoolean();
            float q = b.readFloat();
            int level = b.readVarInt(), lx = b.readVarInt(), nx = b.readVarInt();
            int n = Math.min(64, b.readVarInt());
            List<StatView> stats = new ArrayList<>(n);
            for (int k = 0; k < n; k++) stats.add(StatView.CODEC.decode(raw));
            int m = Math.min(32, b.readVarInt());
            List<AbilityView> abilities = new ArrayList<>(m);
            for (int k = 0; k < m; k++) abilities.add(AbilityView.CODEC.decode(raw));
            int maxLevel = b.readVarInt(), gate = b.readVarInt(), stage = b.readVarInt() - 1;
            int c = Math.min(com.respectcraft.relic.RelicSpecializationDef.MAX_PATHS, b.readVarInt());
            List<Integer> checks = new ArrayList<>(c);
            for (int k = 0; k < c; k++) checks.add((int) b.readByte());
            return new RelicView(inst, known, q, level, lx, nx, stats, abilities, maxLevel, gate, stage, checks);
        });

        public StatView stat(String id) {
            for (StatView s : stats) if (s.id().equals(id)) return s;
            return null;
        }

        public AbilityView ability(String id) {
            for (AbilityView a : abilities) if (a.id().equals(id)) return a;
            return null;
        }
    }

    /**
     * Servidor -> dono (Etapa 4.18.1.1): so os oito encaixes, sempre o estado ATUAL completo deles (nunca um delta sobre
     * um estado anterior: chega em ordem depois de qualquer {@link LoadoutSync} e substitui so a parte equipada). Usado
     * quando so a XP/nivel de copias equipadas mudou (fontes de XP de combate, ativacao): a XP nunca vai para copias
     * guardadas, entao o cofre (ate 270 copias) nao precisa ir junto a cada golpe.
     */
    public record EquippedSync(List<Optional<RelicView>> equipped) implements CustomPacketPayload {
        public static final Type<EquippedSync> TYPE = new Type<>(RespectCraft.id("relic_equipped"));
        public static final StreamCodec<RegistryFriendlyByteBuf, EquippedSync> STREAM_CODEC = StreamCodec.of((b, p) -> {
            for (int k = 0; k < RelicRules.EQUIP_SLOTS; k++) {
                Optional<RelicView> v = k < p.equipped().size() ? p.equipped().get(k) : Optional.empty();
                b.writeBoolean(v.isPresent());
                v.ifPresent(view -> RelicView.CODEC.encode(b, view));
            }
        }, b -> {
            List<Optional<RelicView>> equipped = new ArrayList<>(RelicRules.EQUIP_SLOTS);
            for (int k = 0; k < RelicRules.EQUIP_SLOTS; k++) equipped.add(b.readBoolean() ? Optional.of(RelicView.CODEC.decode(b)) : Optional.empty());
            return new EquippedSync(equipped);
        });
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /**
     * Servidor -> dono: acervo e equipamento (so quando mudam). Etapa 4.18.0: oito encaixes (0..2 primarios, 3..7
     * secundarios), a fila pendente (acervo cheio), a visibilidade escolhida e o modo de conflito de ancora.
     */
    public record LoadoutSync(List<RelicView> storage, List<Optional<RelicView>> equipped, int hiddenMask, int capacity,
                              List<RelicView> pending, int visibility, int conflict) implements CustomPacketPayload {
        public static final Type<LoadoutSync> TYPE = new Type<>(RespectCraft.id("relic_loadout"));
        public static final StreamCodec<RegistryFriendlyByteBuf, LoadoutSync> STREAM_CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.storage().size());
            for (RelicView v : p.storage()) RelicView.CODEC.encode(b, v);
            for (int k = 0; k < RelicRules.EQUIP_SLOTS; k++) {
                Optional<RelicView> v = k < p.equipped().size() ? p.equipped().get(k) : Optional.empty();
                b.writeBoolean(v.isPresent());
                v.ifPresent(view -> RelicView.CODEC.encode(b, view));
            }
            b.writeVarInt(p.hiddenMask());
            b.writeVarInt(p.capacity());
            b.writeVarInt(p.pending().size());
            for (RelicView v : p.pending()) RelicView.CODEC.encode(b, v);
            b.writeVarInt(p.visibility());
            b.writeVarInt(p.conflict());
        }, b -> {
            int n = Math.min(MAX_LIST, b.readVarInt());
            List<RelicView> storage = new ArrayList<>(n);
            for (int k = 0; k < n; k++) storage.add(RelicView.CODEC.decode(b));
            List<Optional<RelicView>> equipped = new ArrayList<>(RelicRules.EQUIP_SLOTS);
            for (int k = 0; k < RelicRules.EQUIP_SLOTS; k++) equipped.add(b.readBoolean() ? Optional.of(RelicView.CODEC.decode(b)) : Optional.empty());
            int hidden = b.readVarInt(), capacity = b.readVarInt();
            int m = Math.min(MAX_LIST, b.readVarInt());
            List<RelicView> pending = new ArrayList<>(m);
            for (int k = 0; k < m; k++) pending.add(RelicView.CODEC.decode(b));
            return new LoadoutSync(storage, equipped, hidden, capacity, pending, b.readVarInt(), b.readVarInt());
        });

        /** Estado vazio (antes da primeira sincronizacao e depois do logout). */
        public static LoadoutSync empty() {
            List<Optional<RelicView>> slots = new ArrayList<>(RelicRules.EQUIP_SLOTS);
            for (int k = 0; k < RelicRules.EQUIP_SLOTS; k++) slots.add(Optional.empty());
            return new LoadoutSync(List.of(), slots, 0, 0, List.of(), 0, 0);
        }

        public boolean drawn(int slot) { return com.respectcraft.relic.RelicVisibility.visible(slot, visibility, hiddenMask); }

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Limite de copias por lista num pacote (acervo e fila pendente): bem acima de {@code RelicRules.MAX_STORAGE}. */
    static final int MAX_LIST = 2048;

    /** Parte publica de uma reliquia equipada e visivel: o necessario para desenhar a copia certa. */
    public record VisualEntry(int slot, ResourceLocation relic, long cosmeticSeed, float quality, int stage) {
        /** Etapa 4.18.1: {@code stage} = estagio visual de progresso ({@code -1} = aparencia base; so visual). */
        public VisualEntry(int slot, ResourceLocation relic, long cosmeticSeed, float quality) { this(slot, relic, cosmeticSeed, quality, -1); }
        static final StreamCodec<ByteBuf, VisualEntry> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, VisualEntry::slot,
                ResourceLocation.STREAM_CODEC, VisualEntry::relic,
                ByteBufCodecs.VAR_LONG, VisualEntry::cosmeticSeed,
                ByteBufCodecs.FLOAT, VisualEntry::quality,
                ByteBufCodecs.VAR_INT.map(i -> i - 1, i -> i + 1), VisualEntry::stage,
                VisualEntry::new);
    }

    /**
     * Servidor -> quem ve o jogador (e ele mesmo): o visual publico do equipamento (equipar, login, rastreio). So os slots
     * que o dono deixou visiveis (ate oito) e o modo de conflito de ancora dele ({@code RelicVisibility.ConflictMode}).
     */
    public record VisualSync(int entityId, List<VisualEntry> entries, int conflict) implements CustomPacketPayload {
        public static final Type<VisualSync> TYPE = new Type<>(RespectCraft.id("relic_visual"));
        public static final StreamCodec<RegistryFriendlyByteBuf, VisualSync> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, VisualSync::entityId,
                VisualEntry.CODEC.apply(ByteBufCodecs.list(RelicRules.EQUIP_SLOTS)), VisualSync::entries,
                ByteBufCodecs.VAR_INT, VisualSync::conflict,
                VisualSync::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Tipos de pulso visual. */
    public static final int PULSE_ACTIVATE = 0, PULSE_REACT = 1, PULSE_CHARGE = 2;

    /** Servidor -> quem ve: uma reliquia equipada reagiu/foi ativada (estado animado "ativada"). */
    public record Pulse(int entityId, int slot, int kind) implements CustomPacketPayload {
        public static final Type<Pulse> TYPE = new Type<>(RespectCraft.id("relic_pulse"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Pulse> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Pulse::entityId, ByteBufCodecs.VAR_INT, Pulse::slot, ByteBufCodecs.VAR_INT, Pulse::kind, Pulse::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /**
     * Intencoes do jogador no menu. Etapa 4.18.0: sem DEPOSIT_HAND/WITHDRAW (acervo exclusivo: as pilhas entram sozinhas e
     * nao saem para o inventario comum); MOVE (slot -> slot), VISIBILITY (bit de {@code RelicVisibility}) e CONFLICT.
     */
    public enum Action {
        REFRESH, EQUIP, UNEQUIP, MOVE, TOGGLE_VISUAL, FAVORITE, PROTECT, VISIBILITY, CONFLICT,
        /** Etapa 4.18.1: escolher caminho de especializacao da copia ({@code arg} = indice do caminho na definicao). */
        SPECIALIZE;
        static Action byOrdinal(int i) { Action[] a = values(); return i >= 0 && i < a.length ? a[i] : REFRESH; }
    }

    /**
     * Cliente -> servidor: uma acao sobre uma copia (pelo id unico, nunca por indice: pedidos atrasados nao pegam a copia
     * errada) ou um slot. {@code slot} = slot de equipamento (EQUIP aceita -1 = primeiro livre permitido; MOVE = destino).
     * {@code arg} = MOVE: slot de origem; VISIBILITY: bit; CONFLICT: modo.
     */
    public record ActionRequest(Action action, Optional<UUID> instance, int slot, int arg) implements CustomPacketPayload {
        public static final Type<ActionRequest> TYPE = new Type<>(RespectCraft.id("relic_action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ActionRequest> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT.map(Action::byOrdinal, Action::ordinal), ActionRequest::action,
                ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC), ActionRequest::instance,
                ByteBufCodecs.VAR_INT, ActionRequest::slot,
                ByteBufCodecs.VAR_INT, ActionRequest::arg,
                ActionRequest::new);

        public ActionRequest(Action action, Optional<UUID> instance, int slot) { this(action, instance, slot, 0); }
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Cliente -> servidor: tecla de habilidade do slot ({@code alternate} = com Shift: troca de modo/segunda habilidade). */
    public record ActivateRequest(int slot, boolean alternate) implements CustomPacketPayload {
        public static final Type<ActivateRequest> TYPE = new Type<>(RespectCraft.id("relic_activate"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ActivateRequest> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, ActivateRequest::slot, ByteBufCodecs.BOOL, ActivateRequest::alternate, ActivateRequest::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        // "2": Etapa 4.18.0 mudou os pacotes (oito encaixes, fila pendente, visibilidade, MOVE)
        // "3": Etapa 4.18.1 (progresso: previsao por stat, trava por habilidade, portao, estagio visual, SPECIALIZE)
        // "4": Etapa 4.18.1.1 (EquippedSync: XP de combate sem reenviar o cofre)
        var registrar = event.registrar("4");
        // Lambdas (nunca method reference) para o servidor dedicado nao carregar classes de cliente.
        registrar.playToClient(LoadoutSync.TYPE, LoadoutSync.STREAM_CODEC, (payload, context) -> RelicClientCache.receive(payload));
        registrar.playToClient(EquippedSync.TYPE, EquippedSync.STREAM_CODEC, (payload, context) -> RelicClientCache.receiveEquipped(payload.equipped()));
        registrar.playToClient(VisualSync.TYPE, VisualSync.STREAM_CODEC,
                (payload, context) -> RelicClientCache.receiveVisual(payload.entityId(), payload.entries(), payload.conflict()));
        registrar.playToClient(Pulse.TYPE, Pulse.STREAM_CODEC,
                (payload, context) -> RelicClientCache.pulse(payload.entityId(), payload.slot(), payload.kind()));
        registrar.playToServer(ActionRequest.TYPE, ActionRequest.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) RelicService.handle(player, payload);
        });
        registrar.playToServer(ActivateRequest.TYPE, ActivateRequest.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) RelicService.activate(player, payload.slot(), payload.alternate());
        });
    }
}
