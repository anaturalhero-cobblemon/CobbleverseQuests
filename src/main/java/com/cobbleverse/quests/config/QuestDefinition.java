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
    /** ANY or ALL across condition groups. Values within each group are ORed. */
    public String matchMode = "ANY";
    public List<QuestCondition> conditions = new ArrayList<>();
    /** Exact registry IDs and quantities for retrieval quests; every entry is required. */
    public List<ItemRequirement> itemRequirements = new ArrayList<>();
    public int required = 5;
    public String period = "daily";
    public boolean enabled = true;
    /** Relative chance of selection from the daily/weekly pool; 0 excludes this quest. */
    public int selectionWeight = 1;
    public List<String> rewardCommands = new ArrayList<>();

    public QuestDefinition() {}

    public QuestDefinition(String id, String title, String description, String category,
                           String objective, String target, int required, String period,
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
