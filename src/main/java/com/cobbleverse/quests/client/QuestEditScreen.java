
package com.cobbleverse.quests.client;

import com.cobbleverse.quests.config.QuestDefinition;
import com.cobbleverse.quests.network.QuestAdminNetworking;
import com.cobbleverse.quests.network.QuestAdminNetworking.AdminData;
import com.cobbleverse.quests.network.QuestAdminNetworking.AdminEditPayload;
import com.cobbleverse.quests.network.QuestAdminNetworking.AdminEditRequest;
import com.cobbleverse.quests.network.QuestAdminNetworking.BasicEdit;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.widget.EditBoxWidget;
import net.minecraft.text.Text;

import org.lwjgl.glfw.GLFW;

import java.util.Locale;
import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

public final class QuestEditScreen extends Screen {

    private static final int W = 420;
    private static final int H = 338;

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

    private static final int TITLE_LIMIT = 100;
    private static final int DESCRIPTION_LIMIT = 500;
    private static final int DESCRIPTION_LINES = 12;
    private static final int CATEGORY_LIMIT = 64;

    private static final int SAVE_Y = 297;

    private static final long REQUEST_TIMEOUT =
        5_000_000_000L;

    private static final long SAVE_COOLDOWN =
        600_000_000L;

    private static final String CUSTOM_OPTION =
        Character.toString(0) + "custom";

    private final QuestAdminScreen parent;
    private final QuestDefinition original;
    private final String revision;

    private TextFieldWidget titleField;
    private EditBoxWidget descriptionField;
    private TextFieldWidget categoryField;
    private TextFieldWidget requiredField;

    private QuestDropdown categoryDropdown;

    private boolean customCategory = false;

    private String draftTitle;
    private String draftDescription;
    private String draftCategory;
    private String draftRequired;

    private float scale = 1.0f;
    private float offsetX;
    private float offsetY;

    private boolean saving = false;
    private boolean stale = false;
    private boolean discardConfirmation = false;

    private long requestStarted = 0L;
    private long lastSaveRequest = System.nanoTime();

    private String statusMessage =
        "Edit quest settings and save your changes.";

    private boolean statusSuccess = true;

    public QuestEditScreen(
            QuestAdminScreen parent,
            QuestDefinition quest) {

        super(Text.literal("Edit Quest"));

        this.parent = parent;
        this.original = quest;

        this.revision =
            QuestAdminNetworking.revision(quest);

        draftTitle = safe(quest.title);

        draftDescription =
            normalizeDescription(quest.description);

        draftCategory = safe(quest.category);

        draftRequired =
            Integer.toString(quest.required);
    }

    // --------------------------------------------------
    // CATEGORY DROPDOWN
    // --------------------------------------------------

    private List<QuestDropdown.Option> categoryOptions() {

        Map<String, String> categories =
            new LinkedHashMap<>();

        categories.put("catching", "Catching");
        categories.put("battling", "Battling");
        categories.put("exploration", "Exploration");
        categories.put("gathering", "Gathering");
        categories.put("retrieval", "Retrieval");
        categories.put("general", "General");

        for (String category :
                parent.availableCategories()) {

            categories.putIfAbsent(
                category,
                categoryLabel(category)
            );
        }

        if (validText(
                draftCategory,
                CATEGORY_LIMIT,
                false)) {

            categories.putIfAbsent(
                draftCategory,
                categoryLabel(draftCategory)
            );
        }

        List<QuestDropdown.Option> options =
            new ArrayList<>();

        categories.forEach(
            (value, label) -> options.add(
                new QuestDropdown.Option(
                    value,
                    label
                )
            )
        );

        options.add(
            new QuestDropdown.Option(
                CUSTOM_OPTION,
                "Custom..."
            )
        );

        return options;
    }

    private String categoryLabel(String value) {

        return switch (safe(value)) {

            case "catching" -> "Catching";
            case "battling" -> "Battling";
            case "exploration" -> "Exploration";
            case "gathering" -> "Gathering";
            case "retrieval" -> "Retrieval";
            case "general" -> "General";

            default -> safe(value);
        };
    }

    private String selectedCategoryValue() {

        return customCategory
            ? CUSTOM_OPTION
            : draftCategory;
    }

    private boolean dropdownExpanded() {

        return categoryDropdown != null
            && categoryDropdown.isExpanded();
    }

    private void selectCategory(
            QuestDropdown.Option option) {

        if (!fieldsEditable()) {

            return;
        }

        if (CUSTOM_OPTION.equals(option.value())) {

            customCategory = true;

            categoryField.setText(draftCategory);

            updateFieldAvailability();

            setFocused(categoryField);

            categoryField.setFocused(true);

        } else {

            customCategory = false;

            draftCategory = option.value();

            categoryField.setText(draftCategory);

            categoryField.setFocused(false);

            setFocused(null);

            updateFieldAvailability();
        }
    }

    // --------------------------------------------------
    // TEXT AND VALIDATION HELPERS
    // --------------------------------------------------

    private static String safe(String value) {

        return value == null ? "" : value;
    }

    private static String normalizeDescription(
            String value) {

        return safe(value)
            .replace("\r\n", "\n")
            .replace('\r', '\n');
    }

    private static long descriptionLines(
            String value) {

        return 1L + normalizeDescription(value)
            .chars()
            .filter(c -> c == '\n')
            .count();
    }

    private boolean quantityEditable() {

        return !original.enabled
            && !"retrieval".equalsIgnoreCase(
                original.objective
            );
    }

    private boolean fieldsEditable() {

        return !saving
            && !stale
            && !discardConfirmation;
    }

    private boolean saveAvailable() {

        return fieldsEditable()
            && !dropdownExpanded()
            && System.nanoTime() - lastSaveRequest
                >= SAVE_COOLDOWN;
    }

    private int screenX(int x) {

        return Math.round(offsetX + x * scale);
    }

    private int screenY(int y) {

        return Math.round(offsetY + y * scale);
    }

    private int screenSize(int size) {

        return Math.max(
            1,
            Math.round(size * scale)
        );
    }

    // --------------------------------------------------
    // SCREEN INITIALIZATION
    // --------------------------------------------------

    @Override
    protected void init() {

        float idealScale = Math.min(
            width * 0.90f / W,
            height * 0.85f / H
        );

        double pixelRatio = client == null
            ? 1.0
            : client.getWindow().getScaleFactor();

        double pixelScale =
            idealScale * pixelRatio;

        scale = pixelScale >= 2.0
            ? (float)(
                Math.floor(pixelScale) / pixelRatio
            )
            : idealScale;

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

        titleField = createField(
            "Quest title",
            16, 88, 388, 20,
            TITLE_LIMIT,
            draftTitle
        );

        // Native Minecraft multiline editor.

        descriptionField = new EditBoxWidget(
            textRenderer,
            screenX(18),
            screenY(126),
            screenSize(384),
            screenSize(60),
            Text.literal(
                "Enter quest description..."
            ),
            Text.literal(
                "Quest description"
            )
        );

        descriptionField.setMaxLength(
            DESCRIPTION_LIMIT
        );

        descriptionField.setText(
            draftDescription
        );

        descriptionField.setChangeListener(
            value -> draftDescription =
                normalizeDescription(value)
        );

        addDrawableChild(descriptionField);

        // FireRed category dropdown.

        categoryDropdown = new QuestDropdown(
            16, 204, 244, 20,
            categoryOptions(),
            this::selectCategory
        );

        // Only visible when Custom is selected.

        categoryField = createField(
            "Custom quest category",
            16, 228, 244, 20,
            CATEGORY_LIMIT,
            draftCategory
        );

        requiredField = createField(
            "Required quantity",
            270, 204, 134, 20,
            4,
            draftRequired
        );

        requiredField.setTextPredicate(
            value -> value.matches("[0-9]{0,4}")
        );

        titleField.setChangedListener(
            value -> draftTitle = value
        );

        categoryField.setChangedListener(
            value -> draftCategory = value
        );

        requiredField.setChangedListener(
            value -> draftRequired = value
        );

        updateFieldAvailability();

        if (fieldsEditable()) {

            if (customCategory) {

                setInitialFocus(categoryField);

            } else {

                setInitialFocus(titleField);
            }
        }
    }

    private TextFieldWidget createField(
            String label,
            int x, int y, int w, int h,
            int maximum,
            String value) {

        TextFieldWidget field =
            new TextFieldWidget(
                textRenderer,
                screenX(x + 4),
                screenY(y + 2),
                screenSize(w - 8),
                screenSize(h - 4),
                Text.literal(label)
            );

        field.setMaxLength(maximum);

        field.setText(value);

        field.setDrawsBackground(false);

        field.setEditableColor(0xFFFFFFFF);

        field.setUneditableColor(
            0xFF777D79
        );

        addDrawableChild(field);

        return field;
    }

    private void updateFieldAvailability() {

        boolean editable = fieldsEditable();

        if (titleField == null) {

            return;
        }

        titleField.setEditable(editable);

        categoryField.visible =
            customCategory;

        categoryField.active =
            editable && customCategory;

        categoryField.setEditable(
            editable && customCategory
        );

        requiredField.setEditable(
            editable && quantityEditable()
        );

        descriptionField.active = editable;

        if (!editable || !customCategory) {

            categoryField.setFocused(false);
        }

        if (!editable) {

            setFocused(null);

            titleField.setFocused(false);
            descriptionField.setFocused(false);
            categoryField.setFocused(false);
            requiredField.setFocused(false);

            if (categoryDropdown != null) {

                categoryDropdown.close();
            }
        }
    }

    // --------------------------------------------------
    // UNSAVED CHANGES
    // --------------------------------------------------

    private boolean dirty() {

        return !draftTitle.equals(
                safe(original.title)
            )
            || !draftDescription.equals(
                normalizeDescription(
                    original.description
                )
            )
            || !draftCategory.equals(
                safe(original.category)
            )
            || !draftRequired.equals(
                Integer.toString(
                    original.required
                )
            );
    }

    private void setError(String message) {

        statusMessage = message;
        statusSuccess = false;
    }

    private boolean validText(
            String value,
            int maximum,
            boolean allowEmpty) {

        if (value == null
                || value.length() > maximum) {

            return false;
        }

        if (!allowEmpty && value.isBlank()) {

            return false;
        }

        return value.chars().noneMatch(
            c -> Character.isISOControl(c)
                || c == 0x00A7
        );
    }

    private boolean validDescription(
            String value) {

        if (value == null
                || value.length()
                    > DESCRIPTION_LIMIT) {

            return false;
        }

        String normalized =
            normalizeDescription(value);

        if (descriptionLines(normalized)
                > DESCRIPTION_LINES) {

            return false;
        }

        return normalized.chars().noneMatch(
            c -> c == 0x00A7
                || (
                    Character.isISOControl(c)
                    && c != '\n'
                )
        );
    }

    // --------------------------------------------------
    // SAVE QUEST
    // --------------------------------------------------

    private void saveQuest() {

        if (!saveAvailable()) {

            return;
        }

        if (!ClientPlayNetworking.canSend(
                AdminEditPayload.ID)) {

            setError(
                "Admin networking is unavailable."
            );

            return;
        }

        String title = draftTitle.trim();

        String description =
            normalizeDescription(
                draftDescription
            );

        String category =
            draftCategory.trim();

        if (!validText(
                title,
                TITLE_LIMIT,
                false)) {

            setError(
                "Enter a valid quest title."
            );

            return;
        }

        if (descriptionLines(description)
                > DESCRIPTION_LINES) {

            setError(
                "Description cannot exceed 12 lines."
            );

            return;
        }

        if (!validDescription(description)) {

            setError(
                "Description contains invalid text."
            );

            return;
        }

        description = description.strip();

        if (!validText(
                category,
                CATEGORY_LIMIT,
                false)) {

            setError(
                "Enter a valid quest category."
            );

            return;
        }

        int required = original.required;

        if (quantityEditable()) {

            try {

                required = Integer.parseInt(
                    draftRequired
                );

            } catch (
                    NumberFormatException exception) {

                setError(
                    "Required quantity must be a number."
                );

                return;
            }
        }

        if (required < 1 || required > 9999) {

            setError(
                "Required quantity must be 1-9999."
            );

            return;
        }

        BasicEdit edit = new BasicEdit(
            title,
            description,
            category,
            required
        );

        AdminEditRequest request =
            new AdminEditRequest(
                "save_basic",
                original.id,
                original.period,
                revision,
                edit
            );

        saving = true;

        requestStarted = System.nanoTime();

        lastSaveRequest = requestStarted;

        statusMessage = "Saving quest...";
        statusSuccess = true;

        updateFieldAvailability();

        ClientPlayNetworking.send(
            QuestAdminNetworking.editPayload(
                request
            )
        );
    }

    // --------------------------------------------------
    // SERVER RESPONSE HANDLING
    // --------------------------------------------------

    public void applyAdminData(AdminData data) {

        boolean wasSaving = saving;

        saving = false;

        parent.applyAdminData(data);

        QuestDefinition latest = data.quests()
            .stream()
            .filter(
                q -> original.id.equals(q.id)
            )
            .findFirst()
            .orElse(null);

        if (wasSaving
                && data.success()
                && original.id.equals(
                    data.selectedQuestId()
                )
                && "Quest settings saved.".equals(
                    data.message()
                )) {

            returnToParent();

            return;
        }

        if (latest == null
                || !revision.equals(
                    QuestAdminNetworking.revision(
                        latest
                    )
                )) {

            stale = true;

            setError(
                "Quest changed. Cancel and reopen the editor."
            );

        } else if (
                data.message() != null
                && !data.message().isBlank()) {

            statusMessage = data.message();

            statusSuccess = data.success();

        } else if (wasSaving) {

            stale = true;

            setError(
                "Unexpected response. Reopen the editor."
            );
        }

        updateFieldAvailability();
    }

    @Override
    public void tick() {

        super.tick();

        if (saving
                && System.nanoTime() - requestStarted
                    >= REQUEST_TIMEOUT) {

            saving = false;

            stale = true;

            setError(
                "Save result unknown. Cancel and refresh."
            );

            updateFieldAvailability();
        }
    }

    private void returnToParent() {

        if (client != null) {

            if (stale) {

                parent.requireRefresh();
            }

            client.setScreen(parent);
        }
    }

    @Override
    public void close() {

        if (saving) {

            return;
        }

        if (dropdownExpanded()) {

            categoryDropdown.close();

            return;
        }

        if (discardConfirmation) {

            discardConfirmation = false;

            updateFieldAvailability();

            return;
        }

        if (dirty()) {

            discardConfirmation = true;

            updateFieldAvailability();

        } else {

            returnToParent();
        }
    }

    // --------------------------------------------------
    // FIRERED DRAWING HELPERS
    // --------------------------------------------------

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
            x, y,
            x + w, y + h,
            border
        );

        context.fill(
            x + 2, y + 2,
            x + w - 2, y + h - 2,
            trim
        );

        context.fill(
            x + 4, y + 4,
            x + w - 4, y + h - 4,
            fill
        );
    }

    private void drawText(
            DrawContext context,
            String value,
            int x, int y, int color) {

        context.drawText(
            textRenderer,
            safe(value),
            x, y,
            color,
            false
        );
    }

    private void centeredText(
            DrawContext context,
            String value,
            int x, int y, int w,
            int color) {

        drawText(
            context,
            value,
            x + (
                w - textRenderer.getWidth(value)
            ) / 2,
            y,
            color
        );
    }

    private void rightText(
            DrawContext context,
            String value,
            int right, int y,
            int color) {

        drawText(
            context,
            value,
            right - textRenderer.getWidth(value),
            y,
            color
        );
    }

    private String trim(
            String value,
            int maximum) {

        return textRenderer.trimToWidth(
            safe(value),
            maximum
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

int buttonFill = !enabled
    ? DISABLED
    : hovered
        ? GOLD
        : fill;

int buttonBorder = QuestUiStyle.shade(
    buttonFill, 0.65f
);

int buttonLight = QuestUiStyle.shade(
    buttonFill, 1.15f
);

panel(
    context,
    x, y, w, h,
    buttonBorder,
    buttonLight,
    buttonFill
);

        centeredText(
            context,
            label,
            x,
            y + (h - 8) / 2,
            w,
            enabled
                ? INK
                : 0xFF777D79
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
                x + left,
                y + row,
                x + 16 - left,
                y + row + 1,
                INK
            );

            if (row > 0 && row < 15) {

                int color = row < 7
                    ? RED
                    : row > 8
                        ? WHITE
                        : INK;

                context.fill(
                    x + left + 1,
                    y + row,
                    x + 15 - left,
                    y + row + 1,
                    color
                );
            }
        }

        context.fill(
            x + 5, y + 5,
            x + 11, y + 11,
            INK
        );

        context.fill(
            x + 6, y + 6,
            x + 10, y + 10,
            WHITE
        );
    }

    private void fieldBackground(
            DrawContext context,
            int x, int y, int w, int h,
            boolean focused,
            boolean editable) {

        context.fill(
            x, y,
            x + w, y + h,
            focused && editable
                ? 0xFFB68038
                : INK
        );

        context.fill(
    x + 2, y + 2,
    x + w - 2, y + h - 2,
    editable
        ? 0xFF000000
        : DISABLED
);
    }

    private int periodColor() {

        return switch (
                safe(original.period)
                    .toLowerCase(Locale.ROOT)) {

            case "weekly" -> 0xFF91C9E6;

            case "event" -> 0xFFF5CA62;

            default -> 0xFF83C56C;
        };
    }

    private int counterColor(
            long count,
            long maximum) {

        if (count > maximum) {

            return DARK_RED;
        }

        if (count >= maximum * 0.9) {

            return 0xFF99651E;
        }

        return INK;
    }

    // --------------------------------------------------
    // SCREEN RENDERING
    // --------------------------------------------------

    @Override
    public void render(
            DrawContext context,
            int mouseX,
            int mouseY,
            float delta) {

        double mx =
            (mouseX - offsetX) / scale;

        double my =
            (mouseY - offsetY) / scale;

        context.getMatrices().push();

        try {

            context.getMatrices().translate(
                offsetX, offsetY, 0
            );

            context.getMatrices().scale(
                scale, scale, 1.0f
            );

            panel(
                context,
                0, 0, W, H,
                INK,
                DARK_RED,
                CREAM
            );

            // FireRed header.

            context.fill(
                4, 4,
                W - 4, 31,
                RED
            );

            for (int y = 4; y < 31; y += 7) {

                context.fill(
                    4, y,
                    W - 4,
                    Math.min(y + 2, 31),
                    0xFFF16E45
                );
            }

            drawPokeball(
                context,
                11, 9
            );

context.drawText(
    textRenderer,
    Text.literal("EDIT QUEST DETAILS")
        .formatted(net.minecraft.util.Formatting.BOLD),
    34, 13,
    0xFFFFFFFF,
    false
);

            // Quest period and enabled state.

String periodKey = safe(original.period)
    .toLowerCase(Locale.ROOT);

int periodBorder = switch (periodKey) {
    case "weekly" -> 0xFF477DA2;
    case "event" -> 0xFFB68038;
    default -> 0xFF407B42;
};

int periodLight = switch (periodKey) {
    case "weekly" -> 0xFFC7E7F5;
    case "event" -> 0xFFFFE6A1;
    default -> 0xFFC1E5AC;
};

panel(
    context,
    8, 36, 404, 25,
    periodBorder,
    periodLight,
    periodColor()
);

            drawText(
                context,
                safe(original.period)
                    .toUpperCase(Locale.ROOT)
                    + " QUEST",
                16, 45,
                INK
            );

            rightText(
                context,
                original.enabled
                    ? "ENABLED"
                    : "DISABLED",
                404, 45,
                INK
            );

            // Main editing panel.

panel(
    context,
    8, 66, 404, 230,
    BLUE,
    0xFFC5E5F3,
    LIGHT_BLUE
);

            // Quest title.

context.drawText(
    textRenderer,
    Text.literal("QUEST TITLE")
        .formatted(net.minecraft.util.Formatting.BOLD),
    16, 76,
    INK,
    false
);

            rightText(
                context,
                draftTitle.length()
                    + "/" + TITLE_LIMIT,
                404, 76,
                counterColor(
                    draftTitle.length(),
                    TITLE_LIMIT
                )
            );

            // Quest description.

context.drawText(
    textRenderer,
    Text.literal("DESCRIPTION")
        .formatted(net.minecraft.util.Formatting.BOLD),
    16, 112,
    INK,
    false
);

            long lines =
                descriptionLines(
                    draftDescription
                );

            String descriptionCounter =
                draftDescription.length()
                    + "/" + DESCRIPTION_LIMIT
                    + " | "
                    + lines
                    + "/" + DESCRIPTION_LINES
                    + " lines";

            int descriptionColor =
                lines > DESCRIPTION_LINES
                    ? DARK_RED
                    : counterColor(
                        draftDescription.length(),
                        DESCRIPTION_LIMIT
                    );

            rightText(
                context,
                descriptionCounter,
                404, 112,
                descriptionColor
            );

            // Category and quantity labels.

context.drawText(
    textRenderer,
    Text.literal("CATEGORY")
        .formatted(net.minecraft.util.Formatting.BOLD),
    16, 192,
    INK,
    false
);

context.drawText(
    textRenderer,
    Text.literal("REQUIRED")
        .formatted(net.minecraft.util.Formatting.BOLD),
    270, 192,
    INK,
    false
);

            boolean editable =
                fieldsEditable();

            // Title field background.

            fieldBackground(
                context,
                16, 88, 388, 20,
                titleField.isFocused(),
                editable
            );

            // Multiline description background.

            fieldBackground(
                context,
                16, 124, 388, 64,
                descriptionField.isFocused(),
                editable
            );

            // Category dropdown button.

            categoryDropdown.renderButton(
                context,
                textRenderer,
                customCategory
                    ? "Custom..."
                    : categoryLabel(draftCategory),
                editable,
                mx, my
            );

            // Custom category text field.

            if (customCategory) {

                fieldBackground(
                    context,
                    16, 228, 244, 20,
                    categoryField.isFocused(),
                    editable
                );

                rightText(
                    context,
                    draftCategory.length()
                        + "/" + CATEGORY_LIMIT,
                    404, 234,
                    counterColor(
                        draftCategory.length(),
                        CATEGORY_LIMIT
                    )
                );
            }

            // Required quantity field.

            fieldBackground(
                context,
                270, 204, 134, 20,
                requiredField.isFocused(),
                editable && quantityEditable()
            );

// Current objective panel.

panel(
    context,
    16, 252, 388, 32,
    BLUE,
    0xFFC5E5F3,
    CREAM
);

context.drawText(
    textRenderer,
    Text.literal("CURRENT OBJECTIVE")
        .formatted(net.minecraft.util.Formatting.BOLD),
    25, 258,
    INK,
    false
);

if (!quantityEditable()) {
    rightText(
        context,
        "Quantity locked",
        395, 258,
        INK
    );
}

String objectiveInfo =
    QuestAdminScreen.objectiveSummary(original);

drawText(
    context,
    QuestUiStyle.fit(
        textRenderer,
        objectiveInfo,
        370
    ),
    25, 270,
    INK
);
            
// Smaller quest ID.

context.getMatrices().push();

context.getMatrices().translate(
    16.0f, 287.0f, 0.0f
);

context.getMatrices().scale(
    0.75f, 0.75f, 1.0f
);

drawText(
    context,
    QuestUiStyle.fit(
        textRenderer,
        "ID: " + original.id,
        517
    ),
    0, 0,
    INK
);

context.getMatrices().pop();

            // Cancel button.

drawButton(
    context,
    "CANCEL",
    8, SAVE_Y, 198, 24,
    LIGHT_BLUE,
    !saving && !dropdownExpanded(),
    mx, my
);

            // Save button.

            drawButton(
                context,
                saving
                    ? "SAVING..."
                    : "SAVE QUEST",
                214, SAVE_Y, 198, 24,
                GREEN,
                saveAvailable(),
                mx, my
            );

            // Status message.

            drawText(
                context,
                trim(statusMessage, 396),
                12, 326,
                statusSuccess
                    ? 0xFF315D37
                    : 0xFF922E27
            );

        } finally {

            context.getMatrices().pop();
        }

        // Native widgets render in screen coordinates.

        titleField.render(
            context,
            mouseX,
            mouseY,
            delta
        );

        descriptionField.render(
            context,
            mouseX,
            mouseY,
            delta
        );

        if (customCategory) {

            categoryField.render(
                context,
                mouseX,
                mouseY,
                delta
            );
        }

        requiredField.render(
            context,
            mouseX,
            mouseY,
            delta
        );

        // Render dropdown above native widgets.

        if (dropdownExpanded()
                && fieldsEditable()) {

            context.getMatrices().push();

            try {

                context.getMatrices().translate(
                    offsetX,
                    offsetY,
                    250
                );

                context.getMatrices().scale(
                    scale,
                    scale,
                    1.0f
                );

                categoryDropdown.renderMenu(
                    context,
                    textRenderer,
                    selectedCategoryValue(),
                    mx,
                    my
                );

            } finally {

                context.getMatrices().pop();
            }
        }

        // Render discard confirmation above everything.

        if (discardConfirmation) {

            context.getMatrices().push();

            try {

                context.getMatrices().translate(
                    offsetX,
                    offsetY,
                    300
                );

                context.getMatrices().scale(
                    scale,
                    scale,
                    1.0f
                );

                drawDiscardConfirmation(
                    context,
                    mx,
                    my
                );

            } finally {

                context.getMatrices().pop();
            }
        }
    }

    // --------------------------------------------------
    // DISCARD CONFIRMATION
    // --------------------------------------------------

    private void drawDiscardConfirmation(
            DrawContext context,
            double mx,
            double my) {

        context.fill(
            4, 4,
            W - 4, H - 4,
            0x88000000
        );

        panel(
            context,
            55, 111, 310, 116,
            INK,
            DARK_RED,
            CREAM
        );

        context.fill(
            59, 115,
            361, 136,
            RED
        );

        centeredText(
            context,
            "DISCARD CHANGES?",
            59, 122, 302,
            WHITE
        );

        centeredText(
            context,
            "Unsaved changes will be lost.",
            63, 150, 294,
            INK
        );

        centeredText(
            context,
            "Return to quest administration?",
            63, 165, 294,
            INK
        );

        drawButton(
            context,
            "KEEP EDITING",
            70, 195, 130, 22,
            CREAM,
            true,
            mx, my
        );

        drawButton(
            context,
            "DISCARD",
            220, 195, 130, 22,
            0xFFF3A29A,
            true,
            mx, my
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

        double mx =
            (mouseX - offsetX) / scale;

        double my =
            (mouseY - offsetY) / scale;

        // Discard confirmation takes priority.

        if (discardConfirmation) {

            if (button == 0) {

                if (inside(
                        mx, my,
                        70, 195, 130, 22)) {

                    discardConfirmation = false;

                    updateFieldAvailability();

                } else if (inside(
                        mx, my,
                        220, 195, 130, 22)) {

                    returnToParent();
                }
            }

            return true;
        }

        if (saving) {

            return true;
        }

        // Dropdown takes priority over other controls.

        if (categoryDropdown != null
                && categoryDropdown.mouseClicked(
                    mx,
                    my,
                    button,
                    fieldsEditable(),
                    selectedCategoryValue()
                )) {

            if (dropdownExpanded()) {

                setFocused(null);

                titleField.setFocused(false);

                descriptionField.setFocused(false);

                categoryField.setFocused(false);

                requiredField.setFocused(false);
            }

            return true;
        }

        // Save and cancel buttons.

        if (button == 0) {

            if (inside(
                    mx, my,
                    8, SAVE_Y, 198, 24)) {

                close();

                return true;
            }

            if (inside(
                    mx, my,
                    214, SAVE_Y, 198, 24)) {

                saveQuest();

                return true;
            }
        }

        if (stale) {

            return true;
        }

        return super.mouseClicked(
            mouseX,
            mouseY,
            button
        );
    }

    @Override
    public boolean mouseScrolled(
            double mouseX,
            double mouseY,
            double horizontalAmount,
            double verticalAmount) {

        if (saving
                || stale
                || discardConfirmation) {

            return true;
        }

        if (categoryDropdown != null
                && categoryDropdown.mouseScrolled(
                    verticalAmount
                )) {

            return true;
        }

        return super.mouseScrolled(
            mouseX,
            mouseY,
            horizontalAmount,
            verticalAmount
        );
    }

    @Override
    public boolean mouseDragged(
            double mouseX,
            double mouseY,
            int button,
            double deltaX,
            double deltaY) {

        if (!fieldsEditable()
                || dropdownExpanded()) {

            return true;
        }

        return super.mouseDragged(
            mouseX,
            mouseY,
            button,
            deltaX,
            deltaY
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

        if (discardConfirmation) {

            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {

                discardConfirmation = false;

                updateFieldAvailability();
            }

            return true;
        }

        if (saving) {

            return true;
        }

        // Dropdown keyboard navigation.

        if (categoryDropdown != null
                && categoryDropdown.keyPressed(
                    keyCode
                )) {

            return true;
        }

        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {

            close();

            return true;
        }

        if (stale) {

            return true;
        }

        // CTRL + ENTER saves the quest.

        if (keyCode == GLFW.GLFW_KEY_ENTER
                && (modifiers
                    & GLFW.GLFW_MOD_CONTROL) != 0) {

            saveQuest();

            return true;
        }

        return super.keyPressed(
            keyCode,
            scanCode,
            modifiers
        );
    }

    @Override
    public boolean charTyped(
            char chr,
            int modifiers) {

        if (!fieldsEditable()
                || dropdownExpanded()) {

            return true;
        }

        return super.charTyped(
            chr,
            modifiers
        );
    }

    @Override
    public boolean shouldPause() {

        return false;
    }
}
