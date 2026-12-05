package com.cobbleverse.quests.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** A single alternative group for a Pokémon-targeted quest. Values within a group are ORed. */
public final class QuestCondition {
    /** Supported kinds: species, type. */
    public String kind = "species";
    public List<String> values = new ArrayList<>();

    public QuestCondition() {}

    public QuestCondition(String kind, List<String> values) {
        this.kind = kind == null ? "species" : kind.toLowerCase(Locale.ROOT);
        this.values = values == null ? new ArrayList<>() : new ArrayList<>(values);
    }
}
