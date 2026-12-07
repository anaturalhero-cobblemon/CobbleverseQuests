
package com.cobbleverse.quests.client;

import com.cobbleverse.quests.config.QuestCondition;
import com.cobbleverse.quests.config.QuestDefinition;
import com.cobbleverse.quests.config.QuestObjectiveValidator;

import com.cobbleverse.quests.network.QuestAdminNetworking;
import com.cobbleverse.quests.network.QuestAdminNetworking.ObjectiveEdit;
import com.cobbleverse.quests.network.QuestAdminNetworking.AdminEditRequest;

import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Independent client-side draft for advanced
 * quest objective editing.
 *
 * Never modifies the original quest definition.
 * Never sends networking packets.
 *
 * All submitted objectives must still pass
 * server-side validation and permission checks.
 */
public final class QuestObjectiveDraft {

    // --------------------------------------------------
    // EDITOR OBJECTIVES
    // --------------------------------------------------

    public enum Objective {

        CATCH(
            "Catch Pokemon",
            "catch_any"
        ),

BATTLE(
    "Pokemon battles",
    "battle_win"
),

BATTLE_WILD(
    "Wild Pokemon battles",
    "battle_wild"
),

BATTLE_TRAINER(
    "Trainer battles",
    "battle_trainer"
),

        WALK(
            "Travel on foot",
            "walk_blocks"
        ),

        BREAK(
            "Break blocks",
            "block_break"
        ),

        RETRIEVAL(
            "Turn in items",
            "retrieval"
        );

        private final String label;

        private final String id;

        Objective(
                String label,
                String id) {

            this.label = label;

            this.id = id;
        }

        public String getLabel() {

            return label;
        }

        public String getId() {

            return id;
        }
    }

    // --------------------------------------------------
    // CONDITION KINDS
    // --------------------------------------------------

    public enum ConditionKind {

        SPECIES(
            "species",
            "Pokemon species"
        ),

        TYPE(
            "type",
            "Pokemon type"
        );

        private final String id;

        private final String label;

        ConditionKind(
                String id,
                String label) {

            this.id = id;

            this.label = label;
        }

        public String getId() {

            return id;
        }

        public String getLabel() {

            return label;
        }

        public static ConditionKind fromId(
                String value) {

            return switch (normalize(value)) {

                case "species" -> SPECIES;

                case "type" -> TYPE;

                default -> throw
                    new IllegalArgumentException(
                        "Unsupported condition kind."
                    );
            };
        }
    }

    // --------------------------------------------------
    // IMMUTABLE CONDITION GROUP
    // --------------------------------------------------

    public record ConditionGroup(
        ConditionKind kind,
        List<String> values
    ) {

        public ConditionGroup {

            Objects.requireNonNull(kind);

            values = List.copyOf(values);
        }

        public QuestCondition toCondition() {

            return new QuestCondition(
                kind.getId(),
                values
            );
        }
    }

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
    // ORIGINAL QUEST INFORMATION
    // --------------------------------------------------

    private final String questId;

    private final String period;

    private final String expectedRevision;

    private final boolean originallyEnabled;

    private final Objective originalObjective;

    private final String originalRequiredText;

    private final String originalMatchMode;

    private final String originalWinCondition;

    private final String originalTrainerTarget;

    private final String originalTrainerDisplayName;
private final String originalTrainerSource;
    private final List<ConditionGroup>
        originalGroups;

    // --------------------------------------------------
    // EDITABLE DRAFT
    // --------------------------------------------------

    private Objective objective;

    private String requiredText;

    private String matchMode;

    private String winCondition;

    private String trainerTarget;

    private String trainerDisplayName;
private String trainerSource;
    private final List<ConditionGroup> groups =
        new ArrayList<>();

    // --------------------------------------------------
    // CONSTRUCTOR
    // --------------------------------------------------

    public QuestObjectiveDraft(
            QuestDefinition original) {

        Objects.requireNonNull(
            original,
            "Original quest is missing."
        );

        if (original.id == null
                || original.id.isBlank()) {

            throw new IllegalArgumentException(
                "Original quest ID is missing."
            );
        }

        if (original.period == null
                || original.period.isBlank()) {

            throw new IllegalArgumentException(
                "Original quest period is missing."
            );
        }

        questId = original.id;

        period = original.period;

        expectedRevision =
            QuestAdminNetworking.revision(original);

        originallyEnabled = original.enabled;

        objective =
            readObjective(original.objective);

        requiredText =
            Integer.toString(original.required);

        matchMode =
            original.matchMode == null
                || original.matchMode.isBlank()
                ? "ANY"
                : original.matchMode
                    .trim()
                    .toUpperCase(Locale.ROOT);

        if (!QuestObjectiveValidator
                .isValidMatchMode(matchMode)) {

            throw new IllegalArgumentException(
                "Original quest has an invalid "
                    + "matching mode."
            );
        }


        winCondition = original.winCondition == null
            ? "TOTAL"
            : original.winCondition;

        trainerTarget =
            "battle_trainer".equals(
                normalize(original.objective)
            ) && original.target != null
                ? original.target
                : "*";

        trainerDisplayName =
            original.trainerDisplayName == null
                ? ""
                : original.trainerDisplayName;

        originalWinCondition = winCondition;

        originalTrainerTarget = trainerTarget;

        originalTrainerDisplayName =
            trainerDisplayName;
trainerSource =
    original.trainerSource == null
        ? "ANY"
        : original.trainerSource;

originalTrainerSource = trainerSource;
        importConditions(original);


        // Capture the converted editor state
        // as the original baseline.
        //
        // Opening a legacy quest must not
        // immediately mark the draft as dirty.

        originalObjective = objective;

        originalRequiredText = requiredText;

        originalMatchMode = matchMode;

        originalGroups = List.copyOf(groups);
    }

    // --------------------------------------------------
    // NORMALIZATION
    // --------------------------------------------------

    private static String normalize(
            String value) {

        return value == null
            ? ""
            : value.trim()
                .toLowerCase(Locale.ROOT);
    }

    private static String normalizeSpecies(
            String value) {

        String normalized =
            QuestObjectiveValidator
                .normalizeSpeciesId(value);

        if (normalized.isEmpty()) {

            return "";
        }

        Identifier identifier =
            Identifier.tryParse(normalized);

        if (identifier == null
                || identifier.getPath().isBlank()) {

            return "";
        }

        return identifier.toString();
    }

    // --------------------------------------------------
    // LEGACY OBJECTIVE CONVERSION
    // --------------------------------------------------

    private static Objective readObjective(
            String value) {

        return switch (normalize(value)) {

            case "catch_any",
                 "catch_species",
                 "catch_type" -> Objective.CATCH;

            case "battle_win" ->
                Objective.BATTLE;

            case "battle_wild" ->
                Objective.BATTLE_WILD;

            case "battle_trainer" ->
                Objective.BATTLE_TRAINER;

            case "walk_blocks" ->
                Objective.WALK;

            case "block_break" ->
                Objective.BREAK;

            case "retrieval" ->
                Objective.RETRIEVAL;

            default -> throw
                new IllegalArgumentException(
                    "Unsupported original quest objective."
                );
        };
    }

    private void importConditions(
            QuestDefinition original) {

        String originalId =
            normalize(original.objective);

        List<QuestCondition> existing =
            original.conditions == null
                ? List.of()
                : original.conditions;

        // Existing advanced condition groups.

        if (!existing.isEmpty()) {

            if ((!"catch_species".equals(originalId)
                    && !"battle_wild".equals(originalId))
                    || !"*".equals(original.target)) {

                throw new IllegalArgumentException(
                    "Original quest has incompatible "
                        + "condition groups."
                );
            }

            for (QuestCondition condition :
                    existing) {

                if (condition == null
                        || condition.values == null) {

                    throw new IllegalArgumentException(
                        "Original condition group "
                            + "is incomplete."
                    );
                }

                groups.add(
                    createGroup(
                        ConditionKind.fromId(
                            condition.kind
                        ),
                        condition.values
                    )
                );
            }

            Result result =
                validateGroups(groups);

            if (!result.valid()) {

                throw new IllegalArgumentException(
                    result.message()
                );
            }

            return;
        }

        if ("*".equals(original.target) && ("catch_species".equals(originalId) || "catch_type".equals(originalId))) return;

        // Convert legacy single-species catches.

        if ("catch_species".equals(originalId)) {

            String species =
                normalizeSpecies(original.target);

            if (species.isEmpty()) {

                throw new IllegalArgumentException(
                    "Original quest has an invalid "
                        + "Pokemon species target."
                );
            }

            groups.add(
                createGroup(
                    ConditionKind.SPECIES,
                    List.of(species)
                )
            );

            return;
        }

        // Convert legacy single-type catches.

        if ("catch_type".equals(originalId)) {

            if (!QuestObjectiveValidator
                    .isValidType(original.target)) {

                throw new IllegalArgumentException(
                    "Original quest has an invalid "
                        + "Pokemon type target."
                );
            }

            groups.add(
                createGroup(
                    ConditionKind.TYPE,
                    List.of(original.target)
                )
            );

            return;
        }
        // Trainer objectives may use an exact ID
        // instead of the wildcard target.

        if ("battle_trainer".equals(originalId)) {

            if (!"*".equals(original.target)
                    && !QuestObjectiveValidator
                        .isValidTrainerId(original.target)) {

                throw new IllegalArgumentException(
                    "Original quest has an invalid "
                        + "trainer ID."
                );
            }

            return;
        }
        // Unconditional objectives must use
        // the existing wildcard target.

        if (!"*".equals(original.target)) {

            throw new IllegalArgumentException(
                "Original quest has an unsupported "
                    + "objective target."
            );
        }
    }

    // --------------------------------------------------
    // GROUP CONSTRUCTION
    // --------------------------------------------------

    private static ConditionGroup createGroup(
            ConditionKind kind,
            List<String> values) {

        if (kind == null
                || values == null
                || values.isEmpty()) {

            throw new IllegalArgumentException(
                "Select at least one condition value."
            );
        }

        if (values.size()
                > QuestObjectiveValidator
                    .MAX_VALUES_PER_GROUP) {

            throw new IllegalArgumentException(
                "Too many values in condition group."
            );
        }

        List<String> normalized =
            new ArrayList<>();

        for (String value : values) {

            String updated;

            if (kind == ConditionKind.SPECIES) {

                updated =
                    normalizeSpecies(value);

                if (updated.isEmpty()) {

                    throw new IllegalArgumentException(
                        "Invalid Pokemon species ID."
                    );
                }

            } else {

                if (!QuestObjectiveValidator
                        .isValidType(value)) {

                    throw new IllegalArgumentException(
                        "Invalid Pokemon type."
                    );
                }

                updated = normalize(value);
            }

            if (normalized.contains(updated)) {

                throw new IllegalArgumentException(
                    "Duplicate condition value."
                );
            }

            normalized.add(updated);
        }

        return new ConditionGroup(
            kind,
            normalized
        );
    }

    // --------------------------------------------------
    // ORIGINAL QUEST ACCESS
    // --------------------------------------------------

    public String getQuestId() {

        return questId;
    }

    public String getPeriod() {

        return period;
    }

    public String getExpectedRevision() {

        return expectedRevision;
    }

    public boolean wasOriginallyEnabled() {

        return originallyEnabled;
    }

    public boolean isRetrievalLocked() {

        return false;
    }

    public boolean isEditable() {

        return !originallyEnabled;
    }

    private Result editingPermission() {

        if (originallyEnabled) {

            return failure(
                "Disable this quest before "
                    + "editing its objective."
            );
        }

        if (isRetrievalLocked()) {

            return failure(
                "Retrieval objectives are reserved "
                    + "for item requirement editing."
            );
        }

        return success();
    }

    // --------------------------------------------------
    // OBJECTIVE SELECTION
    // --------------------------------------------------

    public Objective getObjective() {

        return objective;
    }

    public boolean isCatching() {

        return objective == Objective.CATCH;
    }

    public Result setObjective(
            Objective updated) {

        Result permission =
            editingPermission();

        if (!permission.valid()) {

            return permission;
        }

        if (updated == null) {

            return failure(
                "Select a valid quest objective."
            );
        }

        if (updated == Objective.RETRIEVAL) {

            return failure(
                "Retrieval objectives will be "
                    + "edited through the Items button."
            );
        }

        // Retain temporary catching conditions
        // when switching to another objective.
        //
        // They are excluded from non-catching
        // save requests and restored if the
        // administrator switches back.

        objective = updated;

        return success();
    }

    // --------------------------------------------------
    // BATTLE SETTINGS
    // --------------------------------------------------

    public boolean isBattle() {

        return QuestObjectiveValidator
            .isBattleObjective(objective.getId());
    }

    public boolean isWildBattle() {

        return "battle_wild".equals(
            objective.getId()
        );
    }

    public boolean isTrainerBattle() {

        return "battle_trainer".equals(
            objective.getId()
        );
    }

    public boolean supportsPokemonConditions() {

        return isCatching() || isWildBattle();
    }

    public String getWinCondition() {

        return winCondition;
    }

    public Result setWinCondition(String value) {

        Result permission = editingPermission();

        if (!permission.valid()) {
            return permission;
        }

        if (!isBattle()) {
            return failure(
                "Select a battle objective first."
            );
        }

        if (!QuestObjectiveValidator
                .isValidWinCondition(value)) {

            return failure(
                "Invalid battle win condition."
            );
        }

        winCondition = value;

        return success();
    }

    public String getTrainerTarget() {

        return trainerTarget;
    }

    public Result setTrainerTarget(String value) {

        Result permission = editingPermission();

        if (!permission.valid()) {
            return permission;
        }

        if (!isTrainerBattle()) {
            return failure(
                "Select a trainer battle objective."
            );
        }

        if (value == null) {
            value = "";
        }

        // Allow temporary empty input while editing.

        if (value.length()
                > QuestObjectiveValidator
                    .MAX_TRAINER_ID_LENGTH) {

            return failure(
                "Trainer ID is too long."
            );
        }

        if (!value.isEmpty()
                && !"*".equals(value)
                && !QuestObjectiveValidator
                    .isValidTrainerId(value)) {

            return failure(
                "Invalid trainer ID."
            );
        }

        trainerTarget = value;

        return success();
    }
public String getTrainerSource() {
    return trainerSource;
}

public Result setTrainerSource(String value) {

Result permission = editingPermission();

if (!permission.valid()) {
    return permission;
}

    if (!isTrainerBattle()
            || "*".equals(trainerTarget)) {

        return failure(
            "Select a specific trainer first."
        );
    }

    if (!QuestObjectiveValidator
            .isValidTrainerSource(value)) {

        return failure("Invalid trainer source.");
    }

    trainerSource = value;

    return success();
}

public Result selectRegisteredTrainer(
        String id,
        String source) {

    Result permission = editingPermission();

    if (!permission.valid()) {
        return permission;
    }

    if (!isTrainerBattle()) {

        return failure(
            "Select a trainer battle objective."
        );
    }

    if (id == null
            || id.isBlank()
            || "*".equals(id)
            || !QuestObjectiveValidator
                .isValidTrainerId(id)) {

        return failure(
            "Invalid registered trainer ID."
        );
    }

    String normalizedSource =
        source == null
            ? ""
            : source.trim().toUpperCase(
                java.util.Locale.ROOT
            );

    if (!"RCT".equals(normalizedSource)
            && !"TBCS".equals(normalizedSource)) {

        return failure(
            "Invalid registered trainer source."
        );
    }

    if (!QuestObjectiveValidator
            .isValidTrainerSource(normalizedSource)) {

        return failure(
            "Invalid trainer source."
        );
    }

    boolean trainerChanged =
        !id.equals(trainerTarget)
            || !normalizedSource.equals(trainerSource);

    trainerTarget = id;

    trainerSource = normalizedSource;

    if (trainerChanged) {

        trainerDisplayName = "";
    }

    return success();
}

public String getSaveTrainerSource() {

    return isTrainerBattle()
            && !"*".equals(trainerTarget)
        ? trainerSource
        : "ANY";
}
    public String getTrainerDisplayName() {

        return trainerDisplayName;
    }

    public Result setTrainerDisplayName(
            String value) {

        Result permission = editingPermission();

        if (!permission.valid()) {
            return permission;
        }

        if (!isTrainerBattle()) {
            return failure(
                "Select a trainer battle objective."
            );
        }

        if (value == null) {
            value = "";
        }

        if (value.length()
                > QuestObjectiveValidator
                    .MAX_TRAINER_NAME_LENGTH
                || value.chars().anyMatch(
                    c -> Character.isISOControl(c)
                        || c == 0x00A7
                )) {

            return failure(
                "Invalid trainer display name."
            );
        }

        trainerDisplayName = value;

        return success();
    }

    public String getSaveWinCondition() {

        return isBattle()
            ? winCondition
            : "TOTAL";
    }

    public String getSaveTrainerDisplayName() {

        return isTrainerBattle()
                && !"*".equals(trainerTarget)
            ? trainerDisplayName.trim()
            : "";
    }


    // --------------------------------------------------
    // REQUIRED QUANTITY
    // --------------------------------------------------

    public String getRequiredText() {

        return requiredText;
    }

    public Result setRequiredText(
            String value) {

        Result permission =
            editingPermission();

        if (!permission.valid()) {

            return permission;
        }

        if (value == null) {

            value = "";
        }

        if (value.length() > 4
                || !value.chars().allMatch(
                    c -> c >= '0' && c <= '9'
                )) {

            return failure(
                "Required quantity must contain "
                    + "up to four digits."
            );
        }

        // An empty value is allowed temporarily
        // while editing the quantity field.

        requiredText = value;

        return success();
    }

    public int getRequired() {

        try {

            int required =
                Integer.parseInt(requiredText);

            if (required < 1
                    || required
                        > QuestObjectiveValidator
                            .MAX_REQUIRED) {

                return -1;
            }

            return required;

        } catch (NumberFormatException exception) {

            return -1;
        }
    }

    // --------------------------------------------------
    // MATCHING MODE
    // --------------------------------------------------

    public String getMatchMode() {

        return matchMode;
    }

    public Result setMatchMode(
            String updated) {

        Result permission =
            editingPermission();

        if (!permission.valid()) {

            return permission;
        }

        if (!supportsPokemonConditions()) {

            return failure(
                "Only catching and wild battle "
                    + "objectives support condition matching."
            );
        }

        if (!QuestObjectiveValidator
                .isValidMatchMode(updated)) {

            return failure(
                "Matching mode must be ANY or ALL."
            );
        }

        matchMode = updated;

        return success();
    }

    // --------------------------------------------------
    // GROUP ACCESS
    // --------------------------------------------------

    public List<ConditionGroup> getGroups() {

        return List.copyOf(groups);
    }

    public ConditionGroup getGroup(
            int index) {

        return groups.get(index);
    }

    public int getGroupCount() {

        return groups.size();
    }

    public int getTotalValues() {

        return groups.stream()
            .mapToInt(
                group -> group.values().size()
            )
            .sum();
    }

    // --------------------------------------------------
    // SELECTION CAPACITY
    // --------------------------------------------------

    public int getNewGroupCapacity() {

        if (!isEditable()
                         || !supportsPokemonConditions()
                || groups.size()
                    >= QuestObjectiveValidator
                        .MAX_GROUPS) {

            return 0;
        }

        return Math.max(
            0,
            Math.min(
                QuestObjectiveValidator
                    .MAX_VALUES_PER_GROUP,

                QuestObjectiveValidator
                    .MAX_TOTAL_VALUES
                    - getTotalValues()
            )
        );
    }

    public int getGroupCapacity(
            int index) {

        if (!isEditable()
                         || !supportsPokemonConditions()
                || index < 0
                || index >= groups.size()) {

            return 0;
        }

        int otherValues =
            getTotalValues()
                - groups.get(index)
                    .values().size();

        return Math.max(
            0,
            Math.min(
                QuestObjectiveValidator
                    .MAX_VALUES_PER_GROUP,

                QuestObjectiveValidator
                    .MAX_TOTAL_VALUES
                    - otherValues
            )
        );
    }

    public boolean canAddGroup() {

        return getNewGroupCapacity() > 0;
    }

    // --------------------------------------------------
    // CONDITION VALIDATION
    // --------------------------------------------------

    private static List<QuestCondition>
            toConditions(
                List<ConditionGroup> source) {

        List<QuestCondition> conditions =
            new ArrayList<>();

        for (ConditionGroup group : source) {

            conditions.add(
                group.toCondition()
            );
        }

        return conditions;
    }

    private Result validateGroups(
            List<ConditionGroup> candidate) {

        QuestObjectiveValidator.Result result =
            QuestObjectiveValidator
                .validateConditions(
                    matchMode,
                    toConditions(candidate)
                );

        return new Result(
            result.valid(),
            result.message()
        );
    }

    private Result conditionEditingPermission() {

        Result permission =
            editingPermission();

        if (!permission.valid()) {

            return permission;
        }

        if (!supportsPokemonConditions()) {

            return failure(
                "Only catching and wild battle "
                    + "objectives support condition groups."
            );
        }

        return success();
    }

    // --------------------------------------------------
    // ADD CONDITION GROUP
    // --------------------------------------------------

    public Result addGroup(
            ConditionKind kind,
            List<String> values) {

        Result permission =
            conditionEditingPermission();

        if (!permission.valid()) {

            return permission;
        }

        if (!canAddGroup()) {

            return failure(
                "No remaining condition capacity."
            );
        }

        ConditionGroup group;

        try {

            group = createGroup(
                kind,
                values
            );

        } catch (IllegalArgumentException exception) {

            return failure(
                exception.getMessage()
            );
        }

        List<ConditionGroup> candidate =
            new ArrayList<>(groups);

        candidate.add(group);

        Result result =
            validateGroups(candidate);

        if (!result.valid()) {

            return result;
        }

        groups.add(group);

        return success();
    }

    // --------------------------------------------------
    // REPLACE CONDITION GROUP
    // --------------------------------------------------

    public Result replaceGroup(
            int index,
            ConditionKind kind,
            List<String> values) {

        Result permission =
            conditionEditingPermission();

        if (!permission.valid()) {

            return permission;
        }

        if (index < 0
                || index >= groups.size()) {

            return failure(
                "Condition group no longer exists."
            );
        }

        ConditionGroup replacement;

        try {

            replacement =
                createGroup(
                    kind,
                    values
                );

        } catch (IllegalArgumentException exception) {

            return failure(
                exception.getMessage()
            );
        }

        List<ConditionGroup> candidate =
            new ArrayList<>(groups);

        candidate.set(
            index,
            replacement
        );

        Result result =
            validateGroups(candidate);

        if (!result.valid()) {

            return result;
        }

        groups.set(
            index,
            replacement
        );

        return success();
    }

    // --------------------------------------------------
    // REMOVE CONDITION GROUP
    // --------------------------------------------------

    public Result removeGroup(
            int index) {

        Result permission =
            conditionEditingPermission();

        if (!permission.valid()) {

            return permission;
        }

        if (index < 0
                || index >= groups.size()) {

            return failure(
                "Condition group no longer exists."
            );
        }

        groups.remove(index);

        return success();
    }

    public Result clearGroups() {

        Result permission =
            conditionEditingPermission();

        if (!permission.valid()) {

            return permission;
        }

        groups.clear();

        return success();
    }

    // --------------------------------------------------
    // UNSAVED CHANGE DETECTION
    // --------------------------------------------------


public boolean isDirty() {

    return objective != originalObjective

        || !Objects.equals(
            requiredText,
            originalRequiredText
        )

        || !Objects.equals(
            matchMode,
            originalMatchMode
        )

        || !Objects.equals(
            winCondition,
            originalWinCondition
        )

        || !Objects.equals(
            trainerTarget,
            originalTrainerTarget
        )

        || !Objects.equals(
            trainerDisplayName,
            originalTrainerDisplayName
        )

        || !Objects.equals(
            getSaveTrainerSource(),
            originalTrainerSource
        )

        || !groups.equals(
            originalGroups
        );
}

    public void reset() {

        objective = originalObjective;

        requiredText =
            originalRequiredText;

        matchMode =
            originalMatchMode;

        winCondition =
            originalWinCondition;

        trainerTarget =
            originalTrainerTarget;

        trainerDisplayName =
            originalTrainerDisplayName;
trainerSource = originalTrainerSource;
        groups.clear();

        groups.addAll(originalGroups);
    }


    // --------------------------------------------------
    // SERVER OBJECTIVE REPRESENTATION
    // --------------------------------------------------

    public String getSaveObjective() {

        if (isCatching()) {

            return groups.isEmpty()
                ? "catch_any"
                : "catch_species";
        }

        return objective.getId();
    }

    public String getSaveTarget() {

        return isTrainerBattle()
            ? trainerTarget
            : "*";
    }

    public String getSaveMatchMode() {

        return supportsPokemonConditions()
                && !groups.isEmpty()
            ? matchMode
            : "ANY";
    }

    public List<QuestCondition>
            getSaveConditions() {

        if (!supportsPokemonConditions()) {

            return new ArrayList<>();
        }

        return toConditions(groups);
    }

    // --------------------------------------------------
    // COMPLETE DRAFT VALIDATION
    // --------------------------------------------------

    public Result validate() {

        Result permission =
            editingPermission();

        if (!permission.valid()) {

            return permission;
        }

        if (objective == Objective.RETRIEVAL) return failure("Use Items to edit retrieval requirements, or select another objective.");
        int required = getRequired();

        if (required < 1) {

            return failure(
                "Required quantity must be 1-"
                    + QuestObjectiveValidator
                        .MAX_REQUIRED
                    + "."
            );
        }

        QuestObjectiveValidator.Result result =
            QuestObjectiveValidator.validate(
                getSaveObjective(),
                getSaveTarget(),
                getSaveMatchMode(),
                getSaveConditions(),
                required,
                getSaveWinCondition(),
                getSaveTrainerDisplayName(),
getSaveTrainerSource()
            );

        return new Result(
            result.valid(),
            result.message()
        );
    }

    // --------------------------------------------------
    // OBJECTIVE SAVE DATA
    // --------------------------------------------------

    private ObjectiveEdit createObjectiveEdit() {

        return new ObjectiveEdit(
            getSaveObjective(),
            getSaveTarget(),
            getSaveMatchMode(),
            getSaveConditions(),
            getRequired(),
            getSaveWinCondition(),
            getSaveTrainerDisplayName(),
getSaveTrainerSource()
        );
    }

    private AdminEditRequest createSaveRequest() {

        return new AdminEditRequest(
            "save_objective",
            questId,
            period,
            expectedRevision,
            null,
            createObjectiveEdit()
        );
    }

    // --------------------------------------------------
    // SAVE VALIDATION
    // --------------------------------------------------

    public Result validateForSave() {

        Result result = validate();

        if (!result.valid()) {

            return result;
        }

        if (!isDirty()) {

            return failure(
                "No objective changes to save."
            );
        }

        if (!QuestAdminNetworking.fitsEditPacket(
                createSaveRequest())) {

            return failure(
                "Objective settings exceed "
                    + "the network request size limit."
            );
        }

        return success();
    }

    public boolean canSave() {

        return validateForSave().valid();
    }

    public ObjectiveEdit buildObjectiveEdit() {

        Result result = validateForSave();

        if (!result.valid()) {

            throw new IllegalStateException(
                result.message()
            );
        }

        return createObjectiveEdit();
    }

    public AdminEditRequest buildSaveRequest() {

        Result result = validateForSave();

        if (!result.valid()) {

            throw new IllegalStateException(
                result.message()
            );
        }

        return createSaveRequest();
    }
}
