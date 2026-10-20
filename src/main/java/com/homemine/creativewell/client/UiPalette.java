package com.homemine.creativewell.client;

import com.homemine.creativewell.config.CreativeGridConfig;
import com.homemine.creativewell.config.CreativeGridConfig.Style;

/**
 * Colours and a couple of drawing flags for the four looks.
 *
 * <p>Every getter reads the current {@link CreativeGridConfig.Style} on the spot, so flipping the setting in the
 * panel changes the next frame without anything having to be rebuilt.</p>
 *
 * <p>AE2 and CREATE values are sampled from the official GUI textures of those mods
 * ({@code ae2:textures/guis/terminal.png}, {@code create:textures/gui/stock_keeper.png} and {@code widgets.png}).</p>
 */
final class UiPalette {
    private UiPalette() {
    }

    private static Style style() {
        return CreativeGridConfig.style();
    }

    /** True when panels and slots should get the light top-left / dark bottom-right bevel of the vanilla GUI. */
    static boolean bevel() {
        return style() == Style.VANILLA;
    }

    /**
     * True for the Create look. Its windows are built from stacked wooden layers: a cream frame, a dark seam and a
     * warm brown body, so flat fills alone do not read as Create.
     */
    static boolean layered() {
        return style() == Style.CREATE;
    }

    /** Light wash laid over the top of a body or the top of a button, giving the wood a lit edge. */
    static int layerLight() {
        return 0x44EDD8BB;
    }

    /** Dark wash laid over the bottom of a body or button, giving it some depth. */
    static int layerDark() {
        return 0x44000000;
    }

    /** Inner shadow on the top-left of a slot well. */
    static int slotEdgeDark() {
        return style() == Style.CREATE ? 0x33000000 : 0x00000000;
    }

    /** Inner highlight on the bottom-right of a slot well. */
    static int slotEdgeLight() {
        return style() == Style.CREATE ? 0x55E8D6BE : 0x00000000;
    }

    static int panel() {
        return switch (style()) {
            case MODERN -> 0xF0101010;
            case VANILLA -> 0xFFC6C6C6;
            case AE2 -> 0xFFCBCCD4;
            case CREATE -> 0xFF8C5D4B;
        };
    }

    static int panelBorder() {
        return switch (style()) {
            case MODERN -> 0xFF909090;
            case VANILLA -> 0xFF373737;
            case AE2 -> 0xFF878FA5;
            case CREATE -> 0xFFEDD8BB;
        };
    }

    static int panelHighlight() {
        return switch (style()) {
            case AE2 -> 0xFFF2F2F2;
            case CREATE -> 0xFFA27C60;
            default -> 0xFFFFFFFF;
        };
    }

    static int panelShadow() {
        return switch (style()) {
            case MODERN -> 0xFF000000;
            case VANILLA -> 0xFF555555;
            case AE2 -> 0xFF9A9FB4;
            case CREATE -> 0xFF3E2812;
        };
    }

    static int tabBar() {
        return switch (style()) {
            case MODERN -> 0xFF2C2C2C;
            case VANILLA -> 0xFFB8B8B8;
            case AE2 -> 0xFFBFC1CC;
            case CREATE -> 0xFF6B4530;
        };
    }

    static int separator() {
        return switch (style()) {
            case MODERN -> 0x60FFFFFF;
            case VANILLA -> 0xFF8B8B8B;
            case AE2 -> 0xFF878FA5;
            case CREATE -> 0xFF3E2812;
        };
    }

    static int slotFill() {
        return switch (style()) {
            case MODERN -> 0xFF202020;
            case VANILLA -> 0xFF8B8B8B;
            case AE2 -> 0xFFADB0C4;
            case CREATE -> 0xFFB59370;
        };
    }

    static int slotBorder() {
        return switch (style()) {
            case MODERN -> 0xFF383838;
            case VANILLA -> 0xFF373737;
            case AE2 -> 0xFF878FA5;
            case CREATE -> 0xFF704630;
        };
    }

    static int slotHighlight() {
        return switch (style()) {
            case AE2 -> 0xFFF2F2F2;
            case CREATE -> 0xFFCDBCA8;
            default -> 0xFFFFFFFF;
        };
    }

    static int searchField() {
        return 0xFF151515;
    }

    static int searchFocus() {
        return 0xFF606060;
    }

    /** Text and caret colour of the search field, readable on whatever {@link #searchField()} paints. */
    static int searchText() {
        return 0xFFE0E0E0;
    }

    static int text() {
        return switch (style()) {
            case MODERN -> 0xFFE0E0E0;
            case VANILLA -> 0xFF404040;
            case AE2 -> 0xFF413F54;
            case CREATE -> 0xFFF8F8EC;
        };
    }

    static int button() {
        return switch (style()) {
            case MODERN -> 0xFF3A3A3A;
            case VANILLA -> 0xFFB0B0B0;
            case AE2 -> 0xFFADB0C4;
            case CREATE -> 0xFFD7C5AF;
        };
    }

    static int buttonHover() {
        return switch (style()) {
            case MODERN -> 0xFF4E4E4E;
            case VANILLA -> 0xFFC6C6C6;
            case AE2 -> 0xFFC5C7D2;
            case CREATE -> 0xFFE5D0B5;
        };
    }

    static int buttonSelected() {
        return switch (style()) {
            case MODERN, VANILLA -> 0xFF6E6E6E;
            case AE2 -> 0xFF878FA5;
            case CREATE -> 0xFFE4B763;
        };
    }

    /** Label colour for the selected option of a button row, on top of {@link #buttonSelected()}. */
    static int selectedText() {
        return switch (style()) {
            case MODERN -> 0xFFFFD24A;
            case VANILLA, AE2 -> 0xFFFFFFFF;
            case CREATE -> 0xFF3A2411;
        };
    }

    static int buttonBorder() {
        return switch (style()) {
            case MODERN -> 0xFF232323;
            case VANILLA -> 0xFF373737;
            case AE2 -> 0xFF878FA5;
            case CREATE -> 0xFF3E2812;
        };
    }

    static int buttonText() {
        return switch (style()) {
            case MODERN -> 0xFFD0D0D0;
            case VANILLA -> 0xFF404040;
            case AE2 -> 0xFF413F54;
            case CREATE -> 0xFF3E2812;
        };
    }

    static int track() {
        return switch (style()) {
            case MODERN -> 0xFF151515;
            case VANILLA -> 0xFF8B8B8B;
            case AE2 -> 0xFF9A9FB4;
            case CREATE -> 0xFF3E2812;
        };
    }

    static int tick() {
        return switch (style()) {
            case MODERN -> 0xFF3C3C3C;
            case VANILLA -> 0xFF555555;
            case AE2 -> 0xFF878FA5;
            case CREATE -> 0xFF9C6846;
        };
    }

    static int thumb() {
        return switch (style()) {
            case MODERN -> 0xFF9A9A9A;
            case VANILLA -> 0xFF373737;
            case AE2 -> 0xFF696D88;
            case CREATE -> 0xFFE4B763;
        };
    }

    static int accent() {
        return switch (style()) {
            case MODERN -> 0xFFFFD24A;
            case VANILLA -> 0xFF373737;
            case AE2 -> 0xFF696D88;
            case CREATE -> 0xFFE4B763;
        };
    }

    static int gear() {
        return switch (style()) {
            case MODERN -> 0xFFBFBFBF;
            case VANILLA -> 0xFF404040;
            case AE2 -> 0xFF696D88;
            case CREATE -> 0xFFE4B763;
        };
    }

    static int gearHover() {
        return switch (style()) {
            case MODERN -> 0xFFFFD24A;
            case VANILLA -> 0xFF000000;
            case AE2 -> 0xFF413F54;
            case CREATE -> 0xFFF4C86A;
        };
    }

    static int scrollTrack() {
        return switch (style()) {
            case MODERN -> 0xFF151515;
            case VANILLA -> 0xFF8B8B8B;
            case AE2 -> 0xFFBFC1CC;
            case CREATE -> 0xFF5A3A22;
        };
    }

    static int scrollThumb() {
        return switch (style()) {
            case MODERN -> 0xFF9A9A9A;
            case VANILLA -> 0xFF555555;
            case AE2 -> 0xFF878FA5;
            case CREATE -> 0xFFB59370;
        };
    }

    static int caption() {
        return switch (style()) {
            case MODERN -> 0xFFE0E0E0;
            case VANILLA -> 0xFF404040;
            case AE2 -> 0xFF413F54;
            case CREATE -> 0xFF3E2812;
        };
    }

    static int arrow() {
        return switch (style()) {
            case MODERN -> 0xFFBFBFBF;
            case VANILLA -> 0xFF404040;
            case AE2 -> 0xFF696D88;
            case CREATE -> 0xFFEDD8BB;
        };
    }
}
