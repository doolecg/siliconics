package dev.siliconics.client;

import dev.siliconics.Text;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.client.ui.UiButton;
import dev.siliconics.computer.PcMenu;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** A window of a computer: the switches on the side of its case, which turn it on and go from the desktop to the hardware and back, and its lights. */
abstract class PcScreen<M extends PcMenu> extends SyncedScreen<M> {
    /** Two housings bolted to the left edge of the window, with two switches in each. */
    private static final int CASE_X = -29, CASE_Y = 17, CASE_STEP = 60, KEY_X = 5, KEY_Y = 4, KEY_STEP = 26;
    /** The rows of tabs beside the housings. The tab back to a rack comes below them. */
    private static final int ROWS = 5;
    private final boolean desktop;

    PcScreen(M menu, Inventory inventory, Component title, int width, int height, boolean desktop) {
        super(menu, inventory, title, width, height);
        this.desktop = desktop;
    }

    @Override protected Component heading() { return Component.literal(menu.name); }

    /** Called before the computer shows its other window. */
    protected void leaving() {}

    @Override protected void build() {
        key(0, "computer.power", () -> menu.send(PcMenu.POWER)).key(() -> menu.switched ? "pc_power_on" : "pc_power");
        key(1, "computer.reset", () -> menu.send(PcMenu.RESET)).key(() -> "pc_reset" + (menu.running ? "_on" : "")).usable(() -> menu.running);
        key(2, "computer.desktop", () -> turn(true)).key(() -> desktop ? "pc_desktop_on" : "pc_desktop").on(() -> desktop);
        key(3, "computer.hardware", () -> turn(false)).key(() -> desktop ? "pc_hardware" : "pc_hardware_on").on(() -> !desktop);
        leaveRows(ROWS);
        light(Text.of("light.power"), this::power, () -> List.of(Text.of("computer.watts", Text.number(menu.watts), Text.number(menu.wants))));
        light(Text.of("light.heat"), this::heat, () -> List.of(Text.of("computer.celsius", Text.number(menu.celsius))));
        light(Text.of("light.cpu"), () -> level(menu.operations, menu.operationsNeeded), () -> List.of(Text.of("computer.operations", Text.number(menu.operationsNeeded), Text.number(menu.operations))));
        light(Text.of("light.ram"), () -> level(menu.ramMb, menu.ramNeeded), () -> List.of(Text.of("computer.memory", Text.size(menu.ramNeeded * 1_000), Text.size(menu.ramMb * 1_000))));
    }
    private UiButton key(int row, String words, Runnable press) {
        return button(CASE_X + KEY_X, CASE_Y + KEY_Y + row / 2 * CASE_STEP + row % 2 * KEY_STEP, Theme.width("key"), Theme.height("key"), Text.of(words), press).tip(() -> List.of(Text.of(words)));
    }
    private void turn(boolean to) {
        if (to == desktop) return;
        leaving();
        menu.send(PcMenu.TURN);
    }

    protected final Theme.Level power() { return !menu.running ? menu.switched ? Theme.Level.BAD : Theme.Level.OFF : menu.watts < menu.wants * 0.99 ? Theme.Level.WARN : Theme.Level.OK; }
    protected final Theme.Level heat() { return !menu.running ? Theme.Level.OFF : menu.celsius >= menu.throttleFrom ? Theme.Level.BAD : menu.celsius >= menu.throttleFrom - 15 ? Theme.Level.WARN : Theme.Level.OK; }
    protected final Theme.Level level(double have, double need) { return !menu.running ? Theme.Level.OFF : need > have ? Theme.Level.BAD : need > have * 0.8 ? Theme.Level.WARN : Theme.Level.OK; }
    /** Why the computer does not run, or null if it does or was switched off by hand. */
    protected final Component wrong() {
        return !menu.pulled.isEmpty() ? Text.of("computer.pulled." + menu.pulled) : !menu.problem.isEmpty() ? Component.translatable(menu.problem) : menu.switched && !menu.running ? Text.of("computer.no_power") : null;
    }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        for (int i = 0; i < 2; i++) Theme.draw(g, "pc_housing", CASE_X, CASE_Y + i * CASE_STEP);
    }
    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        // The lamp in the corner of the power switch
        if (menu.switched) Theme.draw(g, menu.running ? "pip_on" : "pip_fault", CASE_X + KEY_X + 16, CASE_Y + KEY_Y + 2);
    }

    @Override public List<Rect2i> covered() {
        List<Rect2i> out = super.covered();
        for (int i = 0; i < 2; i++) out.add(new Rect2i(leftPos + CASE_X, topPos + CASE_Y + i * CASE_STEP, Theme.width("pc_housing"), Theme.height("pc_housing")));
        return out;
    }
}
