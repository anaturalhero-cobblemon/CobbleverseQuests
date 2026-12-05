package com.cobbleverse.quests.network;

import com.cobbleverse.quests.config.QuestDefinition;
import com.cobbleverse.quests.data.ProgressStore;
import com.cobbleverse.quests.data.QuestRotationStore;
import com.cobbleverse.quests.gui.QuestMenus;
import com.google.gson.Gson;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

public final class QuestJournalNetworking {

    private static final Gson GSON = new Gson();

    private QuestJournalNetworking() {}

    public record JournalPayload(String json)
            implements CustomPayload {

        public static final Id<JournalPayload> ID =
            new Id<>(Identifier.of(
                "cobbleversequests", "journal"));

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

    public record ActionPayload(String action, String questId)
            implements CustomPayload {

        public static final Id<ActionPayload> ID =
            new Id<>(Identifier.of(
                "cobbleversequests", "journal_action"));

        public static final
            PacketCodec<RegistryByteBuf, ActionPayload> CODEC =
                PacketCodec.tuple(
                    PacketCodecs.STRING,
                    ActionPayload::action,
                    PacketCodecs.STRING,
                    ActionPayload::questId,
                    ActionPayload::new
                );

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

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
        List<String> rewards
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

    public static void registerServerReceivers() {

        ServerPlayNetworking.registerGlobalReceiver(
            ActionPayload.ID,
            (payload, context) -> {

                ServerPlayerEntity player = context.player();

                context.server().execute(() -> {

                    if (!ServerPlayNetworking.canSend(
                            player, JournalPayload.ID)) {
                        return;
                    }

                    if ("refresh".equals(payload.action())) {
                        sendJournal(player);
                        return;
                    }

                    if (!"claim".equals(payload.action())
                        && !"turn_in".equals(payload.action())) {
                        return;
                    }

                    QuestDefinition quest =
                        QuestRotationStore.active()
                            .stream()
                            .filter(q ->
                                q.id.equals(payload.questId()))
                            .findFirst()
                            .orElse(null);

                    if (quest == null) {
                        sendJournal(player);
                        return;
                    }

                    if ("claim".equals(payload.action())) {
                        ProgressStore.claim(player, quest);
                    }

                    if ("turn_in".equals(payload.action())) {
                        ProgressStore.turnInItems(player, quest);
                    }

                    sendJournal(player);
                });
            }
        );
    }

    public static void openJournal(
            ServerPlayerEntity player) {

        if (ServerPlayNetworking.canSend(
                player, JournalPayload.ID)) {

            sendJournal(player);

        } else {

            QuestMenus.openPlayerMenu(player);
        }
    }

    public static void sendJournal(
            ServerPlayerEntity player) {

        if (!ServerPlayNetworking.canSend(
                player, JournalPayload.ID)) {
            return;
        }

        List<QuestEntry> entries = new ArrayList<>();

        for (QuestDefinition quest :
                QuestRotationStore.active()) {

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
                quest.rewardCommands == null
                    ? List.of()
                    : List.copyOf(quest.rewardCommands)
            ));
        }

        ServerPlayNetworking.send(
            player,
            new JournalPayload(GSON.toJson(entries))
        );
    }
}
