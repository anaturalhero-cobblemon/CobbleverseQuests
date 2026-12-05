
package com.cobbleverse.quests.gui;

import net.minecraft.inventory.SimpleInventory;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.HashMap;
import java.util.Map;

public final class QuestMenuInventory
        extends SimpleInventory {

    public enum MenuKind {
        PLAYER,
        ADMIN
    }

    private final MenuKind kind;

    private final Map<Integer, String> questSlots =
        new HashMap<>();

    private final Map<Integer, String> rotationTokens =
        new HashMap<>();

    private int eventPage = 0;

    public QuestMenuInventory(MenuKind kind) {

        super(54);

        this.kind = kind;
    }

    public MenuKind getKind() {
        return kind;
    }

    public void setEventPage(int page) {

        eventPage = Math.max(0, page);
    }

    public int getEventPage() {
        return eventPage;
    }

    public void mapQuest(int slot, String questId) {

        questSlots.put(slot, questId);
    }

    public void mapQuest(
            int slot,
            String questId,
            String rotationToken) {

        questSlots.put(slot, questId);

        rotationTokens.put(
            slot, rotationToken
        );
    }

    public String questAt(int slot) {

        return questSlots.get(slot);
    }

    public String rotationTokenAt(int slot) {

        return rotationTokens.get(slot);
    }

    public void handleClick(
            ServerPlayerEntity player,
            int slot,
            int button) {

        QuestMenus.handleClick(
            player, this, slot, button
        );
    }
}
