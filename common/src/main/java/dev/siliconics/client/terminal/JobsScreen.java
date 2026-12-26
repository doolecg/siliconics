package dev.siliconics.client.terminal;

import com.mojang.blaze3d.platform.InputConstants;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.menu.Layout;
import dev.siliconics.terminal.JobsMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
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

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return event.button() == InputConstants.MOUSE_BUTTON_LEFT && pane.click(event.x() - leftPos, event.y() - topPos) || super.mouseClicked(event, doubleClick);
    }

    @Override public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        scroll = Math.max(0, scroll - (int) Math.signum(scrollY));
        return true;
    }
}
