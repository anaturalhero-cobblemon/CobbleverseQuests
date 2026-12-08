package com.cobbleverse.quests.data;

import com.cobbleverse.quests.CobbleverseQuests;
import com.cobbleverse.quests.config.QuestConfig;
import com.cobbleverse.quests.config.QuestDefinition;
import com.cobbleverse.quests.config.RotationSettings;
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
    private static boolean ready;

    private QuestRotationStore() {}

public static synchronized void load() {
    RotationSettings.load();
    ready = false;
        try {
            state = new RotationState();
            Files.createDirectories(FILE.getParent());
            if (Files.exists(FILE)) {
                try (Reader reader = Files.newBufferedReader(FILE)) {
                    RotationState loaded = GSON.fromJson(reader, RotationState.class);
                    if (loaded == null) throw new IllegalStateException("Empty rotation file");
                    state = loaded;
                }
            }
            if (state.dailyIds == null) state.dailyIds = new ArrayList<>();
            if (state.weeklyIds == null) state.weeklyIds = new ArrayList<>();
            if (state.dailyHistory == null) state.dailyHistory = new ArrayList<>();
            if (state.weeklyHistory == null) state.weeklyHistory = new ArrayList<>();
ready = true;

if (!applyConfiguredCounts()) {
    CobbleverseQuests.LOGGER.warn(
        "Could not apply configured quest rotation counts."
    );
}
        } catch (Exception exception) {
            CobbleverseQuests.LOGGER.error("Could not load quest rotation state.", exception);
        }
    }

    /** Re-check the date keys; selections only change when their reset boundary passes. */
    public static synchronized void refresh() {
        if (!ready || !QuestConfig.isReady()) return;
        LocalDate today = LocalDate.now(RESET_ZONE);
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        String dailyKey = today.toString();
        String weeklyKey = monday.toString();
        boolean changed = false;

        if (!dailyKey.equals(state.dailyKey)) {
            state.dailyIds = choose("daily");
            state.dailyHistory = new ArrayList<>(state.dailyIds);
            state.dailyKey = dailyKey;
            changed = true;
        }
        if (!weeklyKey.equals(state.weeklyKey)) {
            state.weeklyIds = choose("weekly");
            state.weeklyHistory = new ArrayList<>(state.weeklyIds);
            state.weeklyKey = weeklyKey;
            changed = true;
        }
        if (QuestConfig.isReady()) {
            changed |= pruneDisabled(state.dailyIds, state.dailyHistory);
            changed |= pruneDisabled(state.weeklyIds, state.weeklyHistory);
        }
        if (changed) save();
    }

public static synchronized boolean reloadSettings() {

    if (!RotationSettings.load()) {
        return false;
    }

    return applyConfiguredCounts();
}

public static synchronized boolean applyConfiguredCounts() {

    refresh();

    if (!ready || !QuestConfig.isReady()) {
        return false;
    }

    List<String> oldDaily =
        new ArrayList<>(state.dailyIds);

    List<String> oldWeekly =
        new ArrayList<>(state.weeklyIds);

    List<String> oldDailyHistory =
        new ArrayList<>(state.dailyHistory);

    List<String> oldWeeklyHistory =
        new ArrayList<>(state.weeklyHistory);

    boolean changed = resizeRotation(
        "daily",
        state.dailyIds,
        state.dailyHistory
    );

    changed |= resizeRotation(
        "weekly",
        state.weeklyIds,
        state.weeklyHistory
    );

    if (!changed) {
        return true;
    }

    if (persist()) {
        return true;
    }

    state.dailyIds = oldDaily;
    state.weeklyIds = oldWeekly;
    state.dailyHistory = oldDailyHistory;
    state.weeklyHistory = oldWeeklyHistory;

    return false;
}

private static boolean resizeRotation(
        String period,
        List<String> ids,
        List<String> history) {

    int limit = RotationSettings.countFor(period);

    boolean changed = false;

    for (String id : ids) {
        if (!history.contains(id)) {
            history.add(id);
            changed = true;
        }
    }

    while (ids.size() > limit) {
        ids.remove(ids.size() - 1);
        changed = true;
    }

    if (ids.size() < limit) {

        List<String> additional = chooseAdditional(
            period,
            ids,
            limit - ids.size()
        );

        for (String id : additional) {

            ids.add(id);

            if (!history.contains(id)) {
                history.add(id);
            }

            changed = true;
        }
    }

    return changed;
}


    private static boolean pruneDisabled(List<String> ids, List<String> history) {
        boolean changed = false;
        for (String id : ids) if (!history.contains(id)) { history.add(id); changed = true; }
        return ids.removeIf(id -> { QuestDefinition q = QuestConfig.get(id); return q == null || !q.enabled; }) || changed;
    }

private static List<String> choose(String period) {
    return chooseAdditional(
        period,
        List.of(),
        RotationSettings.countFor(period)
    );
}

private static List<String> chooseAdditional(
        String period,
        List<String> excluded,
        int count) {

    List<QuestDefinition> pool = new ArrayList<>();

    for (QuestDefinition quest : QuestConfig.all()) {
        if (quest.enabled
                && period.equalsIgnoreCase(quest.period)
                && quest.selectionWeight > 0
                && !excluded.contains(quest.id)) {
            pool.add(quest);
        }
    }

    List<String> selected = new ArrayList<>();

    while (!pool.isEmpty() && selected.size() < count) {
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

        if (!ready || questId == null || questId.isBlank()) {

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
            || state.weeklyIds.contains(questId)
            || state.dailyHistory.contains(questId)
            || state.weeklyHistory.contains(questId);
    }


    public static synchronized List<QuestDefinition> daily() {
        refresh();
        return ready ? resolve(state.dailyIds) : List.of();
    }

    public static synchronized List<QuestDefinition> weekly() {
        refresh();
        return ready ? resolve(state.weeklyIds) : List.of();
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

        refresh();

        List<QuestDefinition> result =
            new ArrayList<>();

        if (ready) {

            result.addAll(resolve(state.dailyIds));
            result.addAll(resolve(state.weeklyIds));
        }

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

    public static synchronized boolean forceActivate(QuestDefinition quest) {
        refresh();
        if (!ready || !QuestConfig.isReady() || quest == null || !quest.enabled) return false;
        boolean daily = "daily".equals(quest.period);
        if (!daily && !"weekly".equals(quest.period)) return false;
        List<String> ids = daily ? state.dailyIds : state.weeklyIds;
        List<String> history = daily ? state.dailyHistory : state.weeklyHistory;
if (resolve(ids).size() >= RotationSettings.countFor(quest.period)
        || resolve(ids).stream().anyMatch(q -> q.id.equals(quest.id))) {
    return false;
}
        List<String> old = new ArrayList<>(ids);
        List<String> oldHistory = new ArrayList<>(history);
        for (String id : old) if (!history.contains(id)) history.add(id);
        ids.removeIf(id -> { QuestDefinition q = QuestConfig.get(id); return q == null || !q.enabled; });
        ids.add(quest.id);
        if (!history.contains(quest.id)) history.add(quest.id);
        if (persist()) return true;
        ids.clear(); ids.addAll(old);
        history.clear(); history.addAll(oldHistory);
        return false;
    }

    public static synchronized void save() { if (ready && !persist()) ready = false; }

    private static boolean persist() {
        try {
            Files.createDirectories(FILE.getParent());
            Path temp = Files.createTempFile(FILE.getParent(), "rotation", ".tmp");
            try {
                try (Writer writer = Files.newBufferedWriter(temp)) { GSON.toJson(state, writer); }
                try { Files.move(temp, FILE, java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
                catch (java.nio.file.AtomicMoveNotSupportedException e) { Files.move(temp, FILE, java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
            } finally { Files.deleteIfExists(temp); }
            return true;
        } catch (Exception exception) {
            CobbleverseQuests.LOGGER.error("Could not save quest rotation state.", exception);
            return false;
        }
    }

    private static final class RotationState {
        List<String> dailyHistory = new ArrayList<>();
        List<String> weeklyHistory = new ArrayList<>();
        String dailyKey = "";
        String weeklyKey = "";
        List<String> dailyIds = new ArrayList<>();
        List<String> weeklyIds = new ArrayList<>();
    }
}
