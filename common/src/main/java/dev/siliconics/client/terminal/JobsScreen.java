package dev.siliconics.client.terminal;

import com.mojang.blaze3d.platform.InputConstants;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.terminal.JobsMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The job monitor's screen. */
final class JobsScreen extends SyncedScreen<JobsMenu> {
    private final Pane pane = new Pane();
    private int scroll;

    JobsScreen(JobsMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, 230, 186); }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        pane.clear();
        int height = imageHeight - 28;
        scroll = Math.max(0, Math.min(scroll, menu.jobRows().size() - height / JobTable.ROW));
        JobTable.draw(g, font, pane, menu.jobRows(), scroll, 8, 22, imageWidth - 16, height, mouseX, mouseY,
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
