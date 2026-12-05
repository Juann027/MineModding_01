package com.respectcraft.testgame;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Testes de combate e cancelamento das finalizacoes (o contador de derrotas saiu na Etapa 4.18.0). */
public final class TestGameCommands {
    private TestGameCommands() {}

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("stopitstopnow")
                .executes(ctx -> FinisherTestMechanic.emergencyStop(ctx.getSource().getPlayerOrException())));
    }

    /** Ramo {@code test} da arvore {@code /respectcraft} (registrada em RespectCraftCommands). */
    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("test")
                .then(Commands.literal("finisher")
                        .then(Commands.literal("accept").executes(ctx -> FinisherTestMechanic.accept(ctx.getSource().getPlayerOrException())))
                        .then(Commands.literal("deny").executes(ctx -> FinisherTestMechanic.deny(ctx.getSource().getPlayerOrException())))
                        .then(Commands.literal("mobtest").executes(ctx -> FinisherTestMechanic.mobDemo(ctx.getSource().getPlayerOrException())))
                        .then(Commands.literal("mobs")
                                .then(Commands.literal("on").executes(ctx -> FinisherTestMechanic.mobOptIn(ctx.getSource().getPlayerOrException(), true)))
                                .then(Commands.literal("off").executes(ctx -> FinisherTestMechanic.mobOptIn(ctx.getSource().getPlayerOrException(), false)))));
    }
}
