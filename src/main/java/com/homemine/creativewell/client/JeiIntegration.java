package com.homemine.creativewell.client;

import com.homemine.creativewell.compat.CreativeWellJeiPlugin;
import com.homemine.creativewell.config.CreativeGridConfig;
import javax.annotation.Nullable;
import mezz.jei.api.runtime.IJeiRuntime;
import mezz.jei.api.runtime.config.IJeiConfigCategory;
import mezz.jei.api.runtime.config.IJeiConfigFile;
import mezz.jei.api.runtime.config.IJeiConfigManager;
import mezz.jei.api.runtime.config.IJeiConfigValue;
import net.neoforged.fml.ModList;

/**
 * Everything {@link CreativeGridScreen} needs to know about JEI, kept in one place.
 *
 * <p>JEI is a soft dependency: the mod must start without it, so no JEI type may be reachable from this class. All
 * real work lives in the private {@link Bridge}, which is a separate class file that the JVM only loads once a
 * method here is actually called, and every call is behind {@link #isLoaded()}.</p>
 *
 * <p>There is one more thing JEI does not expose through its public API: a way to hide its own overlay. The
 * "crowd JEI out" setting therefore only drops the reserved space to zero and lets the two overlap, which is the
 * documented fallback.</p>
 */
public final class JeiIntegration {
    private static final String JEI_MOD_ID = "jei";
    /** JEI has to keep at least six ingredient slots per row; below that the list is useless. */
    private static final int MIN_LIST_COLUMNS = 6;
    /** Side length of one of JEI's ingredient slots, in GUI pixels. */
    private static final int SLOT = 18;
    /** JEI's border and margin around a list. */
    private static final int LIST_OVERHEAD = 8;
    /** The category names JEI writes into {@code jei-client.ini}. */
    private static final String INGREDIENT_LIST = "ingredientList";
    private static final String MAX_COLUMNS = "maxColumns";

    private JeiIntegration() {
    }

    /** Space reserved at the two sides of the panel, in GUI pixels. */
    public record Reserves(int left, int right) {
        public static final Reserves NONE = new Reserves(0, 0);
    }

    public static boolean isLoaded() {
        return ModList.get().isLoaded(JEI_MOD_ID);
    }

    /**
     * How much room to leave for JEI on either side of the panel. Zero whenever JEI is missing, its runtime is not
     * up yet, or the user picked the "crowd JEI out" mode.
     */
    public static Reserves reserve() {
        if (!isLoaded() || CreativeGridConfig.ignoresJei()) {
            return Reserves.NONE;
        }

        return Bridge.reserve();
    }

    /** JEI's current search text, or {@code null} when there is nothing to read. */
    @Nullable
    public static String searchText() {
        return isLoaded() ? Bridge.searchText() : null;
    }

    /** Pushes {@code text} into JEI's search field. */
    public static void setSearchText(String text) {
        if (isLoaded()) {
            Bridge.setSearchText(text);
        }
    }

    /** How many of JEI's ingredient columns fit in {@code pixels}; negative when nothing fits. */
    public static int columnsForWidth(int pixels) {
        return (pixels - LIST_OVERHEAD) / SLOT;
    }

    /**
     * Lets JEI's ingredient list use up to {@code targetColumns} columns for as long as this screen offers that
     * much free width, never going below its configured value. Returns {@code true} when the setting changed, so
     * the caller knows to recompute the layout with the new reserve.
     */
    public static boolean budgetListColumns(int targetColumns) {
        return isLoaded() && Bridge.budgetListColumns(targetColumns);
    }

    /** Puts JEI's ingredient columns back to what the user configured. */
    public static void restoreListColumns() {
        if (isLoaded()) {
            Bridge.restoreListColumns();
        }
    }

    /** A one-line summary of the JEI state, for the layout log. */
    public static String describe() {
        return isLoaded() ? Bridge.describe() : "jei=absent";
    }

    /** JEI's bookmarked items in bookmark order; empty when JEI is missing or the internal lookup fails. */
    public static java.util.List<net.minecraft.world.item.ItemStack> bookmarkItems() {
        return isLoaded() ? Bridge.bookmarkItems() : java.util.List.of();
    }

    /** Only ever loaded on a JEI install, which is why the JEI types may appear here. */
    private static final class Bridge {
        static Reserves reserve() {
            IJeiRuntime runtime = CreativeWellJeiPlugin.runtime();
            if (runtime == null) {
                return Reserves.NONE;
            }

            // Whether JEI is drawing its list right now must not feed into the layout: this panel is what decides
            // how much room JEI gets, so reading that state back latches the two together. Coming back from "crowd
            // JEI out" would then never restore JEI, because JEI stays hidden for as long as the panel is wide.
            //
            // JEI draws its ingredient list against the right edge and its public API exposes no bounds for it, so
            // the width comes from JEI's own config. Nothing is reserved on the left: the exclusion areas JEI
            // reports are the places JEI has to avoid, not places JEI occupies, so they say nothing about its size.
            return new Reserves(0, estimateListWidth(runtime));
        }

        /** The room JEI's ingredient list needs, from JEI's own config so it holds before JEI reports anything. */
        private static int estimateListWidth(IJeiRuntime runtime) {
            int columns = readInt(runtime, INGREDIENT_LIST, MAX_COLUMNS, MIN_LIST_COLUMNS);
            return Math.max(MIN_LIST_COLUMNS * SLOT, columns * SLOT + LIST_OVERHEAD);
        }

        /** Highest number of columns JEI accepts for its ingredient list. */
        private static final int MAX_LIST_COLUMNS = 100;
        private static int originalColumns = -1;

        static boolean budgetListColumns(int targetColumns) {
            IJeiRuntime runtime = CreativeWellJeiPlugin.runtime();
            if (runtime == null) {
                return false;
            }
            IJeiConfigValue<?> value = findValue(runtime, INGREDIENT_LIST, MAX_COLUMNS);
            if (value == null || !(value.getValue() instanceof Number current)) {
                return false;
            }
            if (originalColumns < 0) {
                originalColumns = current.intValue();
            }
            int goal = Math.max(originalColumns,
                    Math.min(MAX_LIST_COLUMNS, Math.max(MIN_LIST_COLUMNS, targetColumns)));
            if (current.intValue() == goal) {
                return false;
            }
            return setInt(value, goal);
        }

        static void restoreListColumns() {
            int restore = originalColumns;
            originalColumns = -1;
            if (restore < 0) {
                return;
            }
            IJeiRuntime runtime = CreativeWellJeiPlugin.runtime();
            if (runtime == null) {
                return;
            }
            IJeiConfigValue<?> value = findValue(runtime, INGREDIENT_LIST, MAX_COLUMNS);
            if (value != null && value.getValue() instanceof Number current && current.intValue() != restore) {
                setInt(value, restore);
            }
        }

        @Nullable
        private static IJeiConfigValue<?> findValue(IJeiRuntime runtime, String categoryName, String valueName) {
            IJeiConfigManager manager = runtime.getConfigManager();
            if (manager == null) {
                return null;
            }
            for (IJeiConfigFile file : manager.getConfigFiles()) {
                for (IJeiConfigCategory category : file.getCategories()) {
                    if (!categoryName.equals(category.getName())) {
                        continue;
                    }
                    for (IJeiConfigValue<?> value : category.getConfigValues()) {
                        if (valueName.equals(value.getName())) {
                            return value;
                        }
                    }
                }
            }
            return null;
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private static boolean setInt(IJeiConfigValue<?> value, int goal) {
            try {
                return ((IJeiConfigValue) value).set(goal);
            } catch (Throwable t) {
                com.homemine.creativewell.CreativeWellMod.LOGGER.debug(
                        "[creativewell] JEI column budget could not be applied: {}", t.toString());
                originalColumns = -1;
                return false;
            }
        }

        private static int readInt(IJeiRuntime runtime, String categoryName, String valueName, int fallback) {
            IJeiConfigManager manager = runtime.getConfigManager();
            if (manager == null) {
                return fallback;
            }

            for (IJeiConfigFile file : manager.getConfigFiles()) {
                for (IJeiConfigCategory category : file.getCategories()) {
                    if (!categoryName.equals(category.getName())) {
                        continue;
                    }

                    for (IJeiConfigValue<?> value : category.getConfigValues()) {
                        if (valueName.equals(value.getName()) && value.getValue() instanceof Number number) {
                            return number.intValue();
                        }
                    }
                }
            }

            return fallback;
        }

        @Nullable
        static String searchText() {
            IJeiRuntime runtime = CreativeWellJeiPlugin.runtime();
            return runtime == null ? null : runtime.getIngredientFilter().getFilterText();
        }

        static void setSearchText(String text) {
            IJeiRuntime runtime = CreativeWellJeiPlugin.runtime();
            if (runtime != null) {
                runtime.getIngredientFilter().setFilterText(text);
            }
        }

        private static boolean bookmarkFailureLogged;

        /**
         * JEI exposes no public getter for the bookmark list, so the internal {@code BookmarkList} is read through
         * reflection. Any mismatch is logged once and turned into an empty list rather than reaching the screen.
         */
        static java.util.List<net.minecraft.world.item.ItemStack> bookmarkItems() {
            IJeiRuntime runtime = CreativeWellJeiPlugin.runtime();
            if (runtime == null) {
                return java.util.List.of();
            }
            try {
                // JEI 19.70's IBookmarkManager has no getter for the list; the bookmark overlay owns the
                // BookmarkList, whose getElements() returns the displayed bookmarks in order.
                Object source = runtime.getBookmarkOverlay();
                if (source == null) {
                    source = runtime.getBookmarkManager();
                }
                Object list = source == null ? null : invokeNoArg(source, "getBookmarkList");
                if (list == null && source != null) {
                    list = source;
                }
                Object elements = list == null ? null : invokeNoArg(list, "getElements");
                if (!(elements instanceof Iterable<?> iterable)) {
                    return java.util.List.of();
                }
                java.util.List<Object> copy = new java.util.ArrayList<>();
                for (Object element : iterable) {
                    copy.add(element);
                }
                java.util.List<net.minecraft.world.item.ItemStack> result = new java.util.ArrayList<>();
                for (Object element : copy) {
                    net.minecraft.world.item.ItemStack stack = extractStack(element);
                    if (stack != null && !stack.isEmpty()) {
                        result.add(stack);
                    }
                }
                return result;
            } catch (Throwable t) {
                if (!bookmarkFailureLogged) {
                    bookmarkFailureLogged = true;
                    com.homemine.creativewell.CreativeWellMod.LOGGER.debug(
                            "[creativewell] JEI bookmark lookup unavailable: {}", t.toString());
                }
                return java.util.List.of();
            }
        }

        @Nullable
        private static net.minecraft.world.item.ItemStack extractStack(Object element) throws Exception {
            if (element == null) {
                return null;
            }
            Object typed = invokeNoArg(element, "getTypedIngredient");
            Object candidate = typed != null ? typed : element;
            Object stack = invokeNoArg(candidate, "getItemStack");
            if (stack instanceof java.util.Optional<?> optional) {
                if (optional.orElse(null) instanceof net.minecraft.world.item.ItemStack item && !item.isEmpty()) {
                    return item;
                }
            } else if (stack instanceof net.minecraft.world.item.ItemStack item && !item.isEmpty()) {
                return item;
            }
            Object ingredient = invokeNoArg(candidate, "getIngredient");
            if (ingredient instanceof net.minecraft.world.item.ItemStack item && !item.isEmpty()) {
                return item;
            }
            return null;
        }

        @Nullable
        private static Object invokeNoArg(Object target, String name) throws Exception {
            Class<?> type = target.getClass();
            while (type != null) {
                try {
                    java.lang.reflect.Method method = type.getDeclaredMethod(name);
                    method.setAccessible(true);
                    return method.invoke(target);
                } catch (NoSuchMethodException e) {
                    type = type.getSuperclass();
                }
            }
            return null;
        }

        static String describe() {
            IJeiRuntime runtime = CreativeWellJeiPlugin.runtime();
            if (runtime == null) {
                return "jei=loaded runtime=pending";
            }

            boolean displayed = runtime.getIngredientListOverlay().isListDisplayed();
            return "jei=loaded runtime=ready listDisplayed=" + displayed
                    + " listWidth=" + estimateListWidth(runtime);
        }
    }
}
