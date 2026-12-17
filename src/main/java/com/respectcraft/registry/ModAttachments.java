package com.respectcraft.registry;

import com.respectcraft.RespectCraft;
import com.respectcraft.animation.PlayerAnimationTracker;
import com.respectcraft.consumable.ActiveConsumableEffects;
import com.respectcraft.profile.CharacterProfile;
import java.util.function.Supplier;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, RespectCraft.MOD_ID);

    /** Animacao em andamento do jogador (servidor). Sem serializador: nao e salva nem copiada na morte. */
    public static final Supplier<AttachmentType<PlayerAnimationTracker>> PLAYER_ANIMATION =
            ATTACHMENT_TYPES.register("player_animation",
                    () -> AttachmentType.builder(PlayerAnimationTracker::new).build());

    /** Ficha do personagem (nascimento, atributos, habilidades). Salva e copiada na morte. Id estavel. */
    public static final Supplier<AttachmentType<CharacterProfile>> CHARACTER_PROFILE =
            ATTACHMENT_TYPES.register("character_profile",
                    () -> AttachmentType.builder(() -> CharacterProfile.DEFAULT)
                            .serialize(CharacterProfile.CODEC).copyOnDeath().build());

    /**
     * Etapa 4.16.1: serializador de lapide. Le qualquer valor antigo e o descarta; nunca grava nada (devolve null),
     * entao o dado some do save na proxima gravacao sem erro no log.
     */
    public static final net.neoforged.neoforge.attachment.IAttachmentSerializer<net.minecraft.nbt.Tag, net.minecraft.util.Unit> RETIRED =
            new net.neoforged.neoforge.attachment.IAttachmentSerializer<>() {
                @Override
                public net.minecraft.util.Unit read(net.neoforged.neoforge.attachment.IAttachmentHolder holder,
                                                     net.minecraft.nbt.Tag tag, net.minecraft.core.HolderLookup.Provider provider) {
                    return net.minecraft.util.Unit.INSTANCE;
                }

                @Override
                public net.minecraft.nbt.Tag write(net.minecraft.util.Unit attachment, net.minecraft.core.HolderLookup.Provider provider) {
                    return null;
                }
            };

    /**
     * Etapa 4.16.1: lapide do antigo attachment {@code respectcraft:needs} (a Emocao, removida). Continua registrado so
     * para que saves antigos sejam lidos em silencio ({@link #RETIRED}). Nao use nem reaproveite o id.
     */
    public static final Supplier<AttachmentType<net.minecraft.util.Unit>> RETIRED_NEEDS =
            ATTACHMENT_TYPES.register("needs",
                    () -> AttachmentType.builder(() -> net.minecraft.util.Unit.INSTANCE).serialize(RETIRED).build());

    /** Efeitos de consumiveis em andamento (Etapa 3.1). Salvos, nao copiados na morte. Id estavel. */
    public static final Supplier<AttachmentType<ActiveConsumableEffects>> NEED_EFFECTS =
            ATTACHMENT_TYPES.register("need_effects",
                    () -> AttachmentType.builder(() -> ActiveConsumableEffects.EMPTY).serialize(ActiveConsumableEffects.CODEC).build());

    /**
     * Etapa 4.10: efeitos do Calamidade agendados por keyframes {@code calamidade:} de uma animacao GeckoLib
     * ({@code fx.GeoFxKeyframes}). Sem serializador: nao e salvo; some com a entidade.
     */
    public static final Supplier<AttachmentType<com.respectcraft.fx.GeoFxKeyframes.Schedule>> GEO_FX_SCHEDULE =
            ATTACHMENT_TYPES.register("geo_fx_schedule",
                    () -> AttachmentType.builder(com.respectcraft.fx.GeoFxKeyframes.Schedule::new).build());

    /**
     * Etapa 4.12: partes ocultas/expostas de uma entidade com rig customizada ({@code rig.RigVisuals}). Sem
     * serializador: estado visual temporario, nunca salvo; some com a entidade.
     */
    public static final Supplier<AttachmentType<com.respectcraft.rig.RigVisuals.State>> RIG_VISUAL =
            ATTACHMENT_TYPES.register("rig_visual",
                    () -> AttachmentType.builder(com.respectcraft.rig.RigVisuals.State::new).build());

    /**
     * Etapa 4.14: acervo e as tres reliquias equipadas ({@code relic.RelicLoadout}). Salvo e copiado na morte (cofre
     * pessoal). Id estavel.
     */
    public static final Supplier<AttachmentType<com.respectcraft.relic.RelicLoadout>> RELICS =
            ATTACHMENT_TYPES.register("relics",
                    () -> AttachmentType.builder(com.respectcraft.relic.RelicLoadout::new)
                            .serialize(com.respectcraft.relic.RelicLoadout.CODEC).copyOnDeath().build());

    /**
     * Etapa 4.18.1.1: memoria LIMITADA do {@code per_target_cap} das fontes de XP de reliquia (64 entradas, uma hora de
     * jogo cada, chave pela copia). Gravada e copiada na morte: relogar/reiniciar/dimensao/morte nao zeram o teto por
     * alvo. Nunca vai ao cliente. Id estavel.
     */
    public static final Supplier<AttachmentType<com.respectcraft.relic.RelicTargetMemory>> RELIC_XP_GUARD =
            ATTACHMENT_TYPES.register("relic_xp_guard",
                    () -> AttachmentType.builder(com.respectcraft.relic.RelicTargetMemory::new)
                            .serialize(com.respectcraft.relic.RelicTargetMemory.CODEC).copyOnDeath().build());

    /** Etapa 4.14: estado transitorio das habilidades de reliquia (combos, protecoes). Sem serializador. */
    public static final Supplier<AttachmentType<com.respectcraft.relic.RelicRuntime>> RELIC_RUNTIME =
            ATTACHMENT_TYPES.register("relic_runtime",
                    () -> AttachmentType.builder(com.respectcraft.relic.RelicRuntime::new).build());

    /**
     * Etapa 4.15: sessao transitoria do Time Warp (carga do relogio, recuperacao sem relogio, dicas ja mostradas).
     * Sem serializador: nada disso e salvo; a exposicao e o ponto de entrada ficam no persistentData
     * ({@code respectcraft_time_warp}).
     */
    public static final Supplier<AttachmentType<com.respectcraft.dimension.timewarp.TimeWarpSession>> TIME_WARP_SESSION =
            ATTACHMENT_TYPES.register("time_warp_session",
                    () -> AttachmentType.builder(com.respectcraft.dimension.timewarp.TimeWarpSession::new).build());

    /**
     * Etapa 4.14.2: missoes do jogador (Quest Engine). Salvo e copiado na morte; ids desconhecidos ficam guardados.
     * Id estavel.
     */
    public static final Supplier<AttachmentType<com.respectcraft.quest.QuestLog>> QUESTS =
            ATTACHMENT_TYPES.register("quests",
                    () -> AttachmentType.builder(() -> com.respectcraft.quest.QuestLog.EMPTY)
                            .serialize(com.respectcraft.quest.QuestLog.CODEC).copyOnDeath().build());

    /** Etapa 4.14.2: limite de pedidos de missao por segundo. Sem serializador: nunca salvo. */
    public static final Supplier<AttachmentType<com.respectcraft.quest.QuestService.Limiter>> QUEST_REQUESTS =
            ATTACHMENT_TYPES.register("quest_requests",
                    () -> AttachmentType.builder(com.respectcraft.quest.QuestService.Limiter::new).build());

    /**
     * Dimension Rifter Phase 1: Player Dimension Journal (discovered/unlocked/visited/favorite, return point). Saved and
     * copied on death; independent of workstations. Id and field names are persistent.
     */
    public static final Supplier<AttachmentType<com.respectcraft.rifter.journal.RifterJournal>> RIFTER_JOURNAL =
            ATTACHMENT_TYPES.register("rifter_journal",
                    () -> AttachmentType.builder(() -> com.respectcraft.rifter.journal.RifterJournal.EMPTY)
                            .serialize(com.respectcraft.rifter.journal.RifterJournal.CODEC).copyOnDeath().build());

    /** Dimension Rifter Phase 1: the player's running rift session and request limiter. No serializer: never saved. */
    public static final Supplier<AttachmentType<com.respectcraft.rifter.RiftSession>> RIFTER_SESSION =
            ATTACHMENT_TYPES.register("rifter_session",
                    () -> AttachmentType.builder(com.respectcraft.rifter.RiftSession::new).build());

    /**
     * Etapa 4.18.2: diario da Arcane Forge (serial da semente das previas + ultimas transacoes, para recusar confirmacao
     * repetida). Salvo e copiado na morte; nunca guarda reliquias. Id e campos ({@code serial}, {@code recent}: {@code digest},
     * {@code recipe}, {@code result}, {@code consumed}, {@code time}) sao persistentes.
     */
    public static final Supplier<AttachmentType<com.respectcraft.relic.forge.ForgeJournal>> ARCANE_FORGE =
            ATTACHMENT_TYPES.register("arcane_forge",
                    () -> AttachmentType.builder(com.respectcraft.relic.forge.ForgeJournal::new)
                            .serialize(com.respectcraft.relic.forge.ForgeJournal.CODEC).copyOnDeath().build());

    /** Etapa 4.18.2: bancada aberta e limitador de pedidos da Arcane Forge. Sem serializador: nunca salvo. */
    public static final Supplier<AttachmentType<com.respectcraft.relic.forge.ForgeService.Session>> ARCANE_FORGE_SESSION =
            ATTACHMENT_TYPES.register("arcane_forge_session",
                    () -> AttachmentType.builder(com.respectcraft.relic.forge.ForgeService.Session::new).build());

    /**
     * Stage 4.19: the player's unlocks (Unlock & Progression Framework): granted unlockables with source and time, plus
     * progression marks (boss defeats). Saved and copied on death; unknown ids are kept. Id and field names
     * ({@code grants}: {@code id}, {@code source}, {@code time}; {@code marks}) are persistent.
     */
    public static final Supplier<AttachmentType<com.respectcraft.unlock.rules.UnlockLedger>> UNLOCKS =
            ATTACHMENT_TYPES.register("unlocks",
                    () -> AttachmentType.builder(com.respectcraft.unlock.rules.UnlockLedger::new)
                            .serialize(com.respectcraft.unlock.UnlockData.CODEC).copyOnDeath().build());

    /**
     * Finisher Selection &amp; Loadout (roadmap item 4): mode (random/preset/manual) and preset ids, kept on death. Field
     * names {@code mode} and {@code preset} are persistent.
     */
    public static final Supplier<AttachmentType<com.respectcraft.finisher.loadout.FinisherLoadout>> FINISHER_LOADOUT =
            ATTACHMENT_TYPES.register("finisher_loadout",
                    () -> AttachmentType.builder(() -> com.respectcraft.finisher.loadout.FinisherLoadout.DEFAULT)
                            .serialize(com.respectcraft.finisher.loadout.FinisherLoadout.CODEC).copyOnDeath().build());

    /** Open Manual offer and request limiter of the finisher loadout (transient: never saved). */
    public static final Supplier<AttachmentType<com.respectcraft.finisher.loadout.FinisherLoadoutService.Session>> FINISHER_CHOICE =
            ATTACHMENT_TYPES.register("finisher_choice",
                    () -> AttachmentType.builder(com.respectcraft.finisher.loadout.FinisherLoadoutService.Session::new).build());

    private ModAttachments() {}
}
