package com.respectcraft.network;

import com.respectcraft.RespectCraft;
import com.respectcraft.needs.ActiveNeedEffects;
import com.respectcraft.needs.Needs;
import com.respectcraft.profile.BirthRoulette;
import com.respectcraft.profile.CharacterProfile;
import com.respectcraft.profile.ProfileService;
import com.respectcraft.profile.ElementOdds;
import com.respectcraft.profile.ElementRarity;
import com.respectcraft.skill.SkillService;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Pacotes da ficha do personagem, das habilidades e das necessidades. O cliente so recebe copias para exibir
 * e envia intencoes (girar a roleta, comprar uma habilidade); o servidor revalida tudo.
 */
public final class GameplayNetworking {
    private GameplayNetworking() {}

    /** Servidor -> dono: ficha completa. */
    public record ProfileSync(CharacterProfile profile) implements CustomPacketPayload {
        public static final Type<ProfileSync> TYPE = new Type<>(RespectCraft.id("profile_sync"));
        public static final StreamCodec<ByteBuf, ProfileSync> STREAM_CODEC =
                CharacterProfile.STREAM_CODEC.map(ProfileSync::new, ProfileSync::profile);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Servidor -> dono: necessidades (so quando alguma porcentagem muda). */
    public record NeedsSync(Needs needs) implements CustomPacketPayload {
        public static final Type<NeedsSync> TYPE = new Type<>(RespectCraft.id("needs_sync"));
        public static final StreamCodec<ByteBuf, NeedsSync> STREAM_CODEC =
                Needs.STREAM_CODEC.map(NeedsSync::new, NeedsSync::needs);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Servidor -> dono: efeitos de consumiveis em andamento (ao comecar/terminar um, login e respawn). */
    public record NeedEffectsSync(ActiveNeedEffects effects) implements CustomPacketPayload {
        public static final Type<NeedEffectsSync> TYPE = new Type<>(RespectCraft.id("need_effects_sync"));
        public static final StreamCodec<ByteBuf, NeedEffectsSync> STREAM_CODEC =
                ActiveNeedEffects.STREAM_CODEC.map(NeedEffectsSync::new, NeedEffectsSync::effects);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /**
     * Cliente -> servidor: girar a roleta de nascimento (primeiro giro ou o novo giro). {@code expectedRollCount}
     * e o {@code rollCount} da ficha que o cliente via: pedidos repetidos ou atrasados sao recusados.
     * {@code requestId} (Etapa 4.8.2) so identifica o pedido: volta na resposta e aparece nos logs do cliente e do
     * servidor para casar os dois; nunca decide nada.
     */
    public record BirthRollRequest(boolean reroll, int expectedRollCount, int requestId) implements CustomPacketPayload {
        public static final Type<BirthRollRequest> TYPE = new Type<>(RespectCraft.id("birth_roll_request"));
        public static final StreamCodec<ByteBuf, BirthRollRequest> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, BirthRollRequest::reroll,
                ByteBufCodecs.VAR_INT, BirthRollRequest::expectedRollCount,
                ByteBufCodecs.VAR_INT, BirthRollRequest::requestId,
                BirthRollRequest::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /**
     * Servidor -> dono: resposta a todo {@link BirthRollRequest} (sempre depois do {@link ProfileSync}), inclusive
     * quando o servidor falha por excecao inesperada ({@link BirthRoulette.Outcome#ERROR}, Etapa 4.8.2).
     * {@code rollCount} e o da ficha ja enviada; {@code requestId} e o do pedido respondido. A tela usa a resposta
     * ao seu pedido para sair do estado "girando".
     */
    public record BirthRollReply(BirthRoulette.Outcome outcome, int rollCount, int requestId) implements CustomPacketPayload {
        public static final Type<BirthRollReply> TYPE = new Type<>(RespectCraft.id("birth_roll_reply"));
        public static final StreamCodec<ByteBuf, BirthRollReply> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT.map(BirthRoulette.Outcome::byOrdinal, BirthRoulette.Outcome::ordinal), BirthRollReply::outcome,
                ByteBufCodecs.VAR_INT, BirthRollReply::rollCount,
                ByteBufCodecs.VAR_INT, BirthRollReply::requestId,
                BirthRollReply::new);

        /** Esta resposta e a do pedido {@code requestId}? (respostas de pedidos antigos sao ignoradas pela tela) */
        public boolean answers(int requestId) { return this.requestId == requestId; }

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /**
     * Cliente -> servidor: Continuar na roleta (confirma o resultado da ficha com esse {@code rollCount} e descarta
     * o novo giro restante). Respondido com {@link ProfileSync}.
     */
    public record BirthConfirmRequest(int expectedRollCount) implements CustomPacketPayload {
        public static final Type<BirthConfirmRequest> TYPE = new Type<>(RespectCraft.id("birth_confirm_request"));
        public static final StreamCodec<ByteBuf, BirthConfirmRequest> STREAM_CODEC =
                ByteBufCodecs.VAR_INT.map(BirthConfirmRequest::new, BirthConfirmRequest::expectedRollCount);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /**
     * Servidor -> dono: chances de raridade das Elements ativas no servidor (config), em milesimos na ordem de
     * {@link ElementRarity}. So exibicao: a roleta mostra as chances reais; o sorteio continua so no servidor e
     * o cliente nunca envia chances. Mandado no login, antes de cada resposta de giro e quando a config recarrega.
     */
    public record ElementOddsSync(java.util.List<Integer> permille) implements CustomPacketPayload {
        public static final Type<ElementOddsSync> TYPE = new Type<>(RespectCraft.id("element_odds_sync"));
        public static final StreamCodec<ByteBuf, ElementOddsSync> STREAM_CODEC =
                ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(ElementRarity.values().length))
                        .map(ElementOddsSync::new, ElementOddsSync::permille);

        public static ElementOddsSync of(ElementOdds odds) {
            return new ElementOddsSync(java.util.Arrays.stream(odds.toPermilleArray()).boxed().toList());
        }

        public ElementOdds odds() {
            return ElementOdds.ofOrDefault(permille.stream().mapToInt(Integer::intValue).toArray());
        }

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Cliente -> servidor: comprar a habilidade. */
    public record SkillPurchaseRequest(ResourceLocation skill) implements CustomPacketPayload {
        public static final Type<SkillPurchaseRequest> TYPE = new Type<>(RespectCraft.id("skill_purchase_request"));
        public static final StreamCodec<ByteBuf, SkillPurchaseRequest> STREAM_CODEC =
                ResourceLocation.STREAM_CODEC.map(SkillPurchaseRequest::new, SkillPurchaseRequest::skill);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Cliente -> servidor: equipar ou desequipar (respectcraft:empty) habilidade ativa em um espaco (Etapa 4.16). */
    public record EquipActiveSkillRequest(int slot, ResourceLocation skill) implements CustomPacketPayload {
        public static final ResourceLocation EMPTY = RespectCraft.id("empty");
        public static final Type<EquipActiveSkillRequest> TYPE = new Type<>(RespectCraft.id("equip_active_skill"));
        public static final StreamCodec<ByteBuf, EquipActiveSkillRequest> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, EquipActiveSkillRequest::slot,
                ResourceLocation.STREAM_CODEC, EquipActiveSkillRequest::skill,
                EquipActiveSkillRequest::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Cliente -> servidor: escolher ou limpar (respectcraft:empty) a finalizacao elemental preferida (Etapa 4.16). */
    public record SelectFinisherRequest(ResourceLocation skill) implements CustomPacketPayload {
        public static final ResourceLocation EMPTY = RespectCraft.id("empty");
        public static final Type<SelectFinisherRequest> TYPE = new Type<>(RespectCraft.id("select_finisher"));
        public static final StreamCodec<ByteBuf, SelectFinisherRequest> STREAM_CODEC =
                ResourceLocation.STREAM_CODEC.map(SelectFinisherRequest::new, SelectFinisherRequest::skill);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Cliente -> servidor: ativar a habilidade equipada no espaco {@code slot} (Etapa 4.16). */
    public record CastActiveSkillRequest(int slot) implements CustomPacketPayload {
        public static final Type<CastActiveSkillRequest> TYPE = new Type<>(RespectCraft.id("cast_active_skill"));
        public static final StreamCodec<ByteBuf, CastActiveSkillRequest> STREAM_CODEC =
                ByteBufCodecs.VAR_INT.map(CastActiveSkillRequest::new, CastActiveSkillRequest::slot);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Servidor -> dono: ticks restantes de cooldown de cada habilidade ativa em recarga (Etapa 4.16). */
    public record ActiveSkillStateSync(java.util.Map<ResourceLocation, Integer> cooldowns) implements CustomPacketPayload {
        public static final Type<ActiveSkillStateSync> TYPE = new Type<>(RespectCraft.id("active_skill_state"));
        public static final StreamCodec<ByteBuf, ActiveSkillStateSync> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public ActiveSkillStateSync decode(ByteBuf buf) {
                int size = Math.min(64, Math.max(0, ByteBufCodecs.VAR_INT.decode(buf)));
                java.util.Map<ResourceLocation, Integer> map = new java.util.LinkedHashMap<>();
                for (int i = 0; i < size; i++) {
                    ResourceLocation id = ResourceLocation.STREAM_CODEC.decode(buf);
                    int ticks = ByteBufCodecs.VAR_INT.decode(buf);
                    map.put(id, ticks);
                }
                return new ActiveSkillStateSync(map);
            }

            @Override
            public void encode(ByteBuf buf, ActiveSkillStateSync payload) {
                var entries = payload.cooldowns().entrySet();
                ByteBufCodecs.VAR_INT.encode(buf, Math.min(64, entries.size()));
                int written = 0;
                for (var e : entries) {
                    if (written++ >= 64) break;
                    ResourceLocation.STREAM_CODEC.encode(buf, e.getKey());
                    ByteBufCodecs.VAR_INT.encode(buf, e.getValue());
                }
            }
        };
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        // "2": a roleta passou a ter pedido com rollCount esperado e resposta explicita (Etapa 4.5).
        // "3": ficha com tracos de nascimento e confirmacao do resultado (Etapa 4.5 revisada).
        // "4": mod id respectcraft e chances de raridade sincronizadas para a roleta (Etapa 4.7.1).
        // "5": pedido/resposta da roleta com requestId e resposta de erro do servidor (Etapa 4.8.2).
        // "6": habilidades elementais, espaco secundario, ativas, cooldowns e finalizacao elemental (Etapa 4.16).
        var registrar = event.registrar("6");
        registrar.playToClient(ProfileSync.TYPE, ProfileSync.STREAM_CODEC,
                (payload, context) -> ProfileClientCache.receive(payload.profile()));
        registrar.playToClient(NeedsSync.TYPE, NeedsSync.STREAM_CODEC,
                (payload, context) -> ProfileClientCache.receive(payload.needs()));
        registrar.playToClient(NeedEffectsSync.TYPE, NeedEffectsSync.STREAM_CODEC,
                (payload, context) -> ProfileClientCache.receive(payload.effects()));
        registrar.playToClient(BirthRollReply.TYPE, BirthRollReply.STREAM_CODEC,
                (payload, context) -> ProfileClientCache.receive(payload));
        registrar.playToClient(ElementOddsSync.TYPE, ElementOddsSync.STREAM_CODEC,
                (payload, context) -> ProfileClientCache.receive(payload.odds()));
        registrar.playToClient(ActiveSkillStateSync.TYPE, ActiveSkillStateSync.STREAM_CODEC,
                (payload, context) -> ActiveSkillClientCache.receive(payload.cooldowns()));
        registrar.playToServer(BirthRollRequest.TYPE, BirthRollRequest.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) ProfileService.requestRoll(player, payload.reroll(), payload.expectedRollCount(), payload.requestId());
        });
        registrar.playToServer(BirthConfirmRequest.TYPE, BirthConfirmRequest.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) ProfileService.confirmBirth(player, payload.expectedRollCount());
        });
        registrar.playToServer(SkillPurchaseRequest.TYPE, SkillPurchaseRequest.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) SkillService.purchase(player, payload.skill());
        });
        registrar.playToServer(EquipActiveSkillRequest.TYPE, EquipActiveSkillRequest.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                com.respectcraft.skill.active.ActiveSkillService.equip(player, payload.slot(), payload.skill());
            }
        });
        registrar.playToServer(SelectFinisherRequest.TYPE, SelectFinisherRequest.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                com.respectcraft.skill.active.ActiveSkillService.selectFinisher(player, payload.skill());
            }
        });
        registrar.playToServer(CastActiveSkillRequest.TYPE, CastActiveSkillRequest.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                com.respectcraft.skill.active.ActiveSkillService.castSlot(player, payload.slot());
            }
        });
    }
}
