package com.cobbleverse.quests.gui;

import net.minecraft.inventory.SimpleInventory;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.HashMap;
import java.util.Map;

/** Marker inventory for server-owned quest menus; clicks are handled by ScreenHandlerMixin. */
public final class QuestMenuInventory extends SimpleInventory {
    public enum MenuKind { PLAYER, ADMIN }
    private final MenuKind kind;
    private final Map<Integer, String> questSlots = new HashMap<>();

    public QuestMenuInventory(MenuKind kind) {
        super(54);
        this.kind = kind;
    }

    public MenuKind getKind() { return kind; }
    public void mapQuest(int slot, String questId) { questSlots.put(slot, questId); }
    public String questAt(int slot) { return questSlots.get(slot); }
    public void handleClick(ServerPlayerEntity player, int slot, int button) {
        QuestMenus.handleClick(player, this, slot, button);
    }
}
