package dev.siliconics.client.tank;

import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.tank.TankMenu;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.material.Fluid;

/** The joined tanks as one, with the fluid that is in them. */
final class TankScreen extends SyncedScreen<TankMenu> {
    private static final int TANK_X = 10, TOP = 25, LEFT = 32, WIDE = 138;

    TankScreen(TankMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, 178, 90); }

    private static String buckets(long millibuckets) { return Text.number(millibuckets / 1_000.0); }
    @Override protected void build() {}

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Fluid fluid = menu.fluid == null ? null : Keys.fluid(menu.fluid);
        Diagram.fluid(g, TANK_X, TOP, menu.capacity <= 0 ? 0 : (double) menu.stored / menu.capacity, fluid);
        line(g, menu.fluid == null ? Text.of("tank.empty") : Keys.in(menu.player.registryAccess()).name(menu.fluid), 0, Theme.TEXT);
        line(g, Text.of("tank.stored", buckets(menu.stored)), 13, menu.stored > 0 ? Theme.TEXT : Theme.DIM);
        line(g, Text.of("tank.holds", buckets(menu.capacity)), 24, Theme.DIM);
        line(g, menu.joined > 1 ? Text.of("tank.joined", Text.count(menu.joined)) : Text.of("tank.alone"), 41, Theme.DIM);
    }
    private void line(GuiGraphicsExtractor g, Component text, int down, int colour) { Theme.text(g, font, Theme.fit(font, text, WIDE), LEFT, TOP + down, colour); }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (over(TANK_X, TOP, 12, 54)) tip(g, List.of(Text.of("tank.exact", Text.count(menu.stored), Text.count(menu.capacity))));
    }
}
