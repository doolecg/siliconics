package dev.siliconics.client.nas;

import dev.siliconics.Text;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.menu.Layout;
import dev.siliconics.nas.RecoveryBenchEntity;
import dev.siliconics.nas.RecoveryMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.entity.player.InventoryPlayer;

/** The broken item on the left, the finished one on the right, the materials below. */
public final class BenchScreen extends SyncedScreen<RecoveryMenu> {
    private static final int X = 39, STATUS_X = Layout.playerX(RecoveryMenu.WIDTH) - 1;

    BenchScreen(RecoveryMenu menu, InventoryPlayer inventory, Component title) { super(menu, inventory, title, RecoveryMenu.WIDTH, Layout.height(RecoveryMenu.PLAYER_Y)); }

    private Theme.Level level() {
        return switch (menu.idle) {
            case WORKING -> Theme.Level.OK;
            case MATERIALS, BLOCKED -> Theme.Level.WARN;
            case NO_POWER -> Theme.Level.BAD;
            default -> Theme.Level.OFF;
        };
    }
    private Component line() { return Text.of("bench." + menu.idle.name().toLowerCase(Locale.ROOT)); }

    @Override protected void build() { light(Text.of("light.work"), this::level, () -> List.of(line())); }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Diagram.BENCH.draw(g, X, Layout.TOP, menu.progress);
        status(g, STATUS_X, RecoveryMenu.STATUS_Y, Layout.NINE, level(), line(), Theme.colour(level()), menu.progress > 0 ? Component.literal(Text.percent(menu.progress)) : null);
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (menu.needs.isEmpty()) return;
        // A filled slot already has the tooltip of its item.
        boolean emptyMaterial = false;
        for (int i = 0; i < RecoveryBenchEntity.MATERIALS; i++) {
            var slot = menu.inventorySlots.get(RecoveryBenchEntity.INPUT + 1 + i);
            if (!slot.getHasStack() && over(slot.xPos - 1, slot.yPos - 1, 18, 18)) emptyMaterial = true;
        }
        if (!emptyMaterial && !over(X + 33, Layout.TOP + 2, 28, 28) && !over(STATUS_X, RecoveryMenu.STATUS_Y, Layout.NINE, Layout.STATUS)) return;
        List<Component> lines = new ArrayList<>();
        lines.add(Text.of("bench.needs"));
        lines.addAll(menu.needs);
        tip(g, lines);
    }
}
