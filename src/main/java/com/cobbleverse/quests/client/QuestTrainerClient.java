
package com.cobbleverse.quests.client;

import com.cobbleverse.quests.config.QuestTrainerRegistry.TrainerEntry;
import com.cobbleverse.quests.network.QuestTrainerNetworking;
import com.cobbleverse.quests.network.QuestTrainerNetworking.TrainerBatch;
import com.cobbleverse.quests.network.QuestTrainerNetworking.TrainerDataPayload;
import com.cobbleverse.quests.network.QuestTrainerNetworking.TrainerRequestPayload;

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
 * Client-side administrative trainer catalog.
 *
 * Catalog data is supplied by the server.
 * Partial transfers are never published.
 * All mutable state belongs to the client thread.
 */
public final class QuestTrainerClient {

    private static final Gson GSON = new Gson();

    private static final long REQUEST_TIMEOUT_NS =
        15_000_000_000L;

    private static final long REQUEST_COOLDOWN_NS =
        3_500_000_000L;

    private static final int MAX_ID_LENGTH = 256;
    private static final int MAX_NAME_LENGTH = 256;
    private static final int MAX_MESSAGE_LENGTH = 256;

    private QuestTrainerClient() {}

    public enum Status {
        IDLE,
        LOADING,
        READY,
        ERROR,
        UNSUPPORTED
    }

    private static Status status = Status.IDLE;

    private static String statusMessage =
        "Trainer catalog has not been requested.";

    private static List<TrainerEntry> catalog =
        List.of();

    private static String activeRequestId = "";

    private static long requestStarted = 0L;
    private static long lastRequest = 0L;

    private static boolean requestedBefore = false;

    private static int expectedBatches = 0;
    private static int expectedEntries = 0;
    private static int receivedEntries = 0;

    private static final Map<Integer, List<TrainerEntry>>
        RECEIVED_BATCHES = new HashMap<>();

    private static final Set<String> RECEIVED_IDS =
        new HashSet<>();

    // CLIENT REGISTRATION

    public static void register() {

        ClientPlayNetworking.registerGlobalReceiver(
            TrainerDataPayload.ID,
            (payload, context) -> {
                context.client().execute(() ->
                    receivePayload(payload.json())
                );
            }
        );

        ClientPlayConnectionEvents.DISCONNECT.register(
            (handler, client) -> {
                client.execute(
                    QuestTrainerClient::reset
                );
            }
        );

        ClientTickEvents.END_CLIENT_TICK.register(
            client -> checkTimeout()
        );
    }

    // PUBLIC CATALOG ACCESS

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

    public static List<TrainerEntry> getCatalog() {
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

    // REQUEST AVAILABILITY

    public static boolean canRequest() {

        MinecraftClient client =
            MinecraftClient.getInstance();

        if (client.player == null || isLoading()) {
            return false;
        }

        if (!ClientPlayNetworking.canSend(
                TrainerRequestPayload.ID)) {
            return false;
        }

        return !requestedBefore
            || System.nanoTime() - lastRequest
                >= REQUEST_COOLDOWN_NS;
    }

    public static boolean ensureCatalog() {

        if (isReady()) {
            return true;
        }

        if (isLoading()
                || status == Status.UNSUPPORTED) {
            return false;
        }

        requestCatalog();

        return isReady();
    }

    public static boolean refreshCatalog() {

        if (isLoading()) {
            return false;
        }

        return requestCatalog();
    }

    public static String getCatalogSummary() {

        return switch (status) {

            case IDLE ->
                "Trainer catalog not loaded.";

            case LOADING -> {

                if (expectedEntries > 0) {
                    yield "Loading trainers: "
                        + receivedEntries
                        + "/"
                        + expectedEntries;
                }

                yield "Requesting trainer catalog...";
            }

            case READY ->
                catalog.size()
                    + " trainers available.";

            case ERROR, UNSUPPORTED ->
                statusMessage;
        };
    }

    // REQUEST CATALOG

    public static boolean requestCatalog() {

        MinecraftClient client =
            MinecraftClient.getInstance();

        if (client.player == null) {
            return false;
        }

        if (!ClientPlayNetworking.canSend(
                TrainerRequestPayload.ID)) {

            clearTransfer();

            catalog = List.of();

            status = Status.UNSUPPORTED;

            statusMessage =
                "This server does not support "
                    + "trainer catalog networking.";

            return false;
        }

        if (!canRequest()) {
            return false;
        }

        clearTransfer();

        catalog = List.of();

        activeRequestId =
            UUID.randomUUID().toString();

        requestStarted = System.nanoTime();

        lastRequest = requestStarted;

        requestedBefore = true;

        status = Status.LOADING;

        statusMessage =
            "Requesting trainer catalog...";

        try {

            ClientPlayNetworking.send(
                new TrainerRequestPayload(
                    activeRequestId
                )
            );

            return true;

        } catch (RuntimeException exception) {

            fail(
                "Could not request the trainer catalog."
            );

            return false;
        }
    }

    // PAYLOAD RECEPTION

    private static void receivePayload(String json) {

        if (!isLoading()) {
            return;
        }

        if (json == null
                || json.isBlank()
                || json.length()
                    > QuestTrainerNetworking
                        .MAX_BATCH_LENGTH) {
            return;
        }

        TrainerBatch batch;

        try {

            batch = GSON.fromJson(
                json,
                TrainerBatch.class
            );

        } catch (RuntimeException exception) {
            return;
        }

        if (batch == null
                || !activeRequestId.equals(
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
                        + "the trainer catalog request.";
            }

            fail(message);

            return;
        }

        acceptBatch(batch);
    }

    // BATCH VALIDATION

    private static void acceptBatch(
            TrainerBatch batch) {

        if (batch.batchCount() < 1
                || batch.batchCount()
                    > QuestTrainerNetworking.MAX_BATCHES
                || batch.batchIndex() < 0
                || batch.batchIndex()
                    >= batch.batchCount()
                || batch.totalEntries() < 0
                || batch.totalEntries()
                    > QuestTrainerNetworking
                        .MAX_CATALOG_ENTRIES
                || batch.entries() == null
                || batch.entries().size()
                    > QuestTrainerNetworking
                        .MAX_BATCH_ENTRIES) {

            fail("Invalid trainer catalog batch.");

            return;
        }

        // An empty catalog is valid only as
        // one complete, empty response.

        if (batch.totalEntries() == 0) {

            if (batch.batchCount() != 1
                    || batch.batchIndex() != 0
                    || !batch.entries().isEmpty()
                    || expectedBatches != 0) {

                fail("Invalid empty trainer catalog.");

                return;
            }

            catalog = List.of();

            status = Status.READY;

            statusMessage =
                "No registered trainers found.";

            clearTransfer();

            return;
        }

        if (batch.entries().isEmpty()
                || batch.totalEntries()
                    < batch.batchCount()
                || batch.totalEntries()
                    > batch.batchCount()
                        * QuestTrainerNetworking
                            .MAX_BATCH_ENTRIES) {

            fail("Invalid trainer catalog size.");

            return;
        }

        if (expectedBatches == 0) {

            expectedBatches = batch.batchCount();

            expectedEntries = batch.totalEntries();
        }

        if (expectedBatches != batch.batchCount()
                || expectedEntries
                    != batch.totalEntries()) {

            fail(
                "Inconsistent trainer catalog metadata."
            );

            return;
        }

        if (RECEIVED_BATCHES.containsKey(
                batch.batchIndex())) {

            fail("Duplicate trainer catalog batch.");

            return;
        }

        if (receivedEntries + batch.entries().size()
                > expectedEntries) {

            fail(
                "Trainer catalog exceeds "
                    + "its expected size."
            );

            return;
        }

        Set<String> batchIds = new HashSet<>();

        for (TrainerEntry entry : batch.entries()) {

            if (!validEntry(entry)) {

                fail("Invalid trainer catalog entry.");

                return;
            }

            String key =
                entry.source() + "|" + entry.id();

            if (RECEIVED_IDS.contains(key)
                    || !batchIds.add(key)) {

                fail("Duplicate trainer catalog ID.");

                return;
            }
        }

        RECEIVED_IDS.addAll(batchIds);

        RECEIVED_BATCHES.put(
            batch.batchIndex(),
            List.copyOf(batch.entries())
        );

        receivedEntries += batch.entries().size();

        statusMessage =
            "Loading trainer catalog: "
                + receivedEntries
                + "/"
                + expectedEntries;

        if (RECEIVED_BATCHES.size()
                == expectedBatches) {

            completeTransfer();
        }
    }

    // TRAINER ENTRY VALIDATION

    private static boolean validEntry(
            TrainerEntry entry) {

        if (entry == null
                || !validText(
                    entry.id(),
                    MAX_ID_LENGTH)
                || !validText(
                    entry.name(),
                    MAX_NAME_LENGTH)) {

            return false;
        }

        return "RCT".equals(entry.source())
            || "TBCS".equals(entry.source())
            || "rct".equals(entry.source())
            || "tbcs".equals(entry.source());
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

    // COMPLETE CATALOG TRANSFER

    private static void completeTransfer() {

        if (receivedEntries != expectedEntries
                || RECEIVED_IDS.size()
                    != expectedEntries) {

            fail("Incomplete trainer catalog.");

            return;
        }

        List<TrainerEntry> completed =
            new ArrayList<>(expectedEntries);

        for (int i = 0; i < expectedBatches; i++) {

            List<TrainerEntry> batch =
                RECEIVED_BATCHES.get(i);

            if (batch == null) {

                fail("Missing trainer catalog batch.");

                return;
            }

            completed.addAll(batch);
        }

        if (completed.size() != expectedEntries) {

            fail(
                "Trainer catalog entry count mismatch."
            );

            return;
        }

        catalog = List.copyOf(completed);

        status = Status.READY;

        statusMessage =
            catalog.size() + " trainers available.";

        clearTransfer();
    }

    // TIMEOUT AND ERROR HANDLING

    private static void checkTimeout() {

        if (!isLoading()) {
            return;
        }

        if (System.nanoTime() - requestStarted
                >= REQUEST_TIMEOUT_NS) {

            fail(
                "Trainer catalog request timed out. "
                    + "Please try again."
            );
        }
    }

    private static void fail(String message) {

        clearTransfer();

        catalog = List.of();

        status = Status.ERROR;

        statusMessage = message;
    }

    // TRANSFER CLEANUP

    private static void clearTransfer() {

        activeRequestId = "";

        requestStarted = 0L;

        expectedBatches = 0;
        expectedEntries = 0;
        receivedEntries = 0;

        RECEIVED_BATCHES.clear();
        RECEIVED_IDS.clear();
    }

    // CONNECTION CLEANUP

    public static void reset() {

        clearTransfer();

        catalog = List.of();

        lastRequest = 0L;

        requestedBefore = false;

        status = Status.IDLE;

        statusMessage =
            "Trainer catalog has not been requested.";
    }
}
