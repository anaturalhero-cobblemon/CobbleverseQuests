
package com.cobbleverse.quests.client;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.function.Consumer;

public final class QuestDropdown {

    private static final int INK = 0xFF403D45;
    private static final int CREAM = 0xFFFFF8DC;
    private static final int BLUE = 0xFF527C91;
    private static final int GOLD = 0xFFF7DC89;
    private static final int DISABLED = 0xFFD5D8D4;

    private static final int ROW_HEIGHT = 18;
    private static final int MAX_VISIBLE = 7;

    public record Option(
        String value,
        String label
    ) {}

    private final int x;
    private final int y;
    private final int width;
    private final int height;

    private final List<Option> options;
    private final Consumer<Option> listener;

    private boolean expanded = false;
    private int scroll = 0;
    private int highlighted = 0;

    public QuestDropdown(
            int x, int y,
            int width, int height,
            List<Option> options,
            Consumer<Option> listener) {

        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;

        this.options = List.copyOf(options);
        this.listener = listener;
    }

    public boolean isExpanded() {

        return expanded;
    }

    public void close() {

        expanded = false;
    }

    private int visibleRows() {

        return Math.min(
            MAX_VISIBLE,
            options.size()
        );
    }

    private int menuHeight() {

        return visibleRows() * ROW_HEIGHT + 4;
    }

// Prefer opening upward when there is
// sufficient space inside the editor.

private int menuY() {

    int above = y - menuHeight() - 2;

    return above >= 4
        ? above
        : y + height + 2;
}
    private boolean inside(
            double mx, double my,
            int bx, int by,
            int bw, int bh) {

        return mx >= bx && mx < bx + bw
            && my >= by && my < by + bh;
    }

    private void clampScroll() {

        scroll = Math.max(
            0,
            Math.min(
                scroll,
                options.size() - visibleRows()
            )
        );
    }

    private void ensureHighlightVisible() {

        if (highlighted < scroll) {

            scroll = highlighted;

        } else if (
                highlighted >= scroll + visibleRows()) {

            scroll =
                highlighted - visibleRows() + 1;
        }

        clampScroll();
    }

    private void choose(int index) {

        if (index < 0 || index >= options.size()) {

            return;
        }

        Option option = options.get(index);

        expanded = false;

        listener.accept(option);
    }

    public void renderButton(
            DrawContext context,
            TextRenderer renderer,
            String label,
            boolean enabled,
            double mx, double my) {

        boolean hovered = enabled
            && inside(
                mx, my,
                x, y, width, height
            );

        context.fill(
            x, y,
            x + width, y + height,
            INK
        );

        context.fill(
            x + 2, y + 2,
            x + width - 2,
            y + height - 2,
            !enabled
                ? DISABLED
                : hovered || expanded
                    ? GOLD
                    : CREAM
        );

        context.drawText(
            renderer,
            renderer.trimToWidth(
                label,
                width - 24
            ),
            x + 5,
            y + (height - 8) / 2,
            INK,
            false
        );

        int arrowX = x + width - 12;
        int arrowY = y + height / 2 - 2;

        for (int i = 0; i < 4; i++) {

            int row = expanded
                ? 3 - i : i;

            context.fill(
                arrowX + i,
                arrowY + row,
                arrowX + 7 - i,
                arrowY + row + 1,
                INK
            );
        }
    }

    public void renderMenu(
            DrawContext context,
            TextRenderer renderer,
            String selectedValue,
            double mx, double my) {

        if (!expanded) {

            return;
        }

        int top = menuY();

        context.fill(
            x, top,
            x + width,
            top + menuHeight(),
            INK
        );

        context.fill(
            x + 2, top + 2,
            x + width - 2,
            top + menuHeight() - 2,
            CREAM
        );

        boolean scrollable =
            options.size() > visibleRows();

        int rowWidth =
            width - (scrollable ? 10 : 4);

        for (int row = 0;
                row < visibleRows();
                row++) {

            int index = scroll + row;

            Option option =
                options.get(index);

            int rowY =
                top + 2 + row * ROW_HEIGHT;

            boolean selected =
                option.value() != null
                    && option.value().equals(
                        selectedValue
                    );

            boolean hovered = inside(
                mx, my,
                x + 2, rowY,
                rowWidth, ROW_HEIGHT
            );

            if (hovered
                    || selected
                    || index == highlighted) {

                context.fill(
                    x + 2,
                    rowY,
                    x + 2 + rowWidth,
                    rowY + ROW_HEIGHT,
                    GOLD
                );
            }

            context.drawText(
                renderer,
                renderer.trimToWidth(
                    option.label(),
                    rowWidth - 14
                ),
                x + 7,
                rowY + 5,
                INK,
                false
            );
        }

        if (scrollable) {

            int trackHeight =
                visibleRows() * ROW_HEIGHT;

            int thumbHeight = Math.max(
                8,
                trackHeight * visibleRows()
                    / options.size()
            );

            int maxScroll =
                options.size() - visibleRows();

            int thumbY = top + 2
                + (trackHeight - thumbHeight)
                    * scroll / maxScroll;

            context.fill(
                x + width - 7,
                top + 2,
                x + width - 3,
                top + 2 + trackHeight,
                DISABLED
            );

            context.fill(
                x + width - 7,
                thumbY,
                x + width - 3,
                thumbY + thumbHeight,
                BLUE
            );
        }
    }

    public boolean mouseClicked(
            double mx, double my,
            int button,
            boolean enabled,
            String selectedValue) {

        if (!enabled) {

            close();
            return false;
        }

        if (button != 0) {

            return expanded;
        }

        if (inside(
                mx, my,
                x, y, width, height)) {

            expanded = !expanded;

            if (expanded) {

                highlighted = 0;

                for (int i = 0;
                        i < options.size();
                        i++) {

                    if (selectedValue.equals(
                            options.get(i).value())) {

                        highlighted = i;
                        break;
                    }
                }

                ensureHighlightVisible();
            }

            return true;
        }

        if (!expanded) {

            return false;
        }

        if (inside(
                mx, my,
                x + 2, menuY() + 2,
                width - 4,
                visibleRows() * ROW_HEIGHT)) {

            int row = (int)(
                (my - menuY() - 2)
                    / ROW_HEIGHT
            );

            choose(scroll + row);

            return true;
        }

        // Consume outside clicks when expanded
        // to avoid activating underlying controls.

        close();

        return true;
    }

    public boolean mouseScrolled(
            double verticalAmount) {

        if (!expanded) {

            return false;
        }

        if (verticalAmount > 0) {

            scroll--;

        } else if (verticalAmount < 0) {

            scroll++;
        }

        clampScroll();

        return true;
    }

    public boolean keyPressed(int keyCode) {

        if (!expanded) {

            return false;
        }

        switch (keyCode) {

            case GLFW.GLFW_KEY_ESCAPE -> close();

            case GLFW.GLFW_KEY_UP -> {

                highlighted = Math.max(
                    0,
                    highlighted - 1
                );

                ensureHighlightVisible();
            }

            case GLFW.GLFW_KEY_DOWN -> {

                highlighted = Math.min(
                    options.size() - 1,
                    highlighted + 1
                );

                ensureHighlightVisible();
            }

            case GLFW.GLFW_KEY_ENTER,
                 GLFW.GLFW_KEY_KP_ENTER -> {

                choose(highlighted);
            }

            case GLFW.GLFW_KEY_TAB -> close();

            default -> {
                // Block other key presses while
                // the dropdown is expanded.
            }
        }

        return true;
    }
}
