
package com.cobbleverse.quests.client;

import com.cobbleverse.quests.config.QuestObjectiveValidator;
import com.cobbleverse.quests.config.QuestSpeciesRegistry.SpeciesEntry;

import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Search and selection state for the
 * administrative Pokemon species selector.
 *
 * This class manages a temporary selection draft.
 * It does not modify quest definitions or send
 * administrative mutation packets.
 */
public final class QuestSpeciesSelection {

    public static final String ALL_TYPES = "*";

    public static final int MAX_SEARCH_LENGTH = 96;

    // --------------------------------------------------
    // SELECTION RESULTS
    // --------------------------------------------------

    public enum ToggleResult {

        ADDED,
        REMOVED,
        LIMIT_REACHED,
        UNAVAILABLE
    }

    // --------------------------------------------------
    // SELECTION STATE
    // --------------------------------------------------

    private final int selectionLimit;

    private final Set<String> selected =
        new LinkedHashSet<>();

    private final Map<String, SpeciesEntry> catalogById =
        new LinkedHashMap<>();

    private List<SpeciesEntry> catalog =
        List.of();

    private List<SpeciesEntry> filtered =
        List.of();

    private record SearchEntry(
        SpeciesEntry entry,
        String normalizedId,
        String normalizedName,
        String primaryType,
        String secondaryType
    ) {}

    private List<SearchEntry> searchIndex =
        List.of();

    private String search = "";

    private String typeFilter = ALL_TYPES;

    private boolean catalogReady = false;

    // --------------------------------------------------
    // CONSTRUCTOR
    // --------------------------------------------------

    /**
     * Create an independent selection draft.
     *
     * Existing valid identifiers are preserved
     * even if they are absent from the catalog.
     *
     * The administrator can remove unavailable
     * species before confirming the selection.
     */
    public QuestSpeciesSelection(
            List<String> initialSelection,
            int selectionLimit) {

        if (selectionLimit < 1
                || selectionLimit
                    > QuestObjectiveValidator
                        .MAX_VALUES_PER_GROUP) {

            throw new IllegalArgumentException(
                "Invalid species selection limit."
            );
        }

        this.selectionLimit =
            selectionLimit;

        if (initialSelection != null) {

            for (String value :
                    initialSelection) {

                String id =
                    normalizeId(value);

                if (id.isEmpty()) {

                    throw new IllegalArgumentException(
                        "Invalid initial species identifier."
                    );
                }

                selected.add(id);
            }
        }

        // Do not silently truncate an existing
        // selection if it exceeds the current limit.
        // Confirmation remains blocked until
        // the administrator removes excess entries.

        syncCatalog();
    }

    // --------------------------------------------------
    // NORMALIZATION
    // --------------------------------------------------

    private static String normalizeText(
            String value) {

        return value == null
            ? ""
            : value.trim()
                .toLowerCase(Locale.ROOT);
    }

    private static String normalizeId(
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
    // CATALOG SYNCHRONIZATION
    // --------------------------------------------------

    /**
     * Synchronize with the current completed
     * server catalog.
     *
     * Returns true if the catalog state changed.
     * Selected identifiers remain independent
     * of catalog refreshes.
     */
    public boolean syncCatalog() {

        boolean ready =
            QuestSpeciesClient.isReady();

        List<SpeciesEntry> current =
            ready
                ? QuestSpeciesClient.getCatalog()
                : List.of();

        // QuestSpeciesClient publishes immutable
        // catalog snapshots. Reference comparison
        // avoids rebuilding the search results
        // on every client tick.

        if (catalogReady == ready
                && catalog == current) {

            return false;
        }

        catalogReady = ready;

        catalog = current;

        catalogById.clear();

        catalogById.clear();

        List<SearchEntry> index =
            new ArrayList<>(catalog.size());

        for (SpeciesEntry entry : catalog) {

            catalogById.put(
                entry.id(),
                entry
            );

            index.add(new SearchEntry(
                entry,
                normalizeText(entry.id()),
                normalizeText(entry.name()),
                normalizeText(entry.primaryType()),
                normalizeText(entry.secondaryType())
            ));
        }

        searchIndex = List.copyOf(index);

        rebuildFiltered();

        return true;
    }

    // --------------------------------------------------
    // SEARCH
    // --------------------------------------------------

    public String getSearch() {

        return search;
    }

    public void setSearch(
            String value) {

        String updated =
            value == null
                ? ""
                : value;

        if (updated.length()
                > MAX_SEARCH_LENGTH) {

            updated = updated.substring(
                0,
                MAX_SEARCH_LENGTH
            );
        }

        if (search.equals(updated)) {

            return;
        }

        search = updated;

        rebuildFiltered();
    }

    // --------------------------------------------------
    // TYPE FILTER
    // --------------------------------------------------

    public String getTypeFilter() {

        return typeFilter;
    }

    public void setTypeFilter(
            String value) {

        String updated =
            normalizeText(value);

        if (!ALL_TYPES.equals(updated)
                && !QuestObjectiveValidator
                    .isValidType(updated)) {

            updated = ALL_TYPES;
        }

        if (typeFilter.equals(updated)) {

            return;
        }

        typeFilter = updated;

        rebuildFiltered();
    }

    public void clearFilters() {

        search = "";

        typeFilter = ALL_TYPES;

        rebuildFiltered();
    }

    // --------------------------------------------------
    // FILTERED SPECIES
    // --------------------------------------------------

    private void rebuildFiltered() {

        if (!catalogReady) {

            filtered = List.of();

            return;
        }

        String query =
            normalizeText(search);

        // Reuse the immutable catalog when
        // no search or type filter is applied.

        if (query.isEmpty()
                && ALL_TYPES.equals(typeFilter)) {

            filtered = catalog;

            return;
        }

        List<SpeciesEntry> matches =
            new ArrayList<>();

        for (SearchEntry indexed : searchIndex) {

            if (!ALL_TYPES.equals(typeFilter)
                    && !typeFilter.equals(
                        indexed.primaryType())
                    && !typeFilter.equals(
                        indexed.secondaryType())) {

                continue;
            }

            if (!query.isEmpty()
                    && !indexed.normalizedName()
                        .contains(query)
                    && !indexed.normalizedId()
                        .contains(query)) {

                continue;
            }

            matches.add(indexed.entry());
        }

        // Preserve the server's alphabetical
        // species ordering.

        filtered = List.copyOf(matches);
    }

    private boolean matchesType(
            SpeciesEntry entry) {

        if (ALL_TYPES.equals(typeFilter)) {

            return true;
        }

        return typeFilter.equals(
                normalizeText(
                    entry.primaryType()
                )
            )
            || typeFilter.equals(
                normalizeText(
                    entry.secondaryType()
                )
            );
    }

    private boolean matchesSearch(
            SpeciesEntry entry,
            String query) {

        if (query.isEmpty()) {

            return true;
        }

        String name =
            normalizeText(entry.name());

        String id =
            normalizeText(entry.id());

        return name.contains(query)
            || id.contains(query);
    }

    // --------------------------------------------------
    // CATALOG ACCESS
    // --------------------------------------------------

    public boolean isCatalogReady() {

        return catalogReady;
    }

    public int getCatalogSize() {

        return catalog.size();
    }

    public List<SpeciesEntry> getFiltered() {

        return filtered;
    }

    public int getFilteredCount() {

        return filtered.size();
    }

    public SpeciesEntry getSpecies(
            String value) {

        String id =
            normalizeId(value);

        return catalogById.get(id);
    }

    public String getDisplayName(
            String value) {

        String id =
            normalizeId(value);

        SpeciesEntry entry =
            catalogById.get(id);

        if (entry != null) {

            return entry.name();
        }

        // Preserve the identifier when an existing
        // species is unavailable or not loaded.

        return id.isEmpty()
            ? ""
            : id;
    }

    // --------------------------------------------------
    // SELECTION ACCESS
    // --------------------------------------------------

    public int getSelectionLimit() {

        return selectionLimit;
    }

    public int getSelectedCount() {

        return selected.size();
    }

    public List<String> getSelectedIds() {

        return List.copyOf(selected);
    }

    public boolean isSelected(
            String value) {

        String id =
            normalizeId(value);

        return selected.contains(id);
    }

    public boolean isAtLimit() {

        return selected.size()
            >= selectionLimit;
    }

    // --------------------------------------------------
    // TOGGLE SELECTION
    // --------------------------------------------------

    public ToggleResult toggle(
            String value) {

        String id =
            normalizeId(value);

        if (id.isEmpty()) {

            return ToggleResult.UNAVAILABLE;
        }

        // Existing selections can always
        // be removed, even during loading.

        if (selected.remove(id)) {

            return ToggleResult.REMOVED;
        }

        if (!catalogReady
                || !QuestSpeciesClient.isReady()
                || catalog
                    != QuestSpeciesClient.getCatalog()
                || !catalogById.containsKey(id)) {

            return ToggleResult.UNAVAILABLE;
        }

        if (isAtLimit()) {

            return ToggleResult.LIMIT_REACHED;
        }

        selected.add(id);

        return ToggleResult.ADDED;
    }

    // --------------------------------------------------
    // REMOVE SELECTIONS
    // --------------------------------------------------

    public boolean remove(
            String value) {

        String id =
            normalizeId(value);

        return selected.remove(id);
    }

    public void clearSelection() {

        selected.clear();
    }

    // --------------------------------------------------
    // UNAVAILABLE SPECIES
    // --------------------------------------------------

    /**
     * Identify selected species that no longer
     * exist in the completed server catalog.
     *
     * Do not classify species as unavailable
     * while the catalog is still loading.
     */
    public List<String> getUnavailableIds() {

        if (!catalogReady
                || !QuestSpeciesClient.isReady()
                || catalog
                    != QuestSpeciesClient.getCatalog()) {

            return List.of();
        }

        List<String> unavailable =
            new ArrayList<>();

        for (String id : selected) {

            if (!catalogById.containsKey(id)) {

                unavailable.add(id);
            }
        }

        return List.copyOf(unavailable);
    }

    // --------------------------------------------------
    // CONFIRMATION VALIDATION
    // --------------------------------------------------

    public boolean canConfirm() {

        if (!catalogReady
                || !QuestSpeciesClient.isReady()
                || catalog
                    != QuestSpeciesClient.getCatalog()) {

            return false;
        }

        if (selected.isEmpty()
                || selected.size()
                    > selectionLimit) {

            return false;
        }

        return getUnavailableIds().isEmpty();
    }

    public String getConfirmationMessage() {

        if (!catalogReady
                || !QuestSpeciesClient.isReady()
                || catalog
                    != QuestSpeciesClient.getCatalog()) {

            return "Pokemon catalog is not ready.";
        }

        if (selected.isEmpty()) {

            return "Select at least one Pokemon.";
        }

        if (selected.size()
                > selectionLimit) {

            return "Select no more than "
                + selectionLimit
                + " Pokemon.";
        }

        if (!getUnavailableIds().isEmpty()) {

            return "Remove unavailable Pokemon "
                + "before confirming.";
        }

        return selected.size()
            + "/"
            + selectionLimit
            + " Pokemon selected.";
    }

    /**
     * Return an independent, validated selection.
     *
     * The graphical selector must call this only
     * when confirmation is available.
     */
    public List<String> confirmSelection() {

        if (!canConfirm()) {

            throw new IllegalStateException(
                getConfirmationMessage()
            );
        }

        return List.copyOf(selected);
    }
}
