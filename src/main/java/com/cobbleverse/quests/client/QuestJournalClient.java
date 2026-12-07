
package com.cobbleverse.quests.client;

import com.cobbleverse.quests.network.QuestJournalNetworking.JournalPayload;
import com.cobbleverse.quests.network.QuestJournalNetworking.ActionPayload;
import com.cobbleverse.quests.network.QuestJournalNetworking.QuestEntry;
import com.cobbleverse.quests.network.QuestJournalNetworking.JournalData;
import com.cobbleverse.quests.network.QuestAdminNetworking.AdminData;
import com.cobbleverse.quests.network.QuestAdminNetworking.AdminDataPayload;

import com.google.gson.Gson;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;

import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;

import org.lwjgl.glfw.GLFW;

import java.util.List;

public final class QuestJournalClient
        implements ClientModInitializer {

    private static final Gson GSON = new Gson();

    private static KeyBinding journalKey;

    private static List<QuestEntry> entries =
        List.of();

    private static long serverTime = 0L;
    private static long receivedAt = 0L;

    private static long dailyReset = 0L;
    private static long weeklyReset = 0L;

    private static int refreshTicks = 0;
    private static com.cobbleverse.quests.config.JournalTitles titles = com.cobbleverse.quests.config.JournalTitles.DEFAULT;
    public static com.cobbleverse.quests.config.JournalTitles titles() { return titles; }

    private static final int REFRESH_INTERVAL = 40;

    @Override
    public void onInitializeClient() {

        // Register administrative Pokemon catalog
        // networking and connection lifecycle.

QuestSpeciesClient.register();
QuestTrainerClient.register();


        // Customizable Minecraft keybind.

        journalKey = KeyBindingHelper.registerKeyBinding(
            new KeyBinding(
                "Open Quest Journal",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_J,
                "Cobbleverse Quests"
            )
        );
// Receive administrative quest information.

ClientPlayNetworking.registerGlobalReceiver(
    AdminDataPayload.ID,
    (payload, context) -> {

        AdminData data;

        try {

            data = GSON.fromJson(
                payload.json(),
                AdminData.class
            );

        } catch (RuntimeException exception) {

            return;
        }

        if (data == null
                || data.quests() == null) {

            return;
        }

context.client().execute(() -> {

if (context.client().currentScreen instanceof QuestSettingsScreen settings) {
    settings.applyAdminData(data);
} else if (context.client().currentScreen instanceof QuestItemEditor itemEditor) {
    itemEditor.applyAdminData(data);
} else if (context.client().currentScreen
        instanceof QuestObjectiveScreen objectiveEditor) {

    objectiveEditor.applyAdminData(data);

} else if (context.client().currentScreen
        instanceof QuestEditScreen editor) {

    editor.applyAdminData(data);

    } else if (context.client().currentScreen
            instanceof QuestAdminScreen screen) {

        screen.applyAdminData(data);

    } else if (data.openScreen()) {

        QuestAdminScreen opened = new QuestAdminScreen(data.quests());
        opened.applyAdminData(data);
        context.client().setScreen(opened);
    }
});
    }
);
        // Receive journal information.

        ClientPlayNetworking.registerGlobalReceiver(
            JournalPayload.ID,
            (payload, context) -> {

                JournalData data;

                try {

                    data = GSON.fromJson(
                        payload.json(),
                        JournalData.class
                    );

                } catch (RuntimeException exception) {

                    return;
                }

                if (data == null
                        || data.quests() == null) {

                    return;
                }

                context.client().execute(() -> {

                    entries = List.copyOf(
                        data.quests()
                    );

                    serverTime = data.serverTime();
                    receivedAt = System.nanoTime();

                    titles = data.titles() != null && data.titles().valid() ? data.titles() : com.cobbleverse.quests.config.JournalTitles.DEFAULT;
                    dailyReset = data.dailyReset();
                    weeklyReset = data.weeklyReset();

                    if (context.client().currentScreen
                            instanceof QuestJournalScreen screen) {

                        screen.updateQuests(entries);

                    } else if (data.openScreen()) {

                        context.client().setScreen(
                            new QuestJournalScreen(entries)
                        );
                    }
                });
            }
        );

        // Clear old data when leaving a server.

        ClientPlayConnectionEvents.DISCONNECT.register(
            (handler, client) -> {

                entries = List.of();

                serverTime = 0L;
                receivedAt = 0L;

                dailyReset = 0L;
                weeklyReset = 0L;

                refreshTicks = 0;
                titles = com.cobbleverse.quests.config.JournalTitles.DEFAULT;
            }
        );

        // Hotkey and automatic refresh.

        ClientTickEvents.END_CLIENT_TICK.register(
            client -> {

                while (journalKey.wasPressed()) {

                    if (client.player == null) {
                        continue;
                    }

                    if (client.currentScreen != null) {
                        continue;
                    }

                    if (ClientPlayNetworking.canSend(
                            ActionPayload.ID)) {

                        sendAction("open", "");

                    } else {

                        client.player.sendMessage(
                            Text.literal(
                                "Quest Journal is not supported "
                                + "by this server version."
                            ),
                            true
                        );
                    }
                }

                if (client.player != null
                        && client.currentScreen
                            instanceof QuestJournalScreen) {

                    refreshTicks++;

                    if (refreshTicks >= REFRESH_INTERVAL) {

                        refreshTicks = 0;

                        sendAction("refresh", "");
                    }

                } else {

                    refreshTicks = 0;
                }
            }
        );
    }

    // Estimated server time using a monotonic clock.
    // Changes to the player's system clock do not
    // affect the countdown.

    public static long estimatedServerTime() {

        if (serverTime == 0L) {
            return System.currentTimeMillis();
        }

        long elapsed =
            (System.nanoTime() - receivedAt)
                / 1_000_000L;

        return serverTime + Math.max(0L, elapsed);
    }

    public static long getDailyReset() {
        return dailyReset;
    }

    public static long getWeeklyReset() {
        return weeklyReset;
    }

    public static long remainingTime(long expiration) {

        if (expiration == Long.MAX_VALUE) {
            return Long.MAX_VALUE;
        }

        return Math.max(
            0L,
            expiration - estimatedServerTime()
        );
    }

    public static String formatRemaining(long expiration) {

        if (expiration == Long.MAX_VALUE) {
            return "No expiration";
        }

        long remaining = remainingTime(expiration);

        if (remaining <= 0L) {
            return "Expired";
        }

        long seconds = (remaining + 999L) / 1000L;

        long days = seconds / 86400L;
        long hours = (seconds % 86400L) / 3600L;
        long minutes = (seconds % 3600L) / 60L;
        long secs = seconds % 60L;

        if (days > 0L) {

            return String.format(
                java.util.Locale.ROOT,
                "%dd %02dh %02dm",
                days, hours, minutes
            );
        }

        return String.format(
            java.util.Locale.ROOT,
            "%02dh %02dm %02ds",
            hours, minutes, secs
        );
    }

    public static void sendAction(
            String action, String questId) {

        if (!ClientPlayNetworking.canSend(
                ActionPayload.ID)) {

            return;
        }

        String token = "";

        if ("claim".equals(action)
                || "turn_in".equals(action)) {

            QuestEntry quest = entries.stream()
                .filter(q -> q.id().equals(questId))
                .findFirst()
                .orElse(null);

            if (quest == null) {
                return;
            }

            if (remainingTime(quest.expiresAt()) <= 0L) {

                ClientPlayNetworking.send(
                    new ActionPayload(
                        "refresh", "", ""
                    )
                );

                return;
            }

            token = quest.rotationToken();
        }

        ClientPlayNetworking.send(
            new ActionPayload(
                action,
                questId,
                token
            )
        );
    }
}
