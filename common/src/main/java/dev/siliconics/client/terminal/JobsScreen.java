package dev.siliconics.client.terminal;

import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.menu.Layout;
import dev.siliconics.terminal.JobsMenu;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The job monitor's screen. */
final class JobsScreen extends SyncedScreen<JobsMenu> {
    private static final int WIDTH = 230, ROWS = 4;
    private final Pane pane = new Pane();
    private int scroll;

    JobsScreen(JobsMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, WIDTH, Layout.TOP + JobTable.height(ROWS) + Layout.MARGIN); }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        pane.clear();
        scroll = Math.max(0, Math.min(scroll, menu.jobRows().size() - ROWS));
        JobTable.draw(g, font, pane, menu.jobRows(), scroll, ROWS, Layout.MARGIN, Layout.TOP, imageWidth - 2 * Layout.MARGIN, mouseX, mouseY,
                id -> menu.send(JobsMenu.CANCEL_JOB, buf -> buf.writeVarInt(id)));
    }

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        return event.isLeftMouse() && pane.click(event.x() - leftPos, event.y() - topPos) || super.mouseClicked(event.x(), event.y(), event.button());
    }

    @Override public boolean mouseScrolled(double x, double y, double scrollY) {
        double scrollX = 0;
        scroll = Math.max(0, scroll - (int) Math.signum(scrollY));
        return true;
    }
}
