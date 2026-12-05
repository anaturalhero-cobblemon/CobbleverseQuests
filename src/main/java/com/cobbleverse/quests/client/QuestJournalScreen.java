
package com.cobbleverse.quests.client;

import com.cobbleverse.quests.network.QuestJournalNetworking.QuestEntry;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.List;

public final class QuestJournalScreen extends Screen {

    private static final int W = 420;
    private static final int H = 238;

    private static final int INK = 0xFF403D45;
    private static final int CREAM = 0xFFFFF8DC;
    private static final int RED = 0xFFE55A39;
    private static final int DARK_RED = 0xFFB84532;
    private static final int GOLD = 0xFFF7DC89;
    private static final int BLUE = 0xFF527C91;
    private static final int LIGHT_BLUE = 0xFFA6C8D6;
    private static final int GREEN = 0xFF70C35C;
    private static final int YELLOW = 0xFFE4AD3E;
    private static final int LOW_RED = 0xFFE56A55;
    private static final int WHITE = 0xFFFFFDF1;
    private static final int DISABLED = 0xFFD5D8D4;

    private static final String[] TABS = {
        "Daily", "Weekly", "Event"
    };

    private static final int[] TAB_COLORS = {
        0xFF83C56C,
        0xFF91C9E6,
        0xFFF5CA62
    };

    private static final int[] TAB_BORDERS = {
        0xFF407B42,
        0xFF477DA2,
        0xFFB68038
    };

    private static final int[] TAB_LIGHT = {
        0xFFC1E5AC,
        0xFFC7E7F5,
        0xFFFFE6A1
    };

    private static final int LIST_TOP = 67;
    private static final int ROW_HEIGHT = 18;
    private static final int VISIBLE_ROWS = 5;
    private static final int DETAILS_TOP = 163;

    private static final int ESC_X = 380;
    private static final int ESC_Y = 8;
    private static final int ESC_W = 32;
    private static final int ESC_H = 19;

    private static final int ACTION_X = 298;
    private static final int ACTION_Y = 207;
    private static final int ACTION_W = 110;
    private static final int ACTION_H = 21;

    private List<QuestEntry> quests;

    private int tab = 0;
    private int selected = 0;
    private int scroll = 0;

    private float scale = 1.0f;
    private float offsetX;
    private float offsetY;

    public QuestJournalScreen(List<QuestEntry> quests) {
        super(Text.literal("Quest Journal"));
        this.quests = List.copyOf(quests);
    }

    public void updateQuests(List<QuestEntry> entries) {
        quests = List.copyOf(entries);

        int count = visibleQuests().size();

        selected = Math.max(
            0, Math.min(selected, count - 1)
        );

        scroll = Math.max(
            0, Math.min(scroll, count - VISIBLE_ROWS)
        );

        ensureSelectionVisible();
    }

    private List<QuestEntry> visibleQuests() {
        return quests.stream()
            .filter(q ->
                TABS[tab].equalsIgnoreCase(q.period()))
            .toList();
    }

    private QuestEntry selectedQuest() {
        List<QuestEntry> entries = visibleQuests();

        if (entries.isEmpty()
                || selected >= entries.size()) {
            return null;
        }

        return entries.get(selected);
    }

    @Override
    protected void init() {

        float idealScale = Math.min(
            width * 0.90f / W,
            height * 0.85f / H
        );

        double pixelRatio = client == null
            ? 1.0
            : client.getWindow().getScaleFactor();

        double pixelScale = idealScale * pixelRatio;

        if (pixelScale >= 2.0) {
            scale = (float)(
                Math.floor(pixelScale) / pixelRatio
            );
        } else {
            scale = idealScale;
        }

        offsetX = (width - W * scale) / 2.0f;
        offsetY = (height - H * scale) / 2.0f;

        offsetX = (float)(
            Math.round(offsetX * pixelRatio) / pixelRatio
        );

        offsetY = (float)(
            Math.round(offsetY * pixelRatio) / pixelRatio
        );
    }

    private boolean inside(
            double mx, double my,
            int x, int y, int w, int h) {

        return mx >= x && mx < x + w
            && my >= y && my < y + h;
    }

    private void panel(
            DrawContext context,
            int x, int y, int w, int h,
            int border, int trim, int fill) {

        context.fill(
            x, y, x + w, y + h, border
        );

        context.fill(
            x + 2, y + 2,
            x + w - 2, y + h - 2, trim
        );

        context.fill(
            x + 4, y + 4,
            x + w - 4, y + h - 4, fill
        );
    }

    private void drawText(
            DrawContext context,
            String value,
            int x, int y, int color) {

        context.drawText(
            textRenderer,
            value == null ? "" : value,
            x, y, color, false
        );
    }

    private void centeredText(
            DrawContext context,
            String value,
            int x, int y, int w, int color) {

        drawText(
            context,
            value,
            x + (w - textRenderer.getWidth(value)) / 2,
            y, color
        );
    }

    private void rightText(
            DrawContext context,
            String value,
            int right, int y, int color) {

        drawText(
            context, value,
            right - textRenderer.getWidth(value),
            y, color
        );
    }

    private void drawPokeball(
            DrawContext context,
            int x, int y) {

        // Original pixel-art Pokeball icon.
        int[] inset = {
            5, 3, 2, 1, 1, 0, 0, 0,
            0, 0, 0, 1, 1, 2, 3, 5
        };

        for (int i = 0; i < 16; i++) {

            int edge = inset[i];

            context.fill(
                x + edge, y + i,
                x + 16 - edge, y + i + 1,
                INK
            );

            if (i > 0 && i < 15) {

                int color = i < 8
                    ? 0xFFEE5145
                    : WHITE;

                context.fill(
                    x + edge + 1, y + i,
                    x + 15 - edge, y + i + 1,
                    color
                );
            }
        }

        context.fill(
            x, y + 7,
            x + 16, y + 9, INK
        );

        context.fill(
            x + 5, y + 5,
            x + 11, y + 11, INK
        );

        context.fill(
            x + 6, y + 6,
            x + 10, y + 10, WHITE
        );

        context.fill(
            x + 4, y + 3,
            x + 7, y + 4, 0xFFFFB0A3
        );
    }

    private void drawCursor(
            DrawContext context,
            int x, int y) {

        for (int i = 0; i < 5; i++) {

            context.fill(
                x + i, y + i,
                x + i + 1, y + 9 - i,
                INK
            );
        }
    }

    private int objectiveColor(QuestEntry quest) {

        String objective = quest.objective() == null
            ? ""
            : quest.objective().toString()
                .toLowerCase(java.util.Locale.ROOT);

        if (quest.retrieval()) {
            return 0xFFB99AD9;
        }

        if (objective.contains("catch")
                || objective.contains("capture")) {
            return 0xFF83C56C;
        }

        if (objective.contains("battle")
                || objective.contains("defeat")
                || objective.contains("kill")) {
            return 0xFFE87949;
        }

        if (objective.contains("walk")
                || objective.contains("travel")
                || objective.contains("distance")) {
            return 0xFF7DA7C2;
        }

        return 0xFFE7BD46;
    }

    private void drawProgress(
            DrawContext context,
            QuestEntry quest,
            int x, int y, int w) {

        float progress = Math.min(
            1.0f,
            Math.max(
                0.0f,
                (float) quest.progress()
                    / Math.max(1, quest.required())
            )
        );

        int color = progress >= 0.5f
            ? GREEN
            : progress >= 0.2f
                ? YELLOW
                : LOW_RED;

        if (quest.complete() || quest.claimed()) {
            color = GREEN;
        }

        context.fill(
            x, y, x + w, y + 9, INK
        );

        context.fill(
            x + 2, y + 2,
            x + w - 2, y + 7,
            0xFFC9C5B4
        );

        int filled = (int)((w - 4) * progress);

        if (filled > 0) {

            context.fill(
                x + 2, y + 2,
                x + 2 + filled, y + 7,
                color
            );

            context.fill(
                x + 2, y + 2,
                x + 2 + filled, y + 3,
                0x66FFFFFF
            );
        }
    }

    @Override
    public void render(
            DrawContext context,
            int mouseX, int mouseY, float delta) {

        double mx = (mouseX - offsetX) / scale;
        double my = (mouseY - offsetY) / scale;

        // Only draw the journal, not a fullscreen background.
        context.getMatrices().push();

        try {

            context.getMatrices().translate(
                offsetX, offsetY, 0
            );

            context.getMatrices().scale(
                scale, scale, 1.0f
            );

            panel(
                context, 0, 0, W, H,
                INK, DARK_RED, CREAM
            );

            // Orange-red striped header.
            context.fill(
                4, 4, W - 4, 31, RED
            );

            for (int y = 4; y < 31; y += 7) {

                context.fill(
                    4, y, W - 4,
                    Math.min(y + 2, 31),
                    0xFFF16E45
                );
            }

            drawPokeball(context, 11, 9);

            drawText(
                context, "QUEST JOURNAL",
                34, 13, WHITE
            );

            // Clickable ESC button.
            boolean escHovered = inside(
                mx, my, ESC_X, ESC_Y, ESC_W, ESC_H
            );

            panel(
                context,
                ESC_X, ESC_Y, ESC_W, ESC_H,
                INK, 0xFFE8B85D,
                escHovered ? GOLD : CREAM
            );

            centeredText(
                context, "ESC",
                ESC_X, ESC_Y + 6, ESC_W, INK
            );

            // Colorful category tabs.
            int tabWidth = (W - 16) / 3;

            for (int i = 0; i < 3; i++) {

                int x = 8 + i * tabWidth;

                boolean hovered = inside(
                    mx, my,
                    x, 35, tabWidth - 2, 23
                );

                int fill = i == tab || hovered
                    ? TAB_COLORS[i]
                    : TAB_LIGHT[i];

                panel(
                    context,
                    x, 35, tabWidth - 2, 23,
                    TAB_BORDERS[i],
                    TAB_COLORS[i],
                    fill
                );

                centeredText(
                    context, TABS[i],
                    x, 42, tabWidth - 2, INK
                );

                if (i == tab) {

                    context.fill(
                        x + 5, 54,
                        x + tabWidth - 7, 56,
                        TAB_BORDERS[i]
                    );
                }
            }

            // Category label and quest count.
            drawText(
                context,
                TABS[tab].toUpperCase(
                    java.util.Locale.ROOT
                ) + " QUESTS",
                12, 59, TAB_BORDERS[tab]
            );

            List<QuestEntry> entries = visibleQuests();

            long completed = entries.stream()
                .filter(QuestEntry::complete)
                .count();

            rightText(
                context,
                completed + "/" + entries.size()
                    + " Complete",
                W - 12, 59, INK
            );

            if (entries.isEmpty()) {

                centeredText(
                    context,
                    "No active quests.",
                    8, LIST_TOP + 35,
                    W - 16, INK
                );
            }

            // Quest rows.
            for (int i = 0; i < VISIBLE_ROWS; i++) {

                int index = scroll + i;

                if (index >= entries.size()) {
                    break;
                }

                QuestEntry quest = entries.get(index);

                int y = LIST_TOP + i * ROW_HEIGHT;

                boolean hovered = inside(
                    mx, my,
                    8, y, W - 16, ROW_HEIGHT
                );

                int rowColor = index == selected
                    ? GOLD
                    : hovered
                        ? 0xFFFFEAB1
                        : i % 2 == 0
                            ? 0xFFF1E7C9
                            : CREAM;

                context.fill(
                    8, y, W - 8,
                    y + ROW_HEIGHT - 1,
                    rowColor
                );

                if (index == selected) {
                    drawCursor(context, 12, y + 4);
                }

                // Colored objective marker.
                context.fill(
                    24, y + 4,
                    34, y + 14, INK
                );

                context.fill(
                    25, y + 5,
                    33, y + 13,
                    objectiveColor(quest)
                );

                String title = textRenderer.trimToWidth(
                    quest.title(), 237
                );

                drawText(
                    context, title,
                    40, y + 5, INK
                );

                drawProgress(
                    context, quest,
                    282, y + 4, 58
                );

                String progress = quest.claimed()
                    ? "CLAIMED"
                    : quest.progress()
                        + "/" + quest.required();

                rightText(
                    context,
                    textRenderer.trimToWidth(progress, 64),
                    W - 12, y + 5,
                    quest.complete()
                        ? 0xFF407B42
                        : INK
                );
            }

            // Scroll position for larger quest lists.
            if (entries.size() > VISIBLE_ROWS) {

                rightText(
                    context,
                    (scroll + 1) + "-"
                        + Math.min(
                            scroll + VISIBLE_ROWS,
                            entries.size()
                        )
                        + " / " + entries.size(),
                    W - 12, 154, INK
                );
            }

            // Blue dialogue panel.
            panel(
                context,
                8, DETAILS_TOP,
                W - 16, H - DETAILS_TOP - 7,
                BLUE, LIGHT_BLUE, WHITE
            );

            QuestEntry quest = selectedQuest();

            if (quest != null) {

                drawText(
                    context,
                    textRenderer.trimToWidth(
                        quest.title(), W - 36
                    ),
                    16, DETAILS_TOP + 7, BLUE
                );

                String description =
                    quest.description() == null
                        ? ""
                        : quest.description();

                var lines = textRenderer.wrapLines(
                    Text.literal(description),
                    W - 36
                );

                for (int i = 0;
                        i < Math.min(2, lines.size());
                        i++) {

                    context.drawText(
                        textRenderer,
                        lines.get(i),
                        16,
                        DETAILS_TOP + 19 + i * 10,
                        INK,
                        false
                    );
                }

                drawText(
                    context,
                    "Progress: " + quest.progress()
                        + "/" + quest.required(),
                    16, ACTION_Y + 7, INK
                );

                boolean enabled =
                    !quest.claimed()
                    && (quest.complete()
                        || quest.retrieval());

                boolean hovered = inside(
                    mx, my,
                    ACTION_X, ACTION_Y,
                    ACTION_W, ACTION_H
                );

                int actionColor = enabled
                    ? hovered
                        ? 0xFFB9E7A7
                        : TAB_COLORS[0]
                    : DISABLED;

                panel(
                    context,
                    ACTION_X, ACTION_Y,
                    ACTION_W, ACTION_H,
                    enabled ? TAB_BORDERS[0] : BLUE,
                    enabled ? TAB_LIGHT[0] : LIGHT_BLUE,
                    actionColor
                );

                String label = quest.claimed()
                    ? "CLAIMED"
                    : quest.complete()
                        ? "CLAIM REWARD"
                        : quest.retrieval()
                            ? "TURN IN"
                            : "IN PROGRESS";

                centeredText(
                    context, label,
                    ACTION_X, ACTION_Y + 7,
                    ACTION_W, INK
                );

            } else {

                drawText(
                    context,
                    "No quest selected.",
                    16, DETAILS_TOP + 10, INK
                );
            }

        } finally {

            context.getMatrices().pop();
        }
    }

    private void changeTab(int next) {

        tab = Math.floorMod(next, TABS.length);

        selected = 0;
        scroll = 0;
    }

    private void ensureSelectionVisible() {

        if (selected < scroll) {
            scroll = selected;
        }

        if (selected >= scroll + VISIBLE_ROWS) {
            scroll = selected - VISIBLE_ROWS + 1;
        }
    }

    private void moveSelection(int amount) {

        int count = visibleQuests().size();

        if (count == 0) {
            return;
        }

        selected = Math.max(
            0, Math.min(count - 1, selected + amount)
        );

        ensureSelectionVisible();
    }

    private void activateQuest() {

        QuestEntry quest = selectedQuest();

        if (quest == null || quest.claimed()) {
            return;
        }

        if (quest.complete()) {

            QuestJournalClient.sendAction(
                "claim", quest.id()
            );

        } else if (quest.retrieval()) {

            QuestJournalClient.sendAction(
                "turn_in", quest.id()
            );
        }
    }

    @Override
    public boolean mouseClicked(
            double mouseX, double mouseY, int button) {

        double mx = (mouseX - offsetX) / scale;
        double my = (mouseY - offsetY) / scale;

        if (button == 0) {

            if (inside(
                    mx, my,
                    ESC_X, ESC_Y, ESC_W, ESC_H)) {

                close();
                return true;
            }

            int tabWidth = (W - 16) / 3;

            for (int i = 0; i < 3; i++) {

                if (inside(
                        mx, my,
                        8 + i * tabWidth, 35,
                        tabWidth - 2, 23)) {

                    changeTab(i);
                    return true;
                }
            }

            if (inside(
                    mx, my,
                    8, LIST_TOP,
                    W - 16,
                    ROW_HEIGHT * VISIBLE_ROWS)) {

                int index = scroll
                    + (int)(my - LIST_TOP) / ROW_HEIGHT;

                if (index < visibleQuests().size()) {
                    selected = index;
                }

                return true;
            }

            if (inside(
                    mx, my,
                    ACTION_X, ACTION_Y,
                    ACTION_W, ACTION_H)) {

                activateQuest();
                return true;
            }
        }

        return super.mouseClicked(
            mouseX, mouseY, button
        );
    }

    @Override
    public boolean mouseScrolled(
            double mouseX, double mouseY,
            double horizontalAmount,
            double verticalAmount) {

        if (verticalAmount != 0) {

            moveSelection(
                verticalAmount > 0 ? -1 : 1
            );

            return true;
        }

        return false;
    }

    @Override
    public boolean keyPressed(
            int keyCode, int scanCode, int modifiers) {

        switch (keyCode) {

            case 262:
                changeTab(tab + 1);
                return true;

            case 263:
                changeTab(tab - 1);
                return true;

            case 264:
                moveSelection(1);
                return true;

            case 265:
                moveSelection(-1);
                return true;

            case 257:
            case 335:
                activateQuest();
                return true;

            case 82:
                QuestJournalClient.sendAction(
                    "refresh", ""
                );
                return true;

            default:
                return super.keyPressed(
                    keyCode, scanCode, modifiers
                );
        }
    }

    @Override
    public void renderBackground(
            DrawContext context,
            int mouseX,
            int mouseY,
            float delta) {

        // Intentionally empty.
        // No blur, darkening or fullscreen background.
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
