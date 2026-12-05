package com.cobbleverse.quests.client;

import com.cobbleverse.quests.network.QuestJournalNetworking.QuestEntry;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.List;

public final class QuestJournalScreen extends Screen {

    private static final int RED = 0xFFB83232;
    private static final int DARK_RED = 0xFF702424;
    private static final int CREAM = 0xFFFFF3D5;
    private static final int GOLD = 0xFFE8B85D;
    private static final int INK = 0xFF302B28;
    private static final int GREEN = 0xFF58B86C;

    private static final String[] TABS = {
        "Daily", "Weekly", "Event"
    };

    private List<QuestEntry> quests;

    private int tab = 0;
    private int selected = 0;
    private int scroll = 0;

    private int left;
    private int top;
    private int panelWidth;
    private int panelHeight;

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
            0, Math.min(scroll, count - 5)
        );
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

        panelWidth = Math.min(width - 16, 420);
        panelHeight = Math.min(height - 12, 238);

        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
    }

    private void panel(
            DrawContext context,
            int x, int y, int w, int h,
            int color) {

        context.fill(
            x, y, x + w, y + h, DARK_RED
        );

        context.fill(
            x + 2, y + 2,
            x + w - 2, y + h - 2,
            GOLD
        );

        context.fill(
            x + 4, y + 4,
            x + w - 4, y + h - 4,
            color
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

    private int rowHeight() {
        return Math.max(12,
            Math.min(19, (panelHeight - 116) / 5));
    }

    private int listTop() {
        return top + 54;
    }

    private int detailsTop() {
        return listTop() + rowHeight() * 5 + 5;
    }

    @Override
    public void render(
            DrawContext context,
            int mouseX, int mouseY, float delta) {

        context.fill(0, 0, width, height, RED);

        for (int y = 0; y < height; y += 12) {
            context.fill(
                0, y, width, y + 5,
                0xFFCA4940
            );
        }

        panel(context, left, top,
            panelWidth, panelHeight, CREAM);

        context.fill(
            left + 4, top + 4,
            left + panelWidth - 4, top + 27,
            RED
        );

        drawText(context, "QUEST JOURNAL",
            left + 13, top + 12, CREAM);

        drawText(context, "ESC",
            left + panelWidth - 31,
            top + 12, CREAM);

        int tabWidth = (panelWidth - 16) / 3;

        for (int i = 0; i < 3; i++) {

            int x = left + 8 + i * tabWidth;

            panel(context, x, top + 30,
                tabWidth - 2, 20,
                i == tab ? GOLD : CREAM);

            context.drawCenteredTextWithShadow(
                textRenderer,
                Text.literal(TABS[i]),
                x + (tabWidth - 2) / 2,
                top + 36,
                INK
            );
        }

        List<QuestEntry> entries = visibleQuests();

        if (entries.isEmpty()) {
            drawText(context,
                "No active quests.",
                left + 16, listTop() + 10, INK);
        }

        int rh = rowHeight();

        for (int i = 0; i < 5; i++) {

            int index = scroll + i;

            if (index >= entries.size()) {
                break;
            }

            QuestEntry quest = entries.get(index);

            int y = listTop() + i * rh;

            if (index == selected) {

                context.fill(
                    left + 8, y,
                    left + panelWidth - 8,
                    y + rh - 1,
                    0xFFF2D99C
                );

                drawText(context, ">",
                    left + 11, y + 3, INK);
            }

            int barWidth = 54;
            int barX = left + panelWidth - 75;

            String title = textRenderer.trimToWidth(
                quest.title(),
                panelWidth - 110
            );

            drawText(context, title,
                left + 24, y + 3, INK);

            float progress = Math.min(1.0f,
                Math.max(0.0f,
                    (float) quest.progress()
                    / Math.max(1, quest.required())
                )
            );

            context.fill(
                barX, y + 3,
                barX + barWidth, y + 10, INK
            );

            context.fill(
                barX + 1, y + 4,
                barX + barWidth - 1, y + 9,
                0xFFD5C8AC
            );

            context.fill(
                barX + 1, y + 4,
                barX + 1
                    + (int)((barWidth - 2) * progress),
                y + 9, GREEN
            );

            if (quest.claimed()) {
                drawText(context, "OK",
                    barX + barWidth + 3,
                    y + 3, INK);
            }
        }

        int dy = detailsTop();
        int dh = top + panelHeight - dy - 7;

        panel(context, left + 7, dy,
            panelWidth - 14, dh, CREAM);

        QuestEntry quest = selectedQuest();

        if (quest != null) {

            drawText(context,
                textRenderer.trimToWidth(
                    quest.title(), panelWidth - 36),
                left + 15, dy + 7, DARK_RED);

            String description =
                quest.description() == null
                    ? "" : quest.description();

            drawText(context,
                textRenderer.trimToWidth(
                    description, panelWidth - 36),
                left + 15, dy + 18, INK);

            drawText(context,
                "Progress: " + quest.progress()
                    + "/" + quest.required(),
                left + 15, dy + 29, INK);

            int bx = left + panelWidth - 112;
            int by = top + panelHeight - 28;

            boolean enabled =
                !quest.claimed()
                && (quest.complete() || quest.retrieval());

            panel(context, bx, by, 100, 19,
                enabled ? GOLD : 0xFFD5C8AC);

            String label = quest.claimed()
                ? "CLAIMED"
                : quest.complete()
                    ? "CLAIM REWARD"
                    : quest.retrieval()
                        ? "TURN IN"
                        : "IN PROGRESS";

            drawText(context, label,
                bx + (100 - textRenderer.getWidth(label)) / 2,
                by + 6, INK);
        }

    }

    private void changeTab(int next) {
        tab = Math.floorMod(next, TABS.length);
        selected = 0;
        scroll = 0;
    }

    private void moveSelection(int amount) {

        int count = visibleQuests().size();

        if (count == 0) {
            return;
        }

        selected = Math.max(
            0, Math.min(count - 1, selected + amount)
        );

        if (selected < scroll) {
            scroll = selected;
        }

        if (selected >= scroll + 5) {
            scroll = selected - 4;
        }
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

        if (button == 0) {

            int tw = (panelWidth - 16) / 3;

            if (mouseY >= top + 30
                    && mouseY < top + 50
                    && mouseX >= left + 8
                    && mouseX < left + 8 + tw * 3) {

                changeTab(
                    (int)(mouseX - left - 8) / tw
                );

                return true;
            }

            if (mouseX >= left + 8
                    && mouseX < left + panelWidth - 8
                    && mouseY >= listTop()
                    && mouseY < listTop() + rowHeight() * 5) {

                int index = scroll
                    + (int)(mouseY - listTop()) / rowHeight();

                if (index < visibleQuests().size()) {
                    selected = index;
                }

                return true;
            }

            if (mouseX >= left + panelWidth - 112
                    && mouseX < left + panelWidth - 12
                    && mouseY >= top + panelHeight - 28
                    && mouseY < top + panelHeight - 9) {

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
            moveSelection(verticalAmount > 0 ? -1 : 1);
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
    // Custom Quest Journal draws its own background.
}

@Override
public boolean shouldPause() {
    return false;
}
}
