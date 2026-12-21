package dev.siliconics.client.nas;

import dev.siliconics.Text;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.nas.RecoveryBenchEntity;
import dev.siliconics.nas.RecoveryMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The broken item on the left, the finished one on the right, the materials below. */
final class BenchScreen extends SyncedScreen<RecoveryMenu> {
    private static final int WIDTH = 186;

    BenchScreen(RecoveryMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, WIDTH, 178); }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Diagram.BENCH.draw(g, 38, 23, menu.progress);
        boolean stopped = menu.idle == RecoveryBenchEntity.Idle.MATERIALS || menu.idle == RecoveryBenchEntity.Idle.BLOCKED || menu.idle == RecoveryBenchEntity.Idle.NO_POWER;
        Component line = Text.of("bench." + menu.idle.name().toLowerCase(Locale.ROOT));
        g.textWithWordWrap(font, line, 8, 74, WIDTH - 16, stopped ? Theme.WARN : Theme.DIM, false);
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (menu.needs.isEmpty()) return;
        // A filled slot already has the tooltip of its item.
        boolean emptyMaterial = false;
        for (int i = 0; i < RecoveryBenchEntity.MATERIALS; i++) {
            var slot = menu.slots.get(RecoveryBenchEntity.INPUT + 1 + i);
            if (!slot.hasItem() && over(slot.x - 1, slot.y - 1, 18, 18)) emptyMaterial = true;
        }
        if (!emptyMaterial && !over(72, 23, 28, 29) && !over(8, 74, WIDTH - 16, 9)) return;
        List<Component> lines = new ArrayList<>();
        lines.add(Text.of("bench.needs"));
        lines.addAll(menu.needs);
        tip(g, lines);
    }
}
