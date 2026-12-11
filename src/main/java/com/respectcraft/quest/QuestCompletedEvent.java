package com.respectcraft.quest;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;

/**
 * Missao concluida por um jogador (Etapa 4.18.1), postado por {@link QuestService} depois de gravar o registro. So
 * aviso: nao cancela nem concede nada (as recompensas continuam sendo do {@code QuestService}). Usado pela fonte de XP de
 * reliquia {@code quest_completed}; addons podem ouvir.
 */
public final class QuestCompletedEvent extends Event {
    private final ServerPlayer player;
    private final ResourceLocation quest;

    public QuestCompletedEvent(ServerPlayer player, ResourceLocation quest) {
        this.player = player;
        this.quest = quest;
    }

    public ServerPlayer player() { return player; }

    public ResourceLocation quest() { return quest; }
}
