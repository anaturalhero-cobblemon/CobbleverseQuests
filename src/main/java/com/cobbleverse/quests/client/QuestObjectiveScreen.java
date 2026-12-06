
package com.cobbleverse.quests.client;

import com.cobbleverse.quests.config.QuestDefinition;
import com.cobbleverse.quests.config.QuestObjectiveValidator;

import com.cobbleverse.quests.client.QuestObjectiveDraft.ConditionGroup;
import com.cobbleverse.quests.client.QuestObjectiveDraft.ConditionKind;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * FireRed-style advanced quest objective editor.
 *
 * Step 27D.2 establishes the screen layout,
 * draft ownership, rendering and navigation.
 *
 * Editing controls and server save integration
 * are implemented in subsequent steps.
 */
public final class QuestObjectiveScreen extends Screen {

    // --------------------------------------------------
    // WINDOW SIZE
    // --------------------------------------------------

    private static final int W = 460;
    private static final int H = 350;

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
    private static final int GREEN = 0xFF70C35C;
    private static final int WHITE = 0xFFFFFDF1;
    private static final int DISABLED = 0xFFD5D8D4;
    private static final int MUTED = 0xFF777777;
    private static final int ROW_CREAM = 0xFFE8DFC1;

    // --------------------------------------------------
    // OBJECTIVE CONTROLS
    // --------------------------------------------------

    private static final int OBJECTIVE_X = 16;
    private static final int OBJECTIVE_Y = 90;
    private static final int OBJECTIVE_W = 316;
    private static final int OBJECTIVE_H = 22;

    private static final int REQUIRED_X = 344;
    private static final int REQUIRED_Y = 90;
    private static final int REQUIRED_W = 100;
    private static final int REQUIRED_H = 22;

    // --------------------------------------------------
    // MATCH MODE CONTROLS
    // --------------------------------------------------

    private static final int MATCH_Y = 134;
    private static final int MATCH_H = 20;

    private static final int ANY_X = 16;
    private static final int ANY_W = 210;

    private static final int ALL_X = 234;
    private static final int ALL_W = 210;

    // --------------------------------------------------
    // CONDITION GROUP LIST
    // --------------------------------------------------

    private static final int LIST_X = 16;
    private static final int LIST_Y = 160;
    private static final int LIST_W = 428;
    private static final int LIST_H = 100;

    private static final int ROW_HEIGHT = 32;
    private static final int VISIBLE_ROWS = 3;

    private static final int ADD_X = 16;
    private static final int ADD_Y = 266;
    private static final int ADD_W = 428;
    private static final int ADD_H = 20;

    // --------------------------------------------------
    // FOOTER CONTROLS
    // --------------------------------------------------

    private static final int BUTTON_Y = 314;
    private static final int BUTTON_H = 22;

    private static final int BACK_X = 16;
    private static final int BACK_W = 100;

    private static final int SAVE_X = 314;
    private static final int SAVE_W = 130;

    // --------------------------------------------------
    // SCREEN STATE
    // --------------------------------------------------

    private final Screen parent;

    private final String questTitle;

    private final QuestObjectiveDraft draft;

    private final String initializationError;

    private float scale = 1.0f;

    private float offsetX;

    private float offsetY;

    private int groupScroll;

    private boolean finished;

    // --------------------------------------------------
    // CONSTRUCTOR
    // --------------------------------------------------

    public QuestObjectiveScreen(
            Screen parent,
            QuestDefinition quest) {

        super(Text.literal("Edit Quest Objective"));

        this.parent =
            Objects.requireNonNull(parent);

        Objects.requireNonNull(
            quest,
            "Quest definition is missing."
        );

        questTitle = quest.title == null
                || quest.title.isBlank()
            ? quest.id == null
                ? "Unknown Quest"
                : quest.id
            : quest.title;

        QuestObjectiveDraft createdDraft = null;

        String error = "";

        try {

            createdDraft =
                new QuestObjectiveDraft(quest);

        } catch (IllegalArgumentException exception) {

            error = exception.getMessage() == null
                ? "Could not initialize objective draft."
                : exception.getMessage();
        }

        draft = createdDraft;

        initializationError = error;
    }

    // --------------------------------------------------
    // INITIALIZATION
    // --------------------------------------------------

    @Override
    protected void init() {

        calculateScale();

        clampScroll();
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
                Math.floor(pixelScale)
                    / pixelRatio
            );

        } else {

            scale = idealScale;
        }

        scale = Math.max(
            0.01f,
            scale
        );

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

    private int screenX(int x) {

        return Math.round(
            offsetX + x * scale
        );
    }

    private int screenY(int y) {

        return Math.round(
            offsetY + y * scale
        );
    }

    private int screenSize(int size) {

        return Math.max(
            1,
            Math.round(size * scale)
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
    // DRAFT STATE
    // --------------------------------------------------

    private boolean hasDraft() {

        return draft != null;
    }

    private boolean catchingObjective() {

        return hasDraft()
            && draft.isCatching();
    }

    private boolean draftEditable() {

        return hasDraft()
            && draft.isEditable();
    }

    // --------------------------------------------------
    // CONDITION GROUP SCROLLING
    // --------------------------------------------------

    private int maxGroupScroll() {

        if (!catchingObjective()) {

            return 0;
        }

        return Math.max(
            0,
            draft.getGroupCount()
                - VISIBLE_ROWS
        );
    }

    private void clampScroll() {

        groupScroll = Math.max(
            0,
            Math.min(
                groupScroll,
                maxGroupScroll()
            )
        );
    }

    // --------------------------------------------------
    // TEXT HELPERS
    // --------------------------------------------------

    private String safe(String value) {

        return value == null
            ? ""
            : value.replace('\n', ' ')
                .replace('\r', ' ')
                .replace('\t', ' ')
                .replace(
                    Character.toString(0x00A7),
                    ""
                );
    }

    private String fitText(
            String value,
            int maxWidth) {

        value = safe(value);

        if (maxWidth <= 0) {

            return "";
        }

        if (textRenderer.getWidth(value)
                <= maxWidth) {

            return value;
        }

        String suffix = "...";

        return textRenderer.trimToWidth(
            value,
            Math.max(
                0,
                maxWidth
                    - textRenderer.getWidth(suffix)
            )
        ) + suffix;
    }

    private String capitalize(String value) {

        if (value == null
                || value.isBlank()) {

            return "";
        }

        return value.substring(0, 1)
                .toUpperCase(Locale.ROOT)

            + value.substring(1);
    }

    // --------------------------------------------------
    // CONDITION VALUE LABELS
    // --------------------------------------------------

    private String speciesLabel(String id) {

        if (id == null
                || id.isBlank()) {

            return "";
        }

        // Use the synchronized server catalog
        // when it is available.

        if (QuestSpeciesClient.isReady()) {

            for (var species :
                    QuestSpeciesClient.getCatalog()) {

                if (id.equals(species.id())) {

                    return species.name();
                }
            }
        }

        // Preserve custom namespaces so species
        // with identical paths remain identifiable.

        if (!id.startsWith("cobblemon:")) {

            return id;
        }

        String path =
            id.substring("cobblemon:".length());

        return capitalize(
            path.replace('_', ' ')
        );
    }

    private String conditionLabel(
            ConditionKind kind,
            String value) {

        if (kind == ConditionKind.SPECIES) {

            return speciesLabel(value);
        }

        return capitalize(value);
    }

    private String groupSummary(
            ConditionGroup group) {

        StringBuilder summary =
            new StringBuilder();

        for (String value : group.values()) {

            if (!summary.isEmpty()) {

                summary.append(" OR ");
            }

            summary.append(
                conditionLabel(
                    group.kind(),
                    value
                )
            );
        }

        return summary.toString();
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
            safe(value),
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

        value = safe(value);

        drawText(
            context,
            value,
            centerX
                - textRenderer.getWidth(value) / 2,
            y,
            color
        );
    }

    private void drawRight(
            DrawContext context,
            String value,
            int rightX,
            int y,
            int color) {

        value = safe(value);

        drawText(
            context,
            value,
            rightX
                - textRenderer.getWidth(value),
            y,
            color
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

        boolean hovered = enabled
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
            fitText(label, w - 8),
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

        clampScroll();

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

        renderQuestInformation(context);

        if (hasDraft()) {

            renderObjectiveControls(context);

            renderConditionSection(
                context,
                mx,
                my
            );

        } else {

            renderInitializationError(context);
        }

        renderFooter(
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
            W - 6, 40,
            RED
        );

        drawCentered(
            context,
            "EDIT QUEST OBJECTIVE",
            W / 2,
            12,
            CREAM
        );

        drawCentered(
            context,
            "QUEST ADMINISTRATION",
            W / 2,
            27,
            GOLD
        );
    }

    // --------------------------------------------------
    // QUEST INFORMATION
    // --------------------------------------------------

    private void renderQuestInformation(
            DrawContext context) {

        drawText(
            context,
            "EDITING QUEST",
            16,
            48,
            BLUE
        );

        drawText(
            context,
            fitText(
                questTitle,
                428
            ),
            16,
            62,
            INK
        );

        if (!hasDraft()) {

            return;
        }

        String period =
            capitalize(draft.getPeriod());

        String state =
            draft.wasOriginallyEnabled()
                ? "ENABLED"
                : "DISABLED";

        drawRight(
            context,
            fitText(
                period + " | " + state,
                210
            ),
            444,
            48,
            draft.wasOriginallyEnabled()
                ? DARK_RED
                : BLUE
        );
    }

    // --------------------------------------------------
    // OBJECTIVE AND REQUIRED QUANTITY
    // --------------------------------------------------

    private void renderObjectiveControls(
            DrawContext context) {

        drawText(
            context,
            "OBJECTIVE",
            OBJECTIVE_X,
            78,
            INK
        );

        drawText(
            context,
            "REQUIRED",
            REQUIRED_X,
            78,
            INK
        );

        drawPanel(
            context,
            OBJECTIVE_X,
            OBJECTIVE_Y,
            OBJECTIVE_W,
            OBJECTIVE_H,
            INK,
            draftEditable()
                ? WHITE
                : DISABLED
        );

        drawText(
            context,
            fitText(
                draft.getObjective().getLabel(),
                OBJECTIVE_W - 16
            ),
            OBJECTIVE_X + 8,
            OBJECTIVE_Y + 7,
            INK
        );

        drawPanel(
            context,
            REQUIRED_X,
            REQUIRED_Y,
            REQUIRED_W,
            REQUIRED_H,
            INK,
            draftEditable()
                ? WHITE
                : DISABLED
        );

        drawText(
            context,
            fitText(
                draft.getRequiredText(),
                REQUIRED_W - 16
            ),
            REQUIRED_X + 8,
            REQUIRED_Y + 7,
            INK
        );
    }

    // --------------------------------------------------
    // CONDITION SECTION
    // --------------------------------------------------

    private void renderConditionSection(
            DrawContext context,
            double mx,
            double my) {

        drawText(
            context,
            "CONDITION GROUPS",
            16,
            120,
            INK
        );

        if (catchingObjective()) {

            String capacity =
                draft.getGroupCount()
                    + "/"
                    + QuestObjectiveValidator.MAX_GROUPS
                    + " groups | "
                    + draft.getTotalValues()
                    + "/"
                    + QuestObjectiveValidator.MAX_TOTAL_VALUES
                    + " values";

            drawRight(
                context,
                capacity,
                444,
                120,
                BLUE
            );

            renderMatchMode(context);

            renderConditionList(context);

        } else {

            renderNonCatchingObjective(context);
        }

        // Condition editing is intentionally
        // disabled until Step 27D.4.

        drawButton(
            context,
            "+ ADD CONDITION GROUP",
            ADD_X,
            ADD_Y,
            ADD_W,
            ADD_H,
            false,
            mx,
            my
        );
    }

    // --------------------------------------------------
    // MATCH MODE DISPLAY
    // --------------------------------------------------

    private void renderMatchMode(
            DrawContext context) {

        boolean anySelected =
            "ANY".equals(draft.getMatchMode());

        renderMatchOption(
            context,
            "ANY (OR)",
            ANY_X,
            ANY_W,
            anySelected
        );

        renderMatchOption(
            context,
            "ALL (AND)",
            ALL_X,
            ALL_W,
            !anySelected
        );
    }

    private void renderMatchOption(
            DrawContext context,
            String label,
            int x,
            int w,
            boolean selected) {

        drawPanel(
            context,
            x,
            MATCH_Y,
            w,
            MATCH_H,
            INK,
            selected ? GOLD : DISABLED
        );

        drawCentered(
            context,
            label,
            x + w / 2,
            MATCH_Y + 6,
            selected ? INK : MUTED
        );
    }

    // --------------------------------------------------
    // CONDITION GROUP LIST
    // --------------------------------------------------

    private void renderConditionList(
            DrawContext context) {

        drawPanel(
            context,
            LIST_X,
            LIST_Y,
            LIST_W,
            LIST_H,
            INK,
            WHITE
        );

        List<ConditionGroup> groups =
            draft.getGroups();

        if (groups.isEmpty()) {

            drawCentered(
                context,
                "No condition groups.",
                W / 2,
                LIST_Y + 35,
                BLUE
            );

            drawCentered(
                context,
                "Any Pokemon species qualifies.",
                W / 2,
                LIST_Y + 49,
                MUTED
            );

            return;
        }

        for (int row = 0;
                row < VISIBLE_ROWS;
                row++) {

            int index =
                groupScroll + row;

            if (index >= groups.size()) {

                break;
            }

            renderConditionRow(
                context,
                groups.get(index),
                index,
                row
            );
        }

        renderGroupScrollbar(context);
    }

    private void renderConditionRow(
            DrawContext context,
            ConditionGroup group,
            int index,
            int row) {

        int y =
            LIST_Y + 3
                + row * ROW_HEIGHT;

        context.fill(
            LIST_X + 4,
            y,
            LIST_X + LIST_W - 12,
            y + ROW_HEIGHT - 2,
            ROW_CREAM
        );

        String kind =
            group.kind() == ConditionKind.SPECIES
                ? "SPECIES"
                : "TYPE";

        String heading =
            "GROUP "
                + (index + 1)
                + " - "
                + kind;

        drawText(
            context,
            heading,
            LIST_X + 10,
            y + 4,
            BLUE
        );

        String count =
            group.values().size()
                + (
                    group.values().size() == 1
                        ? " value"
                        : " values"
                );

        drawRight(
            context,
            count,
            LIST_X + LIST_W - 18,
            y + 4,
            BLUE
        );

        drawText(
            context,
            fitText(
                groupSummary(group),
                LIST_W - 30
            ),
            LIST_X + 10,
            y + 17,
            INK
        );
    }

    // --------------------------------------------------
    // GROUP SCROLLBAR
    // --------------------------------------------------

    private void renderGroupScrollbar(
            DrawContext context) {

        int count =
            draft.getGroupCount();

        int x =
            LIST_X + LIST_W - 8;

        int y =
            LIST_Y + 3;

        int height =
            LIST_H - 6;

        context.fill(
            x,
            y,
            x + 5,
            y + height,
            DISABLED
        );

        if (count <= VISIBLE_ROWS) {

            return;
        }

        int thumbHeight = Math.max(
            10,
            height * VISIBLE_ROWS / count
        );

        int maximum =
            count - VISIBLE_ROWS;

        int thumbY =
            y
                + (height - thumbHeight)
                    * groupScroll
                    / maximum;

        context.fill(
            x,
            thumbY,
            x + 5,
            thumbY + thumbHeight,
            BLUE
        );
    }

    // --------------------------------------------------
    // NON-CATCHING OBJECTIVES
    // --------------------------------------------------

    private void renderNonCatchingObjective(
            DrawContext context) {

        drawPanel(
            context,
            LIST_X,
            MATCH_Y,
            LIST_W,
            LIST_Y + LIST_H - MATCH_Y,
            INK,
            WHITE
        );

        if (draft.isRetrievalLocked()) {

            drawCentered(
                context,
                "ITEM RETRIEVAL OBJECTIVE",
                W / 2,
                168,
                BLUE
            );

            drawCentered(
                context,
                "Item requirement editing is reserved",
                W / 2,
                188,
                MUTED
            );

            drawCentered(
                context,
                "for Step 28.",
                W / 2,
                202,
                MUTED
            );

            return;
        }

        drawCentered(
            context,
            "NO POKEMON CONDITIONS REQUIRED",
            W / 2,
            174,
            BLUE
        );

        drawCentered(
            context,
            "This objective uses a required quantity.",
            W / 2,
            194,
            MUTED
        );
    }

    // --------------------------------------------------
    // INITIALIZATION ERROR
    // --------------------------------------------------

    private void renderInitializationError(
            DrawContext context) {

        drawPanel(
            context,
            16, 90,
            428, 170,
            INK,
            WHITE
        );

        drawCentered(
            context,
            "OBJECTIVE UNAVAILABLE",
            W / 2,
            108,
            DARK_RED
        );

        int y = 132;

        for (var line :
                textRenderer.wrapLines(
                    Text.literal(
                        safe(initializationError)
                    ),
                    396
                )) {

            if (y > 226) {

                break;
            }

            context.drawText(
                textRenderer,
                line,
                28,
                y,
                INK,
                false
            );

            y += 12;
        }

        drawCentered(
            context,
            "Return to the previous screen.",
            W / 2,
            242,
            MUTED
        );
    }

    // --------------------------------------------------
    // FOOTER STATUS
    // --------------------------------------------------

    private String statusMessage() {

        if (!hasDraft()) {

            return "Could not open this objective.";
        }

        if (draft.wasOriginallyEnabled()) {

            return "Disable this quest before editing its objective.";
        }

        if (draft.isRetrievalLocked()) {

            return "Retrieval editing is reserved for Step 28.";
        }

        return "Objective editor preview. Editing controls coming next.";
    }

    private int statusColor() {

        if (!hasDraft()
                || !draftEditable()) {

            return DARK_RED;
        }

        return BLUE;
    }

    private void renderFooter(
            DrawContext context,
            double mx,
            double my) {

        drawText(
            context,
            fitText(
                statusMessage(),
                428
            ),
            16,
            292,
            statusColor()
        );

        drawButton(
            context,
            "BACK",
            BACK_X,
            BUTTON_Y,
            BACK_W,
            BUTTON_H,
            true,
            mx,
            my
        );

        // Server saving is intentionally
        // unavailable until Step 27E.

        drawButton(
            context,
            "SAVE OBJECTIVE",
            SAVE_X,
            BUTTON_Y,
            SAVE_W,
            BUTTON_H,
            false,
            mx,
            my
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

            return false;
        }

        if (button == 0) {

            double mx = localX(mouseX);

            double my = localY(mouseY);

            if (inside(
                    mx,
                    my,
                    BACK_X,
                    BUTTON_Y,
                    BACK_W,
                    BUTTON_H)) {

                close();

                return true;
            }
        }

        return super.mouseClicked(
            mouseX,
            mouseY,
            button
        );
    }

    // --------------------------------------------------
    // MOUSE SCROLLING
    // --------------------------------------------------

    @Override
    public boolean mouseScrolled(
            double mouseX,
            double mouseY,
            double horizontalAmount,
            double verticalAmount) {

        if (!finished
                && catchingObjective()
                && verticalAmount != 0) {

            double mx = localX(mouseX);

            double my = localY(mouseY);

            if (inside(
                    mx,
                    my,
                    LIST_X,
                    LIST_Y,
                    LIST_W,
                    LIST_H)) {

                groupScroll +=
                    verticalAmount > 0
                        ? -1
                        : 1;

                clampScroll();

                return true;
            }
        }

        return super.mouseScrolled(
            mouseX,
            mouseY,
            horizontalAmount,
            verticalAmount
        );
    }

    // --------------------------------------------------
    // SCREEN NAVIGATION
    // --------------------------------------------------

    @Override
    public void close() {

        if (finished) {

            return;
        }

        finished = true;

        if (client != null) {

            client.setScreen(parent);
        }
    }

    @Override
    public boolean shouldPause() {

        return false;
    }
}
