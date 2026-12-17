package com.homemine.creativewell.config;

import net.minecraft.util.Mth;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Client settings for the creative picker, written to {@code config/creativewell-client.toml}.
 *
 * <p>The in-game gear button edits exactly these values, so every accessor has a matching setter and the panel is
 * nothing more than a different view of the file.</p>
 */
public final class CreativeGridConfig {
    /** Where the picker grid gets its column cap from. */
    public enum MaxColumnsMode {
        /** Use {@link #maxColumns()}. */
        BOUNDED,
        /** No cap at all: more window means more columns. */
        UNLIMITED,
        /** No cap, and JEI's reserved space is ignored (JEI cannot stay on screen then). */
        IGNORE_JEI
    }

    /** What {@code Shift+left click} on a grid stack does. */
    public enum ShiftClickAction {
        /** Grab a full stack onto the cursor, like vanilla's shift click. */
        GRAB_FULL_STACK,
        /** Push a full stack straight into the survival inventory. */
        STOCK_INVENTORY
    }

    /** Whether the search text is remembered per tab or shared by every tab. */
    public enum SearchShareMode {
        /** Every tab keeps its own search text. */
        PER_TAB,
        /** One search text for every tab. */
        GLOBAL
    }

    /** How this screen's search text follows JEI's own search field. */
    public enum JeiLinkMode {
        /** No synchronisation. */
        OFF,
        /** JEI's text is copied into this screen. */
        ONE_WAY,
        /** Both directions are kept equal. */
        TWO_WAY
    }

    /** Which look the picker uses. */
    public enum Style {
        /** Dark, flat panels. */
        MODERN,
        /** Light grey panels with bevelled slots, like the vanilla inventory. */
        VANILLA,
        /** Slate blue-grey panels with teal accents, like Applied Energistics 2 terminals. */
        AE2,
        /** Warm brown panels with brass accents, like Create's screens. */
        CREATE
    }

    /** Slider lower bound; the picker grid never goes below one vanilla row either. */
    public static final int MIN_COLUMNS = 9;
    /** Slider upper bound. */
    public static final int MAX_COLUMNS = 24;
    /** Slider default. */
    public static final int DEFAULT_MAX_COLUMNS = 16;

    public static final ModConfigSpec SPEC;

    private static final ModConfigSpec.EnumValue<MaxColumnsMode> MAX_COLUMNS_MODE;
    private static final ModConfigSpec.IntValue MAX_COLUMNS_VALUE;
    private static final ModConfigSpec.EnumValue<ShiftClickAction> SHIFT_CLICK_ACTION;
    private static final ModConfigSpec.EnumValue<SearchShareMode> SEARCH_SHARE_MODE;
    private static final ModConfigSpec.EnumValue<JeiLinkMode> JEI_LINK_MODE;
    private static final ModConfigSpec.EnumValue<Style> STYLE;
    private static final ModConfigSpec.BooleanValue ENABLE_JEI_SEARCH;
    private static final ModConfigSpec.BooleanValue HIDE_CRAFTING;
    private static final ModConfigSpec.BooleanValue HIDE_PAPER_DOLL;
    private static final ModConfigSpec.BooleanValue HIDE_INVENTORY;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.comment("Creative well if you can. The in-game gear button writes this same file.");
        builder.push("grid");
        MAX_COLUMNS_MODE = builder
                .comment("BOUNDED uses maxColumns.",
                        "UNLIMITED drops the column cap.",
                        "IGNORE_JEI drops the cap and also ignores the space JEI reserves, so JEI cannot stay visible.")
                .defineEnum("maxColumnsMode", MaxColumnsMode.BOUNDED);
        MAX_COLUMNS_VALUE = builder
                .comment("Column cap of the picker grid; only read in BOUNDED mode.")
                .defineInRange("maxColumns", DEFAULT_MAX_COLUMNS, MIN_COLUMNS, MAX_COLUMNS);
        SHIFT_CLICK_ACTION = builder
                .comment("GRAB_FULL_STACK puts a full stack on the cursor.",
                        "STOCK_INVENTORY pushes a full stack into the survival inventory instead.")
                .defineEnum("shiftClickAction", ShiftClickAction.GRAB_FULL_STACK);
        SEARCH_SHARE_MODE = builder
                .comment("PER_TAB remembers the search text of every tab separately.",
                        "GLOBAL keeps one search text for every tab.")
                .defineEnum("searchShareMode", SearchShareMode.PER_TAB);
        JEI_LINK_MODE = builder
                .comment("OFF keeps the two search fields apart.",
                        "ONE_WAY copies JEI's text into this screen.",
                        "TWO_WAY keeps both in sync.")
                .defineEnum("jeiLinkMode", JeiLinkMode.OFF);
        STYLE = builder
                .comment("MODERN is the dark flat panel.",
                        "VANILLA is the light grey look with bevelled slots.",
                        "AE2 is the pale grey-violet terminal look with blue-grey slots.",
                        "CREATE is the dark chocolate window with cream panels and brass accents.")
                .defineEnum("style", Style.VANILLA);
        ENABLE_JEI_SEARCH = builder
                .comment("true parses the search box with JEI-style syntax:",
                        "@mod, #tag, &id, $tooltip, %creativeTab, ^color, -exclude, \"phrase\", | for OR, \\ to escape.",
                        "false uses the plain substring match and vanilla's search tree.")
                .define("enableJeiSearch", true);
        HIDE_CRAFTING = builder
                .comment("true hides the 3x3 crafting block and its result slot.")
                .define("hideCrafting", false);
        HIDE_PAPER_DOLL = builder
                .comment("true hides the player model beside the inventory.")
                .define("hidePaperDoll", false);
        HIDE_INVENTORY = builder
                .comment("true hides the 3x9 backpack, armor and offhand slots; the hotbar stays visible.")
                .define("hideInventory", false);
        builder.pop();
        SPEC = builder.build();
    }

    private CreativeGridConfig() {
    }

    public static MaxColumnsMode maxColumnsMode() {
        return MAX_COLUMNS_MODE.get();
    }

    public static void setMaxColumnsMode(MaxColumnsMode mode) {
        MAX_COLUMNS_MODE.set(mode);
    }

    public static int maxColumns() {
        return MAX_COLUMNS_VALUE.get();
    }

    public static void setMaxColumns(int columns) {
        MAX_COLUMNS_VALUE.set(Mth.clamp(columns, MIN_COLUMNS, MAX_COLUMNS));
    }

    public static ShiftClickAction shiftClickAction() {
        return SHIFT_CLICK_ACTION.get();
    }

    public static void setShiftClickAction(ShiftClickAction action) {
        SHIFT_CLICK_ACTION.set(action);
    }

    public static SearchShareMode searchShareMode() {
        return SEARCH_SHARE_MODE.get();
    }

    public static void setSearchShareMode(SearchShareMode mode) {
        SEARCH_SHARE_MODE.set(mode);
    }

    public static JeiLinkMode jeiLinkMode() {
        return JEI_LINK_MODE.get();
    }

    public static void setJeiLinkMode(JeiLinkMode mode) {
        JEI_LINK_MODE.set(mode);
    }

    public static Style style() {
        return STYLE.get();
    }

    public static void setStyle(Style style) {
        STYLE.set(style);
    }

    /** True when the search box should parse JEI-style syntax instead of the plain substring match. */
    public static boolean jeiSearchEnabled() {
        return ENABLE_JEI_SEARCH.get();
    }

    public static void setJeiSearchEnabled(boolean value) {
        ENABLE_JEI_SEARCH.set(value);
    }

    public static boolean hideCrafting() {
        return HIDE_CRAFTING.get();
    }

    public static void setHideCrafting(boolean value) {
        HIDE_CRAFTING.set(value);
    }

    public static boolean hidePaperDoll() {
        return HIDE_PAPER_DOLL.get();
    }

    public static void setHidePaperDoll(boolean value) {
        HIDE_PAPER_DOLL.set(value);
    }

    public static boolean hideInventory() {
        return HIDE_INVENTORY.get();
    }

    public static void setHideInventory(boolean value) {
        HIDE_INVENTORY.set(value);
    }

    /** True when the picker should use the light vanilla-like palette. */
    public static boolean isVanillaStyle() {
        return style() == Style.VANILLA;
    }

    /** The cap to hand to the layout: unbounded modes report {@link Integer#MAX_VALUE}. */
    public static int resolvedMaxColumns() {
        return maxColumnsMode() == MaxColumnsMode.BOUNDED ? maxColumns() : Integer.MAX_VALUE;
    }

    /** True when the user accepted crowding JEI out, which also drops the reserved space to zero. */
    public static boolean ignoresJei() {
        return maxColumnsMode() == MaxColumnsMode.IGNORE_JEI;
    }

    /**
     * Flushes the values to disk. Called when a change is finished rather than on every slider pixel, so dragging
     * the slider does not rewrite the file dozens of times.
     */
    public static void save() {
        SPEC.save();
    }
}
