
package com.cobbleverse.quests.client;

import com.cobbleverse.quests.config.QuestTrainerRegistry.TrainerEntry;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class QuestTrainerSelection {

    public static final int MAX_SEARCH_LENGTH = 96;

    public static final String ALL_SOURCES = "ALL";

    public static final List<String> SOURCE_OPTIONS =
        List.of("ALL", "RCT", "TBCS");

    private List<TrainerEntry> catalog = List.of();

    private List<TrainerEntry> filtered = List.of();

    private record SearchEntry(
        TrainerEntry entry,
        String normalizedId,
        String normalizedName
    ) {}

    private List<SearchEntry> searchIndex = List.of();

    private boolean catalogReady;

    private String search = "";

    private String sourceFilter = ALL_SOURCES;

    private TrainerEntry selected;

    public QuestTrainerSelection(
            String initialId,
            String initialSource) {

        syncCatalog();

        String id = initialId == null
            ? ""
            : initialId.trim();

        String source = normalize(initialSource);

        for (TrainerEntry entry : catalog) {

            if (entry.id().equals(id)
                    && normalize(entry.source())
                        .equals(source)) {

                selected = entry;

                break;
            }
        }
    }

    private static String normalize(String value) {

        return value == null
            ? ""
            : value.trim()
                .toLowerCase(Locale.ROOT);
    }

    // CATALOG SYNCHRONIZATION

    public boolean syncCatalog() {

        boolean ready =
            QuestTrainerClient.isReady();

        List<TrainerEntry> current =
            ready
                ? QuestTrainerClient.getCatalog()
                : List.of();

        if (catalogReady == ready
                && catalog == current) {

            return false;
        }

        catalogReady = ready;

        catalog = current;

        List<SearchEntry> index =
            new ArrayList<>(catalog.size());

        for (TrainerEntry entry : catalog) {

            index.add(new SearchEntry(
                entry,
                normalize(entry.id()),
                normalize(entry.name())
            ));
        }

        searchIndex = List.copyOf(index);

        if (ready && selected != null) {

            TrainerEntry updated = null;

            for (TrainerEntry entry : catalog) {

                if (sameTrainer(entry, selected)) {

                    updated = entry;

                    break;
                }
            }

            selected = updated;
        }

        rebuildFiltered();

        return true;
    }

    private static boolean sameTrainer(
            TrainerEntry first,
            TrainerEntry second) {

        return first != null
            && second != null
            && first.id().equals(second.id())
            && first.source().equalsIgnoreCase(
                second.source()
            );
    }

    // SEARCH

    public String getSearch() {

        return search;
    }

    public void setSearch(String value) {

        String updated =
            value == null ? "" : value;

        if (updated.length() > MAX_SEARCH_LENGTH) {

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

    // SOURCE FILTER

    public String getSourceFilter() {

        return sourceFilter;
    }

    public void setSourceFilter(String value) {

        String updated =
            value == null
                ? ALL_SOURCES
                : value.trim()
                    .toUpperCase(Locale.ROOT);

        if (!SOURCE_OPTIONS.contains(updated)) {

            updated = ALL_SOURCES;
        }

        if (sourceFilter.equals(updated)) {

            return;
        }

        sourceFilter = updated;

        rebuildFiltered();
    }

    public void cycleSource(int direction) {

        int index =
            SOURCE_OPTIONS.indexOf(sourceFilter);

        int next = Math.floorMod(
            index + direction,
            SOURCE_OPTIONS.size()
        );

        setSourceFilter(
            SOURCE_OPTIONS.get(next)
        );
    }

    public void clearFilters() {

        search = "";

        sourceFilter = ALL_SOURCES;

        rebuildFiltered();
    }

    // FILTERED CATALOG

    private void rebuildFiltered() {

        if (!catalogReady) {

            filtered = List.of();

            return;
        }

        String query = normalize(search);

        // Reuse the immutable catalog when
        // no search or source filter is applied.

        if (query.isEmpty()
                && ALL_SOURCES.equals(sourceFilter)) {

            filtered = catalog;

            return;
        }

        List<TrainerEntry> matches =
            new ArrayList<>();

        for (SearchEntry indexed : searchIndex) {

            TrainerEntry entry = indexed.entry();

            if (!ALL_SOURCES.equals(sourceFilter)
                    && !sourceFilter.equalsIgnoreCase(
                        entry.source()
                    )) {

                continue;
            }

            if (!query.isEmpty()
                    && !indexed.normalizedId()
                        .contains(query)
                    && !indexed.normalizedName()
                        .contains(query)) {

                continue;
            }

            matches.add(entry);
        }

        filtered = List.copyOf(matches);
    }

    // CATALOG ACCESS

    public boolean isCatalogReady() {

        return catalogReady;
    }

    public int getCatalogSize() {

        return catalog.size();
    }

    public List<TrainerEntry> getFiltered() {

        return filtered;
    }

    public int getFilteredCount() {

        return filtered.size();
    }

    // SINGLE TRAINER SELECTION

    public TrainerEntry getSelected() {

        return selected;
    }

    public boolean isSelected(TrainerEntry entry) {

        return sameTrainer(entry, selected);
    }

    public boolean select(TrainerEntry entry) {

        if (!catalogReady
                || !QuestTrainerClient.isReady()
                || catalog
                    != QuestTrainerClient.getCatalog()
                || entry == null
                || !catalog.contains(entry)) {

            return false;
        }

        selected = entry;

        return true;
    }

    public void clearSelection() {

        selected = null;
    }

    // CONFIRMATION

    public boolean canConfirm() {

        return catalogReady
            && QuestTrainerClient.isReady()
            && catalog
                == QuestTrainerClient.getCatalog()
            && selected != null;
    }

    public String getConfirmationMessage() {

        if (!catalogReady
                || !QuestTrainerClient.isReady()) {

            return "Trainer catalog is not ready.";
        }

        if (selected == null) {

            return "Select a trainer.";
        }

        if (!canConfirm()) {

            return "Trainer catalog has changed.";
        }

        return "Selected: " + selected.id();
    }

    public TrainerEntry confirmSelection() {

        if (!canConfirm()) {

            throw new IllegalStateException(
                getConfirmationMessage()
            );
        }

        return selected;
    }
}
