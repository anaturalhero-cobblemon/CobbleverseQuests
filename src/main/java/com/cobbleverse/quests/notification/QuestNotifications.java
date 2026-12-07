package com.cobbleverse.quests.notification;

import com.cobbleverse.quests.config.QuestDefinition;

import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public final class QuestNotifications {

    private static final int DISPLAY_TICKS = 80;
    private static final int MAX_PENDING = 16;
    private static boolean eventAnnouncements = true;
    private static boolean milestoneBossBars = true;

    private static final java.nio.file.Path CONFIG_FILE =
        net.fabricmc.loader.api.FabricLoader.getInstance()
            .getConfigDir()
            .resolve("cobbleverse-quests")
            .resolve("notifications.json");

    private static final com.google.gson.Gson CONFIG_GSON =
        new com.google.gson.GsonBuilder()
            .setPrettyPrinting()
            .create();

    private static final class Settings {

        boolean eventAnnouncements = true;
        boolean milestoneBossBars = true;
    }

    public static void loadConfig() {

        try {

            java.nio.file.Files.createDirectories(
                CONFIG_FILE.getParent()
            );

            Settings settings;

            if (java.nio.file.Files.notExists(CONFIG_FILE)) {

                settings = new Settings();

                try (var writer =
                        java.nio.file.Files.newBufferedWriter(
                            CONFIG_FILE,
                            java.nio.file.StandardOpenOption.CREATE_NEW,
                            java.nio.file.StandardOpenOption.WRITE
                        )) {

                    CONFIG_GSON.toJson(settings, writer);
                }

            } else {

                try (var reader =
                        java.nio.file.Files.newBufferedReader(
                            CONFIG_FILE
                        )) {

                    settings = CONFIG_GSON.fromJson(
                        reader,
                        Settings.class
                    );
                }
            }

            if (settings == null) {

                throw new java.io.IOException(
                    "Notification configuration is empty."
                );
            }

            eventAnnouncements =
                settings.eventAnnouncements;

            milestoneBossBars =
                settings.milestoneBossBars;

            if (!milestoneBossBars) {
                clearAll();
            }

            com.cobbleverse.quests.CobbleverseQuests.LOGGER.info(
                "Quest notifications loaded: "
                    + "event announcements={}, boss bars={}",
                eventAnnouncements,
                milestoneBossBars
            );

        } catch (Exception exception) {

            com.cobbleverse.quests.CobbleverseQuests.LOGGER.error(
                "Could not load notification configuration. "
                    + "Keeping previous notification settings.",
                exception
            );
        }
    }

    private static final int[] MILESTONES = {
        25, 50, 75, 100
    };

    private static final Map<UUID, PlayerState> STATES =
        new HashMap<>();

    private QuestNotifications() {
    }

    private record Notice(
        String questId,
        String title,
        int progress,
        int required,
        int milestone,
        BossBar.Color color,
        boolean complete
    ) {
    }

    private static final class PlayerState {

        private final ArrayDeque<Notice> pending =
            new ArrayDeque<>();

        private ServerBossBar bar;
        private Notice current;
        private int remainingTicks;
    }

    // --------------------------------------------------
    // EVENT QUEST ANNOUNCEMENTS
    // --------------------------------------------------

    private static String questTitle(
            QuestDefinition quest) {

        if (quest.title != null
                && !quest.title.isBlank()) {

            return quest.title;
        }

        if (quest.id != null
                && !quest.id.isBlank()) {

            return quest.id;
        }

        return "Quest";
    }

    public static void announceEventCompletion(
            ServerPlayerEntity player,
            QuestDefinition quest) {

        if (!eventAnnouncements
                || player == null
                || quest == null) {

            return;
        }

        if (!"event".equalsIgnoreCase(quest.period)) {
            return;
        }

        MinecraftServer server = player.getServer();

        if (server == null) {
            return;
        }

        Text message = Text.empty()
            .append(
                Text.literal("[EVENT QUEST] ")
                    .formatted(
                        Formatting.GOLD,
                        Formatting.BOLD
                    )
            )
            .append(
                Text.literal(
                    player.getGameProfile().getName()
                ).formatted(Formatting.GREEN)
            )
            .append(
                Text.literal(" has completed ")
                    .formatted(Formatting.WHITE)
            )
            .append(
                Text.literal(questTitle(quest) + "!")
                    .formatted(Formatting.YELLOW)
            );

        server.getPlayerManager().broadcast(
            message,
            false
        );
    }

    // --------------------------------------------------
    // MILESTONE DETECTION
    // --------------------------------------------------

    private static int highestCrossedMilestone(
            int before,
            int after,
            int required) {

        if (required <= 0 || after <= before) {
            return 0;
        }

        int highest = 0;

        for (int milestone : MILESTONES) {

            long threshold =
                (long) required * milestone;

            if ((long) before * 100 < threshold
                    && (long) after * 100 >= threshold) {

                highest = milestone;
            }
        }

        return highest;
    }

    private static BossBar.Color questColor(
            QuestDefinition quest,
            boolean complete) {

        if (complete) {
            return BossBar.Color.YELLOW;
        }

        if ("weekly".equalsIgnoreCase(quest.period)) {
            return BossBar.Color.BLUE;
        }

        if ("event".equalsIgnoreCase(quest.period)) {
            return BossBar.Color.PURPLE;
        }

        return BossBar.Color.GREEN;
    }

    public static void onProgress(
            ServerPlayerEntity player,
            QuestDefinition quest,
            int before,
            int after) {

        if (quest == null) {
            return;
        }

        onProgress(
            player,
            quest,
            before,
            after,
            quest.required
        );
    }

    public static void onProgress(
            ServerPlayerEntity player,
            QuestDefinition quest,
            int before,
            int after,
            int required) {

        if (player == null
                || quest == null
                || required <= 0
                || before >= required
                || after <= before) {

            return;
        }

        MinecraftServer server = player.getServer();

        if (server == null) {
            return;
        }

        if (!server.isOnThread()) {

            server.execute(() -> {

                ServerPlayerEntity online =
                    server.getPlayerManager()
                        .getPlayer(player.getUuid());

                if (online == player) {
                    onProgress(
                        player,
                        quest,
                        before,
                        after,
                        required
                    );
                }
            });

            return;
        }

        int milestone = highestCrossedMilestone(
            before,
            after,
            required
        );

        if (milestone == 0) {
            return;
        }

        boolean complete = after >= required;

        if (complete) {
            announceEventCompletion(player, quest);
        }

        if (!milestoneBossBars) {
            return;
        }

        Notice notice = new Notice(
            quest.id,
            questTitle(quest),
            Math.min(after, required),
            required,
            milestone,
            questColor(quest, complete),
            complete
        );

        enqueue(player, notice);
    }

    // --------------------------------------------------
    // NOTIFICATION QUEUE
    // --------------------------------------------------

    private static void enqueue(
            ServerPlayerEntity player,
            Notice notice) {

        PlayerState state = STATES.computeIfAbsent(
            player.getUuid(),
            id -> new PlayerState()
        );

        // Keep only the newest pending notification
        // for the same quest.

        state.pending.removeIf(
            existing -> java.util.Objects.equals(
                existing.questId(),
                notice.questId()
            )
        );

        if (state.current == null) {

            show(player, state, notice);
            return;
        }

        // Completion notices take priority over
        // ordinary milestone notifications.

        if (notice.complete()
                && !state.current.complete()) {

            hide(state);
            show(player, state, notice);
            return;
        }

        // Bound the queue to prevent excessive
        // memory use during simultaneous progress.

        if (state.pending.size() >= MAX_PENDING) {

            Notice removable = null;

            for (Notice pending : state.pending) {

                if (!pending.complete()) {
                    removable = pending;
                    break;
                }
            }

            if (removable != null) {

                state.pending.remove(removable);

            } else if (notice.complete()) {

                state.pending.pollFirst();

            } else {

                return;
            }
        }

        state.pending.addLast(notice);
    }

    private static Notice nextNotice(
            PlayerState state) {

        Iterator<Notice> iterator =
            state.pending.iterator();

        while (iterator.hasNext()) {

            Notice notice = iterator.next();

            if (notice.complete()) {

                iterator.remove();
                return notice;
            }
        }

        return state.pending.pollFirst();
    }

    // --------------------------------------------------
    // NATIVE MINECRAFT BOSS BARS
    // --------------------------------------------------

    private static void show(
            ServerPlayerEntity player,
            PlayerState state,
            Notice notice) {

        String label = notice.complete()
            ? "Quest Complete! - " + notice.title()
            : notice.title()
                + " - " + notice.milestone() + "%";

        label += " ("
            + notice.progress()
            + "/"
            + notice.required()
            + ")";

        Text title = Text.literal(label)
            .formatted(Formatting.WHITE);

        ServerBossBar bar = new ServerBossBar(
            title,
            notice.color(),
            BossBar.Style.PROGRESS
        );

        float percent = Math.max(
            0.0f,
            Math.min(
                1.0f,
                (float) notice.progress()
                    / notice.required()
            )
        );

        bar.setPercent(percent);
        bar.setDarkenSky(false);
        bar.setDragonMusic(false);
        bar.setThickenFog(false);
        bar.addPlayer(player);

        state.bar = bar;
        state.current = notice;
        state.remainingTicks = DISPLAY_TICKS;
    }

    private static void hide(
            PlayerState state) {

        if (state.bar != null) {

            state.bar.clearPlayers();
            state.bar = null;
        }

        state.current = null;
        state.remainingTicks = 0;
    }

    // --------------------------------------------------
    // SERVER TICK AND CLEANUP
    // --------------------------------------------------

    public static void tick(
            MinecraftServer server) {

        if (STATES.isEmpty()) {
            return;
        }

        Iterator<Map.Entry<UUID, PlayerState>> iterator =
            STATES.entrySet().iterator();

        while (iterator.hasNext()) {

            Map.Entry<UUID, PlayerState> entry =
                iterator.next();

            PlayerState state = entry.getValue();

            ServerPlayerEntity player =
                server.getPlayerManager()
                    .getPlayer(entry.getKey());

            if (player == null) {

                hide(state);
                state.pending.clear();
                iterator.remove();
                continue;
            }

            if (state.current != null) {

                state.remainingTicks--;

                if (state.remainingTicks > 0) {
                    continue;
                }

                hide(state);
            }

            Notice next = nextNotice(state);

            if (next == null) {

                iterator.remove();

            } else {

                show(player, state, next);
            }
        }
    }

    public static void clearPlayer(UUID playerId) {

        PlayerState state = STATES.remove(playerId);

        if (state != null) {

            hide(state);
            state.pending.clear();
        }
    }

    public static void clearAll() {

        for (PlayerState state : STATES.values()) {

            hide(state);
            state.pending.clear();
        }

        STATES.clear();
    }
}
