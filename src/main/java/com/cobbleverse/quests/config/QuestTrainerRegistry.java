package com.cobbleverse.quests.config;

import com.cobbleverse.quests.CobbleverseQuests;
import net.fabricmc.loader.api.FabricLoader;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

public final class QuestTrainerRegistry {

    public enum Lookup {
        FOUND,
        NOT_FOUND,
        UNAVAILABLE
    }

   private QuestTrainerRegistry() {}

// --------------------------------------------------
// TRAINER CATALOG ENTRY
// --------------------------------------------------

public record TrainerEntry(
    String id,
    String name,
    String source
) {}

// --------------------------------------------------
// TRAINER CATALOG HELPERS
// --------------------------------------------------

private static String resolveTrainerName(
        Object trainer,
        String fallback) {

    if (trainer == null) {
        return fallback;
    }

    String[] methods = {
        "getName",
        "name",
        "getDisplayName",
        "displayName"
    };

    for (String method : methods) {

        try {

            Object value = trainer.getClass()
                .getMethod(method)
                .invoke(trainer);

            String name = null;

            if (value instanceof String text) {

                name = text;

            } else if (
                value instanceof net.minecraft.text.Text text
            ) {

                name = text.getString();
            }

            if (name != null && !name.isBlank()) {
                return name;
            }

        } catch (Exception | LinkageError ignored) {
            // Try the next supported name accessor.
        }
    }

    return fallback;
}

private static List<TrainerEntry> prepareCatalog(
        List<TrainerEntry> entries) {

    Map<String, TrainerEntry> unique =
        new LinkedHashMap<>();

    for (TrainerEntry entry : entries) {

        if (entry == null
                || entry.id() == null
                || entry.id().isBlank()
                || entry.source() == null) {

            continue;
        }

        if (!"RCT".equals(entry.source())
                && !"TBCS".equals(entry.source())) {

            continue;
        }

        String name =
            entry.name() == null
                || entry.name().isBlank()
                    ? entry.id()
                    : entry.name();

        String key =
            entry.source() + "|" + entry.id();

        unique.putIfAbsent(
            key,
            new TrainerEntry(
                entry.id(),
                name,
                entry.source()
            )
        );
    }

    List<TrainerEntry> result =
        new ArrayList<>(unique.values());

    result.sort(
        Comparator.comparing(
            TrainerEntry::name,
            String.CASE_INSENSITIVE_ORDER
        )
        .thenComparing(TrainerEntry::source)
        .thenComparing(TrainerEntry::id)
    );

    return List.copyOf(result);
}

// --------------------------------------------------
// RCT TRAINER VALIDATION
// --------------------------------------------------

// --------------------------------------------------
// RCT TRAINER CATALOG
// --------------------------------------------------

// --------------------------------------------------
// TRAINER CATALOG REFRESH
// --------------------------------------------------

public static List<TrainerEntry> refreshTrainerCatalog() {

    return getTrainerCatalog();
}

public static List<TrainerEntry> getTrainerCatalog() {

    List<TrainerEntry> entries = new ArrayList<>();

    entries.addAll(getRCTCatalog());
    entries.addAll(getTBCSCatalog());

    return prepareCatalog(entries);
}

// --------------------------------------------------
// RCT TRAINER CATALOG
// --------------------------------------------------

public static List<TrainerEntry> getRCTCatalog() {

    if (!FabricLoader.getInstance()
            .isModLoaded("rctmod")) {

        return List.of();
    }

    List<TrainerEntry> entries = new ArrayList<>();

    try {

        Class<?> rctClass = Class.forName(
            "com.gitlab.srcmc.rctmod.api.RCTMod"
        );

        Object rct = rctClass
            .getMethod("getInstance")
            .invoke(null);

        Object manager = rctClass
            .getMethod("getTrainerManager")
            .invoke(rct);

        boolean loading = Boolean.TRUE.equals(
            manager.getClass()
                .getMethod("isLoading")
                .invoke(manager)
        );

        if (loading) {
            return List.of();
        }

        Object result = manager.getClass()
            .getMethod("getAllData", String[].class)
            .invoke(manager, (Object) new String[0]);

        if (!(result instanceof Stream<?> stream)) {
            return List.of();
        }

        try (stream) {

            stream.sequential().forEach(raw -> {

                if (!(raw instanceof Map.Entry<?, ?> entry)) {
                    return;
                }

                if (!(entry.getKey() instanceof String id)) {
                    return;
                }

                if (id.isBlank()) {
                    return;
                }

entries.add(
    new TrainerEntry(
        id,
        resolveTrainerName(
            entry.getValue(),
            id
        ),
        "RCT"
    )
);
            });
        }

        return prepareCatalog(entries);

    } catch (Exception | LinkageError ex) {

        CobbleverseQuests.LOGGER.warn(
            "Unable to build RCT trainer catalog.",
            ex
        );

        return List.of();
    }
}

// --------------------------------------------------
// RCT TRAINER VALIDATION
// --------------------------------------------------

public static Lookup lookupRCT(String id) {

        if (!FabricLoader.getInstance()
                .isModLoaded("rctmod")) {

            return Lookup.UNAVAILABLE;
        }

        try {

            Class<?> rctClass = Class.forName(
                "com.gitlab.srcmc.rctmod.api.RCTMod"
            );

            Object rct = rctClass
                .getMethod("getInstance")
                .invoke(null);

            Object manager = rctClass
                .getMethod("getTrainerManager")
                .invoke(rct);

            boolean loading = Boolean.TRUE.equals(
                manager.getClass()
                    .getMethod("isLoading")
                    .invoke(manager)
            );

            if (loading) {
                return Lookup.UNAVAILABLE;
            }

            boolean valid = Boolean.TRUE.equals(
                manager.getClass()
                    .getMethod("isValidId", String.class)
                    .invoke(manager, id)
            );

            return valid
                ? Lookup.FOUND
                : Lookup.NOT_FOUND;

        } catch (Exception | LinkageError ex) {

            CobbleverseQuests.LOGGER.debug(
                "RCT trainer registry unavailable.",
                ex
            );

            return Lookup.UNAVAILABLE;
        }
    }

// --------------------------------------------------
// TBCS TRAINER CATALOG
// --------------------------------------------------

public static List<TrainerEntry> getTBCSCatalog() {

    if (!FabricLoader.getInstance()
            .isModLoaded("tbcs")) {

        return List.of();
    }

    List<TrainerEntry> entries = new ArrayList<>();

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

        Object result = registry.getClass()
            .getMethod("getIds")
            .invoke(registry);

        if (!(result instanceof java.util.Set<?> ids)) {
            return List.of();
        }

        for (Object raw : ids) {

            if (raw == null) {
                continue;
            }

            String id = String.valueOf(raw);

            if (!id.startsWith("tbcs:")
                    || id.length() <= 5) {

                continue;
            }

Object trainer = null;

try {

    trainer = registry.getClass()
        .getMethod("getById", String.class)
        .invoke(registry, id);

} catch (Exception | LinkageError ignored) {
    // Keep the trainer ID as a fallback.
}

entries.add(
    new TrainerEntry(
        id,
        resolveTrainerName(trainer, id),
        "TBCS"
    )
);
        }

        return prepareCatalog(entries);

    } catch (Exception | LinkageError ex) {

        CobbleverseQuests.LOGGER.warn(
            "Unable to build TBCS trainer catalog.",
            ex
        );

        return List.of();
    }
}

// --------------------------------------------------
// TBCS TRAINER VALIDATION
// --------------------------------------------------

public static Lookup lookupTBCS(String id) {

        if (id == null || !id.startsWith("tbcs:")) {
            return Lookup.NOT_FOUND;
        }

        if (!FabricLoader.getInstance()
                .isModLoaded("tbcs")) {

            return Lookup.UNAVAILABLE;
        }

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

            Object trainer = registry.getClass()
                .getMethod("getById", String.class)
                .invoke(registry, id);

            return trainer != null
                ? Lookup.FOUND
                : Lookup.NOT_FOUND;

        } catch (Exception | LinkageError ex) {

            CobbleverseQuests.LOGGER.debug(
                "TBCS trainer registry unavailable.",
                ex
            );

            return Lookup.UNAVAILABLE;
        }
    }

    public static Lookup lookup(
            String source,
            String id) {

        if (source == null || id == null) {
            return Lookup.NOT_FOUND;
        }

        return switch (source) {

            case "RCT" -> lookupRCT(id);

            case "TBCS" -> lookupTBCS(id);

            case "ANY" -> {

                Lookup rct = lookupRCT(id);

                if (rct == Lookup.FOUND) {
                    yield Lookup.FOUND;
                }

                Lookup tbcs = lookupTBCS(id);

                if (tbcs == Lookup.FOUND) {
                    yield Lookup.FOUND;
                }

                if (rct == Lookup.UNAVAILABLE
                        || tbcs == Lookup.UNAVAILABLE) {

                    yield Lookup.UNAVAILABLE;
                }

                yield Lookup.NOT_FOUND;
            }

            default -> Lookup.NOT_FOUND;
        };
    }
}
