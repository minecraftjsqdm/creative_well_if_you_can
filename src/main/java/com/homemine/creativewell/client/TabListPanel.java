package com.homemine.creativewell.client;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.CreativeModeTabRegistry;

/**
 * The vertical tab strip down the left edge of {@link CreativeGridScreen}.
 *
 * <p>Vanilla shows at most ten tabs in two horizontal rows above and below the panel, which runs out of room as soon
 * as a few mods add their own tab. Here every tab lives in a single column that scrolls with the mouse wheel or by
 * dragging its own scrollbar, so the count is unbounded.</p>
 *
 * <p>The panel owns no {@link net.minecraft.client.gui.components.AbstractWidget}s: it is plain geometry plus direct
 * drawing, and the screen forwards mouse events to it.</p>
 */
public final class TabListPanel {
    private static final int BUTTON_LEFT_INSET = 2;
    /** Width of a tab button. Equal to {@link #BUTTON_HEIGHT} so every tab is a square. */
    private static final int BUTTON_WIDTH = 32;
    /** Side length of the icon a button shows above its caption. */
    private static final int ICON_SIZE = 16;
    private static final int ICON_INSET_X = (BUTTON_WIDTH - ICON_SIZE) / 2;
    private static final int ICON_INSET_Y = 2;
    /** Height of the caption strip along the bottom of every button. */
    private static final int CAPTION_HEIGHT = 10;
    /** Gap between a button's icon and its caption. */
    private static final int CAPTION_GAP = 2;
    /** Gap between the two copies of a caption while it scrolls past. */
    private static final int CAPTION_SPACING = 14;
    /** Milliseconds per pixel of a caption marquee. */
    private static final long MARQUEE_MS_PER_PIXEL = 40L;
    private static final int BUTTON_HEIGHT = ICON_INSET_Y + ICON_SIZE + CAPTION_GAP + CAPTION_HEIGHT + ICON_INSET_Y;
    private static final int SCROLLBAR_WIDTH = 3;
    private static final int THUMB_MIN_HEIGHT = 12;
    /** Full width of the tab strip, so the panel's geometry has a single source for this number. */
    public static final int TAB_BAR_WIDTH = BUTTON_LEFT_INSET + BUTTON_WIDTH + SCROLLBAR_WIDTH + 1;

    private final List<CreativeModeTab> tabs = new ArrayList<>();

    private int leftPos;
    private int listTop;
    private int listBottom;
    /** How many leading tabs never scroll; they keep their place at the top of the strip. */
    private int pinnedCount;
    private int scroll;
    private float smoothScroll;
    private long lastFrameMillis;
    private float hoverProgress;
    @Nullable
    private CreativeModeTab hoveredTab;
    private float accentY = -1F;

    private boolean dragging;

    private int displayedScroll() {
        return Math.round(this.smoothScroll);
    }

    /**
     * Rebuilds the displayed tab list. Catches mods that register their tab after the first screen open, and drops
     * category tabs that ended up empty because their feature flags are disabled.
     *
     * <p>The saved hotbars and the search tab are pinned to the top in that order. Neither is part of the sorted
     * category list, which is why vanilla shows them in the corner rows instead.</p>
     */
    public void refreshTabs() {
        this.tabs.clear();
        this.pinnedCount = 0;
        if (this.addPinnedTab(CreativeModeTabs.HOTBAR)) {
            this.pinnedCount++;
        }
        if (this.addPinnedTab(CreativeModeTabs.SEARCH)) {
            this.pinnedCount++;
        }

        CreativeModeTabRegistry.getSortedCreativeModeTabs().stream()
                .filter(CreativeModeTab::shouldDisplay)
                .filter(tab -> !this.tabs.contains(tab))
                .forEach(this.tabs::add);

        this.clampScroll();
    }

    /** Adds the tab registered under {@code key}, unless the {@link net.minecraft.core.Registry} has no such tab. */
    private boolean addPinnedTab(ResourceKey<CreativeModeTab> key) {
        CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(key);
        if (tab != null && !this.tabs.contains(tab)) {
            this.tabs.add(tab);
            return true;
        }
        return false;
    }

    /** Anchors the strip to the panel. Must be called after {@code leftPos}/{@code topPos} are known. */
    public void updatePosition(int leftPos, int topPos, int panelHeight) {
        this.leftPos = leftPos;
        this.listTop = topPos + 1;
        // The buttons stop one pixel above the panel's bottom border.
        this.listBottom = topPos + panelHeight - 1;
        this.clampScroll();
    }

    public List<CreativeModeTab> tabs() {
        return this.tabs;
    }

    public int indexOf(CreativeModeTab tab) {
        return this.tabs.indexOf(tab);
    }

    @Nullable
    public CreativeModeTab firstTab() {
        return this.tabs.isEmpty() ? null : this.tabs.get(0);
    }

    // ------------------------------------------------------------------
    // Geometry
    // ------------------------------------------------------------------

    /** Total height of the pinned buttons that stay at the top of the strip. */
    private int pinnedHeight() {
        return this.pinnedCount * BUTTON_HEIGHT;
    }

    /** First pixel below the pinned buttons, where the scrolling part of the strip starts. */
    private int scrollTop() {
        return this.listTop + this.pinnedHeight();
    }

    private int contentHeight() {
        return (this.tabs.size() - this.pinnedCount) * BUTTON_HEIGHT;
    }

    private int viewHeight() {
        return this.listBottom - this.scrollTop();
    }

    private int maxScroll() {
        return Math.max(0, this.contentHeight() - this.viewHeight());
    }

    public boolean canScroll() {
        return this.maxScroll() > 0;
    }

    private void clampScroll() {
        this.scroll = Mth.clamp(this.scroll, 0, this.maxScroll());
    }

    private int scrollbarX() {
        return this.leftPos + CreativeGridLayout.TAB_BAR_WIDTH - SCROLLBAR_WIDTH;
    }

    private boolean insideScrollbar(double mouseX, double mouseY) {
        return this.canScroll()
                && mouseX >= (double) this.scrollbarX() && mouseX < (double) (this.scrollbarX() + SCROLLBAR_WIDTH)
                && mouseY >= (double) this.scrollTop() && mouseY < (double) this.listBottom;
    }

    private int thumbHeight() {
        int track = this.viewHeight();
        return Math.max(THUMB_MIN_HEIGHT, track * track / Math.max(1, this.contentHeight()));
    }

    private int thumbY() {
        int travel = this.viewHeight() - this.thumbHeight();
        return this.scrollTop() + (travel <= 0 ? 0 : this.scroll * travel / Math.max(1, this.maxScroll()));
    }

    /** Scrolls the least amount that brings {@code tab} fully into view. */
    public void ensureVisible(CreativeModeTab tab) {
        int index = this.tabs.indexOf(tab);
        if (index < this.pinnedCount) {
            return;
        }

        int top = (index - this.pinnedCount) * BUTTON_HEIGHT;
        if (top < this.scroll) {
            this.scroll = top;
        } else if (top + BUTTON_HEIGHT > this.scroll + this.viewHeight()) {
            this.scroll = top + BUTTON_HEIGHT - this.viewHeight();
        }

        this.clampScroll();
    }

    @Nullable
    public CreativeModeTab tabAt(double mouseX, double mouseY) {
        if (mouseX < (double) this.leftPos || mouseX >= (double) (this.leftPos + CreativeGridLayout.TAB_BAR_WIDTH)
                || mouseY < (double) this.listTop || mouseY >= (double) this.listBottom) {
            return null;
        }

        int offset = (int) (mouseY - (double) this.listTop);
        int index;
        if (offset < this.pinnedHeight()) {
            index = offset / BUTTON_HEIGHT;
        } else {
            index = this.pinnedCount + (offset - this.pinnedHeight() + this.displayedScroll()) / BUTTON_HEIGHT;
        }
        return index >= 0 && index < this.tabs.size() ? this.tabs.get(index) : null;
    }

    // ------------------------------------------------------------------
    // Input
    // ------------------------------------------------------------------

    /**
     * Handles the press. Tabs switch on the press, exactly like the vanilla tabs do, so no matching release is
     * needed to commit the choice.
     *
     * @return the tab to make current, or {@code null} when the press grabbed the scrollbar or missed every tab.
     */
    @Nullable
    public CreativeModeTab mouseClicked(double mouseX, double mouseY) {
        if (this.insideScrollbar(mouseX, mouseY)) {
            this.dragging = true;
            this.dragTo(mouseY);
            return null;
        }

        return this.tabAt(mouseX, mouseY);
    }

    /** Releases the strip: stops a scrollbar drag and forgets the press. */
    public void mouseReleased() {
        this.dragging = false;
    }

    public boolean mouseDragged(double mouseY) {
        if (!this.dragging) {
            return false;
        }

        this.dragTo(mouseY);
        return true;
    }

    private void dragTo(double mouseY) {
        int travel = this.viewHeight() - this.thumbHeight();
        if (travel <= 0) {
            return;
        }

        float ratio = (float) (mouseY - this.scrollTop() - this.thumbHeight() / 2.0) / (float) travel;
        this.scroll = Math.round(Mth.clamp(ratio, 0.0F, 1.0F) * this.maxScroll());
        this.clampScroll();
    }

    /** @return {@code true} when the cursor is over the strip and the wheel was applied to it. */
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        if (!this.canScroll()
                || mouseX < (double) this.leftPos || mouseX >= (double) (this.leftPos + CreativeGridLayout.TAB_BAR_WIDTH)
                || mouseY < (double) this.listTop || mouseY >= (double) this.listBottom) {
            return false;
        }

        this.scroll = Mth.clamp(this.scroll - (int) (scrollY * BUTTON_HEIGHT), 0, this.maxScroll());
        return true;
    }

    // ------------------------------------------------------------------
    // Rendering
    // ------------------------------------------------------------------

    /**
     * Draws every tab button and the scrollbar.
     *
     * @return the tab under the cursor, so the caller can render its tooltip once the item pass is done.
     */
    @Nullable
    public CreativeModeTab render(GuiGraphics guiGraphics, Font font, int mouseX, int mouseY, CreativeModeTab selectedTab) {
        long now = Util.getMillis();
        long previousFrame = this.lastFrameMillis;
        this.smoothScroll = UiAnimation.smoothTowards(this.smoothScroll, this.scroll, now, previousFrame, 55F);
        CreativeModeTab hovered = this.tabAt(mouseX, mouseY);
        boolean hoverChanged = hovered != this.hoveredTab;
        if (hoverChanged) {
            this.hoveredTab = hovered;
            this.hoverProgress = 0F;
        }
        this.hoverProgress = UiAnimation.smoothTowards(this.hoverProgress, hovered != null ? 1F : 0F, now,
                previousFrame, 35F);

        int accentTarget = -1;
        int selectedIndex = this.tabs.indexOf(selectedTab);
        if (selectedIndex >= 0) {
            boolean pinned = selectedIndex < this.pinnedCount;
            int areaTop = pinned ? this.listTop : this.scrollTop();
            int top = pinned
                    ? this.listTop + selectedIndex * BUTTON_HEIGHT
                    : this.scrollTop() + (selectedIndex - this.pinnedCount) * BUTTON_HEIGHT - this.displayedScroll();
            if (top + BUTTON_HEIGHT > areaTop && top < this.listBottom) {
                accentTarget = top;
            }
        }
        if (accentTarget >= 0) {
            if (this.accentY < 0F) {
                this.accentY = accentTarget;
            } else {
                this.accentY = UiAnimation.smoothTowards(this.accentY, accentTarget, now, previousFrame, 45F);
            }
        } else {
            this.accentY = -1F;
        }
        this.lastFrameMillis = now;

        for (int index = 0; index < this.tabs.size(); index++) {
            boolean pinned = index < this.pinnedCount;
            int areaTop = pinned ? this.listTop : this.scrollTop();
            int buttonTop = pinned
                    ? this.listTop + index * BUTTON_HEIGHT
                    : this.scrollTop() + (index - this.pinnedCount) * BUTTON_HEIGHT - this.displayedScroll();
            int buttonBottom = buttonTop + BUTTON_HEIGHT;
            if (buttonBottom <= areaTop || buttonTop >= this.listBottom) {
                continue;
            }

            CreativeModeTab tab = this.tabs.get(index);
            boolean selected = tab == selectedTab;
            int color = selected ? UiPalette.buttonSelected()
                    : UiAnimation.lerpColor(UiPalette.button(), UiPalette.buttonHover(),
                            tab == hovered ? this.hoverProgress : 0F);

            int x0 = this.leftPos + BUTTON_LEFT_INSET;
            int x1 = x0 + BUTTON_WIDTH;
            int y0 = Math.max(buttonTop, areaTop);
            int y1 = Math.min(buttonBottom, this.listBottom);

            guiGraphics.fill(x0, y0, x1, y1, UiPalette.buttonBorder());
            guiGraphics.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, color);
            if (UiPalette.bevel()) {
                guiGraphics.fill(x0 + 1, y0 + 1, x1 - 1, y0 + 2, UiPalette.panelHighlight());
                guiGraphics.fill(x0 + 1, y0 + 1, x0 + 2, y1 - 1, UiPalette.panelHighlight());
                guiGraphics.fill(x0 + 1, y1 - 2, x1 - 1, y1 - 1, UiPalette.panelShadow());
                guiGraphics.fill(x1 - 2, y0 + 1, x1 - 1, y1 - 1, UiPalette.panelShadow());
            }
            if (UiPalette.layered()) {
                guiGraphics.fill(x0 + 1, y0 + 1, x1 - 1, y0 + 2, UiPalette.layerLight());
                guiGraphics.fill(x0 + 1, y0 + 1, x0 + 2, y1 - 1, UiPalette.layerLight());
                guiGraphics.fill(x0 + 1, y1 - 2, x1 - 1, y1 - 1, UiPalette.layerDark());
                guiGraphics.fill(x1 - 2, y0 + 1, x1 - 1, y1 - 1, UiPalette.layerDark());
            }

            // A partly scrolled button is clipped, and its icon would spill into its neighbour.
            if (buttonTop >= areaTop && buttonBottom <= this.listBottom) {
                ItemStack icon = tab.getIconItem();
                guiGraphics.renderItem(icon, x0 + ICON_INSET_X, buttonTop + ICON_INSET_Y);
                guiGraphics.renderItemDecorations(font, icon, x0 + ICON_INSET_X, buttonTop + ICON_INSET_Y);
            }

            this.renderCaption(guiGraphics, font, tab, x0, x1, buttonTop, areaTop);

        }

        // Sliding accent bar for the selected tab, painted last so captions cannot cover it.
        if (this.accentY >= 0F) {
            int top = Math.max(this.listTop + 1, Math.round(this.accentY) + 1);
            int bottom = Math.min(this.listBottom - 1, Math.round(this.accentY) + BUTTON_HEIGHT - 1);
            if (top < bottom) {
                guiGraphics.fill(this.leftPos + BUTTON_LEFT_INSET + 1, top,
                        this.leftPos + BUTTON_LEFT_INSET + 3, bottom, UiPalette.accent());
            }
        }

        this.renderScrollbar(guiGraphics);
        return hovered;
    }

    /**
     * Names {@code tab} in the strip along the bottom of its own button, so every tab says what it holds instead of
     * only the selected one. The strip is far too narrow for a whole tab name, so a caption that does not fit scrolls
     * past and repeats rather than being cut off.
     */
    private void renderCaption(
            GuiGraphics guiGraphics, Font font, CreativeModeTab tab, int x0, int x1, int buttonTop, int areaTop) {
        int clipLeft = x0 + 1;
        int clipRight = x1 - 1;
        int top = buttonTop + ICON_INSET_Y + ICON_SIZE + CAPTION_GAP;
        int clipTop = Math.max(top, areaTop);
        int clipBottom = Math.min(top + CAPTION_HEIGHT, this.listBottom);
        if (clipTop >= clipBottom) {
            return;
        }

        String text = tab.getDisplayName().getString();
        int room = clipRight - clipLeft;
        int textY = top + (CAPTION_HEIGHT - font.lineHeight) / 2;
        int textWidth = font.width(text);
        if (textWidth <= room) {
            guiGraphics.drawString(font, text, clipLeft + (room - textWidth) / 2, textY, UiPalette.caption(), false);
            return;
        }

        int span = textWidth + CAPTION_SPACING;
        int offset = (int) ((Util.getMillis() / MARQUEE_MS_PER_PIXEL) % (long) span);
        guiGraphics.enableScissor(clipLeft, clipTop, clipRight, clipBottom);
        guiGraphics.drawString(font, text, clipLeft - offset, textY, UiPalette.caption(), false);
        guiGraphics.drawString(font, text, clipLeft - offset + span, textY, UiPalette.caption(), false);
        guiGraphics.disableScissor();
    }

    private void renderScrollbar(GuiGraphics guiGraphics) {
        if (!this.canScroll()) {
            return;
        }

        int x = this.scrollbarX();
        int top = this.scrollTop();
        guiGraphics.fill(x, top, x + SCROLLBAR_WIDTH, this.listBottom, UiPalette.scrollTrack());
        int thumbY = this.thumbY();
        guiGraphics.fill(x, thumbY, x + SCROLLBAR_WIDTH, thumbY + this.thumbHeight(), UiPalette.scrollThumb());
    }
}
