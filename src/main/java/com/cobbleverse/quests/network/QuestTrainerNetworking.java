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
}
