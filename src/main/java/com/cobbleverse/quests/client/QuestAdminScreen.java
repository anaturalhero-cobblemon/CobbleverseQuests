
package com.cobbleverse.quests.client;

import com.cobbleverse.quests.config.QuestDefinition;
import com.cobbleverse.quests.network.QuestAdminNetworking.AdminRequestPayload;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Locale;

public final class QuestAdminScreen extends Screen {

    private static final int W = 420;
    private static final int H = 268;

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

    private static final int LIST_TOP = 74;
    private static final int ROW_HEIGHT = 18;
    private static final int VISIBLE_ROWS = 5;
    private static final int DETAILS_TOP = 178;

    private List<QuestDefinition> quests;

    private int tab = 0;
    private int selected = 0;
    private int scroll = 0;

    private float scale = 1.0f;
    private float offsetX;
    private float offsetY;

    public QuestAdminScreen(
            List<QuestDefinition> quests) {

        super(Text.literal("Quest Administration"));

        this.quests = List.copyOf(quests);
    }

    public void updateQuests(
            List<QuestDefinition> entries) {

        QuestDefinition previous = selectedQuest();

        quests = List.copyOf(entries);

        List<QuestDefinition> visible =
            visibleQuests();

        if (previous != null) {

            for (int i = 0; i < visible.size(); i++) {

                if (previous.id.equals(
                        visible.get(i).id)) {

                    selected = i;
                    break;
                }
            }
        }

        ensureSelectionVisible();
    }

    private List<QuestDefinition> visibleQuests() {

        return quests.stream()
            .filter(q ->
                TABS[tab].equalsIgnoreCase(q.period))
            .toList();
    }

    private QuestDefinition selectedQuest() {

        List<QuestDefinition> entries =
            visibleQuests();

        if (entries.isEmpty()
                || selected < 0
                || selected >= entries.size()) {

            return null;
        }

        return entries.get(selected);
    }

    private void ensureSelectionVisible() {

        int size = visibleQuests().size();

        selected = Math.max(
            0, Math.min(selected, size - 1)
        );

        if (selected < scroll) {

            scroll = selected;
        }

        if (selected >= scroll + VISIBLE_ROWS) {

            scroll = selected - VISIBLE_ROWS + 1;
        }

        scroll = Math.max(
            0,
            Math.min(
                scroll,
                size - VISIBLE_ROWS
            )
        );
    }

    private void changeTab(int next) {

        tab = Math.max(0, Math.min(2, next));

        selected = 0;
        scroll = 0;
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
            Math.round(offsetX * pixelRatio)
                / pixelRatio
        );

        offsetY = (float)(
            Math.round(offsetY * pixelRatio)
                / pixelRatio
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
            context,
            value,
            right - textRenderer.getWidth(value),
            y, color
        );
    }

    private String trim(
            String value, int maxWidth) {

        return textRenderer.trimToWidth(
            value == null ? "" : value,
            maxWidth
        );
    }

    private void drawPokeball(
            DrawContext context,
            int x, int y) {

        int[] inset = {
            5, 3, 2, 1, 1, 0, 0, 0,
            0, 0, 0, 1, 1, 2, 3, 5
        };

        for (int row = 0; row < 16; row++) {

            int left = inset[row];

            context.fill(
                x + left, y + row,
                x + 16 - left, y + row + 1,
                INK
            );

            if (row > 0 && row < 15) {

                int color = row < 7
                    ? RED
                    : row > 8
                        ? WHITE
                        : INK;

                context.fill(
                    x + left + 1, y + row,
                    x + 15 - left, y + row + 1,
                    color
                );
            }
        }

        context.fill(
            x + 5, y + 5,
            x + 11, y + 11, INK
        );

        context.fill(
            x + 6, y + 6,
            x + 10, y + 10, WHITE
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

    private int objectiveColor(
            QuestDefinition quest) {

        String objective = quest.objective == null
            ? ""
            : quest.objective.toLowerCase(Locale.ROOT);

        if (objective.startsWith("catch")) {
            return RED;
        }

        if (objective.startsWith("battle")) {
            return 0xFFE4AD3E;
        }

        if (objective.contains("walk")) {
            return BLUE;
        }

        if (objective.contains("retrieval")) {
            return GREEN;
        }

        return 0xFFA89BBA;
    }

    private void requestRefresh() {

        if (ClientPlayNetworking.canSend(
                AdminRequestPayload.ID)) {

            ClientPlayNetworking.send(
                new AdminRequestPayload("refresh")
            );
        }
    }

    @Override
    public void render(
            DrawContext context,
            int mouseX, int mouseY,
            float delta) {

        double mx = (mouseX - offsetX) / scale;
        double my = (mouseY - offsetY) / scale;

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
                context,
                "QUEST ADMINISTRATION",
                34, 13, WHITE
            );

            panel(
                context, 380, 8, 32, 19,
                INK, 0xFFE8B85D,
                inside(mx, my, 380, 8, 32, 19)
                    ? GOLD : CREAM
            );

            centeredText(
                context, "ESC",
                380, 14, 32, INK
            );

            int tabWidth = (W - 16) / 3;

            for (int i = 0; i < 3; i++) {

                int x = 8 + i * tabWidth;

                boolean hovered = inside(
                    mx, my,
                    x, 35, tabWidth - 2, 23
                );

                panel(
                    context,
                    x, 35, tabWidth - 2, 23,
                    TAB_BORDERS[i],
                    TAB_COLORS[i],
                    i == tab || hovered
                        ? TAB_COLORS[i]
                        : TAB_LIGHT[i]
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

            List<QuestDefinition> entries =
                visibleQuests();

            long enabled = entries.stream()
                .filter(q -> q.enabled)
                .count();

            drawText(
                context,
                TABS[tab].toUpperCase(Locale.ROOT)
                    + " QUEST POOL",
                12, 61, TAB_BORDERS[tab]
            );

            rightText(
                context,
                enabled + "/" + entries.size()
                    + " ENABLED",
                408, 61, INK
            );

            if (entries.isEmpty()) {

                centeredText(
                    context,
                    "No quests in this category.",
                    8, LIST_TOP + 35,
                    W - 16, INK
                );
            }

            for (int i = 0; i < VISIBLE_ROWS; i++) {

                int index = scroll + i;

                if (index >= entries.size()) {
                    break;
                }

                QuestDefinition quest =
                    entries.get(index);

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

                context.fill(
                    24, y + 4,
                    34, y + 14, INK
                );

                context.fill(
                    25, y + 5,
                    33, y + 13,
                    objectiveColor(quest)
                );

                drawText(
                    context,
                    trim(quest.title, 270),
                    40, y + 5, INK
                );

                rightText(
                    context,
                    quest.enabled
                        ? "ENABLED"
                        : "DISABLED",
                    404, y + 5,
                    quest.enabled
                        ? 0xFF407B42
                        : DARK_RED
                );
            }

            if (!entries.isEmpty()) {

                drawText(
                    context,
                    (scroll + 1) + "-"
                        + Math.min(
                            scroll + VISIBLE_ROWS,
                            entries.size()
                        )
                        + " / " + entries.size(),
                    12, 167, INK
                );
            }

            rightText(
                context,
                "R: Refresh",
                408, 167, INK
            );

            drawDetails(context, mx, my);

        } finally {

            context.getMatrices().pop();
        }
    }

    private void drawDetails(
            DrawContext context,
            double mx, double my) {

        panel(
            context,
            8, DETAILS_TOP,
            W - 16, H - DETAILS_TOP - 8,
            INK, BLUE, LIGHT_BLUE
        );

        QuestDefinition quest = selectedQuest();

        if (quest == null) {

            centeredText(
                context,
                "Select a quest to view its settings.",
                12, 200, W - 24, INK
            );

        } else {

            drawText(
                context,
                trim(quest.title, 380),
                16, 185, INK
            );

            drawText(
                context,
                trim(quest.description, 380),
                16, 197, INK
            );

            drawText(
                context,
                trim("ID: " + quest.id, 380),
                16, 209, INK
            );

            drawText(
                context,
                trim(
                    "Objective: " + quest.objective
                        + " | Required: " + quest.required,
                    380
                ),
                16, 221, INK
            );

            drawText(
                context,
                "Weight: " + quest.selectionWeight,
                16, 233, INK
            );

            String status = quest.enabled
                ? "Enabled"
                : "Disabled";

            if ("event".equalsIgnoreCase(quest.period)) {

                status += quest.eventEnd == null
                    || quest.eventEnd.isBlank()
                        ? " | Permanent"
                        : " | Timed event";
            }

            drawText(
                context,
                trim(status, 260),
                16, 245, INK
            );
        }

        panel(
            context,
            298, 235, 110, 21,
            INK, BLUE,
            inside(mx, my, 298, 235, 110, 21)
                ? GOLD : CREAM
        );

        centeredText(
            context,
            "REFRESH",
            298, 242, 110, INK
        );
    }

    @Override
    public boolean mouseClicked(
            double mouseX, double mouseY,
            int button) {

        if (button != 0) {

            return super.mouseClicked(
                mouseX, mouseY, button
            );
        }

        double mx = (mouseX - offsetX) / scale;
        double my = (mouseY - offsetY) / scale;

        if (inside(mx, my, 380, 8, 32, 19)) {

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

        for (int i = 0; i < VISIBLE_ROWS; i++) {

            if (inside(
                    mx, my,
                    8, LIST_TOP + i * ROW_HEIGHT,
                    W - 16, ROW_HEIGHT)) {

                int index = scroll + i;

                if (index < visibleQuests().size()) {

                    selected = index;
                    return true;
                }
            }
        }

        if (inside(mx, my, 298, 235, 110, 21)) {

            requestRefresh();
            return true;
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

        double mx = (mouseX - offsetX) / scale;
        double my = (mouseY - offsetY) / scale;

        if (inside(
                mx, my,
                8, LIST_TOP,
                W - 16,
                VISIBLE_ROWS * ROW_HEIGHT)) {

            if (verticalAmount > 0) {

                selected--;

            } else if (verticalAmount < 0) {

                selected++;
            }

            ensureSelectionVisible();
            return true;
        }

        return super.mouseScrolled(
            mouseX, mouseY,
            horizontalAmount,
            verticalAmount
        );
    }

    @Override
    public boolean keyPressed(
            int keyCode,
            int scanCode,
            int modifiers) {

        switch (keyCode) {

            case GLFW.GLFW_KEY_LEFT -> {

                changeTab(tab - 1);
                return true;
            }

            case GLFW.GLFW_KEY_RIGHT -> {

                changeTab(tab + 1);
                return true;
            }

            case GLFW.GLFW_KEY_UP -> {

                selected--;
                ensureSelectionVisible();
                return true;
            }

            case GLFW.GLFW_KEY_DOWN -> {

                selected++;
                ensureSelectionVisible();
                return true;
            }

            case GLFW.GLFW_KEY_R -> {

                requestRefresh();
                return true;
            }
        }

        return super.keyPressed(
            keyCode, scanCode, modifiers
        );
    }

    @Override
    public boolean shouldPause() {

        return false;
    }
}
