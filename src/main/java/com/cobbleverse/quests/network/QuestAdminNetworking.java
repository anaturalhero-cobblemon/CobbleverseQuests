
package com.cobbleverse.quests.network;

import com.cobbleverse.quests.CobbleverseQuests;
import com.cobbleverse.quests.config.QuestConfig;
import com.cobbleverse.quests.config.QuestDefinition;
import com.cobbleverse.quests.config.QuestCondition;
import com.cobbleverse.quests.config.QuestObjectiveValidator;
import com.cobbleverse.quests.data.ProgressStore;
import com.cobbleverse.quests.data.QuestRotationStore;
import com.cobbleverse.quests.gui.QuestMenus;

import com.google.gson.Gson;
import com.cobbleverse.quests.config.ItemRequirement;
import com.cobbleverse.quests.config.JournalTitles;
import com.cobbleverse.quests.config.RotationSettings;
import com.cobbleverse.quests.data.QuestSchedule;
import net.minecraft.registry.Registries;
import net.minecraft.item.Items;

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

import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Locale;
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

    // --------------------------------------------------
    // NETWORK PAYLOADS
    // --------------------------------------------------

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

    // --------------------------------------------------
    // ADMINISTRATIVE DATA
    // --------------------------------------------------

public record AdminData(
    boolean openScreen,
    List<QuestDefinition> quests,
    String selectedQuestId,
    String message,
    boolean success,
    List<String> activeIds,
    JournalTitles titles,
    int dailyQuestCount,
    int weeklyQuestCount
) {}

    public record BasicEdit(
        String title,
        String description,
        String category,
        int required
    ) {}


public record ObjectiveEdit(
    String objective,
    String target,
    String matchMode,
    List<QuestCondition> conditions,
    int required,
    String winCondition,
    String trainerDisplayName,
    String trainerSource
) {

    public ObjectiveEdit(
            String objective,
            String target,
            String matchMode,
            List<QuestCondition> conditions,
            int required,
            String winCondition,
            String trainerDisplayName) {

        this(
            objective,
            target,
            matchMode,
            conditions,
            required,
            winCondition,
            trainerDisplayName,
            "ANY"
        );
    }

    public ObjectiveEdit(
            String objective,
            String target,
            String matchMode,
            List<QuestCondition> conditions,
            int required) {

        this(
            objective,
            target,
            matchMode,
            conditions,
            required,
            "TOTAL",
            "",
            "ANY"
        );
    }
}



public record SettingsEdit(
    String start,
    String end,
    int weight,
    JournalTitles titles,
    int dailyQuestCount,
    int weeklyQuestCount
) {

    public SettingsEdit(
            String start,
            String end,
            int weight,
            JournalTitles titles) {

        this(
            start,
            end,
            weight,
            titles,
            0,
            0
        );
    }
}

public static String tabSettingsRevision(
        JournalTitles titles,
        int daily,
        int weekly) {

    return GSON.toJson(titles)
        + "|" + daily
        + "|" + weekly;
}



    public record AdminEditRequest(
        String action,
        String questId,
        String period,
        String expectedRevision,
        BasicEdit edit,
        ObjectiveEdit objectiveEdit,
        List<ItemRequirement> items, SettingsEdit settings
    ) {
        public AdminEditRequest(String action, String questId, String period, String expectedRevision, BasicEdit edit, ObjectiveEdit objectiveEdit, List<ItemRequirement> items) {
            this(action, questId, period, expectedRevision, edit, objectiveEdit, items, null);
        }
        public AdminEditRequest(String action, String questId, String period, String expectedRevision, BasicEdit edit, ObjectiveEdit objectiveEdit) {
            this(action, questId, period, expectedRevision, edit, objectiveEdit, null);
        }

        // Preserve compatibility with existing
        // administrative screens and basic edits.

        public AdminEditRequest(
                String action,
                String questId,
                String period,
                String expectedRevision,
                BasicEdit edit) {

            this(
                action,
                questId,
                period,
                expectedRevision,
                edit,
                null
            );
        }
    }

    // --------------------------------------------------
    // PAYLOAD REGISTRATION
    // --------------------------------------------------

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

    // --------------------------------------------------
    // PERMISSIONS AND RATE LIMITING
    // --------------------------------------------------

    public static boolean canAdmin(
            ServerPlayerEntity player) {

        return player != null
            && player.hasPermissionLevel(2);
    }

    private static boolean allowRequest(UUID uuid) {

        long now = System.nanoTime();

        boolean[] allowed = {false};

        LAST_REQUEST.compute(
            uuid,
            (id, previous) -> {

                if (previous == null
                        || now - previous
                            >= REQUEST_INTERVAL_NS) {

                    allowed[0] = true;

                    return now;
                }

                return previous;
            }
        );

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

    // --------------------------------------------------
    // REVISION VALIDATION
    // --------------------------------------------------

    public static String revision(
            QuestDefinition quest) {

        if (quest == null) {
            return "";
        }

        try {

            MessageDigest digest =
                MessageDigest.getInstance(
                    "SHA-256"
                );

            byte[] bytes = digest.digest(
                GSON.toJson(quest).getBytes(
                    StandardCharsets.UTF_8
                )
            );

            return HexFormat.of()
                .formatHex(bytes);

        } catch (
                NoSuchAlgorithmException exception) {

            throw new IllegalStateException(
                exception
            );
        }
    }

    public static AdminEditPayload editPayload(
            AdminEditRequest request) {

        return new AdminEditPayload(
            GSON.toJson(request)
        );
    }

    public static boolean fitsEditPacket(
            AdminEditRequest request) {

        if (request == null) {
            return false;
        }

        return GSON.toJson(request).length()
            <= MAX_EDIT_LENGTH;
    }

    // --------------------------------------------------
    // SERVER NETWORK RECEIVERS
    // --------------------------------------------------

    public static void registerServerReceivers() {

        ServerPlayConnectionEvents.DISCONNECT.register(
            (handler, server) ->
                LAST_REQUEST.remove(
                    handler.player.getUuid()
                )
        );

        // Read-only administrative requests.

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

                if (!allowRequest(
                        player.getUuid())) {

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

        // Administrative mutation requests.

        ServerPlayNetworking.registerGlobalReceiver(
            AdminEditPayload.ID,
            (payload, context) -> {

                ServerPlayerEntity player =
                    context.player();

                if (!allowRequest(
                        player.getUuid())) {

                    return;
                }

                context.server().execute(() -> {

                    if (!canAdmin(player)) {

                        denyAccess(player);

                        return;
                    }

                    if (!ServerPlayNetworking.canSend(
                            player,
                            AdminDataPayload.ID)) {

                        return;
                    }

                    if (payload.json() == null
                            || payload.json().length()
                                > MAX_EDIT_LENGTH) {

                        sendResult(
                            player,
                            false,
                            "",
                            "Administrative request is too large."
                        );

                        return;
                    }

                    AdminEditRequest request;

                    try {

                        request = GSON.fromJson(
                            payload.json(),
                            AdminEditRequest.class
                        );

                    } catch (
                            RuntimeException exception) {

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

                    handleEdit(
                        player,
                        request
                    );
                });
            }
        );
    }

    // --------------------------------------------------
    // SHARED TEXT VALIDATION
    // --------------------------------------------------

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

        long lineCount = 1L
            + normalized.chars()
                .filter(c -> c == '\n')
                .count();

        if (lineCount > 12) {

            return false;
        }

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

        // Protect selected daily and weekly quests,
        // including quests that have been disabled.

        if (QuestRotationStore
                .isSelectedInCurrentRotation(questId)) {

            return true;
        }

        // Preserve existing active quest protection,
        // including scheduled and permanent events.

        return QuestRotationStore.active()
            .stream()
            .anyMatch(
                q -> questId.equals(q.id)
            );
    }


    // --------------------------------------------------
    // PLAYER PROGRESS PROTECTION
    // --------------------------------------------------

    private static boolean checkProgressProtection(
            ServerPlayerEntity player,
            String questId) {

        if (!ProgressStore.isReady()) {

            sendResult(
                player,
                false,
                questId,
                "Player quest progress is unavailable. "
                    + "Check the server log before "
                    + "changing quest requirements."
            );

            return false;
        }

        if (ProgressStore.hasQuestHistory(questId)) {

            sendResult(
                player,
                false,
                questId,
                "This quest has existing player records. "
                    + "Duplicate the quest to change "
                    + "its objective or required amount."
            );

            return false;
        }

        return true;
    }

    // --------------------------------------------------
    // ADMINISTRATIVE ACTION ROUTING
    // --------------------------------------------------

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
        if ("save_titles".equals(action)) {
            if (!GSON.toJson(JournalTitles.current()).equals(request.expectedRevision()) || request.settings() == null || !JournalTitles.save(request.settings().titles())) {
                sendResult(player, false, "", "Invalid or stale journal titles, or save failed."); return;
            }
            completeChange(player, action, "", "Journal titles saved."); return;
        }

        if ("save_tab_settings".equals(action)) {

            SettingsEdit settings = request.settings();

            JournalTitles oldTitles =
                JournalTitles.current();

            int oldDaily =
                RotationSettings.dailyQuestCount();

            int oldWeekly =
                RotationSettings.weeklyQuestCount();

            String revision = tabSettingsRevision(
                oldTitles,
                oldDaily,
                oldWeekly
            );

            if (!revision.equals(
                    request.expectedRevision())) {

                sendResult(
                    player,
                    false,
                    "",
                    "Settings changed. Refresh and try again."
                );

                return;
            }

            if (settings == null
                    || settings.titles() == null
                    || !settings.titles().valid()
                    || !RotationSettings.validCounts(
                        settings.dailyQuestCount(),
                        settings.weeklyQuestCount())) {

                sendResult(
                    player,
                    false,
                    "",
                    "Invalid quest tab settings."
                );

                return;
            }

            int daily = settings.dailyQuestCount();
            int weekly = settings.weeklyQuestCount();

            boolean titlesChanged =
                !oldTitles.equals(settings.titles());

            boolean countsChanged =
                daily != oldDaily
                || weekly != oldWeekly;

            if (titlesChanged
                    && !JournalTitles.save(
                        settings.titles())) {

                sendResult(
                    player,
                    false,
                    "",
                    "Could not save journal titles."
                );

                return;
            }

            if (countsChanged
                    && !RotationSettings.save(
                        daily,
                        weekly)) {

                boolean restored =
                    !titlesChanged
                    || JournalTitles.save(oldTitles);

                if (!restored) {

                    CobbleverseQuests.LOGGER.error(
                        "Could not restore journal titles "
                            + "after rotation settings save failed."
                    );
                }

                sendResult(
                    player,
                    false,
                    "",
                    restored
                        ? "Could not save rotation settings."
                        : "Partial save. Check server console."
                );

                return;
            }

            if (countsChanged
                    && !QuestRotationStore
                        .applyConfiguredCounts()) {

                boolean countsRestored =
                    RotationSettings.save(
                        oldDaily,
                        oldWeekly
                    );

                boolean titlesRestored =
                    !titlesChanged
                    || JournalTitles.save(oldTitles);

                if (!countsRestored
                        || !titlesRestored) {

                    CobbleverseQuests.LOGGER.error(
                        "Could not fully restore "
                            + "quest tab settings."
                    );
                }

                sendResult(
                    player,
                    false,
                    "",
                    countsRestored && titlesRestored
                        ? "Could not resize quest rotation."
                        : "Partial save. Check server console."
                );

                return;
            }

            completeChange(
                player,
                action,
                "",
                "Quest tab settings saved."
            );

            return;
        }


        // Create a disabled quest draft.

        if ("create".equals(action)) {

            if (!validPeriod(
                    request.period())) {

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

        // Explicit allowlist of supported actions.

        if (!"duplicate".equals(action)
                && !"enable".equals(action)
                && !"disable".equals(action)
                && !"delete".equals(action)
                && !"save_basic".equals(action)
                && !"save_objective".equals(action)
                && !"save_items".equals(action)
                && !"save_rewards".equals(action)
                && !"force_activate".equals(action)
                && !"save_schedule".equals(action) && !"save_weight".equals(action)) {

            sendResult(
                player,
                false,
                "",
                "Unsupported administrative action."
            );

            return;
        }

        String id = request.questId();

        if (!validText(
                id,
                256,
                false)) {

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

        // Reject stale administrative changes.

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
            case "save_schedule", "save_weight" -> saveSettings(player, original, request.settings(), action);
            case "force_activate" -> {
                if (QuestRotationStore.forceActivate(original)) completeChange(player, action, id, "Quest activated.");
                else sendResult(player, false, id, "Cannot activate: no free slot, already active, disabled, or save failed.");
            }
            case "save_items", "save_rewards" -> saveItems(player, original, request.items(), "save_rewards".equals(action));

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

                if (!QuestConfig.setEnabled(
                        id,
                        true)) {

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

                if (!QuestConfig.setEnabled(
                        id,
                        false)) {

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

            case "save_objective" -> {

                saveObjective(
                    player,
                    original,
                    request.objectiveEdit()
                );
            }
        }
    }

    // --------------------------------------------------
    // BASIC QUEST EDITING
    // --------------------------------------------------

    private static void saveBasic(
            ServerPlayerEntity player,
            QuestDefinition original,
            BasicEdit edit) {

        String id = original.id;

        if (edit == null
                || !validText(
                    edit.title(),
                    100,
                    false)
                || !validDescription(
                    edit.description())
                || !validText(
                    edit.category(),
                    64,
                    false)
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

        // Protect enabled and active quests.

        if (edit.required() != original.required
                && (
                    original.enabled
                    || isActive(id)
                )) {

            sendResult(
                player,
                false,
                id,
                "Disable the quest before changing "
                    + "its required amount."
            );

            return;
        }

        // Retrieval quantities must match
        // their item requirements.

        if ("retrieval".equalsIgnoreCase(
                original.objective)
                && edit.required()
                    != original.required) {

            sendResult(
                player,
                false,
                id,
                "Retrieval quantities must be edited "
                    + "through item requirements."
            );

            return;
        }

        // Cosmetic edits remain available.
        // Quantity changes require safe progress storage
        // and no existing player history.

        if (edit.required() != original.required
                && !checkProgressProtection(
                    player,
                    id
                )) {

            return;
        }

        // Copy the server's original definition.

        QuestDefinition updated = GSON.fromJson(
            GSON.toJson(original),
            QuestDefinition.class
        );

        updated.title =
            edit.title().trim();

        updated.description =
            normalizeDescription(
                edit.description()
            ).strip();

        updated.category =
            edit.category().trim();

        updated.required =
            edit.required();

        if (!QuestConfig.replaceQuest(
                id,
                updated)) {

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

    // --------------------------------------------------
    // ADVANCED OBJECTIVE EDITING
    // --------------------------------------------------

    private static void saveObjective(
            ServerPlayerEntity player,
            QuestDefinition original,
            ObjectiveEdit edit) {

        String id = original.id;

        if (edit == null) {

            sendResult(
                player,
                false,
                id,
                "Objective settings are missing."
            );

            return;
        }

        // Objective changes require a disabled quest.

        if (original.enabled || isActive(id)) {

            sendResult(
                player,
                false,
                id,
                "Disable this quest before changing "
                    + "its objective."
            );

            return;
        }

        // Protect existing player progress,
        // reward claims and submitted items.

        if (!checkProgressProtection(player, id)) {

            return;
        }

        // Validate every client-supplied field.


String trainerSource = edit.trainerSource();

QuestObjectiveValidator.Result result =
    QuestObjectiveValidator.validate(
        edit.objective(),
        edit.target(),
        edit.matchMode(),
        edit.conditions(),
        edit.required(),
        edit.winCondition(),
        edit.trainerDisplayName(),
        trainerSource
    );


        if (!result.valid()) {

            sendResult(
                player,
                false,
                id,
                result.message()
            );

            return;
        }

        String objective =
            edit.objective()
                .trim()
                .toLowerCase(Locale.ROOT);

        // Retrieval conversion requires coordinated
        // item requirement editing in Step 28.

        if ("retrieval".equals(objective)) {

            sendResult(
                player,
                false,
                id,
                "Retrieval objectives must be edited "
                    + "through item requirements."
            );

            return;
        }

        // Copy the original server definition.
        // Never accept a complete quest definition
        // or arbitrary reward commands from a client.

        QuestDefinition updated = GSON.fromJson(
            GSON.toJson(original),
            QuestDefinition.class
        );


        updated.objective = objective;

        // Preserve battle settings only for
        // supported battle objectives.

if (QuestObjectiveValidator
        .isBattleObjective(objective)) {

    updated.winCondition =
        edit.winCondition();

    updated.trainerDisplayName =
        edit.trainerDisplayName();

    updated.trainerSource =
        trainerSource;

} else {

    updated.winCondition = "TOTAL";
    updated.trainerDisplayName = "";
    updated.trainerSource = "ANY";
}


        // Normalize legacy targets and condition groups.

        if (!edit.conditions().isEmpty()) {

            updated.target = "*";

        } else if (
                "catch_species".equals(objective)) {

            updated.target =
                QuestObjectiveValidator
                    .normalizeSpeciesId(
                        edit.target()
                    );


        } else if (
                "catch_type".equals(objective)) {

            updated.target =
                edit.target()
                    .trim()
                    .toLowerCase(Locale.ROOT);

        } else if (
                "battle_trainer".equals(objective)) {

            // Trainer IDs are exact identifiers.
            // Do not lowercase or otherwise rewrite them.

            updated.target = edit.target();

        } else {

            updated.target = "*";
        }


        updated.matchMode =
            edit.matchMode();

        updated.conditions =
            QuestObjectiveValidator.copyConditions(
                edit.conditions()
            );

        updated.required =
            edit.required();

        // Non-retrieval objectives cannot retain
        // unrelated item requirements.
        // Replace the list rather than clearing it
        // to support older definitions with null lists.

        updated.itemRequirements =
            new ArrayList<>();

        // Validate the normalized definition again.


QuestObjectiveValidator.Result normalized =
    QuestObjectiveValidator.validate(
        updated.objective,
        updated.target,
        updated.matchMode,
        updated.conditions,
        updated.required,
        updated.winCondition,
        updated.trainerDisplayName,
        updated.trainerSource
    );


        if (!normalized.valid()) {

            sendResult(
                player,
                false,
                id,
                normalized.message()
            );

            return;
        }


        // Validate the normalized species identifiers
        // against the installed Cobblemon registry.

        QuestObjectiveValidator.Result registered =
            QuestObjectiveValidator
                .validateRegisteredSpecies(
                    updated.objective,
                    updated.target,
                    updated.matchMode,
                    updated.conditions,
                    updated.required
                );

        if (!registered.valid()) {

            sendResult(
                player,
                false,
                id,
                registered.message()
            );

            return;
        }
// Validate specific trainer IDs against
// the installed trainer registries.

QuestObjectiveValidator.Result registeredTrainer =
    QuestObjectiveValidator.validateRegisteredTrainer(
        updated.objective,
        updated.target,
        updated.trainerSource
    );

if (!registeredTrainer.valid()) {

    sendResult(
        player,
        false,
        id,
        registeredTrainer.message()
    );

    return;
}
        // Persist the validated objective.
        // The original quest remains unchanged
        // if configuration persistence fails.

        if (!QuestConfig.replaceQuest(
                id,
                updated)) {

            sendResult(
                player,
                false,
                id,
                "Could not save quest objective."
            );

            return;
        }

        completeChange(
            player,
            "save_objective",
            id,
            "Quest objective saved."
        );

    }

    // --------------------------------------------------
    public static boolean isSimpleItemReward(String raw) {
        if (raw == null) return false;
        String[] parts = raw.trim().replaceFirst("^/", "").split("\\s+");
        if (parts.length < 3 || parts.length > 4 || !(parts[0].equals("give") || parts[0].equals("minecraft:give")) || !parts[1].equals("{player}")) return false;
        Identifier key = Identifier.tryParse(parts[2]);
        if (key == null || !Registries.ITEM.containsId(key)) return false;
        try { return parts.length == 3 || Integer.parseInt(parts[3]) > 0; } catch (NumberFormatException e) { return false; }
    }

    private static void saveSettings(ServerPlayerEntity player, QuestDefinition original, SettingsEdit edit, String action) {
        String id = original.id;
        if (edit == null) { sendResult(player,false,id,"Missing settings."); return; }
        QuestDefinition updated = GSON.fromJson(GSON.toJson(original), QuestDefinition.class);
        if ("save_weight".equals(action)) {
            if (!("daily".equals(original.period) || "weekly".equals(original.period)) || edit.weight() < 0 || edit.weight() > 10000) { sendResult(player,false,id,"Weight must be 0-10000 for daily or weekly quests."); return; }
            updated.selectionWeight = edit.weight();
        } else {
            if (!"event".equals(original.period) || original.enabled || isActive(id)) { sendResult(player,false,id,"Disable the event before editing its schedule."); return; }
            if (!checkProgressProtection(player,id)) return;
            if (edit.start() == null || edit.end() == null || edit.start().length()>32 || edit.end().length()>32) { sendResult(player,false,id,"Invalid dates."); return; }
            updated.eventStart=edit.start().trim(); updated.eventEnd=edit.end().trim();
            try { if (QuestSchedule.eventEnd(updated) <= QuestSchedule.eventStart(updated)) throw new IllegalArgumentException(); }
            catch (RuntimeException e) { sendResult(player,false,id,"Use valid Pacific dates; end must follow start."); return; }
        }
        if (!QuestConfig.replaceQuest(id,updated)) { sendResult(player,false,id,"Could not save settings."); return; }
        completeChange(player,action,id,"Quest settings saved.");
    }

    private static void saveItems(ServerPlayerEntity player, QuestDefinition original, List<ItemRequirement> items, boolean rewards) {
        String id = original.id;
        if (original.enabled || isActive(id)) { sendResult(player, false, id, "Disable quest and wait for rotation expiry before editing."); return; }
        if (!checkProgressProtection(player, id)) return;
        if (items == null || items.size() > 16 || (!rewards && items.isEmpty())) { sendResult(player, false, id, "Invalid item list (maximum 16)."); return; }
        List<ItemRequirement> clean = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        int total = 0;
        for (ItemRequirement entry : items) {
            Identifier key = entry == null || entry.itemId == null ? null : Identifier.tryParse(entry.itemId);
            if (key == null || !Registries.ITEM.containsId(key) || Registries.ITEM.get(key) == Items.AIR || entry.amount < 1 || entry.amount > 9999 || !seen.add(key.toString())) { sendResult(player, false, id, "Invalid or duplicate item."); return; }
            if (rewards && entry.amount > Registries.ITEM.get(key).getDefaultStack().getMaxCount() * 100) { sendResult(player, false, id, "Reward exceeds Minecraft give limit."); return; }
            total += entry.amount;
            clean.add(new ItemRequirement(key.toString(), entry.amount));
        }
        if (!rewards && total > 9999) { sendResult(player, false, id, "Total required items exceeds 9999."); return; }
        QuestDefinition updated = GSON.fromJson(GSON.toJson(original), QuestDefinition.class);
        if (rewards) {
            if (original.rewardCommands != null && original.rewardCommands.stream().anyMatch(raw -> !isSimpleItemReward(raw))) { sendResult(player, false, id, "Custom reward commands must be edited in quests.json."); return; }
            updated.rewardCommands = new ArrayList<>();
            for (ItemRequirement item : clean) updated.rewardCommands.add("minecraft:give {player} " + item.itemId + " " + item.amount);
} else {
    updated.objective = "retrieval";
    updated.target = "*";
    updated.matchMode = "ANY";

    updated.winCondition = "TOTAL";
    updated.trainerDisplayName = "";
    updated.trainerSource = "ANY";

    updated.conditions = new ArrayList<>();
    updated.itemRequirements = clean;
    updated.required = total;
}
        if (!QuestConfig.replaceQuest(id, updated)) { sendResult(player, false, id, "Could not save items."); return; }
        completeChange(player, rewards ? "save_rewards" : "save_items", id, rewards ? "Quest rewards saved." : "Quest items saved.");
    }

    // MUTATION COMPLETION
    // --------------------------------------------------

    private static void completeChange(
            ServerPlayerEntity player,
            String action,
            String questId,
            String message) {

        // Preserve the current rotation.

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
                (
                    success
                        ? "[Quests] "
                        : "[Quests Error] "
                ) + message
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

    // --------------------------------------------------
    // ADMIN SCREEN OPENING
    // --------------------------------------------------

    public static void openAdmin(
            ServerPlayerEntity player) {

        if (!canAdmin(player)) {

            denyAccess(player);

            return;
        }

        if (ServerPlayNetworking.canSend(
                player,
                AdminDataPayload.ID)) {

            sendAdminData(
                player,
                true
            );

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
    success,
    QuestRotationStore.active()
        .stream()
        .map(q -> q.id)
        .toList(),
    JournalTitles.current(),
    RotationSettings.dailyQuestCount(),
    RotationSettings.weeklyQuestCount()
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
