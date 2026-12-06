
package com.cobbleverse.quests.client;

import com.cobbleverse.quests.config.QuestObjectiveValidator;
import com.cobbleverse.quests.config.QuestSpeciesRegistry.SpeciesEntry;

import com.cobbleverse.quests.network.QuestSpeciesNetworking;
import com.cobbleverse.quests.network.QuestSpeciesNetworking.SpeciesBatch;
import com.cobbleverse.quests.network.QuestSpeciesNetworking.SpeciesDataPayload;
import com.cobbleverse.quests.network.QuestSpeciesNetworking.SpeciesRequestPayload;

import com.google.gson.Gson;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Client-side administrative Pokemon catalog.
 *
 * Catalog data is supplied by the server.
 * Partial transfers are never published.
 *
 * All mutable state is accessed on the
 * Minecraft client thread.
 */
public final class QuestSpeciesClient {

    private static final Gson GSON = new Gson();

    private static final long REQUEST_TIMEOUT_NS =
        15_000_000_000L;

    private static final long REQUEST_COOLDOWN_NS =
        3_500_000_000L;

    private static final int MAX_NAME_LENGTH = 128;

    private static final int MAX_MESSAGE_LENGTH = 256;

    private QuestSpeciesClient() {}

    // --------------------------------------------------
    // CATALOG STATUS
    // --------------------------------------------------

    public enum Status {

        IDLE,
        LOADING,
        READY,
        ERROR,
        UNSUPPORTED
    }

    private static Status status =
        Status.IDLE;

    private static String statusMessage =
        "Pokemon catalog has not been requested.";

    private static List<SpeciesEntry> catalog =
        List.of();

    // --------------------------------------------------
    // ACTIVE TRANSFER
    // --------------------------------------------------

    private static String activeRequestId = "";

    private static long requestStarted = 0L;

    private static long lastRequest = 0L;

    private static boolean requestedBefore = false;

    private static int expectedBatches = 0;

    private static int expectedEntries = 0;

    private static int receivedEntries = 0;

    private static final Map<Integer, List<SpeciesEntry>>
        RECEIVED_BATCHES = new HashMap<>();

    private static final Set<String> RECEIVED_IDS =
        new HashSet<>();

    // --------------------------------------------------
    // CLIENT REGISTRATION
    // --------------------------------------------------

    public static void register() {

        ClientPlayNetworking.registerGlobalReceiver(
            SpeciesDataPayload.ID,
            (payload, context) -> {

                context.client().execute(() -> {

                    receivePayload(payload.json());
                });
            }
        );

        ClientPlayConnectionEvents.DISCONNECT.register(
            (handler, client) -> {

                client.execute(
                    QuestSpeciesClient::reset
                );
            }
        );

        ClientTickEvents.END_CLIENT_TICK.register(
            client -> {

                checkTimeout();
            }
        );
    }

    // --------------------------------------------------
    // PUBLIC CATALOG ACCESS
    // --------------------------------------------------

    public static Status getStatus() {

        return status;
    }

    public static String getStatusMessage() {

        return statusMessage;
    }

    public static boolean isReady() {

        return status == Status.READY;
    }

    public static boolean isLoading() {

        return status == Status.LOADING;
    }

    public static List<SpeciesEntry> getCatalog() {

        return catalog;
    }

    public static int getReceivedBatches() {

        return RECEIVED_BATCHES.size();
    }

    public static int getExpectedBatches() {

        return expectedBatches;
    }

    public static int getReceivedEntries() {

        return receivedEntries;
    }

    public static int getExpectedEntries() {

        return expectedEntries;
    }

    // --------------------------------------------------
    // REQUEST AVAILABILITY
    // --------------------------------------------------

    public static boolean canRequest() {

        MinecraftClient client =
            MinecraftClient.getInstance();

        if (client.player == null
                || isLoading()) {

            return false;
        }

        if (!ClientPlayNetworking.canSend(
                SpeciesRequestPayload.ID)) {

            return false;
        }

        return !requestedBefore
            || System.nanoTime() - lastRequest
                >= REQUEST_COOLDOWN_NS;
    }

    // --------------------------------------------------
    // CATALOG REQUEST LIFECYCLE
    // --------------------------------------------------

    /**
     * Ensure a catalog is available when entering
     * the administrative quest interface.
     *
     * Reuse completed catalogs and avoid starting
     * duplicate transfers.
     */
    public static boolean ensureCatalog() {

        if (isReady()) {

            return true;
        }

        if (isLoading()) {

            return false;
        }

        if (status == Status.UNSUPPORTED) {

            return false;
        }

        // Request an initial catalog or retry
        // a failed request when permitted.

        requestCatalog();

        return isReady();
    }

    /**
     * Explicitly request an updated catalog.
     *
     * Used by the future species selector when
     * the administrator chooses Refresh or Retry.
     */
    public static boolean refreshCatalog() {

        if (isLoading()) {

            return false;
        }

        return requestCatalog();
    }

    /**
     * Human-readable catalog status for
     * administrative selection screens.
     */
    public static String getCatalogSummary() {

        return switch (status) {

            case IDLE ->
                "Pokemon catalog not loaded.";

            case LOADING -> {

                if (expectedEntries > 0) {

                    yield "Loading Pokemon: "
                        + receivedEntries
                        + "/"
                        + expectedEntries;
                }

                yield "Requesting Pokemon catalog...";
            }

            case READY ->
                catalog.size()
                    + " Pokemon species available.";

            case ERROR, UNSUPPORTED ->
                statusMessage;
        };
    }


    // --------------------------------------------------
    // REQUEST CATALOG
    // --------------------------------------------------

    /**
     * Request a fresh catalog from the server.
     *
     * Call from the Minecraft client thread.
     */
    public static boolean requestCatalog() {

        MinecraftClient client =
            MinecraftClient.getInstance();

        if (client.player == null) {

            return false;
        }

        if (!ClientPlayNetworking.canSend(
                SpeciesRequestPayload.ID)) {

            clearTransfer();

            catalog = List.of();

            status = Status.UNSUPPORTED;

            statusMessage =
                "This server does not support "
                    + "Pokemon catalog networking.";

            return false;
        }

        if (!canRequest()) {

            return false;
        }

        clearTransfer();

        // Never expose an older catalog as
        // the result of a new request.

        catalog = List.of();

        activeRequestId =
            UUID.randomUUID().toString();

        requestStarted = System.nanoTime();

        lastRequest = requestStarted;

        requestedBefore = true;

        status = Status.LOADING;

        statusMessage =
            "Requesting Pokemon catalog...";

        try {

            ClientPlayNetworking.send(
                new SpeciesRequestPayload(
                    activeRequestId
                )
            );

            return true;

        } catch (RuntimeException exception) {

            fail(
                "Could not request the Pokemon catalog."
            );

            return false;
        }
    }

    // --------------------------------------------------
    // PAYLOAD RECEPTION
    // --------------------------------------------------

    private static void receivePayload(
            String json) {

        // Ignore unsolicited responses.

        if (!isLoading()) {

            return;
        }

        if (json == null
                || json.isBlank()
                || json.length()
                    > QuestSpeciesNetworking
                        .MAX_BATCH_LENGTH) {

            return;
        }

        SpeciesBatch batch;

        try {

            batch = GSON.fromJson(
                json,
                SpeciesBatch.class
            );

        } catch (RuntimeException exception) {

            return;
        }

        if (batch == null) {

            return;
        }

        // Ignore responses belonging to
        // an earlier or unrelated request.

        if (!activeRequestId.equals(
                batch.requestId())) {

            return;
        }

        if (!batch.success()) {

            String message = batch.message();

            if (!validText(
                    message,
                    MAX_MESSAGE_LENGTH)) {

                message =
                    "The server rejected "
                        + "the Pokemon catalog request.";
            }

            fail(message);

            return;
        }

        acceptBatch(batch);
    }

    // --------------------------------------------------
    // BATCH VALIDATION
    // --------------------------------------------------

    private static void acceptBatch(
            SpeciesBatch batch) {

        if (batch.batchCount() < 1
                || batch.batchCount()
                    > QuestSpeciesNetworking
                        .MAX_BATCHES
                || batch.batchIndex() < 0
                || batch.batchIndex()
                    >= batch.batchCount()
                || batch.totalEntries() < 1
                || batch.totalEntries()
                    > QuestSpeciesNetworking
                        .MAX_CATALOG_ENTRIES
                || batch.entries() == null
                || batch.entries().isEmpty()
                || batch.entries().size()
                    > QuestSpeciesNetworking
                        .MAX_BATCH_ENTRIES) {

            fail(
                "Invalid Pokemon catalog batch."
            );

            return;
        }

        // Every batch must contain at least
        // one entry, with a bounded maximum.

        if (batch.totalEntries()
                < batch.batchCount()
                || batch.totalEntries()
                    > batch.batchCount()
                        * QuestSpeciesNetworking
                            .MAX_BATCH_ENTRIES) {

            fail(
                "Invalid Pokemon catalog size."
            );

            return;
        }

        // The first received batch establishes
        // the expected transfer metadata.

        if (expectedBatches == 0) {

            expectedBatches =
                batch.batchCount();

            expectedEntries =
                batch.totalEntries();
        }

        if (expectedBatches
                != batch.batchCount()
                || expectedEntries
                    != batch.totalEntries()) {

            fail(
                "Inconsistent Pokemon catalog metadata."
            );

            return;
        }

        // Reject repeated batch indexes.

        if (RECEIVED_BATCHES.containsKey(
                batch.batchIndex())) {

            fail(
                "Duplicate Pokemon catalog batch."
            );

            return;
        }

        if (receivedEntries
                + batch.entries().size()
                    > expectedEntries) {

            fail(
                "Pokemon catalog exceeds "
                    + "its expected size."
            );

            return;
        }

        // Validate every species before
        // storing this batch.

        Set<String> batchIds =
            new HashSet<>();

        for (SpeciesEntry entry :
                batch.entries()) {

            if (!validEntry(entry)) {

                fail(
                    "Invalid Pokemon species entry."
                );

                return;
            }

            if (RECEIVED_IDS.contains(entry.id())
                    || !batchIds.add(entry.id())) {

                fail(
                    "Duplicate Pokemon species ID."
                );

                return;
            }
        }

        RECEIVED_IDS.addAll(batchIds);

        RECEIVED_BATCHES.put(
            batch.batchIndex(),
            List.copyOf(batch.entries())
        );

        receivedEntries +=
            batch.entries().size();

        statusMessage =
            "Loading Pokemon catalog: "
                + receivedEntries
                + "/"
                + expectedEntries;

        if (RECEIVED_BATCHES.size()
                == expectedBatches) {

            completeTransfer();
        }
    }

    // --------------------------------------------------
    // SPECIES ENTRY VALIDATION
    // --------------------------------------------------

    private static boolean validEntry(
            SpeciesEntry entry) {

        if (entry == null) {

            return false;
        }

        if (!validText(
                entry.id(),
                QuestObjectiveValidator
                    .MAX_SPECIES_ID_LENGTH)) {

            return false;
        }

        String normalized =
            QuestObjectiveValidator
                .normalizeSpeciesId(entry.id());

        if (normalized.isEmpty()
                || !normalized.equals(entry.id())) {

            return false;
        }

        net.minecraft.util.Identifier identifier =
            net.minecraft.util.Identifier.tryParse(
                entry.id()
            );

        if (identifier == null
                || identifier.getPath().isBlank()) {

            return false;
        }

        if (!validText(
                entry.name(),
                MAX_NAME_LENGTH)) {

            return false;
        }

        if (!QuestObjectiveValidator.isValidType(
                entry.primaryType())) {

            return false;
        }

        String secondary =
            entry.secondaryType();

        return secondary != null
            && (
                secondary.isEmpty()
                || QuestObjectiveValidator
                    .isValidType(secondary)
            );
    }

    private static boolean validText(
            String value,
            int maxLength) {

        if (value == null
                || value.isBlank()
                || value.length() > maxLength) {

            return false;
        }

        return value.chars().noneMatch(
            character ->
                Character.isISOControl(character)
                    || character == 0x00A7
        );
    }

    // --------------------------------------------------
    // COMPLETE CATALOG TRANSFER
    // --------------------------------------------------

    private static void completeTransfer() {

        if (receivedEntries != expectedEntries
                || RECEIVED_IDS.size()
                    != expectedEntries) {

            fail(
                "Incomplete Pokemon catalog."
            );

            return;
        }

        List<SpeciesEntry> completed =
            new ArrayList<>(expectedEntries);

        // Reassemble in the original
        // server batch order.

        for (int i = 0;
                i < expectedBatches;
                i++) {

            List<SpeciesEntry> batch =
                RECEIVED_BATCHES.get(i);

            if (batch == null) {

                fail(
                    "Missing Pokemon catalog batch."
                );

                return;
            }

            completed.addAll(batch);
        }

        if (completed.size() != expectedEntries) {

            fail(
                "Pokemon catalog entry count mismatch."
            );

            return;
        }

        // Publish only the completed,
        // immutable catalog.

        catalog = List.copyOf(completed);

        status = Status.READY;

        statusMessage =
            catalog.size()
                + " Pokemon species available.";

        clearTransfer();
    }

    // --------------------------------------------------
    // TRANSFER TIMEOUT
    // --------------------------------------------------

    private static void checkTimeout() {

        if (!isLoading()) {

            return;
        }

        if (System.nanoTime() - requestStarted
                >= REQUEST_TIMEOUT_NS) {

            fail(
                "Pokemon catalog request timed out. "
                    + "Please try again."
            );
        }
    }

    // --------------------------------------------------
    // ERROR HANDLING
    // --------------------------------------------------

    private static void fail(
            String message) {

        clearTransfer();

        catalog = List.of();

        status = Status.ERROR;

        statusMessage = message;
    }

    // --------------------------------------------------
    // TRANSFER CLEANUP
    // --------------------------------------------------

    private static void clearTransfer() {

        activeRequestId = "";

        requestStarted = 0L;

        expectedBatches = 0;

        expectedEntries = 0;

        receivedEntries = 0;

        RECEIVED_BATCHES.clear();

        RECEIVED_IDS.clear();
    }

    // --------------------------------------------------
    // CONNECTION CLEANUP
    // --------------------------------------------------

    public static void reset() {

        clearTransfer();

        catalog = List.of();

        lastRequest = 0L;

        requestedBefore = false;

        status = Status.IDLE;

        statusMessage =
            "Pokemon catalog has not been requested.";
    }
}
