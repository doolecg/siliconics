package dev.siliconics.client.making;

import dev.siliconics.Text;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.making.GeneratorMenu;
import dev.siliconics.menu.Layout;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Fire under a boiler, steam to a turbine, and current to the store. The flame sinks as the piece burns. */
final class GeneratorScreen extends SyncedScreen<GeneratorMenu> {
    private static final int X = GeneratorMenu.X, TOP = Layout.TOP, FLAME_X = X + 9, FLAME_Y = TOP + 19, FLAME = 14, TANK_X = X + 122;

    GeneratorScreen(GeneratorMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, 176, Layout.height(GeneratorMenu.PLAYER_Y)); }

    @Override protected void build() {
        light(Text.of("light.power"), () -> menu.flame > 0 && menu.stored < menu.capacity ? Theme.Level.OK : Theme.Level.OFF, () -> List.of(energy()));
    }

    private Component energy() { return Text.of("machine.energy", Text.count(menu.stored), Text.count(menu.capacity)); }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Diagram.flame(g, FLAME_X, FLAME_Y, menu.flame);
        // A full store stops the turbine, so nothing moves.
        Diagram.GENERATOR.draw(g, X, TOP, menu.flame > 0 && menu.stored < menu.capacity ? 1 : 0);
        Diagram.TANK.draw(g, TANK_X, TOP, menu.capacity <= 0 ? 0 : (double) menu.stored / menu.capacity);
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (over(FLAME_X, FLAME_Y, FLAME, FLAME) && menu.flame > 0) tip(g, List.of(Component.literal(Text.percent(menu.flame))));
        if (over(TANK_X, TOP, 12, Layout.GAUGE)) tip(g, List.of(energy()));
        if (!menu.getSlot(0).hasItem() && over(GeneratorMenu.SLOT_X, GeneratorMenu.SLOT_Y, 16, 16)) tip(g, List.of(Text.of("slot.fuel")));
    }
}
