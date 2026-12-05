package com.cobbleverse.quests.config;

import com.cobbleverse.quests.CobbleverseQuests;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class QuestConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type LIST_TYPE = new TypeToken<List<QuestDefinition>>() {}.getType();
    private static final Path DIRECTORY = FabricLoader.getInstance().getConfigDir().resolve("cobbleverse-quests");
    private static final Path FILE = DIRECTORY.resolve("quests.json");
    private static final List<QuestDefinition> QUESTS = new ArrayList<>();

    private QuestConfig() {}

    public static synchronized void load() {
        try {
            Files.createDirectories(DIRECTORY);
            if (Files.notExists(FILE)) {
                QUESTS.clear();
                QUESTS.addAll(defaultQuests());
                save();
                return;
            }
            try (Reader reader = Files.newBufferedReader(FILE)) {
                List<QuestDefinition> loaded = GSON.fromJson(reader, LIST_TYPE);
                QUESTS.clear();
                if (loaded != null) QUESTS.addAll(loaded);
            }

            // Add newly introduced built-in templates to existing configs without
            // overwriting any quest definitions the server owner has already edited.
            boolean addedDefaults = false;
            for (QuestDefinition defaultQuest : defaultQuests()) {
                if (QUESTS.stream().noneMatch(existing -> existing.id.equals(defaultQuest.id))) {
                    QUESTS.add(defaultQuest);
                    addedDefaults = true;
                }
            }
            if (addedDefaults) save();

            CobbleverseQuests.LOGGER.info("Loaded {} quest definitions.", QUESTS.size());
        } catch (Exception exception) {
            CobbleverseQuests.LOGGER.error("Could not load quest configuration.", exception);
        }
    }

    public static synchronized void save() {
        try {
            Files.createDirectories(DIRECTORY);
            try (Writer writer = Files.newBufferedWriter(FILE)) {
                GSON.toJson(QUESTS, LIST_TYPE, writer);
            }
        } catch (Exception exception) {
            CobbleverseQuests.LOGGER.error("Could not save quest configuration.", exception);
        }
    }

    public static synchronized List<QuestDefinition> all() { return List.copyOf(QUESTS); }
    public static synchronized List<QuestDefinition> enabled() { return QUESTS.stream().filter(q -> q.enabled).toList(); }
    public static synchronized QuestDefinition get(String id) { return QUESTS.stream().filter(q -> q.id.equals(id)).findFirst().orElse(null); }

    public static synchronized void toggle(String id) {
        QuestDefinition quest = get(id);
        if (quest != null) { quest.enabled = !quest.enabled; save(); }
    }

    public static synchronized void adjustRequired(String id, int delta) {
        QuestDefinition quest = get(id);
        if (quest != null) { quest.required = Math.max(1, Math.min(9999, quest.required + delta)); save(); }
    }

    public static synchronized QuestDefinition createTemplateQuest() {
        int index = 1;
        while (get("admin_created_" + index) != null) index++;
        QuestDefinition quest = new QuestDefinition(
            "admin_created_" + index,
            "New Catching Challenge " + index,
            "Catch 5 Pokémon.",
            "daily", "catch_any", "*", 5, "daily",
            List.of("give {player} cobblemon:poke_ball 5")
        );
        QUESTS.add(quest);
        save();
        return quest;
    }

    private static List<QuestDefinition> defaultQuests() {
        List<QuestDefinition> list = new ArrayList<>();
        list.add(new QuestDefinition("daily_any_5", "The Pokédex Won't Fill Itself", "Catch any 5 Pokémon.", "catching", "catch_any", "*", 5, "daily", List.of("give {player} cobblemon:poke_ball 5")));
        list.add(new QuestDefinition("daily_any_10", "Gotta Catch a Few More", "Catch any 10 Pokémon.", "catching", "catch_any", "*", 10, "daily", List.of("give {player} cobblemon:great_ball 5")));
        list.add(new QuestDefinition("daily_fire_10", "Fire Force Recruitment", "Catch 10 Fire-type Pokémon.", "catching", "catch_type", "fire", 10, "daily", List.of("give {player} cobblemon:poke_ball 10")));
        list.add(new QuestDefinition("daily_pikachu_5", "Pika-Perfect", "Catch 5 Pikachu.", "catching", "catch_species", "pikachu", 5, "daily", List.of("give {player} cobblemon:great_ball 5")));
        QuestDefinition dailySpeciesChoice = new QuestDefinition("daily_pikachu_or_charmander_10", "Pick Your Partner", "Catch 10 Pikachu or Charmander.", "catching", "catch_species", "*", 10, "daily", List.of("give {player} cobblemon:great_ball 5"));
        dailySpeciesChoice.conditions.add(new QuestCondition("species", List.of("cobblemon:pikachu", "cobblemon:charmander")));
        list.add(dailySpeciesChoice);
        QuestDefinition dailyTypeChoice = new QuestDefinition("daily_water_or_fire_10", "Elemental Exchange", "Catch 10 Water- or Fire-type Pokémon.", "catching", "catch_species", "*", 10, "daily", List.of("give {player} cobblemon:poke_ball 10"));
        dailyTypeChoice.conditions.add(new QuestCondition("type", List.of("water", "fire")));
        list.add(dailyTypeChoice);
        QuestDefinition dailyMixedAny = new QuestDefinition("daily_pikachu_or_fire_10", "Static or Scorch", "Catch 10 Pokémon matching either condition.", "catching", "catch_species", "*", 10, "daily", List.of("give {player} minecraft:emerald 5"));
        dailyMixedAny.matchMode = "ANY";
        dailyMixedAny.conditions.add(new QuestCondition("species", List.of("cobblemon:pikachu")));
        dailyMixedAny.conditions.add(new QuestCondition("type", List.of("fire")));
        list.add(dailyMixedAny);
        QuestDefinition dailyMixedAll = new QuestDefinition("daily_fire_species_5", "Flame Team", "Catch 5 Fire-type Pokémon from the configured species list.", "catching", "catch_species", "*", 5, "daily", List.of("give {player} minecraft:blaze_powder 8"));
        dailyMixedAll.matchMode = "ALL";
        dailyMixedAll.conditions.add(new QuestCondition("species", List.of("cobblemon:charmander", "cobblemon:vulpix")));
        dailyMixedAll.conditions.add(new QuestCondition("type", List.of("fire")));
        list.add(dailyMixedAll);
        QuestDefinition retrieval = new QuestDefinition("daily_iron_delivery_16", "Iron for the Forge", "Turn in 16 Iron Ingots.", "retrieval", "retrieval", "*", 16, "daily", List.of("give {player} minecraft:emerald 5"));
        retrieval.itemRequirements.add(new ItemRequirement("minecraft:iron_ingot", 16));
        list.add(retrieval);
        list.add(new QuestDefinition("daily_battle_3", "One Punch Trainer", "Win 3 Pokémon battles.", "battling", "battle_win", "*", 3, "daily", List.of("give {player} minecraft:emerald 3")));
        list.add(new QuestDefinition("daily_walk_500", "Journey Before Destination", "Travel 500 blocks on foot.", "exploration", "walk_blocks", "*", 500, "daily", List.of("give {player} minecraft:bread 8")));
        list.add(new QuestDefinition("daily_mine_32", "Resource Gathering Arc", "Break 32 blocks.", "gathering", "block_break", "*", 32, "daily", List.of("give {player} minecraft:iron_ingot 3")));
        list.add(new QuestDefinition("weekly_catch_50", "The Long Pokédex Grind", "Catch 50 Pokémon this week.", "catching", "catch_any", "*", 50, "weekly", List.of("give {player} cobblemon:ultra_ball 10")));
        list.add(new QuestDefinition("weekly_battle_15", "Tournament Season", "Win 15 Pokémon battles this week.", "battling", "battle_win", "*", 15, "weekly", List.of("give {player} minecraft:emerald 16")));
        list.add(new QuestDefinition("weekly_walk_3000", "The Scenic Route", "Travel 3,000 blocks on foot this week.", "exploration", "walk_blocks", "*", 3000, "weekly", List.of("give {player} minecraft:gold_ingot 5")));
        list.add(new QuestDefinition("weekly_mine_256", "Deep Pockets", "Break 256 blocks this week.", "gathering", "block_break", "*", 256, "weekly", List.of("give {player} minecraft:diamond 2")));
        list.add(new QuestDefinition("weekly_catch_water_25", "Tidepool Research", "Catch 25 Water-type Pokémon this week.", "catching", "catch_type", "water", 25, "weekly", List.of("give {player} cobblemon:ultra_ball 5")));
        return list;
    }
}
