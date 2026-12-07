
package com.cobbleverse.quests.data;

import com.cobbleverse.quests.CobbleverseQuests;
import com.cobbleverse.quests.config.QuestDefinition;
import com.cobbleverse.quests.notification.QuestNotifications;
import com.cobbleverse.quests.config.QuestMatcher;
import com.cobbleverse.quests.config.ItemRequirement;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.server.MinecraftServer;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;

import java.io.Reader;
import java.io.Writer;
import java.io.IOException;

import java.lang.reflect.Type;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.AtomicMoveNotSupportedException;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.WeekFields;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class ProgressStore {

    private static final Gson GSON =
        new GsonBuilder()
            .setPrettyPrinting()
            .create();

    private static final Type MAP_TYPE =
        new TypeToken<Map<String, PlayerProgress>>() {}
            .getType();

    private static final Path FILE =
        FabricLoader.getInstance()
            .getConfigDir()
            .resolve(
                "cobbleverse-quests/player-progress.json"
            );

    private static final Path BACKUP =
        FILE.resolveSibling(
            "player-progress.json.bak"
        );

    private static final ZoneId RESET_ZONE =
        ZoneId.of("America/Los_Angeles");

    private static final Map<UUID, PlayerProgress> DATA =
        new ConcurrentHashMap<>();

    private static final Map<UUID, Vec3d> LAST_POSITIONS =
        new ConcurrentHashMap<>();

    private static MinecraftServer server;

   private static boolean progressReady = false;

// Ordinary progress can be saved in batches.
// Critical transactions continue to save immediately.

private static boolean progressDirty = false;

    private ProgressStore() {}

    // --------------------------------------------------
    // SERVER AND READINESS
    // --------------------------------------------------

    public static void setServer(
            MinecraftServer value) {

        server = value;
    }

    public static synchronized boolean isReady() {

        return progressReady;
    }

    // --------------------------------------------------
    // SAFE PROGRESS LOADING
    // --------------------------------------------------

public static synchronized void load() {

    progressReady = false;

    progressDirty = false;

    LAST_POSITIONS.clear();

        Map<UUID, PlayerProgress> temporary =
            new LinkedHashMap<>();

        try {

            Files.createDirectories(
                FILE.getParent()
            );

            if (Files.notExists(FILE)) {

                // Do not silently start over when
                // a previous progress backup exists.

                if (!Files.notExists(BACKUP)) {

                    throw new IOException(
                        "Progress file is missing but "
                            + "a backup exists. "
                            + "Manual recovery is required."
                    );
                }

            } else {

                try (
                    Reader reader =
                        Files.newBufferedReader(FILE)
                ) {

                    Map<String, PlayerProgress> loaded =
                        GSON.fromJson(
                            reader,
                            MAP_TYPE
                        );

                    if (loaded == null) {

                        throw new IOException(
                            "Progress document is empty "
                                + "or invalid."
                        );
                    }

                    for (
                        Map.Entry<String, PlayerProgress>
                            entry : loaded.entrySet()
                    ) {

                        UUID uuid =
                            UUID.fromString(
                                entry.getKey()
                            );

                        PlayerProgress progress =
                            entry.getValue();

                        if (progress == null) {

                            throw new IOException(
                                "Missing player progress: "
                                    + uuid
                            );
                        }

                        normalizeProgress(progress);

                        validateProgress(progress);

                        if (temporary.put(
                                uuid,
                                progress) != null) {

                            throw new IOException(
                                "Duplicate player UUID: "
                                    + uuid
                            );
                        }
                    }
                }
            }

            // Replace the in-memory records only
            // after the entire document is loaded.

            DATA.clear();

            DATA.putAll(temporary);

            progressReady = true;

            CobbleverseQuests.LOGGER.info(
                "Loaded quest progress for {} players.",
                DATA.size()
            );

        } catch (Exception exception) {

            progressReady = false;

            CobbleverseQuests.LOGGER.error(
                "Could not load player quest progress. "
                    + "Quest progress, rewards, item "
                    + "turn-ins and progress saves "
                    + "have been disabled.",
                exception
            );
        }
    }

    // --------------------------------------------------
    // LEGACY DATA COMPATIBILITY
    // --------------------------------------------------

    private static void normalizeProgress(
            PlayerProgress progress) {

        if (progress.daily == null) {

            progress.daily = new HashMap<>();
        }

        if (progress.weekly == null) {

            progress.weekly = new HashMap<>();
        }

        if (progress.event == null) {

            progress.event = new HashMap<>();
        }

        if (progress.dailyClaimed == null) {

            progress.dailyClaimed = new HashSet<>();
        }

        if (progress.weeklyClaimed == null) {

            progress.weeklyClaimed = new HashSet<>();
        }

        if (progress.eventClaimed == null) {

            progress.eventClaimed = new HashSet<>();
        }

        if (progress.dailyItemTurnIns == null) {

            progress.dailyItemTurnIns =
                new HashMap<>();
        }

        if (progress.weeklyItemTurnIns == null) {

            progress.weeklyItemTurnIns =
                new HashMap<>();
        }

        if (progress.eventItemTurnIns == null) {

            progress.eventItemTurnIns =
                new HashMap<>();
        }
    }

    // --------------------------------------------------
    // STORED DATA VALIDATION
    // --------------------------------------------------

    private static void validateProgress(
            PlayerProgress progress)
            throws IOException {

        validateCounterMap(progress.daily);

        validateCounterMap(progress.weekly);

        validateCounterMap(progress.event);

        validateClaimedSet(
            progress.dailyClaimed
        );

        validateClaimedSet(
            progress.weeklyClaimed
        );

        validateClaimedSet(
            progress.eventClaimed
        );

        validateItemMap(
            progress.dailyItemTurnIns
        );

        validateItemMap(
            progress.weeklyItemTurnIns
        );

        validateItemMap(
            progress.eventItemTurnIns
        );

        boolean hasDailyRecords =
            !progress.daily.isEmpty()
            || !progress.dailyClaimed.isEmpty()
            || !progress.dailyItemTurnIns.isEmpty();

        boolean hasWeeklyRecords =
            !progress.weekly.isEmpty()
            || !progress.weeklyClaimed.isEmpty()
            || !progress.weeklyItemTurnIns.isEmpty();

        if (hasDailyRecords) {

            if (progress.dailyStamp == null
                    || progress.dailyStamp.isBlank()) {

                throw new IOException(
                    "Daily progress has no reset stamp."
                );
            }

            LocalDate.parse(progress.dailyStamp);
        }

        if (hasWeeklyRecords) {

            if (progress.weeklyStamp == null
                    || !progress.weeklyStamp.matches(
                        "[0-9]{4}-W([1-9]|[1-4][0-9]|5[0-3])"
                    )) {

                throw new IOException(
                    "Invalid weekly progress reset stamp."
                );
            }
        }
    }

    private static void validateCounterMap(
            Map<String, Integer> counters)
            throws IOException {

        for (
            Map.Entry<String, Integer> entry
                : counters.entrySet()
        ) {

            if (entry.getKey() == null
                    || entry.getKey().isBlank()
                    || entry.getValue() == null
                    || entry.getValue() < 0) {

                throw new IOException(
                    "Invalid stored progress counter."
                );
            }
        }
    }

    private static void validateClaimedSet(
            Set<String> claims)
            throws IOException {

        for (String id : claims) {

            if (id == null || id.isBlank()) {

                throw new IOException(
                    "Invalid stored reward claim."
                );
            }
        }
    }

    private static void validateItemMap(
            Map<String, Map<String, Integer>> items)
            throws IOException {

        for (
            Map.Entry<String, Map<String, Integer>>
                entry : items.entrySet()
        ) {

            if (entry.getKey() == null
                    || entry.getKey().isBlank()
                    || entry.getValue() == null) {

                throw new IOException(
                    "Invalid stored item turn-in record."
                );
            }

            validateCounterMap(
                entry.getValue()
            );
        }
    }

    // --------------------------------------------------
    // QUEST HISTORY PROTECTION
    // --------------------------------------------------

    public static synchronized boolean hasQuestHistory(
            String questId) {

        // Unknown history must never authorize
        // an administrative objective change.

        if (!progressReady
                || questId == null
                || questId.isBlank()) {

            return true;
        }

        LocalDate now =
            LocalDate.now(RESET_ZONE);

        String today = now.toString();

        WeekFields wf = WeekFields.ISO;

        String thisWeek =
            now.get(wf.weekBasedYear())
                + "-W"
                + now.get(wf.weekOfWeekBasedYear());

        for (PlayerProgress progress : DATA.values()) {

            if (today.equals(progress.dailyStamp)) {

                if (progress.daily.containsKey(questId)
                        || progress.dailyClaimed
                            .contains(questId)
                        || progress.dailyItemTurnIns
                            .containsKey(questId)) {

                    return true;
                }
            }

            if (thisWeek.equals(progress.weeklyStamp)) {

                if (progress.weekly.containsKey(questId)
                        || progress.weeklyClaimed
                            .contains(questId)
                        || progress.weeklyItemTurnIns
                            .containsKey(questId)) {

                    return true;
                }
            }

            if (progress.event.containsKey(questId)
                    || progress.eventClaimed
                        .contains(questId)
                    || progress.eventItemTurnIns
                        .containsKey(questId)) {

                return true;
            }
        }

        return false;
    }

    // --------------------------------------------------
    // PLAYER POSITION TRACKING
    // --------------------------------------------------

public static Vec3d getLastPosition(
        UUID uuid) {

    return LAST_POSITIONS.get(uuid);
}

public static void clearLastPosition(
        UUID uuid) {

    LAST_POSITIONS.remove(uuid);
}

    public static void setLastPosition(
            UUID uuid,
            Vec3d position) {

        LAST_POSITIONS.put(
            uuid,
            position
        );
    }

    // --------------------------------------------------
    // STANDARD QUEST PROGRESS
    // --------------------------------------------------

    public static synchronized void increment(
            ServerPlayerEntity player,
            String objective,
            String target,
            int amount) {

        if (!progressReady || amount <= 0) {

            return;
        }

        PlayerProgress progress =
            get(player.getUuid());

        resetIfNeeded(progress);

        boolean changed = false;
        boolean requiresImmediateSave = false;

        java.util.List<Runnable> completionNotifications =
            new java.util.ArrayList<>();

        for (
            QuestDefinition quest
                : QuestRotationStore.active()
        ) {


            if (!quest.objective.equalsIgnoreCase(
                    objective)) {

                continue;
            }

            // Consecutive battle objectives must use
            // the dedicated battle progress handler.

            if ("battle_win".equalsIgnoreCase(
                    objective)
                    && "CONSECUTIVE".equals(
                        quest.winCondition)) {

                continue;
            }

            if (quest.conditions != null
                    && !quest.conditions.isEmpty()) {

                continue;
            }


            if (!quest.target.equals("*")
                    && !quest.target.equalsIgnoreCase(
                        target)) {

                continue;
            }

            Map<String, Integer> bucket =
                bucket(progress, quest.period);

            int before =
                bucket.getOrDefault(
                    quest.id,
                    0
                );

            if (before >= quest.required) {

                continue;
            }

            int after = (int) Math.min(
                (long) quest.required,
                (long) before + amount
            );

            bucket.put(
                quest.id,
                after
            );

            changed = true;

            if (after == quest.required) {

                final int completedProgress = after;

                completionNotifications.add(() ->
                    QuestNotifications.onProgress(
                        player,
                        quest,
                        before,
                        completedProgress
                    )
                );

            } else {

                QuestNotifications.onProgress(
                    player, quest, before, after
                );
            }

            if (after == quest.required) {

    requiresImmediateSave = true;

    player.sendMessage(
                    Text.literal(
                        "§aQuest complete: §f"
                            + quest.title
                            + " §7— use /quests "
                            + "to claim your reward."
                    ),
                    false
                );
            }
        }

        if (changed) {

            if (requiresImmediateSave) {

                if (saveInternal()) {
                    completionNotifications.forEach(
                        Runnable::run
                    );
                }

            } else {
                markDirty();
            }
        }
    }

    // --------------------------------------------------
    // CONDITIONAL POKEMON PROGRESS
    // --------------------------------------------------

    public static synchronized void incrementPokemonEvent(
            ServerPlayerEntity player,
            String objective,
            String speciesId,
            Set<String> types) {

        if (!progressReady) {
            return;
        }

        PlayerProgress progress =
            get(player.getUuid());

        resetIfNeeded(progress);

        boolean changed = false;
        boolean requiresImmediateSave = false;

        java.util.List<Runnable> completionNotifications =
            new java.util.ArrayList<>();
        
        for (QuestDefinition quest
                : QuestRotationStore.active()) {

            if (quest.objective == null) {
                continue;
            }

            String questObjective =
                quest.objective.trim()
                    .toLowerCase(Locale.ROOT);

            if (!"catch_any".equals(questObjective)
                    && !"catch_species".equals(questObjective)
                    && !"catch_type".equals(questObjective)) {

                continue;
            }

            if (!QuestMatcher.matchesCapture(
                    quest,
                    speciesId,
                    types)) {

                continue;
            }

            Map<String, Integer> bucket =
                bucket(progress, quest.period);

            int before =
                bucket.getOrDefault(
                    quest.id,
                    0
                );

            if (before >= quest.required) {
                continue;
            }

            int after = Math.min(
                quest.required,
                before + 1
            );

            bucket.put(
                quest.id,
                after
            );

            changed = true;

            if (after == quest.required) {

                final int completedProgress = after;

                completionNotifications.add(() ->
                    QuestNotifications.onProgress(
                        player,
                        quest,
                        before,
                        completedProgress
                    )
                );

            } else {

                QuestNotifications.onProgress(
                    player, quest, before, after
                );
            }

            if (after == quest.required) {

                requiresImmediateSave = true;

                player.sendMessage(
                    Text.literal(
                        "§aQuest complete: §f"
                            + quest.title
                            + " §7— use /quests "
                            + "to claim your reward."
                    ),
                    false
                );
            }
        }

        if (changed) {

            if (requiresImmediateSave) {

                if (saveInternal()) {
                    completionNotifications.forEach(
                        Runnable::run
                    );
                }

            } else {
                markDirty();
            }
        }
    }


    // --------------------------------------------------
    // BATTLE QUEST PROGRESS
    // --------------------------------------------------

    public static synchronized void recordBattleResult(
            ServerPlayerEntity player,
            String battleType,
            String speciesId,
            Set<String> types,
            Set<String> rctTrainerIds,
            Set<String> tbcsTrainerIds,
            boolean won,
            boolean forfeited) {

        if (!progressReady || player == null) {
            return;
        }

        PlayerProgress progress =
            get(player.getUuid());

        resetIfNeeded(progress);

        boolean changed = false;
        boolean requiresImmediateSave = false;
        java.util.List<Runnable> completionNotifications =
            new java.util.ArrayList<>();
        
        for (QuestDefinition quest
                : QuestRotationStore.active()) {

            if (quest.objective == null) {
                continue;
            }

            boolean consecutive =
                "CONSECUTIVE".equals(
                    quest.winCondition
                );

            boolean matches = false;

            switch (quest.objective
                    .toLowerCase(Locale.ROOT)) {

                case "battle_win" -> {

                    matches = "*".equals(
                        quest.target
                    );
                }

                case "battle_wild" -> {

                    matches =
                        "wild".equals(battleType)
                        && QuestMatcher.matchesWildBattle(
                            quest,
                            speciesId,
                            types
                        );
                }

                case "battle_trainer" -> {

                    if ("trainer".equals(battleType)) {

                        String source =
                            quest.trainerSource == null
                                ? "ANY"
                                : quest.trainerSource;

                        boolean rctMatch =
                            rctTrainerIds != null
                            && rctTrainerIds.contains(
                                quest.target
                            );

                        boolean tbcsMatch =
                            tbcsTrainerIds != null
                            && tbcsTrainerIds.contains(
                                quest.target
                            );

                        if ("*".equals(quest.target)) {

                            matches = "ANY".equals(source);

                        } else {

                            matches = switch (source) {

                                case "RCT" -> rctMatch;

                                case "TBCS" -> tbcsMatch;

                                case "ANY" ->
                                    rctMatch || tbcsMatch;

                                default -> false;
                            };
                        }
                    }
                }

                default -> {
                    continue;
                }
            }

            if (!matches) {
                continue;
            }

            Map<String, Integer> bucket =
                bucket(progress, quest.period);

            int before = bucket.getOrDefault(
                quest.id,
                0
            );

            // Completed objectives remain completed.

            if (before >= quest.required) {
                continue;
            }

            int after = before;

            if (won) {

                // Preserve legacy general total wins.
                // New objectives and streaks do not
                // advance on forfeited victories.

                boolean legacyTotal =
                    "battle_win".equalsIgnoreCase(
                        quest.objective
                    )
                    && !consecutive;

                if (!forfeited || legacyTotal) {

                    after = Math.min(
                        quest.required,
                        before + 1
                    );
                }

            } else if (consecutive) {

                // Reset matching incomplete streaks
                // after losses or forfeits.

                after = 0;
            }

            if (after == before) {
                continue;
            }

            bucket.put(
                quest.id,
                after
            );

            changed = true;

            if (after == quest.required) {

                final int completedProgress = after;

                completionNotifications.add(() ->
                    QuestNotifications.onProgress(
                        player,
                        quest,
                        before,
                        completedProgress
                    )
                );

            } else {

                QuestNotifications.onProgress(
                    player, quest, before, after
                );
            }

            if (after == quest.required) {

                requiresImmediateSave = true;

                player.sendMessage(
                    Text.literal(
                        "§aQuest complete: §f"
                            + quest.title
                            + " §7— use /quests "
                            + "to claim your reward."
                    ),
                    false
                );

            } else if (consecutive
                    && after == 0
                    && before > 0) {

                requiresImmediateSave = true;

                player.sendMessage(
                    Text.literal(
                        "§cQuest win streak reset: §f"
                            + quest.title
                            + " §7("
                            + before
                            + "/"
                            + quest.required
                            + ")"
                    ),
                    false
                );
            }
        }

        // Save critical battle progress immediately.
        // Batch ordinary battle progress.

        if (changed) {

            if (requiresImmediateSave) {

                if (saveInternal()) {
                    completionNotifications.forEach(
                        Runnable::run
                    );
                }

            } else {
                markDirty();
            }
        }
    }

    // --------------------------------------------------
    // PROGRESS DISPLAY
    // --------------------------------------------------

    public static synchronized String getProgressSummary(
            UUID uuid,
            QuestDefinition quest) {

        if (!progressReady) {

            return "Progress unavailable";
        }

        PlayerProgress progress =
            get(uuid);

        resetIfNeeded(progress);

        if (quest.itemRequirements == null
                || quest.itemRequirements.isEmpty()) {

            return getProgress(uuid, quest)
                + "/"
                + quest.required;
        }

        Map<String, Integer> turnedIn =
            itemBucket(progress, quest.period)
                .getOrDefault(
                    quest.id,
                    Map.of()
                );

        StringBuilder summary =
            new StringBuilder();

        for (
            ItemRequirement requirement
                : quest.itemRequirements
        ) {

            if (requirement == null
                    || requirement.itemId == null) {

                continue;
            }

            if (summary.length() > 0) {

                summary.append(", ");
            }

            int current =
                turnedIn.getOrDefault(
                    requirement.itemId.toLowerCase(
                        Locale.ROOT
                    ),
                    0
                );

            summary.append(
                    requirement.itemId
                )
                .append(": ")
                .append(current)
                .append("/")
                .append(requirement.amount);
        }

        return summary.toString();
    }

    public static synchronized int getProgress(
            UUID uuid,
            QuestDefinition quest) {

        if (!progressReady) {

            return 0;
        }

        PlayerProgress progress =
            get(uuid);

        resetIfNeeded(progress);

        return bucket(
                progress,
                quest.period
            )
            .getOrDefault(
                quest.id,
                0
            );
    }

    public static synchronized boolean isComplete(
            UUID uuid,
            QuestDefinition quest) {

        if (!progressReady) {

            return false;
        }

        PlayerProgress progress =
            get(uuid);

        resetIfNeeded(progress);

        return isComplete(
            progress,
            quest,
            bucket(progress, quest.period)
        );
    }

    public static synchronized boolean isClaimed(
            UUID uuid,
            QuestDefinition quest) {

        if (!progressReady) {

            return false;
        }

        PlayerProgress progress =
            get(uuid);

        resetIfNeeded(progress);

        return claimed(
                progress,
                quest.period
            )
            .contains(quest.id);
    }

    // --------------------------------------------------
    // REWARD CLAIMING
    // --------------------------------------------------

    public static synchronized boolean claim(
            ServerPlayerEntity player,
            QuestDefinition quest) {

        if (!progressReady || server == null) {

            player.sendMessage(
                Text.literal(
                    "§cQuest progress is unavailable. "
                        + "Contact a server administrator."
                ),
                false
            );

            return false;
        }

        if (quest == null
                || QuestRotationStore.active()
                    .stream()
                    .noneMatch(
                        q -> q.id.equals(quest.id)
                    )) {

            return false;
        }

        PlayerProgress progress =
            get(player.getUuid());

        resetIfNeeded(progress);

        Map<String, Integer> bucket =
            bucket(
                progress,
                quest.period
            );

        Set<String> claimed =
            claimed(
                progress,
                quest.period
            );

        if (claimed.contains(quest.id)
                || !isComplete(
                    progress,
                    quest,
                    bucket)) {

            return false;
        }

        claimed.add(quest.id);

        // Persist the claim before executing rewards.

        if (!saveInternal()) {

            claimed.remove(quest.id);

            player.sendMessage(
                Text.literal(
                    "§cCould not save your reward claim. "
                        + "No reward was issued."
                ),
                false
            );

            return false;
        }

        for (String raw : quest.rewardCommands) {

            String command =
                raw.replace(
                    "{player}",
                    player.getName().getString()
                )
                .replace(
                    "{uuid}",
                    player.getUuid().toString()
                );

            try {

                server.getCommandManager()
                    .executeWithPrefix(
                        server.getCommandSource(),
                        command
                    );

            } catch (Exception exception) {

                CobbleverseQuests.LOGGER.error(
                    "Reward command failed for quest {}: {}",
                    quest.id,
                    command,
                    exception
                );
            }
        }

        return true;
    }

    // --------------------------------------------------
    // ITEM TURN-INS
    // --------------------------------------------------

    public static synchronized int turnInItems(
            ServerPlayerEntity player,
            QuestDefinition quest) {

        if (!progressReady) {

            player.sendMessage(
                Text.literal(
                    "§cQuest progress is unavailable. "
                        + "No items were taken."
                ),
                false
            );

            return 0;
        }

        if (quest == null
                || QuestRotationStore.active()
                    .stream()
                    .noneMatch(
                        q -> q.id.equals(quest.id)
                    )) {

            return 0;
        }

        if (quest.itemRequirements == null
                || quest.itemRequirements.isEmpty()) {

            return 0;
        }

        PlayerProgress progress =
            get(player.getUuid());

        resetIfNeeded(progress);

        Map<String, Integer> bucket =
            bucket(
                progress,
                quest.period
            );

        if (claimed(progress, quest.period)
                    .contains(quest.id)
                || isComplete(
                    progress,
                    quest,
                    bucket)) {

            return 0;
        }

        Map<String, Map<String, Integer>> itemRecords =
            itemBucket(
                progress,
                quest.period
            );

        Map<String, Integer> previousTurnIns =
            itemRecords.get(quest.id);

        Map<String, Integer> turnedIn =
            previousTurnIns == null
                ? new HashMap<>()
                : new HashMap<>(previousTurnIns);

        Integer previousProgress =
            bucket.get(quest.id);

        // Preserve original stacks for rollback if
        // progress persistence fails.

        Map<Integer, ItemStack> originalStacks =
            new LinkedHashMap<>();

        int totalRemoved = 0;

        for (
            ItemRequirement requirement
                : quest.itemRequirements
        ) {

            if (requirement == null
                    || requirement.itemId == null
                    || requirement.amount <= 0) {

                continue;
            }

            String wantedId =
                requirement.itemId.toLowerCase(
                    Locale.ROOT
                );

            int already =
                turnedIn.getOrDefault(
                    wantedId,
                    0
                );

            int needed = Math.max(
                0,
                requirement.amount - already
            );

            if (needed == 0) {

                continue;
            }

            int removed = 0;

            for (
                int slot = 0;
                slot < player.getInventory().size()
                    && removed < needed;
                slot++
            ) {

                ItemStack stack =
                    player.getInventory()
                        .getStack(slot);

                if (stack.isEmpty()) {

                    continue;
                }

                String actualId =
                    Registries.ITEM
                        .getId(stack.getItem())
                        .toString();

                if (!actualId.equals(wantedId)) {

                    continue;
                }

                originalStacks.putIfAbsent(
                    slot,
                    stack.copy()
                );

                int take = Math.min(
                    needed - removed,
                    stack.getCount()
                );

                stack.decrement(take);

                removed += take;
            }

            if (removed > 0) {

                turnedIn.put(
                    wantedId,
                    already + removed
                );

                totalRemoved += removed;
            }
        }

        if (totalRemoved == 0) {

            return 0;
        }

        itemRecords.put(
            quest.id,
            turnedIn
        );

        int totalProgress =
            turnedIn.values()
                .stream()
                .mapToInt(Integer::intValue)
                .sum();

        bucket.put(
            quest.id,
            totalProgress
        );

        if (!saveInternal()) {

            // Restore inventory and in-memory
            // progress if the save failed.

            originalStacks.forEach(
                (slot, stack) ->
                    player.getInventory()
                        .setStack(slot, stack)
            );

            if (previousTurnIns == null) {

                itemRecords.remove(quest.id);

            } else {

                itemRecords.put(
                    quest.id,
                    previousTurnIns
                );
            }

            if (previousProgress == null) {

                bucket.remove(quest.id);

            } else {

                bucket.put(
                    quest.id,
                    previousProgress
                );
            }

            player.getInventory().markDirty();

            player.sendMessage(
                Text.literal(
                    "§cCould not save item turn-in "
                        + "progress. Your items "
                        + "have been restored."
                ),
                false
            );

            return 0;
        }

        player.getInventory().markDirty();

        boolean retrievalComplete = isComplete(
            progress,
            quest,
            bucket
        );

        Map<String, Integer> notificationRequirements =
            new HashMap<>();

        for (ItemRequirement requirement
                : quest.itemRequirements) {

            if (requirement == null
                    || requirement.itemId == null
                    || requirement.amount <= 0) {
                continue;
            }

            notificationRequirements.merge(
                requirement.itemId.toLowerCase(
                    Locale.ROOT
                ),
                requirement.amount,
                Math::max
            );
        }

        long requiredTotal = 0;
        long beforeTotal = 0;
        long afterTotal = 0;

        for (Map.Entry<String, Integer> entry
                : notificationRequirements.entrySet()) {

            String itemId = entry.getKey();
            int amount = entry.getValue();

            requiredTotal += amount;

            int previous = previousTurnIns == null
                ? 0
                : previousTurnIns.getOrDefault(itemId, 0);

            beforeTotal += Math.min(
                amount,
                Math.max(0, previous)
            );

            afterTotal += Math.min(
                amount,
                Math.max(
                    0,
                    turnedIn.getOrDefault(itemId, 0)
                )
            );
        }

        int notificationRequired = (int) Math.min(
            Integer.MAX_VALUE,
            requiredTotal
        );

        if (notificationRequired > 0) {

            int notificationBefore = (int) Math.min(
                beforeTotal,
                notificationRequired - 1L
            );

            int notificationAfter = retrievalComplete
                ? notificationRequired
                : (int) Math.min(
                    afterTotal,
                    notificationRequired - 1L
                );

            QuestNotifications.onProgress(
                player,
                quest,
                notificationBefore,
                notificationAfter,
                notificationRequired
            );
        }

        if (retrievalComplete) {

            player.sendMessage(
                Text.literal(
                    "§aRetrieval quest complete: §f"
                        + quest.title
                        + " §7— use /quests "
                        + "to claim your reward."
                ),
                false
            );

        } else {

            player.sendMessage(
                Text.literal(
                    "§aTurned in "
                        + totalRemoved
                        + " required item(s) for §f"
                        + quest.title
                        + "§a."
                ),
                false
            );
        }

        return totalRemoved;
    }

    // --------------------------------------------------
    // COMPLETION CHECKS
    // --------------------------------------------------

    private static boolean isComplete(
            PlayerProgress progress,
            QuestDefinition quest,
            Map<String, Integer> bucket) {

        if (quest.itemRequirements == null
                || quest.itemRequirements.isEmpty()) {

            return bucket.getOrDefault(
                quest.id,
                0
            ) >= quest.required;
        }

        Map<String, Integer> turnedIn =
            itemBucket(progress, quest.period)
                .getOrDefault(
                    quest.id,
                    Map.of()
                );

        for (
            ItemRequirement requirement
                : quest.itemRequirements
        ) {

            if (requirement == null
                    || requirement.itemId == null) {

                return false;
            }

            int current =
                turnedIn.getOrDefault(
                    requirement.itemId.toLowerCase(
                        Locale.ROOT
                    ),
                    0
                );

            if (current < requirement.amount) {

                return false;
            }
        }

        return true;
    }

    // --------------------------------------------------
    // PLAYER PROGRESS STORAGE
    // --------------------------------------------------

    private static PlayerProgress get(
            UUID uuid) {

        return DATA.computeIfAbsent(
            uuid,
            ignored -> new PlayerProgress()
        );
    }

    private static Map<String, Integer> bucket(
            PlayerProgress progress,
            String period) {

        if ("event".equalsIgnoreCase(period)) {

            return progress.event;
        }

        if ("weekly".equalsIgnoreCase(period)) {

            return progress.weekly;
        }

        return progress.daily;
    }

    private static Set<String> claimed(
            PlayerProgress progress,
            String period) {

        if ("event".equalsIgnoreCase(period)) {

            return progress.eventClaimed;
        }

        if ("weekly".equalsIgnoreCase(period)) {

            return progress.weeklyClaimed;
        }

        return progress.dailyClaimed;
    }

    private static Map<String, Map<String, Integer>>
            itemBucket(
                PlayerProgress progress,
                String period) {

        if ("event".equalsIgnoreCase(period)) {

            return progress.eventItemTurnIns;
        }

        if ("weekly".equalsIgnoreCase(period)) {

            return progress.weeklyItemTurnIns;
        }

        return progress.dailyItemTurnIns;
    }

    // --------------------------------------------------
    // DAILY AND WEEKLY RESETS
    // --------------------------------------------------

    private static void resetIfNeeded(
            PlayerProgress progress) {

        LocalDate now =
            LocalDate.now(RESET_ZONE);

        String today = now.toString();

        WeekFields wf = WeekFields.ISO;

        String thisWeek =
            now.get(wf.weekBasedYear())
                + "-W"
                + now.get(wf.weekOfWeekBasedYear());

        boolean resetOccurred = false;

        if (!today.equals(progress.dailyStamp)) {

            progress.daily.clear();

            progress.dailyClaimed.clear();

            progress.dailyItemTurnIns.clear();

            progress.dailyStamp = today;

            resetOccurred = true;
        }

        if (!thisWeek.equals(progress.weeklyStamp)) {

            progress.weekly.clear();

            progress.weeklyClaimed.clear();

            progress.weeklyItemTurnIns.clear();

            progress.weeklyStamp = thisWeek;

            resetOccurred = true;
        }

        if (resetOccurred) {

            markDirty();
        }
    }

    // --------------------------------------------------
    // SAFE PROGRESS SAVING
    // --------------------------------------------------

    // Mark ordinary quest progress as pending.

    private static void markDirty() {

        if (progressReady) {

            progressDirty = true;
        }
    }

    // Save only when progress has changed.

    public static synchronized void flushPending() {

        if (!progressReady || !progressDirty) {

            return;
        }

        saveInternal();
    }

    // Explicit saves remain immediate.

    public static synchronized void save() {

        saveInternal();
    }

    private static boolean saveInternal() {

        if (!progressReady) {

            return false;
        }

        Path temporary = null;

        try {

            Files.createDirectories(
                FILE.getParent()
            );

            temporary = Files.createTempFile(
                FILE.getParent(),
                "player-progress-",
                ".tmp"
            );

            Map<String, PlayerProgress> output =
                new LinkedHashMap<>();

            DATA.forEach(
                (uuid, value) ->
                    output.put(
                        uuid.toString(),
                        value
                    )
            );

            try (
                Writer writer =
                    Files.newBufferedWriter(
                        temporary
                    )
            ) {

                GSON.toJson(
                    output,
                    MAP_TYPE,
                    writer
                );
            }

            // Preserve the previous progress file.

            if (Files.exists(FILE)) {

                Files.copy(
                    FILE,
                    BACKUP,
                    StandardCopyOption.REPLACE_EXISTING
                );
            }

            // Replace the live file only after
            // serialization has completed.

            try {

                Files.move(
                    temporary,
                    FILE,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                );

            } catch (
                    AtomicMoveNotSupportedException
                        exception) {

                Files.move(
                    temporary,
                    FILE,
                    StandardCopyOption.REPLACE_EXISTING
                );
            }

progressDirty = false;

return true;

} catch (Exception exception) {

    progressReady = false;

            CobbleverseQuests.LOGGER.error(
                "Could not save player quest progress. "
                    + "Quest progress operations have "
                    + "been disabled.",
                exception
            );

            return false;

        } finally {

            if (temporary != null) {

                try {

                    Files.deleteIfExists(
                        temporary
                    );

                } catch (IOException exception) {

                    CobbleverseQuests.LOGGER.warn(
                        "Could not remove temporary "
                            + "quest progress file.",
                        exception
                    );
                }
            }
        }
    }

    // --------------------------------------------------
    // PERSISTENT PLAYER DATA FORMAT
    // --------------------------------------------------

    private static final class PlayerProgress {

        String dailyStamp =
            LocalDate.now(RESET_ZONE)
                .toString();

        String weeklyStamp = "";

        Map<String, Integer> daily =
            new HashMap<>();

        Map<String, Integer> weekly =
            new HashMap<>();

        Map<String, Integer> event =
            new HashMap<>();

        Set<String> dailyClaimed =
            new HashSet<>();

        Set<String> weeklyClaimed =
            new HashSet<>();

        Set<String> eventClaimed =
            new HashSet<>();

        Map<String, Map<String, Integer>>
            dailyItemTurnIns =
                new HashMap<>();

        Map<String, Map<String, Integer>>
            weeklyItemTurnIns =
                new HashMap<>();

        Map<String, Map<String, Integer>>
            eventItemTurnIns =
                new HashMap<>();
    }
}
