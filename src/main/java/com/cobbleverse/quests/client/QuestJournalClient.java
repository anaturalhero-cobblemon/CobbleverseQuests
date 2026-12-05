package com.cobbleverse.quests.client;

import com.cobbleverse.quests.network.QuestJournalNetworking;
import com.cobbleverse.quests.network.QuestJournalNetworking.JournalPayload;
import com.cobbleverse.quests.network.QuestJournalNetworking.ActionPayload;
import com.cobbleverse.quests.network.QuestJournalNetworking.QuestEntry;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import java.lang.reflect.Type;
import java.util.List;

public final class QuestJournalClient
        implements ClientModInitializer {

    private static final Gson GSON = new Gson();

    private static final Type QUEST_LIST_TYPE =
        new TypeToken<List<QuestEntry>>() {}.getType();

    @Override
    public void onInitializeClient() {

        ClientPlayNetworking.registerGlobalReceiver(
            JournalPayload.ID,
            (payload, context) -> {

                List<QuestEntry> quests =
                    GSON.fromJson(
                        payload.json(),
                        QUEST_LIST_TYPE
                    );

                if (quests == null) {
                    quests = List.of();
                }

                List<QuestEntry> entries =
                    List.copyOf(quests);

                context.client().execute(() -> {

                    if (context.client().currentScreen
                            instanceof QuestJournalScreen screen) {

                        screen.updateQuests(entries);

                    } else {

                        context.client().setScreen(
                            new QuestJournalScreen(entries)
                        );
                    }
                });
            }
        );
    }

    public static void sendAction(
            String action, String questId) {

        if (ClientPlayNetworking.canSend(
                ActionPayload.ID)) {

            ClientPlayNetworking.send(
                new ActionPayload(action, questId)
            );
        }
    }
}
