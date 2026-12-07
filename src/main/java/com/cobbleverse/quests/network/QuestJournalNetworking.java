
package com.cobbleverse.quests.network;

import com.cobbleverse.quests.config.QuestDefinition;
import com.cobbleverse.quests.data.ProgressStore;
import com.cobbleverse.quests.data.QuestRotationStore;
import com.cobbleverse.quests.data.QuestSchedule;
import com.google.gson.Gson;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class QuestJournalNetworking {

    private static final Gson GSON = new Gson();

    private static final long REQUEST_INTERVAL_NS =
        250_000_000L;

    private static final Map<UUID, Long> LAST_REQUEST =
        new ConcurrentHashMap<>();

    private QuestJournalNetworking() {}

    // Server-to-client journal packet.

    public record JournalPayload(String json)
            implements CustomPayload {

        public static final Id<JournalPayload> ID =
            new Id<>(Identifier.of(
                "cobbleversequests", "journal_v2"));

        public static final
            PacketCodec<RegistryByteBuf, JournalPayload> CODEC =
                PacketCodec.tuple(
                    PacketCodecs.STRING,
                    JournalPayload::json,
                    JournalPayload::new
                );

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    // Client-to-server action packet.

    public record ActionPayload(
            String action,
            String questId,
            String rotationToken)
            implements CustomPayload {

        public ActionPayload(
                String action, String questId) {

            this(action, questId, "");
        }

        public static final Id<ActionPayload> ID =
            new Id<>(Identifier.of(
                "cobbleversequests",
                "journal_action_v2"));

        public static final
            PacketCodec<RegistryByteBuf, ActionPayload> CODEC =
                PacketCodec.tuple(
                    PacketCodecs.STRING,
                    ActionPayload::action,
                    PacketCodecs.STRING,
                    ActionPayload::questId,
                    PacketCodecs.STRING,
                    ActionPayload::rotationToken,
                    ActionPayload::new
                );

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    // Safe reward information.
    // Administrative commands are never sent to clients.

    public record RewardEntry(
        String itemId,
        int amount
    ) {}

    public record QuestEntry(
        String id,
        String title,
        String description,
        String period,
        String objective,
        int progress,
        int required,
        String progressSummary,
        boolean complete,
        boolean claimed,
        boolean retrieval,
        List<RewardEntry> rewards,
        boolean additionalRewards,
        long expiresAt,
        String rotationToken
    ) {}

    public record JournalData(
        long serverTime,
        long dailyReset,
        long weeklyReset,
        boolean openScreen,
        List<QuestEntry> quests, com.cobbleverse.quests.config.JournalTitles titles
    ) {}

    public static void registerPayloads() {

        PayloadTypeRegistry.playS2C().register(
            JournalPayload.ID,
            JournalPayload.CODEC
        );

        PayloadTypeRegistry.playC2S().register(
            ActionPayload.ID,
            ActionPayload.CODEC
        );
    }

    private static boolean allowRequest(UUID uuid) {

        long now = System.nanoTime();

        boolean[] allowed = {false};

        LAST_REQUEST.compute(uuid, (id, previous) -> {

            if (previous == null
                    || now - previous
                        >= REQUEST_INTERVAL_NS) {

                allowed[0] = true;
                return now;
            }

            return previous;
        });

        return allowed[0];
    }

    public static void registerServerReceivers() {

        ServerPlayConnectionEvents.DISCONNECT.register(
            (handler, server) ->
                LAST_REQUEST.remove(
                    handler.player.getUuid()
                )
        );

        ServerPlayNetworking.registerGlobalReceiver(
            ActionPayload.ID,
            (payload, context) -> {

                ServerPlayerEntity player =
                    context.player();

                String action = payload.action();

                if (!"open".equals(action)
                        && !"refresh".equals(action)
                        && !"claim".equals(action)
                        && !"turn_in".equals(action)) {

                    return;
                }

                if (payload.questId().length() > 256
                        || payload.rotationToken()
                            .length() > 256) {

                    return;
                }

                if (!allowRequest(player.getUuid())) {
                    return;
                }

                context.server().execute(() -> {

                    if (!ServerPlayNetworking.canSend(
                            player, JournalPayload.ID)) {

                        return;
                    }

                    if ("open".equals(action)) {

                        sendJournal(player, true);
                        return;
                    }

                    if ("refresh".equals(action)) {

                        sendJournal(player, false);
                        return;
                    }

                    QuestDefinition quest =
                        QuestRotationStore.active()
                            .stream()
                            .filter(q ->
                                q.id.equals(
                                    payload.questId()))
                            .findFirst()
                            .orElse(null);

                    if (quest == null) {

                        sendJournal(player, false);
                        return;
                    }

                    long now = QuestSchedule.now();

                    String expectedToken =
                        rotationToken(quest, now);

                    if (!expectedToken.equals(
                            payload.rotationToken())) {

                        sendJournal(player, false);
                        return;
                    }

                    if ("event".equalsIgnoreCase(
                            quest.period)
                            && !QuestSchedule.isEventActive(
                                quest, now)) {

                        sendJournal(player, false);
                        return;
                    }

                    if ("claim".equals(action)) {

                        ProgressStore.claim(
                            player, quest
                        );

                    } else if ("turn_in".equals(action)) {

                        ProgressStore.turnInItems(
                            player, quest
                        );
                    }

                    sendJournal(player, false);
                });
            }
        );
    }


    /**
     * Identifies the current quest rotation and
     * the exact quest definition presented to
     * the player.
     *
     * Shared by the custom journal and the
     * server-side chest journal.
     */
    public static String rotationToken(
            QuestDefinition quest,
            long now) {

        long expiration =
            QuestSchedule.expiration(quest, now);

        long start = 0L;

        if ("event".equalsIgnoreCase(
                quest.period)) {

            start = QuestSchedule.eventStart(quest);
        }

        String revision =
            QuestAdminNetworking.revision(quest);

        return quest.period
            + ":" + start
            + ":" + expiration
            + ":" + revision;
    }


    // Extract only simple item rewards.
    // Other reward commands remain private.

    private static RewardEntry parseReward(String raw) {

        if (raw == null || raw.isBlank()) {
            return null;
        }

        String command = raw.trim();

        if (command.startsWith("/")) {

            command = command.substring(1);
        }

        String[] parts = command.split("\\s+");

        if (parts.length < 3 || parts.length > 4) {
            return null;
        }

        if (!"give".equals(parts[0])
                && !"minecraft:give".equals(parts[0])) {

            return null;
        }

        if (!"{player}".equals(parts[1])) {
            return null;
        }

        Identifier itemId =
            Identifier.tryParse(parts[2]);

        if (itemId == null
                || !Registries.ITEM.containsId(itemId)) {

            return null;
        }

        int amount = 1;

        if (parts.length == 4) {

            try {

                amount = Integer.parseInt(parts[3]);

            } catch (NumberFormatException exception) {

                return null;
            }
        }

        if (amount <= 0) {
            return null;
        }

        return new RewardEntry(
            itemId.toString(), amount
        );
    }

public static void openJournal(
        ServerPlayerEntity player) {

    if (ServerPlayNetworking.canSend(
            player, JournalPayload.ID)) {

        sendJournal(player, true);

        return;
    }

    player.sendMessage(
        net.minecraft.text.Text.literal(
            "A compatible version of Cobbleverse Quests "
                + "must be installed on your client "
                + "to open the quest journal."
        ),
        false
    );
}

    public static void sendJournal(
            ServerPlayerEntity player) {

        sendJournal(player, true);
    }

    public static void sendJournal(
            ServerPlayerEntity player,
            boolean openScreen) {

        if (!ServerPlayNetworking.canSend(
                player, JournalPayload.ID)) {

            return;
        }

        long now = QuestSchedule.now();

        List<QuestEntry> entries = new ArrayList<>();

        for (QuestDefinition quest :
                QuestRotationStore.active()) {

            List<RewardEntry> rewards =
                new ArrayList<>();

            boolean additionalRewards = false;

            if (quest.rewardCommands != null) {

                for (String raw : quest.rewardCommands) {

                    RewardEntry reward =
                        parseReward(raw);

                    if (reward != null) {

                        rewards.add(reward);

                    } else {

                        additionalRewards = true;
                    }
                }
            }

            entries.add(new QuestEntry(
                quest.id,
                quest.title,
                quest.description,
                quest.period,
                quest.objective,

                ProgressStore.getProgress(
                    player.getUuid(), quest),

                quest.required,

                ProgressStore.getProgressSummary(
                    player.getUuid(), quest),

                ProgressStore.isComplete(
                    player.getUuid(), quest),

                ProgressStore.isClaimed(
                    player.getUuid(), quest),

                quest.itemRequirements != null
                    && !quest.itemRequirements.isEmpty(),

                List.copyOf(rewards),

                additionalRewards,

                QuestSchedule.expiration(quest, now),

                rotationToken(quest, now)
            ));
        }

        JournalData data = new JournalData(
            now,
            QuestSchedule.nextDailyReset(now),
            QuestSchedule.nextWeeklyReset(now),
            openScreen,
            List.copyOf(entries), com.cobbleverse.quests.config.JournalTitles.current()
        );

        ServerPlayNetworking.send(
            player,
            new JournalPayload(GSON.toJson(data))
        );
    }
}
