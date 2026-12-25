package dev.siliconics.client.automation;

import dev.siliconics.automation.Automation;
import dev.siliconics.automation.FilterMenu;
import dev.siliconics.client.ClientReg;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The two windows of filters, which share a menu. */
public final class FilterScreens {
    private FilterScreens() {}

    public static void init() { ClientReg.screen(Automation.FILTER_MENU, FilterScreens::open); }

    private static AbstractContainerScreen<FilterMenu> open(FilterMenu menu, Inventory inventory, Component title) {
        return menu.advanced ? new AdvancedFilterScreen(menu, inventory, title) : new ListFilterScreen(menu, inventory, title);
    }

    static void wayBack(FilterMenu menu, Runnable tab) { if (menu.returns) tab.run(); }
}
