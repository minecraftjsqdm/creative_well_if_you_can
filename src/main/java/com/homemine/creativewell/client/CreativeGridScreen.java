package com.homemine.creativewell.client;

import com.homemine.creativewell.CreativeWellMod;
import com.homemine.creativewell.config.CreativeGridConfig;
import com.homemine.creativewell.config.CreativeGridConfig.JeiLinkMode;
import com.homemine.creativewell.config.CreativeGridConfig.SearchShareMode;
import com.homemine.creativewell.config.CreativeGridConfig.ShiftClickAction;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.HotbarManager;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeInventoryListener;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.inventory.Hotbar;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.util.Mth;
import net.minecraft.util.Unit;
import org.lwjgl.glfw.GLFW;

/**
 * Replaces the vanilla creative inventory. The picker is a dynamic grid: the number of columns and rows follows the
 * window size ({@link CreativeGridLayout}), the grid scrolls when a tab holds more stacks than fit, and clicking a
 * slot picks the item up exactly like vanilla (left click grabs a stack, right click splits, shift left-click fills
 * the carried stack, middle click clones, {@code Q} drops, number keys swap into the hotbar).
 *
 * <p>{@link TabListPanel} draws the tabs down the left edge and {@link SearchBar} filters whatever tab is selected
 * from the strip along the top. Under the grid sits a client-only 3x3 crafting block with its result slot, and under
 * that the {@link RelicButton} that switches over to Curios. To the right of the crafting block is the player's own
 * backpack, hotbar, armor and offhand.</p>
 */
public class CreativeGridScreen extends AbstractContainerScreen<CreativeItemPickerMenu> {
    private static final int SCROLL_THUMB_MIN_HEIGHT = 15;
    /** A search that takes longer than this is logged, so the next "it froze" report comes with a number. */
    private static final long SLOW_SEARCH_MILLIS = 150L;
    /** The cross of the destroy slot, lifted pixel by pixel out of vanilla's {@code tab_inventory.png}. */
    private static final ResourceLocation DESTROY_ICON =
            ResourceLocation.fromNamespaceAndPath(CreativeWellMod.MOD_ID, "textures/gui/destroy_x.png");

    /** Selected tab. Static so the choice survives closing and reopening the screen, matching vanilla. */
    private static CreativeModeTab selectedTab = CreativeModeTabs.getDefaultTab();

    /** Search text of every tab, read when {@link SearchShareMode#PER_TAB} is active. Static for the same reason. */
    private static final Map<CreativeModeTab, String> TAB_QUERIES = new HashMap<>();
    /** The one search text every tab shares when {@link SearchShareMode#GLOBAL} is active. */
    private static String sharedQuery = "";
    /** Whether the common-items page is the active page. Static like {@link #selectedTab}. */
    private static boolean commonSelected;
    /** Search text remembered for the common-items page while another tab is open. */
    private static String commonQuery = "";

    private static final int CARD_TOP = 2;
    private static final int CARD_HEADER = 12;
    private static final int CARD_GAP = 4;
    private static final int CARD_PAD = 2;
    private static final int SECTION_RECENT = 0;
    private static final int SECTION_JEI = 1;
    private static final int SECTION_PINNED = 2;
    private static final int HIDDEN_SLOT = -2000;

    private final boolean displayOperatorCreativeTab;
    private final TabListPanel tabList = new TabListPanel();
    private final FavoritesTabPanel favoritesTab = new FavoritesTabPanel();
    private final ContextMenu contextMenu = new ContextMenu();
    private final RelicButton relicButton = new RelicButton();
    private final SettingsPanel settingsPanel = new SettingsPanel(this::onSettingsChanged);
    private final SearchHelpOverlay searchHelp = new SearchHelpOverlay(() -> this.loadItems(false));

    // ---- Common items page state -------------------------------------------------
    private record CommonSlot(int section, ItemStack stack, int baseX, int baseY) {
    }

    private final List<CommonSlot> commonSlots = new ArrayList<>();
    private final List<ItemStack> commonRecent = new ArrayList<>();
    private final List<ItemStack> commonJei = new ArrayList<>();
    private final List<ItemStack> commonPinned = new ArrayList<>();
    private long commonStacksSignature;
    private int commonCardLeft;
    private int commonCardRight;
    private int commonRecentTop;
    private int commonRecentSlotsTop;
    private int commonRecentBottom;
    private int commonJeiTop;
    private int commonJeiSlotsTop;
    private int commonJeiBottom;
    private int commonPinnedTop;
    private int commonPinnedSlotsTop;
    private int commonPinnedBottom;
    private int commonPinnedRows;
    private int commonTotalHeight;
    private int commonViewportTop;
    private int commonViewportBottom;
    private int commonMaxScroll;
    private float pageScroll;
    private float pageScrollTarget;
    private long pageLastFrame;
    private boolean commonPageDirty;
    private long jeiRefreshAt;
    private long pinPulseStart;
    @Nullable
    private Item pinPulseItem;
    private long deleteFadeStart;
    private int deleteFadeX;
    private int deleteFadeY;
    /** Page transition between tabs: when the outgoing page started shrinking, and the swap to run mid-way. */
    private long pageAnimStart = -1L;
    /** When the incoming page began sliding in; anchored after the swap so a swap hitch cannot skip the slide. */
    private long pageAnimInStart = -1L;
    @Nullable
    private Runnable pageAnimSwap;
    private boolean pageAnimSwapped;
    /** +1 when the incoming tab sits on the right bar (slides in from the right), -1 when it sits on the left. */
    private int pageAnimDirection;
    /** Scale and opacity of the outgoing page content while it shrinks and fades away. */
    private float pageAnimScale = 1F;
    private float pageAnimAlpha = 1F;
    /** Horizontal offset of the incoming page content in pixels, easing to 0. */
    private int pageAnimSlideX;
    /** Smooth scroll slide of the main item grid: start offset in pixels and when the slide began. */
    private float gridSlideFrom;
    private long gridSlideStart = -1L;
    private boolean gridSlideActive;
    private int gridSlideOffsetPx;
    private int gridSlideAppliedPx;
    /** Row that is scrolling out of view, kept on screen until the slide finishes. */
    private final List<ItemStack> gridSlideOutgoing = new ArrayList<>();
    /** +1 when the page scrolls down (old top row leaves), -1 when it scrolls up (old bottom row leaves). */
    private int gridSlideDirection;
    private float searchFocusAnim;
    private long searchLastFrame;
    private float scrollThumbPos;
    private long scrollThumbLastFrame;
    @Nullable
    private SidebarEntry hoveredFavorite;
    @Nullable
    private SidebarEntry lastHoveredFavorite;
    private int lastMouseX;
    private int lastMouseY;

    private CreativeGridLayout layout =
            CreativeGridLayout.compute(320, 240, CreativeGridConfig.DEFAULT_MAX_COLUMNS, 0, 0, false);
    /** Mirrors the search text so it survives a resize, which rebuilds the widgets through {@link #init()}. */
    private String query = "";
    /** Set when a setting changed; the rebuild is deferred to {@link #containerTick()} so nothing moves mid-render. */
    private boolean settingsDirty;
    /** Set while the current query is waiting for a search tree that vanilla is still building. */
    private boolean searchAwaitingTree;
    /** Suppresses the search responder while the field is written to from code, so a restore is not an edit. */
    private boolean updatingSearchText;
    /** Last text seen in JEI's search field, so only real changes are copied across. */
    @Nullable
    private String lastJeiText;
    @Nullable
    private SearchBar searchBar;
    @Nullable
    private CreativeModeTab hoveredTab;
    @Nullable
    private CreativeInventoryListener listener;
    private boolean hasClickedOutside;
    /** Foreign class names already reported, so the per-frame purge logs each of them exactly once. */
    private final java.util.Set<String> reportedForeignWidgets = new java.util.HashSet<>();
    /**
     * The widgets {@link #init()} built for this screen itself, compared by identity. Anything else found in
     * {@link #children()} was hung there by another mod and is dropped, whichever mod that is.
     */
    private final java.util.Set<GuiEventListener> ownWidgets =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    /**
     * The renderables {@link #init()} built for this screen itself, compared by identity. A mod that keeps drawing
     * its own button hangs it on the screen with {@code addRenderableOnly} rather than {@code addRenderableWidget},
     * which puts it in {@link #renderables} alone and so leaves it invisible to {@link #children()}.
     */
    private final java.util.Set<Renderable> ownRenderables =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    public CreativeGridScreen(LocalPlayer player) {
        super(new CreativeItemPickerMenu(player), player.getInventory(), Component.translatable("creativewell.screen.title"));
        // Vanilla does this in its own constructor so the carried stack is shared with the inventory menu.
        player.containerMenu = this.menu;
        this.displayOperatorCreativeTab = net.minecraft.client.Minecraft.getInstance().options.operatorItemsTab().get();
        // The screen's own Minecraft reference is only assigned in init(), so the tab build has to be told the player.
        this.rebuildTabContents(player);
    }

    @Override
    protected void init() {
        if (this.minecraft.gameMode == null || !this.minecraft.gameMode.hasInfiniteItems()) {
            this.minecraft.setScreen(new InventoryScreen(this.minecraft.player));
            return;
        }

        JeiIntegration.Reserves reserves = JeiIntegration.reserve();
        CreativeGridLayout computed = this.computeLayout(reserves);
        boolean growJei = !CreativeGridConfig.ignoresJei()
                && CreativeGridConfig.maxColumnsMode() == CreativeGridConfig.MaxColumnsMode.BOUNDED
                && JeiIntegration.isLoaded();
        if (growJei) {
            // Hiding player modules narrows the panel and frees room on its right; let JEI's list widen into it
            // instead of leaving a gap. The centred position keeps this independent of the reserve itself.
            for (int pass = 0; pass < 3; pass++) {
                int centeredX = Math.max(CreativeGridLayout.MARGIN, this.width / 2 - computed.panelWidth() / 2);
                int freeRight = this.width - CreativeGridLayout.MARGIN - (centeredX + computed.panelWidth());
                int targetColumns = JeiIntegration.columnsForWidth(freeRight);
                if (!JeiIntegration.budgetListColumns(targetColumns)) {
                    break;
                }
                reserves = JeiIntegration.reserve();
                CreativeGridLayout next = this.computeLayout(reserves);
                boolean stable = next.panelWidth() == computed.panelWidth()
                        && next.panelHeight() == computed.panelHeight()
                        && next.columns() == computed.columns()
                        && next.rows() == computed.rows()
                        && next.x() == computed.x();
                computed = next;
                if (stable) {
                    break;
                }
            }
        } else {
            JeiIntegration.restoreListColumns();
        }
        this.layout = computed;
        this.imageWidth = this.layout.panelWidth();
        this.imageHeight = this.layout.panelHeight();
        super.init();

        // Slots are placed panel-relative and the panel is centred inside what JEI left over, so the layout has the
        // final word on where the panel sits. Moving it after super.init() carries every slot along.
        this.leftPos = this.layout.x();
        this.topPos = this.layout.y();

        this.menu.applyLayout(this.layout);
        if (commonSelected) {
            this.query = rememberedCommonQuery();
        }
        CreativeWellMod.LOGGER.info("[creativewell] panel {}x{} at {},{} grid {}x{} cap={} reserves={}/{}",
                this.imageWidth, this.imageHeight, this.leftPos, this.topPos,
                this.layout.columns(), this.layout.rows(), CreativeGridConfig.resolvedMaxColumns(),
                reserves.left(), reserves.right());
        CreativeWellMod.LOGGER.info("[creativewell] {}", JeiIntegration.describe());

        // The search field is rebuilt with the screen, so the text has to be carried over by hand.
        this.searchBar = new SearchBar(this.font, Component.translatable("creativewell.search.hint"));
        this.searchBar.position(this.layout, this.leftPos, this.topPos);
        this.searchBar.setQuery(this.query);
        this.searchBar.setResponder(this::onSearchChanged);
        this.addRenderableWidget(this.searchBar.widget());

        this.tabList.updatePosition(this.leftPos, this.topPos, this.imageHeight);
        this.favoritesTab.updatePosition(this.leftPos + this.layout.rightBarX(), this.topPos, this.imageHeight);
        this.favoritesTab.refreshEntries();
        this.relicButton.position(this.layout, this.leftPos, this.topPos);
        this.settingsPanel.position(this.layout, this.leftPos, this.topPos,
                this.width, this.height, reserves.left(), reserves.right());
        this.searchHelp.reset();
        this.tabList.refreshTabs();
        if (this.tabList.indexOf(selectedTab) < 0) {
            selectedTab = this.fallbackTab();
        }

        this.tabList.ensureVisible(selectedTab);
        // Opening the panel is one of the two moments the per-item search caches can be stale without anything
        // having told us: the player may have run /reload or changed dimension since the last time it was open.
        SearchBar.invalidateCaches();
        if (commonSelected) {
            this.applyCommonItemsPage(false);
        } else {
            this.applyTab(selectedTab);
        }

        this.minecraft.player.inventoryMenu.removeSlotListener(this.listener);
        this.listener = new CreativeInventoryListener(this.minecraft);
        this.minecraft.player.inventoryMenu.addSlotListener(this.listener);

        // Snapshot taken here on purpose: everything above is ours, everything hung on the screen from now on (the
        // ScreenEvent.Init.Post handlers of other mods) is not, and purgeForeignWidgets() drops exactly that set.
        this.ownWidgets.clear();
        this.ownWidgets.addAll(this.children());
        this.ownRenderables.clear();
        this.ownRenderables.addAll(this.renderables);
    }

    @Override
    public void removed() {
        super.removed();
        JeiIntegration.restoreListColumns();
        if (this.minecraft.player != null && this.listener != null) {
            this.minecraft.player.inventoryMenu.removeSlotListener(this.listener);
            this.listener = null;
        }
    }

    private CreativeGridLayout computeLayout(JeiIntegration.Reserves reserves) {
        return CreativeGridLayout.compute(
                this.width, this.height, CreativeGridConfig.resolvedMaxColumns(),
                reserves.left(), reserves.right(), CreativeGridConfig.ignoresJei(),
                CreativeGridConfig.hideCrafting(), CreativeGridConfig.hidePaperDoll(),
                CreativeGridConfig.hideInventory());
    }

    @Override
    public void containerTick() {
        super.containerTick();
        if (this.minecraft.player == null) {
            return;
        }

        if (this.settingsDirty) {
            this.settingsDirty = false;
            // Hiding the crafting block makes its slots unreachable, so hand anything in them back first.
            if (CreativeGridConfig.hideCrafting() && this.layout.showCrafting()) {
                this.returnCraftingItems();
            }
            // A setting can change the layout itself, so the widgets are rebuilt rather than nudged.
            this.rebuildWidgets();
            return;
        }

        if (this.commonSelected && this.commonPageDirty) {
            this.commonPageDirty = false;
            this.rebuildCommonPage();
        }
        if (this.commonSelected) {
            long now = Util.getMillis();
            if (now - this.jeiRefreshAt >= 1000L) {
                this.jeiRefreshAt = now;
                if (this.commonSourceSignature() != this.commonStacksSignature) {
                    this.rebuildCommonPage();
                }
            }
        }

        if (!commonSelected) {
            this.refreshInvalidatedTabs();
        }
        this.syncJeiSearch();

        // The query was answered from the local match because vanilla's search tree for this tab was still being
        // built. Run it again the moment that tree lands, so the grid upgrades to the tooltip-accurate result
        // without the player having to type another character.
        if (!commonSelected && this.searchAwaitingTree && SearchBar.treeReady(this.minecraft, selectedTab, this.query)) {
            this.loadItems(false);
        }

        if (this.minecraft.gameMode == null || !this.minecraft.gameMode.hasInfiniteItems()) {
            this.minecraft.setScreen(new InventoryScreen(this.minecraft.player));
        }
    }

    /** A setting was written to the config: the screen rebuilds itself on the next tick. */
    private void onSettingsChanged() {
        this.settingsDirty = true;
    }

    /**
     * Copies text between JEI's search field and this screen's own, as far as {@link JeiLinkMode} asks for. Nothing
     * is done while the two already agree, which is also what keeps a two-way link from echoing forever.
     */
    private void syncJeiSearch() {
        if (CreativeGridConfig.jeiLinkMode() == JeiLinkMode.OFF || !JeiIntegration.isLoaded()) {
            return;
        }

        // While the player is typing, this field is the authority on its own text. Reading JEI back mid-word would
        // overwrite the field with whatever JEI happens to hold at that moment and move the caret out from under
        // them, so the copy only runs once the field has been left.
        if (this.searchBar != null && this.searchBar.isFocused()) {
            return;
        }

        String jeiText = JeiIntegration.searchText();
        if (jeiText == null || jeiText.equals(this.lastJeiText)) {
            return;
        }

        this.lastJeiText = jeiText;
        if (jeiText.equals(this.query)) {
            return;
        }

        this.query = jeiText;
        if (commonSelected) {
            rememberCommonQuery(jeiText);
        } else {
            rememberQuery(selectedTab, jeiText);
        }
        if (this.searchBar != null) {
            this.updatingSearchText = true;
            this.searchBar.setQuery(jeiText);
            this.updatingSearchText = false;
        }

        this.loadItems(false);
    }

    // ------------------------------------------------------------------
    // Tabs
    // ------------------------------------------------------------------

    /** Makes {@code tab} the selected one and loads its stacks into the grid. */
    private void applyTab(CreativeModeTab tab) {
        if (commonSelected) {
            rememberCommonQuery(this.query);
        }
        commonSelected = false;
        this.contextMenu.close();
        selectedTab = tab;
        this.clearDraggingState();
        this.restoreQuery(tab);
        // Put the menu back into grid mode before loading: resetScroll() writes into the menu's current container,
        // which belongs to the common page (and may be smaller than the grid) while that page is still active.
        this.menu.applyLayout(this.layout);
        this.resetGridSlide();
        this.loadItems(true);
    }

    /** How far the incoming page travels while sliding in from its side of the panel. */
    private static final int PAGE_SLIDE_DISTANCE = 48;
    /** How much the outgoing page shrinks before it fades away completely. */
    private static final float PAGE_SHRINK_SCALE = 0.8F;

    /** Shrinks the current page away, swaps to the new tab, then slides the new page in from {@code direction}. */
    private void switchTab(CreativeModeTab tab, int direction) {
        if (!commonSelected && tab == selectedTab) {
            return;
        }
        this.beginPageSlide(() -> {
            this.applyTab(tab);
            this.tabList.ensureVisible(tab);
        }, direction);
    }

    /** Shrinks the current page away, then slides the common-items page in from the right bar. */
    private void switchToCommonItems() {
        if (commonSelected) {
            return;
        }
        this.beginPageSlide(() -> this.applyCommonItemsPage(true), 1);
    }

    private void beginPageSlide(Runnable swap, int direction) {
        if (this.pageAnimStart >= 0L) {
            if (!this.pageAnimSwapped && this.pageAnimSwap != null) {
                Runnable pending = this.pageAnimSwap;
                this.pageAnimSwap = null;
                pending.run();
            }
            this.resetPageAnim();
        }
        this.pageAnimSwap = swap;
        this.pageAnimSwapped = false;
        this.pageAnimStart = Util.getMillis();
        this.pageAnimInStart = -1L;
        this.pageAnimDirection = direction;
        this.pageAnimScale = 1F;
        this.pageAnimAlpha = 1F;
        this.pageAnimSlideX = 0;
        this.applyGridSlideOffset(0);
        this.resetGridSlide();
    }

    private void resetPageAnim() {
        this.pageAnimStart = -1L;
        this.pageAnimInStart = -1L;
        this.pageAnimSwapped = false;
        this.pageAnimDirection = 0;
        this.pageAnimScale = 1F;
        this.pageAnimAlpha = 1F;
        this.pageAnimSlideX = 0;
    }

    /** Shrinks and fades the old page away, runs the swap, then slides the new page in from its side. */
    private void updatePageSlide(long now) {
        if (this.pageAnimStart < 0L) {
            return;
        }
        long elapsed = now - this.pageAnimStart;
        long outDuration = UiAnimation.FAST;
        long inDuration = UiAnimation.SLOW;
        if (elapsed < outDuration) {
            float p = Mth.clamp(elapsed / (float) outDuration, 0F, 1F);
            float eased = p * p * (3F - 2F * p);
            this.pageAnimScale = 1F - (1F - PAGE_SHRINK_SCALE) * eased;
            this.pageAnimAlpha = 1F - eased;
            this.pageAnimSlideX = 0;
            return;
        }
        if (!this.pageAnimSwapped) {
            this.pageAnimSwapped = true;
            Runnable swap = this.pageAnimSwap;
            this.pageAnimSwap = null;
            if (swap != null) {
                swap.run();
            }
            this.pageAnimInStart = Util.getMillis();
            this.pageAnimScale = 1F;
            this.pageAnimAlpha = 1F;
        }
        long inElapsed = now - this.pageAnimInStart;
        if (inElapsed >= inDuration) {
            this.resetPageAnim();
            return;
        }
        float p = Mth.clamp(inElapsed / (float) inDuration, 0F, 1F);
        this.pageAnimSlideX = Math.round(this.pageAnimDirection * PAGE_SLIDE_DISTANCE
                * (1F - UiAnimation.easeOutCubic(p)));
        this.pageAnimScale = 1F;
        this.pageAnimAlpha = 1F;
    }

    /** Whether a tab transition is running and the page content should be transformed. */
    private boolean isPageAnimating() {
        return this.pageAnimStart >= 0L;
    }

    /** Screen-space rectangle the page content lives in, used as its clip while it scales or slides. */
    private int contentClipLeft() {
        return this.leftPos + (commonSelected ? this.commonCardLeft : this.layout.gridX());
    }

    private int contentClipTop() {
        return this.topPos + (commonSelected ? this.commonViewportTop - CARD_PAD : this.layout.gridY());
    }

    private int contentClipRight() {
        return this.leftPos + (commonSelected
                ? this.commonCardRight
                : this.layout.gridX() + this.layout.columns() * CreativeGridLayout.CELL);
    }

    private int contentClipBottom() {
        return this.topPos + (commonSelected
                ? this.commonViewportBottom + CARD_PAD
                : this.layout.gridY() + this.layout.rows() * CreativeGridLayout.CELL);
    }

    /** Pushes the scale/slide transform around page content drawn in screen-space, e.g. inside {@code renderBg}. */
    private void pushContentTransform(GuiGraphics guiGraphics) {
        guiGraphics.pose().pushPose();
        if (!this.isPageAnimating()) {
            return;
        }
        float cx = (contentClipLeft() + contentClipRight()) / 2F;
        float cy = (contentClipTop() + contentClipBottom()) / 2F;
        guiGraphics.pose().translate(cx + this.pageAnimSlideX, cy, 0F);
        guiGraphics.pose().scale(this.pageAnimScale, this.pageAnimScale, 1F);
        guiGraphics.pose().translate(-cx, -cy, 0F);
    }

    /** Same transform for slot contents, whose pose is already translated to the panel origin. */
    private void pushSlotContentTransform(GuiGraphics guiGraphics) {
        guiGraphics.pose().pushPose();
        if (!this.isPageAnimating()) {
            return;
        }
        float cx = (contentClipLeft() + contentClipRight()) / 2F - this.leftPos;
        float cy = (contentClipTop() + contentClipBottom()) / 2F - this.topPos;
        float scale = this.pageAnimScale;
        guiGraphics.pose().translate(cx + this.pageAnimSlideX - scale * cx, cy - scale * cy, 0F);
        guiGraphics.pose().scale(scale, scale, 1F);
    }

    private void popContentTransform(GuiGraphics guiGraphics) {
        guiGraphics.pose().popPose();
    }

    /** Switches to the common-items page: recent picks, JEI bookmarks and the player's own favourites. */
    private void applyCommonItemsPage(boolean resetScroll) {
        if (!commonSelected) {
            rememberQuery(selectedTab, this.query);
        }
        commonSelected = true;
        this.contextMenu.close();
        this.clearDraggingState();
        this.restoreCommonQuery();
        this.searchAwaitingTree = false;
        if (resetScroll) {
            this.pageScroll = 0F;
            this.pageScrollTarget = 0F;
        }
        this.rebuildCommonPage();
        this.resetGridSlide();
    }

    /** Remembers {@code value} in whichever place {@link CreativeGridConfig#searchShareMode()} picked. */
    private static void rememberQuery(CreativeModeTab tab, String value) {
        if (CreativeGridConfig.searchShareMode() == SearchShareMode.PER_TAB) {
            TAB_QUERIES.put(tab, value);
        } else {
            sharedQuery = value;
        }
    }

    private static void rememberCommonQuery(String value) {
        if (CreativeGridConfig.searchShareMode() == SearchShareMode.PER_TAB) {
            commonQuery = value;
        } else {
            sharedQuery = value;
        }
    }

    private static String rememberedCommonQuery() {
        return CreativeGridConfig.searchShareMode() == SearchShareMode.PER_TAB ? commonQuery : sharedQuery;
    }

    private void restoreCommonQuery() {
        String remembered = rememberedCommonQuery();
        this.query = remembered;
        if (this.searchBar == null) {
            return;
        }
        this.updatingSearchText = true;
        this.searchBar.setQuery(remembered);
        this.updatingSearchText = false;
    }

    /** Brings the search field back to the text the new tab, or the shared bucket, remembers. */
    private void restoreQuery(CreativeModeTab tab) {
        String remembered = CreativeGridConfig.searchShareMode() == SearchShareMode.PER_TAB
                ? TAB_QUERIES.getOrDefault(tab, "")
                : sharedQuery;
        this.query = remembered;
        if (this.searchBar == null) {
            return;
        }

        // Writing the field fires the responder; that must not be mistaken for the player typing.
        this.updatingSearchText = true;
        this.searchBar.setQuery(remembered);
        this.updatingSearchText = false;
    }

    /**
     * Fills the grid from the selected tab. The search query always applies, so every tab filters the same way, and
     * an empty query simply shows the whole tab.
     */
    private void loadItems(boolean resetScroll) {
        if (commonSelected) {
            this.rebuildCommonPage();
            return;
        }
        Collection<ItemStack> source = selectedTab.getType() == CreativeModeTab.Type.HOTBAR
                ? this.buildHotbarPage()
                : selectedTab.getDisplayItems();
        long started = System.nanoTime();
        SearchBar.Result resolved = SearchBar.resolve(this.minecraft, selectedTab, source, this.query);
        long elapsedMillis = (System.nanoTime() - started) / 1_000_000L;
        this.searchAwaitingTree = resolved.awaitingTree();

        if (elapsedMillis >= SLOW_SEARCH_MILLIS) {
            CreativeWellMod.LOGGER.warn("[creativewell] search took {} ms over {} stacks (query length {}, tree pending {})",
                    elapsedMillis, source.size(), this.query.length(), this.searchAwaitingTree);
        }

        if (resetScroll) {
            this.menu.items.clear();
            this.menu.items.addAll(resolved.items());
            this.menu.resetScroll();
        } else {
            this.refreshTabItems(resolved.items());
        }
    }

    /** The search text changed: keep a copy for the next {@link #init()} and re-filter the grid in place. */
    private void onSearchChanged(String value) {
        this.query = value;
        if (this.updatingSearchText) {
            return;
        }

        if (commonSelected) {
            rememberCommonQuery(value);
        } else {
            rememberQuery(selectedTab, value);
        }
        if (CreativeGridConfig.jeiLinkMode() == JeiLinkMode.TWO_WAY && JeiIntegration.isLoaded()) {
            // Note the text as ours before pushing it, so the next tick does not read it back as JEI's.
            this.lastJeiText = value;
            JeiIntegration.setSearchText(value);
        }

        if (commonSelected) {
            this.pageScroll = 0F;
            this.pageScrollTarget = 0F;
            this.rebuildCommonPage();
        } else {
            this.loadItems(false);
        }
    }

    /**
     * The nine saved hotbars, one row each. An empty slot shows the paper placeholder vanilla uses to tell the player
     * which keys store a hotbar, and those placeholders refuse to be picked up.
     */
    private List<ItemStack> buildHotbarPage() {
        List<ItemStack> stacks = new ArrayList<>();
        HotbarManager manager = this.minecraft.getHotbarManager();
        for (int hotbarIndex = 0; hotbarIndex < 9; hotbarIndex++) {
            Hotbar hotbar = manager.get(hotbarIndex);
            if (!hotbar.isEmpty()) {
                stacks.addAll(hotbar.load(this.minecraft.level.registryAccess()));
                continue;
            }

            for (int slot = 0; slot < 9; slot++) {
                if (slot != hotbarIndex) {
                    stacks.add(ItemStack.EMPTY);
                    continue;
                }

                ItemStack placeholder = new ItemStack(Items.PAPER);
                placeholder.set(DataComponents.CREATIVE_SLOT_LOCK, Unit.INSTANCE);
                Component hotbarKey = this.minecraft.options.keyHotbarSlots[hotbarIndex].getTranslatedKeyMessage();
                Component saveKey = this.minecraft.options.keySaveHotbarActivator.getTranslatedKeyMessage();
                placeholder.set(DataComponents.ITEM_NAME, Component.translatable("inventory.hotbarInfo", saveKey, hotbarKey));
                stacks.add(placeholder);
            }
        }

        return stacks;
    }

    /** Replaces the visible stacks while keeping the scrollbar where the user left it. */
    private void refreshTabItems(Collection<ItemStack> stacks) {
        int rowIndex = this.menu.getRowIndexForScroll(this.menu.scrollOffs());
        this.menu.items.clear();
        this.menu.items.addAll(stacks);
        this.menu.scrollTo(this.menu.getScrollForRowIndex(rowIndex));
    }

    private void rebuildTabContents(LocalPlayer player) {
        CreativeModeTabs.tryRebuildTabContents(
                player.connection.enabledFeatures(),
                player.canUseGameMasterBlocks() && this.displayOperatorCreativeTab,
                player.level().registryAccess());
    }

    /** Rebuilds the tab contents when the server's feature flags or registries changed. */
    private void refreshInvalidatedTabs() {
        LocalPlayer player = this.minecraft.player;
        if (!CreativeModeTabs.tryRebuildTabContents(
                player.connection.enabledFeatures(),
                player.canUseGameMasterBlocks() && this.displayOperatorCreativeTab,
                player.level().registryAccess())) {
            return;
        }

        // Rebuilding the tabs is also when datapack tag data can have moved on, and the per-item caches cannot tell.
        SearchBar.invalidateCaches();
        this.tabList.refreshTabs();
        this.favoritesTab.refreshEntries();
        if (this.tabList.indexOf(selectedTab) < 0) {
            this.applyTab(this.fallbackTab());
            return;
        }

        if (selectedTab.getType() == CreativeModeTab.Type.CATEGORY) {
            if (selectedTab.getDisplayItems().isEmpty()) {
                this.applyTab(this.fallbackTab());
            } else {
                this.loadItems(false);
            }
        }
    }

    /** The tab to fall back to when the selected one stopped existing: the first listed one. */
    private CreativeModeTab fallbackTab() {
        CreativeModeTab first = this.tabList.firstTab();
        return first != null ? first : CreativeModeTabs.getDefaultTab();
    }

    // ------------------------------------------------------------------
    // Input
    // ------------------------------------------------------------------

    /**
     * Hands typing to the search field first. Without this the screen's own key handling would swallow the keys
     * mid-word, {@code E} would close the screen and {@code 1-9} would swap hotbar slots while the player types.
     */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.contextMenu.isOpen() && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.contextMenu.close();
            return true;
        }
        if (this.searchBar != null && this.searchBar.isFocused()) {
            if (this.searchBar.handleKeyPressed(keyCode, scanCode, modifiers)) {
                return true;
            }

            // Escape is left to the screen so it still closes the inventory.
            if (keyCode != 256) {
                return true;
            }
        }
        if (commonSelected && keyCode == GLFW.GLFW_KEY_D && (modifiers & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT)) == 0
                && this.deleteHoveredPinned()) {
            return true;
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (this.searchBar != null && this.searchBar.handleCharTyped(codePoint, modifiers)) {
            return true;
        }

        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.favoritesTab.mouseScrolled(mouseX, mouseY, scrollY)) {
            return true;
        }
        if (this.tabList.mouseScrolled(mouseX, mouseY, scrollY)) {
            return true;
        }
        if (commonSelected) {
            this.pageScrollTarget = Mth.clamp(this.pageScrollTarget - (float) (scrollY * 36F), 0F,
                    Math.max(0, this.commonMaxScroll));
            return true;
        }

        if (!this.menu.canScroll()) {
            return false;
        }
        int beforeRow = this.menu.getRowIndexForScroll(this.menu.scrollOffs());
        this.menu.scrollBy(scrollY);
        int afterRow = this.menu.getRowIndexForScroll(this.menu.scrollOffs());
        if (afterRow != beforeRow) {
            int direction = afterRow > beforeRow ? 1 : -1;
            this.startGridSlide(direction, this.captureOutgoingRow(direction, beforeRow));
        }
        return true;
    }

    /** Copies the row that is about to leave the viewport, so it can keep sliding out until the slide ends. */
    private List<ItemStack> captureOutgoingRow(int direction, int beforeRow) {
        List<ItemStack> outgoing = new ArrayList<>();
        int row = direction > 0 ? beforeRow : beforeRow + this.menu.rows() - 1;
        for (int column = 0; column < this.menu.columns(); column++) {
            int index = column + row * this.menu.columns();
            outgoing.add(index >= 0 && index < this.menu.items.size()
                    ? this.menu.items.get(index) : ItemStack.EMPTY);
        }
        return outgoing;
    }

    /** Starts (or retargets) the smooth slide that carries the new grid rows into place. */
    private void startGridSlide(int direction, List<ItemStack> outgoing) {
        float current = this.gridSlideOffsetPx;
        this.gridSlideFrom = Mth.clamp(current + direction * CreativeGridLayout.CELL,
                -CreativeGridLayout.CELL, CreativeGridLayout.CELL);
        this.gridSlideDirection = direction;
        this.gridSlideOutgoing.clear();
        this.gridSlideOutgoing.addAll(outgoing);
        this.gridSlideStart = Util.getMillis();
        this.gridSlideActive = true;
    }

    private void resetGridSlide() {
        this.gridSlideActive = false;
        this.gridSlideFrom = 0F;
        this.gridSlideOffsetPx = 0;
        this.gridSlideAppliedPx = 0;
        this.gridSlideOutgoing.clear();
        this.gridSlideDirection = 0;
    }

    private void updateGridSlide(long now) {
        if (!this.gridSlideActive) {
            this.applyGridSlideOffset(0);
            return;
        }
        float progress = UiAnimation.progress(this.gridSlideStart, UiAnimation.SLOW, now);
        int offset = progress >= 1F
                ? 0
                : Math.round(this.gridSlideFrom * (1F - UiAnimation.easeOutCubic(progress)));
        if (progress >= 1F) {
            this.gridSlideActive = false;
            this.gridSlideOutgoing.clear();
            this.gridSlideDirection = 0;
        }
        this.applyGridSlideOffset(offset);
    }

    /** Panel-relative y of the outgoing row while it slides out of the grid. */
    private int outgoingRowY() {
        int rows = this.menu.rows();
        int base = this.gridSlideDirection > 0 ? 0 : (rows - 1) * CreativeGridLayout.CELL;
        return this.layout.gridY() + base + this.gridSlideOffsetPx
                - this.gridSlideDirection * CreativeGridLayout.CELL;
    }

    /** Draws the row sliding out of view, clipped to the grid like the live slots. */
    private void renderOutgoingRow(GuiGraphics guiGraphics) {
        if (commonSelected || this.gridSlideOutgoing.isEmpty() || this.gridSlideDirection == 0) {
            return;
        }
        int clipX = this.leftPos + this.layout.gridX();
        int clipY = this.topPos + this.layout.gridY();
        int clipW = this.layout.columns() * CreativeGridLayout.CELL;
        int clipH = this.layout.rows() * CreativeGridLayout.CELL;
        guiGraphics.enableScissor(clipX, clipY, clipX + clipW, clipY + clipH);
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate((float) this.leftPos, (float) this.topPos, 0.0F);
        int y = this.outgoingRowY();
        for (int column = 0; column < this.layout.columns(); column++) {
            ItemStack stack = column < this.gridSlideOutgoing.size()
                    ? this.gridSlideOutgoing.get(column) : ItemStack.EMPTY;
            if (stack.isEmpty()) {
                continue;
            }
            int x = this.layout.gridX() + column * CreativeGridLayout.CELL;
            guiGraphics.renderItem(stack, x, y);
            guiGraphics.renderItemDecorations(this.font, stack, x, y);
        }
        guiGraphics.pose().popPose();
        guiGraphics.disableScissor();
    }

    private void applyGridSlideOffset(int offset) {
        this.gridSlideOffsetPx = offset;
        if (offset != this.gridSlideAppliedPx) {
            this.menu.setGridOffset(offset);
            this.gridSlideAppliedPx = offset;
        }
    }

    @Override
    protected void renderSlot(GuiGraphics guiGraphics, Slot slot) {
        if ((this.isPageAnimating() || this.gridSlideOffsetPx != 0) && this.menu.isGridSlot(slot)) {
            // Scissor coordinates are screen-space even while the pose is translated to the panel.
            guiGraphics.enableScissor(contentClipLeft(), contentClipTop(), contentClipRight(), contentClipBottom());
            this.pushSlotContentTransform(guiGraphics);
            super.renderSlot(guiGraphics, slot);
            this.popContentTransform(guiGraphics);
            guiGraphics.disableScissor();
        } else {
            super.renderSlot(guiGraphics, slot);
        }
    }

    @Override
    protected void renderSlotHighlight(GuiGraphics guiGraphics, Slot slot, int mouseX, int mouseY, float partialTick) {
        if ((this.isPageAnimating() || this.gridSlideOffsetPx != 0) && this.menu.isGridSlot(slot)) {
            guiGraphics.enableScissor(contentClipLeft(), contentClipTop(), contentClipRight(), contentClipBottom());
            this.pushSlotContentTransform(guiGraphics);
            super.renderSlotHighlight(guiGraphics, slot, mouseX, mouseY, partialTick);
            this.popContentTransform(guiGraphics);
            guiGraphics.disableScissor();
        } else {
            super.renderSlotHighlight(guiGraphics, slot, mouseX, mouseY, partialTick);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // The field keeps the keyboard while it is focused, so clicking anywhere else has to release it again. The
        // screen's own focus reference is cleared along with it, so the two cannot disagree about who owns the
        // keyboard - a stale reference is what other mods look at when they decide whether to leave the IME on.
        if (this.searchBar != null && this.searchBar.isFocused() && !this.isOverSearchField(mouseX, mouseY)) {
            this.searchBar.unfocus();
            this.setFocused(null);
        }

        // The field is focused by hand instead of through the widget loop. It sits in a recess a few pixels taller
        // than the box itself, so clicks on the recess's edge would otherwise land on nothing, and the box has to be
        // handed the keyboard on every click, not just the first one.
        if (button == 0 && this.searchBar != null && this.isOverSearchField(mouseX, mouseY)) {
            this.setFocused(this.searchBar.widget());
            this.searchBar.widget().mouseClicked(mouseX, mouseY, button);
            this.setDragging(true);
            return true;
        }

        if (this.contextMenu.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }

        // The gear and its panel are drawn over the slots, so they get the click before anything underneath does.
        if (this.settingsPanel.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }

        // The hover card floats over the top rows of the grid, so it takes the click before the slots do.
        if (this.searchHelp.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }

        if (button == 1) {
            if (this.openContextMenuAt(mouseX, mouseY)) {
                return true;
            }
        }

        if (button == 0) {
            if (this.relicButton.mouseClicked(mouseX, mouseY)) {
                return true;
            }

            SidebarEntry favorite = this.favoritesTab.mouseClicked(mouseX, mouseY, button);
            if (favorite != null) {
                if (favorite.commonItems()) {
                    this.switchToCommonItems();
                } else {
                    this.switchTab(favorite.tab(), 1);
                }
                return true;
            }

            CreativeModeTab tab = this.tabList.mouseClicked(mouseX, mouseY);
            if (tab != null) {
                this.switchTab(tab, -1);
                return true;
            }

            if (this.tryPinCarried(mouseX, mouseY)) {
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** Opens the favourite / unfavourite menu for a tab strip the right click landed on. */
    private boolean openContextMenuAt(double mouseX, double mouseY) {
        CreativeModeTab tab = this.tabList.tabAt(mouseX, mouseY);
        if (tab != null) {
            boolean favorite = FavoriteStore.isFavoriteTab(tab);
            Component label = Component.translatable(favorite
                    ? "creativewell.favorites.remove"
                    : "creativewell.favorites.add");
            int anchorX = this.leftPos + TabListPanel.TAB_BAR_WIDTH + 2;
            int anchorY = (int) mouseY - 6;
            this.contextMenu.open(label, () -> {
                if (favorite) {
                    FavoriteStore.removeFavoriteTab(tab);
                } else {
                    FavoriteStore.addFavoriteTab(tab);
                }
                this.favoritesTab.refreshEntries();
            }, anchorX, anchorY, this.width, this.height, this.font);
            return true;
        }

        SidebarEntry entry = this.favoritesTab.entryAt(mouseX, mouseY);
        if (entry != null && !entry.commonItems()) {
            CreativeModeTab category = entry.tab();
            Component label = Component.translatable("creativewell.favorites.remove");
            int menuWidth = this.font.width(label) + 10;
            int anchorX = this.leftPos + this.layout.rightBarX() - menuWidth - 2;
            int anchorY = this.favoritesTab.buttonTop(entry) + 8;
            this.contextMenu.open(label, () -> {
                FavoriteStore.removeFavoriteTab(category);
                this.favoritesTab.refreshEntries();
            }, anchorX, anchorY, this.width, this.height, this.font);
            return true;
        }
        return false;
    }

    /** With something on the cursor, a click inside the favourites card stores that item instead of dropping it. */
    private boolean tryPinCarried(double mouseX, double mouseY) {
        if (!commonSelected || this.menu.getCarried().isEmpty() || !this.isOverPinnedCard(mouseX, mouseY)) {
            return false;
        }
        ItemStack carried = this.menu.getCarried();
        FavoriteStore.addPinned(carried);
        this.pinPulseStart = Util.getMillis();
        this.pinPulseItem = carried.getItem();
        this.commonPageDirty = true;
        return true;
    }

    /** Removes the favourite whose slot the cursor rests on; {@code D} in the common page. */
    private boolean deleteHoveredPinned() {
        int index = this.commonSlotIndexAt(this.lastMouseX, this.lastMouseY);
        if (index < 0) {
            return false;
        }
        CommonSlot slot = this.commonSlots.get(index);
        if (slot.section() != SECTION_PINNED) {
            return false;
        }
        if (!FavoriteStore.removePinned(slot.stack().getItem())) {
            return false;
        }
        this.deleteFadeStart = Util.getMillis();
        this.deleteFadeX = this.leftPos + slot.baseX();
        this.deleteFadeY = this.topPos + slot.baseY() - this.commonScroll();
        this.commonPageDirty = true;
        return true;
    }

    private boolean isOverSearchField(double mouseX, double mouseY) {
        int left = this.leftPos + this.layout.searchX();
        int top = this.topPos + this.layout.searchY();
        return mouseX >= left && mouseX < left + this.layout.searchWidth()
                && mouseY >= top && mouseY < top + CreativeGridLayout.SEARCH_BAR_HEIGHT;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.settingsPanel.mouseReleased()) {
            return true;
        }

        if (button == 0) {
            this.tabList.mouseReleased();
            this.favoritesTab.mouseReleased();
        }

        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.settingsPanel.mouseDragged(mouseX, mouseY)) {
            return true;
        }

        if (this.tabList.mouseDragged(mouseY)) {
            return true;
        }

        if (button == 0 && this.favoritesTab.mouseDragged(mouseY)) {
            return true;
        }

        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int mouseButton) {
        boolean outside = mouseX < (double) guiLeft
                || mouseY < (double) guiTop
                || mouseX >= (double) (guiLeft + this.imageWidth)
                || mouseY >= (double) (guiTop + this.imageHeight);
        this.hasClickedOutside = outside;
        return outside;
    }

    @Override
    protected void slotClicked(@Nullable Slot slot, int slotId, int mouseButton, ClickType type) {
        boolean quickMove = type == ClickType.QUICK_MOVE;
        if (slotId == -999 && type == ClickType.PICKUP) {
            type = ClickType.THROW;
        }

        if (slot == null && type != ClickType.QUICK_CRAFT) {
            this.dropCarriedOutside(mouseButton);
            return;
        }

        // The destroy slot reports mayPickup false, so it has to be claimed before that guard turns it away.
        if (slot == this.menu.destroySlot()) {
            this.handleDestroySlotClick(mouseButton, type);
            return;
        }

        if (slot != null && !slot.mayPickup(this.minecraft.player)) {
            return;
        }

        // The recipe preview is taken by copying it onto the cursor, so the grid is never consumed.
        if (slot != null && this.menu.craftingArea().isResultSlot(slot.container)) {
            this.handleCraftingResultClick(type);
            return;
        }

        boolean craftingSlot = slot != null && this.menu.craftingArea().isInputSlot(slot.container);

        if (slot != null && slot.container == this.menu.container()) {
            if (commonSelected && slot.getItem().isEmpty()) {
                return;
            }
            this.handleCreativeSlotClick(slot, mouseButton, type, quickMove);
        } else if (this.menu != null) {
            // Player slots sit at the same menu index as their InventoryMenu counterpart, so no index translation
            // is needed: a slot's own index already is the InventoryMenu position the server expects.
            ItemStack before = slot == null ? ItemStack.EMPTY : slot.getItem();
            this.menu.clicked(slot == null ? slotId : slot.index, mouseButton, type, this.minecraft.player);
            if (AbstractContainerMenu.getQuickcraftHeader(mouseButton) == 2) {
                for (int index = 0; index < 9; index++) {
                    int hotbarSlot = CreativeItemPickerMenu.HOTBAR_SLOT_INDEX + index;
                    this.minecraft.gameMode.handleCreativeModeItemAdd(
                            this.menu.getSlot(hotbarSlot).getItem(), hotbarSlot);
                }
            } else if (slot != null) {
                // Crafting slots have no server counterpart: the server only accepts slot numbers 0..45, so
                // reporting them would do nothing but log a rejected slot.
                if (!craftingSlot) {
                    ItemStack after = this.menu.getSlot(slot.index).getItem();
                    this.minecraft.gameMode.handleCreativeModeItemAdd(after, slot.index);
                }
                if (type == ClickType.SWAP) {
                    // F swaps with the offhand, which the inventory stores at index 40 rather than a hotbar index.
                    int swappedSlot = mouseButton == 40
                            ? CreativeItemPickerMenu.OFFHAND_SLOT_INDEX
                            : CreativeItemPickerMenu.HOTBAR_SLOT_INDEX + mouseButton;
                    this.minecraft.gameMode.handleCreativeModeItemAdd(before, swappedSlot);
                } else if (type == ClickType.THROW && !before.isEmpty()) {
                    ItemStack dropped = before.copyWithCount(mouseButton == 0 ? 1 : before.getMaxStackSize());
                    this.minecraft.player.drop(dropped, true);
                    this.minecraft.gameMode.handleCreativeModeItemDrop(dropped);
                }

                this.minecraft.player.inventoryMenu.broadcastChanges();
            }
        }
    }

    /**
     * The destroy slot holds nothing, so the menu cannot act on it and the screen has to. Every branch mirrors
     * vanilla's own handling for the tab types where this slot exists: a shift click empties the whole inventory, a
     * left click drops the carried stack off the cursor, and a right click takes a single item off it.
     */
    private void handleDestroySlotClick(int mouseButton, ClickType type) {
        if (type == ClickType.QUICK_MOVE) {
            for (int index = 0; index < this.minecraft.player.inventoryMenu.getItems().size(); index++) {
                this.minecraft.gameMode.handleCreativeModeItemAdd(ItemStack.EMPTY, index);
            }

            // The 3x3 grid stands in for vanilla's 2x2, which the loop above does clear; this one is client-only and
            // its container never notifies the menu, so the preview needs an explicit nudge.
            this.menu.craftingArea().input().clearContent();
            this.menu.craftingArea().refresh(this.minecraft.level);
            this.minecraft.player.inventoryMenu.broadcastChanges();
        } else if (type == ClickType.PICKUP) {
            if (mouseButton == 0) {
                this.menu.setCarried(ItemStack.EMPTY);
            } else if (!this.menu.getCarried().isEmpty()) {
                this.menu.getCarried().shrink(1);
            }
        }
    }

    /** Throws the carried stack (or a single item with the right button) into the world. */
    private void dropCarriedOutside(int mouseButton) {
        if (this.menu.getCarried().isEmpty() || !this.hasClickedOutside) {
            return;
        }

        if (mouseButton == 0) {
            this.minecraft.player.drop(this.menu.getCarried(), true);
            this.minecraft.gameMode.handleCreativeModeItemDrop(this.menu.getCarried());
            this.menu.setCarried(ItemStack.EMPTY);
        } else if (mouseButton == 1) {
            ItemStack dropped = this.menu.getCarried().split(1);
            this.minecraft.player.drop(dropped, true);
            this.minecraft.gameMode.handleCreativeModeItemDrop(dropped);
        }
    }

    /**
     * The infinite-source behaviour of a creative picker slot: the grid never loses its stack, the carried stack is
     * grown or shrunk instead.
     */
    private void handleCreativeSlotClick(Slot slot, int mouseButton, ClickType type, boolean quickMove) {
        ItemStack carried = this.menu.getCarried();
        ItemStack slotStack = slot.getItem();

        if (quickMove && CreativeGridConfig.shiftClickAction() == ShiftClickAction.STOCK_INVENTORY) {
            ItemStack source = slotStack.isEmpty() ? carried : slotStack;
            this.stockIntoInventory(source);
            this.recordRecentUse(source);
            return;
        }

        if (type == ClickType.SWAP) {
            if (!slotStack.isEmpty()) {
                this.minecraft.player.getInventory().setItem(mouseButton, slotStack.copyWithCount(slotStack.getMaxStackSize()));
                this.minecraft.player.inventoryMenu.broadcastChanges();
                this.recordRecentUse(slotStack);
            }
            return;
        }

        if (type == ClickType.CLONE) {
            if (this.menu.getCarried().isEmpty() && slot.hasItem()) {
                this.menu.setCarried(slotStack.copyWithCount(slotStack.getMaxStackSize()));
                this.recordRecentUse(slotStack);
            }
            return;
        }

        if (type == ClickType.THROW) {
            if (!slotStack.isEmpty()) {
                ItemStack dropped = slotStack.copyWithCount(mouseButton == 0 ? 1 : slotStack.getMaxStackSize());
                this.minecraft.player.drop(dropped, true);
                this.minecraft.gameMode.handleCreativeModeItemDrop(dropped);
            }
            return;
        }

        if (!carried.isEmpty() && !slotStack.isEmpty() && ItemStack.isSameItemSameComponents(carried, slotStack)) {
            if (mouseButton == 0) {
                if (quickMove) {
                    carried.setCount(carried.getMaxStackSize());
                } else if (carried.getCount() < carried.getMaxStackSize()) {
                    carried.grow(1);
                }
            } else {
                carried.shrink(1);
            }
        } else if (!slotStack.isEmpty() && carried.isEmpty()) {
            this.menu.setCarried(slotStack.copyWithCount(quickMove ? slotStack.getMaxStackSize() : slotStack.getCount()));
            this.recordRecentUse(slotStack);
        } else if (mouseButton == 0) {
            this.menu.setCarried(ItemStack.EMPTY);
        } else if (!this.menu.getCarried().isEmpty()) {
            this.menu.getCarried().shrink(1);
        }
    }

    /**
     * The stocking Shift-click: fills matching stacks in the backpack and hotbar, then the first empty slot, up to
     * a full stack, instead of putting the stack on the cursor.
     */
    private void stockIntoInventory(ItemStack source) {
        if (source.isEmpty() || this.minecraft.player == null || this.minecraft.gameMode == null) {
            return;
        }

        ItemStack offering = source.copyWithCount(source.getMaxStackSize());
        int empty = -1;
        for (int index = 9; index < CreativeItemPickerMenu.OFFHAND_SLOT_INDEX && !offering.isEmpty(); index++) {
            Slot slot = this.menu.getSlot(index);
            ItemStack existing = slot.getItem();
            if (existing.isEmpty()) {
                if (empty < 0) {
                    empty = index;
                }
                continue;
            }
            if (!ItemStack.isSameItemSameComponents(existing, offering)) {
                continue;
            }
            int moved = Math.min(existing.getMaxStackSize() - existing.getCount(), offering.getCount());
            if (moved <= 0) {
                continue;
            }
            // Growing the slot's own stack keeps its reference valid; the packet below mirrors it on the server.
            existing.grow(moved);
            offering.shrink(moved);
            this.minecraft.gameMode.handleCreativeModeItemAdd(existing, index);
        }

        if (!offering.isEmpty() && empty >= 0) {
            this.menu.getSlot(empty).setByPlayer(offering, ItemStack.EMPTY);
            this.minecraft.gameMode.handleCreativeModeItemAdd(offering, empty);
        }

        this.minecraft.player.inventoryMenu.broadcastChanges();
    }

    /**
     * Taking the crafting result is a creative copy: the preview lands on the cursor and the grid keeps everything.
     * Dropping and hotbar-swapping it are no-ops, because there is nothing durable behind the preview.
     */
    private void handleCraftingResultClick(ClickType type) {
        ItemStack result = this.menu.craftingArea().result();
        if (result.isEmpty() || type == ClickType.THROW || type == ClickType.SWAP) {
            return;
        }

        ItemStack carried = this.menu.getCarried();
        if (carried.isEmpty()) {
            this.menu.setCarried(result.copy());
            this.recordRecentUse(result);
        } else if (ItemStack.isSameItemSameComponents(carried, result)
                && carried.getCount() + result.getCount() <= carried.getMaxStackSize()) {
            carried.grow(result.getCount());
            this.recordRecentUse(result);
        }
    }

    /** Notes that the player just took {@code stack} out of the picker, feeding the common page's recent row. */
    private void recordRecentUse(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.has(DataComponents.CREATIVE_SLOT_LOCK)) {
            return;
        }
        FavoriteStore.recordRecent(stack);
        this.commonPageDirty = true;
    }

    /** Hands everything in the 3x3 crafting grid back to the player before that grid is hidden. */
    private void returnCraftingItems() {
        if (this.minecraft.player == null || this.minecraft.gameMode == null) {
            return;
        }
        CraftingArea area = this.menu.craftingArea();
        boolean moved = false;
        for (int index = 0; index < area.input().getContainerSize(); index++) {
            ItemStack stack = area.input().getItem(index);
            if (stack.isEmpty()) {
                continue;
            }
            ItemStack copy = stack.copy();
            area.input().setItem(index, ItemStack.EMPTY);
            moved = true;
            if (!this.minecraft.player.getInventory().add(copy)) {
                this.minecraft.player.drop(copy, false);
            }
        }
        if (!moved) {
            return;
        }
        area.input().setChanged();
        area.refresh(this.minecraft.level);
        this.minecraft.player.getInventory().setChanged();
        for (int index = 5; index <= CreativeItemPickerMenu.OFFHAND_SLOT_INDEX; index++) {
            Slot slot = this.minecraft.player.inventoryMenu.getSlot(index);
            if (slot != null) {
                this.minecraft.gameMode.handleCreativeModeItemAdd(slot.getItem(), index);
            }
        }
        this.minecraft.player.inventoryMenu.broadcastChanges();
    }

    // ------------------------------------------------------------------
    // Common items page
    // ------------------------------------------------------------------

    private long commonSourceSignature() {
        long signature = 17L;
        for (List<ItemStack> list : List.of(FavoriteStore.recentStacks(), JeiIntegration.bookmarkItems(),
                FavoriteStore.pinnedStacks())) {
            signature = signature * 31L + list.size();
            for (ItemStack stack : list) {
                signature = signature * 31L + System.identityHashCode(stack.getItem());
                signature = signature * 31L + stack.getCount();
            }
        }
        return signature;
    }

    /** Rebuilds the three cards and the slots that carry their items, keeping the scroll where it is. */
    private void rebuildCommonPage() {
        long signature = this.commonSourceSignature();
        this.commonStacksSignature = signature;

        int columns = Math.max(1, this.layout.columns());
        String search = this.query == null ? "" : this.query.trim();
        List<ItemStack> recentSource = JeiSearchMatcher.filter(FavoriteStore.recentStacks(), search);
        List<ItemStack> jeiSource = JeiSearchMatcher.filter(JeiIntegration.bookmarkItems(), search);
        List<ItemStack> pinnedSource = JeiSearchMatcher.filter(FavoriteStore.pinnedStacks(), search);

        int limit = 3 * columns;
        this.commonRecent.clear();
        for (int index = 0; index < recentSource.size() && index < limit; index++) {
            this.commonRecent.add(recentSource.get(index));
        }
        this.commonJei.clear();
        for (int index = 0; index < jeiSource.size() && index < limit; index++) {
            this.commonJei.add(jeiSource.get(index));
        }
        this.commonPinned.clear();
        this.commonPinned.addAll(pinnedSource);

        int cellX = this.layout.gridX();
        this.commonCardLeft = cellX - CARD_PAD;
        this.commonCardRight = cellX + columns * CreativeGridLayout.CELL + CARD_PAD;

        int cursor = this.layout.gridY();
        this.commonRecentTop = cursor;
        this.commonRecentSlotsTop = this.commonRecentTop + CARD_HEADER;
        this.commonRecentBottom = this.commonRecentSlotsTop + 3 * CreativeGridLayout.CELL + CARD_PAD;
        cursor = this.commonRecentBottom + CARD_GAP;

        this.commonJeiTop = cursor;
        this.commonJeiSlotsTop = this.commonJeiTop + CARD_HEADER;
        this.commonJeiBottom = this.commonJeiSlotsTop + 3 * CreativeGridLayout.CELL + CARD_PAD;
        cursor = this.commonJeiBottom + CARD_GAP;

        this.commonViewportTop = this.layout.gridY();
        this.commonViewportBottom = this.layout.gridY() + this.layout.rows() * CreativeGridLayout.CELL;

        this.commonPinnedTop = cursor;
        this.commonPinnedSlotsTop = this.commonPinnedTop + CARD_HEADER;
        // The pinned card fills whatever viewport height is left, so it always offers a full page of cells;
        // pins beyond that simply grow the card and the whole page scrolls.
        int pinnedRows = Math.max(2, (this.commonPinned.size() + columns - 1) / columns);
        int fillRows = (this.commonViewportBottom - this.commonPinnedSlotsTop - CARD_PAD) / CreativeGridLayout.CELL;
        pinnedRows = Math.max(pinnedRows, Math.max(1, fillRows));
        this.commonPinnedRows = pinnedRows;
        this.commonPinnedBottom = this.commonPinnedSlotsTop + pinnedRows * CreativeGridLayout.CELL + CARD_PAD;
        cursor = this.commonPinnedBottom + CARD_PAD;

        this.commonTotalHeight = cursor - this.layout.gridY();
        this.commonMaxScroll = Math.max(0, this.commonTotalHeight - (this.commonViewportBottom - this.commonViewportTop));
        this.pageScrollTarget = Mth.clamp(this.pageScrollTarget, 0F, this.commonMaxScroll);
        this.pageScroll = Mth.clamp(this.pageScroll, 0F, this.commonMaxScroll);

        this.commonSlots.clear();
        List<ItemStack> stacks = new ArrayList<>();
        this.collectSection(SECTION_RECENT, this.commonRecent, this.commonRecentSlotsTop, columns, cellX, stacks);
        this.collectSection(SECTION_JEI, this.commonJei, this.commonJeiSlotsTop, columns, cellX, stacks);
        this.collectSection(SECTION_PINNED, this.commonPinned, this.commonPinnedSlotsTop, columns, cellX, stacks);

        int count = this.commonSlots.size();
        int[] xs = new int[count];
        int[] ys = new int[count];
        int scroll = this.commonScroll();
        for (int index = 0; index < count; index++) {
            CommonSlot slot = this.commonSlots.get(index);
            xs[index] = slot.baseX();
            int y = slot.baseY() - scroll;
            boolean offscreen = y + 16 <= this.commonViewportTop || y >= this.commonViewportBottom;
            ys[index] = this.gridSlideOffsetPx == 0 && offscreen ? HIDDEN_SLOT : y;
        }
        this.menu.applyCommonLayout(this.layout, stacks, xs, ys);
    }

    private void collectSection(int section, List<ItemStack> items, int slotsTop, int columns, int cellX,
            List<ItemStack> stacks) {
        for (int index = 0; index < items.size(); index++) {
            ItemStack stack = items.get(index);
            int column = index % columns;
            int row = index / columns;
            int baseX = cellX + column * CreativeGridLayout.CELL;
            int baseY = slotsTop + row * CreativeGridLayout.CELL;
            this.commonSlots.add(new CommonSlot(section, stack, baseX, baseY));
            stacks.add(stack);
        }
    }

    /** Effective vertical scroll of the common cards: smooth scroll plus any page-slide transition offset. */
    private int commonScroll() {
        return Math.round(this.pageScroll) - this.gridSlideOffsetPx;
    }

    private void updateCommonSlotPositions() {
        int count = this.commonSlots.size();
        if (count == 0) {
            return;
        }
        int[] xs = new int[count];
        int[] ys = new int[count];
        int scroll = this.commonScroll();
        for (int index = 0; index < count; index++) {
            CommonSlot slot = this.commonSlots.get(index);
            xs[index] = slot.baseX();
            int y = slot.baseY() - scroll;
            boolean offscreen = y + 16 <= this.commonViewportTop || y >= this.commonViewportBottom;
            ys[index] = this.gridSlideOffsetPx == 0 && offscreen ? HIDDEN_SLOT : y;
        }
        this.menu.updateCommonSlotPositions(xs, ys);
    }

    /** Index into {@link #commonSlots} of the slot under the mouse, or -1 when there is none. */
    private int commonSlotIndexAt(double mouseX, double mouseY) {
        if (!commonSelected) {
            return -1;
        }
        int panelX = (int) Math.floor(mouseX - this.leftPos);
        int panelY = (int) Math.floor(mouseY - this.topPos);
        for (int index = 0; index < this.commonSlots.size(); index++) {
            CommonSlot slot = this.commonSlots.get(index);
            int y = slot.baseY() - this.commonScroll();
            if (panelX >= slot.baseX() && panelX < slot.baseX() + 17
                    && panelY >= y && panelY < y + 17) {
                return index;
            }
        }
        return -1;
    }

    private boolean isOverPinnedCard(double mouseX, double mouseY) {
        if (!commonSelected) {
            return false;
        }
        int scroll = this.commonScroll();
        int top = Math.max(this.commonPinnedTop - scroll, this.commonViewportTop);
        int bottom = Math.min(this.commonPinnedBottom - scroll, this.commonViewportBottom);
        if (bottom <= top) {
            return false;
        }
        double x = mouseX - this.leftPos;
        double y = mouseY - this.topPos;
        return x >= this.commonCardLeft && x < this.commonCardRight && y >= top && y < bottom;
    }

    private void renderCommonCards(GuiGraphics guiGraphics) {
        int scroll = this.commonScroll();
        int clipX0 = this.leftPos + this.commonCardLeft;
        int clipX1 = this.leftPos + this.commonCardRight;
        int clipY0 = this.topPos + this.commonViewportTop - CARD_PAD;
        int clipY1 = this.topPos + this.commonViewportBottom + CARD_PAD;
        guiGraphics.enableScissor(clipX0, clipY0, clipX1, clipY1);
        int columns = Math.max(1, this.layout.columns());
        this.renderCard(guiGraphics, this.commonRecentTop, this.commonRecentBottom, this.commonRecentSlotsTop,
                Component.translatable("creativewell.favorites.recent"), 3, scroll);
        this.renderCard(guiGraphics, this.commonJeiTop, this.commonJeiBottom, this.commonJeiSlotsTop,
                Component.translatable("creativewell.favorites.jei"), 3, scroll);
        this.renderCard(guiGraphics, this.commonPinnedTop, this.commonPinnedBottom, this.commonPinnedSlotsTop,
                Component.translatable("creativewell.favorites.pinned"), this.commonPinnedRows, scroll);
        if (this.commonPinned.isEmpty()) {
            Component hint = Component.translatable("creativewell.favorites.pinned.empty");
            int visibleTop = Math.max(this.topPos + this.commonPinnedSlotsTop - scroll,
                    this.topPos + this.commonViewportTop);
            int visibleBottom = Math.min(this.topPos + this.commonPinnedBottom - scroll,
                    this.topPos + this.commonViewportBottom);
            int centerY = visibleTop + Math.max(0, visibleBottom - visibleTop) / 2 - 4;
            int centerX = (clipX0 + clipX1) / 2 - this.font.width(hint) / 2;
            guiGraphics.drawString(this.font, hint, centerX, centerY,
                    UiAnimation.withAlpha(UiPalette.caption(), 0.65F), false);
        }
        guiGraphics.disableScissor();
    }

    private void renderCard(GuiGraphics guiGraphics, int top, int bottom, int slotsTop, Component title, int rows,
            int scroll) {
        int x0 = this.leftPos + this.commonCardLeft;
        int x1 = this.leftPos + this.commonCardRight;
        int y0 = this.topPos + top - scroll;
        int y1 = this.topPos + bottom - scroll;
        int viewTop = this.topPos + this.commonViewportTop - CARD_PAD;
        int viewBottom = this.topPos + this.commonViewportBottom + CARD_PAD;
        if (y1 < viewTop || y0 > viewBottom) {
            return;
        }
        guiGraphics.fill(x0, y0, x1, y1, UiPalette.slotFill());
        guiGraphics.fill(x0, y0, x1, y0 + 1, UiPalette.slotBorder());
        guiGraphics.fill(x0, y1 - 1, x1, y1, UiPalette.slotBorder());
        guiGraphics.fill(x0, y0, x0 + 1, y1, UiPalette.slotBorder());
        guiGraphics.fill(x1 - 1, y0, x1, y1, UiPalette.slotBorder());
        guiGraphics.fill(x0 + 3, y0 + 3, x0 + 5, y0 + 9, UiPalette.accent());
        guiGraphics.drawString(this.font, title, x0 + 7, y0 + 2, UiPalette.caption(), false);

        int columns = Math.max(1, this.layout.columns());
        for (int row = 0; row < rows; row++) {
            int cellY = this.topPos + slotsTop - scroll + row * CreativeGridLayout.CELL;
            if (cellY + 17 < viewTop || cellY > viewBottom) {
                continue;
            }
            for (int column = 0; column < columns; column++) {
                int cellX = this.leftPos + this.layout.gridX() + column * CreativeGridLayout.CELL;
                guiGraphics.fill(cellX, cellY, cellX + 17, cellY + 17, UiAnimation.withAlpha(UiPalette.slotBorder(), 0.3F));
                guiGraphics.fill(cellX + 1, cellY + 1, cellX + 16, cellY + 16,
                        UiAnimation.withAlpha(UiPalette.slotFill(), 0.55F));
            }
        }
    }

    private void renderCommonScrollbar(GuiGraphics guiGraphics) {
        int trackX = this.leftPos + this.layout.scrollbarX();
        int trackY = this.topPos + this.layout.scrollbarY();
        int trackWidth = CreativeGridLayout.SCROLLBAR_WIDTH;
        int trackHeight = this.layout.scrollbarHeight();
        guiGraphics.fill(trackX, trackY, trackX + trackWidth, trackY + trackHeight, UiPalette.scrollTrack());
        if (this.commonMaxScroll <= 0) {
            return;
        }
        int viewport = Math.max(1, this.commonViewportBottom - this.commonViewportTop);
        int thumbHeight = Math.max(SCROLL_THUMB_MIN_HEIGHT, trackHeight * viewport / Math.max(viewport, this.commonTotalHeight));
        float ratio = Mth.clamp(this.pageScroll / (float) this.commonMaxScroll, 0F, 1F);
        int thumbY = trackY + (int) (ratio * (trackHeight - thumbHeight));
        guiGraphics.fill(trackX + 1, thumbY, trackX + trackWidth - 1, thumbY + thumbHeight, UiPalette.scrollThumb());
        if (UiPalette.layered()) {
            guiGraphics.fill(trackX + 1, thumbY, trackX + trackWidth - 1, thumbY + 1, UiPalette.layerLight());
            guiGraphics.fill(trackX + 1, thumbY + thumbHeight - 1, trackX + trackWidth - 1, thumbY + thumbHeight,
                    UiPalette.layerDark());
        }
    }

    /** Fades, pulses and delete ghosts drawn over the slots after they have been rendered. */
    private void renderCommonOverlays(GuiGraphics guiGraphics) {
        long now = Util.getMillis();
        if (!commonSelected) {
            return;
        }
        this.pushContentTransform(guiGraphics);
        if (this.pinPulseItem != null) {
            float pulse = UiAnimation.progress(this.pinPulseStart, 320L, now);
            if (pulse >= 1F) {
                this.pinPulseItem = null;
            } else {
                int color = UiAnimation.withAlpha(UiPalette.accent(), (float) Math.sin(Math.PI * pulse));
                int scroll = this.commonScroll();
                for (CommonSlot slot : this.commonSlots) {
                    if (slot.section() != SECTION_PINNED || slot.stack().getItem() != this.pinPulseItem) {
                        continue;
                    }
                    int sx = this.leftPos + slot.baseX();
                    int sy = this.topPos + slot.baseY() - scroll;
                    this.drawOutline(guiGraphics, sx, sy, 17, color);
                }
            }
        }
        float ghost = UiAnimation.progress(this.deleteFadeStart, 200L, now);
        if (ghost < 1F) {
            int inset = (int) (ghost * 5F);
            int sx = this.deleteFadeX + inset;
            int sy = this.deleteFadeY + inset;
            int size = 17 - inset * 2;
            int color = UiAnimation.withAlpha(UiPalette.accent(), (1F - ghost) * 0.85F);
            this.drawOutline(guiGraphics, sx, sy, size, color);
        }
        this.popContentTransform(guiGraphics);
    }

    private void drawOutline(GuiGraphics guiGraphics, int x, int y, int size, int color) {
        if (size <= 1) {
            guiGraphics.fill(x, y, x + size, y + size, color);
            return;
        }
        guiGraphics.fill(x, y, x + size, y + 1, color);
        guiGraphics.fill(x, y + size - 1, x + size, y + size, color);
        guiGraphics.fill(x, y, x + 1, y + size, color);
        guiGraphics.fill(x + size - 1, y, x + size, y + size, color);
    }

    // ------------------------------------------------------------------
    // Rendering
    // ------------------------------------------------------------------

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        long now = Util.getMillis();
        long previousFrame = this.searchLastFrame;
        this.searchLastFrame = now;
        if (commonSelected) {
            long pagePrevious = this.pageLastFrame;
            this.pageScroll = UiAnimation.smoothTowards(this.pageScroll, this.pageScrollTarget, now, pagePrevious, 60F);
            this.pageLastFrame = now;
        }
        if (this.isPageAnimating()) {
            this.updatePageSlide(now);
        } else if (!commonSelected) {
            this.updateGridSlide(now);
        } else if (this.gridSlideAppliedPx != 0) {
            this.resetGridSlide();
        }
        if (commonSelected) {
            this.updateCommonSlotPositions();
        }

        int x0 = this.leftPos;
        int y0 = this.topPos;
        int x1 = x0 + this.imageWidth;
        int y1 = y0 + this.imageHeight;

        int edge;
        if (UiPalette.layered()) {
            // Create windows are stacked up out of layers: a dark outline, the cream frame, a dark seam, then a warm
            // brown body whose top edge catches the light and whose bottom fades into shadow.
            edge = 4;
            guiGraphics.fill(x0, y0, x1, y1, UiPalette.panelShadow());
            guiGraphics.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, UiPalette.panelBorder());
            guiGraphics.fill(x0 + 3, y0 + 3, x1 - 3, y1 - 3, UiPalette.panelShadow());
            guiGraphics.fill(x0 + edge, y0 + edge, x1 - edge, y1 - edge, UiPalette.panel());
            guiGraphics.fill(x0 + edge, y0 + edge, x1 - edge, y0 + edge + 1, UiPalette.panelHighlight());
            int bodyTop = y0 + edge;
            int bodyHeight = y1 - edge - bodyTop;
            guiGraphics.fill(x0 + edge, bodyTop + 1, x1 - edge, bodyTop + bodyHeight / 8, UiPalette.layerLight());
            // A soft top-lit gradient: six thin strips that fade into shadow towards the bottom keep the brown body
            // from reading as one flat swatch of paint.
            int bands = 6;
            int bandHeight = Math.max(1, bodyHeight / bands);
            for (int band = 1; band <= bands; band++) {
                int alpha = 0x04 + band * 0x04;
                guiGraphics.fill(x0 + edge, bodyTop + (band - 1) * bandHeight, x1 - edge,
                        bodyTop + Math.min(bodyHeight, band * bandHeight), alpha << 24);
            }
            guiGraphics.fill(x0 + edge, y1 - edge - bodyHeight / 6, x1 - edge, y1 - edge, UiPalette.layerDark());
        } else {
            edge = 1;
            guiGraphics.fill(x0, y0, x1, y1, UiPalette.panel());
            guiGraphics.fill(x0, y0, x1, y0 + 1, UiPalette.panelBorder());
            guiGraphics.fill(x0, y1 - 1, x1, y1, UiPalette.panelBorder());
            guiGraphics.fill(x0, y0, x0 + 1, y1, UiPalette.panelBorder());
            guiGraphics.fill(x1 - 1, y0, x1, y1, UiPalette.panelBorder());
            if (UiPalette.bevel()) {
                guiGraphics.fill(x0 + 1, y0 + 1, x1 - 1, y0 + 2, UiPalette.panelHighlight());
                guiGraphics.fill(x0 + 1, y0 + 1, x0 + 2, y1 - 1, UiPalette.panelHighlight());
                guiGraphics.fill(x0 + 1, y1 - 2, x1 - 1, y1 - 1, UiPalette.panelShadow());
                guiGraphics.fill(x1 - 2, y0 + 1, x1 - 1, y1 - 1, UiPalette.panelShadow());
            }
        }

        // Left tab strip: the panel paints the recess, TabListPanel draws the buttons on top.
        guiGraphics.fill(x0 + edge, y0 + edge, x0 + CreativeGridLayout.TAB_BAR_WIDTH, y1 - edge, UiPalette.tabBar());
        guiGraphics.fill(x0 + CreativeGridLayout.TAB_BAR_WIDTH, y0 + edge, x0 + CreativeGridLayout.TAB_BAR_WIDTH + 1, y1 - edge, UiPalette.separator());
        this.hoveredTab = this.tabList.render(guiGraphics, this.font, mouseX, mouseY, selectedTab);

        // Right favourite strip: same recess as the tab strip, FavoritesTabPanel draws its entries on top.
        int rightBarX = x0 + this.layout.rightBarX();
        guiGraphics.fill(rightBarX, y0 + edge, x1 - edge, y1 - edge, UiPalette.tabBar());
        guiGraphics.fill(rightBarX - 1, y0 + edge, rightBarX, y1 - edge, UiPalette.separator());
        this.hoveredFavorite = this.favoritesTab.render(guiGraphics, this.font, mouseX, mouseY, selectedTab,
                commonSelected);

        // Search field recess; SearchBar draws its text on top of it.
        int searchLeft = x0 + this.layout.searchX();
        int searchTop = y0 + this.layout.searchY();
        int searchRight = searchLeft + this.layout.searchWidth();
        int searchFieldBottom = searchTop + CreativeGridLayout.SEARCH_BAR_HEIGHT;
        guiGraphics.fill(searchLeft, searchTop, searchRight, searchFieldBottom, UiPalette.searchField());
        boolean searchFocused = this.searchBar != null && this.searchBar.isFocused();
        this.searchFocusAnim = UiAnimation.smoothTowards(this.searchFocusAnim, searchFocused ? 1F : 0F,
                now, previousFrame, 45F);
        if (this.searchFocusAnim > 0.01F) {
            int focusColor = UiAnimation.withAlpha(UiPalette.searchFocus(), this.searchFocusAnim);
            guiGraphics.fill(searchLeft, searchTop, searchRight, searchTop + 1, focusColor);
            guiGraphics.fill(searchLeft, searchFieldBottom - 1, searchRight, searchFieldBottom, focusColor);
            guiGraphics.fill(searchLeft, searchTop, searchLeft + 1, searchFieldBottom, focusColor);
            guiGraphics.fill(searchRight - 1, searchTop, searchRight, searchFieldBottom, focusColor);
        }

        // Search bar strip separator. It stops at the right strip so it cannot cut through the common-items tab.
        int searchBottom = y0 + CreativeGridLayout.SEARCH_BAR_HEIGHT + CreativeGridLayout.PADDING - 1;
        guiGraphics.fill(x0 + CreativeGridLayout.TAB_BAR_WIDTH + 1, searchBottom, rightBarX, searchBottom + 1, UiPalette.separator());

        this.pushContentTransform(guiGraphics);
        if (commonSelected) {
            this.renderCommonCards(guiGraphics);
        } else {
            int gridClipX = x0 + this.layout.gridX();
            int gridClipY = y0 + this.layout.gridY();
            int gridClipW = this.layout.columns() * CreativeGridLayout.CELL;
            int gridClipH = this.layout.rows() * CreativeGridLayout.CELL;
            guiGraphics.enableScissor(gridClipX, gridClipY, gridClipX + gridClipW, gridClipY + gridClipH);
            this.renderSlotFrames(guiGraphics, this.layout.gridX(),
                    this.layout.gridY() + this.gridSlideOffsetPx, this.layout.columns(), this.layout.rows());
            if (!this.gridSlideOutgoing.isEmpty() && this.gridSlideDirection != 0) {
                this.renderSlotFrames(guiGraphics, this.layout.gridX(), this.outgoingRowY(),
                        this.layout.columns(), 1);
            }
            guiGraphics.disableScissor();
        }
        this.popContentTransform(guiGraphics);
        if (this.layout.showCrafting()) {
            this.renderSlotFrames(guiGraphics, this.layout.craftingX(), this.layout.craftingY(),
                    CreativeGridLayout.CRAFT_GRID_SIZE, CreativeGridLayout.CRAFT_GRID_SIZE);
            this.renderSlotFrames(guiGraphics, this.layout.resultX(), this.layout.resultY(), 1, 1);
            this.renderCraftingArrow(guiGraphics);
        }
        this.relicButton.render(guiGraphics, this.font, mouseX, mouseY);
        if (this.layout.showInventory()) {
            this.renderSlotFrames(guiGraphics, this.layout.inventoryX(), this.layout.inventoryY(), 9, 3);
            this.renderSlotFrames(guiGraphics, this.layout.armorX(), this.layout.armorY(), 2, 2);
            this.renderSlotFrames(guiGraphics, this.layout.offhandX(), this.layout.offhandY(), 1, 1);
        }
        this.renderSlotFrames(guiGraphics, this.layout.hotbarX(), this.layout.hotbarY(), 9, 1);

        // The destroy slot wears the panel's own slot frame so it blends in, with vanilla's cross blitted inside it.
        int destroyX = this.leftPos + this.layout.destroyX();
        int destroyY = this.topPos + this.layout.destroyY();
        this.renderSlotFrames(guiGraphics, this.layout.destroyX(), this.layout.destroyY(), 1, 1);
        guiGraphics.blit(DESTROY_ICON, destroyX + 1, destroyY + 1, 0, 0.0F, 0.0F, 16, 16, 16, 16);

        // Player area separator. Same as the search strip: ends at the right strip instead of crossing it.
        int playerTop = y0 + this.layout.playerTop();
        guiGraphics.fill(x0 + CreativeGridLayout.TAB_BAR_WIDTH + 1, playerTop, rightBarX, playerTop + 1, UiPalette.separator());

        if (this.layout.showPaperDoll()) {
            this.renderPlayerModel(guiGraphics, mouseX, mouseY);
        }
        if (commonSelected) {
            this.renderCommonScrollbar(guiGraphics);
        } else {
            this.renderScrollbar(guiGraphics);
        }
    }

    /** The player model in the player area, turning with the mouse exactly like the vanilla inventory does. */
    private void renderPlayerModel(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        if (this.minecraft.player == null) {
            return;
        }

        int x = this.leftPos + this.layout.avatarX();
        int y = this.topPos + this.layout.avatarY();
        InventoryScreen.renderEntityInInventoryFollowsMouse(
                guiGraphics, x, y, x + CreativeGridLayout.AVATAR_WIDTH, y + CreativeGridLayout.AVATAR_HEIGHT,
                30, 0.0625F, mouseX, mouseY, this.minecraft.player);
    }

    private void renderSlotFrames(GuiGraphics guiGraphics, int originX, int originY, int columns, int rows) {
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                int x = this.leftPos + originX + column * CreativeGridLayout.CELL;
                int y = this.topPos + originY + row * CreativeGridLayout.CELL;
                guiGraphics.fill(x, y, x + 17, y + 17, UiPalette.slotBorder());
                guiGraphics.fill(x + 1, y + 1, x + 16, y + 16, UiPalette.slotFill());
                if (UiPalette.bevel()) {
                    // The vanilla slot is recessed: light on the bottom-right edge, dark on the top-left one.
                    guiGraphics.fill(x + 1, y + 16, x + 17, y + 17, UiPalette.slotHighlight());
                    guiGraphics.fill(x + 16, y + 1, x + 17, y + 16, UiPalette.slotHighlight());
                }
                if (UiPalette.layered()) {
                    // A carved wooden well: shaded where the light does not reach, pale on the raised lip.
                    guiGraphics.fill(x + 1, y + 1, x + 16, y + 2, UiPalette.slotEdgeDark());
                    guiGraphics.fill(x + 1, y + 1, x + 2, y + 16, UiPalette.slotEdgeDark());
                    guiGraphics.fill(x + 1, y + 15, x + 16, y + 16, UiPalette.slotEdgeLight());
                    guiGraphics.fill(x + 15, y + 1, x + 16, y + 16, UiPalette.slotEdgeLight());
                }
            }
        }
    }

    /** A small stepped arrow in the gap between the crafting grid and the result slot. */
    private void renderCraftingArrow(GuiGraphics guiGraphics) {
        int gapLeft = this.leftPos + this.layout.craftingX()
                + CreativeGridLayout.CRAFT_GRID_SIZE * CreativeGridLayout.CELL;
        int centerY = this.topPos + this.layout.resultY() + 8;

        guiGraphics.fill(gapLeft + 2, centerY - 1, gapLeft + 9, centerY + 1, UiPalette.arrow());
        guiGraphics.fill(gapLeft + 7, centerY - 3, gapLeft + 9, centerY + 3, UiPalette.arrow());
        guiGraphics.fill(gapLeft + 9, centerY - 2, gapLeft + 11, centerY + 2, UiPalette.arrow());
        guiGraphics.fill(gapLeft + 11, centerY - 1, gapLeft + 13, centerY + 1, UiPalette.arrow());
    }

    private void renderScrollbar(GuiGraphics guiGraphics) {
        int trackX = this.leftPos + this.layout.scrollbarX();
        int trackY = this.topPos + this.layout.scrollbarY();
        int trackWidth = CreativeGridLayout.SCROLLBAR_WIDTH;
        int trackHeight = this.layout.scrollbarHeight();
        guiGraphics.fill(trackX, trackY, trackX + trackWidth, trackY + trackHeight, UiPalette.scrollTrack());

        if (!this.menu.canScroll()) {
            return;
        }

        int visibleRows = this.layout.rows();
        int totalRows = this.menu.calculateRowCount() + visibleRows;
        long now = Util.getMillis();
        this.scrollThumbPos = UiAnimation.smoothTowards(this.scrollThumbPos, this.menu.scrollOffs(), now,
                this.scrollThumbLastFrame, 55F);
        this.scrollThumbLastFrame = now;
        int thumbHeight = Math.max(SCROLL_THUMB_MIN_HEIGHT, trackHeight * visibleRows / totalRows);
        int thumbY = trackY + (int) (this.scrollThumbPos * (float) (trackHeight - thumbHeight));
        guiGraphics.fill(trackX + 1, thumbY, trackX + trackWidth - 1, thumbY + thumbHeight, UiPalette.scrollThumb());
        if (UiPalette.layered()) {
            guiGraphics.fill(trackX + 1, thumbY, trackX + trackWidth - 1, thumbY + 1, UiPalette.layerLight());
            guiGraphics.fill(trackX + 1, thumbY + thumbHeight - 1, trackX + trackWidth - 1, thumbY + thumbHeight, UiPalette.layerDark());
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.lastMouseX = mouseX;
        this.lastMouseY = mouseY;
        // The hover card is timed here because the delay is wall-clock based, not tick based.
        this.searchHelp.update(mouseX, mouseY, this.isOverSearchField(mouseX, mouseY),
                this.searchBar != null && this.searchBar.isFocused(), !this.settingsPanel.isOpen(),
                this.layout, this.leftPos, this.topPos, this.width, this.height, this.font);
        this.purgeForeignWidgets();
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.renderOutgoingRow(guiGraphics);
        // Item stacks write depth at z=150; lift the fades and pulses above them so the page-flip reads clearly.
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0.0F, 0.0F, 300.0F);
        this.renderCommonOverlays(guiGraphics);
        // The outgoing page fades into the panel colour: a veil over the content, lifted above the item stacks.
        if (this.isPageAnimating() && this.pageAnimAlpha < 1F) {
            int veil = UiAnimation.withAlpha(UiPalette.panel(), 1F - this.pageAnimAlpha);
            guiGraphics.fill(contentClipLeft(), contentClipTop(), contentClipRight(), contentClipBottom(), veil);
        }
        guiGraphics.pose().popPose();

        // Vanilla asks for the hovered slot's tooltip from its own render() override, which this screen does not
        // inherit; without this call the item information never appears. The call guards itself: no tooltip while
        // something is carried, and none unless a slot with a stack is hovered.
        //
        // The settings panel is drawn over the grid, so a slot hidden behind it can still be the hovered one. Its
        // tooltip is then submitted here and the panel is painted on top at the same depth, which lets the two blit
        // over one another. Suppressing the item tooltip while the panel is open is also what vanilla does when a
        // dialog covers the slots, and the two tooltips below already take the same guard.
        if (!this.settingsPanel.isOpen() && !this.searchHelp.isVisible()) {
            this.renderTooltip(guiGraphics, mouseX, mouseY);
        }

        // Drawn last so the panel covers the slots, the carried stack and the item tooltip underneath it.
        //
        // Being last is not enough on its own: vanilla draws every item stack at z=150 (GuiGraphics.renderItem)
        // and its count badge at z=200, while RenderType.gui() tests depth with LEQUAL and writes depth. Geometry
        // submitted later at z=0 therefore fails the depth test wherever an item already wrote a nearer depth and
        // silently disappears, which is exactly how the panel used to end up underneath the grid. Lifting the panel
        // to the tooltip layer (z=400, what GuiGraphics uses for its own tooltips) puts it above the slots.
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0.0F, 0.0F, 400.0F);
        this.settingsPanel.render(guiGraphics, this.font, mouseX, mouseY);
        this.searchHelp.render(guiGraphics, this.font, mouseX, mouseY);
        this.contextMenu.render(guiGraphics, this.font, mouseX, mouseY);
        guiGraphics.pose().popPose();

        if (this.hoveredFavorite != null && !this.settingsPanel.isOpen() && !this.contextMenu.isOpen()) {
            Component label = this.hoveredFavorite.commonItems()
                    ? Component.translatable("creativewell.favorites.common")
                    : this.hoveredFavorite.tab().getDisplayName();
            guiGraphics.renderTooltip(this.font, label, mouseX, mouseY);
        }

        if (this.hoveredTab != null && !this.settingsPanel.isOpen()) {
            guiGraphics.renderTooltip(this.font, this.hoveredTab.getDisplayName(), mouseX, mouseY);
        }

        // Vanilla's own label for the destroy slot; the translation key is shared, so no lang entry is needed here.
        if (this.hoveredSlot == this.menu.destroySlot() && !this.settingsPanel.isOpen()) {
            guiGraphics.renderTooltip(this.font, Component.translatable("inventory.binSlot"), mouseX, mouseY);
        }
    }

    /**
     * Drops whatever another mod hung on this screen, Quark's inventory sort button and FTB's sidebar above all: they
     * are laid out for the vanilla inventory and would sit on top of this panel. Some of them are put back after
     * {@code ScreenEvent.Init.Post}, so this runs on every frame rather than once; the screen's own widgets are known
     * by identity from the {@link #ownWidgets} snapshot {@link #init()} took, which is why nothing here matches on a
     * mod id or a widget class name.
     */
    private void purgeForeignWidgets() {
        for (GuiEventListener listener : List.copyOf(this.children())) {
            if (this.ownWidgets.contains(listener)) {
                continue;
            }

            if (this.reportedForeignWidgets.add(listener.getClass().getName())) {
                CreativeWellMod.LOGGER.info("[creativewell] dropping foreign widget {}", listener.getClass().getName());
            }
            this.removeWidget(listener);
        }

        // The second pass is for the ones that never made it into children(): a mod that draws its own button asks
        // the screen for a render-only entry instead, and those are drawn by the super call later in this method.
        for (Renderable renderable : List.copyOf(this.renderables)) {
            if (this.ownRenderables.contains(renderable) || isJeiOverlay(renderable)) {
                continue;
            }

            if (this.reportedForeignWidgets.add(renderable.getClass().getName())) {
                CreativeWellMod.LOGGER.info("[creativewell] dropping foreign renderable {}", renderable.getClass().getName());
            }
            this.renderables.remove(renderable);
        }
    }

    /**
     * JEI hands its ingredient list to the screen the same render-only way, and that list is squeezed next to the
     * panel rather than hidden, so it is the one thing this purge leaves alone.
     */
    private static boolean isJeiOverlay(Renderable renderable) {
        return renderable.getClass().getName().startsWith("mezz.jei.");
    }

    /**
     * The panel rectangle in absolute screen coordinates, handed to JEI as an exclusion area so its ingredient list
     * moves and shrinks instead of being covered by the panel. {@link com.homemine.creativewell.config.CreativeGridConfig.MaxColumnsMode#IGNORE_JEI}
     * asks for the opposite, so nothing is reported then.
     */
    public List<Rect2i> jeiExclusionAreas() {
        if (CreativeGridConfig.ignoresJei()) {
            return List.of();
        }

        return List.of(new Rect2i(this.leftPos, this.topPos, this.imageWidth, this.imageHeight));
    }

    /** The search bar (later stage) owns the top strip, so the vanilla title is not drawn in the panel. */
    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
    }
}
