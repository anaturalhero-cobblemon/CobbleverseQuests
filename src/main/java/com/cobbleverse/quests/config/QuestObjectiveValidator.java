
package com.cobbleverse.quests.config;

import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Shared validation for administrative quest
 * objective editing.
 */
public final class QuestObjectiveValidator {

    public static final int MAX_REQUIRED = 9999;

    public static final int MAX_GROUPS = 8;

    public static final int MAX_VALUES_PER_GROUP = 16;

    public static final int MAX_TOTAL_VALUES = 32;

    public static final int MAX_SPECIES_ID_LENGTH = 96;

public static final int MAX_TRAINER_ID_LENGTH = 96;

public static final int MAX_TRAINER_NAME_LENGTH = 64;

    public static final List<String> POKEMON_TYPES =
        List.of(
            "normal",
            "fire",
            "water",
            "electric",
            "grass",
            "ice",
            "fighting",
            "poison",
            "ground",
            "flying",
            "psychic",
            "bug",
            "rock",
            "ghost",
            "dragon",
            "dark",
            "steel",
            "fairy"
        );

    private static final Set<String> TYPE_SET =
        Set.copyOf(POKEMON_TYPES);

private static final Set<String> OBJECTIVES =
    Set.of(
        "catch_any",
        "catch_species",
        "catch_type",
        "battle_win",
        "battle_wild",
        "battle_trainer",
        "walk_blocks",
        "block_break",
        "retrieval"
    );

    private QuestObjectiveValidator() {}

    // --------------------------------------------------
    // VALIDATION RESULT
    // --------------------------------------------------

    public record Result(
        boolean valid,
        String message
    ) {}

    private static Result success() {

        return new Result(
            true,
            ""
        );
    }

    private static Result failure(
            String message) {

        return new Result(
            false,
            message
        );
    }

    // --------------------------------------------------
    // BASIC HELPERS
    // --------------------------------------------------

    private static String normalize(
            String value) {

        return value == null
            ? ""
            : value.trim()
                .toLowerCase(Locale.ROOT);
    }

    private static boolean cleanText(
            String value,
            int maximum) {

        if (value == null
                || value.isBlank()
                || value.length() > maximum) {

            return false;
        }

        return value.chars().noneMatch(
            c -> Character.isISOControl(c)
                || c == 0x00A7
        );
    }

    public static boolean isSupportedObjective(
            String objective) {

        return OBJECTIVES.contains(
            normalize(objective)
        );
    }

    public static boolean isBattleObjective(
            String objective) {

        String value = normalize(objective);

        return "battle_win".equals(value)
            || "battle_wild".equals(value)
            || "battle_trainer".equals(value);
    }

    public static boolean isValidWinCondition(
            String value) {

        return "TOTAL".equals(value)
            || "CONSECUTIVE".equals(value);
    }

    public static boolean isValidTrainerId(
            String value) {

        return cleanText(
                value,
                MAX_TRAINER_ID_LENGTH)
            && value.matches(
                "[a-zA-Z0-9_./:-]+"
            );
    }

    public static boolean isValidTrainerDisplayName(
            String value) {

        return value != null
            && (value.isEmpty()
                || cleanText(
                    value,
                    MAX_TRAINER_NAME_LENGTH
                ));
    }
public static boolean isValidTrainerSource(
        String value) {

    return "ANY".equals(value)
        || "RCT".equals(value)
        || "TBCS".equals(value);
}

public static Result validateTrainerSource(
        String objective,
        String target,
        String trainerSource) {

    if (!isValidTrainerSource(trainerSource)) {
        return failure("Invalid trainer source.");
    }

    if ("ANY".equals(trainerSource)) {
        return success();
    }

    if (!"battle_trainer".equals(normalize(objective))
            || "*".equals(target)) {

        return failure(
            "Trainer source requires a specific trainer."
        );
    }

    if (!isValidTrainerId(target)) {
        return failure("Enter a valid trainer ID.");
    }

    return success();
}
    public static Result validateBattleSettings(
            String objective,
            String target,
            String winCondition,
            String trainerDisplayName) {

        if (!isValidWinCondition(winCondition)) {

            return failure(
                "Invalid battle win condition."
            );
        }

        if (!isValidTrainerDisplayName(
                trainerDisplayName)) {

            return failure(
                "Invalid trainer display name."
            );
        }

        if (!isBattleObjective(objective)) {

            if (!"TOTAL".equals(winCondition)
                    || !trainerDisplayName.isEmpty()) {

                return failure(
                    "Battle settings require "
                        + "a battle objective."
                );
            }

            return success();
        }

        if ("battle_trainer".equals(
                normalize(objective))) {

            if ("*".equals(target)) {

                if (!trainerDisplayName.isEmpty()) {

                    return failure(
                        "A display name requires "
                            + "a specific trainer."
                    );
                }

            } else if (!isValidTrainerId(target)) {

                return failure(
                    "Enter a valid trainer ID."
                );
            }

        } else {

            if (!"*".equals(target)) {

                return failure(
                    "This battle objective requires "
                        + "a wildcard target."
                );
            }

            if (!trainerDisplayName.isEmpty()) {

                return failure(
                    "A display name requires "
                        + "a specific trainer."
                );
            }
        }

        return success();
    }


    public static boolean isCatchingObjective(
            String objective) {

        String value = normalize(objective);

        return "catch_any".equals(value)
            || "catch_species".equals(value)
            || "catch_type".equals(value);
    }

    public static boolean isValidType(
            String value) {

        return cleanText(value, 16)
            && TYPE_SET.contains(
                normalize(value)
            );
    }

    public static boolean isValidMatchMode(
            String mode) {

        return "ANY".equals(mode)
            || "ALL".equals(mode);
    }

    // --------------------------------------------------
    // POKEMON SPECIES IDENTIFIERS
    // --------------------------------------------------

    /**
     * Converts legacy short species names into
     * namespaced Cobblemon identifiers.
     *
     * Registry existence validation will be added
     * separately.
     */
    public static String normalizeSpeciesId(
            String value) {

        if (!cleanText(
                value,
                MAX_SPECIES_ID_LENGTH)) {

            return "";
        }

        String normalized = normalize(value);

        if (!normalized.contains(":")) {

            normalized =
                "cobblemon:" + normalized;
        }

        if (normalized.length()
                > MAX_SPECIES_ID_LENGTH) {

            return "";
        }

        Identifier identifier =
            Identifier.tryParse(normalized);

        if (identifier == null) {

            return "";
        }

        return identifier.toString();
    }

    public static boolean isValidSpeciesId(
            String value) {

        return !normalizeSpeciesId(value)
            .isEmpty();
    }

    // --------------------------------------------------
    // CONDITION GROUP VALIDATION
    // --------------------------------------------------

    public static Result validateConditions(
            String matchMode,
            List<QuestCondition> conditions) {

        if (!isValidMatchMode(matchMode)) {

            return failure(
                "Matching mode must be ANY or ALL."
            );
        }

        if (conditions == null) {

            return failure(
                "Condition list is missing."
            );
        }

        if (conditions.size() > MAX_GROUPS) {

            return failure(
                "Maximum condition groups: "
                    + MAX_GROUPS + "."
            );
        }

        int totalValues = 0;

        Set<Set<String>> uniqueGroups =
            new HashSet<>();

        for (int i = 0;
                i < conditions.size();
                i++) {

            QuestCondition condition =
                conditions.get(i);

            int groupNumber = i + 1;

            if (condition == null) {

                return failure(
                    "Condition group "
                        + groupNumber
                        + " is missing."
                );
            }

            String kind =
                normalize(condition.kind);

            if (!"species".equals(kind)
                    && !"type".equals(kind)) {

                return failure(
                    "Invalid condition kind in group "
                        + groupNumber + "."
                );
            }

            if (condition.values == null
                    || condition.values.isEmpty()) {

                return failure(
                    "Condition group "
                        + groupNumber
                        + " must contain a value."
                );
            }

            if (condition.values.size()
                    > MAX_VALUES_PER_GROUP) {

                return failure(
                    "Too many values in group "
                        + groupNumber + "."
                );
            }

            totalValues +=
                condition.values.size();

            if (totalValues > MAX_TOTAL_VALUES) {

                return failure(
                    "Maximum total condition values: "
                        + MAX_TOTAL_VALUES + "."
                );
            }

            Set<String> uniqueValues =
                new HashSet<>();

            for (String value :
                    condition.values) {

                String normalized;

                if ("species".equals(kind)) {

                    normalized =
                        normalizeSpeciesId(value);

                    if (normalized.isEmpty()) {

                        return failure(
                            "Invalid Pokemon species ID "
                                + "in group "
                                + groupNumber + "."
                        );
                    }

                } else {

                    if (!isValidType(value)) {

                        return failure(
                            "Invalid Pokemon type "
                                + "in group "
                                + groupNumber + "."
                        );
                    }

                    normalized =
                        normalize(value);
                }

                if (!uniqueValues.add(
                        normalized)) {

                    return failure(
                        "Duplicate value in group "
                            + groupNumber + "."
                    );
                }
            }

            // Group order does not affect matching.
            // Include the kind to distinguish species
            // groups from type groups.

            Set<String> groupSignature =
                new HashSet<>();

            for (String value : uniqueValues) {

                groupSignature.add(
                    kind + ":" + value
                );
            }

            if (!uniqueGroups.add(
                    Set.copyOf(groupSignature))) {

                return failure(
                    "Duplicate condition group "
                        + groupNumber + "."
                );
            }
        }

        return success();
    }

    // --------------------------------------------------
    // COMPLETE OBJECTIVE VALIDATION
    // --------------------------------------------------

    public static Result validate(
            String objective,
            String target,
            String matchMode,
            List<QuestCondition> conditions,
            int required) {

        if (!isSupportedObjective(objective)) {

            return failure(
                "Unsupported quest objective."
            );
        }

        if (required < 1
                || required > MAX_REQUIRED) {

            return failure(
                "Required quantity must be 1-"
                    + MAX_REQUIRED + "."
            );
        }

        if (!cleanText(
                target,
                MAX_SPECIES_ID_LENGTH)) {

            return failure(
                "Invalid objective target."
            );
        }

        Result conditionResult =
            validateConditions(
                matchMode,
                conditions
            );

        if (!conditionResult.valid()) {

            return conditionResult;
        }

        String normalizedObjective =
            normalize(objective);

        boolean hasConditions =
            !conditions.isEmpty();


        // Catching and wild battle objectives
        // can use Pokemon condition groups.

        if (hasConditions) {

            if (!"catch_species".equals(
                    normalizedObjective)
                    && !"battle_wild".equals(
                        normalizedObjective)) {

                return failure(
                    "Conditions require a catching "
                        + "or wild battle objective."
                );
            }

            if (!"*".equals(target)) {

                return failure(
                    "Conditional Pokemon objectives "
                        + "must use a wildcard target."
                );
            }

            return success();
        }


        // Objectives without condition groups.

        return switch (normalizedObjective) {

            case "catch_species" -> {

                if ("*".equals(target)
                        || !isValidSpeciesId(target)) {

                    yield failure(
                        "Select a valid Pokemon species."
                    );
                }

                yield success();
            }

            case "catch_type" -> {

                if (!isValidType(target)) {

                    yield failure(
                        "Select a valid Pokemon type."
                    );
                }

                yield success();
            }

case "battle_trainer" -> {

    if (!"*".equals(target)
            && !isValidTrainerId(target)) {

        yield failure(
            "Enter a valid trainer ID."
        );
    }

    yield success();
}

case "catch_any",
     "battle_win",
     "battle_wild",
                 "walk_blocks",
                 "block_break",
                 "retrieval" -> {

                if (!"*".equals(target)) {

                    yield failure(
                        "This objective requires "
                            + "a wildcard target."
                    );
                }

                yield success();
            }

            default -> failure(
                "Unsupported quest objective."
            );
        };
    }

    public static Result validate(
            String objective,
            String target,
            String matchMode,
            List<QuestCondition> conditions,
            int required,
            String winCondition,
            String trainerDisplayName) {

        Result structural = validate(
            objective,
            target,
            matchMode,
            conditions,
            required
        );

        if (!structural.valid()) {

            return structural;
        }

        return validateBattleSettings(
            objective,
            target,
            winCondition,
            trainerDisplayName
        );
    }

public static Result validate(
        String objective,
        String target,
        String matchMode,
        List<QuestCondition> conditions,
        int required,
        String winCondition,
        String trainerDisplayName,
        String trainerSource) {

    Result result = validate(
        objective,
        target,
        matchMode,
        conditions,
        required,
        winCondition,
        trainerDisplayName
    );

    if (!result.valid()) {
        return result;
    }

    return validateTrainerSource(
        objective,
        target,
        trainerSource
    );
}

    // --------------------------------------------------
// SERVER-SIDE TRAINER REGISTRY VALIDATION
// --------------------------------------------------

public static Result validateRegisteredTrainer(
        String objective,
        String target,
        String trainerSource) {

    Result structural = validateTrainerSource(
        objective,
        target,
        trainerSource
    );

    if (!structural.valid()) {
        return structural;
    }

    if (!"battle_trainer".equals(normalize(objective))
            || "*".equals(target)) {

        return success();
    }

    if (!isValidTrainerId(target)) {

        return failure(
            "Enter a valid trainer ID."
        );
    }

    QuestTrainerRegistry.Lookup lookup =
        QuestTrainerRegistry.lookup(
            trainerSource,
            target
        );

    return switch (lookup) {

        case FOUND -> success();

        case NOT_FOUND -> failure(
            "Unknown trainer ID: " + target
                + " (" + trainerSource + ")."
        );

        case UNAVAILABLE -> failure(
            "Trainer registry unavailable. "
                + "Check installed trainer mods "
                + "or try again later."
        );
    };
}
    // --------------------------------------------------
    // SERVER-SIDE SPECIES REGISTRY VALIDATION
    // --------------------------------------------------

    /**
     * Validates species against the installed
     * Cobblemon registry.
     *
     * Run on the server after structural validation
     * and before persisting objective changes.
     */
    public static Result validateRegisteredSpecies(
            String objective,
            String target,
            String matchMode,
            List<QuestCondition> conditions,
            int required) {

        // Never assume that client-supplied
        // objective data has already been validated.

        Result structural = validate(
            objective,
            target,
            matchMode,
            conditions,
            required
        );

        if (!structural.valid()) {

            return structural;
        }

        // Legacy single-species catching objective.

        if ("catch_species".equals(
                normalize(objective))
                && conditions.isEmpty()) {

            return validateInstalledSpecies(target);
        }

        // Advanced species condition groups.
        // Type groups are already validated by
        // the structural objective validator.

        for (int i = 0;
                i < conditions.size();
                i++) {

            QuestCondition condition =
                conditions.get(i);

            if (!"species".equals(
                    normalize(condition.kind))) {

                continue;
            }

            for (String value :
                    condition.values) {

                Result speciesResult =
                    validateInstalledSpecies(value);

                if (!speciesResult.valid()) {

                    return failure(
                        "Condition group "
                            + (i + 1)
                            + ": "
                            + speciesResult.message()
                    );
                }
            }
        }

        return success();
    }

    /**
     * Reject unknown and unimplemented species.
     */
    private static Result validateInstalledSpecies(
            String value) {

        String normalized =
            normalizeSpeciesId(value);

        if (normalized.isEmpty()) {

            return failure(
                "Invalid Pokemon species ID."
            );
        }

        if (!QuestSpeciesRegistry.isReady()) {

            return failure(
                "Pokemon species registry is "
                    + "unavailable. Try again later."
            );
        }

        if (!QuestSpeciesRegistry.exists(normalized)) {

            return failure(
                "Unknown Pokemon species: "
                    + normalized + "."
            );
        }

        if (!QuestSpeciesRegistry
                .isImplemented(normalized)) {

            return failure(
                "Pokemon species is not implemented: "
                    + normalized + "."
            );
        }

        return success();
    }


    // --------------------------------------------------
    // NORMALIZED CONDITION COPIES
    // --------------------------------------------------

    /**
     * Creates an independent, normalized copy of
     * previously validated condition groups.
     *
     * Never store a client-supplied list directly.
     */
    public static List<QuestCondition>
            copyConditions(
                List<QuestCondition> conditions) {

        List<QuestCondition> copied =
            new ArrayList<>();

        if (conditions == null) {

            return copied;
        }

        for (QuestCondition condition :
                conditions) {

            String kind =
                normalize(condition.kind);

            List<String> values =
                new ArrayList<>();

            for (String value :
                    condition.values) {

                values.add(
                    "species".equals(kind)
                        ? normalizeSpeciesId(value)
                        : normalize(value)
                );
            }

            copied.add(
                new QuestCondition(
                    kind,
                    values
                )
            );
        }

        return copied;
    }
}
