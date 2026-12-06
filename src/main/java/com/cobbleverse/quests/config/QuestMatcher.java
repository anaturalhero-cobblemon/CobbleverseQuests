
package com.cobbleverse.quests.config;

import java.util.Locale;
import java.util.Set;

public final class QuestMatcher {

    private QuestMatcher() {}

    // Unified matching for legacy and advanced
    // Pokemon catching objectives.

    public static boolean matchesCapture(
            QuestDefinition quest,
            String speciesId,
            Set<String> types) {

        if (quest == null
                || quest.objective == null
                || speciesId == null
                || speciesId.isBlank()) {

            return false;
        }

        String objective = quest.objective
            .trim()
            .toLowerCase(Locale.ROOT);

        // Advanced condition groups.

        if (quest.conditions != null
                && !quest.conditions.isEmpty()) {

            return "catch_species".equals(objective)
                && matchesPokemon(
                    quest,
                    speciesId,
                    types
                );
        }

        // Legacy objectives.

        String target = quest.target == null
            ? ""
            : quest.target.trim();

        return switch (objective) {

            case "catch_any" ->
                "*".equals(target);

            case "catch_species" ->
                "*".equals(target)
                    || matchesSpecies(
                        speciesId,
                        target
                    );

            case "catch_type" ->
                "*".equals(target)
                    || matchesType(
                        types,
                        target
                    );

            default -> false;
        };
    }

    // Matching for wild Pokemon battle objectives.
    // Used for both victories and streak resets.

    public static boolean matchesWildBattle(
            QuestDefinition quest,
            String speciesId,
            Set<String> types) {

        if (quest == null
                || quest.objective == null
                || speciesId == null
                || speciesId.isBlank()) {

            return false;
        }

        String objective = quest.objective
            .trim()
            .toLowerCase(Locale.ROOT);

        if (!"battle_wild".equals(objective)) {

            return false;
        }

        if (!"*".equals(quest.target)) {

            return false;
        }

        // No conditions means any wild Pokemon.

        if (quest.conditions == null
                || quest.conditions.isEmpty()) {

            return true;
        }

        // Reuse existing species and type matching.

        return matchesPokemon(
            quest,
            speciesId,
            types
        );
    }


    // Values inside each group use OR.
    // ANY and ALL control matching between groups.

    public static boolean matchesPokemon(
            QuestDefinition quest,
            String speciesId,
            Set<String> types) {

        if (quest == null
                || quest.conditions == null
                || quest.conditions.isEmpty()) {

            return false;
        }

        String mode = quest.matchMode;

        if (mode == null || mode.isBlank()) {
            mode = "ANY";
        }

        mode = mode.trim();

        boolean requireAll =
            "ALL".equalsIgnoreCase(mode);

        if (!requireAll
                && !"ANY".equalsIgnoreCase(mode)) {

            return false;
        }

        boolean matchedAtLeastOne = false;

        for (QuestCondition condition
                : quest.conditions) {

            boolean groupMatches =
                matchesCondition(
                    condition,
                    speciesId,
                    types
                );

            if (requireAll && !groupMatches) {
                return false;
            }

            if (groupMatches) {
                matchedAtLeastOne = true;
            }
        }

        return requireAll || matchedAtLeastOne;
    }

    private static boolean matchesCondition(
            QuestCondition condition,
            String speciesId,
            Set<String> types) {

        if (condition == null
                || condition.kind == null
                || condition.values == null
                || condition.values.isEmpty()) {

            return false;
        }

        String kind = condition.kind
            .trim()
            .toLowerCase(Locale.ROOT);

        for (String value : condition.values) {

            if (value == null
                    || value.isBlank()) {

                continue;
            }

            if ("species".equals(kind)
                    && matchesSpecies(
                        speciesId,
                        value)) {

                return true;
            }

            if ("type".equals(kind)
                    && matchesType(
                        types,
                        value)) {

                return true;
            }
        }

        return false;
    }

    private static boolean matchesSpecies(
            String speciesId,
            String target) {

        if (speciesId == null
                || target == null
                || target.isBlank()) {

            return false;
        }

        String actual = speciesId
            .trim()
            .toLowerCase(Locale.ROOT);

        String wanted = target
            .trim()
            .toLowerCase(Locale.ROOT);

        // Namespaced identifiers must match exactly.

        if (wanted.contains(":")) {
            return actual.equals(wanted);
        }

        // Preserve legacy unnamespaced species targets.

        int separator = actual.indexOf(':');

        String path = separator >= 0
            ? actual.substring(separator + 1)
            : actual;

        return path.equals(wanted);
    }

    private static boolean matchesType(
            Set<String> types,
            String target) {

        if (types == null
                || target == null
                || target.isBlank()) {

            return false;
        }

        String wanted = target.trim();

        return types.stream()
            .anyMatch(type ->
                type != null
                    && type.equalsIgnoreCase(wanted)
            );
    }
}
