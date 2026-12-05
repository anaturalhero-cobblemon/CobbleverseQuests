
package com.cobbleverse.quests.network;

import com.cobbleverse.quests.config.QuestConfig;
import com.cobbleverse.quests.config.QuestDefinition;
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

    // Client-to-server administrative request.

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

    // Administrative data is separate from
    // normal player journal data.

    public record AdminData(
        boolean openScreen,
        List<QuestDefinition> quests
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
    }

    // All administrative permissions are
    // determined by the server.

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

    public static void registerServerReceivers() {

        ServerPlayConnectionEvents.DISCONNECT.register(
            (handler, server) ->
                LAST_REQUEST.remove(
                    handler.player.getUuid()
                )
        );

        ServerPlayNetworking.registerGlobalReceiver(
            AdminRequestPayload.ID,
            (payload, context) -> {

                ServerPlayerEntity player =
                    context.player();

                String action = payload.action();

                // Only read-only actions are supported
                // during Step 23.

                if (!"open".equals(action)
                        && !"refresh".equals(action)) {

                    return;
                }

                if (!allowRequest(player.getUuid())) {

                    return;
                }

                context.server().execute(() -> {

                    // Recheck permissions on the
                    // server thread for every request.

                    if (!canAdmin(player)) {

                        denyAccess(player);
                        return;
                    }

                    if (!ServerPlayNetworking.canSend(
                            player,
                            AdminDataPayload.ID)) {

                        return;
                    }

                    sendAdminData(
                        player,
                        "open".equals(action)
                    );
                });
            }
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

            // Preserve the existing server-side
            // chest menu for administrators
            // without the client mod.

            QuestMenus.openAdminMenu(player);
        }
    }

    public static void sendAdminData(
            ServerPlayerEntity player,
            boolean openScreen) {

        // Never transmit administrative quest data
        // to a player without server permission.

        if (!canAdmin(player)) {

            return;
        }

        if (!ServerPlayNetworking.canSend(
                player,
                AdminDataPayload.ID)) {

            return;
        }

        // Include all quest definitions, not just
        // the current daily and weekly rotation.

        AdminData data = new AdminData(
            openScreen,
            QuestConfig.all()
        );

        String json = GSON.toJson(data);

        // Temporary safety limit until paginated
        // administrative synchronization is added.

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
