package dev.siliconics.client.making;

import dev.siliconics.Text;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.making.GeneratorMenu;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Fire under a boiler, steam to a turbine, and current to the store. The flame sinks as the piece burns. */
final class GeneratorScreen extends SyncedScreen<GeneratorMenu> {
    private static final int FLAME_X = 37, FLAME_Y = 41, FLAME_W = 14, FLAME_H = 14, TANK_X = 150, TOP = 22;

    GeneratorScreen(GeneratorMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, 176, 166); }

    @Override protected void build() {
        light(Text.of("light.power"), () -> menu.flame > 0 && menu.stored < menu.capacity ? Theme.Level.OK : Theme.Level.OFF, () -> List.of(energy()));
    }

    private Component energy() { return Text.of("machine.energy", Text.count(menu.stored), Text.count(menu.capacity)); }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Theme.draw(g, "flame_empty", FLAME_X, FLAME_Y);
        int height = (int) Math.ceil(menu.flame * FLAME_H), bottom = FLAME_Y + FLAME_H;
        if (height > 0) {
            g.enableScissor(FLAME_X, bottom - height, FLAME_X + FLAME_W, bottom);
            Theme.draw(g, "flame_full", FLAME_X, FLAME_Y);
            g.disableScissor();
        }
        // Steam takes two seconds to go round. A full store stops the turbine, so nothing moves.
        boolean turning = menu.flame > 0 && menu.stored < menu.capacity;
        Diagram.GENERATOR.draw(g, 28, TOP, turning ? (minecraft.gui.hud.getGuiTicks() % 40 + 1) / 40.0 : 0);
        if (turning) Diagram.rotor(g, 28, TOP, minecraft.gui.hud.getGuiTicks());
        Diagram.TANK.draw(g, TANK_X, TOP, menu.capacity <= 0 ? 0 : (double) menu.stored / menu.capacity);
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (over(FLAME_X, FLAME_Y, FLAME_W, FLAME_H) && menu.flame > 0) tip(g, List.of(Component.literal(Text.percent(menu.flame))));
        if (over(TANK_X, TOP, 12, 54)) tip(g, List.of(energy()));
        if (!menu.getSlot(0).hasItem() && over(GeneratorMenu.SLOT_X, GeneratorMenu.SLOT_Y, 16, 16)) tip(g, List.of(Text.of("slot.fuel")));
    }
}
