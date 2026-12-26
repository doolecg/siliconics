package dev.siliconics.client.tank;

import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.menu.Layout;
import dev.siliconics.tank.TankMenu;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.material.Fluid;

/** The joined tanks as one, with the fluid that is in them. */
final class TankScreen extends SyncedScreen<TankMenu> {
    private static final int WIDTH = 176, TANK_X = Layout.MARGIN, TOP = Layout.TOP, LEFT = TANK_X + 12 + 2 * Layout.GAP, WIDE = WIDTH - Layout.MARGIN - LEFT;

    TankScreen(TankMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, WIDTH, TOP + Layout.GAUGE + Layout.MARGIN); }

    private static String buckets(long millibuckets) { return Text.number(millibuckets / 1_000.0); }
    private double share() { return menu.capacity <= 0 ? 0 : (double) menu.stored / menu.capacity; }
    private Component exact() { return Text.of("tank.exact", Text.count(menu.stored), Text.count(menu.capacity)); }

    @Override protected void build() { light(Text.of("light.fluid"), () -> menu.stored > 0 ? Theme.Level.LINK : Theme.Level.OFF, () -> List.of(exact())); }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Fluid fluid = menu.fluid == null ? null : Keys.fluid(menu.fluid);
        Diagram.fluid(g, TANK_X, TOP, share(), fluid);
        line(g, menu.fluid == null ? Text.of("tank.empty") : Keys.in(menu.player.registryAccess()).name(menu.fluid), 0, menu.fluid == null ? Theme.DIM : Theme.LINK);
        line(g, Text.of("tank.stored", buckets(menu.stored)), 1, menu.stored > 0 ? Theme.TEXT : Theme.DIM);
        line(g, Text.of("tank.holds", buckets(menu.capacity)), 2, Theme.DIM);
        line(g, menu.joined > 1 ? Text.of("tank.joined", Text.count(menu.joined)) : Text.of("tank.alone"), 3, Theme.DIM);
        Theme.meter(g, share(), Theme.Level.LINK, LEFT, TOP + Layout.GAUGE - 8, WIDE);
    }
    private void line(GuiGraphicsExtractor g, Component text, int row, int colour) { Theme.text(g, font, Theme.fit(font, text, WIDE), LEFT, TOP + 1 + row * Layout.LINE, colour); }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (over(TANK_X, TOP, 12, Layout.GAUGE)) tip(g, List.of(exact()));
    }
}
