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
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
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

// Save pending ordinary quest progress
// every 10 seconds at normal server TPS.

private static final int PROGRESS_SAVE_INTERVAL = 200;

private static int progressSaveTicks = 0;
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

com.cobbleverse.quests.network.QuestTrainerNetworking
    .registerPayloads();

com.cobbleverse.quests.network.QuestTrainerNetworking
    .registerServerReceivers();

    
    ServerLifecycleEvents.SERVER_STARTING.register(server -> {
        QuestConfig.load();
        com.cobbleverse.quests.config.JournalTitles.load();
        QuestRotationStore.load();
        ProgressStore.load();
WALK_REMAINDERS.clear();
progressSaveTicks = 0;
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
            // TEMPORARY TRAINER REGISTRY DIAGNOSTICS

dispatcher.register(
    literal("questtrainerdebug")
        .requires(source -> source.hasPermissionLevel(2))
        .executes(context -> {
            debugTrainerRegistry(context.getSource().getServer());

            context.getSource().sendFeedback(
                () -> Text.literal(
                    "Trainer diagnostics written to server console."
                ),
                false
            );

            return 1;
        })
);

// END TEMPORARY TRAINER REGISTRY DIAGNOSTICS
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

private static void debugTrainerRegistry(
        MinecraftServer server) {

    LOGGER.info("[TrainerRegistryDebug] Starting diagnostics");

    // Inspect installed trainer-related mods.

    for (var mod : net.fabricmc.loader.api.FabricLoader
            .getInstance().getAllMods()) {

        String id = mod.getMetadata().getId();

        if (id.contains("rct") || id.contains("tbcs")) {
            LOGGER.info(
                "[TrainerRegistryDebug] Mod={} Version={}",
                id,
                mod.getMetadata().getVersion()
            );
        }
    }

    // Inspect the RCT trainer manager.

    try {
        Class<?> rctClass = Class.forName(
            "com.gitlab.srcmc.rctmod.api.RCTMod"
        );

        Object instance = rctClass
            .getMethod("getInstance")
            .invoke(null);

        Object manager = instance.getClass()
            .getMethod("getTrainerManager")
            .invoke(instance);

        LOGGER.info(
            "[TrainerRegistryDebug] Manager={}",
            manager.getClass().getName()
        );

        var validator = manager.getClass()
            .getMethod("isValidId", String.class);

        for (String id : java.util.List.of(
                "kanto_brock",
                "kanto_misty",
                "roy",
                "rctmod:roy",
                "tbcs:roy",
                "nonexistent_quest_test_trainer")) {

            LOGGER.info(
                "[TrainerRegistryDebug] ID={} Valid={}",
                id,
                validator.invoke(manager, id)
            );
        }

        for (var method : manager.getClass().getMethods()) {

            String name = method.getName()
                .toLowerCase(java.util.Locale.ROOT);

            if (name.contains("data")
                    || name.contains("trainer")
                    || name.contains("loading")
                    || name.contains("valid")) {

                LOGGER.info(
                    "[TrainerRegistryDebug] Manager method={}",
                    method.toGenericString()
                );
            }
        }

    } catch (Exception | LinkageError ex) {

        LOGGER.warn(
            "[TrainerRegistryDebug] RCT lookup unavailable",
            ex
        );
    }

// Inspect the TBCS trainer registry.

try {
    Class<?> tbcsClass = Class.forName(
        "com.gitlab.srcmc.tbcs.api.TBCS"
    );

    Object tbcs = tbcsClass
        .getMethod("getInstance")
        .invoke(null);

    Object registry = tbcsClass
        .getMethod("getTrainerRegistry")
        .invoke(tbcs);

    LOGGER.info(
        "[TrainerRegistryDebug] TBCS Registry={}",
        registry.getClass().getName()
    );

    Object ids = registry.getClass()
        .getMethod("getIds")
        .invoke(registry);

    if (ids instanceof java.util.Set<?> registeredIds) {

        LOGGER.info(
            "[TrainerRegistryDebug] TBCS Registered count={}",
            registeredIds.size()
        );

        registeredIds.stream()
            .map(String::valueOf)
            .sorted()
            .limit(50)
            .forEach(id -> LOGGER.info(
                "[TrainerRegistryDebug] TBCS Registered ID={}",
                id
            ));
    }

    var lookup = registry.getClass()
        .getMethod("getById", String.class);

    for (String id : java.util.List.of(
            "roy",
            "tbcs:roy",
            "rctmod:roy",
            "kanto_brock",
            "nonexistent_quest_test_trainer")) {

        Object registeredTrainer = lookup.invoke(
            registry, id
        );

        LOGGER.info(
            "[TrainerRegistryDebug] TBCS ID={} Registered={}",
            id,
            registeredTrainer != null
        );

        if (registeredTrainer != null) {

            LOGGER.info(
                "[TrainerRegistryDebug] TBCS Trainer class={}",
                registeredTrainer.getClass().getName()
            );
        }
    }

} catch (Exception | LinkageError ex) {

    LOGGER.warn(
        "[TrainerRegistryDebug] TBCS lookup unavailable",
        ex
    );
}

    // Inspect the world's custom trainer directory.

    java.nio.file.Path directory = server
        .getSavePath(net.minecraft.util.WorldSavePath.ROOT)
        .resolve("trainers");

    LOGGER.info(
        "[TrainerRegistryDebug] Trainer directory={} Exists={}",
        directory.toAbsolutePath(),
        java.nio.file.Files.isDirectory(directory)
    );

    if (java.nio.file.Files.isDirectory(directory)) {

        try (var files = java.nio.file.Files.list(directory)) {

            files.filter(java.nio.file.Files::isRegularFile)
                .filter(path -> path.getFileName()
                    .toString().endsWith(".json"))
                .sorted()
                .limit(100)
                .forEach(path -> {

                    try (var reader =
                            java.nio.file.Files.newBufferedReader(path)) {

                        var json = com.google.gson.JsonParser
                            .parseReader(reader)
                            .getAsJsonObject();

                        String filename = path.getFileName()
                            .toString();

                        String id = filename.substring(
                            0, filename.length() - 5
                        );

                        String name = json.has("name")
                            ? json.get("name").getAsString()
                            : id;

                        LOGGER.info(
                            "[TrainerRegistryDebug] File={} ID={} Name={}",
                            filename,
                            id,
                            name
                        );

                    } catch (Exception ex) {

                        LOGGER.warn(
                            "[TrainerRegistryDebug] Cannot read {}",
                            path.getFileName(),
                            ex
                        );
                    }
                });

        } catch (Exception ex) {

            LOGGER.warn(
                "[TrainerRegistryDebug] Directory scan failed",
                ex
            );
        }
    }

    // --------------------------------------------------
// COMBINED TRAINER CATALOG DIAGNOSTICS
// --------------------------------------------------

try {

    long started = System.nanoTime();

    var catalog =
        com.cobbleverse.quests.config.QuestTrainerRegistry
            .refreshTrainerCatalog();

    long elapsedMs =
        (System.nanoTime() - started) / 1_000_000L;

    long rctCount = catalog.stream()
        .filter(entry -> "RCT".equals(entry.source()))
        .count();

    long tbcsCount = catalog.stream()
        .filter(entry -> "TBCS".equals(entry.source()))
        .count();

    long resolvedNames = catalog.stream()
        .filter(entry -> !entry.id().equals(entry.name()))
        .count();

    LOGGER.info(
        "[TrainerCatalogDebug] Total={}",
        catalog.size()
    );

    LOGGER.info(
        "[TrainerCatalogDebug] RCT count={}",
        rctCount
    );

    LOGGER.info(
        "[TrainerCatalogDebug] TBCS count={}",
        tbcsCount
    );

    LOGGER.info(
        "[TrainerCatalogDebug] Resolved names={}",
        resolvedNames
    );

    LOGGER.info(
        "[TrainerCatalogDebug] Fallback names={}",
        catalog.size() - resolvedNames
    );

    LOGGER.info(
        "[TrainerCatalogDebug] Build time={}ms",
        elapsedMs
    );

    for (String source : java.util.List.of(
            "RCT", "TBCS")) {

        catalog.stream()
            .filter(entry ->
                source.equals(entry.source()))
            .limit(10)
            .forEach(entry -> LOGGER.info(
                "[TrainerCatalogDebug] Source={} ID={} Name={}",
                entry.source(),
                entry.id(),
                entry.name()
            ));
    }

    for (String id : java.util.List.of(
            "kanto_brock",
            "kanto_misty",
            "tbcs:roy")) {

        var matches = catalog.stream()
            .filter(entry -> id.equals(entry.id()))
            .toList();

        LOGGER.info(
            "[TrainerCatalogDebug] Target ID={} Found={}",
            id,
            !matches.isEmpty()
        );

        for (var entry : matches) {

            LOGGER.info(
                "[TrainerCatalogDebug] Target Source={} ID={} Name={}",
                entry.source(),
                entry.id(),
                entry.name()
            );
        }
    }

} catch (Exception | LinkageError ex) {

    LOGGER.warn(
        "[TrainerCatalogDebug] Catalog diagnostics failed",
        ex
    );
}

LOGGER.info("[TrainerRegistryDebug] Diagnostics complete");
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



        // Permanent battle quest tracking.
        CobblemonEvents.BATTLE_VICTORY.subscribe(
                Priority.NORMAL, event -> {

            if (SERVER == null
                    || event.getWasWildCapture()) {
                return;
            }

            try {
                Object battle = event.getBattle();

                boolean wild = Boolean.TRUE.equals(
                    battle.getClass()
                        .getMethod("isPvW")
                        .invoke(battle)
                );

                boolean trainer = Boolean.TRUE.equals(
                    battle.getClass()
                        .getMethod("isPvN")
                        .invoke(battle)
                );

                boolean pvp = Boolean.TRUE.equals(
                    battle.getClass()
                        .getMethod("isPvP")
                        .invoke(battle)
                );

                boolean forfeited =
                    battle.getClass()
                        .getMethod("getForfeitedBy")
                        .invoke(battle) != null;

                String battleType = wild
                    ? "wild"
                    : trainer
                        ? "trainer"
                        : pvp
                            ? "pvp"
                            : "other";

                String speciesId = "";

                java.util.Set<String> types =
                    new java.util.HashSet<>();

java.util.Set<String> rctTrainerIds =
    new java.util.HashSet<>();

java.util.Set<String> tbcsTrainerIds =
    new java.util.HashSet<>();

                java.util.Set<UUID> winners =
                    new java.util.HashSet<>();

                java.util.Set<UUID> losers =
                    new java.util.HashSet<>();

                var actors = new java.util.ArrayList<
                    com.cobblemon.mod.common.api.battles.model.actor.BattleActor
                >();

                actors.addAll(event.getWinners());
                actors.addAll(event.getLosers());

// TEMPORARY TBCS DIAGNOSTICS

LOGGER.info(
    "[TrainerDebug] Battle class={} PvW={} PvN={} PvP={} Forfeited={}",
    battle.getClass().getName(),
    wild,
    trainer,
    pvp,
    forfeited
);

for (var actor : actors) {

    LOGGER.info(
        "[TrainerDebug] Actor={} Players={} Winner={}",
        actor.getClass().getName(),
        actor.getPlayerUUIDs(),
        event.getWinners().contains(actor)
    );

    if (actor.getPlayerUUIDs().iterator().hasNext()) {
        continue;
    }

    try {
        Object entity = actor.getClass()
            .getMethod("getEntity")
            .invoke(actor);

// TEMPORARY TBCS BATTLE IDENTITY DIAGNOSTICS

if (entity instanceof net.minecraft.entity.LivingEntity livingEntity) {

    try {
        Class<?> tbcsClass = Class.forName(
            "com.gitlab.srcmc.tbcs.api.TBCS"
        );

        Object tbcs = tbcsClass
            .getMethod("getInstance")
            .invoke(null);

        Object registry = tbcsClass
            .getMethod("getTrainerRegistry")
            .invoke(tbcs);

        Object registeredId = registry.getClass()
            .getMethod(
                "getId",
                net.minecraft.entity.LivingEntity.class
            )
            .invoke(registry, livingEntity);

        LOGGER.info(
            "[TrainerDebug] TBCS Entity Registry ID={}",
            registeredId
        );

        LOGGER.info(
            "[TrainerDebug] Entity UUID={} Name={}",
            livingEntity.getUuid(),
            livingEntity.getName().getString()
        );

        if (registeredId instanceof String id
                && !id.isBlank()) {

            Object registeredTrainer = registry.getClass()
                .getMethod("getById", String.class)
                .invoke(registry, id);

            LOGGER.info(
                "[TrainerDebug] TBCS Resolved ID={} Registered={}",
                id,
                registeredTrainer != null
            );
        }

    } catch (Exception | LinkageError ex) {

        LOGGER.warn(
            "[TrainerDebug] TBCS entity lookup unavailable",
            ex
        );
    }
}

// END TEMPORARY TBCS BATTLE IDENTITY DIAGNOSTICS

        LOGGER.info(
            "[TrainerDebug] Entity={}",
            entity == null
                ? "null"
                : entity.getClass().getName()
        );

        if (entity != null) {
            try {
                Object id = entity.getClass()
                    .getMethod("getTrainerId")
                    .invoke(entity);

                LOGGER.info(
                    "[TrainerDebug] Entity Trainer ID={}",
                    id
                );
            } catch (ReflectiveOperationException ex) {
                LOGGER.info(
                    "[TrainerDebug] Entity Trainer ID unavailable"
                );
            }
        }

    } catch (ReflectiveOperationException ex) {
        LOGGER.info(
            "[TrainerDebug] Actor entity unavailable"
        );
    }

    try {
        Object id = actor.getClass()
            .getMethod("getTrainerId")
            .invoke(actor);

        LOGGER.info(
            "[TrainerDebug] Actor Trainer ID={}",
            id
        );
    } catch (ReflectiveOperationException ex) {
        LOGGER.info(
            "[TrainerDebug] Actor Trainer ID unavailable"
        );
    }

    for (var method : actor.getClass().getMethods()) {

        String methodName = method.getName()
            .toLowerCase(java.util.Locale.ROOT);

        if (methodName.contains("trainer")
                || methodName.contains("source")
                || methodName.contains("entity")
                || methodName.contains("name")) {

            LOGGER.info(
                "[TrainerDebug] Available method={}",
                method.toGenericString()
            );
        }
    }
}

// END TEMPORARY TBCS DIAGNOSTICS

                // Collect unique player UUIDs.

                for (var actor : event.getWinners()) {
                    actor.getPlayerUUIDs()
                        .forEach(winners::add);
                }

                for (var actor : event.getLosers()) {
                    actor.getPlayerUUIDs()
                        .forEach(losers::add);
                }

                // Extract wild opponent information.

                if (wild) {

                    int wildPokemonCount = 0;

                    for (var actor : actors) {

                        if (!actor.getClass()
                                .getName().equals(
                            "com.cobblemon.mod.common.battles.actor.PokemonBattleActor"
                        )) {
                            continue;
                        }

                        for (var battlePokemon
                                : actor.getPokemonList()) {

                            wildPokemonCount++;

                            var pokemon =
                                battlePokemon
                                    .getOriginalPokemon();

                            if (wildPokemonCount == 1) {

                                speciesId = pokemon
                                    .getSpecies()
                                    .getResourceIdentifier()
                                    .toString()
                                    .toLowerCase(
                                        java.util.Locale.ROOT
                                    );

                                types.add(
                                    pokemon
                                        .getPrimaryType()
                                        .getName()
                                        .toLowerCase(
                                            java.util.Locale.ROOT
                                        )
                                );

                                if (pokemon
                                        .getSecondaryType()
                                        != null) {

                                    types.add(
                                        pokemon
                                            .getSecondaryType()
                                            .getName()
                                            .toLowerCase(
                                                java.util.Locale.ROOT
                                            )
                                    );
                                }
                            }
                        }
                    }

                    // Do not combine unrelated Pokemon
                    // species and types in one result.
                    // Multi-opponent wild battles require
                    // separate matching support.

                    if (wildPokemonCount > 1) {
                        speciesId = "";
                        types.clear();
                    }
                }

// Extract exact NPC trainer IDs by source.

if (trainer) {

    for (var actor : actors) {

        if (actor.getPlayerUUIDs()
                .iterator().hasNext()) {
            continue;
        }

        Object entity;

        try {
            entity = actor.getClass()
                .getMethod("getEntity")
                .invoke(actor);

        } catch (ReflectiveOperationException ex) {
            continue;
        }

        if (entity == null) {
            continue;
        }

        // RCT trainer identification.
        try {

            if (entity.getClass().getName().equals(
                    "com.gitlab.srcmc.rctmod.world.entities.TrainerMob")) {

                Object trainerId = entity.getClass()
                    .getMethod("getTrainerId")
                    .invoke(entity);

                if (trainerId instanceof String id
                        && !id.isBlank()) {

                    rctTrainerIds.add(id);
                }
            }

        } catch (Exception | LinkageError ex) {

            LOGGER.debug(
                "RCT trainer identification unavailable.",
                ex
            );
        }

        // TBCS trainer identification.
        if (entity instanceof
                net.minecraft.entity.LivingEntity livingEntity
                && net.fabricmc.loader.api.FabricLoader
                    .getInstance().isModLoaded("tbcs")) {

            try {

                Class<?> tbcsClass = Class.forName(
                    "com.gitlab.srcmc.tbcs.api.TBCS"
                );

                Object tbcs = tbcsClass
                    .getMethod("getInstance")
                    .invoke(null);

                Object registry = tbcsClass
                    .getMethod("getTrainerRegistry")
                    .invoke(tbcs);

                Object registeredId = registry
                    .getClass()
                    .getMethod(
                        "getId",
                        net.minecraft.entity.LivingEntity.class
                    )
                    .invoke(registry, livingEntity);

                if (registeredId instanceof String id
                        && id.startsWith("tbcs:")) {

                    Object registeredTrainer = registry
                        .getClass()
                        .getMethod("getById", String.class)
                        .invoke(registry, id);

                    if (registeredTrainer != null) {
                        tbcsTrainerIds.add(id);
                    }
                }

            } catch (Exception | LinkageError ex) {

                LOGGER.debug(
                    "TBCS trainer identification unavailable.",
                    ex
                );
            }
        }
    }
}

                final String resultType = battleType;
                final String resultSpecies = speciesId;

                final java.util.Set<String> resultTypes =
                    java.util.Set.copyOf(types);

final java.util.Set<String> resultRctTrainerIds =
    java.util.Set.copyOf(rctTrainerIds);

final java.util.Set<String> resultTbcsTrainerIds =
    java.util.Set.copyOf(tbcsTrainerIds);

                final MinecraftServer server = SERVER;

                Runnable updateProgress = () -> {

                    if (SERVER != server) {
                        return;
                    }

                    // Record victories once per player.

                    for (UUID uuid : winners) {

                        if (losers.contains(uuid)) {
                            continue;
                        }

                        ServerPlayerEntity player =
                            server.getPlayerManager()
                                .getPlayer(uuid);

                        if (player == null) {
                            continue;
                        }

ProgressStore.recordBattleResult(
    player,
    resultType,
    resultSpecies,
    resultTypes,
    resultRctTrainerIds,
    resultTbcsTrainerIds,
    true,
    forfeited
);
                    }

                    // Record losses and forfeits.

                    for (UUID uuid : losers) {

                        if (winners.contains(uuid)) {
                            continue;
                        }

                        ServerPlayerEntity player =
                            server.getPlayerManager()
                                .getPlayer(uuid);

                        if (player == null) {
                            continue;
                        }

ProgressStore.recordBattleResult(
    player,
    resultType,
    resultSpecies,
    resultTypes,
    resultRctTrainerIds,
    resultTbcsTrainerIds,
    false,
    forfeited
);
                    }
                };

                if (server.isOnThread()) {
                    updateProgress.run();
                } else {
                    server.execute(updateProgress);
                }

            } catch (Exception | LinkageError ex) {

                LOGGER.warn(
                    "Battle quest tracking failed.",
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
ServerPlayConnectionEvents.DISCONNECT.register(
    (handler, server) -> {

        UUID playerId =
            handler.player.getUuid();

        WALK_REMAINDERS.remove(playerId);

ProgressStore.clearLastPosition(
    playerId
);

// Preserve pending progress when
// a player leaves the server.

ProgressStore.flushPending();
    }
);
                // Run once per server tick, regardless
        // of the number of loaded dimensions.

        ServerTickEvents.END_SERVER_TICK.register(server -> {

            progressSaveTicks++;

            if (progressSaveTicks
                    >= PROGRESS_SAVE_INTERVAL) {

                progressSaveTicks = 0;

                ProgressStore.flushPending();
            }
        });



ServerTickEvents.END_WORLD_TICK.register(world -> {

    for (ServerPlayerEntity player : world.getPlayers()) {

                UUID playerId = player.getUuid();

                Vec3d now = player.getPos();

                Vec3d previous =
                    ProgressStore.getLastPosition(playerId);

                // Initialize position tracking.

                if (previous == null) {

                    ProgressStore.setLastPosition(
                        playerId,
                        now
                    );

                    continue;
                }

                // Stationary players require no
                // distance or remainder calculations.

                if (now.equals(previous)) {

                    continue;
                }

                // Always track movement, including
                // movement while airborne.

                ProgressStore.setLastPosition(
                    playerId,
                    now
                );

                if (!player.isOnGround()) {

                    continue;
                }

                double distance = Math.sqrt(
                    now.squaredDistanceTo(previous)
                );

                double accumulated =
                    WALK_REMAINDERS.getOrDefault(
                        playerId,
                        0.0
                    ) + distance;

                int wholeBlocks =
                    (int) Math.floor(accumulated);

                WALK_REMAINDERS.put(
                    playerId,
                    accumulated - wholeBlocks
                );

                if (wholeBlocks > 0
                        && wholeBlocks < 8) {

                    ProgressStore.increment(
                        player,
                        "walk_blocks",
                        "*",
                        wholeBlocks
                    );
                }
            }
        });
    }
}
