package com.homemine.creativewell.client;

import javax.annotation.Nullable;
import net.minecraft.world.item.CreativeModeTab;

/** One entry of the right-hand favourites bar: either the built-in common items page or a favourited tab. */
record SidebarEntry(boolean commonItems, @Nullable CreativeModeTab tab) {
    static SidebarEntry common() {
        return new SidebarEntry(true, null);
    }

    static SidebarEntry category(CreativeModeTab tab) {
        return new SidebarEntry(false, tab);
    }
}
