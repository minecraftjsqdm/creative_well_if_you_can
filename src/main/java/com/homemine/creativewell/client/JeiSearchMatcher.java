package com.homemine.creativewell.client;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * Answers the search box with JEI's query syntax, implemented locally: nothing here talks to JEI, so it works whether
 * or not JEI is installed and never touches JEI's own filter state.
 *
 * <p>Supported tokens (all case-insensitive):</p>
 * <ul>
 *   <li>{@code word} - hover name or registry id contains it</li>
 *   <li>{@code "two words"} - the quoted run is one word</li>
 *   <li>{@code -word} - excludes whatever would have matched</li>
 *   <li>{@code a | b} - either side may match</li>
 *   <li>{@code @mod} - mod id or mod display name</li>
 *   <li>{@code #tag} - item tag</li>
 *   <li>{@code &id} - registry id</li>
 *   <li>{@code $text} - full tooltip</li>
 *   <li>{@code %tab} - name of a creative tab that holds the item</li>
 *   <li>{@code ^color} - nearest named colour of the item's sprite, or a {@code RRGGBB} literal</li>
 *   <li>{@code \x} - the next character is taken literally</li>
 * </ul>
 *
 * <p>Positive tokens of one {@code |} group must all match; groups are OR-ed. A query made only of {@code -} tokens
 * keeps everything they do not exclude.</p>
 */
public final class JeiSearchMatcher {
    private static final char[] PREFIXES = {'@', '#', '&', '$', '%', '^'};

    /** Vanilla chat colour names and their RGB, the same names JEI's colour search accepts. */
    private static final String[] COLOR_NAMES = {
        "black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple", "gold", "gray",
        "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow", "white"
    };
    private static final int[] COLOR_RGB = {
        0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
        0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF
    };

    private static final Map<Item, List<String>> NAME_CACHE = new IdentityHashMap<>();
    private static final Map<Item, List<String>> TAG_CACHE = new IdentityHashMap<>();
    private static final Map<String, List<String>> NAMESPACE_CACHE = new HashMap<>();
    private static final Map<Item, List<String>> TAB_CACHE = new IdentityHashMap<>();
    private static final Map<Item, String> TOOLTIP_CACHE = new IdentityHashMap<>();
    private static final Map<Item, Integer> COLOR_CACHE = new IdentityHashMap<>();

    private JeiSearchMatcher() {
    }

    private record Token(char prefix, String text, boolean negated) {
    }

    /**
     * The stacks of {@code source} matching {@code query}. An empty or token-less query is not a filter, it keeps the
     * whole tab, and every token here has a defined meaning rather than being taken as a literal substring.
     */
    public static List<ItemStack> filter(Collection<ItemStack> source, String query) {
        List<List<Token>> groups = parse(query);
        if (groups.isEmpty()) {
            return List.copyOf(source);
        }

        List<Token> excluded = new ArrayList<>();
        List<List<Token>> required = new ArrayList<>();
        for (List<Token> group : groups) {
            List<Token> positive = new ArrayList<>();
            for (Token token : group) {
                if (token.negated()) {
                    excluded.add(token);
                } else {
                    positive.add(token);
                }
            }

            if (!positive.isEmpty()) {
                required.add(positive);
            }
        }

        List<ItemStack> matches = new ArrayList<>();
        for (ItemStack stack : source) {
            if (stack.isEmpty() || !keep(stack, required, excluded)) {
                continue;
            }

            matches.add(stack);
        }

        return matches;
    }

    private static boolean keep(ItemStack stack, List<List<Token>> required, List<Token> excluded) {
        for (Token token : excluded) {
            if (matches(stack, token)) {
                return false;
            }
        }

        if (required.isEmpty()) {
            return true;
        }

        for (List<Token> group : required) {
            boolean all = true;
            for (Token token : group) {
                if (!matches(stack, token)) {
                    all = false;
                    break;
                }
            }

            if (all) {
                return true;
            }
        }

        return false;
    }

    /**
     * Splits the query into OR groups of tokens. Returns an empty list when nothing in the query means anything, so
     * a bare {@code @} or {@code -} simply shows the whole tab.
     */
    private static List<List<Token>> parse(String query) {
        List<List<Token>> groups = new ArrayList<>();
        List<Token> current = new ArrayList<>();
        int index = 0;
        int length = query.length();

        while (index < length) {
            char c = query.charAt(index);
            if (Character.isWhitespace(c)) {
                index++;
                continue;
            }

            if (c == '|') {
                groups.add(current);
                current = new ArrayList<>();
                index++;
                continue;
            }

            boolean negated = false;
            if (c == '-') {
                negated = true;
                index++;
            }

            char prefix = 0;
            if (index < length && query.charAt(index) != '\\') {
                char head = query.charAt(index);
                for (char candidate : PREFIXES) {
                    if (head == candidate) {
                        prefix = candidate;
                        index++;
                        break;
                    }
                }
            }

            StringBuilder text = new StringBuilder();
            boolean quoted = false;
            while (index < length) {
                char body = query.charAt(index);
                if (body == '\\' && index + 1 < length) {
                    text.append(query.charAt(index + 1));
                    index += 2;
                    continue;
                }

                if (body == '"') {
                    quoted = !quoted;
                    index++;
                    continue;
                }

                if (!quoted && (body == '|' || Character.isWhitespace(body))) {
                    break;
                }

                text.append(body);
                index++;
            }

            // A lone prefix or a lone minus sign carries no meaning on its own.
            String token = text.toString().trim().toLowerCase(Locale.ROOT);
            if (!token.isEmpty()) {
                current.add(new Token(prefix, token, negated));
            }
        }

        groups.add(current);

        boolean any = false;
        for (List<Token> group : groups) {
            if (!group.isEmpty()) {
                any = true;
                break;
            }
        }

        return any ? groups : List.of();
    }

    private static boolean matches(ItemStack stack, Token token) {
        return switch (token.prefix()) {
            case '@' -> anyContains(modNames(stack), token.text());
            case '#' -> anyContains(tagNames(stack), token.text());
            case '&' -> idOf(stack).contains(token.text());
            case '$' -> tooltipOf(stack).contains(token.text());
            case '%' -> anyContains(tabNames(stack), token.text());
            case '^' -> colorMatches(stack, token.text());
            default -> anyContains(nameAndId(stack), token.text());
        };
    }

    private static boolean anyContains(List<String> candidates, String text) {
        for (String candidate : candidates) {
            if (candidate.contains(text)) {
                return true;
            }
        }

        return false;
    }

    private static List<String> nameAndId(ItemStack stack) {
        return NAME_CACHE.computeIfAbsent(stack.getItem(), key -> List.of(hoverName(stack), idOf(stack)));
    }

    /**
     * The item's own mod plus the mods its contents come from. An enchanted book is registered by vanilla, so its
     * namespace says minecraft no matter which mod added the enchantment; without the second part {@code @somemod}
     * could never reach those books.
     */
    private static List<String> modNames(ItemStack stack) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null) {
            return List.of();
        }

        List<String> extra = contentNamespaces(stack);
        if (extra.isEmpty()) {
            return namesOfNamespace(id.getNamespace());
        }

        List<String> names = new ArrayList<>(namesOfNamespace(id.getNamespace()));
        for (String namespace : extra) {
            for (String name : namesOfNamespace(namespace)) {
                if (!names.contains(name)) {
                    names.add(name);
                }
            }
        }

        return names;
    }

    /** Namespace and display name, both lowercase, of the mod that owns {@code namespace}. */
    private static List<String> namesOfNamespace(String namespace) {
        return NAMESPACE_CACHE.computeIfAbsent(namespace, key -> {
            String trimmed = key.trim();
            return ModList.get() == null
                    ? List.of(trimmed)
                    : ModList.get().getModContainerById(trimmed)
                            .map(container -> List.of(trimmed,
                                    container.getModInfo().getDisplayName().toLowerCase(Locale.ROOT)))
                            .orElseGet(() -> List.of(trimmed));
        });
    }

    /** Namespaces of the enchantments stored on the stack, which is how modded enchanted books are recognised. */
    private static List<String> contentNamespaces(ItemStack stack) {
        List<String> namespaces = new ArrayList<>();
        collectEnchantmentNamespaces(stack.get(DataComponents.STORED_ENCHANTMENTS), namespaces);
        collectEnchantmentNamespaces(stack.get(DataComponents.ENCHANTMENTS), namespaces);
        return namespaces;
    }

    private static void collectEnchantmentNamespaces(@Nullable ItemEnchantments enchantments, List<String> out) {
        if (enchantments == null || enchantments.isEmpty()) {
            return;
        }

        for (Holder<Enchantment> enchantment : enchantments.keySet()) {
            enchantment.unwrapKey().ifPresent(key -> {
                String namespace = key.location().getNamespace();
                if (!out.contains(namespace)) {
                    out.add(namespace);
                }
            });
        }
    }

    private static List<String> tagNames(ItemStack stack) {
        return TAG_CACHE.computeIfAbsent(
                stack.getItem(), key -> stack.getTags().map(tag -> tag.location().toString()).toList());
    }

    private static List<String> tabNames(ItemStack stack) {
        return TAB_CACHE.computeIfAbsent(stack.getItem(), key -> {
            List<String> names = new ArrayList<>();
            for (CreativeModeTab tab : CreativeModeTabs.tabs()) {
                if (tab.getType() == CreativeModeTab.Type.CATEGORY && tab.contains(stack)) {
                    names.add(tab.getDisplayName().getString().toLowerCase(Locale.ROOT));
                }
            }

            return names;
        });
    }

    private static String tooltipOf(ItemStack stack) {
        return TOOLTIP_CACHE.computeIfAbsent(stack.getItem(), key -> {
            StringBuilder text = new StringBuilder();
            for (var line : stack.getTooltipLines(Item.TooltipContext.EMPTY, null, TooltipFlag.Default.NORMAL)) {
                text.append(line.getString()).append('\n');
            }

            return text.toString().toLowerCase(Locale.ROOT);
        });
    }

    private static boolean colorMatches(ItemStack stack, String text) {
        int rgb = colorOf(stack);
        if (rgb < 0) {
            return false;
        }

        // #rrggbb and rrggbb compare as actual colours, everything else as the nearest vanilla colour name.
        String hex = text.startsWith("#") ? text.substring(1) : text;
        if (hex.length() == 6 && hex.chars().allMatch(c -> Character.digit(c, 16) >= 0)) {
            int wanted = Integer.parseInt(hex, 16);
            return Math.abs(channel(rgb, 16) - channel(wanted, 16)) < 40
                    && Math.abs(channel(rgb, 8) - channel(wanted, 8)) < 40
                    && Math.abs(channel(rgb, 0) - channel(wanted, 0)) < 40;
        }

        return COLOR_NAMES[nearestColor(rgb)].contains(text);
    }

    private static int channel(int rgb, int shift) {
        return (rgb >> shift) & 0xFF;
    }

    /** Index into {@link #COLOR_NAMES} of the palette entry closest to {@code rgb}. */
    private static int nearestColor(int rgb) {
        int best = 0;
        long bestDistance = Long.MAX_VALUE;
        for (int index = 0; index < COLOR_RGB.length; index++) {
            long dr = channel(rgb, 16) - channel(COLOR_RGB[index], 16);
            long dg = channel(rgb, 8) - channel(COLOR_RGB[index], 8);
            long db = channel(rgb, 0) - channel(COLOR_RGB[index], 0);
            long distance = dr * dr + dg * dg + db * db;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = index;
            }
        }

        return best;
    }

    /**
     * The average opaque colour of the item's sprite, or {@code -1} when the model or its sprite is missing. This is
     * the same idea as JEI's colour search: the colour a player sees, not one from a name.
     */
    private static int colorOf(ItemStack stack) {
        Integer cached = COLOR_CACHE.get(stack.getItem());
        if (cached != null) {
            return cached;
        }

        int rgb = -1;
        Minecraft minecraft = Minecraft.getInstance();
        BakedModel model = minecraft.getItemRenderer().getModel(stack, minecraft.level, minecraft.player, 0);
        if (model != null) {
            TextureAtlasSprite sprite = model.getParticleIcon(ModelData.EMPTY);
            if (sprite != null) {
                int width = sprite.contents().width();
                int height = sprite.contents().height();
                int stepX = Math.max(1, width / 8);
                int stepY = Math.max(1, height / 8);
                long red = 0;
                long green = 0;
                long blue = 0;
                long samples = 0;
                for (int y = 0; y < height; y += stepY) {
                    for (int x = 0; x < width; x += stepX) {
                        int pixel = sprite.getPixelRGBA(0, x, y);
                        if ((pixel >>> 24) < 32) {
                            continue;
                        }

                        // NativeImage stores ABGR, so red is the low byte.
                        red += pixel & 0xFF;
                        green += (pixel >> 8) & 0xFF;
                        blue += (pixel >> 16) & 0xFF;
                        samples++;
                    }
                }

                if (samples > 0) {
                    rgb = (int) ((red / samples) << 16 | (green / samples) << 8 | blue / samples);
                }
            }
        }

        COLOR_CACHE.put(stack.getItem(), rgb);
        return rgb;
    }

    private static String hoverName(ItemStack stack) {
        return stack.getHoverName().getString().toLowerCase(Locale.ROOT);
    }

    private static String idOf(ItemStack stack) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id == null ? "" : id.toString();
    }

    /** Drops the per-item caches; tag data and tab contents can change between screen opens. */
    public static void invalidateCaches() {
        NAME_CACHE.clear();
        TAG_CACHE.clear();
        NAMESPACE_CACHE.clear();
        TAB_CACHE.clear();
        TOOLTIP_CACHE.clear();
        COLOR_CACHE.clear();
    }
}
