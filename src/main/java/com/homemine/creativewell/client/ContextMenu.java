package com.homemine.creativewell.client;

import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Small single-option context menu used by the tab strips (favourite / unfavourite). */
public final class ContextMenu {
    private static final int PADDING_X = 5;
    private static final int HEIGHT = 16;

    private boolean open;
    private boolean closing;
    private long animStart;
    private long closeStart;

    private int x;
    private int y;
    private int width;
    private Component label = Component.empty();
    private Runnable action = () -> {
    };

    public boolean isOpen() {
        return this.open || this.closing;
    }

    public boolean isActive() {
        return this.open;
    }

    /** Opens the menu next to {@code anchorX}/{@code anchorY}, clamped so it stays on screen. */
    public void open(Component label, Runnable action, int anchorX, int anchorY, int screenWidth, int screenHeight,
            Font font) {
        this.label = label;
        this.action = action;
        this.width = font.width(label) + PADDING_X * 2;
        this.x = Math.max(2, Math.min(anchorX, screenWidth - this.width - 2));
        this.y = Math.max(2, Math.min(anchorY, screenHeight - HEIGHT - 2));
        this.open = true;
        this.closing = false;
        this.animStart = Util.getMillis();
    }

    public void close() {
        if (this.open) {
            this.open = false;
            this.closing = true;
            this.closeStart = Util.getMillis();
        }
    }

    public void clear() {
        this.open = false;
        this.closing = false;
    }

    private boolean inside(double mouseX, double mouseY) {
        return this.open && mouseX >= this.x && mouseX < this.x + this.width
                && mouseY >= this.y && mouseY < this.y + HEIGHT;
    }

    /** @return true when the click belonged to the menu (including closing it by clicking outside). */
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!this.isOpen()) {
            return false;
        }
        if (!this.open) {
            return true;
        }
        if (this.inside(mouseX, mouseY)) {
            if (button == 0) {
                Runnable run = this.action;
                this.close();
                run.run();
            }
            return true;
        }
        // A click anywhere else dismisses the menu, but the click is not swallowed.
        this.close();
        return false;
    }

    public void render(GuiGraphics guiGraphics, Font font, int mouseX, int mouseY) {
        if (!this.isOpen()) {
            return;
        }
        long now = Util.getMillis();
        float progress;
        if (this.open) {
            progress = UiAnimation.easeOutCubic(UiAnimation.progress(this.animStart, UiAnimation.FAST, now));
        } else {
            progress = 1F - UiAnimation.easeOutQuad(UiAnimation.progress(this.closeStart, UiAnimation.FAST, now));
            if (now - this.closeStart >= UiAnimation.FAST) {
                this.closing = false;
                return;
            }
        }
        if (progress <= 0.01F) {
            return;
        }

        boolean hovered = this.inside(mouseX, mouseY);
        int fill = hovered ? UiPalette.buttonHover() : UiPalette.panel();
        int border = UiPalette.panelBorder();
        int text = UiPalette.buttonText();

        guiGraphics.fill(this.x, this.y, this.x + this.width, this.y + HEIGHT,
                UiAnimation.withAlpha(border, progress));
        guiGraphics.fill(this.x + 1, this.y + 1, this.x + this.width - 1, this.y + HEIGHT - 1,
                UiAnimation.withAlpha(fill, progress));
        if (hovered) {
            guiGraphics.fill(this.x + 1, this.y + 1, this.x + 3, this.y + HEIGHT - 1,
                    UiAnimation.withAlpha(UiPalette.accent(), progress));
        }
        guiGraphics.drawString(font, this.label, this.x + PADDING_X, this.y + (HEIGHT - 8) / 2,
                UiAnimation.withAlpha(text, progress), false);
    }
}
