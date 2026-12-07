
package com.cobbleverse.quests.network;

import com.cobbleverse.quests.CobbleverseQuests;
import com.cobbleverse.quests.config.QuestSpeciesRegistry;
import com.cobbleverse.quests.config.QuestSpeciesRegistry.SpeciesEntry;

import com.google.gson.Gson;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Administrative Pokemon species catalog networking.
 *
 * The server supplies the installed species catalog.
 * Regular players do not need these network channels.
 */
public final class QuestSpeciesNetworking {

    private static final Gson GSON = new Gson();

    public static final int MAX_BATCH_ENTRIES = 100;

    public static final int MAX_BATCH_LENGTH = 24000;

    public static final int MAX_CATALOG_ENTRIES = 10000;

    public static final int MAX_BATCHES = 256;

    private static final long REQUEST_INTERVAL_NS =
        3_000_000_000L;

    private static final Map<UUID, Long> LAST_REQUEST =
        new ConcurrentHashMap<>();

    private QuestSpeciesNetworking() {}

    // --------------------------------------------------
    // REQUEST PAYLOAD
    // --------------------------------------------------

    public record SpeciesRequestPayload(
            String requestId)
            implements CustomPayload {

        public static final Id<SpeciesRequestPayload> ID =
            new Id<>(Identifier.of(
                "cobbleversequests",
                "species_request_v1"
            ));

        public static final
            PacketCodec<RegistryByteBuf, SpeciesRequestPayload>
                CODEC = PacketCodec.tuple(
                    PacketCodecs.STRING,
                    SpeciesRequestPayload::requestId,
                    SpeciesRequestPayload::new
                );

        @Override
        public Id<? extends CustomPayload> getId() {

            return ID;
        }
    }

    // --------------------------------------------------
    // RESPONSE PAYLOAD
    // --------------------------------------------------

    public record SpeciesDataPayload(
            String json)
            implements CustomPayload {

        public static final Id<SpeciesDataPayload> ID =
            new Id<>(Identifier.of(
                "cobbleversequests",
                "species_data_v1"
            ));

        public static final
            PacketCodec<RegistryByteBuf, SpeciesDataPayload>
                CODEC = PacketCodec.tuple(
                    PacketCodecs.STRING,
                    SpeciesDataPayload::json,
                    SpeciesDataPayload::new
                );

        @Override
        public Id<? extends CustomPayload> getId() {

            return ID;
        }
    }

    // --------------------------------------------------
    // CATALOG BATCH
    // --------------------------------------------------

    public record SpeciesBatch(
        String requestId,
        boolean success,
        String message,
        int batchIndex,
        int batchCount,
        int totalEntries,
        List<SpeciesEntry> entries
    ) {}

    // --------------------------------------------------
    // PAYLOAD REGISTRATION
    // --------------------------------------------------

    public static void registerPayloads() {

        PayloadTypeRegistry.playC2S().register(
            SpeciesRequestPayload.ID,
            SpeciesRequestPayload.CODEC
        );

        PayloadTypeRegistry.playS2C().register(
            SpeciesDataPayload.ID,
            SpeciesDataPayload.CODEC
        );
    }

    // --------------------------------------------------
    // REQUEST VALIDATION
    // --------------------------------------------------

    public static boolean validRequestId(
            String requestId) {

        if (requestId == null
                || requestId.length() != 36) {

            return false;
        }

        try {

            UUID parsed =
                UUID.fromString(requestId);

            return parsed.toString()
                .equals(requestId);

        } catch (IllegalArgumentException exception) {

            return false;
        }
    }

    // --------------------------------------------------
    // RATE LIMITING
    // --------------------------------------------------

    private static boolean allowRequest(
            UUID playerId) {

        long now = System.nanoTime();

        boolean[] allowed = {false};

        LAST_REQUEST.compute(
            playerId,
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

    // --------------------------------------------------
    // SERVER RECEIVERS
    // --------------------------------------------------

    public static void registerServerReceivers() {

        ServerPlayNetworking.registerGlobalReceiver(
            SpeciesRequestPayload.ID,
            (payload, context) -> {

                ServerPlayerEntity player =
                    context.player();

                String requestId =
                    payload.requestId();

                if (!validRequestId(requestId)) {

                    return;
                }


                // Rate-limit requests before scheduling
                // additional work on the server thread.
                //
                // Excess requests are silently ignored
                // to prevent repeated error responses.

                if (!allowRequest(
                        player.getUuid())) {

                    return;
                }

                context.server().execute(() -> {

                    // Always verify administrator
                    // permissions on the server thread.

                    if (!QuestAdminNetworking
                            .canAdmin(player)) {

                        return;
                    }

                    if (!ServerPlayNetworking.canSend(
                            player,
                            SpeciesDataPayload.ID)) {

                        return;
                    }

                    sendCatalog(
                        player,
                        requestId
                    );
                });

            }
        );

        ServerPlayConnectionEvents.DISCONNECT.register(
            (handler, server) -> {

                LAST_REQUEST.remove(
                    handler.player.getUuid()
                );
            }
        );
    }

    // --------------------------------------------------
    // CATALOG ERRORS
    // --------------------------------------------------

    private static void sendError(
            ServerPlayerEntity player,
            String requestId,
            String message) {

        SpeciesBatch batch =
            new SpeciesBatch(
                requestId,
                false,
                message,
                0,
                1,
                0,
                List.of()
            );

        ServerPlayNetworking.send(
            player,
            new SpeciesDataPayload(
                GSON.toJson(batch)
            )
        );
    }

    // --------------------------------------------------
    // CATALOG GENERATION
    // --------------------------------------------------

    private static void sendCatalog(
            ServerPlayerEntity player,
            String requestId) {

        if (!QuestSpeciesRegistry.isReady()) {

            sendError(
                player,
                requestId,
                "Pokemon species registry is "
                    + "unavailable. Try again later."
            );

            return;
        }

        List<String> packets;

        try {

            List<SpeciesEntry> catalog =
                QuestSpeciesRegistry.catalog();

            if (catalog.isEmpty()) {

                sendError(
                    player,
                    requestId,
                    "No implemented Pokemon species "
                        + "are currently available."
                );

                return;
            }

            if (catalog.size()
                    > MAX_CATALOG_ENTRIES) {

                sendError(
                    player,
                    requestId,
                    "Pokemon catalog exceeds "
                        + "the supported entry limit."
                );

                return;
            }

            // Prepare every packet before sending.
            // Do not begin a transfer that cannot
            // fit within the supported limits.

            packets = buildPackets(
                requestId,
                catalog
            );

        } catch (RuntimeException exception) {

            CobbleverseQuests.LOGGER.error(
                "Could not build Pokemon species catalog.",
                exception
            );

            sendError(
                player,
                requestId,
                "Could not build the Pokemon catalog. "
                    + "Check the server log."
            );

            return;
        }

        for (String json : packets) {

            ServerPlayNetworking.send(
                player,
                new SpeciesDataPayload(json)
            );
        }
    }

    // --------------------------------------------------
    // BOUNDED CATALOG PACKETS
    // --------------------------------------------------

    private static List<String> buildPackets(
            String requestId,
            List<SpeciesEntry> catalog) {

        int total = catalog.size();

        // Calculate fixed JSON overhead once.
        // Maximum metadata values provide a safe
        // upper bound for the final packet size.

        int batchOverhead =
            calculateBatchOverhead(
                requestId,
                total
            );

        List<List<SpeciesEntry>> groups =
            new ArrayList<>();

        List<SpeciesEntry> current =
            new ArrayList<>(
                MAX_BATCH_ENTRIES
            );

        int currentLength = batchOverhead;

        for (SpeciesEntry entry : catalog) {

            // Serialize each species only once
            // for packet size estimation.

            int entryLength =
                GSON.toJson(entry).length();

            if (batchOverhead + entryLength
                    > MAX_BATCH_LENGTH) {

                throw new IllegalArgumentException(
                    "A species entry exceeds "
                        + "the catalog packet limit."
                );
            }

            // Non-empty JSON arrays require
            // a comma before each additional entry.

            int additionalLength =
                entryLength
                    + (current.isEmpty() ? 0 : 1);

            boolean exceedsLimit =
                current.size() >= MAX_BATCH_ENTRIES
                    || currentLength
                        + additionalLength
                        > MAX_BATCH_LENGTH;

            if (exceedsLimit) {

                groups.add(
                    List.copyOf(current)
                );

                if (groups.size() >= MAX_BATCHES) {

                    throw new IllegalArgumentException(
                        "Species catalog exceeds "
                            + "the supported batch limit."
                    );
                }

                current = new ArrayList<>(
                    MAX_BATCH_ENTRIES
                );

                currentLength = batchOverhead;

                additionalLength = entryLength;
            }

            current.add(entry);

            currentLength += additionalLength;
        }

        if (!current.isEmpty()) {

            groups.add(
                List.copyOf(current)
            );
        }

        if (groups.isEmpty()
                || groups.size() > MAX_BATCHES) {

            throw new IllegalArgumentException(
                "Invalid species catalog batch count."
            );
        }

        int batchCount = groups.size();

        List<String> packets =
            new ArrayList<>(batchCount);

        for (int i = 0;
                i < batchCount;
                i++) {

            SpeciesBatch batch =
                new SpeciesBatch(
                    requestId,
                    true,
                    "",
                    i,
                    batchCount,
                    total,
                    groups.get(i)
                );

            String json = GSON.toJson(batch);

            // Retain final packet validation.
            // Never send an oversized packet.

            if (json.length()
                    > MAX_BATCH_LENGTH) {

                throw new IllegalArgumentException(
                    "Species catalog packet "
                        + "exceeds the length limit."
                );
            }

            packets.add(json);
        }

        return List.copyOf(packets);
    }

    // --------------------------------------------------
    // PACKET SIZE ESTIMATION
    // --------------------------------------------------

    private static int calculateBatchOverhead(
            String requestId,
            int totalEntries) {

        SpeciesBatch estimate =
            new SpeciesBatch(
                requestId,
                true,
                "",
                MAX_BATCHES - 1,
                MAX_BATCHES,
                totalEntries,
                List.of()
            );

        return GSON.toJson(estimate).length();
    }
}
