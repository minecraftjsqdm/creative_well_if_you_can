package com.homemine.creativewell.client;

import net.minecraft.util.Mth;

/**
 * Pure geometry for {@link CreativeGridScreen}, recomputed from the GUI-scaled screen size.
 *
 * <p>The panel is never a fixed 195x136 box: the number of columns and rows is derived from the room
 * that is actually available, so the item grid grows with the window. All coordinates are relative to
 * the panel's top-left corner ({@code leftPos}/{@code topPos}), matching what {@link net.minecraft.world.inventory.Slot}
 * expects.</p>
 */
public final class CreativeGridLayout {
    /** Side length of a single slot cell. */
    public static final int CELL = 18;
    /** Width of the vertical tab strip along the left edge of the panel. */
    public static final int TAB_BAR_WIDTH = TabListPanel.TAB_BAR_WIDTH;
    /** Width of the favourites strip along the right edge of the panel. */
    public static final int RIGHT_TAB_BAR_WIDTH = TAB_BAR_WIDTH;
    /** Width of the scroll track along the right edge of the grid. */
    public static final int SCROLLBAR_WIDTH = 12;
    /** Height reserved at the top of the panel for the search bar. */
    public static final int SEARCH_BAR_HEIGHT = 14;
    /** Height reserved at the bottom of the panel for the player inventory + hotbar (all modules shown). */
    public static final int PLAYER_AREA_HEIGHT = 100;
    /** Gap between the panel's inner blocks. */
    public static final int PADDING = 4;
    /** Gap between the panel and the screen edge. */
    public static final int MARGIN = 4;
    /** The grid never drops below a single vanilla row. */
    public static final int MIN_COLUMNS = 9;
    /** Width and height of the crafting grid, in slots. */
    public static final int CRAFT_GRID_SIZE = 3;
    /** Gap between the crafting grid and its result slot; the arrow is drawn in here. */
    public static final int CRAFT_RESULT_GAP = 16;
    /** Gap between the crafting block and the backpack block of the player area. */
    public static final int CRAFT_PLAYER_GAP = 8;
    /** Gap between the backpack block and the armor block of the player area. */
    public static final int PLAYER_ARMOR_GAP = 6;
    /** Side length of the gear button that opens the settings panel. */
    public static final int GEAR_SIZE = 14;
    /** Gap between the search field and the gear button. */
    public static final int GEAR_GAP = 2;
    /** Width of the player model box in the player area. */
    public static final int AVATAR_WIDTH = 46;
    /** Height of the player model box in the player area. */
    public static final int AVATAR_HEIGHT = 62;
    /** Gap between the player model box and the crafting grid. */
    public static final int AVATAR_GAP = 4;
    /** Width of the crafting grid + result arrow + result slot. */
    private static final int CRAFT_BLOCK_WIDTH = CRAFT_GRID_SIZE * CELL + CRAFT_RESULT_GAP + CELL;
    /** Width of the crafting + backpack + armor blocks, without the player model box. */
    public static final int PLAYER_BLOCK_WIDTH = CRAFT_BLOCK_WIDTH
            + CRAFT_PLAYER_GAP + 9 * CELL + PLAYER_ARMOR_GAP + 2 * CELL;
    /** Width the player area needs when every module is shown. */
    public static final int PLAYER_BAND_WIDTH = AVATAR_WIDTH + AVATAR_GAP + PLAYER_BLOCK_WIDTH;
    /** Width of the hotbar + destroy block when the backpack is hidden. */
    private static final int HOTBAR_BLOCK_WIDTH = 9 * CELL + PADDING + CELL;

    private final int panelX;
    private final int panelY;
    private final int panelWidth;
    private final int panelHeight;
    private final int columns;
    private final int rows;
    private final int gridX;
    private final int gridY;
    private final int searchX;
    private final int searchY;
    private final int searchWidth;
    private final int scrollbarX;
    private final int scrollbarY;
    private final int scrollbarHeight;
    private final int inventoryX;
    private final int inventoryY;
    private final int hotbarX;
    private final int hotbarY;
    private final int armorX;
    private final int armorY;
    private final int offhandX;
    private final int offhandY;
    private final int destroyX;
    private final int destroyY;
    private final int craftingX;
    private final int craftingY;
    private final int resultX;
    private final int resultY;
    private final int gearX;
    private final int gearY;
    private final int avatarX;
    private final int avatarY;
    private final int rightBarX;
    private final boolean showCrafting;
    private final boolean showPaperDoll;
    private final boolean showInventory;

    private CreativeGridLayout(
            int panelX, int panelY, int panelWidth, int panelHeight, int columns, int rows,
            int gridX, int gridY, int searchX, int searchY, int searchWidth,
            int scrollbarX, int scrollbarY, int scrollbarHeight,
            int inventoryX, int inventoryY, int hotbarX, int hotbarY,
            int armorX, int armorY, int offhandX, int offhandY,
            int destroyX, int destroyY,
            int craftingX, int craftingY, int resultX, int resultY,
            int gearX, int gearY, int avatarX, int avatarY,
            int rightBarX, boolean showCrafting, boolean showPaperDoll, boolean showInventory) {
        this.panelX = panelX;
        this.panelY = panelY;
        this.panelWidth = panelWidth;
        this.panelHeight = panelHeight;
        this.columns = columns;
        this.rows = rows;
        this.gridX = gridX;
        this.gridY = gridY;
        this.searchX = searchX;
        this.searchY = searchY;
        this.searchWidth = searchWidth;
        this.scrollbarX = scrollbarX;
        this.scrollbarY = scrollbarY;
        this.scrollbarHeight = scrollbarHeight;
        this.inventoryX = inventoryX;
        this.inventoryY = inventoryY;
        this.hotbarX = hotbarX;
        this.hotbarY = hotbarY;
        this.armorX = armorX;
        this.armorY = armorY;
        this.offhandX = offhandX;
        this.offhandY = offhandY;
        this.destroyX = destroyX;
        this.destroyY = destroyY;
        this.craftingX = craftingX;
        this.craftingY = craftingY;
        this.resultX = resultX;
        this.resultY = resultY;
        this.gearX = gearX;
        this.gearY = gearY;
        this.avatarX = avatarX;
        this.avatarY = avatarY;
        this.rightBarX = rightBarX;
        this.showCrafting = showCrafting;
        this.showPaperDoll = showPaperDoll;
        this.showInventory = showInventory;
    }

    /** Layout with every player module visible, for tests and the initial placeholder geometry. */
    public static CreativeGridLayout compute(
            int screenWidth, int screenHeight, int maxColumns, int jeiLeft, int jeiRight, boolean ignoreJei) {
        return compute(screenWidth, screenHeight, maxColumns, jeiLeft, jeiRight, ignoreJei, false, false, false);
    }

    /**
     * Fits the panel into the room that is left between the two strips JEI reserves, {@code jeiLeft} and
     * {@code jeiRight}.
     *
     * <p>The player band under the grid is computed from whichever modules are currently shown. Its width and
     * height shrink when the paper doll, crafting block or backpack are hidden, which lets the panel narrow and
     * the grid grow taller. Both strips (left tabs and right favourites) are always part of the panel.</p>
     */
    public static CreativeGridLayout compute(
            int screenWidth, int screenHeight, int maxColumns, int jeiLeft, int jeiRight, boolean ignoreJei,
            boolean hideCrafting, boolean hidePaperDoll, boolean hideInventory) {
        int availableHeight = Math.max(0, screenHeight - MARGIN * 2);

        int gridLeft = TAB_BAR_WIDTH + PADDING;
        int gridY = SEARCH_BAR_HEIGHT + PADDING;

        boolean showCrafting = !hideCrafting;
        boolean showPaperDoll = !hidePaperDoll;
        boolean showInventory = !hideInventory;

        // Player band: whatever modules are visible, laid out left to right with the usual gaps.
        int bandWidth = 0;
        if (showPaperDoll) {
            bandWidth += AVATAR_WIDTH + AVATAR_GAP;
        }
        if (showCrafting) {
            bandWidth += CRAFT_BLOCK_WIDTH + CRAFT_PLAYER_GAP;
        }
        bandWidth += showInventory
                ? 9 * CELL + PLAYER_ARMOR_GAP + 2 * CELL
                : HOTBAR_BLOCK_WIDTH;

        int contentHeight;
        if (showInventory) {
            contentHeight = Math.max(3 * CELL + 8 + CELL, showPaperDoll ? AVATAR_HEIGHT : 0);
            if (showCrafting) {
                contentHeight = Math.max(contentHeight, 3 * CELL);
            }
        } else {
            contentHeight = CELL;
            if (showPaperDoll) {
                contentHeight = Math.max(contentHeight, AVATAR_HEIGHT);
            }
            if (showCrafting) {
                contentHeight = Math.max(contentHeight, 3 * CELL);
            }
        }
        int playerAreaHeight = 6 + contentHeight + 14;

        int roomLeft = MARGIN + (ignoreJei ? 0 : jeiLeft);
        int roomRight = screenWidth - MARGIN - (ignoreJei ? 0 : jeiRight);
        int roomWidth = Math.max(0, roomRight - roomLeft);

        // Space left for the content block between the left tabs and the right favourites strip.
        int availableContent = roomWidth - gridLeft - PADDING - RIGHT_TAB_BAR_WIDTH - PADDING;
        int roomForGrid = availableContent - PADDING - SCROLLBAR_WIDTH;
        int wanted = Math.max(roomForGrid, bandWidth);
        int columns = Mth.clamp(wanted / CELL, MIN_COLUMNS, Math.max(MIN_COLUMNS, maxColumns));

        // The content block spans the grid plus its scroll track, but never less than the player band.
        int gridBlockWidth = columns * CELL + PADDING + SCROLLBAR_WIDTH;
        int contentWidth = Math.max(gridBlockWidth, bandWidth);
        int panelWidth = gridLeft + contentWidth + PADDING + RIGHT_TAB_BAR_WIDTH;
        int rightBarX = panelWidth - RIGHT_TAB_BAR_WIDTH;

        // Centre the panel in the room JEI left over, but never let it slide under JEI when the window is narrow.
        int maxX = Math.max(roomLeft, roomRight - panelWidth);
        int panelX = ignoreJei ? MARGIN : Mth.clamp(screenWidth / 2 - panelWidth / 2, roomLeft, maxX);

        // The grid never hugs the tab bar when the content block is wider than the grid itself.
        int gridX = gridLeft + (contentWidth - gridBlockWidth) / 2;

        int gridAreaHeight = availableHeight - SEARCH_BAR_HEIGHT - playerAreaHeight - PADDING * 2;
        int rows = Math.max(1, gridAreaHeight / CELL);
        int panelHeight = gridY + rows * CELL + PADDING + playerAreaHeight;
        int panelY = MARGIN + Math.max(0, (availableHeight - panelHeight) / 2);

        int bandX = gridLeft + (contentWidth - bandWidth) / 2;
        int inventoryY = gridY + rows * CELL + PADDING + 6;

        int cursor = bandX;
        int avatarX = cursor;
        int avatarY = inventoryY;
        if (showPaperDoll) {
            cursor += AVATAR_WIDTH + AVATAR_GAP;
        }
        int craftingX = cursor;
        int craftingY = inventoryY;
        if (showCrafting) {
            cursor += CRAFT_BLOCK_WIDTH + CRAFT_PLAYER_GAP;
        }
        int inventoryX = cursor;
        int resultX = craftingX + CRAFT_GRID_SIZE * CELL + CRAFT_RESULT_GAP;
        int resultY = craftingY;

        int hotbarX;
        int hotbarY;
        int armorX;
        int armorY;
        int offhandX;
        int offhandY;
        int destroyX;
        int destroyY;
        if (showInventory) {
            hotbarX = inventoryX;
            hotbarY = inventoryY + 3 * CELL + 8;
            armorX = inventoryX + 9 * CELL + PLAYER_ARMOR_GAP;
            armorY = inventoryY;
            offhandX = armorX;
            offhandY = armorY + 2 * CELL + 4;
            // Vanilla puts its destroy slot beside the inventory; here it goes straight under the offhand slot,
            // which is the only free cell in the armor column.
            destroyX = armorX;
            destroyY = offhandY + CELL + PADDING;
        } else {
            // Only the hotbar is left: centre it vertically in the player band and keep destroy beside it.
            hotbarX = inventoryX;
            hotbarY = inventoryY + (contentHeight - CELL) / 2;
            armorX = inventoryX + 9 * CELL + PLAYER_ARMOR_GAP;
            armorY = inventoryY;
            offhandX = armorX;
            offhandY = armorY + 2 * CELL + 4;
            destroyX = hotbarX + 9 * CELL + PADDING;
            destroyY = hotbarY;
        }

        // The gear shares the search strip with the field and sits against the content block's right edge.
        int searchWidth = contentWidth - GEAR_SIZE - GEAR_GAP;
        int gearX = gridLeft + contentWidth - GEAR_SIZE;
        int gearY = PADDING - 1;

        return new CreativeGridLayout(
                panelX, panelY, panelWidth, panelHeight, columns, rows,
                gridX, gridY, gridLeft, PADDING - 1, searchWidth,
                gridX + columns * CELL + PADDING, gridY, rows * CELL,
                inventoryX, inventoryY, hotbarX, hotbarY,
                armorX, armorY, offhandX, offhandY,
                destroyX, destroyY,
                craftingX, craftingY, resultX, resultY,
                gearX, gearY, avatarX, avatarY,
                rightBarX, showCrafting, showPaperDoll, showInventory);
    }

    /** Left edge of the panel, in screen pixels; {@code AbstractContainerScreen} uses it as {@code leftPos}. */
    public int x() {
        return this.panelX;
    }

    /** Top edge of the panel, in screen pixels; {@code AbstractContainerScreen} uses it as {@code topPos}. */
    public int y() {
        return this.panelY;
    }

    /** Left edge of the gear button, panel-relative. */
    public int gearX() {
        return this.gearX;
    }

    /** Top edge of the gear button, panel-relative. */
    public int gearY() {
        return this.gearY;
    }

    public int panelWidth() {
        return this.panelWidth;
    }

    public int panelHeight() {
        return this.panelHeight;
    }

    public int columns() {
        return this.columns;
    }

    public int rows() {
        return this.rows;
    }

    /** Number of item slots visible at once; also the size of the backing container. */
    public int visibleSlotCount() {
        return this.columns * this.rows;
    }

    public int gridX() {
        return this.gridX;
    }

    public int gridY() {
        return this.gridY;
    }

    public int searchX() {
        return this.searchX;
    }

    public int searchY() {
        return this.searchY;
    }

    public int searchWidth() {
        return this.searchWidth;
    }

    public int scrollbarX() {
        return this.scrollbarX;
    }

    public int scrollbarY() {
        return this.scrollbarY;
    }

    public int scrollbarHeight() {
        return this.scrollbarHeight;
    }

    public int inventoryX() {
        return this.inventoryX;
    }

    public int inventoryY() {
        return this.inventoryY;
    }

    public int hotbarX() {
        return this.hotbarX;
    }

    public int hotbarY() {
        return this.hotbarY;
    }

    public int armorX() {
        return this.armorX;
    }

    public int armorY() {
        return this.armorY;
    }

    public int offhandX() {
        return this.offhandX;
    }

    public int offhandY() {
        return this.offhandY;
    }

    public int destroyX() {
        return this.destroyX;
    }

    public int destroyY() {
        return this.destroyY;
    }

    public int craftingX() {
        return this.craftingX;
    }

    public int craftingY() {
        return this.craftingY;
    }

    public int resultX() {
        return this.resultX;
    }

    public int resultY() {
        return this.resultY;
    }

    /** Left edge of the player model box, panel-relative. */
    public int avatarX() {
        return this.avatarX;
    }

    /** Top edge of the player model box, panel-relative. */
    public int avatarY() {
        return this.avatarY;
    }

    /** Left edge of the right-hand favourites strip, panel-relative. */
    public int rightBarX() {
        return this.rightBarX;
    }

    /** Width of the content block between the two tab strips, including the grid scroll track. */
    public int contentRight() {
        return this.gridX + this.columns * CELL + PADDING;
    }

    /** Top edge of the player area, where its separator line and background are drawn. */
    public int playerTop() {
        return this.inventoryY - 6;
    }

    public boolean showCrafting() {
        return this.showCrafting;
    }

    public boolean showPaperDoll() {
        return this.showPaperDoll;
    }

    public boolean showInventory() {
        return this.showInventory;
    }
}
