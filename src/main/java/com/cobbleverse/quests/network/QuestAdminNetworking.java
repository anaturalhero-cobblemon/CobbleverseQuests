
package com.cobbleverse.quests.network;

import com.cobbleverse.quests.CobbleverseQuests;
import com.cobbleverse.quests.config.QuestConfig;
import com.cobbleverse.quests.config.QuestDefinition;
import com.cobbleverse.quests.data.QuestRotationStore;
import com.cobbleverse.quests.gui.QuestMenus;

import com.google.gson.Gson;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class QuestAdminNetworking {

    private static final Gson GSON = new Gson();

    private static final long REQUEST_INTERVAL_NS =
        500_000_000L;

    private static final int MAX_RESPONSE_LENGTH =
        30000;

    private static final int MAX_EDIT_LENGTH =
        4096;

    private static final Map<UUID, Long> LAST_REQUEST =
        new ConcurrentHashMap<>();

    private QuestAdminNetworking() {}

    // Server-to-client administrative quest data.

    public record AdminDataPayload(String json)
            implements CustomPayload {

        public static final Id<AdminDataPayload> ID =
            new Id<>(Identifier.of(
                "cobbleversequests",
                "admin_data_v1"
            ));

        public static final
            PacketCodec<RegistryByteBuf, AdminDataPayload>
                CODEC = PacketCodec.tuple(
                    PacketCodecs.STRING,
                    AdminDataPayload::json,
                    AdminDataPayload::new
                );

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    // Read-only administrative requests.

    public record AdminRequestPayload(String action)
            implements CustomPayload {

        public static final Id<AdminRequestPayload> ID =
            new Id<>(Identifier.of(
                "cobbleversequests",
                "admin_request_v1"
            ));

        public static final
            PacketCodec<RegistryByteBuf, AdminRequestPayload>
                CODEC = PacketCodec.tuple(
                    PacketCodecs.STRING,
                    AdminRequestPayload::action,
                    AdminRequestPayload::new
                );

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    // Separate packet for administrative changes.

    public record AdminEditPayload(String json)
            implements CustomPayload {

        public static final Id<AdminEditPayload> ID =
            new Id<>(Identifier.of(
                "cobbleversequests",
                "admin_edit_v1"
            ));

        public static final
            PacketCodec<RegistryByteBuf, AdminEditPayload>
                CODEC = PacketCodec.tuple(
                    PacketCodecs.STRING,
                    AdminEditPayload::json,
                    AdminEditPayload::new
                );

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    // Complete administrative snapshot.

    public record AdminData(
        boolean openScreen,
        List<QuestDefinition> quests,
        String selectedQuestId,
        String message,
        boolean success
    ) {}

    // Basic editable fields.
    // Advanced fields remain server-controlled.

    public record BasicEdit(
        String title,
        String description,
        String category,
        int required
    ) {}

    // Administrative mutation request.

    public record AdminEditRequest(
        String action,
        String questId,
        String period,
        String expectedRevision,
        BasicEdit edit
    ) {}

    public static void registerPayloads() {

        PayloadTypeRegistry.playS2C().register(
            AdminDataPayload.ID,
            AdminDataPayload.CODEC
        );

        PayloadTypeRegistry.playC2S().register(
            AdminRequestPayload.ID,
            AdminRequestPayload.CODEC
        );

        PayloadTypeRegistry.playC2S().register(
            AdminEditPayload.ID,
            AdminEditPayload.CODEC
        );
    }

    public static boolean canAdmin(
            ServerPlayerEntity player) {

        return player != null
            && player.hasPermissionLevel(2);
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

    private static void denyAccess(
            ServerPlayerEntity player) {

        player.sendMessage(
            Text.literal(
                "You do not have permission "
                + "to administer quests."
            ),
            false
        );
    }

    // A revision identifies the exact quest definition
    // the administrator was viewing.
    // Stale edits are rejected rather than overwriting
    // changes made by another administrator.

    public static String revision(
            QuestDefinition quest) {

        if (quest == null) {

            return "";
        }

        try {

            MessageDigest digest =
                MessageDigest.getInstance("SHA-256");

            byte[] bytes = digest.digest(
                GSON.toJson(quest).getBytes(
                    StandardCharsets.UTF_8
                )
            );

            return HexFormat.of().formatHex(bytes);

        } catch (NoSuchAlgorithmException exception) {

            throw new IllegalStateException(exception);
        }
    }

    // Shared helper for the future admin editor.

    public static AdminEditPayload editPayload(
            AdminEditRequest request) {

        return new AdminEditPayload(
            GSON.toJson(request)
        );
    }

    public static void registerServerReceivers() {

        ServerPlayConnectionEvents.DISCONNECT.register(
            (handler, server) ->
                LAST_REQUEST.remove(
                    handler.player.getUuid()
                )
        );

        // Read-only requests.

        ServerPlayNetworking.registerGlobalReceiver(
            AdminRequestPayload.ID,
            (payload, context) -> {

                ServerPlayerEntity player =
                    context.player();

                String action = payload.action();

                if (!"open".equals(action)
                        && !"refresh".equals(action)) {

                    return;
                }

                if (!allowRequest(player.getUuid())) {

                    return;
                }

                context.server().execute(() -> {

                    if (!canAdmin(player)) {

                        denyAccess(player);
                        return;
                    }

                    sendAdminData(
                        player,
                        "open".equals(action)
                    );
                });
            }
        );

        // Configuration mutation requests.

        ServerPlayNetworking.registerGlobalReceiver(
            AdminEditPayload.ID,
            (payload, context) -> {

                ServerPlayerEntity player =
                    context.player();

                if (payload.json() == null
                        || payload.json().length()
                            > MAX_EDIT_LENGTH) {

                    return;
                }

                if (!allowRequest(player.getUuid())) {

                    return;
                }

                context.server().execute(() -> {

                    // Never trust client permissions.

                    if (!canAdmin(player)) {

                        denyAccess(player);
                        return;
                    }

                    if (!ServerPlayNetworking.canSend(
                            player,
                            AdminDataPayload.ID)) {

                        return;
                    }

                    AdminEditRequest request;

                    try {

                        request = GSON.fromJson(
                            payload.json(),
                            AdminEditRequest.class
                        );

                    } catch (RuntimeException exception) {

                        sendResult(
                            player,
                            false,
                            "",
                            "Invalid administrative request."
                        );

                        return;
                    }

                    if (request == null
                            || request.action() == null) {

                        sendResult(
                            player,
                            false,
                            "",
                            "Invalid administrative request."
                        );

                        return;
                    }

                    handleEdit(player, request);
                });
            }
        );
    }

    private static boolean validText(
            String value,
            int maximum,
            boolean allowEmpty) {

        if (value == null
                || value.length() > maximum) {

            return false;
        }

        if (!allowEmpty && value.isBlank()) {

            return false;
        }

        return value.chars().noneMatch(
            c -> Character.isISOControl(c)
                || c == 0x00A7
        );
    }

    private static String normalizeDescription(
            String value) {

        if (value == null) {

            return "";
        }

        return value
            .replace("\r\n", "\n")
            .replace('\r', '\n');
    }

    private static boolean validDescription(
            String value) {

        if (value == null
                || value.length() > 500) {

            return false;
        }

        String normalized =
            normalizeDescription(value);

        // Allow up to 12 explicit lines.
        // Automatic visual wrapping is separate.

        long lineCount = 1L
            + normalized.chars()
                .filter(c -> c == '\n')
                .count();

        if (lineCount > 12) {

            return false;
        }

        // Permit line breaks but reject other
        // control characters and formatting codes.

        return normalized.chars().noneMatch(
            c -> c == 0x00A7
                || (
                    Character.isISOControl(c)
                    && c != '\n'
                )
        );
    }


    private static boolean validPeriod(
            String period) {

        return "daily".equals(period)
            || "weekly".equals(period)
            || "event".equals(period);
    }

    private static boolean isActive(
            String questId) {

        return QuestRotationStore.active()
            .stream()
            .anyMatch(q -> questId.equals(q.id));
    }

    private static void handleEdit(
            ServerPlayerEntity player,
            AdminEditRequest request) {

        if (!canAdmin(player)) {

            denyAccess(player);
            return;
        }

        if (!QuestConfig.isReady()) {

            sendResult(
                player,
                false,
                "",
                "Quest configuration is not ready. "
                    + "Check the server log and reload."
            );

            return;
        }

        String action = request.action();

        if ("create".equals(action)) {

            if (!validPeriod(request.period())) {

                sendResult(
                    player,
                    false,
                    "",
                    "Invalid quest period."
                );

                return;
            }

            QuestDefinition created =
                QuestConfig.createQuest(
                    request.period()
                );

            if (created == null) {

                sendResult(
                    player,
                    false,
                    "",
                    "Could not create quest."
                );

                return;
            }

            completeChange(
                player,
                action,
                created.id,
                "Quest draft created."
            );

            return;
        }

        if (!"duplicate".equals(action)
                && !"enable".equals(action)
                && !"disable".equals(action)
                && !"delete".equals(action)
                && !"save_basic".equals(action)) {

            sendResult(
                player,
                false,
                "",
                "Unsupported administrative action."
            );

            return;
        }

        String id = request.questId();

        if (!validText(id, 256, false)) {

            sendResult(
                player,
                false,
                "",
                "Invalid quest ID."
            );

            return;
        }

        QuestDefinition original =
            QuestConfig.get(id);

        if (original == null) {

            sendResult(
                player,
                false,
                "",
                "Quest no longer exists."
            );

            return;
        }

        // Reject stale changes.

        if (!revision(original).equals(
                request.expectedRevision())) {

            sendResult(
                player,
                false,
                id,
                "Quest changed since it was opened. "
                    + "Review the refreshed definition."
            );

            return;
        }

        switch (action) {

            case "duplicate" -> {

                QuestDefinition duplicate =
                    QuestConfig.duplicateQuest(id);

                if (duplicate == null) {

                    sendResult(
                        player,
                        false,
                        id,
                        "Could not duplicate quest."
                    );

                    return;
                }

                completeChange(
                    player,
                    action,
                    duplicate.id,
                    "Disabled quest copy created."
                );
            }

            case "enable" -> {

                if (!QuestConfig.setEnabled(id, true)) {

                    sendResult(
                        player,
                        false,
                        id,
                        "Could not enable quest."
                    );

                    return;
                }

                completeChange(
                    player,
                    action,
                    id,
                    "Quest enabled."
                );
            }

            case "disable" -> {

                if (!QuestConfig.setEnabled(id, false)) {

                    sendResult(
                        player,
                        false,
                        id,
                        "Could not disable quest."
                    );

                    return;
                }

                completeChange(
                    player,
                    action,
                    id,
                    "Quest disabled."
                );
            }

            case "delete" -> {

                // Require disabling before deletion.

                if (original.enabled) {

                    sendResult(
                        player,
                        false,
                        id,
                        "Disable this quest before deleting it."
                    );

                    return;
                }

                if (!QuestConfig.deleteQuest(id)) {

                    sendResult(
                        player,
                        false,
                        id,
                        "Could not delete quest."
                    );

                    return;
                }

                completeChange(
                    player,
                    action,
                    id,
                    "Quest deleted."
                );
            }

            case "save_basic" -> {

                saveBasic(
                    player,
                    original,
                    request.edit()
                );
            }
        }
    }

    private static void saveBasic(
            ServerPlayerEntity player,
            QuestDefinition original,
            BasicEdit edit) {

        String id = original.id;

        if (edit == null
                || !validText(edit.title(), 100, false)
                || !validDescription(edit.description())
                || !validText(
                    edit.category(), 64, false)
                || edit.required() < 1
                || edit.required() > 9999) {

            sendResult(
                player,
                false,
                id,
                "Invalid quest settings."
            );

            return;
        }

        // Do not change the required amount of an
        // active quest while players are completing it.

        if (edit.required() != original.required
                && (original.enabled || isActive(id))) {

            sendResult(
                player,
                false,
                id,
                "Disable the quest before changing "
                    + "its required amount."
            );

            return;
        }

        // Retrieval quantities must match the
        // item requirements. Edit those in Step 28.

        if ("retrieval".equalsIgnoreCase(
                original.objective)
                && edit.required() != original.required) {

            sendResult(
                player,
                false,
                id,
                "Retrieval quantities must be edited "
                    + "through item requirements."
            );

            return;
        }

        // Copy the server's original definition.
        // Never accept an entire replacement quest
        // or arbitrary reward commands from a client.

        QuestDefinition updated = GSON.fromJson(
            GSON.toJson(original),
            QuestDefinition.class
        );

        updated.title = edit.title().trim();

updated.description =
    normalizeDescription(edit.description()).strip();

        updated.category =
            edit.category().trim();

        updated.required =
            edit.required();

        if (!QuestConfig.replaceQuest(id, updated)) {

            sendResult(
                player,
                false,
                id,
                "Could not save quest settings."
            );

            return;
        }

        completeChange(
            player,
            "save_basic",
            id,
            "Quest settings saved."
        );
    }

    private static void completeChange(
            ServerPlayerEntity player,
            String action,
            String questId,
            String message) {

        // Preserve the current rotation.
        // Do not randomly redraw quests after edits.

        QuestRotationStore.refresh();

        CobbleverseQuests.LOGGER.info(
            "Quest admin action: player={}, action={}, quest={}",
            player.getGameProfile().getName(),
            action,
            questId
        );

        sendResult(
            player,
            true,
            questId,
            message
        );
    }

    private static void sendResult(
            ServerPlayerEntity player,
            boolean success,
            String selectedQuestId,
            String message) {

        if (!canAdmin(player)) {

            return;
        }

        player.sendMessage(
            Text.literal(
                (success ? "[Quests] " : "[Quests Error] ")
                    + message
            ),
            false
        );

        sendAdminData(
            player,
            false,
            selectedQuestId,
            message,
            success
        );
    }

    public static void openAdmin(
            ServerPlayerEntity player) {

        if (!canAdmin(player)) {

            denyAccess(player);
            return;
        }

        if (ServerPlayNetworking.canSend(
                player,
                AdminDataPayload.ID)) {

            sendAdminData(player, true);

        } else {

            QuestMenus.openAdminMenu(player);
        }
    }

    public static void sendAdminData(
            ServerPlayerEntity player,
            boolean openScreen) {

        sendAdminData(
            player,
            openScreen,
            "",
            "",
            true
        );
    }

    private static void sendAdminData(
            ServerPlayerEntity player,
            boolean openScreen,
            String selectedQuestId,
            String message,
            boolean success) {

        if (!canAdmin(player)) {

            return;
        }

        if (!ServerPlayNetworking.canSend(
                player,
                AdminDataPayload.ID)) {

            return;
        }

        AdminData data = new AdminData(
            openScreen,
            QuestConfig.all(),
            selectedQuestId,
            message,
            success
        );

        String json = GSON.toJson(data);

        if (json.length() > MAX_RESPONSE_LENGTH) {

            player.sendMessage(
                Text.literal(
                    "The quest pool is too large "
                    + "for the current admin data packet."
                ),
                false
            );

            if (openScreen) {

                QuestMenus.openAdminMenu(player);
            }

            return;
        }

        ServerPlayNetworking.send(
            player,
            new AdminDataPayload(json)
        );
    }
}
