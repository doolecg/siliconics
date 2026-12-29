package dev.siliconics.client.quantum;

import dev.siliconics.Text;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.Menus;
import dev.siliconics.mc.Stacks;
import dev.siliconics.menu.Layout;
import dev.siliconics.quantum.MatterMachine;
import dev.siliconics.quantum.MatterMenu;
import dev.siliconics.quantum.Quantum;
import java.util.List;
import java.util.Locale;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/** The condenser, the scanner and the replicator: slots, a drawing of the work and a line that says how it goes. */
final class MatterScreen extends SyncedScreen<MatterMenu> {
    private static final int LEFT = Layout.MARGIN, GIVE = 42, FAINT = 0xB4171619;

    private record Hint(Component words, ItemStack shown) {}
    /** For the slots of the machine in their order, but not the last, which is for results. */
    private final List<Hint> hints;

    MatterScreen(MatterMenu menu, InventoryPlayer inventory, Component title) {
        super(menu, inventory, title, MatterMenu.WIDTH, Layout.height(MatterMenu.PLAYER_Y));
        ItemStack chip = Stacks.of(Quantum.SCAN_CHIP.get());
        hints = condenser() ? List.of(new Hint(Text.of("matter.slot.junk"), ItemStack.EMPTY))
                : replicator() ? List.of(new Hint(Text.of("matter.slot.chip"), chip), new Hint(Text.of("matter.slot.pellets"), Stacks.of(Quantum.PELLET.get())))
                : List.of(new Hint(Text.of("matter.slot.item"), ItemStack.EMPTY), new Hint(Text.of("matter.slot.blank"), chip));
    }

    @Override protected boolean quantum() { return true; }
    private boolean condenser() { return Menus.getType(menu) == Quantum.CONDENSER_MENU.get(); }
    private boolean replicator() { return Menus.getType(menu) == Quantum.REPLICATOR_MENU.get(); }

    private Theme.Level level() {
        return switch (menu.status) {
            case WORKING -> Theme.Level.QUANTUM;
            case IDLE -> Theme.Level.OFF;
            case REFUSED, NO_POWER -> Theme.Level.BAD;
            default -> Theme.Level.WARN;
        };
    }
    private Component line() {
        if (menu.status == MatterMachine.Status.WORKING) return Text.of(condenser() ? "matter.condensing" : replicator() ? "matter.replicating" : "matter.scanning");
        if (menu.status == MatterMachine.Status.IDLE) return Text.of(condenser() ? "matter.wants.items" : "matter.wants.item");
        if (menu.status == MatterMachine.Status.NO_CHIP && !replicator()) return Text.of("matter.wants.blank");
        return Text.of("matter.status." + menu.status.name().toLowerCase(Locale.ROOT));
    }
    private List<Component> figures() {
        return menu.needed <= 0 ? List.of(line()) : List.of(line(), Text.of(replicator() ? "matter.pellets" : "matter.items", Text.count(menu.held), Text.count(menu.needed)));
    }
    private int wide() { return menu.keeps ? Layout.NINE - Layout.GAP - GIVE : Layout.NINE; }

    @Override protected void build() {
        light(Text.of("light.work"), this::level, this::figures);
        sides(0, condenser() ? "matter_condenser_front" : replicator() ? "replicator_front" : "scanner_front");
        if (menu.keeps) button(LEFT + Layout.NINE - GIVE, MatterMenu.STATUS_Y, GIVE, Layout.STATUS, Text.of("matter.eject"), () -> menu.send(MatterMenu.EJECT)).usable(() -> menu.held > 0);
    }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (condenser()) Diagram.CONDENSER.draw(g, 43, Layout.TOP, menu.progress);
        else (replicator() ? Diagram.REPLICATOR : Diagram.SCANNER).draw(g, 61, Layout.TOP, menu.progress);
        status(g, LEFT, MatterMenu.STATUS_Y, wide(), level(), line(), menu.status == MatterMachine.Status.WORKING ? Theme.OK : Theme.colour(level()),
                menu.needed > 0 ? Component.literal(Text.brief(menu.held) + "/" + Text.brief(menu.needed)) : null);
    }

    /** What an empty slot is for: its words, and a faint picture if only one kind of thing goes in. */
    private void hint(GuiGraphicsExtractor g, Slot slot, Hint hint) {
        if (!hint.shown.isEmpty()) {
            g.fakeItem(hint.shown, slot.xPos, slot.yPos);
            g.fill(slot.xPos, slot.yPos, slot.xPos + 16, slot.yPos + 16, FAINT);
        }
        if (over(slot.xPos, slot.yPos, 16, 16) && Menus.getCarried(menu).isEmpty()) tip(g, List.of(hint.words));
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        for (int i = 0; i < hints.size(); i++) if (!menu.inventorySlots.get(i).getHasStack()) hint(g, menu.inventorySlots.get(i), hints.get(i));
        if (over(LEFT, MatterMenu.STATUS_Y, wide(), Layout.STATUS)) tip(g, figures());
    }
}
