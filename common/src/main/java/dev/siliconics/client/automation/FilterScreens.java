package dev.siliconics.client.automation;

import dev.siliconics.automation.Automation;
import dev.siliconics.automation.Filter;
import dev.siliconics.automation.FilterMenu;
import dev.siliconics.client.ClientReg;
import dev.siliconics.client.ui.SyncedScreen;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The two windows of filters, which share a menu. */
public final class FilterScreens {
    private FilterScreens() {}

    public static void init() { ClientReg.screen(Automation.FILTER_MENU, FilterScreens::open); }

    private static AbstractContainerScreen<FilterMenu> open(FilterMenu menu, Inventory inventory, Component title) {
        return menu.advanced ? new AdvancedFilterScreen(menu, inventory, title) : new ListFilterScreen(menu, inventory, title);
    }

    static void wayBack(FilterMenu menu, Runnable tab) { if (menu.returns) tab.run(); }

    /** The sample slots, or the one example slot, as places to drop something on. */
    static List<SyncedScreen.Drop> drops(FilterMenu menu, Rect2i window) {
        List<SyncedScreen.Drop> out = new ArrayList<>();
        for (int i = 0; i < (menu.advanced ? 1 : Filter.SAMPLES); i++) {
            Slot slot = menu.slots.get(i);
            int at = i;
            out.add(new SyncedScreen.Drop(new Rect2i(window.getX() + slot.x, window.getY() + slot.y, 16, 16), stack -> menu.send(FilterMenu.SAMPLE, buf -> {
                buf.writeVarInt(at);
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, stack.copyWithCount(1));
            })));
        }
        return out;
    }
}
