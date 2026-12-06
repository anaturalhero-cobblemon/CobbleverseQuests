
package com.cobbleverse.quests.client;

import com.cobbleverse.quests.config.QuestObjectiveValidator;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import org.lwjgl.glfw.GLFW;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * FireRed-style Pokemon type selector.
 *
 * Changes remain in an independent draft
 * until the administrator confirms.
 *
 * No quest mutation packets are sent
 * directly by this screen.
 */
public final class QuestTypeSelector extends Screen {

    // --------------------------------------------------
    // SCREEN DIMENSIONS
    // --------------------------------------------------

    private static final int W = 420;
    private static final int H = 306;

    // --------------------------------------------------
    // FIRERED COLORS
    // --------------------------------------------------

    private static final int INK = 0xFF403D45;
    private static final int CREAM = 0xFFFFF8DC;
    private static final int RED = 0xFFE55A39;
    private static final int DARK_RED = 0xFFB84532;
    private static final int GOLD = 0xFFF7DC89;
    private static final int BLUE = 0xFF527C91;
    private static final int LIGHT_BLUE = 0xFFA6C8D6;
    private static final int WHITE = 0xFFFFFDF1;
    private static final int DISABLED = 0xFFD5D8D4;
    private static final int MUTED = 0xFF777777;
    private static final int PREVIEW = 0xFFE8DFC1;

    // --------------------------------------------------
    // TYPE GRID
    // --------------------------------------------------

    private static final int GRID_X = 16;
    private static final int GRID_Y = 68;

    private static final int COLUMNS = 3;

    private static final int TYPE_W = 124;
    private static final int TYPE_H = 22;

    private static final int COLUMN_GAP = 8;
    private static final int ROW_GAP = 5;

    private static final List<String> TYPES =
        QuestObjectiveValidator.POKEMON_TYPES;

    // --------------------------------------------------
    // FOOTER BUTTONS
    // --------------------------------------------------

    private static final int BUTTON_Y = 270;
    private static final int BUTTON_H = 22;

    private static final int CLEAR_X = 16;
    private static final int CLEAR_W = 84;

    private static final int CANCEL_X = 220;
    private static final int CANCEL_W = 84;

    private static final int CONFIRM_X = 312;
    private static final int CONFIRM_W = 92;

    // --------------------------------------------------
    // SCREEN STATE
    // --------------------------------------------------

    private final Screen parent;

    private final Consumer<List<String>>
        confirmationListener;

    private final int selectionLimit;

    private final Set<String> selected =
        new LinkedHashSet<>();

    private float scale = 1.0f;

    private float offsetX;
    private float offsetY;

    private String actionMessage = "";

    private boolean actionError;
    private boolean finished;

    // Keyboard navigation.
    // A negative index means no focused type.

    private int focusedType = -1;

    // --------------------------------------------------
    // CONSTRUCTOR
    // --------------------------------------------------

    public QuestTypeSelector(
            Screen parent,
            List<String> initialSelection,
            int selectionLimit,
            Consumer<List<String>>
                confirmationListener) {

        super(Text.literal("Select Pokemon Types"));

        this.parent =
            Objects.requireNonNull(parent);

        this.confirmationListener =
            Objects.requireNonNull(
                confirmationListener
            );

        if (selectionLimit < 1
                || selectionLimit
                    > QuestObjectiveValidator
                        .MAX_VALUES_PER_GROUP) {

            throw new IllegalArgumentException(
                "Invalid Pokemon type selection limit."
            );
        }

        this.selectionLimit = selectionLimit;

        if (initialSelection != null) {

            for (String value : initialSelection) {

                if (!QuestObjectiveValidator
                        .isValidType(value)) {

                    throw new IllegalArgumentException(
                        "Invalid initial Pokemon type."
                    );
                }

                selected.add(
                    normalizeType(value)
                );
            }
        }

        // Do not silently truncate an existing
        // selection that exceeds the current limit.
        //
        // The administrator must remove excess
        // types before confirming.
    }

    // --------------------------------------------------
    // INITIALIZATION
    // --------------------------------------------------

    @Override
    protected void init() {

        calculateScale();
    }

    // --------------------------------------------------
    // PIXEL-ALIGNED SCALING
    // --------------------------------------------------

    private void calculateScale() {

        float idealScale = Math.min(
            width * 0.90f / W,
            height * 0.90f / H
        );

        double pixelRatio =
            client == null
                ? 1.0
                : client.getWindow()
                    .getScaleFactor();

        double pixelScale =
            idealScale * pixelRatio;

        if (pixelScale >= 2.0) {

            scale = (float)(
                Math.floor(pixelScale)
                    / pixelRatio
            );

        } else {

            scale = idealScale;
        }

        scale = Math.max(0.01f, scale);

        offsetX =
            (width - W * scale) / 2.0f;

        offsetY =
            (height - H * scale) / 2.0f;

        offsetX = (float)(
            Math.round(offsetX * pixelRatio)
                / pixelRatio
        );

        offsetY = (float)(
            Math.round(offsetY * pixelRatio)
                / pixelRatio
        );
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
    // TYPE HELPERS
    // --------------------------------------------------

    private static String normalizeType(
            String value) {

        return value == null
            ? ""
            : value.trim()
                .toLowerCase(Locale.ROOT);
    }

    private static String typeLabel(
            String type) {

        if (type == null || type.isEmpty()) {

            return "";
        }

        return type.substring(0, 1)
                .toUpperCase(Locale.ROOT)
            + type.substring(1)
                .toLowerCase(Locale.ROOT);
    }

    private int typeColor(String type) {

        return switch (type) {

            case "normal"   -> 0xFF777650;
            case "fire"     -> 0xFFC85C2B;
            case "water"    -> 0xFF527FCB;
            case "electric" -> 0xFFA38318;
            case "grass"    -> 0xFF49853D;
            case "ice"      -> 0xFF468B94;
            case "fighting" -> 0xFFAC4036;
            case "poison"   -> 0xFF99549E;
            case "ground"   -> 0xFF997C42;
            case "flying"   -> 0xFF8178B9;
            case "psychic"  -> 0xFFC85179;
            case "bug"      -> 0xFF77851F;
            case "rock"     -> 0xFF96813E;
            case "ghost"    -> 0xFF6E578E;
            case "dragon"   -> 0xFF6950BE;
            case "dark"     -> 0xFF6F594A;
            case "steel"    -> 0xFF777B8F;
            case "fairy"    -> 0xFFB3628D;

            default -> BLUE;
        };
    }

    private int typeX(int index) {

        return GRID_X
            + (index % COLUMNS)
                * (TYPE_W + COLUMN_GAP);
    }

    private int typeY(int index) {

        return GRID_Y
            + (index / COLUMNS)
                * (TYPE_H + ROW_GAP);
    }

    // --------------------------------------------------
    // SELECTION VALIDATION
    // --------------------------------------------------

    private boolean canConfirm() {

        if (selected.isEmpty()
                || selected.size() > selectionLimit) {

            return false;
        }

        return selected.stream().allMatch(
            QuestObjectiveValidator::isValidType
        );
    }

    private String confirmationMessage() {

        if (selected.isEmpty()) {

            return "Select at least one Pokemon type.";
        }

        if (selected.size() > selectionLimit) {

            return "Select no more than "
                + selectionLimit
                + " Pokemon types.";
        }

        if (!canConfirm()) {

            return "Invalid Pokemon type selection.";
        }

        return selected.size()
            + "/"
            + selectionLimit
            + " Pokemon types selected.";
    }

    private List<String> confirmedTypes() {

        if (!canConfirm()) {

            throw new IllegalStateException(
                confirmationMessage()
            );
        }

        // Return types in the canonical order
        // defined by the shared validator.

        return TYPES.stream()
            .filter(selected::contains)
            .toList();
    }

    // --------------------------------------------------
    // ACTION MESSAGES
    // --------------------------------------------------

    private void clearActionMessage() {

        actionMessage = "";

        actionError = false;
    }

    private void showError(String message) {

        actionMessage = message;

        actionError = true;
    }

    // --------------------------------------------------
    // SELECTION ACTIONS
    // --------------------------------------------------

    private void toggleType(String value) {

        if (finished) {

            return;
        }

        if (!QuestObjectiveValidator
                .isValidType(value)) {

            showError(
                "Invalid Pokemon type."
            );

            return;
        }

        String type = normalizeType(value);

        // Removing a type is always allowed,
        // including when the draft exceeds its limit.

        if (selected.remove(type)) {

            clearActionMessage();

            return;
        }

        if (selected.size() >= selectionLimit) {

            showError(
                "Maximum "
                    + selectionLimit
                    + " Pokemon types per group."
            );

            return;
        }

        selected.add(type);

        clearActionMessage();
    }

    private void clearSelection() {

        selected.clear();

        clearActionMessage();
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
            centerX
                - textRenderer.getWidth(value) / 2,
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

        if (textRenderer.getWidth(value)
                <= maxWidth) {

            return value;
        }

        return textRenderer.trimToWidth(
            value,
            Math.max(
                0,
                maxWidth
                    - textRenderer.getWidth("...")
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
            x,
            y,
            x + w,
            y + h,
            border
        );

        context.fill(
            x + 2,
            y + 2,
            x + w - 2,
            y + h - 2,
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

        boolean hovered =
            enabled
                && inside(
                    mx, my,
                    x, y, w, h
                );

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
            offsetX,
            offsetY,
            0
        );

        context.getMatrices().scale(
            scale,
            scale,
            1.0f
        );

        drawPanel(
            context,
            0, 0, W, H,
            INK,
            CREAM
        );

        renderHeader(context);

        renderSelectionCount(context);

        renderTypeGrid(
            context,
            mx,
            my
        );

        renderPreview(context);

        renderActions(
            context,
            mx,
            my
        );

        context.getMatrices().pop();

        super.render(
            context,
            mouseX,
            mouseY,
            delta
        );
    }

    // --------------------------------------------------
    // HEADER
    // --------------------------------------------------

    private void renderHeader(
            DrawContext context) {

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
            "SELECT POKEMON TYPES",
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
    // SELECTION COUNTER
    // --------------------------------------------------

    private void renderSelectionCount(
            DrawContext context) {

        drawText(
            context,
            "SELECT APPLICABLE TYPES",
            16,
            52,
            INK
        );

        String count =
            selected.size()
                + "/"
                + selectionLimit;

        drawText(
            context,
            count,
            W - 16
                - textRenderer.getWidth(count),
            52,
            selected.size() > selectionLimit
                ? DARK_RED
                : BLUE
        );
    }

    // --------------------------------------------------
    // TYPE GRID
    // --------------------------------------------------

    private void renderTypeGrid(
            DrawContext context,
            double mx,
            double my) {

        for (int index = 0;
                index < TYPES.size();
                index++) {

            String type = TYPES.get(index);

            int x = typeX(index);
            int y = typeY(index);

            boolean chosen =
                selected.contains(type);

            boolean hovered = inside(
                mx, my,
                x, y,
                TYPE_W, TYPE_H
            );

            boolean keyboardFocused =
                focusedType == index;

            int border =
                chosen
                    ? GOLD
                    : hovered || keyboardFocused
                        ? LIGHT_BLUE
                        : INK;

            drawPanel(
                context,
                x,
                y,
                TYPE_W,
                TYPE_H,
                border,
                typeColor(type)
            );

            // Additional focus marker for
            // keyboard navigation.

            if (keyboardFocused) {

                context.fill(
                    x + 3,
                    y + TYPE_H - 4,
                    x + TYPE_W - 3,
                    y + TYPE_H - 2,
                    WHITE
                );
            }

            // Checkbox indicator.

            drawPanel(
                context,
                x + 7,
                y + 6,
                10,
                10,
                INK,
                chosen ? GOLD : WHITE
            );

            if (chosen) {

                drawText(
                    context,
                    "+",
                    x + 9,
                    y + 7,
                    INK
                );
            }

            String label =
                type.toUpperCase(Locale.ROOT);

            context.drawText(
                textRenderer,
                label,
                x + 23,
                y + 7,
                WHITE,
                true
            );
        }
    }

    // --------------------------------------------------
    // CONDITION PREVIEW
    // --------------------------------------------------

    private void renderPreview(
            DrawContext context) {

        drawPanel(
            context,
            16,
            233,
            W - 32,
            32,
            BLUE,
            PREVIEW
        );

        drawText(
            context,
            "CONDITION PREVIEW",
            22,
            237,
            BLUE
        );

        String preview;

        if (selected.isEmpty()) {

            preview =
                "No Pokemon types selected.";

        } else {

            List<String> names = TYPES.stream()
                .filter(selected::contains)
                .map(QuestTypeSelector::typeLabel)
                .toList();

            preview =
                "Catch "
                    + String.join(" OR ", names)
                    + " type Pokemon.";
        }

        drawText(
            context,
            fitText(preview, W - 44),
            22,
            251,
            INK
        );
    }

    // --------------------------------------------------
    // FOOTER ACTIONS
    // --------------------------------------------------

    private void renderActions(
            DrawContext context,
            double mx,
            double my) {

        drawButton(
            context,
            "CLEAR",
            CLEAR_X,
            BUTTON_Y,
            CLEAR_W,
            BUTTON_H,
            !selected.isEmpty(),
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
            canConfirm(),
            mx,
            my
        );

        String message =
            actionMessage.isEmpty()
                ? confirmationMessage()
                : actionMessage;

        int color =
            actionMessage.isEmpty()
                ? canConfirm() ? BLUE : MUTED
                : actionError ? DARK_RED : BLUE;

        drawText(
            context,
            fitText(message, W - 32),
            16,
            295,
            color
        );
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

        for (int index = 0;
                index < TYPES.size();
                index++) {

            if (inside(
                    mx, my,
                    typeX(index),
                    typeY(index),
                    TYPE_W,
                    TYPE_H)) {

                focusedType = index;

                toggleType(
                    TYPES.get(index)
                );

                return true;
            }
        }

        // Clear all selected types.

        if (inside(
                mx, my,
                CLEAR_X,
                BUTTON_Y,
                CLEAR_W,
                BUTTON_H)) {

            if (!selected.isEmpty()) {

                clearSelection();
            }

            return true;
        }

        // Cancel without updating the parent.

        if (inside(
                mx, my,
                CANCEL_X,
                BUTTON_Y,
                CANCEL_W,
                BUTTON_H)) {

            close();

            return true;
        }

        // Confirm the current selection.

        if (inside(
                mx, my,
                CONFIRM_X,
                BUTTON_Y,
                CONFIRM_W,
                BUTTON_H)) {

            if (canConfirm()) {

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
    // KEYBOARD NAVIGATION
    // --------------------------------------------------

    private void moveFocus(int direction) {

        if (focusedType < 0) {

            focusedType = 0;

            return;
        }

        focusedType = Math.floorMod(
            focusedType + direction,
            TYPES.size()
        );
    }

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

        switch (keyCode) {

            case GLFW.GLFW_KEY_LEFT -> {

                moveFocus(-1);

                return true;
            }

            case GLFW.GLFW_KEY_RIGHT -> {

                moveFocus(1);

                return true;
            }

            case GLFW.GLFW_KEY_UP -> {

                moveFocus(-COLUMNS);

                return true;
            }

            case GLFW.GLFW_KEY_DOWN -> {

                moveFocus(COLUMNS);

                return true;
            }

            case GLFW.GLFW_KEY_TAB -> {

                boolean backwards =
                    (modifiers
                        & GLFW.GLFW_MOD_SHIFT) != 0;

                moveFocus(
                    backwards ? -1 : 1
                );

                return true;
            }

            case GLFW.GLFW_KEY_SPACE,
                 GLFW.GLFW_KEY_ENTER -> {

                if (focusedType >= 0
                        && focusedType < TYPES.size()) {

                    toggleType(
                        TYPES.get(focusedType)
                    );
                }

                return true;
            }

            default -> {

                return super.keyPressed(
                    keyCode,
                    scanCode,
                    modifiers
                );
            }
        }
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

        if (!canConfirm()) {

            showError(
                confirmationMessage()
            );

            return;
        }

        List<String> confirmed =
            confirmedTypes();

        finished = true;

        // Update the parent's temporary draft
        // before Minecraft initializes it again.
        //
        // The callback must not send mutation
        // packets or open another screen.

        confirmationListener.accept(
            confirmed
        );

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

        // Cancellation does not invoke
        // the confirmation callback.

        if (client != null) {

            client.setScreen(parent);
        }
    }

    @Override
    public boolean shouldPause() {

        return false;
    }
}
