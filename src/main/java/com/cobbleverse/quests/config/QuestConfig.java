
package com.cobbleverse.quests.config;

import com.cobbleverse.quests.CobbleverseQuests;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.AtomicMoveNotSupportedException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.Locale;

public final class QuestConfig {

    private static final Gson GSON =
        new GsonBuilder()
            .setPrettyPrinting()
            .create();

    private static final Type LIST_TYPE =
        new TypeToken<List<QuestDefinition>>() {}
            .getType();

    private static final Path DIRECTORY =
        FabricLoader.getInstance()
            .getConfigDir()
            .resolve("cobbleverse-quests");

    private static final Path FILE =
        DIRECTORY.resolve("quests.json");

    private static final Path BACKUP =
        DIRECTORY.resolve("quests.json.bak");

    private static final List<QuestDefinition> QUESTS =
        new ArrayList<>();

    private static boolean configurationReady = false;

    private QuestConfig() {}

    // Load defaults only when creating a new config.
    // Deleted quests will not return after a reload.

    public static synchronized void load() {

        try {

            Files.createDirectories(DIRECTORY);

            if (Files.notExists(FILE)) {

                List<QuestDefinition> defaults =
                    defaultQuests();

                writeConfiguration(defaults);

                QUESTS.clear();
                QUESTS.addAll(defaults);

                configurationReady = true;

                return;
            }

            List<QuestDefinition> loaded;

            try (Reader reader =
                    Files.newBufferedReader(FILE)) {

                loaded = GSON.fromJson(
                    reader, LIST_TYPE
                );
            }

            if (loaded == null) {

                throw new IOException(
                    "Quest configuration is empty or invalid."
                );
            }

            Set<String> ids = new HashSet<>();

            for (QuestDefinition quest : loaded) {

                if (quest == null
                        || quest.id == null
                        || quest.id.isBlank()) {

                    throw new IOException(
                        "Quest configuration contains "
                        + "an invalid quest ID."
                    );
                }

                if (!ids.add(quest.id)) {

                    throw new IOException(
                        "Duplicate quest ID: " + quest.id
                    );
                }
            }

            QUESTS.clear();
            QUESTS.addAll(loaded);

            configurationReady = true;

            CobbleverseQuests.LOGGER.info(
                "Loaded {} quest definitions.",
                QUESTS.size()
            );

        } catch (Exception exception) {

            configurationReady = false;

            CobbleverseQuests.LOGGER.error(
                "Could not load quest configuration. "
                + "Administrative saving has been disabled "
                + "until a successful reload.",
                exception
            );
        }
    }

    // Write to a temporary file before replacing
    // the active configuration.

    private static void writeConfiguration(
            List<QuestDefinition> entries)
            throws IOException {

        Files.createDirectories(DIRECTORY);

        Path temporary = Files.createTempFile(
            DIRECTORY,
            "quests-",
            ".tmp"
        );

        try {

            try (Writer writer =
                    Files.newBufferedWriter(temporary)) {

                GSON.toJson(
                    entries, LIST_TYPE, writer
                );
            }

            if (Files.exists(FILE)) {

                Files.copy(
                    FILE,
                    BACKUP,
                    StandardCopyOption.REPLACE_EXISTING
                );
            }

            try {

                Files.move(
                    temporary,
                    FILE,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                );

            } catch (
                    AtomicMoveNotSupportedException exception) {

                Files.move(
                    temporary,
                    FILE,
                    StandardCopyOption.REPLACE_EXISTING
                );
            }

        } finally {

            Files.deleteIfExists(temporary);
        }
    }

    // Apply changes to memory only after saving succeeds.

    private static boolean commit(
            List<QuestDefinition> entries) {

        if (!configurationReady) {

            return false;
        }

        try {

            writeConfiguration(entries);

            QUESTS.clear();
            QUESTS.addAll(entries);

            return true;

        } catch (Exception exception) {

            CobbleverseQuests.LOGGER.error(
                "Could not save quest configuration.",
                exception
            );

            return false;
        }
    }

    public static synchronized void save() {

        if (!configurationReady) {

            return;
        }

        try {

            writeConfiguration(QUESTS);

        } catch (Exception exception) {

            CobbleverseQuests.LOGGER.error(
                "Could not save quest configuration.",
                exception
            );
        }
    }

    public static synchronized List<QuestDefinition> all() {

        return List.copyOf(QUESTS);
    }

    public static synchronized List<QuestDefinition> enabled() {

        return QUESTS.stream()
            .filter(q -> q.enabled)
            .toList();
    }

    public static synchronized QuestDefinition get(
            String id) {

        return QUESTS.stream()
            .filter(q -> q.id.equals(id))
            .findFirst()
            .orElse(null);
    }

    public static synchronized boolean isReady() {

        return configurationReady;
    }

    // Deep copy prevents modifications to a draft
    // from changing the active quest.

    private static QuestDefinition copyQuest(
            QuestDefinition quest) {

        return GSON.fromJson(
            GSON.toJson(quest),
            QuestDefinition.class
        );
    }

    private static String newQuestId() {

        String id;

        do {

            id = "admin_"
                + UUID.randomUUID()
                    .toString()
                    .replace("-", "");

        } while (get(id) != null);

        return id;
    }

    private static String normalizePeriod(
            String period) {

        if (period == null) {

            return null;
        }

        String value = period.trim()
            .toLowerCase(Locale.ROOT);

        if ("daily".equals(value)
                || "weekly".equals(value)
                || "event".equals(value)) {

            return value;
        }

        return null;
    }

    // Create a disabled quest draft so that it
    // cannot enter the rotation before editing.

    public static synchronized QuestDefinition createQuest(
            String period) {

        String normalized = normalizePeriod(period);

        if (normalized == null
                || !configurationReady) {

            return null;
        }

        QuestDefinition quest = new QuestDefinition(
            newQuestId(),
            "New Catching Challenge",
            "Catch 5 Pokémon.",
            "catching",
            "catch_any",
            "*",
            5,
            normalized,
            List.of(
                "give {player} cobblemon:poke_ball 5"
            )
        );

        quest.enabled = false;

        List<QuestDefinition> updated =
            new ArrayList<>(QUESTS);

        updated.add(quest);

        return commit(updated)
            ? quest
            : null;
    }

    // Preserve the original chest menu method.

    public static synchronized QuestDefinition
            createTemplateQuest() {

        return createQuest("daily");
    }

    // Duplicate the complete definition, including
    // conditions, requirements and reward commands.

    public static synchronized QuestDefinition duplicateQuest(
            String id) {

        QuestDefinition original = get(id);

        if (original == null
                || !configurationReady) {

            return null;
        }

        QuestDefinition duplicate =
            copyQuest(original);

        duplicate.id = newQuestId();

        duplicate.title =
            original.title + " (Copy)";

        duplicate.enabled = false;

        List<QuestDefinition> updated =
            new ArrayList<>(QUESTS);

        updated.add(duplicate);

        return commit(updated)
            ? duplicate
            : null;
    }

    // Replace a quest without changing its ID.
    // Full editor validation will be added separately.

    public static synchronized boolean replaceQuest(
            String id,
            QuestDefinition replacement) {

        if (id == null
                || replacement == null
                || !configurationReady) {

            return false;
        }

        if (!id.equals(replacement.id)) {

            return false;
        }

        if (replacement.title == null
                || replacement.title.isBlank()
                || replacement.required < 1
                || replacement.selectionWeight < 0
                || normalizePeriod(
                    replacement.period) == null) {

            return false;
        }

        List<QuestDefinition> updated =
            new ArrayList<>(QUESTS);

        for (int i = 0; i < updated.size(); i++) {

            if (id.equals(updated.get(i).id)) {

                QuestDefinition copy =
                    copyQuest(replacement);

                copy.period =
                    normalizePeriod(copy.period);

                updated.set(i, copy);

                return commit(updated);
            }
        }

        return false;
    }

    public static synchronized boolean setEnabled(
            String id,
            boolean enabled) {

        QuestDefinition original = get(id);

        if (original == null) {

            return false;
        }

        QuestDefinition updated =
            copyQuest(original);

        updated.enabled = enabled;

        return replaceQuest(id, updated);
    }

    // Preserve compatibility with the chest menu.

    public static synchronized void toggle(
            String id) {

        QuestDefinition quest = get(id);

        if (quest != null) {

            setEnabled(id, !quest.enabled);
        }
    }

    public static synchronized void adjustRequired(
            String id,
            int delta) {

        QuestDefinition original = get(id);

        if (original == null) {

            return;
        }

        QuestDefinition updated =
            copyQuest(original);

        updated.required = (int) Math.max(
            1L,
            Math.min(
                9999L,
                (long) updated.required + delta
            )
        );

        replaceQuest(id, updated);
    }

    // Remove only the quest definition.
    // Existing player progress is not deleted.

    public static synchronized boolean deleteQuest(
            String id) {

        if (get(id) == null
                || !configurationReady) {

            return false;
        }

        List<QuestDefinition> updated =
            new ArrayList<>(QUESTS);

        updated.removeIf(q -> q.id.equals(id));

        return commit(updated);
    }

    private static List<QuestDefinition> defaultQuests() {

        List<QuestDefinition> list =
            new ArrayList<>();

        list.add(new QuestDefinition(
            "daily_any_5",
            "The Pokédex Won't Fill Itself",
            "Catch any 5 Pokémon.",
            "catching", "catch_any", "*",
            5, "daily",
            List.of(
                "give {player} cobblemon:poke_ball 5"
            )
        ));

        list.add(new QuestDefinition(
            "daily_any_10",
            "Gotta Catch a Few More",
            "Catch any 10 Pokémon.",
            "catching", "catch_any", "*",
            10, "daily",
            List.of(
                "give {player} cobblemon:great_ball 5"
            )
        ));

        list.add(new QuestDefinition(
            "daily_fire_10",
            "Fire Force Recruitment",
            "Catch 10 Fire-type Pokémon.",
            "catching", "catch_type", "fire",
            10, "daily",
            List.of(
                "give {player} cobblemon:poke_ball 10"
            )
        ));

        list.add(new QuestDefinition(
            "daily_pikachu_5",
            "Pika-Perfect",
            "Catch 5 Pikachu.",
            "catching", "catch_species", "pikachu",
            5, "daily",
            List.of(
                "give {player} cobblemon:great_ball 5"
            )
        ));

        QuestDefinition dailySpeciesChoice =
            new QuestDefinition(
                "daily_pikachu_or_charmander_10",
                "Pick Your Partner",
                "Catch 10 Pikachu or Charmander.",
                "catching", "catch_species", "*",
                10, "daily",
                List.of(
                    "give {player} cobblemon:great_ball 5"
                )
            );

        dailySpeciesChoice.conditions.add(
            new QuestCondition(
                "species",
                List.of(
                    "cobblemon:pikachu",
                    "cobblemon:charmander"
                )
            )
        );

        list.add(dailySpeciesChoice);

        QuestDefinition dailyTypeChoice =
            new QuestDefinition(
                "daily_water_or_fire_10",
                "Elemental Exchange",
                "Catch 10 Water- or Fire-type Pokémon.",
                "catching", "catch_species", "*",
                10, "daily",
                List.of(
                    "give {player} cobblemon:poke_ball 10"
                )
            );

        dailyTypeChoice.conditions.add(
            new QuestCondition(
                "type",
                List.of("water", "fire")
            )
        );

        list.add(dailyTypeChoice);

        QuestDefinition dailyMixedAny =
            new QuestDefinition(
                "daily_pikachu_or_fire_10",
                "Static or Scorch",
                "Catch 10 Pokémon matching either condition.",
                "catching", "catch_species", "*",
                10, "daily",
                List.of(
                    "give {player} minecraft:emerald 5"
                )
            );

        dailyMixedAny.matchMode = "ANY";

        dailyMixedAny.conditions.add(
            new QuestCondition(
                "species",
                List.of("cobblemon:pikachu")
            )
        );

        dailyMixedAny.conditions.add(
            new QuestCondition(
                "type",
                List.of("fire")
            )
        );

        list.add(dailyMixedAny);

        QuestDefinition dailyMixedAll =
            new QuestDefinition(
                "daily_fire_species_5",
                "Flame Team",
                "Catch 5 Fire-type Pokémon from "
                    + "the configured species list.",
                "catching", "catch_species", "*",
                5, "daily",
                List.of(
                    "give {player} minecraft:blaze_powder 8"
                )
            );

        dailyMixedAll.matchMode = "ALL";

        dailyMixedAll.conditions.add(
            new QuestCondition(
                "species",
                List.of(
                    "cobblemon:charmander",
                    "cobblemon:vulpix"
                )
            )
        );

        dailyMixedAll.conditions.add(
            new QuestCondition(
                "type",
                List.of("fire")
            )
        );

        list.add(dailyMixedAll);

        QuestDefinition retrieval =
            new QuestDefinition(
                "daily_iron_delivery_16",
                "Iron for the Forge",
                "Turn in 16 Iron Ingots.",
                "retrieval", "retrieval", "*",
                16, "daily",
                List.of(
                    "give {player} minecraft:emerald 5"
                )
            );

        retrieval.itemRequirements.add(
            new ItemRequirement(
                "minecraft:iron_ingot", 16
            )
        );

        list.add(retrieval);

        list.add(new QuestDefinition(
            "daily_battle_3",
            "One Punch Trainer",
            "Win 3 Pokémon battles.",
            "battling", "battle_win", "*",
            3, "daily",
            List.of(
                "give {player} minecraft:emerald 3"
            )
        ));

        list.add(new QuestDefinition(
            "daily_walk_500",
            "Journey Before Destination",
            "Travel 500 blocks on foot.",
            "exploration", "walk_blocks", "*",
            500, "daily",
            List.of(
                "give {player} minecraft:bread 8"
            )
        ));

        list.add(new QuestDefinition(
            "daily_mine_32",
            "Resource Gathering Arc",
            "Break 32 blocks.",
            "gathering", "block_break", "*",
            32, "daily",
            List.of(
                "give {player} minecraft:iron_ingot 3"
            )
        ));

        list.add(new QuestDefinition(
            "weekly_catch_50",
            "The Long Pokédex Grind",
            "Catch 50 Pokémon this week.",
            "catching", "catch_any", "*",
            50, "weekly",
            List.of(
                "give {player} cobblemon:ultra_ball 10"
            )
        ));

        list.add(new QuestDefinition(
            "weekly_battle_15",
            "Tournament Season",
            "Win 15 Pokémon battles this week.",
            "battling", "battle_win", "*",
            15, "weekly",
            List.of(
                "give {player} minecraft:emerald 16"
            )
        ));

        list.add(new QuestDefinition(
            "weekly_walk_3000",
            "The Scenic Route",
            "Travel 3,000 blocks on foot this week.",
            "exploration", "walk_blocks", "*",
            3000, "weekly",
            List.of(
                "give {player} minecraft:gold_ingot 5"
            )
        ));

        list.add(new QuestDefinition(
            "weekly_mine_256",
            "Deep Pockets",
            "Break 256 blocks this week.",
            "gathering", "block_break", "*",
            256, "weekly",
            List.of(
                "give {player} minecraft:diamond 2"
            )
        ));

        list.add(new QuestDefinition(
            "weekly_catch_water_25",
            "Tidepool Research",
            "Catch 25 Water-type Pokémon this week.",
            "catching", "catch_type", "water",
            25, "weekly",
            List.of(
                "give {player} cobblemon:ultra_ball 5"
            )
        ));

        return list;
    }
}
