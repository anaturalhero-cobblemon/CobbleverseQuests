package com.cobbleverse.quests.config;

/** Exact item-ID requirement for a retrieval quest. Names, lore and enchantments are ignored. */
public final class ItemRequirement {
    public String itemId = "minecraft:stone";
    public int amount = 1;

    public ItemRequirement() {}

    public ItemRequirement(String itemId, int amount) {
        this.itemId = itemId == null ? "" : itemId.toLowerCase();
        this.amount = Math.max(1, amount);
    }
}
