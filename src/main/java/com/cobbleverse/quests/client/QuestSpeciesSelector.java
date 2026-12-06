
package com.cobbleverse.quests.client;

import com.cobbleverse.quests.config.QuestObjectiveValidator;
import com.cobbleverse.quests.config.QuestSpeciesRegistry.SpeciesEntry;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;

public final class QuestSpeciesSelector extends Screen {

    private static final int W = 460;
    private static final int H = 350;

    // FireRed colors.

    private static final int INK = 0xFF403D45;
    private static final int CREAM = 0xFFFFF8DC;
    private static final int RED = 0xFFE55A39;
    private static final int DARK_RED = 0xFFB84532;
    private static final int GOLD = 0xFFF7DC89;
    private static final int BLUE = 0xFF527C91;
    private static final int LIGHT_BLUE = 0xFFA6C8D6;
    private static final int GREEN = 0xFF70C35C;
    private static final int WHITE = 0xFFFFFDF1;
    private static final int DISABLED = 0xFFD5D8D4;
    private static final int MUTED = 0xFF777777;

    // Search and filter controls.

    private static final int SEARCH_X = 16;
    private static final int SEARCH_Y = 77;
    private static final int SEARCH_W = 272;
    private static final int SEARCH_H = 20;

    private static final int FILTER_X = 300;
    private static final int FILTER_Y = 77;
    private static final int FILTER_W = 144;
    private static final int FILTER_H = 20;

    // Available and selected species panels.

    private static final int LIST_X = 16;
    private static final int LIST_Y = 122;
    private static final int LIST_W = 272;

    private static final int SELECTED_X = 300;
    private static final int SELECTED_Y = 122;
    private static final int SELECTED_W = 144;

    private static final int ROW_HEIGHT = 24;
    private static final int VISIBLE_ROWS = 7;
    private static final int LIST_H =
        ROW_HEIGHT * VISIBLE_ROWS;

    // Footer controls.

    private static final int BUTTON_Y = 311;
    private static final int BUTTON_H = 22;

    private static final int CLEAR_X = 16;
    private static final int CLEAR_W = 74;

    private static final int REFRESH_X = 98;
    private static final int REFRESH_W = 86;

    private static final int CANCEL_X = 252;
    private static final int CANCEL_W = 88;

    private static final int CONFIRM_X = 348;
    private static final int CONFIRM_W = 96;

    private static final List<String> FILTER_OPTIONS =
        createFilterOptions();

    private final Screen parent;

    private final Consumer<List<String>>
        confirmationListener;

    private final QuestSpeciesSelection selection;

    private TextFieldWidget searchField;

    private float scale = 1.0f;
    private float offsetX;
    private float offsetY;

    private int speciesScroll;
    private int selectedScroll;

    private String actionMessage = "";
    private boolean actionError;

    private boolean finished;
    private boolean initialized;

    // A deferred initial request is allowed
    // when the catalog cooldown is still active.

    private boolean pendingInitialRequest;

    private QuestSpeciesClient.Status lastCatalogStatus;

    // --------------------------------------------------
    // CONSTRUCTOR
    // --------------------------------------------------

    public QuestSpeciesSelector(
            Screen parent,
            List<String> initialSelection,
            int selectionLimit,
            Consumer<List<String>> confirmationListener) {

        super(Text.literal("Select Pokemon"));

        this.parent = Objects.requireNonNull(parent);

        this.confirmationListener =
            Objects.requireNonNull(confirmationListener);

        this.selection = new QuestSpeciesSelection(
            initialSelection,
            selectionLimit
        );

        this.lastCatalogStatus =
            QuestSpeciesClient.getStatus();
    }

    // --------------------------------------------------
    // INITIALIZATION
    // --------------------------------------------------

    @Override
    protected void init() {

        calculateScale();

        if (!initialized) {

            initialized = true;

            initializeCatalog();
        }

        selection.syncCatalog();

        searchField = new TextFieldWidget(
            textRenderer,
            screenX(SEARCH_X + 4),
            screenY(SEARCH_Y + 2),
            Math.max(
                1,
                Math.round((SEARCH_W - 8) * scale)
            ),
            Math.max(
                10,
                Math.round((SEARCH_H - 4) * scale)
            ),
            Text.literal("Search Pokemon")
        );

        searchField.setMaxLength(
            QuestSpeciesSelection.MAX_SEARCH_LENGTH
        );

        searchField.setDrawsBackground(false);
        searchField.setEditableColor(INK);

        searchField.setText(selection.getSearch());

        searchField.setChangedListener(value -> {

            selection.setSearch(value);

            speciesScroll = 0;

            clearActionMessage();
        });

        addDrawableChild(searchField);

        setInitialFocus(searchField);

        clampScroll();
    }

    private void initializeCatalog() {

        QuestSpeciesClient.Status status =
            QuestSpeciesClient.getStatus();

        if (status == QuestSpeciesClient.Status.READY
                || status == QuestSpeciesClient.Status.LOADING
                || status == QuestSpeciesClient.Status.UNSUPPORTED) {

            return;
        }

        QuestSpeciesClient.ensureCatalog();

        status = QuestSpeciesClient.getStatus();

        // If the request was prevented by a cooldown,
        // allow one deferred request when available.

        pendingInitialRequest =
            status == QuestSpeciesClient.Status.IDLE
                || status == QuestSpeciesClient.Status.ERROR;
    }

    // --------------------------------------------------
    // CLIENT TICK
    // --------------------------------------------------

    @Override
    public void tick() {

        super.tick();

        if (finished) {

            return;
        }

        if (pendingInitialRequest) {

            QuestSpeciesClient.Status status =
                QuestSpeciesClient.getStatus();

            if (status == QuestSpeciesClient.Status.READY
                    || status == QuestSpeciesClient.Status.LOADING
                    || status == QuestSpeciesClient.Status.UNSUPPORTED) {

                pendingInitialRequest = false;

            } else if (QuestSpeciesClient.canRequest()) {

                pendingInitialRequest = false;

                QuestSpeciesClient.ensureCatalog();
            }
        }

        boolean catalogChanged =
            selection.syncCatalog();

        QuestSpeciesClient.Status currentStatus =
            QuestSpeciesClient.getStatus();

        if (catalogChanged) {

            speciesScroll = 0;

            clampScroll();

            clearActionMessage();
        }

        if (currentStatus != lastCatalogStatus) {

            lastCatalogStatus = currentStatus;

            clearActionMessage();
        }
    }

    // --------------------------------------------------
    // SCREEN SCALING
    // --------------------------------------------------

    private void calculateScale() {

        float idealScale = Math.min(
            width * 0.90f / W,
            height * 0.90f / H
        );

        double pixelRatio =
            client == null
                ? 1.0
                : client.getWindow().getScaleFactor();

        double pixelScale =
            idealScale * pixelRatio;

        if (pixelScale >= 2.0) {

            scale = (float)(
                Math.floor(pixelScale) / pixelRatio
            );

        } else {

            scale = idealScale;
        }

        scale = Math.max(0.01f, scale);

        offsetX = (width - W * scale) / 2.0f;
        offsetY = (height - H * scale) / 2.0f;

        offsetX = (float)(
            Math.round(offsetX * pixelRatio)
                / pixelRatio
        );

        offsetY = (float)(
            Math.round(offsetY * pixelRatio)
                / pixelRatio
        );
    }

    private int screenX(int x) {

        return Math.round(offsetX + x * scale);
    }

    private int screenY(int y) {

        return Math.round(offsetY + y * scale);
    }

    private double localX(double x) {

        return (x - offsetX) / scale;
    }

    private double localY(double y) {

        return (y - offsetY) / scale;
    }

    private boolean inside(
            double mx,
            double my,
            int x,
            int y,
            int w,
            int h) {

        return mx >= x
            && mx < x + w
            && my >= y
            && my < y + h;
    }

    // --------------------------------------------------
    // SCROLLING
    // --------------------------------------------------

    private int maxSpeciesScroll() {

        return Math.max(
            0,
            selection.getFilteredCount() - VISIBLE_ROWS
        );
    }

    private int maxSelectedScroll() {

        return Math.max(
            0,
            selection.getSelectedCount() - VISIBLE_ROWS
        );
    }

    private void clampScroll() {

        speciesScroll = Math.max(
            0,
            Math.min(speciesScroll, maxSpeciesScroll())
        );

        selectedScroll = Math.max(
            0,
            Math.min(selectedScroll, maxSelectedScroll())
        );
    }

    // --------------------------------------------------
    // TYPE FILTER
    // --------------------------------------------------

    private static List<String> createFilterOptions() {

        List<String> options = new ArrayList<>();

        options.add(QuestSpeciesSelection.ALL_TYPES);

        options.addAll(
            QuestObjectiveValidator.POKEMON_TYPES
        );

        return List.copyOf(options);
    }

    private String typeLabel(String type) {

        if (QuestSpeciesSelection.ALL_TYPES.equals(type)) {

            return "All Types";
        }

        if (type == null || type.isBlank()) {

            return "";
        }

        return type.substring(0, 1)
                .toUpperCase(Locale.ROOT)
            + type.substring(1)
                .toLowerCase(Locale.ROOT);
    }

    private void cycleType(int direction) {

        int index = FILTER_OPTIONS.indexOf(
            selection.getTypeFilter()
        );

        if (index < 0) {

            index = 0;
        }

        int next = Math.floorMod(
            index + direction,
            FILTER_OPTIONS.size()
        );

        selection.setTypeFilter(
            FILTER_OPTIONS.get(next)
        );

        speciesScroll = 0;

        clearActionMessage();
    }

    // --------------------------------------------------
    // ACTION STATUS
    // --------------------------------------------------

    private void clearActionMessage() {

        actionMessage = "";

        actionError = false;
    }

    private void showError(String message) {

        actionMessage = message;

        actionError = true;
    }

    private void clearSearchFocus() {

        setFocused(null);

        if (searchField != null) {

            searchField.setFocused(false);
        }
    }

    // --------------------------------------------------
    // DRAWING HELPERS
    // --------------------------------------------------

    private void drawText(
            DrawContext context,
            String value,
            int x,
            int y,
            int color) {

        context.drawText(
            textRenderer,
            value,
            x,
            y,
            color,
            false
        );
    }

    private void drawCentered(
            DrawContext context,
            String value,
            int centerX,
            int y,
            int color) {

        drawText(
            context,
            value,
            centerX - textRenderer.getWidth(value) / 2,
            y,
            color
        );
    }

    private String fitText(
            String value,
            int maxWidth) {

        if (value == null) {

            return "";
        }

        if (textRenderer.getWidth(value) <= maxWidth) {

            return value;
        }

        return textRenderer.trimToWidth(
            value,
            Math.max(
                0,
                maxWidth - textRenderer.getWidth("...")
            )
        ) + "...";
    }

    private void drawPanel(
            DrawContext context,
            int x,
            int y,
            int w,
            int h,
            int border,
            int background) {

        context.fill(
            x, y,
            x + w, y + h,
            border
        );

        context.fill(
            x + 2, y + 2,
            x + w - 2, y + h - 2,
            background
        );
    }

    private void drawButton(
            DrawContext context,
            String label,
            int x,
            int y,
            int w,
            int h,
            boolean enabled,
            double mx,
            double my) {

        boolean hovered = enabled
            && inside(mx, my, x, y, w, h);

        int background =
            !enabled
                ? DISABLED
                : hovered
                    ? GOLD
                    : LIGHT_BLUE;

        drawPanel(
            context,
            x, y, w, h,
            INK,
            background
        );

        drawCentered(
            context,
            label,
            x + w / 2,
            y + (h - 8) / 2,
            enabled ? INK : MUTED
        );
    }

    private void drawScrollbar(
            DrawContext context,
            int x,
            int y,
            int height,
            int count,
            int scroll) {

        context.fill(
            x, y,
            x + 5, y + height,
            DISABLED
        );

        if (count <= VISIBLE_ROWS) {

            return;
        }

        int thumbHeight = Math.max(
            10,
            height * VISIBLE_ROWS / count
        );

        int maximum = count - VISIBLE_ROWS;

        int thumbY = y
            + (height - thumbHeight) * scroll / maximum;

        context.fill(
            x, thumbY,
            x + 5, thumbY + thumbHeight,
            BLUE
        );
    }

    // --------------------------------------------------
    // MAIN RENDER
    // --------------------------------------------------

    @Override
    public void render(
            DrawContext context,
            int mouseX,
            int mouseY,
            float delta) {

        double mx = localX(mouseX);
        double my = localY(mouseY);

        context.getMatrices().push();

        context.getMatrices().translate(
            offsetX, offsetY, 0
        );

        context.getMatrices().scale(
            scale, scale, 1.0f
        );

        drawPanel(
            context,
            0, 0, W, H,
            INK,
            CREAM
        );

        renderHeader(context);

        renderCatalogStatus(context);

        renderSearchControls(context, mx, my);

        renderSpeciesList(context, mx, my);

        renderSelectedList(context, mx, my);

        renderActions(context, mx, my);

        context.getMatrices().pop();

        if (searchField != null && searchField.visible) {
            searchField.render(
                context,
                mouseX,
                mouseY,
                delta
            );
        }
    }

    // --------------------------------------------------
    // HEADER
    // --------------------------------------------------

    private void renderHeader(DrawContext context) {

        context.fill(
            4, 4,
            W - 4, 42,
            DARK_RED
        );

        context.fill(
            6, 6,
            W - 6, 39,
            RED
        );

        drawCentered(
            context,
            "SELECT POKEMON",
            W / 2,
            12,
            WHITE
        );

        drawCentered(
            context,
            "QUEST ADMINISTRATION",
            W / 2,
            26,
            GOLD
        );
    }

    // --------------------------------------------------
    // CATALOG STATUS
    // --------------------------------------------------

    private void renderCatalogStatus(
            DrawContext context) {

        QuestSpeciesClient.Status status =
            QuestSpeciesClient.getStatus();

        int color = switch (status) {

            case READY -> BLUE;

            case ERROR, UNSUPPORTED -> DARK_RED;

            default -> MUTED;
        };

        String message =
            pendingInitialRequest
                ? "Waiting to request Pokemon catalog..."
                : QuestSpeciesClient.getCatalogSummary();

        drawText(
            context,
            fitText(message, W - 32),
            16,
            49,
            color
        );
    }

    // --------------------------------------------------
    // SEARCH AND FILTER CONTROLS
    // --------------------------------------------------

    private void renderSearchControls(
            DrawContext context,
            double mx,
            double my) {

        drawText(
            context,
            "SEARCH POKEMON",
            SEARCH_X,
            65,
            INK
        );

        drawText(
            context,
            "TYPE FILTER",
            FILTER_X,
            65,
            INK
        );

        drawPanel(
            context,
            SEARCH_X,
            SEARCH_Y,
            SEARCH_W,
            SEARCH_H,
            BLUE,
            WHITE
        );

        drawPanel(
            context,
            FILTER_X,
            FILTER_Y,
            FILTER_W,
            FILTER_H,
            BLUE,
            WHITE
        );

        drawButton(
            context,
            "<",
            FILTER_X,
            FILTER_Y,
            20,
            FILTER_H,
            true,
            mx,
            my
        );

        drawButton(
            context,
            ">",
            FILTER_X + FILTER_W - 20,
            FILTER_Y,
            20,
            FILTER_H,
            true,
            mx,
            my
        );

        drawCentered(
            context,
            typeLabel(selection.getTypeFilter()),
            FILTER_X + FILTER_W / 2,
            FILTER_Y + 6,
            INK
        );
    }

    // --------------------------------------------------
    // AVAILABLE SPECIES
    // --------------------------------------------------

    private void renderSpeciesList(
            DrawContext context,
            double mx,
            double my) {

        context.fill(
            LIST_X, 106,
            LIST_X + LIST_W, 120,
            BLUE
        );

        drawText(
            context,
            "AVAILABLE (" + selection.getFilteredCount() + ")",
            LIST_X + 4,
            109,
            WHITE
        );

        drawPanel(
            context,
            LIST_X,
            LIST_Y,
            LIST_W,
            LIST_H,
            BLUE,
            WHITE
        );

        List<SpeciesEntry> entries =
            selection.getFiltered();

        if (entries.isEmpty()) {

            String message = switch (
                    QuestSpeciesClient.getStatus()) {

                case READY -> "No matching Pokemon.";

                case LOADING -> "Loading Pokemon catalog...";

                case ERROR -> "Catalog failed. Select Retry.";

                case UNSUPPORTED -> "Catalog not supported.";

                case IDLE -> "Waiting for Pokemon catalog.";
            };

            drawCentered(
                context,
                message,
                LIST_X + LIST_W / 2,
                LIST_Y + 18,
                MUTED
            );

            return;
        }

        for (int row = 0; row < VISIBLE_ROWS; row++) {

            int index = speciesScroll + row;

            if (index >= entries.size()) {

                break;
            }

            SpeciesEntry entry = entries.get(index);

            int y = LIST_Y + row * ROW_HEIGHT;

            boolean chosen =
                selection.isSelected(entry.id());

            boolean hovered = inside(
                mx, my,
                LIST_X + 2,
                y,
                LIST_W - 9,
                ROW_HEIGHT
            );

            int background =
                chosen
                    ? GOLD
                    : hovered
                        ? LIGHT_BLUE
                        : WHITE;

            context.fill(
                LIST_X + 2,
                y + 2,
                LIST_X + LIST_W - 8,
                Math.min(
                    y + ROW_HEIGHT - 1,
                    LIST_Y + LIST_H - 2
                ),
                background
            );

            drawPanel(
                context,
                LIST_X + 6,
                y + 7,
                10,
                10,
                INK,
                chosen ? GREEN : WHITE
            );

            if (chosen) {

                drawText(
                    context,
                    "+",
                    LIST_X + 8,
                    y + 8,
                    INK
                );
            }

            drawText(
                context,
                fitText(entry.name(), LIST_W - 34),
                LIST_X + 22,
                y + 3,
                INK
            );

            String types = typeLabel(entry.primaryType());

            if (entry.secondaryType() != null
                    && !entry.secondaryType().isEmpty()) {

                types += " / "
                    + typeLabel(entry.secondaryType());
            }

            drawText(
                context,
                fitText(
                    entry.id() + " | " + types,
                    LIST_W - 34
                ),
                LIST_X + 22,
                y + 13,
                BLUE
            );
        }

        drawScrollbar(
            context,
            LIST_X + LIST_W - 7,
            LIST_Y + 2,
            LIST_H - 4,
            entries.size(),
            speciesScroll
        );
    }

    // --------------------------------------------------
    // SELECTED SPECIES
    // --------------------------------------------------

    private void renderSelectedList(
            DrawContext context,
            double mx,
            double my) {

        context.fill(
            SELECTED_X, 106,
            SELECTED_X + SELECTED_W, 120,
            BLUE
        );

        drawText(
            context,
            "SELECTED "
                + selection.getSelectedCount()
                + "/"
                + selection.getSelectionLimit(),
            SELECTED_X + 4,
            109,
            WHITE
        );

        drawPanel(
            context,
            SELECTED_X,
            SELECTED_Y,
            SELECTED_W,
            LIST_H,
            BLUE,
            WHITE
        );

        List<String> selected =
            selection.getSelectedIds();

        List<String> unavailable =
            selection.getUnavailableIds();

        if (selected.isEmpty()) {

            drawCentered(
                context,
                "No selections.",
                SELECTED_X + SELECTED_W / 2,
                SELECTED_Y + 18,
                MUTED
            );

            return;
        }

        for (int row = 0; row < VISIBLE_ROWS; row++) {

            int index = selectedScroll + row;

            if (index >= selected.size()) {

                break;
            }

            String id = selected.get(index);

            int y = SELECTED_Y + row * ROW_HEIGHT;

            boolean missing = unavailable.contains(id);

            boolean hovered = inside(
                mx, my,
                SELECTED_X + 2,
                y,
                SELECTED_W - 9,
                ROW_HEIGHT
            );

            context.fill(
                SELECTED_X + 2,
                y + 2,
                SELECTED_X + SELECTED_W - 8,
                Math.min(
                    y + ROW_HEIGHT - 1,
                    SELECTED_Y + LIST_H - 2
                ),
                hovered ? GOLD : WHITE
            );

            drawText(
                context,
                fitText(
                    selection.getDisplayName(id),
                    SELECTED_W - 32
                ),
                SELECTED_X + 5,
                y + 3,
                missing ? DARK_RED : INK
            );

            drawText(
                context,
                missing
                    ? "Unavailable"
                    : fitText(id, SELECTED_W - 18),
                SELECTED_X + 5,
                y + 13,
                missing ? DARK_RED : BLUE
            );

            drawText(
                context,
                "X",
                SELECTED_X + SELECTED_W - 20,
                y + 3,
                DARK_RED
            );
        }

        drawScrollbar(
            context,
            SELECTED_X + SELECTED_W - 7,
            SELECTED_Y + 2,
            LIST_H - 4,
            selected.size(),
            selectedScroll
        );
    }

    // --------------------------------------------------
    // FOOTER
    // --------------------------------------------------

    private void renderActions(
            DrawContext context,
            double mx,
            double my) {

        String message = actionMessage.isEmpty()
            ? selection.getConfirmationMessage()
            : actionMessage;

        int messageColor = actionMessage.isEmpty()
            ? selection.canConfirm() ? BLUE : MUTED
            : actionError ? DARK_RED : BLUE;

        drawText(
            context,
            fitText(message, W - 32),
            16,
            297,
            messageColor
        );

        drawButton(
            context,
            "CLEAR",
            CLEAR_X,
            BUTTON_Y,
            CLEAR_W,
            BUTTON_H,
            selection.getSelectedCount() > 0,
            mx,
            my
        );

        drawButton(
            context,
            QuestSpeciesClient.getStatus()
                == QuestSpeciesClient.Status.ERROR
                    ? "RETRY"
                    : "REFRESH",
            REFRESH_X,
            BUTTON_Y,
            REFRESH_W,
            BUTTON_H,
            QuestSpeciesClient.canRequest(),
            mx,
            my
        );

        drawButton(
            context,
            "CANCEL",
            CANCEL_X,
            BUTTON_Y,
            CANCEL_W,
            BUTTON_H,
            true,
            mx,
            my
        );

        drawButton(
            context,
            "CONFIRM",
            CONFIRM_X,
            BUTTON_Y,
            CONFIRM_W,
            BUTTON_H,
            selection.canConfirm(),
            mx,
            my
        );
    }

    // --------------------------------------------------
    // SELECTION ACTIONS
    // --------------------------------------------------

    private void toggleSpecies(String id) {

        QuestSpeciesSelection.ToggleResult result =
            selection.toggle(id);

        switch (result) {

            case ADDED -> {

                clearActionMessage();

                selectedScroll = maxSelectedScroll();
            }

            case REMOVED -> clearActionMessage();

            case LIMIT_REACHED -> showError(
                "Maximum "
                    + selection.getSelectionLimit()
                    + " Pokemon per group."
            );

            case UNAVAILABLE -> showError(
                "This Pokemon is unavailable."
            );
        }

        clampScroll();
    }

    // --------------------------------------------------
    // REFRESH AND RETRY
    // --------------------------------------------------

    private void refreshCatalog() {

        if (!QuestSpeciesClient.canRequest()) {

            return;
        }

        pendingInitialRequest = false;

        boolean requested =
            QuestSpeciesClient.refreshCatalog();

        selection.syncCatalog();

        speciesScroll = 0;

        clearActionMessage();

        if (!requested) {

            showError(
                QuestSpeciesClient.getStatusMessage()
            );
        }

        clampScroll();
    }

    // --------------------------------------------------
    // MOUSE INPUT
    // --------------------------------------------------

    @Override
    public boolean mouseClicked(
            double mouseX,
            double mouseY,
            int button) {

        if (finished) {

            return true;
        }

        if (button != 0) {

            return super.mouseClicked(
                mouseX,
                mouseY,
                button
            );
        }

        double mx = localX(mouseX);
        double my = localY(mouseY);

        if (!inside(
                mx, my,
                SEARCH_X, SEARCH_Y,
                SEARCH_W, SEARCH_H)) {

            clearSearchFocus();
        }

        // Previous type.

        if (inside(
                mx, my,
                FILTER_X, FILTER_Y,
                20, FILTER_H)) {

            cycleType(-1);

            return true;
        }

        // Next type.

        if (inside(
                mx, my,
                FILTER_X + FILTER_W - 20,
                FILTER_Y,
                20, FILTER_H)) {

            cycleType(1);

            return true;
        }

        // Available species.

        if (inside(
                mx, my,
                LIST_X + 2, LIST_Y,
                LIST_W - 9, LIST_H)) {

            if (selection.syncCatalog()) {

                speciesScroll = 0;

                clampScroll();

                return true;
            }

            int row = (int)(
                (my - LIST_Y) / ROW_HEIGHT
            );

            int index = speciesScroll + row;

            List<SpeciesEntry> entries =
                selection.getFiltered();

            if (index >= 0 && index < entries.size()) {

                toggleSpecies(entries.get(index).id());
            }

            return true;
        }

        // Selected species.

        if (inside(
                mx, my,
                SELECTED_X + 2, SELECTED_Y,
                SELECTED_W - 9, LIST_H)) {

            int row = (int)(
                (my - SELECTED_Y) / ROW_HEIGHT
            );

            int index = selectedScroll + row;

            List<String> selected =
                selection.getSelectedIds();

            if (index >= 0 && index < selected.size()) {

                selection.remove(selected.get(index));

                clearActionMessage();

                clampScroll();
            }

            return true;
        }

        // Clear.

        if (inside(
                mx, my,
                CLEAR_X, BUTTON_Y,
                CLEAR_W, BUTTON_H)) {

            if (selection.getSelectedCount() > 0) {

                selection.clearSelection();

                selectedScroll = 0;

                clearActionMessage();
            }

            return true;
        }

        // Refresh.

        if (inside(
                mx, my,
                REFRESH_X, BUTTON_Y,
                REFRESH_W, BUTTON_H)) {

            refreshCatalog();

            return true;
        }

        // Cancel.

        if (inside(
                mx, my,
                CANCEL_X, BUTTON_Y,
                CANCEL_W, BUTTON_H)) {

            close();

            return true;
        }

        // Confirm.

        if (inside(
                mx, my,
                CONFIRM_X, BUTTON_Y,
                CONFIRM_W, BUTTON_H)) {

            if (selection.canConfirm()) {

                confirm();
            }

            return true;
        }

        return super.mouseClicked(
            mouseX,
            mouseY,
            button
        );
    }

    // --------------------------------------------------
    // MOUSE WHEEL
    // --------------------------------------------------

    @Override
    public boolean mouseScrolled(
            double mouseX,
            double mouseY,
            double horizontalAmount,
            double verticalAmount) {

        if (finished) {

            return true;
        }

        double mx = localX(mouseX);
        double my = localY(mouseY);

        int direction =
            verticalAmount > 0
                ? -1
                : verticalAmount < 0
                    ? 1
                    : 0;

        if (direction == 0) {

            return false;
        }

        if (inside(
                mx, my,
                LIST_X, LIST_Y,
                LIST_W, LIST_H)) {

            speciesScroll += direction * 3;

            clampScroll();

            return true;
        }

        if (inside(
                mx, my,
                SELECTED_X, SELECTED_Y,
                SELECTED_W, LIST_H)) {

            selectedScroll += direction;

            clampScroll();

            return true;
        }

        if (inside(
                mx, my,
                FILTER_X, FILTER_Y,
                FILTER_W, FILTER_H)) {

            cycleType(direction);

            return true;
        }

        return super.mouseScrolled(
            mouseX,
            mouseY,
            horizontalAmount,
            verticalAmount
        );
    }

    // --------------------------------------------------
    // KEYBOARD INPUT
    // --------------------------------------------------

    @Override
    public boolean keyPressed(
            int keyCode,
            int scanCode,
            int modifiers) {

        if (finished) {

            return true;
        }

        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {

            close();

            return true;
        }

        if (keyCode == GLFW.GLFW_KEY_ENTER
                && (modifiers & GLFW.GLFW_MOD_CONTROL) != 0) {

            confirm();

            return true;
        }

        return super.keyPressed(
            keyCode,
            scanCode,
            modifiers
        );
    }

    // --------------------------------------------------
    // CONFIRMATION
    // --------------------------------------------------

    private void confirm() {

        if (finished || client == null) {

            return;
        }

        if (client.player == null) {

            return;
        }

        if (selection.syncCatalog()) {

            speciesScroll = 0;

            clampScroll();
        }

        if (!selection.canConfirm()) {

            showError(
                selection.getConfirmationMessage()
            );

            return;
        }

        List<String> confirmed =
            selection.confirmSelection();

        // Update the parent's temporary draft before
        // Minecraft initializes the parent screen.
        //
        // The callback must not send mutation packets
        // or open another screen.

        finished = true;

        pendingInitialRequest = false;

        confirmationListener.accept(confirmed);

        client.setScreen(parent);
    }

    // --------------------------------------------------
    // CANCELLATION
    // --------------------------------------------------

    @Override
    public void close() {

        if (finished) {

            return;
        }

        finished = true;

        pendingInitialRequest = false;

        // No callback is invoked when cancelling.

        if (client != null) {

            client.setScreen(parent);
        }
    }

    @Override
    public boolean shouldPause() {

        return false;
    }
}
