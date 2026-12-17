package com.homemine.creativewell.client;

import com.homemine.creativewell.config.CreativeGridConfig;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * The card that slides out under the search field when the mouse rests on it.
 *
 * <p>It explains the syntax this field understands and carries the two buttons that switch between the JEI style
 * parser and the plain substring match. The switch lives here instead of in {@link SettingsPanel} on purpose: it is
 * a search option, and the player is already looking at the search field when the question comes up.</p>
 *
 * <p>Like the other hand-drawn parts of the screen this holds no widgets, so it can float above the item slots.
 * Visibility is measured against the clock rather than ticked, which keeps the 1.5 s delay the same on any frame
 * rate, and the card stays open while the mouse is over the card itself so its buttons can be reached.</p>
 */
final class SearchHelpOverlay {
    /** How long the mouse has to rest on the field before the card appears. */
    private static final long HOVER_DELAY_MILLIS = 1500L;
    /** How long the card lingers after the mouse has left both the field and the card itself. */
    private static final long DISMISS_DELAY_MILLIS = 1000L;
    /** Translucent black, so the items underneath stay faintly visible instead of being punched out. */
    private static final int BACKGROUND = 0xD8000000;
    private static final int BORDER = 0x60FFFFFF;
    private static final int SEPARATOR = 0x33FFFFFF;
    private static final int TITLE_COLOR = 0xFFFFFFFF;
    private static final int BODY_COLOR = 0xFFD9D9D9;
    private static final int HINT_COLOR = 0xFF9E9E9E;
    private static final int BUTTON_FILL = 0x3DFFFFFF;
    private static final int BUTTON_FILL_HOVER = 0x66FFFFFF;
    private static final int BUTTON_FILL_ACTIVE = 0x9EFFFFFF;
    private static final int BUTTON_BORDER = 0x55FFFFFF;
    private static final int BUTTON_BORDER_ACTIVE = 0xFFFFFFFF;
    private static final int BUTTON_TEXT = 0xFFE6E6E6;
    private static final int BUTTON_TEXT_ACTIVE = 0xFF101010;
    private static final int PADDING = 6;
    private static final int HEIGHT = 62;
    private static final int BUTTON_WIDTH = 56;
    private static final int BUTTON_HEIGHT = 13;
    private static final int TITLE_Y = 5;
    private static final int SEPARATOR_Y = 18;
    private static final int PREFIX_Y = 23;
    private static final int OPERATOR_Y = 35;
    private static final int HINT_Y = 48;

    private static final Component TITLE = Component.translatable("creativewell.search.help.title");
    private static final Component JEI = Component.translatable("creativewell.search.help.jei");
    private static final Component SIMPLE = Component.translatable("creativewell.search.help.simple");
    private static final Component PREFIXES = Component.translatable("creativewell.search.help.prefixes");
    private static final Component OPERATORS = Component.translatable("creativewell.search.help.operators");
    private static final Component HINT = Component.translatable("creativewell.search.help.hint");

    private final Runnable onChanged;

    private int x;
    private int y;
    private int width;
    private boolean visible;
    /** 0 while the mouse is away, otherwise the millisecond stamp of the moment it arrived. */
    private long hoverStart;
    /** 0 while the mouse is on the field or the card, otherwise when it last left both. */
    private long outsideSince;

    SearchHelpOverlay(Runnable onChanged) {
        this.onChanged = onChanged;
    }

    /** Called when the screen is rebuilt, so a resize cannot leave the card floating where the field no longer is. */
    void reset() {
        this.visible = false;
        this.hoverStart = 0L;
        this.outsideSince = 0L;
    }

    boolean isVisible() {
        return this.visible;
    }

    /**
     * Recomputes the card's rectangle and decides whether it should be showing. Runs once per frame, which is also
     * why the hover delay is read from the clock: a frame is not a tick.
     *
     * @param overField the mouse is inside the search field
     * @param searchFocused the field owns the keyboard, so the player is typing rather than browsing
     * @param allowed false while the settings panel is open, which already covers this part of the screen
     */
    void update(double mouseX, double mouseY, boolean overField, boolean searchFocused, boolean allowed,
            CreativeGridLayout layout, int leftPos, int topPos, int screenWidth, int screenHeight, Font font) {
        // The syntax lines are the widest thing on the card, so they decide the floor: a card narrower than its own
        // text would spill the two lists over the item slots.
        int textWidth = Math.max(font.width(PREFIXES), font.width(OPERATORS)) + PADDING * 2;
        this.width = Math.max(Mth.clamp(layout.searchWidth(), 180, 340), textWidth);
        this.width = Math.min(this.width, screenWidth - CreativeGridLayout.MARGIN * 2);
        this.x = Mth.clamp(leftPos + layout.searchX(), CreativeGridLayout.MARGIN,
                Math.max(CreativeGridLayout.MARGIN, screenWidth - CreativeGridLayout.MARGIN - this.width));
        int below = topPos + layout.searchY() + CreativeGridLayout.SEARCH_BAR_HEIGHT + 2;
        this.y = Mth.clamp(below, CreativeGridLayout.MARGIN,
                Math.max(CreativeGridLayout.MARGIN, screenHeight - CreativeGridLayout.MARGIN - HEIGHT));

        if (!allowed || searchFocused) {
            this.hide();
            return;
        }

        // The card counts as "inside" as well, so the short trip from the field down to the buttons on it never
        // closes the card half-way.
        boolean overCard = this.visible && this.isOver(mouseX, mouseY);
        if (overField || overCard) {
            this.outsideSince = 0L;
            if (overField) {
                if (this.hoverStart == 0L) {
                    this.hoverStart = Util.getMillis();
                }
                if (Util.getMillis() - this.hoverStart >= HOVER_DELAY_MILLIS) {
                    this.visible = true;
                }
            }
            return;
        }

        // Off both: keep the card up for a moment so a click that lands a few pixels wide still hits it.
        this.hoverStart = 0L;
        if (!this.visible) {
            return;
        }
        long now = Util.getMillis();
        if (this.outsideSince == 0L) {
            this.outsideSince = now;
        }
        if (now - this.outsideSince >= DISMISS_DELAY_MILLIS) {
            this.hide();
        }
    }

    private void hide() {
        this.visible = false;
        this.hoverStart = 0L;
        this.outsideSince = 0L;
    }

    private boolean isOver(double mouseX, double mouseY) {
        return mouseX >= this.x && mouseX < this.x + this.width
                && mouseY >= this.y && mouseY < this.y + HEIGHT;
    }

    private int buttonX(int index) {
        return this.x + this.width - PADDING - BUTTON_WIDTH * 2 - 3 + index * (BUTTON_WIDTH + 3);
    }

    /**
     * @return true when the click belonged to the card, so the screen stops there. A click inside the card but
     *     outside the buttons is swallowed as well: it should not reach the slot that happens to sit underneath.
     */
    boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!this.visible || !this.isOver(mouseX, mouseY)) {
            return false;
        }

        if (button != 0) {
            return true;
        }

        boolean jei = CreativeGridConfig.jeiSearchEnabled();
        boolean hit = false;
        if (isOverButton(mouseX, mouseY, 0)) {
            if (!jei) {
                CreativeGridConfig.setJeiSearchEnabled(true);
                hit = true;
            }
        } else if (isOverButton(mouseX, mouseY, 1)) {
            if (jei) {
                CreativeGridConfig.setJeiSearchEnabled(false);
                hit = true;
            }
        }

        if (hit) {
            CreativeGridConfig.save();
            this.onChanged.run();
        }

        return true;
    }

    private boolean isOverButton(double mouseX, double mouseY, int index) {
        int left = this.buttonX(index);
        int top = this.y + 3;
        return mouseX >= left && mouseX < left + BUTTON_WIDTH
                && mouseY >= top && mouseY < top + BUTTON_HEIGHT;
    }

    void render(GuiGraphics guiGraphics, Font font, int mouseX, int mouseY) {
        if (!this.visible) {
            return;
        }

        int x0 = this.x;
        int y0 = this.y;
        int x1 = x0 + this.width;
        int y1 = y0 + HEIGHT;
        guiGraphics.fill(x0, y0, x1, y1, BACKGROUND);
        guiGraphics.fill(x0, y0, x1, y0 + 1, BORDER);
        guiGraphics.fill(x0, y1 - 1, x1, y1, BORDER);
        guiGraphics.fill(x0, y0, x0 + 1, y1, BORDER);
        guiGraphics.fill(x1 - 1, y0, x1, y1, BORDER);

        guiGraphics.drawString(font, TITLE, x0 + PADDING, y0 + TITLE_Y, TITLE_COLOR, false);

        boolean jei = CreativeGridConfig.jeiSearchEnabled();
        this.renderButton(guiGraphics, font, 0, jei, mouseX, mouseY, JEI);
        this.renderButton(guiGraphics, font, 1, !jei, mouseX, mouseY, SIMPLE);

        guiGraphics.fill(x0 + PADDING, y0 + SEPARATOR_Y, x1 - PADDING, y0 + SEPARATOR_Y + 1, SEPARATOR);
        guiGraphics.drawString(font, PREFIXES, x0 + PADDING, y0 + PREFIX_Y, BODY_COLOR, false);
        guiGraphics.drawString(font, OPERATORS, x0 + PADDING, y0 + OPERATOR_Y, BODY_COLOR, false);
        guiGraphics.drawString(font, HINT, x0 + PADDING, y0 + HINT_Y, HINT_COLOR, false);
    }

    private void renderButton(
            GuiGraphics guiGraphics, Font font, int index, boolean active, int mouseX, int mouseY, Component label) {
        int left = this.buttonX(index);
        int top = this.y + 3;
        int right = left + BUTTON_WIDTH;
        int bottom = top + BUTTON_HEIGHT;
        boolean hovered = this.isOverButton(mouseX, mouseY, index);

        guiGraphics.fill(left, top, right, bottom,
                active ? BUTTON_FILL_ACTIVE : hovered ? BUTTON_FILL_HOVER : BUTTON_FILL);
        int border = active ? BUTTON_BORDER_ACTIVE : BUTTON_BORDER;
        guiGraphics.fill(left, top, right, top + 1, border);
        guiGraphics.fill(left, bottom - 1, right, bottom, border);
        guiGraphics.fill(left, top, left + 1, bottom, border);
        guiGraphics.fill(right - 1, top, right, bottom, border);

        String text = label.getString();
        int color = active ? BUTTON_TEXT_ACTIVE : BUTTON_TEXT;
        guiGraphics.drawString(font, text, (left + right) / 2 - font.width(text) / 2,
                top + (BUTTON_HEIGHT - 8) / 2, color, false);
    }
}
