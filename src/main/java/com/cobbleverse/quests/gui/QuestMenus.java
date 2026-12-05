
package com.cobbleverse.quests.gui;

import com.cobbleverse.quests.config.QuestConfig;
import com.cobbleverse.quests.config.QuestDefinition;
import com.cobbleverse.quests.data.ProgressStore;
import com.cobbleverse.quests.data.QuestRotationStore;
import com.cobbleverse.quests.data.QuestSchedule;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class QuestMenus {

    private static final int EVENT_FIRST_SLOT = 19;
    private static final int EVENTS_PER_PAGE = 26;

    private static final int PREVIOUS_SLOT = 45;
    private static final int INFO_SLOT = 48;
    private static final int REFRESH_SLOT = 49;
    private static final int NEXT_SLOT = 53;

    private QuestMenus() {}

    public static void openPlayerMenu(
            ServerPlayerEntity player) {

        openPlayerMenu(player, 0);
    }

    public static void openPlayerMenu(
            ServerPlayerEntity player,
            int requestedPage) {

        QuestRotationStore.refresh();

        QuestMenuInventory menu =
            new QuestMenuInventory(
                QuestMenuInventory.MenuKind.PLAYER
            );

        long now = QuestSchedule.now();

        List<QuestDefinition> daily =
            QuestRotationStore.daily();

        List<QuestDefinition> weekly =
            QuestRotationStore.weekly();

        List<QuestDefinition> events =
            QuestRotationStore.events();

        int pages = Math.max(
            1,
            (events.size() + EVENTS_PER_PAGE - 1)
                / EVENTS_PER_PAGE
        );

        int page = Math.max(
            0,
            Math.min(requestedPage, pages - 1)
        );

        menu.setEventPage(page);

        // Daily quests.

        menu.setStack(
            0,
            named(
                Items.SUNFLOWER,
                "§aDaily Quests",
                List.of(
                    Text.literal(
                        "§7Resets in: "
                        + formatRemaining(
                            QuestSchedule.nextDailyReset(now),
                            now
                        )
                    ),
                    Text.literal(
                        "§7Midnight Pacific Time"
                    )
                )
            )
        );

        addQuestCards(
            player, menu, daily,
            1, 5, now
        );

        // Weekly quests.

        menu.setStack(
            9,
            named(
                Items.CLOCK,
                "§bWeekly Quests",
                List.of(
                    Text.literal(
                        "§7Resets in: "
                        + formatRemaining(
                            QuestSchedule.nextWeeklyReset(now),
                            now
                        )
                    ),
                    Text.literal(
                        "§7Monday midnight Pacific Time"
                    )
                )
            )
        );

        addQuestCards(
            player, menu, weekly,
            10, 5, now
        );

        // Event quests.

        menu.setStack(
            18,
            named(
                Items.FIREWORK_STAR,
                "§6Event Quests",
                List.of(
                    Text.literal(
                        "§7Active events: "
                        + events.size()
                    ),
                    Text.literal(
                        "§7Page "
                        + (page + 1)
                        + " of " + pages
                    )
                )
            )
        );

        int start = page * EVENTS_PER_PAGE;

        int end = Math.min(
            start + EVENTS_PER_PAGE,
            events.size()
        );

        if (events.isEmpty()) {

            menu.setStack(
                EVENT_FIRST_SLOT,
                named(
                    Items.PAPER,
                    "§7No active events right now",
                    List.of(
                        Text.literal(
                            "§7Check back for future events."
                        )
                    )
                )
            );

        } else {

            addQuestCards(
                player,
                menu,
                events.subList(start, end),
                EVENT_FIRST_SLOT,
                EVENTS_PER_PAGE,
                now
            );
        }

        // Navigation controls.

        if (page > 0) {

            menu.setStack(
                PREVIOUS_SLOT,
                named(
                    Items.ARROW,
                    "§ePrevious Event Page",
                    List.of(
                        Text.literal(
                            "§7Go to page " + page
                        )
                    )
                )
            );
        }

        if (page + 1 < pages) {

            menu.setStack(
                NEXT_SLOT,
                named(
                    Items.ARROW,
                    "§eNext Event Page",
                    List.of(
                        Text.literal(
                            "§7Go to page "
                            + (page + 2)
                        )
                    )
                )
            );
        }

        menu.setStack(
            INFO_SLOT,
            named(
                Items.BOOK,
                "§fQuest Journal Help",
                List.of(
                    Text.literal(
                        "§7Hover over quests for details."
                    ),
                    Text.literal(
                        "§7Click retrieval quests to turn in items."
                    ),
                    Text.literal(
                        "§7Click completed quests to claim rewards."
                    ),
                    Text.literal(
                        "§7Use Refresh to update progress and timers."
                    ),
                    Text.literal(
                        "§7Event page "
                        + (page + 1)
                        + "/" + pages
                    )
                )
            )
        );

        menu.setStack(
            REFRESH_SLOT,
            named(
                Items.COMPASS,
                "§aRefresh Quest Journal",
                List.of(
                    Text.literal(
                        "§7Update progress and expiration times."
                    )
                )
            )
        );

        open(
            player,
            menu,
            "Cobbleverse Quest Journal"
        );
    }

    private static ItemStack named(
            Item item,
            String name,
            List<Text> lore) {

        ItemStack stack = new ItemStack(item);

        stack.set(
            DataComponentTypes.CUSTOM_NAME,
            Text.literal(name)
        );

        if (!lore.isEmpty()) {

            stack.set(
                DataComponentTypes.LORE,
                new LoreComponent(lore)
            );
        }

        return stack;
    }

    private static String formatRemaining(
            long expiration,
            long now) {

        if (expiration == Long.MAX_VALUE) {
            return "No expiration";
        }

        long remaining = expiration - now;

        if (remaining <= 0L) {
            return "Expired";
        }

        long seconds =
            (remaining + 999L) / 1000L;

        long days = seconds / 86400L;

        long hours =
            (seconds % 86400L) / 3600L;

        long minutes =
            (seconds % 3600L) / 60L;

        long secs = seconds % 60L;

        if (days > 0L) {

            return String.format(
                Locale.ROOT,
                "%dd %02dh %02dm",
                days, hours, minutes
            );
        }

        return String.format(
            Locale.ROOT,
            "%02dh %02dm %02ds",
            hours, minutes, secs
        );
    }

    private static String expirationColor(
            long expiration,
            long now) {

        if (expiration == Long.MAX_VALUE) {
            return "§a";
        }

        long remaining = expiration - now;

        if (remaining < 600_000L) {
            return "§c";
        }

        if (remaining < 3_600_000L) {
            return "§6";
        }

        return "§a";
    }

    private static String rotationToken(
            QuestDefinition quest,
            long now) {

        long expiration =
            QuestSchedule.expiration(quest, now);

        long start = 0L;

        if ("event".equalsIgnoreCase(
                quest.period)) {

            start = QuestSchedule.eventStart(quest);
        }

        return quest.period
            + ":" + start
            + ":" + expiration;
    }

    private static void addQuestCards(
            ServerPlayerEntity player,
            QuestMenuInventory menu,
            List<QuestDefinition> quests,
            int firstSlot,
            int limit,
            long now) {

        int slot = firstSlot;

        for (QuestDefinition quest : quests) {

            if (slot >= firstSlot + limit) {
                break;
            }

            int progress =
                ProgressStore.getProgress(
                    player.getUuid(), quest
                );

            boolean complete =
                ProgressStore.isComplete(
                    player.getUuid(), quest
                );

            boolean claimed =
                ProgressStore.isClaimed(
                    player.getUuid(), quest
                );

            boolean retrieval =
                quest.itemRequirements != null
                && !quest.itemRequirements.isEmpty();

            long expiration =
                QuestSchedule.expiration(
                    quest, now
                );

            boolean expired =
                expiration != Long.MAX_VALUE
                && expiration <= now;

            String status = claimed
                ? "§aCLAIMED"
                : expired
                    ? "§cEXPIRED"
                    : complete
                        ? "§aREADY TO CLAIM"
                        : "§e" + progress
                            + "/" + quest.required;

            Item item = claimed
                ? Items.LIME_DYE
                : expired
                    ? Items.GRAY_DYE
                    : complete
                        ? Items.EMERALD
                        : iconFor(quest.objective);

            List<Text> lore = new ArrayList<>();

            if (quest.description != null
                    && !quest.description.isBlank()) {

                addWrappedLore(
                    lore,
                    quest.description,
                    "§f"
                );
            }

            lore.add(Text.literal(""));

            lore.add(
                Text.literal(
                    "§7Progress: §f"
                    + progress
                    + "/" + quest.required
                )
            );

            if (retrieval) {

                String summary =
                    ProgressStore.getProgressSummary(
                        player.getUuid(), quest
                    );

                if (summary != null
                        && !summary.isBlank()) {

                    addWrappedLore(
                        lore, summary, "§7"
                    );
                }
            }

            lore.add(
                Text.literal(
                    "§7Expires: "
                    + expirationColor(
                        expiration, now
                    )
                    + formatRemaining(
                        expiration, now
                    )
                )
            );

            lore.add(Text.literal(""));

            addRewardLore(lore, quest);

            lore.add(Text.literal(""));

            if (claimed) {

                lore.add(
                    Text.literal(
                        "§aReward already claimed."
                    )
                );

            } else if (expired) {

                lore.add(
                    Text.literal(
                        "§cThis quest has expired."
                    )
                );

            } else if (complete) {

                lore.add(
                    Text.literal(
                        "§aClick to claim reward."
                    )
                );

            } else if (retrieval) {

                lore.add(
                    Text.literal(
                        "§eClick to turn in required items."
                    )
                );

            } else {

                lore.add(
                    Text.literal(
                        "§7Complete the objective to claim."
                    )
                );
            }

            ItemStack icon = named(
                item,
                "§f" + quest.title + " - " + status,
                lore
            );

            menu.setStack(slot, icon);

            menu.mapQuest(
                slot,
                quest.id,
                rotationToken(quest, now)
            );

            slot++;
        }

        if (quests.isEmpty()) {

            menu.setStack(
                firstSlot,
                named(
                    Items.BARRIER,
                    "§7No quests in this rotation",
                    List.of()
                )
            );
        }
    }


    private static void addWrappedLore(
            List<Text> lore,
            String value,
            String color) {

        if (value == null || value.isEmpty()) {

            return;
        }

        String normalized = value
            .replace("\r\n", "\n")
            .replace('\r', '\n');

        String[] paragraphs =
            normalized.split("\n", -1);

        for (String paragraph : paragraphs) {

            if (paragraph.isBlank()) {

                lore.add(Text.literal(""));
                continue;
            }

            String[] words =
                paragraph.trim().split("\\s+");

            StringBuilder line =
                new StringBuilder();

            for (String word : words) {

                if (line.length() > 0
                        && line.length()
                            + word.length() + 1 > 42) {

                    lore.add(
                        Text.literal(
                            color + line
                        )
                    );

                    line.setLength(0);
                }

                // Split unusually long words so
                // they do not create very wide lore.

                while (word.length() > 42) {

                    if (line.length() > 0) {

                        lore.add(
                            Text.literal(
                                color + line
                            )
                        );

                        line.setLength(0);
                    }

                    int split = 42;

                    if (Character.isHighSurrogate(
                            word.charAt(split - 1))) {

                        split--;
                    }

                    lore.add(
                        Text.literal(
                            color
                                + word.substring(
                                    0, split
                                )
                        )
                    );

                    word = word.substring(split);
                }

                if (word.isEmpty()) {

                    continue;
                }

                if (line.length() > 0) {

                    line.append(' ');
                }

                line.append(word);
            }

            if (line.length() > 0) {

                lore.add(
                    Text.literal(color + line)
                );
            }
        }
    }


    private static void addRewardLore(
            List<Text> lore,
            QuestDefinition quest) {

        lore.add(
            Text.literal("§6Rewards:")
        );

        if (quest.rewardCommands == null
                || quest.rewardCommands.isEmpty()) {

            lore.add(
                Text.literal("§7None")
            );

            return;
        }

        boolean additional = false;

        for (String raw : quest.rewardCommands) {

            if (raw == null || raw.isBlank()) {
                continue;
            }

            String command = raw.trim();

            if (command.startsWith("/")) {

                command = command.substring(1);
            }

            String[] parts =
                command.split("\\s+");

            if (parts.length < 3
                    || parts.length > 4
                    || (!"give".equals(parts[0])
                        && !"minecraft:give".equals(parts[0]))
                    || !"{player}".equals(parts[1])) {

                additional = true;
                continue;
            }

            Identifier id =
                Identifier.tryParse(parts[2]);

            if (id == null
                    || !Registries.ITEM.containsId(id)) {

                additional = true;
                continue;
            }

            int amount = 1;

            if (parts.length == 4) {

                try {

                    amount =
                        Integer.parseInt(parts[3]);

                } catch (NumberFormatException exception) {

                    additional = true;
                    continue;
                }
            }

            if (amount <= 0) {

                additional = true;
                continue;
            }

            ItemStack stack =
                new ItemStack(
                    Registries.ITEM.get(id)
                );

            lore.add(
                Text.literal("§f- ")
                    .append(stack.getName())
                    .append(
                        Text.literal(
                            " §ex" + amount
                        )
                    )
            );
        }

        if (additional) {

            lore.add(
                Text.literal(
                    "§bAdditional rewards"
                )
            );
        }
    }

    public static void openAdminMenu(
            ServerPlayerEntity player) {

        if (!player.hasPermissionLevel(2)) {
            return;
        }

        QuestMenuInventory menu =
            new QuestMenuInventory(
                QuestMenuInventory.MenuKind.ADMIN
            );

        List<QuestDefinition> quests =
            QuestConfig.all();

        int slot = 0;

        for (QuestDefinition quest : quests) {

            if (slot >= 45) {
                break;
            }

            ItemStack icon = new ItemStack(
                quest.enabled
                    ? Items.LIME_DYE
                    : Items.GRAY_DYE
            );

            icon.set(
                DataComponentTypes.CUSTOM_NAME,
                Text.literal(
                    (quest.enabled
                        ? "[ON] "
                        : "[OFF] ")
                    + quest.title
                    + " (" + quest.required + ")"
                )
            );

            menu.setStack(slot, icon);

            menu.mapQuest(slot, quest.id);

            slot++;
        }

        ItemStack add =
            new ItemStack(Items.WRITABLE_BOOK);

        add.set(
            DataComponentTypes.CUSTOM_NAME,
            Text.literal("Create template quest")
        );

        menu.setStack(49, add);

        ItemStack reload =
            new ItemStack(Items.COMPASS);

        reload.set(
            DataComponentTypes.CUSTOM_NAME,
            Text.literal("Reload quest file")
        );

        menu.setStack(50, reload);

        ItemStack hint =
            new ItemStack(Items.PAPER);

        hint.set(
            DataComponentTypes.CUSTOM_NAME,
            Text.literal(
                "Left-click: enable/disable"
                + " | Right-click: change amount"
            )
        );

        menu.setStack(53, hint);

        open(
            player,
            menu,
            "Quest Admin Editor"
        );
    }

    private static void open(
            ServerPlayerEntity player,
            QuestMenuInventory menu,
            String title) {

        player.openHandledScreen(
            new SimpleNamedScreenHandlerFactory(
                (syncId, inventory, p) ->
                    GenericContainerScreenHandler
                        .createGeneric9x6(
                            syncId,
                            inventory,
                            menu
                        ),
                Text.literal(title)
            )
        );
    }


    public static void handleClick(
            ServerPlayerEntity player,
            QuestMenuInventory menu,
            int slot,
            int button) {

        if (menu.getKind()
                == QuestMenuInventory.MenuKind.PLAYER) {

            handlePlayerClick(
                player, menu, slot
            );

            return;
        }

        // Recheck admin permission on every action.

        if (!player.hasPermissionLevel(2)) {

            player.closeHandledScreen();

            return;
        }

        // Allow configuration reload even when
        // administrative saving is disabled.

        if (slot == 50) {

            QuestConfig.load();

            player.sendMessage(
                Text.literal(
                    QuestConfig.isReady()
                        ? "§aQuest configuration reloaded."
                        : "§cConfiguration reload failed. "
                            + "Check the server log."
                ),
                false
            );

            openAdminMenu(player);

            return;
        }

        if (!QuestConfig.isReady()) {

            player.sendMessage(
                Text.literal(
                    "§cQuest configuration is not ready. "
                    + "Check the server log and reload."
                ),
                false
            );

            return;
        }

        String questId = menu.questAt(slot);

        if (questId != null) {

            QuestDefinition quest =
                QuestConfig.get(questId);

            if (quest == null) {

                player.sendMessage(
                    Text.literal(
                        "§cQuest no longer exists."
                    ),
                    false
                );

                openAdminMenu(player);

                return;
            }

            if (button == 1) {

                // Match the restrictions used by
                // the custom administrative editor.


                boolean selected =
                    QuestRotationStore
                        .isSelectedInCurrentRotation(
                            questId
                        );

                boolean active =
                    QuestRotationStore.active()
                        .stream()
                        .anyMatch(
                            q -> questId.equals(q.id)
                        );

                if (quest.enabled) {

                    player.sendMessage(
                        Text.literal(
                            "§cDisable this quest before "
                            + "changing its required amount."
                        ),
                        false
                    );

                    return;
                }

                if (selected || active) {

                    player.sendMessage(
                        Text.literal(
                            "§cThis quest belongs to the "
                            + "current rotation. Wait for "
                            + "the rotation to reset before "
                            + "changing its required amount."
                        ),
                        false
                    );

                    return;
                }


                if ("retrieval".equalsIgnoreCase(
                        quest.objective)) {

                    player.sendMessage(
                        Text.literal(
                            "§cRetrieval quantities must "
                            + "be edited through item "
                            + "requirements."
                        ),
                        false
                    );

                    return;
                }

                // Protect existing player progress.
                // Match the custom administrative editor.

                if (!ProgressStore.isReady()) {

                    player.sendMessage(
                        Text.literal(
                            "§cPlayer quest progress is unavailable. "
                            + "Check the server log before "
                            + "changing quest requirements."
                        ),
                        false
                    );

                    return;
                }

                if (ProgressStore.hasQuestHistory(questId)) {

                    player.sendMessage(
                        Text.literal(
                            "§cThis quest has existing player records. "
                            + "Duplicate the quest to change "
                            + "its required amount."
                        ),
                        false
                    );

                    return;
                }


                if (quest.required >= 9999) {

                    player.sendMessage(
                        Text.literal(
                            "§cMaximum required quantity "
                            + "is 9999."
                        ),
                        false
                    );

                    return;
                }

                int expected = (int) Math.max(
                    1L,
                    Math.min(
                        9999L,
                        (long) quest.required + 1L
                    )
                );

                QuestConfig.adjustRequired(
                    questId, 1
                );

                QuestDefinition updated =
                    QuestConfig.get(questId);

                if (updated == null
                        || updated.required != expected) {

                    player.sendMessage(
                        Text.literal(
                            "§cCould not save quest quantity."
                        ),
                        false
                    );

                    return;
                }

                player.sendMessage(
                    Text.literal(
                        "§aRequired quantity updated to "
                        + updated.required + "."
                    ),
                    false
                );

            } else if (button == 0) {

                boolean enabled = !quest.enabled;

                if (!QuestConfig.setEnabled(
                        questId, enabled)) {

                    player.sendMessage(
                        Text.literal(
                            "§cCould not update quest status."
                        ),
                        false
                    );

                    return;
                }

                player.sendMessage(
                    Text.literal(
                        enabled
                            ? "§aQuest enabled."
                            : "§aQuest disabled."
                    ),
                    false
                );

            } else {

                return;
            }

            QuestRotationStore.refresh();

            openAdminMenu(player);

        } else if (slot == 49) {

            QuestDefinition created =
                QuestConfig.createTemplateQuest();

            if (created == null) {

                player.sendMessage(
                    Text.literal(
                        "§cCould not create quest draft. "
                        + "Check the server log."
                    ),
                    false
                );

                return;
            }

            player.sendMessage(
                Text.literal(
                    "§aCreated disabled quest draft: §f"
                    + created.id
                    + ". Right-click to increase its "
                    + "required amount; left-click "
                    + "to enable it."
                ),
                false
            );

            openAdminMenu(player);
        }
    }


    private static void handlePlayerClick(
            ServerPlayerEntity player,
            QuestMenuInventory menu,
            int slot) {

        int page = menu.getEventPage();

        if (slot == PREVIOUS_SLOT) {

            openPlayerMenu(
                player, page - 1
            );

            return;
        }

        if (slot == NEXT_SLOT) {

            openPlayerMenu(
                player, page + 1
            );

            return;
        }

        if (slot == REFRESH_SLOT) {

            openPlayerMenu(player, page);

            return;
        }

        String questId = menu.questAt(slot);

        if (questId == null) {
            return;
        }

        QuestDefinition quest =
            QuestRotationStore.active()
                .stream()
                .filter(q ->
                    q.id.equals(questId))
                .findFirst()
                .orElse(null);

        long now = QuestSchedule.now();

        if (quest == null
                || !rotationToken(quest, now)
                    .equals(
                        menu.rotationTokenAt(slot)
                    )) {

            player.sendMessage(
                Text.literal(
                    "§eThis quest rotation has changed."
                    + " The journal has been refreshed."
                ),
                false
            );

            openPlayerMenu(player, page);

            return;
        }

        if ("event".equalsIgnoreCase(
                quest.period)
                && !QuestSchedule.isEventActive(
                    quest, now)) {

            player.sendMessage(
                Text.literal(
                    "§cThis event has expired."
                ),
                false
            );

            openPlayerMenu(player, page);

            return;
        }

        boolean claimed =
            ProgressStore.isClaimed(
                player.getUuid(), quest
            );

        boolean complete =
            ProgressStore.isComplete(
                player.getUuid(), quest
            );

        boolean retrieval =
            quest.itemRequirements != null
            && !quest.itemRequirements.isEmpty();

        if (claimed) {

            player.sendMessage(
                Text.literal(
                    "§eYou already claimed this reward."
                ),
                false
            );

        } else if (retrieval && !complete) {

            int turnedIn =
                ProgressStore.turnInItems(
                    player, quest
                );

            if (turnedIn > 0) {

                player.sendMessage(
                    Text.literal(
                        "§aTurned in "
                        + turnedIn + " item(s)."
                    ),
                    false
                );

            } else {

                player.sendMessage(
                    Text.literal(
                        "§eNo required items could"
                        + " be turned in."
                    ),
                    false
                );
            }

        } else if (ProgressStore.claim(
                player, quest)) {

            player.sendMessage(
                Text.literal(
                    "§aReward claimed: §f"
                    + quest.title
                ),
                false
            );

        } else {

            player.sendMessage(
                Text.literal(
                    "§eQuest is not complete yet,"
                    + " or its reward is unavailable."
                ),
                false
            );
        }

        openPlayerMenu(player, page);
    }

    private static Item iconFor(
            String objective) {

        if (objective == null) {
            return Items.BOOK;
        }

        return switch (objective) {

            case "battle_win" ->
                Items.DIAMOND_SWORD;

            case "walk_blocks" ->
                Items.COMPASS;

            case "block_break" ->
                Items.IRON_PICKAXE;

            case "catch_type" ->
                Items.FIRE_CHARGE;

            case "catch_species" ->
                Items.PAPER;

            default ->
                Items.BOOK;
        };
    }
}
