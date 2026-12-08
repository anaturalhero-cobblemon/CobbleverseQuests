
package com.cobbleverse.quests.config;

import com.cobbleverse.quests.CobbleverseQuests;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.StandardCopyOption;
import java.nio.file.AtomicMoveNotSupportedException;

public final class RotationSettings {

    private static final Gson GSON =
        new GsonBuilder()
            .setPrettyPrinting()
            .create();

    private static final Path FILE =
        FabricLoader.getInstance()
            .getConfigDir()
            .resolve("cobbleverse-quests")
            .resolve("rotation-settings.json");

    private static final int DEFAULT_DAILY = 5;
    private static final int DEFAULT_WEEKLY = 10;
    private static final int MAX_QUESTS = 100;

    private static int dailyQuestCount =
        DEFAULT_DAILY;

    private static int weeklyQuestCount =
        DEFAULT_WEEKLY;

    private RotationSettings() {}

    private static final class Settings {

        int dailyQuestCount = DEFAULT_DAILY;
        int weeklyQuestCount = DEFAULT_WEEKLY;
    }

    public static synchronized int dailyQuestCount() {

        return dailyQuestCount;
    }

    public static synchronized int weeklyQuestCount() {

        return weeklyQuestCount;
    }

    public static synchronized int countFor(
            String period) {

        return "weekly".equalsIgnoreCase(period)
            ? weeklyQuestCount
            : dailyQuestCount;
    }

    public static boolean validCounts(
            int daily,
            int weekly) {

        return daily >= 1
            && daily <= MAX_QUESTS
            && weekly >= 1
            && weekly <= MAX_QUESTS;
    }

    public static synchronized boolean save(
            int daily,
            int weekly) {

        if (!validCounts(daily, weekly)) {
            return false;
        }

        Path temp = null;

        try {

            Files.createDirectories(
                FILE.getParent()
            );

            Settings settings = new Settings();

            settings.dailyQuestCount = daily;
            settings.weeklyQuestCount = weekly;

            temp = Files.createTempFile(
                FILE.getParent(),
                "rotation-settings",
                ".tmp"
            );

            try (Writer writer =
                    Files.newBufferedWriter(temp)) {

                GSON.toJson(settings, writer);
            }

            try {

                Files.move(
                    temp,
                    FILE,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
                );

            } catch (
                    AtomicMoveNotSupportedException e) {

                Files.move(
                    temp,
                    FILE,
                    StandardCopyOption.REPLACE_EXISTING
                );
            }

            dailyQuestCount = daily;
            weeklyQuestCount = weekly;

            CobbleverseQuests.LOGGER.info(
                "Saved quest rotation settings: daily={}, weekly={}",
                daily,
                weekly
            );

            return true;

        } catch (Exception exception) {

            CobbleverseQuests.LOGGER.error(
                "Could not save rotation settings.",
                exception
            );

            return false;

        } finally {

            if (temp != null) {

                try {
                    Files.deleteIfExists(temp);
                } catch (Exception ignored) {}
            }
        }
    }


    public static synchronized boolean load() {

        try {

            Files.createDirectories(
                FILE.getParent()
            );

            Settings settings;

            if (Files.notExists(FILE)) {

                settings = new Settings();

                try (Writer writer =
                        Files.newBufferedWriter(
                            FILE,
                            StandardOpenOption.CREATE_NEW,
                            StandardOpenOption.WRITE)) {

                    GSON.toJson(settings, writer);
                }

            } else {

                try (Reader reader =
                        Files.newBufferedReader(FILE)) {

                    settings = GSON.fromJson(
                        reader,
                        Settings.class
                    );
                }
            }

            if (settings == null) {

                throw new IllegalArgumentException(
                    "Rotation settings are empty."
                );
            }

if (!validCounts(
        settings.dailyQuestCount,
        settings.weeklyQuestCount)) {

                throw new IllegalArgumentException(
                    "Quest counts must be between 1 and "
                        + MAX_QUESTS
                );
            }

            dailyQuestCount =
                settings.dailyQuestCount;

            weeklyQuestCount =
                settings.weeklyQuestCount;

            CobbleverseQuests.LOGGER.info(
                "Quest rotation settings: daily={}, weekly={}",
                dailyQuestCount,
                weeklyQuestCount
            );

            return true;

        } catch (Exception exception) {

            CobbleverseQuests.LOGGER.error(
                "Could not load rotation settings. "
                    + "Keeping previous quest counts.",
                exception
            );

            return false;
        }
    }
}
