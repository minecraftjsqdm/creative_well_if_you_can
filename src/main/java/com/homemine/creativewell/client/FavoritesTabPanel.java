package com.homemine.creativewell.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The vertical strip of favourite pages down the right edge of {@link CreativeGridScreen}.
 *
 * <p>The built-in common items page is pinned to the top; favourited creative tabs follow below it and scroll
 * like the left strip does. Drawing mirrors {@link TabListPanel} with the scrollbar on the inner edge.</p>
 */
public final class FavoritesTabPanel {
    private static final int BUTTON_WIDTH = 32;
    private static final int ICON_SIZE = 16;
    private static final int ICON_INSET_X = (BUTTON_WIDTH - ICON_SIZE) / 2;
    private static final int ICON_INSET_Y = 2;
    private static final int CAPTION_HEIGHT = 10;
    private static final int CAPTION_GAP = 2;
    private static final int BUTTON_HEIGHT = ICON_INSET_Y + ICON_SIZE + CAPTION_GAP + CAPTION_HEIGHT + ICON_INSET_Y;
    private static final int SCROLLBAR_WIDTH = 3;
    private static final int THUMB_MIN_HEIGHT = 12;
    /** Inset from the inner (left) edge of the strip to the scrollbar; mirrors the left strip's layout. */
    private static final int SCROLLBAR_INSET = 0;
    private static final int BUTTON_LEFT_INSET = SCROLLBAR_WIDTH + 1;
    private static final Object COMMON_KEY = new Object();

    private final List<SidebarEntry> entries = new ArrayList<>();
    private final Map<Object, Long> appearAt = new HashMap<>();

    private int barLeft;
    private int listTop;
    private int listBottom;
    private int scroll;
    private float smoothScroll;
    private long lastFrameMillis;
    private boolean dragging;

    private int hoveredIndex = -1;
    private float hoverProgress;
    private float accentY = -1F;

    private static Component commonName() {
        return Component.translatable("creativewell.favorites.common");
    }

    private static Component nameOf(CreativeModeTab tab) {
        return tab.getDisplayName();
    }

    private static ItemStack iconOf(SidebarEntry entry) {
        return entry.commonItems() ? new ItemStack(Items.NETHER_STAR) : entry.tab().getIconItem();
    }

    private Object keyOf(SidebarEntry entry) {
        if (entry.commonItems()) {
            return COMMON_KEY;
        }
        ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(entry.tab());
        return id != null ? id : entry.tab();
    }

    /** Rebuilds the entry list from {@link FavoriteStore}; newly added entries get a slide-in stamp. */
    public void refreshEntries() {
        Set<Object> oldKeys = new HashSet<>();
        for (SidebarEntry entry : this.entries) {
            oldKeys.add(this.keyOf(entry));
        }
        this.entries.clear();
        this.entries.add(SidebarEntry.common());
        long now = Util.getMillis();
        for (CreativeModeTab tab : FavoriteStore.favoriteTabs()) {
            this.entries.add(SidebarEntry.category(tab));
        }
        for (SidebarEntry entry : this.entries) {
            Object key = this.keyOf(entry);
            if (!oldKeys.contains(key)) {
                this.appearAt.put(key, now);
            }
        }
        this.appearAt.keySet().removeIf(key -> this.entries.stream().noneMatch(e -> this.keyOf(e).equals(key)));
        this.clampScroll();
    }

    public List<SidebarEntry> entries() {
        return this.entries;
    }

    public void updatePosition(int barLeft, int topPos, int panelHeight) {
        this.barLeft = barLeft;
        this.listTop = topPos + 1;
        this.listBottom = topPos + panelHeight - 1;
        this.clampScroll();
    }

    // ------------------------------------------------------------------
    // Geometry
    // ------------------------------------------------------------------

    private int pinnedHeight() {
        return BUTTON_HEIGHT;
    }

    private int scrollTop() {
        return this.listTop + this.pinnedHeight();
    }

    private int contentHeight() {
        return Math.max(0, this.entries.size() - 1) * BUTTON_HEIGHT;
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
        return this.barLeft + SCROLLBAR_INSET;
    }

    private int buttonX0() {
        return this.barLeft + BUTTON_LEFT_INSET;
    }

    private int displayedScroll() {
        return Math.round(this.smoothScroll);
    }

    private boolean insideStrip(double mouseX, double mouseY) {
        return mouseX >= (double) this.barLeft
                && mouseX < (double) (this.barLeft + CreativeGridLayout.RIGHT_TAB_BAR_WIDTH)
                && mouseY >= (double) this.listTop && mouseY < (double) this.listBottom;
    }

    private boolean insideScrollbar(double mouseX, double mouseY) {
        return this.canScroll() && this.insideStrip(mouseX, mouseY)
                && mouseX >= (double) this.scrollbarX()
                && mouseX < (double) (this.scrollbarX() + SCROLLBAR_WIDTH);
    }

    private int thumbHeight() {
        int track = this.viewHeight();
        return Math.max(THUMB_MIN_HEIGHT, track * track / Math.max(1, this.contentHeight()));
    }

    private int thumbY() {
        int travel = this.viewHeight() - this.thumbHeight();
        return this.scrollTop() + (travel <= 0 ? 0 : this.scroll * travel / Math.max(1, this.maxScroll()));
    }

    @Nullable
    public SidebarEntry entryAt(double mouseX, double mouseY) {
        if (!this.insideStrip(mouseX, mouseY)) {
            return null;
        }
        int offset = (int) (mouseY - this.listTop);
        int index;
        if (offset < this.pinnedHeight()) {
            index = offset / BUTTON_HEIGHT;
        } else {
            index = 1 + (offset - this.pinnedHeight() + this.displayedScroll()) / BUTTON_HEIGHT;
        }
        return index >= 0 && index < this.entries.size() ? this.entries.get(index) : null;
    }

    /** Screen-pixel centre of the button for {@code entry}, clamped on screen; used to anchor the context menu. */
    public int buttonRight(SidebarEntry entry) {
        int index = this.entries.indexOf(entry);
        int top = this.buttonTop(index);
        return this.buttonX0() + BUTTON_WIDTH;
    }

    public int buttonTop(SidebarEntry entry) {
        return this.buttonTop(this.entries.indexOf(entry));
    }

    private int buttonTop(int index) {
        if (index < 0) {
            return this.listTop;
        }
        if (index == 0) {
            return this.listTop;
        }
        return this.scrollTop() + (index - 1) * BUTTON_HEIGHT - this.displayedScroll();
    }

    // ------------------------------------------------------------------
    // Input
    // ------------------------------------------------------------------

    /** Left click either grabs the scrollbar or returns the entry to select. Right clicks are ignored here. */
    @Nullable
    public SidebarEntry mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return null;
        }
        if (this.insideScrollbar(mouseX, mouseY)) {
            this.dragging = true;
            this.dragTo(mouseY);
            return null;
        }
        return this.entryAt(mouseX, mouseY);
    }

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

    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        if (!this.canScroll() || !this.insideStrip(mouseX, mouseY)) {
            return false;
        }
        this.scroll = Mth.clamp(this.scroll - (int) (scrollY * BUTTON_HEIGHT), 0, this.maxScroll());
        return true;
    }

    // ------------------------------------------------------------------
    // Rendering
    // ------------------------------------------------------------------

    /**
     * Draws the strip and returns the entry under the cursor so the screen can show its tooltip.
     */
    @Nullable
    public SidebarEntry render(GuiGraphics guiGraphics, Font font, int mouseX, int mouseY,
            @Nullable CreativeModeTab selectedTab, boolean commonSelected) {
        long now = Util.getMillis();
        long previousFrame = this.lastFrameMillis;
        this.smoothScroll = UiAnimation.smoothTowards(this.smoothScroll, this.scroll, now, previousFrame, 55F);

        SidebarEntry hovered = this.entryAt(mouseX, mouseY);
        int hoveredNow = hovered == null ? -1 : this.entries.indexOf(hovered);
        if (hoveredNow != this.hoveredIndex) {
            this.hoveredIndex = hoveredNow;
            this.hoverProgress = 0F;
        }
        this.hoverProgress = UiAnimation.smoothTowards(this.hoverProgress, hoveredNow >= 0 ? 1F : 0F, now,
                previousFrame, 35F);

        int accentTarget = -1;
        for (int index = 0; index < this.entries.size(); index++) {
            SidebarEntry entry = this.entries.get(index);
            boolean highlighted = entry.commonItems() ? commonSelected
                    : selectedTab != null && entry.tab() == selectedTab;
            if (!highlighted) {
                continue;
            }
            int buttonTop = this.buttonTop(index);
            int areaTop = index == 0 ? this.listTop : this.scrollTop();
            if (buttonTop + BUTTON_HEIGHT > areaTop && buttonTop < this.listBottom) {
                accentTarget = buttonTop;
            }
            break;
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

        for (int index = 0; index < this.entries.size(); index++) {
            SidebarEntry entry = this.entries.get(index);
            boolean pinned = index == 0;
            int areaTop = pinned ? this.listTop : this.scrollTop();
            int buttonTop = this.buttonTop(index);
            int buttonBottom = buttonTop + BUTTON_HEIGHT;
            if (buttonBottom <= areaTop || buttonTop >= this.listBottom) {
                continue;
            }

            boolean selected = entry.commonItems() ? commonSelected
                    : selectedTab != null && entry.tab() == selectedTab;
            float hover = index == this.hoveredIndex ? this.hoverProgress : 0F;
            int color = selected ? UiPalette.buttonSelected()
                    : UiAnimation.lerpColor(UiPalette.button(), UiPalette.buttonHover(), hover);

            long appearStart = this.appearAt.getOrDefault(this.keyOf(entry), 0L);
            float appear = appearStart > 0L
                    ? UiAnimation.easeOutCubic(UiAnimation.progress(appearStart, UiAnimation.SLOW, now))
                    : 1F;
            int alpha = (int) (255 * appear);
            int shift = Math.round((1F - appear) * 5F);

            int x0 = this.buttonX0() + shift;
            int x1 = x0 + BUTTON_WIDTH;
            int y0 = Math.max(buttonTop, areaTop);
            int y1 = Math.min(buttonBottom, this.listBottom);
            int borderColor = UiAnimation.withAlpha(UiPalette.buttonBorder(), alpha / 255F);
            int fillColor = UiAnimation.withAlpha(color, alpha / 255F);

            guiGraphics.fill(x0, y0, x1, y1, borderColor);
            guiGraphics.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, fillColor);
            if (UiPalette.bevel()) {
                guiGraphics.fill(x0 + 1, y0 + 1, x1 - 1, y0 + 2, UiAnimation.withAlpha(UiPalette.panelHighlight(), alpha / 255F));
                guiGraphics.fill(x0 + 1, y0 + 1, x0 + 2, y1 - 1, UiAnimation.withAlpha(UiPalette.panelHighlight(), alpha / 255F));
                guiGraphics.fill(x0 + 1, y1 - 2, x1 - 1, y1 - 1, UiAnimation.withAlpha(UiPalette.panelShadow(), alpha / 255F));
                guiGraphics.fill(x1 - 2, y0 + 1, x1 - 1, y1 - 1, UiAnimation.withAlpha(UiPalette.panelShadow(), alpha / 255F));
            }
            if (UiPalette.layered()) {
                guiGraphics.fill(x0 + 1, y0 + 1, x1 - 1, y0 + 2, UiAnimation.withAlpha(UiPalette.layerLight(), alpha / 255F));
                guiGraphics.fill(x0 + 1, y0 + 1, x0 + 2, y1 - 1, UiAnimation.withAlpha(UiPalette.layerLight(), alpha / 255F));
                guiGraphics.fill(x0 + 1, y1 - 2, x1 - 1, y1 - 1, UiAnimation.withAlpha(UiPalette.layerDark(), alpha / 255F));
                guiGraphics.fill(x1 - 2, y0 + 1, x1 - 1, y1 - 1, UiAnimation.withAlpha(UiPalette.layerDark(), alpha / 255F));
            }

            boolean fullyVisible = buttonTop >= areaTop && buttonBottom <= this.listBottom;
            if (fullyVisible && appear > 0.35F) {
                ItemStack icon = iconOf(entry);
                guiGraphics.renderItem(icon, x0 + ICON_INSET_X, buttonTop + ICON_INSET_Y);
                guiGraphics.renderItemDecorations(font, icon, x0 + ICON_INSET_X, buttonTop + ICON_INSET_Y);
            }

            if (fullyVisible) {
                Component display = entry.commonItems() ? commonName() : nameOf(entry.tab());
                String text = display.getString();
                int clipLeft = x0 + 1;
                int clipRight = x1 - 1;
                int top = buttonTop + ICON_INSET_Y + ICON_SIZE + CAPTION_GAP;
                int textY = top + (CAPTION_HEIGHT - font.lineHeight) / 2;
                int textWidth = font.width(text);
                int room = clipRight - clipLeft;
                int textColor = UiAnimation.withAlpha(UiPalette.caption(), alpha / 255F);
                if (textWidth <= room) {
                    guiGraphics.drawString(font, text, clipLeft + (room - textWidth) / 2, textY, textColor, false);
                } else {
                    int span = textWidth + 14;
                    int offset = (int) ((now / 40L) % (long) span);
                    guiGraphics.enableScissor(clipLeft, top, clipRight, top + CAPTION_HEIGHT);
                    guiGraphics.drawString(font, text, clipLeft - offset, textY, textColor, false);
                    guiGraphics.drawString(font, text, clipLeft - offset + span, textY, textColor, false);
                    guiGraphics.disableScissor();
                }
            }
        }

        // Sliding accent bar for the highlighted entry, drawn last so captions cannot cover it.
        if (this.accentY >= 0F) {
            int top = Math.max(this.listTop + 1, Math.round(this.accentY) + 1);
            int bottom = Math.min(this.listBottom - 1, Math.round(this.accentY) + BUTTON_HEIGHT - 1);
            if (top < bottom) {
                guiGraphics.fill(this.buttonX0() + 1, top, this.buttonX0() + 3, bottom, UiPalette.accent());
            }
        }

        this.renderScrollbar(guiGraphics);
        return hovered;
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
