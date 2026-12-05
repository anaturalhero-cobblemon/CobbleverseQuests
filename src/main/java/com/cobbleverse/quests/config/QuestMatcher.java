package com.cobbleverse.quests.config;

import java.util.Locale;
import java.util.Set;

/** Pure matching logic shared by catch and battle quest event handlers. */
public final class QuestMatcher {
    private QuestMatcher() {}

    /**
     * Match a Pokémon against the quest's condition groups. ANY means one group must match;
     * ALL means every group must match. Values inside an individual group are always ORed.
     */
    public static boolean matchesPokemon(QuestDefinition quest, String speciesId, Set<String> types) {
        if (quest == null || quest.conditions == null || quest.conditions.isEmpty()) return false;
        boolean requireAll = "ALL".equalsIgnoreCase(quest.matchMode);
        boolean matchedAtLeastOne = false;
        for (QuestCondition condition : quest.conditions) {
            boolean groupMatches = matchesCondition(condition, speciesId, types);
            if (requireAll && !groupMatches) return false;
            if (groupMatches) matchedAtLeastOne = true;
        }
        return requireAll || matchedAtLeastOne;
    }

    private static boolean matchesCondition(QuestCondition condition, String speciesId, Set<String> types) {
        if (condition == null || condition.values == null || condition.values.isEmpty()) return false;
        String kind = condition.kind == null ? "" : condition.kind.toLowerCase(Locale.ROOT);
        for (String raw : condition.values) {
            if (raw == null) continue;
            String value = raw.toLowerCase(Locale.ROOT);
            if ("species".equals(kind)) {
                if (speciesId != null && (speciesId.equalsIgnoreCase(value)
                    || speciesId.substring(speciesId.indexOf(':') >= 0 ? speciesId.indexOf(':') + 1 : 0).equalsIgnoreCase(value))) return true;
            } else if ("type".equals(kind)) {
                if (types != null && types.stream().anyMatch(type -> type.equalsIgnoreCase(value))) return true;
            }
        }
        return false;
    }
}
