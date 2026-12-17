package com.homemine.creativewell.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLPaths;

/**
 * Client-only persistence for the right-hand favourites bar, pinned items and recently taken items.
 *
 * <p>Saved as {@code config/creativewell-favorites.json}. Ids that no longer resolve are dropped on load so a
 * removed mod or renamed item cannot leave a broken entry behind.</p>
 */
public final class FavoriteStore {
    private static final int MAX_RECENT = 72;
    private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve("creativewell-favorites.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static boolean loaded;
    private static final List<ResourceLocation> FAVORITE_TABS = new ArrayList<>();
    private static final List<ResourceLocation> PINNED_ITEMS = new ArrayList<>();
    private static final List<ResourceLocation> RECENT_ITEMS = new ArrayList<>();

    private FavoriteStore() {
    }

    private static synchronized void ensureLoaded() {
        if (loaded) {
            return;
        }
        loaded = true;
        if (!Files.isRegularFile(FILE)) {
            return;
        }
        try {
            String text = Files.readString(FILE, StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(text).getAsJsonObject();
            for (ResourceLocation id : readIds(root, "favoriteTabs")) {
                if (BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(id)) {
                    addUnique(FAVORITE_TABS, id);
                }
            }
            for (ResourceLocation id : readIds(root, "pinnedItems")) {
                if (BuiltInRegistries.ITEM.containsKey(id)) {
                    addUnique(PINNED_ITEMS, id);
                }
            }
            for (ResourceLocation id : readIds(root, "recentItems")) {
                if (BuiltInRegistries.ITEM.containsKey(id) && RECENT_ITEMS.size() < MAX_RECENT) {
                    addUnique(RECENT_ITEMS, id);
                }
            }
        } catch (Exception e) {
            // A corrupted file should never stop the picker from opening; start from empty lists instead.
            FAVORITE_TABS.clear();
            PINNED_ITEMS.clear();
            RECENT_ITEMS.clear();
        }
    }

    private static void addUnique(List<ResourceLocation> list, ResourceLocation id) {
        if (!list.contains(id)) {
            list.add(id);
        }
    }

    private static List<ResourceLocation> readIds(JsonObject root, String key) {
        List<ResourceLocation> ids = new ArrayList<>();
        if (!root.has(key) || !root.get(key).isJsonArray()) {
            return ids;
        }
        for (var element : root.getAsJsonArray(key)) {
            if (!element.isJsonPrimitive()) {
                continue;
            }
            ResourceLocation id = ResourceLocation.tryParse(element.getAsString());
            if (id != null) {
                ids.add(id);
            }
        }
        return ids;
    }

    private static synchronized void save() {
        JsonObject root = new JsonObject();
        root.add("favoriteTabs", writeIds(FAVORITE_TABS));
        root.add("pinnedItems", writeIds(PINNED_ITEMS));
        root.add("recentItems", writeIds(RECENT_ITEMS));
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException e) {
            // Persistence is best-effort; the in-memory lists still work for this session.
        }
    }

    private static JsonArray writeIds(List<ResourceLocation> ids) {
        JsonArray array = new JsonArray();
        for (ResourceLocation id : ids) {
            array.add(id.toString());
        }
        return array;
    }

    // ---- favourite tabs ----

    public static synchronized List<CreativeModeTab> favoriteTabs() {
        ensureLoaded();
        List<CreativeModeTab> tabs = new ArrayList<>();
        for (ResourceLocation id : FAVORITE_TABS) {
            BuiltInRegistries.CREATIVE_MODE_TAB.getOptional(id).ifPresent(tabs::add);
        }
        return tabs;
    }

    public static synchronized boolean isFavoriteTab(CreativeModeTab tab) {
        ensureLoaded();
        ResourceLocation id = tabId(tab);
        return id != null && FAVORITE_TABS.contains(id);
    }

    public static synchronized boolean addFavoriteTab(CreativeModeTab tab) {
        ensureLoaded();
        ResourceLocation id = tabId(tab);
        if (id == null || FAVORITE_TABS.contains(id)) {
            return false;
        }
        FAVORITE_TABS.add(id);
        save();
        return true;
    }

    public static synchronized boolean removeFavoriteTab(CreativeModeTab tab) {
        ensureLoaded();
        ResourceLocation id = tabId(tab);
        if (id == null || !FAVORITE_TABS.remove(id)) {
            return false;
        }
        save();
        return true;
    }

    private static ResourceLocation tabId(CreativeModeTab tab) {
        return BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
    }

    // ---- recent items ----

    public static synchronized List<ItemStack> recentStacks() {
        ensureLoaded();
        List<ItemStack> stacks = new ArrayList<>();
        for (ResourceLocation id : RECENT_ITEMS) {
            itemStack(id).ifPresent(stacks::add);
        }
        return stacks;
    }

    /** Records an item taken from the creative grid, moving it to the front and dropping older duplicates. */
    public static synchronized void recordRecent(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        ensureLoaded();
        ResourceLocation id = itemId(stack.getItem());
        if (id == null) {
            return;
        }
        RECENT_ITEMS.remove(id);
        RECENT_ITEMS.add(0, id);
        while (RECENT_ITEMS.size() > MAX_RECENT) {
            RECENT_ITEMS.remove(RECENT_ITEMS.size() - 1);
        }
        save();
    }

    // ---- pinned items ----

    public static synchronized List<ItemStack> pinnedStacks() {
        ensureLoaded();
        List<ItemStack> stacks = new ArrayList<>();
        for (ResourceLocation id : PINNED_ITEMS) {
            itemStack(id).ifPresent(stacks::add);
        }
        return stacks;
    }

    public static synchronized boolean addPinned(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        ensureLoaded();
        ResourceLocation id = itemId(stack.getItem());
        if (id == null || PINNED_ITEMS.contains(id)) {
            return false;
        }
        PINNED_ITEMS.add(id);
        save();
        return true;
    }

    public static synchronized boolean removePinned(Item item) {
        ensureLoaded();
        ResourceLocation id = itemId(item);
        if (id == null || !PINNED_ITEMS.remove(id)) {
            return false;
        }
        save();
        return true;
    }

    public static synchronized boolean isPinned(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        ensureLoaded();
        ResourceLocation id = itemId(stack.getItem());
        return id != null && PINNED_ITEMS.contains(id);
    }

    private static Optional<ItemStack> itemStack(ResourceLocation id) {
        Optional<Item> item = BuiltInRegistries.ITEM.getOptional(id);
        return item.map(ItemStack::new);
    }

    private static ResourceLocation itemId(Item item) {
        return BuiltInRegistries.ITEM.getKey(item);
    }
}
