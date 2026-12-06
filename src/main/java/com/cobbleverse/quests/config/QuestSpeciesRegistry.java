
package com.cobbleverse.quests.config;

import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;

import net.minecraft.util.Identifier;

import java.util.List;
import java.util.Locale;

/**
 * Access to the installed Cobblemon species registry.
 *
 * The server remains authoritative when validating
 * administrative Pokemon quest conditions.
 */
public final class QuestSpeciesRegistry {

    private QuestSpeciesRegistry() {}

    // --------------------------------------------------
    // REGISTRY ENTRY
    // --------------------------------------------------

    public record SpeciesEntry(
        String id,
        String name,
        String primaryType,
        String secondaryType
    ) {}

    // --------------------------------------------------
    // REGISTRY AVAILABILITY
    // --------------------------------------------------

    public static boolean isReady() {

        return PokemonSpecies.count() > 0;
    }

    // --------------------------------------------------
    // SPECIES EXISTENCE VALIDATION
    // --------------------------------------------------

    public static boolean exists(
            String value) {

        if (!isReady()) {

            return false;
        }

        String normalized =
            QuestObjectiveValidator
                .normalizeSpeciesId(value);

        if (normalized.isEmpty()) {

            return false;
        }

        Identifier identifier =
            Identifier.tryParse(normalized);

        if (identifier == null
                || identifier.getPath().isBlank()) {

            return false;
        }

        return PokemonSpecies
            .getByIdentifier(identifier) != null;
    }

    // --------------------------------------------------
    // IMPLEMENTED SPECIES VALIDATION
    // --------------------------------------------------

    public static boolean isImplemented(
            String value) {

        if (!isReady()) {

            return false;
        }

        String normalized =
            QuestObjectiveValidator
                .normalizeSpeciesId(value);

        if (normalized.isEmpty()) {

            return false;
        }

        Identifier identifier =
            Identifier.tryParse(normalized);

        if (identifier == null
                || identifier.getPath().isBlank()) {

            return false;
        }

        return PokemonSpecies.getImplemented()
            .stream()
            .anyMatch(
                species -> identifier.equals(
                    species.getResourceIdentifier()
                )
            );
    }

    // --------------------------------------------------
    // SPECIES CATALOG
    // --------------------------------------------------

    /**
     * Builds a catalog from the installed registry.
     *
     * Do not cache permanently because datapack
     * reloads can change the registered species.
     */
    public static List<SpeciesEntry> catalog() {

        if (!isReady()) {

            return List.of();
        }

        return PokemonSpecies.getImplemented()
            .stream()
            .map(species -> {

                String id =
                    species.getResourceIdentifier()
                        .toString();

                String name =
                    species.getName();

                String primaryType =
                    species.getPrimaryType()
                        .getName()
                        .toLowerCase(Locale.ROOT);

                String secondaryType =
                    species.getSecondaryType() == null
                        ? ""
                        : species.getSecondaryType()
                            .getName()
                            .toLowerCase(Locale.ROOT);

                return new SpeciesEntry(
                    id,
                    name,
                    primaryType,
                    secondaryType
                );
            })
            .sorted((first, second) -> {

                int comparison =
                    String.CASE_INSENSITIVE_ORDER
                        .compare(
                            first.name(),
                            second.name()
                        );

                if (comparison != 0) {

                    return comparison;
                }

                return first.id()
                    .compareTo(second.id());
            })
            .toList();
    }
}
