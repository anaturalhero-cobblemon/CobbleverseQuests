
package com.cobbleverse.quests.client;

import com.cobbleverse.quests.config.QuestTrainerRegistry.TrainerEntry;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;

public final class QuestTrainerSelector extends Screen {

    private static final int W = 460;
    private static final int H = 350;

    // Existing FireRed palette.

    private static final int INK = 0xFF403D45;
    private static final int CREAM = 0xFFFFF8DC;
    private static final int DARK_RED = 0xFFB84532;
    private static final int GOLD = 0xFFF7DC89;
    private static final int BLUE = 0xFF527C91;
    private static final int LIGHT_BLUE = 0xFFA6C8D6;
    private static final int GREEN = 0xFF70C35C;
    private static final int WHITE = 0xFFFFFDF1;
    private static final int DISABLED = 0xFFD5D8D4;
    private static final int MUTED = 0xFF777777;

    // Mandatory editable text field colors.

    private static final int INPUT_BLACK = 0xFF000000;
    private static final int INPUT_WHITE = 0xFFFFFFFF;

    // Search controls.

    private static final int SEARCH_X = 16;
    private static final int SEARCH_Y = 77;
    private static final int SEARCH_W = 272;
    private static final int SEARCH_H = 20;

    private static final int FILTER_X = 300;
    private static final int FILTER_Y = 77;
    private static final int FILTER_W = 144;
    private static final int FILTER_H = 20;

    // Catalog and selection panels.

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

    private final Screen parent;

    private final Consumer<TrainerEntry>
        confirmationListener;

    private final QuestTrainerSelection selection;

    private final String initialId;
    private final String initialSource;

    private TextFieldWidget searchField;

    private float scale = 1.0f;
    private float offsetX;
    private float offsetY;

    private int trainerScroll;

    private boolean initialized;
    private boolean finished;
    private boolean pendingInitialRequest;
    private boolean pendingInitialSelection;

    private String actionMessage = "";
    private boolean actionError;

    private QuestTrainerClient.Status lastCatalogStatus;

    // CONSTRUCTOR

    public QuestTrainerSelector(
            Screen parent,
            String initialId,
            String initialSource,
            Consumer<TrainerEntry> confirmationListener) {

        super(Text.literal("Select Trainer"));

        this.parent = Objects.requireNonNull(parent);

        this.confirmationListener =
            Objects.requireNonNull(confirmationListener);

        this.initialId =
            initialId == null ? "" : initialId.trim();

        this.initialSource =
            initialSource == null
                ? ""
                : initialSource.trim();

        this.selection = new QuestTrainerSelection(
            this.initialId,
            this.initialSource
        );

        this.pendingInitialSelection =
            !this.initialId.isEmpty();

        this.lastCatalogStatus =
            QuestTrainerClient.getStatus();
    }

    // INITIALIZATION

    @Override
    protected void init() {

        calculateScale();

        if (!initialized) {

            initialized = true;

            initializeCatalog();
        }

        selection.syncCatalog();

        applyInitialSelection();

        searchField = new TextFieldWidget(
            textRenderer,
            screenX(SEARCH_X + 4),
            screenY(SEARCH_Y + 3),
            Math.max(
                1,
                Math.round((SEARCH_W - 8) * scale)
            ),
            Math.max(
                10,
                Math.round((SEARCH_H - 6) * scale)
            ),
            Text.literal("Search Trainers")
        );

        searchField.setMaxLength(
            QuestTrainerSelection.MAX_SEARCH_LENGTH
        );

        searchField.setDrawsBackground(false);

        searchField.setEditableColor(INPUT_WHITE);

        searchField.setText(selection.getSearch());

        searchField.setChangedListener(value -> {

            selection.setSearch(value);

            trainerScroll = 0;

            clearActionMessage();
        });

        addDrawableChild(searchField);

        setInitialFocus(searchField);

        clampScroll();
    }

    private void initializeCatalog() {

        QuestTrainerClient.Status status =
            QuestTrainerClient.getStatus();

        if (status == QuestTrainerClient.Status.READY
                || status == QuestTrainerClient.Status.LOADING
                || status == QuestTrainerClient.Status.UNSUPPORTED) {

            return;
        }

        QuestTrainerClient.ensureCatalog();

        status = QuestTrainerClient.getStatus();

        pendingInitialRequest =
            status == QuestTrainerClient.Status.IDLE
                || status == QuestTrainerClient.Status.ERROR;
    }

    // DEFERRED INITIAL SELECTION

    private void applyInitialSelection() {

        if (!pendingInitialSelection
                || !QuestTrainerClient.isReady()) {

            return;
        }

        pendingInitialSelection = false;

        if (selection.getSelected() != null) {

            return;
        }

        for (TrainerEntry entry :
                QuestTrainerClient.getCatalog()) {

            if (entry.id().equals(initialId)
                    && entry.source().equalsIgnoreCase(
                        initialSource
                    )) {

                selection.select(entry);

                return;
            }
        }
    }

    // CLIENT TICK

    @Override
    public void tick() {

        super.tick();

        if (finished) {

            return;
        }

        if (pendingInitialRequest) {

            QuestTrainerClient.Status status =
                QuestTrainerClient.getStatus();

            if (status == QuestTrainerClient.Status.READY
                    || status == QuestTrainerClient.Status.LOADING
                    || status == QuestTrainerClient.Status.UNSUPPORTED) {

                pendingInitialRequest = false;

            } else if (QuestTrainerClient.canRequest()) {

                pendingInitialRequest = false;

                QuestTrainerClient.ensureCatalog();
            }
        }

        if (selection.syncCatalog()) {

            trainerScroll = 0;

            applyInitialSelection();

            clampScroll();

            clearActionMessage();
        }

        QuestTrainerClient.Status currentStatus =
            QuestTrainerClient.getStatus();

        if (currentStatus != lastCatalogStatus) {

            lastCatalogStatus = currentStatus;

            clearActionMessage();
        }
    }

    // SCREEN SCALING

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

    // SCROLLING

    private int maxScroll() {

        return Math.max(
            0,
            selection.getFilteredCount() - VISIBLE_ROWS
        );
    }

    private void clampScroll() {

        trainerScroll = Math.max(
            0,
            Math.min(trainerScroll, maxScroll())
        );
    }

    // ACTION STATUS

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

    private void cycleSource(int direction) {

        selection.cycleSource(direction);

        trainerScroll = 0;

        clearActionMessage();
    }

    private void refreshCatalog() {

        if (!QuestTrainerClient.canRequest()) {

            showError(
                "Please wait before refreshing."
            );

            return;
        }

        pendingInitialRequest = false;

if (QuestTrainerClient.refreshCatalog()) {

    pendingInitialSelection = false;

    selection.clearSelection();

    selection.syncCatalog();

    trainerScroll = 0;

    clearActionMessage();

        } else {

            showError(
                QuestTrainerClient.getStatusMessage()
            );
        }
    }

    // SHARED FIRERED DRAWING HELPERS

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

        return QuestUiStyle.fit(
            textRenderer,
            value,
            maxWidth
        );
    }

    private void drawPanel(
            DrawContext context,
            int x,
            int y,
            int w,
            int h,
            int border,
            int background) {

        QuestUiStyle.borderedPanel(
            context,
            x, y, w, h,
            border,
            QuestUiStyle.shade(border, 1.15f),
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

        QuestUiStyle.button(
            context,
            textRenderer,
            label,
            x, y, w, h,
            hovered ? GOLD : LIGHT_BLUE,
            enabled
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
            + (height - thumbHeight)
                * scroll / maximum;

        context.fill(
            x, thumbY,
            x + 5, thumbY + thumbHeight,
            BLUE
        );
    }

    // MAIN RENDER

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

        QuestUiStyle.header(
            context,
            textRenderer,
            "SELECT TRAINER",
            4, 4, W - 8
        );

        renderCatalogStatus(context);

        renderSearchControls(context, mx, my);

        renderTrainerList(context, mx, my);

        renderSelectedTrainer(context);

        renderActions(context, mx, my);

        context.getMatrices().pop();

        if (searchField != null
                && searchField.visible) {

            searchField.render(
                context,
                mouseX,
                mouseY,
                delta
            );
        }
    }

    // CATALOG STATUS

    private void renderCatalogStatus(
            DrawContext context) {

        QuestTrainerClient.Status status =
            QuestTrainerClient.getStatus();

        int color = switch (status) {

            case READY -> BLUE;

            case ERROR, UNSUPPORTED -> DARK_RED;

            default -> MUTED;
        };

        String message =
            pendingInitialRequest
                ? "Waiting to request trainer catalog..."
                : QuestTrainerClient.getCatalogSummary();

        drawText(
            context,
            fitText(message, W - 32),
            16, 49,
            color
        );
    }

    // SEARCH AND SOURCE FILTER

    private void renderSearchControls(
            DrawContext context,
            double mx,
            double my) {

        drawText(
            context,
            "SEARCH TRAINERS",
            SEARCH_X, 65,
            INK
        );

        drawText(
            context,
            "SOURCE FILTER",
            FILTER_X, 65,
            INK
        );

        // Black background for editable text.
        // White text is configured in init().

        drawPanel(
            context,
            SEARCH_X,
            SEARCH_Y,
            SEARCH_W,
            SEARCH_H,
            BLUE,
            INPUT_BLACK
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
            mx, my
        );

        drawButton(
            context,
            ">",
            FILTER_X + FILTER_W - 20,
            FILTER_Y,
            20,
            FILTER_H,
            true,
            mx, my
        );

        String label =
            QuestTrainerSelection.ALL_SOURCES.equals(
                selection.getSourceFilter()
            )
                ? "All Sources"
                : selection.getSourceFilter();

        drawCentered(
            context,
            label,
            FILTER_X + FILTER_W / 2,
            FILTER_Y + 6,
            INK
        );
    }

    // AVAILABLE TRAINERS

    private void renderTrainerList(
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
            "AVAILABLE ("
                + selection.getFilteredCount()
                + ")",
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

        List<TrainerEntry> entries =
            selection.getFiltered();

        if (entries.isEmpty()) {

            String message = switch (
                    QuestTrainerClient.getStatus()) {

                case READY -> "No matching trainers.";

                case LOADING -> "Loading trainer catalog...";

                case ERROR -> "Catalog failed. Select Retry.";

                case UNSUPPORTED -> "Catalog not supported.";

                case IDLE -> "Waiting for trainer catalog.";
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

        // Render only the visible catalog rows.

        for (int row = 0; row < VISIBLE_ROWS; row++) {

            int index = trainerScroll + row;

            if (index >= entries.size()) {

                break;
            }

            TrainerEntry entry = entries.get(index);

            int y = LIST_Y + row * ROW_HEIGHT;

            boolean selected =
                selection.isSelected(entry);

            boolean hovered = inside(
                mx, my,
                LIST_X + 3, y,
                LIST_W - 12, ROW_HEIGHT
            );

            int background =
                selected
                    ? GOLD
                    : hovered
                        ? LIGHT_BLUE
                        : WHITE;

            context.fill(
                LIST_X + 3,
                y + 3,
                LIST_X + LIST_W - 9,
                y + ROW_HEIGHT - 2,
                background
            );

            String source =
                entry.source().toUpperCase(Locale.ROOT);

            int sourceWidth =
                textRenderer.getWidth(source);

            drawText(
                context,
                fitText(
                    entry.id(),
                    LIST_W - sourceWidth - 26
                ),
                LIST_X + 7,
                y + 5,
                INK
            );

            drawText(
                context,
                source,
                LIST_X + LIST_W - sourceWidth - 14,
                y + 5,
                BLUE
            );

            String subtitle =
                entry.name().equals(entry.id())
                    ? "Trainer ID"
                    : entry.name();

            drawText(
                context,
                fitText(subtitle, LIST_W - 24),
                LIST_X + 7,
                y + 14,
                MUTED
            );

            if (selected) {

                context.fill(
                    LIST_X + 3,
                    y + 3,
                    LIST_X + 5,
                    y + ROW_HEIGHT - 2,
                    GREEN
                );
            }
        }

        drawScrollbar(
            context,
            LIST_X + LIST_W - 7,
            LIST_Y + 3,
            LIST_H - 6,
            entries.size(),
            trainerScroll
        );
    }

    // SELECTED TRAINER

    private void renderSelectedTrainer(
            DrawContext context) {

        context.fill(
            SELECTED_X, 106,
            SELECTED_X + SELECTED_W, 120,
            BLUE
        );

        drawText(
            context,
            "SELECTED TRAINER",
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

        TrainerEntry entry =
            selection.getSelected();

        if (entry == null) {

            drawCentered(
                context,
                "No trainer selected",
                SELECTED_X + SELECTED_W / 2,
                SELECTED_Y + 18,
                MUTED
            );

            return;
        }

        int x = SELECTED_X + 8;
        int maxWidth = SELECTED_W - 16;

        drawText(
            context,
            "TRAINER ID",
            x, SELECTED_Y + 12,
            BLUE
        );

        drawWrapped(
            context,
            entry.id(),
            x,
            SELECTED_Y + 25,
            maxWidth,
            4,
            INK
        );

        drawText(
            context,
            "SOURCE",
            x, SELECTED_Y + 76,
            BLUE
        );

        drawText(
            context,
            entry.source().toUpperCase(Locale.ROOT),
            x, SELECTED_Y + 89,
            INK
        );

        drawText(
            context,
            "CATALOG NAME",
            x, SELECTED_Y + 108,
            BLUE
        );

        drawWrapped(
            context,
            entry.name(),
            x,
            SELECTED_Y + 121,
            maxWidth,
            3,
            INK
        );
    }

    private void drawWrapped(
            DrawContext context,
            String value,
            int x,
            int y,
            int maxWidth,
            int maxLines,
            int color) {

        String remaining =
            value == null ? "" : value;

        for (int line = 0;
                line < maxLines
                    && !remaining.isEmpty();
                line++) {

            if (line == maxLines - 1) {

                drawText(
                    context,
                    fitText(remaining, maxWidth),
                    x, y + line * 10,
                    color
                );

                break;
            }

            String part =
                textRenderer.trimToWidth(
                    remaining,
                    maxWidth
                );

            if (part.isEmpty()) {

                break;
            }

            drawText(
                context,
                part,
                x, y + line * 10,
                color
            );

            remaining = remaining.substring(
                part.length()
            );
        }
    }

    // FOOTER

    private void renderActions(
            DrawContext context,
            double mx,
            double my) {

        String message =
            actionMessage.isEmpty()
                ? selection.getConfirmationMessage()
                : actionMessage;

        drawText(
            context,
            fitText(message, W - 32),
            16, 297,
            actionError ? DARK_RED : MUTED
        );

        drawButton(
            context,
            "Clear",
            CLEAR_X,
            BUTTON_Y,
            CLEAR_W,
            BUTTON_H,
            selection.getSelected() != null,
            mx, my
        );

        String refreshLabel =
            QuestTrainerClient.getStatus()
                == QuestTrainerClient.Status.ERROR
                    ? "Retry"
                    : "Refresh";

        drawButton(
            context,
            refreshLabel,
            REFRESH_X,
            BUTTON_Y,
            REFRESH_W,
            BUTTON_H,
            QuestTrainerClient.canRequest(),
            mx, my
        );

        drawButton(
            context,
            "Cancel",
            CANCEL_X,
            BUTTON_Y,
            CANCEL_W,
            BUTTON_H,
            true,
            mx, my
        );

        drawButton(
            context,
            "Confirm",
            CONFIRM_X,
            BUTTON_Y,
            CONFIRM_W,
            BUTTON_H,
            selection.canConfirm(),
            mx, my
        );
    }

    // MOUSE INPUT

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
                mouseX, mouseY, button
            );
        }

        double mx = localX(mouseX);
        double my = localY(mouseY);

        if (inside(
                mx, my,
                SEARCH_X, SEARCH_Y,
                SEARCH_W, SEARCH_H)) {

            return super.mouseClicked(
                mouseX, mouseY, button
            );
        }

        clearSearchFocus();

        if (inside(
                mx, my,
                FILTER_X, FILTER_Y,
                20, FILTER_H)) {

            cycleSource(-1);

            return true;
        }

        if (inside(
                mx, my,
                FILTER_X + FILTER_W - 20,
                FILTER_Y,
                20, FILTER_H)) {

            cycleSource(1);

            return true;
        }

        if (inside(
                mx, my,
                LIST_X + 3, LIST_Y,
                LIST_W - 12, LIST_H)) {

            if (selection.syncCatalog()) {

                trainerScroll = 0;

                applyInitialSelection();

                clampScroll();

                return true;
            }

            int row = (int)(
                (my - LIST_Y) / ROW_HEIGHT
            );

            int index = trainerScroll + row;

            List<TrainerEntry> entries =
                selection.getFiltered();

            if (index >= 0
                    && index < entries.size()) {

                pendingInitialSelection = false;

                if (selection.select(
                        entries.get(index))) {

                    clearActionMessage();
                }
            }

            return true;
        }

        if (inside(
                mx, my,
                CLEAR_X, BUTTON_Y,
                CLEAR_W, BUTTON_H)) {

            pendingInitialSelection = false;

            selection.clearSelection();

            clearActionMessage();

            return true;
        }

        if (inside(
                mx, my,
                REFRESH_X, BUTTON_Y,
                REFRESH_W, BUTTON_H)) {

            if (QuestTrainerClient.canRequest()) {

                refreshCatalog();
            }

            return true;
        }

        if (inside(
                mx, my,
                CANCEL_X, BUTTON_Y,
                CANCEL_W, BUTTON_H)) {

            close();

            return true;
        }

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
            mouseX, mouseY, button
        );
    }

    // MOUSE WHEEL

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

            trainerScroll += direction * 3;

            clampScroll();

            return true;
        }

        if (inside(
                mx, my,
                FILTER_X, FILTER_Y,
                FILTER_W, FILTER_H)) {

            cycleSource(direction);

            return true;
        }

        return super.mouseScrolled(
            mouseX,
            mouseY,
            horizontalAmount,
            verticalAmount
        );
    }

    // KEYBOARD INPUT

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
                && (modifiers
                    & GLFW.GLFW_MOD_CONTROL) != 0) {

            confirm();

            return true;
        }

        return super.keyPressed(
            keyCode,
            scanCode,
            modifiers
        );
    }

    // CONFIRMATION

private void confirm() {

    if (finished
            || client == null
            || client.player == null
            || client.getNetworkHandler() == null
            || client.currentScreen != this) {

        return;
    }

    if (selection.syncCatalog()) {

        trainerScroll = 0;

        applyInitialSelection();

        clampScroll();

        showError(
            "Catalog changed. Review your selection."
        );

        return;
    }

    if (!selection.canConfirm()) {

        showError(
            selection.getConfirmationMessage()
        );

        return;
    }

    TrainerEntry confirmed =
        selection.confirmSelection();

    finished = true;

    pendingInitialRequest = false;

    pendingInitialSelection = false;

    // Update only the parent's temporary draft.
    // No quest mutation packets are sent here.

    confirmationListener.accept(confirmed);

    client.setScreen(parent);
}

    // CANCELLATION

    @Override
    public void close() {

        if (finished) {

            return;
        }

        finished = true;

        pendingInitialRequest = false;

        pendingInitialSelection = false;

// Cancelling does not modify the parent draft.

if (client != null
        && client.currentScreen == this) {

    if (client.player != null
            && client.getNetworkHandler() != null) {

        client.setScreen(parent);

    } else {

        client.setScreen(null);
    }
}
    }

    @Override
    public boolean shouldPause() {

        return false;
    }
}
