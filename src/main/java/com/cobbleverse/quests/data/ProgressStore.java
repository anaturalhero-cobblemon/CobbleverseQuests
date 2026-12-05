package com.cobbleverse.quests.data;

import com.cobbleverse.quests.CobbleverseQuests;
import com.cobbleverse.quests.config.QuestConfig;
import com.cobbleverse.quests.config.QuestDefinition;
import com.cobbleverse.quests.config.QuestMatcher;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;

import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.WeekFields;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class ProgressStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type MAP_TYPE = new TypeToken<Map<String, PlayerProgress>>() {}.getType();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("cobbleverse-quests/player-progress.json");
    private static final Map<UUID, PlayerProgress> DATA = new ConcurrentHashMap<>();
    private static final Map<UUID, Vec3d> LAST_POSITIONS = new ConcurrentHashMap<>();
    private static MinecraftServer server;

    private ProgressStore() {}

    public static void setServer(MinecraftServer value) { server = value; }

public static synchronized void load() {

    DATA.clear();
    LAST_POSITIONS.clear();

    try {
            Files.createDirectories(FILE.getParent());
            if (Files.exists(FILE)) {
                try (Reader reader = Files.newBufferedReader(FILE)) {
                    Map<String, PlayerProgress> loaded = GSON.fromJson(reader, MAP_TYPE);
                    if (loaded != null) loaded.forEach((key, value) -> {
                        if (value.dailyItemTurnIns == null) value.dailyItemTurnIns = new HashMap<>();
                        if (value.weeklyItemTurnIns == null) value.weeklyItemTurnIns = new HashMap<>();
                        if (value.daily == null) value.daily = new HashMap<>();
                        if (value.weekly == null) value.weekly = new HashMap<>();
                        if (value.dailyClaimed == null) value.dailyClaimed = new HashSet<>();
                        if (value.weeklyClaimed == null) value.weeklyClaimed = new HashSet<>();
                        if (value.event == null)
    value.event = new HashMap<>();

if (value.eventClaimed == null)
    value.eventClaimed = new HashSet<>();

if (value.eventItemTurnIns == null)
    value.eventItemTurnIns = new HashMap<>();
                        DATA.put(UUID.fromString(key), value);
                    });
                }
            }
        } catch (Exception exception) {
            CobbleverseQuests.LOGGER.error("Could not load player quest progress.", exception);
        }
    }

    /**
     * Check whether any stored player has progress,
     * claimed rewards or submitted items for a quest.
     *
     * Includes offline players.
     *
     * Does not delete or modify player records.
     */
    public static synchronized boolean hasQuestHistory(
            String questId) {

        if (questId == null || questId.isBlank()) {

            // Fail closed for invalid quest IDs.
            return true;
        }

        LocalDate now = LocalDate.now(
            ZoneId.of("America/Los_Angeles")
        );

        String today = now.toString();

        WeekFields wf = WeekFields.ISO;

        String thisWeek =
            now.get(wf.weekBasedYear())
                + "-W"
                + now.get(wf.weekOfWeekBasedYear());

        for (PlayerProgress progress : DATA.values()) {

            // Current daily progress.

            if (today.equals(progress.dailyStamp)) {

                if (progress.daily.containsKey(questId)
                        || progress.dailyClaimed
                            .contains(questId)
                        || progress.dailyItemTurnIns
                            .containsKey(questId)) {

                    return true;
                }
            }

            // Current weekly progress.

            if (thisWeek.equals(progress.weeklyStamp)) {

                if (progress.weekly.containsKey(questId)
                        || progress.weeklyClaimed
                            .contains(questId)
                        || progress.weeklyItemTurnIns
                            .containsKey(questId)) {

                    return true;
                }
            }

            // Event progress does not expire
            // through daily or weekly resets.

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


    public static Vec3d getLastPosition(UUID uuid) { return LAST_POSITIONS.get(uuid); }
    public static void setLastPosition(UUID uuid, Vec3d position) { LAST_POSITIONS.put(uuid, position); }

    public static synchronized void increment(ServerPlayerEntity player, String objective, String target, int amount) {
        PlayerProgress progress = get(player.getUuid());
        resetIfNeeded(progress);
        boolean changed = false;
        for (QuestDefinition quest : QuestRotationStore.active()) {
            if (!quest.objective.equalsIgnoreCase(objective)) continue;
            if (quest.conditions != null && !quest.conditions.isEmpty()) continue;
            if (!quest.target.equals("*") && !quest.target.equalsIgnoreCase(target)) continue;
            Map<String, Integer> bucket = bucket(progress, quest.period);
            int before = bucket.getOrDefault(quest.id, 0);
            if (before >= quest.required) continue;
            bucket.put(quest.id, Math.min(quest.required, before + amount));
            changed = true;
            if (bucket.get(quest.id) == quest.required) {
                player.sendMessage(Text.literal("§aQuest complete: §f" + quest.title + " §7— use /quests to claim your reward."), false);
            }
        }
        if (changed) save();
    }


    /** Count one Pokémon event against configured multi-species / multi-type condition groups. */
    public static synchronized void incrementPokemonEvent(ServerPlayerEntity player, String objective,
                                                            String speciesId, Set<String> types) {
        PlayerProgress progress = get(player.getUuid());
        resetIfNeeded(progress);
        boolean changed = false;
        for (QuestDefinition quest : QuestRotationStore.active()) {
            if (!quest.objective.equalsIgnoreCase(objective)) continue;
            if (quest.conditions == null || quest.conditions.isEmpty()) continue;
            if (!QuestMatcher.matchesPokemon(quest, speciesId, types)) continue;
            Map<String, Integer> bucket = bucket(progress, quest.period);
            int before = bucket.getOrDefault(quest.id, 0);
            if (before >= quest.required) continue;
            bucket.put(quest.id, Math.min(quest.required, before + 1));
            changed = true;
            if (bucket.get(quest.id) == quest.required) {
                player.sendMessage(Text.literal("§aQuest complete: §f" + quest.title + " §7— use /quests to claim your reward."), false);
            }
        }
        if (changed) save();
    }

    public static synchronized String getProgressSummary(UUID uuid, QuestDefinition quest) {
        PlayerProgress progress = get(uuid);
        resetIfNeeded(progress);

        if (quest.itemRequirements == null || quest.itemRequirements.isEmpty()) {
            return getProgress(uuid, quest) + "/" + quest.required;
        }

        Map<String, Integer> turnedIn = itemBucket(progress, quest.period)
            .getOrDefault(quest.id, Map.of());

        StringBuilder summary = new StringBuilder();

        for (com.cobbleverse.quests.config.ItemRequirement requirement : quest.itemRequirements) {
            if (requirement == null || requirement.itemId == null) continue;

            if (summary.length() > 0) {
                summary.append(", ");
            }

            int current = turnedIn.getOrDefault(
                requirement.itemId.toLowerCase(Locale.ROOT), 0
            );

            summary.append(requirement.itemId)
                .append(": ")
                .append(current)
                .append("/")
                .append(requirement.amount);
        }

        return summary.toString();
    }


    
    public static synchronized int getProgress(UUID uuid, QuestDefinition quest) {
        PlayerProgress progress = get(uuid);
        resetIfNeeded(progress);
        if (quest.itemRequirements != null && !quest.itemRequirements.isEmpty()) {
            return bucket(progress, quest.period).getOrDefault(quest.id, 0);
        }
        return bucket(progress, quest.period).getOrDefault(quest.id, 0);
    }

    public static synchronized boolean isComplete(UUID uuid, QuestDefinition quest) {
        PlayerProgress progress = get(uuid);
        resetIfNeeded(progress);
        return isComplete(progress, quest, bucket(progress, quest.period));
    }

    public static synchronized boolean isClaimed(UUID uuid, QuestDefinition quest) {
        PlayerProgress progress = get(uuid);
        resetIfNeeded(progress);
        return claimed(progress, quest.period).contains(quest.id);
    }

    public static synchronized boolean claim(ServerPlayerEntity player, QuestDefinition quest) {
        if (quest == null || QuestRotationStore.active()
        .stream()
        .noneMatch(q -> q.id.equals(quest.id))) {
    return false;
}
        PlayerProgress progress = get(player.getUuid());
        resetIfNeeded(progress);
        Map<String, Integer> bucket = bucket(progress, quest.period);
        Set<String> claimed = claimed(progress, quest.period);
        if (claimed.contains(quest.id) || !isComplete(progress, quest, bucket)) return false;
        claimed.add(quest.id);
        save();
        if (server != null) {
            for (String raw : quest.rewardCommands) {
                String command = raw.replace("{player}", player.getName().getString()).replace("{uuid}", player.getUuid().toString());
                try { server.getCommandManager().executeWithPrefix(server.getCommandSource(), command); }
                catch (Exception exception) { CobbleverseQuests.LOGGER.error("Reward command failed for quest {}: {}", quest.id, command, exception); }
            }
        }
        return true;
    }


    /**
     * Turn in as many required items as the player currently has. Item identity is checked
     * exclusively through the registry ID; custom names, lore and enchantments are ignored.
     * Returns the number of items removed from the player's inventory.
     */
    public static synchronized int turnInItems(ServerPlayerEntity player, QuestDefinition quest) {
        if (quest == null || QuestRotationStore.active()
        .stream()
        .noneMatch(q -> q.id.equals(quest.id))) {
    return 0;
}
        if (quest == null || quest.itemRequirements == null || quest.itemRequirements.isEmpty()) return 0;
        PlayerProgress progress = get(player.getUuid());
        resetIfNeeded(progress);
        Map<String, Integer> bucket = bucket(progress, quest.period);
        if (claimed(progress, quest.period).contains(quest.id) || isComplete(progress, quest, bucket)) return 0;

        Map<String, Integer> turnedIn = itemBucket(progress, quest.period)
            .computeIfAbsent(quest.id, ignored -> new HashMap<>());
        int totalRemoved = 0;
        for (com.cobbleverse.quests.config.ItemRequirement requirement : quest.itemRequirements) {
            if (requirement == null || requirement.itemId == null || requirement.amount <= 0) continue;
            String wantedId = requirement.itemId.toLowerCase(Locale.ROOT);
            int already = turnedIn.getOrDefault(wantedId, 0);
            int needed = Math.max(0, requirement.amount - already);
            if (needed == 0) continue;

            int available = 0;
            for (int slot = 0; slot < player.getInventory().size(); slot++) {
                net.minecraft.item.ItemStack stack = player.getInventory().getStack(slot);
                if (!stack.isEmpty() && Registries.ITEM.getId(stack.getItem()).toString().equals(wantedId)) {
                    available += stack.getCount();
                }
            }
            int toTake = Math.min(needed, available);
            int remaining = toTake;
            for (int slot = 0; slot < player.getInventory().size() && remaining > 0; slot++) {
                net.minecraft.item.ItemStack stack = player.getInventory().getStack(slot);
                if (!stack.isEmpty() && Registries.ITEM.getId(stack.getItem()).toString().equals(wantedId)) {
                    int take = Math.min(remaining, stack.getCount());
                    stack.decrement(take);
                    remaining -= take;
                }
            }
            if (toTake > 0) {
                turnedIn.put(wantedId, already + toTake);
                totalRemoved += toTake;
            }
        }
        if (totalRemoved > 0) {
            player.getInventory().markDirty();
            int totalProgress = turnedIn.values().stream().mapToInt(Integer::intValue).sum();
            bucket.put(quest.id, totalProgress);
            save();
            if (isComplete(progress, quest, bucket)) {
                player.sendMessage(Text.literal("§aRetrieval quest complete: §f" + quest.title + " §7— use /quests to claim your reward."), false);
            } else {
                player.sendMessage(Text.literal("§aTurned in " + totalRemoved + " required item(s) for §f" + quest.title + "§a."), false);
            }
        }
        return totalRemoved;
    }

    private static boolean isComplete(PlayerProgress progress, QuestDefinition quest, Map<String, Integer> bucket) {
        if (quest.itemRequirements == null || quest.itemRequirements.isEmpty()) {
            return bucket.getOrDefault(quest.id, 0) >= quest.required;
        }
        Map<String, Integer> turnedIn = itemBucket(progress, quest.period).getOrDefault(quest.id, Map.of());
        for (com.cobbleverse.quests.config.ItemRequirement requirement : quest.itemRequirements) {
            if (requirement == null || requirement.itemId == null) return false;
            if (turnedIn.getOrDefault(requirement.itemId.toLowerCase(Locale.ROOT), 0) < requirement.amount) return false;
        }
        return true;
    }

    
private static Map<String, Map<String, Integer>> itemBucket(
        PlayerProgress progress, String period) {

    if ("event".equalsIgnoreCase(period)) {
        if (progress.eventItemTurnIns == null) {
            progress.eventItemTurnIns = new HashMap<>();
        }
        return progress.eventItemTurnIns;
    }

    if ("weekly".equalsIgnoreCase(period)) {
        if (progress.weeklyItemTurnIns == null) {
            progress.weeklyItemTurnIns = new HashMap<>();
        }
        return progress.weeklyItemTurnIns;
    }

    if (progress.dailyItemTurnIns == null) {
        progress.dailyItemTurnIns = new HashMap<>();
    }

    return progress.dailyItemTurnIns;
}


    private static PlayerProgress get(UUID uuid) { return DATA.computeIfAbsent(uuid, ignored -> new PlayerProgress()); }

private static Map<String, Integer> bucket(
        PlayerProgress p, String period) {

    if ("event".equalsIgnoreCase(period)) {
        return p.event;
    }

    if ("weekly".equalsIgnoreCase(period)) {
        return p.weekly;
    }

    return p.daily;
}

private static Set<String> claimed(
        PlayerProgress p, String period) {

    if ("event".equalsIgnoreCase(period)) {
        return p.eventClaimed;
    }

    if ("weekly".equalsIgnoreCase(period)) {
        return p.weeklyClaimed;
    }

    return p.dailyClaimed;
}


    private static void resetIfNeeded(PlayerProgress p) {
        ZoneId resetZone = ZoneId.of("America/Los_Angeles");
        LocalDate now = LocalDate.now(resetZone);
        String today = now.toString();
        WeekFields wf = WeekFields.ISO;
        String thisWeek = now.get(wf.weekBasedYear()) + "-W" + now.get(wf.weekOfWeekBasedYear());
        if (!today.equals(p.dailyStamp)) { p.daily.clear(); p.dailyClaimed.clear(); p.dailyItemTurnIns.clear(); p.dailyStamp = today; }
        if (!thisWeek.equals(p.weeklyStamp)) { p.weekly.clear(); p.weeklyClaimed.clear(); p.weeklyItemTurnIns.clear(); p.weeklyStamp = thisWeek; }
    }

    public static synchronized void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Map<String, PlayerProgress> output = new LinkedHashMap<>();
            DATA.forEach((uuid, value) -> output.put(uuid.toString(), value));
            try (Writer writer = Files.newBufferedWriter(FILE)) { GSON.toJson(output, MAP_TYPE, writer); }
        } catch (Exception exception) {
            CobbleverseQuests.LOGGER.error("Could not save player quest progress.", exception);
        }
    }

private static final class PlayerProgress {

    String dailyStamp = LocalDate.now(
        ZoneId.of("America/Los_Angeles")
    ).toString();

    String weeklyStamp = "";

    Map<String, Integer> daily = new HashMap<>();
    Map<String, Integer> weekly = new HashMap<>();
    Map<String, Integer> event = new HashMap<>();

    Set<String> dailyClaimed = new HashSet<>();
    Set<String> weeklyClaimed = new HashSet<>();
    Set<String> eventClaimed = new HashSet<>();

    Map<String, Map<String, Integer>> dailyItemTurnIns =
        new HashMap<>();

    Map<String, Map<String, Integer>> weeklyItemTurnIns =
        new HashMap<>();

    Map<String, Map<String, Integer>> eventItemTurnIns =
        new HashMap<>();
}
}
