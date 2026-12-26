package dev.siliconics.client.automation;

import dev.siliconics.Text;
import dev.siliconics.automation.FilterMenu;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.menu.Layout;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The samples of a list filter, and what it does with them. */
final class ListFilterScreen extends SyncedScreen<FilterMenu> {
    private static final int KIND = 64;

    ListFilterScreen(FilterMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, menu.width(), Layout.height(menu.playerY())); }

    @Override protected void build() {
        int wide = menu.width() - 2 * Layout.MARGIN, rule = wide - KIND - Layout.SPLIT;
        button(Layout.MARGIN, FilterMenu.LIST_RULE_Y, rule, Layout.BUTTON, Component.empty(), () -> menu.send(FilterMenu.DENY)).label(() -> Text.of(menu.filter.deny() ? "plate.deny" : "plate.allow"));
        button(Layout.MARGIN + rule + Layout.SPLIT, FilterMenu.LIST_RULE_Y, KIND, Layout.BUTTON, Text.of("plate.kind_only"), () -> menu.send(FilterMenu.KIND_ONLY))
                .on(() -> menu.filter.kindOnly()).tip(() -> List.of(Text.of("filter.kind_only.tip")));
        FilterScreens.wayBack(menu, () -> tab(0, Text.of("plate.back"), () -> menu.send(FilterMenu.BACK)));
    }

    @Override public List<Drop> drops() { return FilterScreens.drops(menu, window()); }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {}
    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (menu.filter.isEmpty() && over(Layout.MARGIN, Layout.TOP, Layout.NINE, 3 * Layout.SLOT)) tip(g, List.of(Text.of("plate.filter.tip")));
    }
}
