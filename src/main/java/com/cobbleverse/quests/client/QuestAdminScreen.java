
package com.cobbleverse.quests.client;

import com.cobbleverse.quests.config.QuestDefinition;
import com.cobbleverse.quests.network.QuestAdminNetworking;
import com.cobbleverse.quests.network.QuestAdminNetworking.AdminData;
import com.cobbleverse.quests.network.QuestAdminNetworking.AdminRequestPayload;
import com.cobbleverse.quests.network.QuestAdminNetworking.AdminEditPayload;
import com.cobbleverse.quests.network.QuestAdminNetworking.AdminEditRequest;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Locale;

public final class QuestAdminScreen extends Screen {

    private static final int W = 420;
    private static final int H = 390;
    private com.cobbleverse.quests.config.JournalTitles titles = com.cobbleverse.quests.config.JournalTitles.DEFAULT;
private int dailyQuestCount = 5;
private int weeklyQuestCount = 10;
    public int dailyQuestCount() {
    return dailyQuestCount;
}

public int weeklyQuestCount() {
    return weeklyQuestCount;
}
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

    private static final int LIST_TOP = 84;
    private static final int ROW_HEIGHT = 16;
    private static final int VISIBLE_ROWS = 5;
    private static final int DETAILS_TOP = 178;

    private static final int CREATE_X = 320;
    private static final int CREATE_Y = 62;
    private static final int CREATE_W = 92;
    private static final int CREATE_H = 16;

    private static final int ACTION_X = 16;
    private static final int ACTION_Y = 262;
    private static final int ACTION_W = 94;
    private static final int ACTION_H = 20;
    private static final int ACTION_STEP = 98;

    private static final long REQUEST_COOLDOWN =
        600_000_000L;

    private static final long REQUEST_TIMEOUT =
        5_000_000_000L;

    private List<QuestDefinition> quests;
    private List<String> activeIds = List.of();

    private int tab = 0;
    private int selected = 0;
    private int scroll = 0;

    private float scale = 1.0f;
    private float offsetX;
    private float offsetY;

    private String statusMessage = "Ready.";
    private boolean statusSuccess = true;

    private boolean awaitingResponse = false;
    private boolean refreshRequired = false;

    private long lastRequest = System.nanoTime();
    private long requestStarted = 0L;

    private String confirmationAction = "";
    private String confirmationId = "";
    private String confirmationTitle = "";
    private String confirmationRevision = "";


    public QuestAdminScreen(
            List<QuestDefinition> quests) {

        super(Text.literal("Quest Administration"));

        this.quests = List.copyOf(quests);

        // Prepare the server's Pokemon catalog
        // for advanced objective editing.
        //
        // Reuse an existing completed catalog
        // and avoid duplicate active requests.

        QuestSpeciesClient.ensureCatalog();
    }


    public void updateQuests(
            List<QuestDefinition> entries) {

        QuestDefinition previous = selectedQuest();

        quests = List.copyOf(entries);

        if (previous != null) {

            selectQuest(previous.id);
        }

        ensureSelectionVisible();
    }

    // Receive the updated configuration and
    // the result of an administrative action.

public void requireRefresh() {

    awaitingResponse = false;
    refreshRequired = true;

    lastRequest = System.nanoTime();

    statusMessage =
        "Press R to refresh the quest pool.";

    statusSuccess = false;
}
    
    public void applyAdminData(AdminData data) {
        if (data.titles() != null && data.titles().valid()) titles = data.titles();
if (data.dailyQuestCount() >= 1
        && data.dailyQuestCount() <= 100) {
    dailyQuestCount = data.dailyQuestCount();
}

if (data.weeklyQuestCount() >= 1
        && data.weeklyQuestCount() <= 100) {
    weeklyQuestCount = data.weeklyQuestCount();
}
        activeIds = data.activeIds() == null ? List.of() : List.copyOf(data.activeIds());
        updateQuests(data.quests());

        awaitingResponse = false;
        refreshRequired = false;

        clearConfirmation();

        if (data.selectedQuestId() != null
                && !data.selectedQuestId().isBlank()) {

            selectQuest(data.selectedQuestId());
        }

        if (data.message() != null
                && !data.message().isBlank()) {

            statusMessage = data.message();
            statusSuccess = data.success();

        } else {

            statusMessage = "Quest pool refreshed.";
            statusSuccess = true;
        }

        ensureSelectionVisible();
    }

    private void selectQuest(String id) {

        if (id == null || id.isBlank()) {

            return;
        }

        QuestDefinition found = quests.stream()
            .filter(q -> id.equals(q.id))
            .findFirst()
            .orElse(null);

        if (found == null) {

            return;
        }

        for (int i = 0; i < TABS.length; i++) {

            if (TABS[i].equalsIgnoreCase(
                    found.period)) {

                tab = i;
                break;
            }
        }

        List<QuestDefinition> visible =
            visibleQuests();

        for (int i = 0; i < visible.size(); i++) {

            if (id.equals(visible.get(i).id)) {

                selected = i;
                break;
            }
        }

        ensureSelectionVisible();
    }

    public List<String> availableCategories() {

        return quests.stream()
            .filter(q -> q != null)
            .map(q -> q.category)
            .filter(category ->
                category != null
                    && !category.isBlank()
                    && category.length() <= 64
            )
            .filter(category ->
                category.chars().noneMatch(
                    c -> Character.isISOControl(c)
                        || c == 0x00A7
                )
            )
            .distinct()
            .sorted(String.CASE_INSENSITIVE_ORDER)
            .toList();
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

    private void drawButton(
            DrawContext context,
            String label,
            int x, int y, int w, int h,
            int fill,
            boolean enabled,
            double mx, double my) {

        boolean hovered = enabled
            && inside(mx, my, x, y, w, h);

        panel(
            context,
            x, y, w, h,
            QuestUiStyle.shade(enabled ? fill : DISABLED, 0.65f),
            QuestUiStyle.shade(enabled ? fill : DISABLED, 1.15f),
            !enabled ? DISABLED : hovered ? QuestUiStyle.shade(fill, 1.08f) : fill
        );

        centeredText(
            context,
            QuestUiStyle.fit(textRenderer, label, w - 8),
            x,
            y + (h - 8) / 2,
            w,
            enabled ? INK : 0xFF777D79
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

    // Prevent rapid repeated clicks and
    // simultaneous administrative requests.

    private boolean requestAvailable() {

        return !awaitingResponse
            && System.nanoTime() - lastRequest
                >= REQUEST_COOLDOWN;
    }

    private boolean mutationsAvailable() {

        return requestAvailable()
            && !refreshRequired
            && ClientPlayNetworking.canSend(
                AdminEditPayload.ID
            );
    }

    private void beginRequest() {

        lastRequest = System.nanoTime();
        requestStarted = lastRequest;

        awaitingResponse = true;

        statusMessage = "Waiting for server...";
        statusSuccess = true;
    }

    private void setError(String message) {

        statusMessage = message;
        statusSuccess = false;
    }

    @Override
    public void tick() {

        super.tick();

        if (awaitingResponse
                && System.nanoTime() - requestStarted
                    >= REQUEST_TIMEOUT) {

            awaitingResponse = false;
            refreshRequired = true;

            setError(
                "No response. Press R to refresh "
                    + "before making another change."
            );
        }
    }

    private void requestRefresh() {

        if (!requestAvailable()) {

            return;
        }

        if (!ClientPlayNetworking.canSend(
                AdminRequestPayload.ID)) {

            setError(
                "Admin networking is unavailable."
            );

            return;
        }

        beginRequest();

        ClientPlayNetworking.send(
            new AdminRequestPayload("refresh")
        );
    }

    private void sendMutation(
            String action,
            String id,
            String period,
            String revision) {

        if (!mutationsAvailable()) {

            return;
        }

        AdminEditRequest request =
            new AdminEditRequest(
                action,
                id,
                period,
                revision,
                null
            );

        beginRequest();

        ClientPlayNetworking.send(
            QuestAdminNetworking.editPayload(request)
        );
    }

    private void createQuest() {

        sendMutation(
            "create",
            "",
            TABS[tab].toLowerCase(Locale.ROOT),
            ""
        );
    }

    private void duplicateQuest() {

        QuestDefinition quest = selectedQuest();

        if (quest == null) {

            return;
        }

        sendMutation(
            "duplicate",
            quest.id,
            quest.period,
            QuestAdminNetworking.revision(quest)
        );
    }

    // The actual editing screen is added
    // during Step 25D.

private void openEditor() {

    QuestDefinition quest = selectedQuest();

    if (quest == null
            || !mutationsAvailable()
            || client == null) {

        return;
    }

    client.setScreen(
        new QuestEditScreen(this, quest)
    );
}

    private void openConfirmation(
            String action,
            QuestDefinition quest) {

        if (quest == null
                || !mutationsAvailable()) {

            return;
        }

        confirmationAction = action;
        confirmationId = quest.id;
        confirmationTitle = quest.title;

        confirmationRevision =
            QuestAdminNetworking.revision(quest);
    }

    private boolean hasConfirmation() {

        return !confirmationAction.isBlank();
    }

    private void clearConfirmation() {

        confirmationAction = "";
        confirmationId = "";
        confirmationTitle = "";
        confirmationRevision = "";
    }

    private void confirmAction() {

        String action = confirmationAction;
        String id = confirmationId;
        String revision = confirmationRevision;

        clearConfirmation();

        sendMutation(
            action,
            id,
            "",
            revision
        );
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

            context.drawText(textRenderer,Text.literal("QUEST ADMINISTRATION").formatted(net.minecraft.util.Formatting.BOLD),34,13,0xFFFFFFFF,false);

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

            drawButton(context,"QUEST SETTINGS",258,8,118,19,GOLD,mutationsAvailable(),mx,my);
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
                    context, TABS[i] + (i < 2
    ? " " + activeCount(i) + "/"
        + (i == 0 ? dailyQuestCount : weeklyQuestCount)
    : ""),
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
                12, 66, TAB_BORDERS[tab]
            );

            rightText(
                context,
                enabled + "/" + entries.size()
                    + " ENABLED",
                198, 66, INK
            );

            drawButton(
                context,
                "+ CREATE QUEST",
                CREATE_X, CREATE_Y,
                CREATE_W, CREATE_H,
                GREEN,
                mutationsAvailable(),
                mx, my
            );

            drawButton(context,"DUPLICATE",246,62,70,16,LIGHT_BLUE,selectedQuest()!=null && mutationsAvailable(),mx,my);
            if (entries.isEmpty()) {

                centeredText(
                    context,
                    "No quests in this category.",
                    8, LIST_TOP + 32,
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

                    drawCursor(context, 12, y + 3);
                }

                context.fill(
                    24, y + 3,
                    34, y + 13, INK
                );

                context.fill(
                    25, y + 4,
                    33, y + 12,
                    objectiveColor(quest)
                );

                drawText(
                    context,
                    trim(quest.title, 270),
                    40, y + 4, INK
                );

                rightText(
                    context,
                    questStatus(quest),
                    404, y + 4,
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
                408, 167,
                refreshRequired ? DARK_RED : INK
            );

            drawDetails(context, mx, my);

            if (hasConfirmation()) {

                drawConfirmation(
                    context, mx, my
                );
            }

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
        boolean available = quest != null && mutationsAvailable();
        if (quest != null) {
            context.drawText(textRenderer, Text.literal(QuestUiStyle.fit(textRenderer,quest.title,350)).formatted(net.minecraft.util.Formatting.BOLD),16,185,0xFFFFFFFF,false);
            drawText(context, QuestUiStyle.fit(textRenderer,quest.description == null ? "" : quest.description.replace('\n',' ').replace('\r',' '),380),16,196,INK);
            context.getMatrices().push();
            context.getMatrices().translate(16,211,0);
            context.getMatrices().scale(.75f,.75f,1);
            drawText(context, QuestUiStyle.fit(textRenderer,"ID: " + quest.id + " | Weight: " + quest.selectionWeight,506),0,0,INK);
            context.getMatrices().pop();
            panel(context,16,221,388,30,BLUE,0xFFC5E5F3,CREAM);
            context.drawText(textRenderer,Text.literal("OBJECTIVE").formatted(net.minecraft.util.Formatting.BOLD),23,226,INK,false);
            drawText(context,QuestUiStyle.fit(textRenderer,objectiveSummary(quest),374),23,237,INK);
            panel(context,16,254,388,40,BLUE,0xFFC5E5F3,CREAM);
            context.drawText(textRenderer,Text.literal("REWARDS").formatted(net.minecraft.util.Formatting.BOLD),23,259,INK,false);
            int rx=23, shown=0;
            if(quest.rewardCommands!=null) for(String raw:quest.rewardCommands){
                if(shown>=3 || rx>300) break;
                String label="Custom reward";
                if(QuestAdminNetworking.isSimpleItemReward(raw)){
                    String[] parts=raw.trim().replaceFirst("^/", "").split("\\s+");
                    var key=net.minecraft.util.Identifier.tryParse(parts[2]);
                    if(key!=null && net.minecraft.registry.Registries.ITEM.containsId(key)){
                        context.drawItem(net.minecraft.registry.Registries.ITEM.get(key).getDefaultStack(),rx,270);
                        rx+=18;
                    }
                    label=QuestUiStyle.itemName(parts[2])+" x"+(parts.length==4?parts[3]:"1");
                }
                label=QuestUiStyle.fit(textRenderer,label,90);
                drawText(context,label,rx,274,INK);rx+=textRenderer.getWidth(label)+8;shown++;
            }
            if(quest.rewardCommands==null || quest.rewardCommands.isEmpty()) drawText(context,"None",23,274,INK);
            else if(shown<quest.rewardCommands.size()) drawText(context,"+"+(quest.rewardCommands.size()-shown)+" more",Math.min(rx,350),274,INK);

        } else centeredText(context,"Select or create a quest.",12,200,W-24,INK);
        drawButton(context,"EDIT DETAILS",16,298,94,20,LIGHT_BLUE,available,mx,my);
        drawButton(context,"OBJECTIVE",114,298,94,20,LIGHT_BLUE,available,mx,my);
        drawButton(context,"REWARDS",212,298,94,20,LIGHT_BLUE,available,mx,my);
        drawButton(context,"WEIGHT",310,298,94,20,LIGHT_BLUE,available && !"event".equals(quest.period),mx,my);
        drawButton(context,quest!=null && "retrieval".equals(quest.objective)?"EDIT QUEST ITEM":"ADD QUEST ITEM",16,321,192,20,GOLD,available,mx,my);
        drawButton(context,"SCHEDULE",212,321,192,20,GOLD,available && "event".equals(quest.period),mx,my);
        drawButton(context,quest!=null && quest.enabled?"DISABLE":"ENABLE",16,344,124,20,quest!=null && quest.enabled?TAB_COLORS[2]:GREEN,available,mx,my);
        drawButton(context,"FORCE ACTIVE",148,344,124,20,GOLD,available && quest.enabled && !activeIds.contains(quest.id) && !"event".equals(quest.period),mx,my);
        drawButton(context,"DELETE",280,344,124,20,0xFFF3A29A,available && !quest.enabled,mx,my);
        drawText(context,trim(statusMessage,380),16,370,statusSuccess?0xFF315D37:0xFF922E27);
    }

    private long activeCount(int index) {
        return quests.stream().filter(q -> TABS[index].equalsIgnoreCase(q.period) && activeIds.contains(q.id)).count();
    }
    private String questStatus(QuestDefinition q) {
        if (!q.enabled) return "DISABLED";
        if (activeIds.contains(q.id)) return "ACTIVE";
        if ("event".equals(q.period)) {
            try {
                long now=System.currentTimeMillis();
                if (now < com.cobbleverse.quests.data.QuestSchedule.eventStart(q)) return "UPCOMING";
                if (now >= com.cobbleverse.quests.data.QuestSchedule.eventEnd(q)) return "EXPIRED";
            } catch (RuntimeException ignored) { return "INVALID"; }
        }
        return "ENABLED";
    }
    public static String objectiveSummary(QuestDefinition q) {
        if ("retrieval".equals(q.objective)) return q.itemRequirements == null ? "Turn in items" : q.itemRequirements.stream().filter(java.util.Objects::nonNull).map(r -> QuestUiStyle.itemName(r.itemId)+" x"+r.amount).collect(java.util.stream.Collectors.joining(", "));
        String base=switch(q.objective) {case "catch_any","catch_species","catch_type" -> "Catch "+q.required+" Pokemon"; case "battle_win" -> "Win "+q.required+" battles"; case "walk_blocks" -> "Walk "+q.required+" blocks"; case "block_break" -> "Break "+q.required+" blocks"; default -> q.objective+" x"+q.required;};
        if(q.conditions!=null && !q.conditions.isEmpty()) return base+": "+q.conditions.stream().filter(java.util.Objects::nonNull).map(g -> g.kind+" ("+String.join(" OR ",g.values)+")").collect(java.util.stream.Collectors.joining("ALL".equals(q.matchMode)?" AND ":" OR "));
        return q.target==null || "*".equals(q.target)?base:base+": "+q.target;
    }
    private String rewardSummary(QuestDefinition q) {
        if(q.rewardCommands==null || q.rewardCommands.isEmpty()) return "None";
        return q.rewardCommands.stream().map(raw -> {if(!QuestAdminNetworking.isSimpleItemReward(raw)) return "Custom reward"; String[] p=raw.trim().replaceFirst("^/", "").split("\\s+"); return QuestUiStyle.itemName(p[2])+" x"+(p.length==4?p[3]:"1");}).collect(java.util.stream.Collectors.joining(", "));
    }

    // FireRed-styled confirmation overlay.

    private void drawConfirmation(
            DrawContext context,
            double mx, double my) {

        context.fill(
            4, 4, W - 4, H - 4,
            0x88000000
        );

        panel(
            context,
            55, 76, 310, 116,
            INK, DARK_RED, CREAM
        );

        context.fill(
            59, 80, 361, 101, RED
        );

        String heading = switch (
                confirmationAction) {

            case "delete" -> "DELETE QUEST";
            case "disable" -> "DISABLE QUEST";
            case "enable" -> "ENABLE QUEST";
            default -> "CONFIRM CHANGE";
        };

        centeredText(
            context,
            heading,
            59, 87, 302, WHITE
        );

        centeredText(
            context,
            trim(confirmationTitle, 280),
            63, 109, 294, INK
        );

        if ("delete".equals(confirmationAction)) {

            centeredText(
                context,
                "This removes the quest definition.",
                63, 125, 294, INK
            );

            centeredText(
                context,
                "Existing player progress is retained.",
                63, 137, 294, INK
            );

        } else if (
                "disable".equals(confirmationAction)) {

            centeredText(
                context,
                "Players may lose access to this quest.",
                63, 125, 294, INK
            );

            centeredText(
                context,
                "Existing progress will be retained.",
                63, 137, 294, INK
            );

        } else {

            centeredText(
                context,
                "Make this quest available again?",
                63, 125, 294, INK
            );

            centeredText(
                context,
                "Normal rotation rules still apply.",
                63, 137, 294, INK
            );
        }

        drawButton(
            context,
            "CANCEL",
            70, 160, 130, 22,
            CREAM,
            true,
            mx, my
        );

        drawButton(
            context,
            "CONFIRM",
            220, 160, 130, 22,
            "delete".equals(confirmationAction)
                ? 0xFFF3A29A : GREEN,
            mutationsAvailable(),
            mx, my
        );
    }

    @Override
    public boolean mouseClicked(
            double mouseX, double mouseY,
            int button) {

        if (button != 0) {

            if (hasConfirmation()) {

                return true;
            }

            return super.mouseClicked(
                mouseX, mouseY, button
            );
        }

        double mx = (mouseX - offsetX) / scale;
        double my = (mouseY - offsetY) / scale;

        // Modal confirmation blocks interaction
        // with the underlying quest journal.

        if (hasConfirmation()) {

            if (inside(mx, my, 70, 160, 130, 22)) {

                clearConfirmation();

            } else if (
                    inside(mx, my, 220, 160, 130, 22)
                    && mutationsAvailable()) {

                confirmAction();
            }

            return true;
        }

        if (inside(mx, my, 380, 8, 32, 19)) {

            close();
            return true;
        }

        if (awaitingResponse) {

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
                CREATE_X, CREATE_Y,
                CREATE_W, CREATE_H)) {

            if (mutationsAvailable()) {

                createQuest();
            }

            return true;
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

        if (inside(mx, my, 340, 164, 72, 14)) {

            requestRefresh();
            return true;
        }

        QuestDefinition quest = selectedQuest();

        if (inside(mx,my,258,8,118,19)) { if(mutationsAvailable() && client!=null) client.setScreen(new QuestSettingsScreen(this,null,"save_titles",titles)); return true; }
        if (inside(mx,my,246,62,70,16)) { if(quest!=null && mutationsAvailable()) duplicateQuest(); return true; }
        if (quest!=null && mutationsAvailable() && client!=null) {
            if(inside(mx,my,16,298,94,20)) {openEditor();return true;}
            if(inside(mx,my,114,298,94,20)) {client.setScreen(new QuestObjectiveScreen(this,quest));return true;}
            if(inside(mx,my,212,298,94,20)) {client.setScreen(new QuestItemEditor(this,quest,true));return true;}
            if(inside(mx,my,310,298,94,20) && !"event".equals(quest.period)) {client.setScreen(new QuestSettingsScreen(this,quest,"save_weight",titles));return true;}
            if(inside(mx,my,16,321,192,20)) {client.setScreen(new QuestItemEditor(this,quest,false));return true;}
            if(inside(mx,my,212,321,192,20) && "event".equals(quest.period)) {client.setScreen(new QuestSettingsScreen(this,quest,"save_schedule",titles));return true;}
            if(inside(mx,my,16,344,124,20)) {openConfirmation(quest.enabled?"disable":"enable",quest);return true;}
            if(inside(mx,my,148,344,124,20) && quest.enabled && !activeIds.contains(quest.id) && !"event".equals(quest.period)) {sendMutation("force_activate",quest.id,quest.period,QuestAdminNetworking.revision(quest));return true;}
            if(inside(mx,my,280,344,124,20) && !quest.enabled) {openConfirmation("delete",quest);return true;}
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

        if (hasConfirmation()
                || awaitingResponse) {

            return true;
        }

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

        if (hasConfirmation()) {

            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {

                clearConfirmation();

            } else if (
                    keyCode == GLFW.GLFW_KEY_ENTER
                    && mutationsAvailable()) {

                confirmAction();
            }

            return true;
        }

        if (awaitingResponse
                && keyCode != GLFW.GLFW_KEY_ESCAPE) {

            return true;
        }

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

case GLFW.GLFW_KEY_O -> {

    QuestDefinition quest = selectedQuest();

    if (quest != null
            && mutationsAvailable()
            && client != null) {

        client.setScreen(
            new QuestObjectiveScreen(
                this,
                quest
            )
        );
    }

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
