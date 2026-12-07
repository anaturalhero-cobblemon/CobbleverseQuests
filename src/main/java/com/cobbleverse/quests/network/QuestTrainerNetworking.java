package com.cobbleverse.quests.network;

import com.cobbleverse.quests.CobbleverseQuests;
import com.cobbleverse.quests.config.QuestTrainerRegistry;
import com.cobbleverse.quests.config.QuestTrainerRegistry.TrainerEntry;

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
 * Administrative trainer catalog networking.
 *
 * The server supplies registered RCT and TBCS trainers.
 * Regular players do not need these network channels.
 */
public final class QuestTrainerNetworking {

    private static final Gson GSON = new Gson();

    public static final int MAX_BATCH_ENTRIES = 100;

    public static final int MAX_BATCH_LENGTH = 24000;

    public static final int MAX_CATALOG_ENTRIES = 10000;

    public static final int MAX_BATCHES = 256;

    private static final long REQUEST_INTERVAL_NS =
        3_000_000_000L;

    private static final Map<UUID, Long> LAST_REQUEST =
        new ConcurrentHashMap<>();

    private QuestTrainerNetworking() {}

    // --------------------------------------------------
    // REQUEST PAYLOAD
    // --------------------------------------------------

    public record TrainerRequestPayload(
            String requestId)
            implements CustomPayload {

        public static final Id<TrainerRequestPayload> ID =
            new Id<>(Identifier.of(
                "cobbleversequests",
                "trainer_request_v1"
            ));

        public static final
            PacketCodec<RegistryByteBuf, TrainerRequestPayload>
                CODEC = PacketCodec.tuple(
                    PacketCodecs.STRING,
                    TrainerRequestPayload::requestId,
                    TrainerRequestPayload::new
                );

        @Override
        public Id<? extends CustomPayload> getId() {

            return ID;
        }
    }

    // --------------------------------------------------
    // RESPONSE PAYLOAD
    // --------------------------------------------------

    public record TrainerDataPayload(
            String json)
            implements CustomPayload {

        public static final Id<TrainerDataPayload> ID =
            new Id<>(Identifier.of(
                "cobbleversequests",
                "trainer_data_v1"
            ));

        public static final
            PacketCodec<RegistryByteBuf, TrainerDataPayload>
                CODEC = PacketCodec.tuple(
                    PacketCodecs.STRING,
                    TrainerDataPayload::json,
                    TrainerDataPayload::new
                );

        @Override
        public Id<? extends CustomPayload> getId() {

            return ID;
        }
    }

    // --------------------------------------------------
    // CATALOG BATCH
    // --------------------------------------------------

    public record TrainerBatch(
        String requestId,
        boolean success,
        String message,
        int batchIndex,
        int batchCount,
        int totalEntries,
                List<TrainerEntry> entries
    ) {}

    // --------------------------------------------------
    // PAYLOAD REGISTRATION
    // --------------------------------------------------

    public static void registerPayloads() {

        PayloadTypeRegistry.playC2S().register(
            TrainerRequestPayload.ID,
            TrainerRequestPayload.CODEC
        );

        PayloadTypeRegistry.playS2C().register(
            TrainerDataPayload.ID,
            TrainerDataPayload.CODEC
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

            return UUID.fromString(requestId)
                .toString()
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
            TrainerRequestPayload.ID,
            (payload, context) -> {

                ServerPlayerEntity player =
                    context.player();

                String requestId =
                    payload.requestId();

                if (!validRequestId(requestId)) {

                    return;
                }

                if (!allowRequest(player.getUuid())) {

                    return;
                }

                context.server().execute(() -> {

                    if (!QuestAdminNetworking
                            .canAdmin(player)) {

                        return;
                    }

                    if (!ServerPlayNetworking.canSend(
                            player,
                            TrainerDataPayload.ID)) {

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

        TrainerBatch batch =
            new TrainerBatch(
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
            new TrainerDataPayload(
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

        List<String> packets;

        try {

            List<TrainerEntry> catalog =
                QuestTrainerRegistry
                    .refreshTrainerCatalog();

            if (catalog.size()
                    > MAX_CATALOG_ENTRIES) {

                sendError(
                    player,
                    requestId,
                    "Trainer catalog exceeds "
                        + "the supported entry limit."
                );

                return;
            }

            packets = buildPackets(
                requestId,
                catalog
            );

        } catch (RuntimeException exception) {

            CobbleverseQuests.LOGGER.error(
                "Could not build trainer catalog.",
                exception
            );

            sendError(
                player,
                requestId,
                "Could not build the trainer catalog. "
                    + "Check the server log."
            );

            return;
        }

        for (String json : packets) {

            ServerPlayNetworking.send(
                player,
                new TrainerDataPayload(json)
            );
        }
    }

    // --------------------------------------------------
    // BOUNDED CATALOG PACKETS
    // --------------------------------------------------

    private static List<String> buildPackets(
            String requestId,
            List<TrainerEntry> catalog) {

        if (catalog.isEmpty()) {

            TrainerBatch emptyBatch =
                new TrainerBatch(
                    requestId,
                    true,
                    "No registered trainers found.",
                    0,
                    1,
                    0,
                    List.of()
                );

            return List.of(
                GSON.toJson(emptyBatch)
            );
        }

        List<List<TrainerEntry>> groups =
            new ArrayList<>();

        List<TrainerEntry> current =
            new ArrayList<>();

        int total = catalog.size();

        for (TrainerEntry entry : catalog) {

            current.add(entry);

            boolean exceedsLimit =
                current.size() > MAX_BATCH_ENTRIES
                    || !fitsBatch(
                        requestId,
                        total,
                        current
                    );

            if (!exceedsLimit) {

                continue;
            }

            current.remove(current.size() - 1);

            if (current.isEmpty()) {

                throw new IllegalArgumentException(
                    "A trainer entry exceeds "
                        + "the catalog packet limit."
                );
            }

            groups.add(List.copyOf(current));

            current = new ArrayList<>();

            current.add(entry);

            if (!fitsBatch(
                    requestId,
                    total,
                    current)) {

                throw new IllegalArgumentException(
                    "A trainer entry exceeds "
                        + "the catalog packet limit."
                );
            }
        }

        if (!current.isEmpty()) {

            groups.add(List.copyOf(current));
        }

        if (groups.isEmpty()
                || groups.size() > MAX_BATCHES) {

            throw new IllegalArgumentException(
                "Invalid trainer catalog batch count."
            );
        }

        List<String> packets =
            new ArrayList<>();

        int batchCount = groups.size();

        for (int i = 0;
                i < batchCount;
                i++) {

            TrainerBatch batch =
                new TrainerBatch(
                    requestId,
                    true,
                    "",
                    i,
                    batchCount,
                    total,
                    groups.get(i)
                );

            String json = GSON.toJson(batch);

            if (json.length()
                    > MAX_BATCH_LENGTH) {

                throw new IllegalArgumentException(
                    "Trainer catalog packet "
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

    private static boolean fitsBatch(
            String requestId,
            int totalEntries,
            List<TrainerEntry> entries) {

        TrainerBatch estimate =
            new TrainerBatch(
                requestId,
                true,
                "",
                MAX_BATCHES - 1,
                MAX_BATCHES,
                totalEntries,
                entries
            );

        return GSON.toJson(estimate).length()
            <= MAX_BATCH_LENGTH;
    }
}
    ) {}
}
