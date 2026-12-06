package com.cobbleverse.quests;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobbleverse.quests.config.QuestConfig;
import com.cobbleverse.quests.data.ProgressStore;
import com.cobbleverse.quests.data.QuestRotationStore;
import com.cobbleverse.quests.gui.QuestMenus;
import com.cobbleverse.quests.network.QuestJournalNetworking;
import com.cobbleverse.quests.network.QuestAdminNetworking;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import java.util.UUID;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static net.minecraft.server.command.CommandManager.literal;

public final class CobbleverseQuests implements ModInitializer {
    public static final String MOD_ID = "cobbleversequests";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static MinecraftServer SERVER;
    private static final Map<UUID, Double> WALK_REMAINDERS = new ConcurrentHashMap<>();

@Override
public void onInitialize() {

QuestJournalNetworking.registerPayloads();
QuestJournalNetworking.registerServerReceivers();

QuestAdminNetworking.registerPayloads();
QuestAdminNetworking.registerServerReceivers();


com.cobbleverse.quests.network.QuestSpeciesNetworking
    .registerPayloads();

com.cobbleverse.quests.network.QuestSpeciesNetworking
    .registerServerReceivers();

    
    ServerLifecycleEvents.SERVER_STARTING.register(server -> {
        QuestConfig.load();
        com.cobbleverse.quests.config.JournalTitles.load();
        QuestRotationStore.load();
        ProgressStore.load();
        WALK_REMAINDERS.clear();
    });

    ServerLifecycleEvents.SERVER_STARTED.register(server -> {
        SERVER = server;
        ProgressStore.setServer(server);
    });

    ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
        ProgressStore.save();
    });

    ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
        SERVER = null;
        WALK_REMAINDERS.clear();
    });

    registerCommands();
    registerCobblemonEvents();
    registerFabricEvents();

    LOGGER.info(
        "Cobbleverse Quests {} initialized.",
        "0.2.0"
    );
}

    private void registerCommands() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(literal("quests").executes(context -> {
                ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
                QuestJournalNetworking.openJournal(player);
                return 1;
            }));
            dispatcher.register(literal("questsadmin")
                .requires(source -> source.hasPermissionLevel(2))
                .executes(context -> {
                    ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
                    QuestAdminNetworking.openAdmin(player);
                    return 1;
                })
                .then(literal("reload").executes(context -> {
                    QuestConfig.load();
        com.cobbleverse.quests.config.JournalTitles.load();
                    QuestRotationStore.refresh();
                    context.getSource().sendFeedback(() -> Text.literal("Cobbleverse Quests configuration reloaded."), true);
                    return 1;
                })));
        });
    }

    private void registerCobblemonEvents() {

CobblemonEvents.POKEMON_CAPTURED.subscribe(Priority.NORMAL, event -> {
    ServerPlayerEntity player = event.getPlayer();

    String speciesId = event.getPokemon()
        .getSpecies()
        .getResourceIdentifier()
        .toString()
        .toLowerCase(java.util.Locale.ROOT);

    java.util.Set<String> types =
        new java.util.HashSet<>();

    types.add(
        event.getPokemon()
            .getSpecies()
            .getPrimaryType()
            .getName()
            .toLowerCase(java.util.Locale.ROOT)
    );

    if (event.getPokemon()
            .getSpecies()
            .getSecondaryType() != null) {

        types.add(
            event.getPokemon()
                .getSpecies()
                .getSecondaryType()
                .getName()
                .toLowerCase(java.util.Locale.ROOT)
        );
    }

    ProgressStore.incrementPokemonEvent(
        player,
        "catch_species",
        speciesId,
        types
    );
});


        CobblemonEvents.BATTLE_VICTORY.subscribe(Priority.NORMAL, event -> {
            if (event.getWasWildCapture()) return;
            event.getWinners().forEach(actor -> actor.getPlayerUUIDs().forEach(uuid -> {
                if (SERVER != null) {
                    ServerPlayerEntity player = SERVER.getPlayerManager().getPlayer(uuid);
                    if (player != null) ProgressStore.increment(player, "battle_win", "*", 1);
                }
            }));
        });
        
        // TEMPORARY 8B BATTLE DIAGNOSTIC
        CobblemonEvents.BATTLE_VICTORY.subscribe(Priority.NORMAL, event -> {
            if (SERVER == null) return;

            try {
                Object battle = event.getBattle();

                LOGGER.info("[CQ-BATTLE] ===== BATTLE RESULT =====");

                LOGGER.info(
                    "[CQ-BATTLE] Capture={}",
                    event.getWasWildCapture()
                );

                for (String method : new String[]{
                        "isPvW", "isPvN", "isPvP", "getForfeitedBy"}) {
                    try {
                        Object result = battle.getClass()
                            .getMethod(method)
                            .invoke(battle);

                        LOGGER.info(
                            "[CQ-BATTLE] {}={}",
                            method,
                            result
                        );
                    } catch (ReflectiveOperationException ex) {
                        LOGGER.warn(
                            "[CQ-BATTLE] {} unavailable: {}",
                            method,
                            ex.toString()
                        );
                    }
                }

                for (var winner : event.getWinners()) {
                    LOGGER.info(
                        "[CQ-BATTLE] Winner actor={} players={}",
                        winner.getClass().getName(),
                        winner.getPlayerUUIDs()
                    );
                }

                for (var loser : event.getLosers()) {
                    LOGGER.info(
                        "[CQ-BATTLE] Loser actor={} players={}",
                        loser.getClass().getName(),
                        loser.getPlayerUUIDs()
                    );

                    try {
                        Object entity = loser.getClass()
                            .getMethod("getEntity")
                            .invoke(loser);

                        if (entity == null) {
                            LOGGER.info(
                                "[CQ-BATTLE] Loser entity is null"
                            );
                            continue;
                        }

                        LOGGER.info(
                            "[CQ-BATTLE] Loser entity={}",
                            entity.getClass().getName()
                        );

                        try {
                            Object trainerId = entity.getClass()
                                .getMethod("getTrainerId")
                                .invoke(entity);

                            LOGGER.info(
                                "[CQ-BATTLE] Trainer ID={}",
                                trainerId
                            );
                        } catch (ReflectiveOperationException ex) {
                            LOGGER.info(
                                "[CQ-BATTLE] No accessible trainer ID: {}",
                                ex.toString()
                            );
                        }

                    } catch (ReflectiveOperationException ex) {
                        LOGGER.info(
                            "[CQ-BATTLE] No accessible loser entity: {}",
                            ex.toString()
                        );
                    }
                }

                // TEMPORARY WILD POKEMON DIAGNOSTIC
                try {
                    var actors = new java.util.ArrayList<
                        com.cobblemon.mod.common.api.battles.model.actor.BattleActor
                    >();

                    actors.addAll(event.getWinners());
                    actors.addAll(event.getLosers());

                    for (var actor : actors) {
                        if (!actor.getClass().getName().equals(
                            "com.cobblemon.mod.common.battles.actor.PokemonBattleActor"
                        )) {
                            continue;
                        }

                        for (var battlePokemon : actor.getPokemonList()) {
                            var pokemon = battlePokemon.getOriginalPokemon();

                            LOGGER.info(
                                "[CQ-WILD] Species={}",
                                pokemon.getSpecies()
                                    .getResourceIdentifier()
                            );

                            LOGGER.info(
                                "[CQ-WILD] Primary type={}",
                                pokemon.getPrimaryType().getName()
                            );

                            LOGGER.info(
                                "[CQ-WILD] Secondary type={}",
                                pokemon.getSecondaryType() == null
                                    ? "none"
                                    : pokemon.getSecondaryType().getName()
                            );
                        }
                    }

                } catch (Exception | LinkageError ex) {
                    LOGGER.warn(
                        "[CQ-WILD] Pokemon diagnostic failed",
                        ex
                    );
                }


                LOGGER.info("[CQ-BATTLE] ===== END RESULT =====");

            } catch (Exception | LinkageError ex) {
                LOGGER.warn(
                    "[CQ-BATTLE] Diagnostic failed",
                    ex
                );
            }
        });

    }

    private void registerFabricEvents() {
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (player instanceof ServerPlayerEntity serverPlayer) {
                ProgressStore.increment(serverPlayer, "block_break", "*", 1);
            }
        });

        ServerTickEvents.END_WORLD_TICK.register(world -> {
            for (ServerPlayerEntity player : world.getPlayers()) {
                Vec3d now = player.getPos();
                Vec3d previous = ProgressStore.getLastPosition(player.getUuid());
                if (previous != null && player.isOnGround()) {
                    double distance = Math.sqrt(now.squaredDistanceTo(previous));
                    double accumulated = WALK_REMAINDERS.getOrDefault(player.getUuid(), 0.0) + distance;
                    int wholeBlocks = (int) Math.floor(accumulated);
                    WALK_REMAINDERS.put(player.getUuid(), accumulated - wholeBlocks);
                    if (wholeBlocks > 0 && wholeBlocks < 8) {
                        ProgressStore.increment(player, "walk_blocks", "*", wholeBlocks);
                    }
                }
                ProgressStore.setLastPosition(player.getUuid(), now);
            }
        });
    }
}
