package com.cobbleverse.quests.notification;

import com.cobbleverse.quests.config.QuestDefinition;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

public final class QuestNotifications {

    private QuestNotifications() {
    }

    // --------------------------------------------------
    // EVENT QUEST ANNOUNCEMENTS
    // --------------------------------------------------

    public static void announceEventCompletion(
            ServerPlayerEntity player,
            QuestDefinition quest) {

        if (player == null || quest == null) {
            return;
        }

        if (!"event".equalsIgnoreCase(quest.period)) {
            return;
        }

        MinecraftServer server = player.getServer();

        if (server == null) {
            return;
        }

        String title = quest.title == null
            || quest.title.isBlank()
                ? quest.id
                : quest.title;

        if (title == null || title.isBlank()) {
            title = "an event quest";
        }

        Text message = Text.literal("[EVENT QUEST] ")
            .formatted(Formatting.GOLD, Formatting.BOLD)
            .append(
                Text.literal(player.getGameProfile().getName())
                    .formatted(
                        Formatting.RESET,
                        Formatting.GREEN
                    )
            )
            .append(
                Text.literal(" has completed ")
                    .formatted(
                        Formatting.RESET,
                        Formatting.WHITE
                    )
            )
            .append(
                Text.literal(title + "!")
                    .formatted(
                        Formatting.RESET,
                        Formatting.YELLOW
                    )
            );

        server.getPlayerManager().broadcast(
            message,
            false
        );
    }
}
