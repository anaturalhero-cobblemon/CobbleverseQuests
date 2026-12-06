
package com.cobbleverse.quests.config;

import java.util.ArrayList;
import java.util.List;

public final class QuestDefinition {

    public String id = "new_quest";
    public String title = "New Quest";
    public String description = "Complete this challenge.";
    public String category = "daily";
public String objective = "catch_any";
public String target = "*";

// Battle objective settings.
public String winCondition = "TOTAL";
public String trainerDisplayName = "";
public String trainerSource = "ANY";

public String matchMode = "ANY";

    public List<QuestCondition> conditions =
        new ArrayList<>();

    public List<ItemRequirement> itemRequirements =
        new ArrayList<>();

    public int required = 5;
    public String period = "daily";
    public boolean enabled = true;

    public int selectionWeight = 1;

    // Event scheduling.
    // Empty start means immediately available.
    // Empty end means no expiration.
    // Dates use Pacific Time.

    public String eventStart = "";
    public String eventEnd = "";

    public List<String> rewardCommands =
        new ArrayList<>();

    public QuestDefinition() {}

    public QuestDefinition(
            String id,
            String title,
            String description,
            String category,
            String objective,
            String target,
            int required,
            String period,
            List<String> rewardCommands) {

        this.id = id;
        this.title = title;
        this.description = description;
        this.category = category;
        this.objective = objective;
        this.target = target;
        this.required = required;
        this.period = period;
        this.rewardCommands = rewardCommands;
    }
}
