package com.cobbleverse.quests.data;

import com.cobbleverse.quests.CobbleverseQuests;
import com.cobbleverse.quests.config.QuestConfig;
import com.cobbleverse.quests.config.QuestDefinition;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Global quest rotation. The selected IDs are saved to disk so a server restart
 * does not cause a new draw. Reset dates use America/Los_Angeles (PST/PDT).
 */
public final class QuestRotationStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir()
        .resolve("cobbleverse-quests/rotation.json");
    private static final ZoneId RESET_ZONE = ZoneId.of("America/Los_Angeles");
    private static final Random RANDOM = new Random();

    private static RotationState state = new RotationState();

    private QuestRotationStore() {}

    public static synchronized void load() {
        try {
            Files.createDirectories(FILE.getParent());
            if (Files.exists(FILE)) {
                try (Reader reader = Files.newBufferedReader(FILE)) {
                    RotationState loaded = GSON.fromJson(reader, RotationState.class);
                    if (loaded != null) state = loaded;
                }
            }
            if (state.dailyIds == null) state.dailyIds = new ArrayList<>();
            if (state.weeklyIds == null) state.weeklyIds = new ArrayList<>();
            refresh();
        } catch (Exception exception) {
            CobbleverseQuests.LOGGER.error("Could not load quest rotation state.", exception);
        }
    }

    /** Re-check the date keys; selections only change when their reset boundary passes. */
    public static synchronized void refresh() {
        LocalDate today = LocalDate.now(RESET_ZONE);
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        String dailyKey = today.toString();
        String weeklyKey = monday.toString();
        boolean changed = false;

        if (!dailyKey.equals(state.dailyKey)) {
            state.dailyIds = choose("daily");
            state.dailyKey = dailyKey;
            changed = true;
        }
        if (!weeklyKey.equals(state.weeklyKey)) {
            state.weeklyIds = choose("weekly");
            state.weeklyKey = weeklyKey;
            changed = true;
        }
        if (changed) save();
    }

    private static List<String> choose(String period) {
        List<QuestDefinition> pool = new ArrayList<>();
        for (QuestDefinition quest : QuestConfig.all()) {
            if (quest.enabled && period.equalsIgnoreCase(quest.period)
                && quest.selectionWeight > 0) {
                pool.add(quest);
            }
        }

        List<String> selected = new ArrayList<>();
        while (!pool.isEmpty() && selected.size() < 5) {
            long totalWeight = 0;
            for (QuestDefinition quest : pool) {
                totalWeight += Math.max(0, quest.selectionWeight);
            }
            if (totalWeight <= 0) break;

            long roll = (long) (RANDOM.nextDouble() * totalWeight);
            QuestDefinition chosen = null;
            for (QuestDefinition quest : pool) {
                roll -= Math.max(0, quest.selectionWeight);
                if (roll < 0) {
                    chosen = quest;
                    break;
                }
            }
            if (chosen == null) chosen = pool.get(pool.size() - 1);
            selected.add(chosen.id);
            pool.remove(chosen); // no duplicates in a rotation
        }
        return selected;
    }

    /**
     * Checks whether a quest ID belongs to the
     * current daily or weekly rotation.
     *
     * Disabled quests remain protected until
     * their selected rotation expires.
     *
     * This method does not remove selected IDs,
     * reset player progress or force a new draw.
     */
    public static synchronized boolean isSelectedInCurrentRotation(
            String questId) {

        // Fail closed for invalid quest IDs.

        if (questId == null || questId.isBlank()) {

            return true;
        }

        // Apply normal daily and weekly reset
        // boundaries before checking membership.

        refresh();

        // Unknown rotation membership must not
        // authorize requirement changes.

        if (state.dailyIds == null
                || state.weeklyIds == null) {

            return true;
        }

        return state.dailyIds.contains(questId)
            || state.weeklyIds.contains(questId);
    }


    public static synchronized List<QuestDefinition> daily() {
        refresh();
        return resolve(state.dailyIds);
    }

    public static synchronized List<QuestDefinition> weekly() {
        refresh();
        return resolve(state.weeklyIds);
    }

    public static synchronized List<QuestDefinition> events() {

    long now = QuestSchedule.now();

    return QuestConfig.all()
        .stream()
        .filter(q ->
            QuestSchedule.isEventActive(q, now))
        .toList();
}

public static synchronized List<QuestDefinition> active() {

    List<QuestDefinition> result =
        new ArrayList<>(daily());

    result.addAll(weekly());
    result.addAll(events());

    return List.copyOf(result);
}

    private static List<QuestDefinition> resolve(List<String> ids) {
        List<QuestDefinition> result = new ArrayList<>();
        if (ids == null) return result;
        for (String id : ids) {
            QuestDefinition quest = QuestConfig.get(id);
            if (quest != null && quest.enabled) result.add(quest);
        }
        return List.copyOf(result);
    }

    public static synchronized void save() {
        try {
            Files.createDirectories(FILE.getParent());
            try (Writer writer = Files.newBufferedWriter(FILE)) {
                GSON.toJson(state, writer);
            }
        } catch (Exception exception) {
            CobbleverseQuests.LOGGER.error("Could not save quest rotation state.", exception);
        }
    }

    private static final class RotationState {
        String dailyKey = "";
        String weeklyKey = "";
        List<String> dailyIds = new ArrayList<>();
        List<String> weeklyIds = new ArrayList<>();
    }
}
