package com.cobbleverse.quests.gui;

import com.cobbleverse.quests.config.QuestConfig;
import com.cobbleverse.quests.config.QuestDefinition;
import com.cobbleverse.quests.data.ProgressStore;
import com.cobbleverse.quests.data.QuestRotationStore;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.List;

public final class QuestMenus {
    private QuestMenus() {}

    public static void openPlayerMenu(ServerPlayerEntity player) {
        QuestRotationStore.refresh();
        QuestMenuInventory menu = new QuestMenuInventory(QuestMenuInventory.MenuKind.PLAYER);

        ItemStack dailyHeader = new ItemStack(Items.SUNFLOWER);
        dailyHeader.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Daily Quests"));
        menu.setStack(0, dailyHeader);
        addQuestCards(player, menu, QuestRotationStore.daily(), 1);

        ItemStack weeklyHeader = new ItemStack(Items.CLOCK);
        weeklyHeader.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Weekly Quests"));
        menu.setStack(9, weeklyHeader);
        addQuestCards(player, menu, QuestRotationStore.weekly(), 10);

        ItemStack eventHeader = new ItemStack(Items.FIREWORK_STAR);
        eventHeader.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Event Quests"));
        menu.setStack(18, eventHeader);
        ItemStack eventEmpty = new ItemStack(Items.PAPER);
        eventEmpty.set(DataComponentTypes.CUSTOM_NAME, Text.literal("No active events right now"));
        menu.setStack(19, eventEmpty);

        open(player, menu, "Cobbleverse Quest Journal");
    }

    private static void addQuestCards(ServerPlayerEntity player, QuestMenuInventory menu,
                                      List<QuestDefinition> quests, int firstSlot) {
        int slot = firstSlot;
        for (QuestDefinition quest : quests) {
            if (slot >= firstSlot + 5) break;
            int progress = ProgressStore.getProgress(player.getUuid(), quest);
            boolean complete = ProgressStore.isComplete(player.getUuid(), quest);
            boolean claimed = ProgressStore.isClaimed(player.getUuid(), quest);
            boolean retrieval = quest.itemRequirements != null && !quest.itemRequirements.isEmpty();
            String progressText = retrieval
                ? ProgressStore.getProgressSummary(player.getUuid(), quest)
                : progress + "/" + quest.required;
            ItemStack icon = new ItemStack(
                claimed ? Items.LIME_DYE : (complete ? Items.EMERALD : iconFor(quest.objective))
            );
            String status = claimed ? "CLAIMED" : complete ? "READY TO CLAIM" : progressText;
            icon.set(DataComponentTypes.CUSTOM_NAME, Text.literal(quest.title + " - " + status));
            menu.setStack(slot, icon);
            menu.mapQuest(slot, quest.id);
            slot++;
        }
        if (quests.isEmpty()) {
            ItemStack empty = new ItemStack(Items.BARRIER);
            empty.set(DataComponentTypes.CUSTOM_NAME, Text.literal("No quests in this rotation"));
            menu.setStack(firstSlot, empty);
        }
    }

    public static void openAdminMenu(ServerPlayerEntity player) {
        QuestMenuInventory menu = new QuestMenuInventory(QuestMenuInventory.MenuKind.ADMIN);
        List<QuestDefinition> quests = QuestConfig.all();
        int slot = 0;
        for (QuestDefinition quest : quests) {
            if (slot >= 45) break;
            ItemStack icon = new ItemStack(quest.enabled ? Items.LIME_DYE : Items.GRAY_DYE);
            icon.set(DataComponentTypes.CUSTOM_NAME, Text.literal((quest.enabled ? "[ON] " : "[OFF] ") + quest.title + " (" + quest.required + ")"));
            menu.setStack(slot, icon);
            menu.mapQuest(slot, quest.id);
            slot++;
        }
        ItemStack add = new ItemStack(Items.WRITABLE_BOOK);
        add.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Create template quest"));
        menu.setStack(49, add);
        ItemStack reload = new ItemStack(Items.COMPASS);
        reload.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Reload quest file"));
        menu.setStack(50, reload);
        ItemStack hint = new ItemStack(Items.PAPER);
        hint.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Left-click: enable/disable | Right-click: change amount"));
        menu.setStack(53, hint);
        open(player, menu, "Quest Admin Editor");
    }

    private static void open(ServerPlayerEntity player, QuestMenuInventory menu, String title) {
        player.openHandledScreen(new SimpleNamedScreenHandlerFactory(
            (syncId, inventory, p) -> GenericContainerScreenHandler.createGeneric9x6(syncId, inventory, menu),
            Text.literal(title)
        ));
    }

    public static void handleClick(ServerPlayerEntity player, QuestMenuInventory menu, int slot, int button) {
        if (menu.getKind() == QuestMenuInventory.MenuKind.PLAYER) {
            String questId = menu.questAt(slot);
            if (questId != null) {
                QuestDefinition quest = QuestConfig.get(questId);
                if (quest != null) {
    final String questId = quest.id;
    if (QuestRotationStore.active().stream().noneMatch(active -> active.id.equals(questId))) {
        quest = null;
    }
}
                if (quest != null) {
                    if (quest.itemRequirements != null && !quest.itemRequirements.isEmpty()
                        && !ProgressStore.isClaimed(player.getUuid(), quest)
                        && !ProgressStore.isComplete(player.getUuid(), quest)) {
                        int turnedIn = ProgressStore.turnInItems(player, quest);
                        if (turnedIn == 0) player.sendMessage(Text.literal("§eNo required items could be turned in. Check the required item IDs and remaining quantities."), false);
                    } else if (ProgressStore.claim(player, quest)) {
                        player.sendMessage(Text.literal("§aReward claimed: §f" + quest.title), false);
                    } else {
                        player.sendMessage(Text.literal("§eQuest is not complete yet, or its reward was already claimed."), false);
                    }
                }
            }
            openPlayerMenu(player);
            return;
        }

        String questId = menu.questAt(slot);
        if (questId != null) {
            if (button == 1) QuestConfig.adjustRequired(questId, 1);
            else QuestConfig.toggle(questId);
            player.sendMessage(Text.literal("§aUpdated quest: §f" + questId), false);
            openAdminMenu(player);
        } else if (slot == 49) {
            QuestDefinition created = QuestConfig.createTemplateQuest();
            player.sendMessage(Text.literal("§aCreated " + created.id + ". Use right-click on a quest to increase its target; left-click to toggle it."), false);
            openAdminMenu(player);
        } else if (slot == 50) {
            QuestConfig.load();
            player.sendMessage(Text.literal("§aQuest configuration reloaded."), false);
            openAdminMenu(player);
        }
    }

    private static net.minecraft.item.Item iconFor(String objective) {
        return switch (objective) {
            case "battle_win" -> Items.DIAMOND_SWORD;
            case "walk_blocks" -> Items.COMPASS;
            case "block_break" -> Items.IRON_PICKAXE;
            case "catch_type" -> Items.FIRE_CHARGE;
            case "catch_species" -> Items.PAPER;
            default -> Items.BOOK;
        };
    }
}
