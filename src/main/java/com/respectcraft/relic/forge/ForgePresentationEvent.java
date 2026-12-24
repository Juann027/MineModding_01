package com.respectcraft.relic.forge;

import com.respectcraft.relic.forge.block.ArcaneForgeBlockEntity;
import com.respectcraft.relic.forge.fusion.FusionProfile;
import com.respectcraft.relic.forge.fusion.FusionScene;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;

/**
 * Fronteira de apresentacao da Arcane Forge (Etapa 4.18.3), no {@code NeoForge.EVENT_BUS} do servidor, sempre
 * <b>depois</b> que o estado autoritativo ja mudou (como o {@code RifterPresentationEvent}). So informativo: nao cancela
 * nem altera nada, e nada da Forge depende de alguem ouvir. E aqui que efeitos opcionais se penduram (Calamidade em
 * {@code fx.ForgeFusionFx}; addons futuros), posicionados pelas ancoras {@link ForgeAnchors}.
 */
public abstract class ForgePresentationEvent extends Event {
    private final ServerLevel level;
    private final ArcaneForgeBlockEntity forge;

    protected ForgePresentationEvent(ServerLevel level, ArcaneForgeBlockEntity forge) {
        this.level = level;
        this.forge = forge;
    }

    public ServerLevel level() { return level; }

    public ArcaneForgeBlockEntity forge() { return forge; }

    /** A fase de apresentacao da bancada mudou (uma vez por mudanca, nunca por tick). */
    public static final class PhaseChanged extends ForgePresentationEvent {
        private final ForgePhase from, to;

        public PhaseChanged(ServerLevel level, ArcaneForgeBlockEntity forge, ForgePhase from, ForgePhase to) {
            super(level, forge);
            this.from = from;
            this.to = to;
        }

        public ForgePhase from() { return from; }
        public ForgePhase to() { return to; }
    }

    /**
     * Uma fusao foi aplicada e a cena comecou (tick do commit = {@code scene.start()}). O resultado ja esta no acervo de
     * {@link #player()}; {@link #profile()} e a cena so descrevem a apresentacao.
     */
    public static final class FusionStarted extends ForgePresentationEvent {
        private final ServerPlayer player;
        private final ForgeRecipe recipe;
        private final FusionProfile profile;
        private final FusionScene scene;

        public FusionStarted(ServerLevel level, ArcaneForgeBlockEntity forge, ServerPlayer player, ForgeRecipe recipe, FusionProfile profile,
                             FusionScene scene) {
            super(level, forge);
            this.player = player;
            this.recipe = recipe;
            this.profile = profile;
            this.scene = scene;
        }

        public ServerPlayer player() { return player; }
        public ForgeRecipe recipe() { return recipe; }
        public FusionProfile profile() { return profile; }
        public FusionScene scene() { return scene; }
    }
}
