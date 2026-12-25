package dev.siliconics.client.security;

import com.mojang.blaze3d.platform.InputConstants;
import dev.siliconics.Text;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.core.security.Hack;
import dev.siliconics.menu.Layout;
import dev.siliconics.security.HackMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** How far the break-in has got, the three things to do with it, and what the network holds. */
final class HackScreen extends SyncedScreen<HackMenu> {
    private static final int WIDTH = 186, LEFT = Layout.playerX(WIDTH) - 1, WIDE = Layout.NINE, COLUMNS = 9, STATUS_Y = Layout.TOP + Layout.BUTTON + Layout.GAP, TOP = STATUS_Y + Layout.STATUS + Layout.GAP,
            PAGE_Y = TOP + HackMenu.PAGE_SIZE / COLUMNS * Layout.SLOT + Layout.GAP;

    HackScreen(HackMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, WIDTH, PAGE_Y + Layout.BUTTON + Layout.MARGIN); }

    @Override protected void build() {
        goal(0, "hack.look", Hack.Goal.VIEW);
        goal(1, "hack.take", Hack.Goal.TAKE);
        goal(2, "hack.slow", Hack.Goal.SLOW);
        button(LEFT, PAGE_Y, Layout.BUTTON, Layout.BUTTON, Component.literal("<"), () -> turn(-1)).shown(() -> menu.pages > 1).usable(() -> menu.page > 0);
        button(LEFT + WIDE - Layout.BUTTON, PAGE_Y, Layout.BUTTON, Layout.BUTTON, Component.literal(">"), () -> turn(1)).shown(() -> menu.pages > 1).usable(() -> menu.page < menu.pages - 1);
    }

    private void goal(int at, String key, Hack.Goal goal) {
        button(LEFT + Layout.part(at, 3, WIDE), Layout.TOP, Layout.partWidth(at, 3, WIDE), Layout.BUTTON, Text.of(key), () -> menu.send(HackMenu.GOAL, buf -> buf.writeByte(goal.ordinal())))
                .usable(() -> menu.phase == Hack.Phase.ACTIVE && menu.goal != Hack.Goal.SLOW && (goal != Hack.Goal.SLOW || menu.slowSeconds == 0))
                .on(() -> menu.phase == Hack.Phase.ACTIVE && menu.goal == goal)
                .tip(() -> goal == Hack.Goal.SLOW && menu.slowSeconds > 0 ? List.of(Text.of("hack.slow_wait", menu.slowSeconds)) : List.of());
    }

    private void turn(int by) { menu.send(HackMenu.PAGE, buf -> buf.writeVarInt(menu.page + by)); }

    private Component status() {
        return switch (menu.phase) {
            case CONNECTING -> Text.of("hack.connecting", menu.connectSeconds);
            case ENDED -> Text.of("hack.ended");
            case ACTIVE -> switch (menu.goal) {
                case VIEW -> Text.of("hack.connected");
                case TAKE -> menu.takeSeconds > 0 ? Text.of("hack.take_wait", menu.takeSeconds) : Text.of("hack.take_ready");
                case SLOW -> Text.of("hack.slowing");
            };
        };
    }

    private Theme.Level level() { return menu.phase == Hack.Phase.CONNECTING ? Theme.Level.WARN : menu.phase == Hack.Phase.ENDED ? Theme.Level.BAD : Theme.Level.OK; }

    private boolean listed() { return menu.phase == Hack.Phase.ACTIVE && menu.goal != Hack.Goal.SLOW; }

    /** The entry under the pointer, or -1. */
    private int pointed() {
        for (int i = 0; listed() && i < menu.entries.size(); i++) if (over(LEFT + i % COLUMNS * 18, TOP + i / COLUMNS * 18, 18, 18)) return i;
        return -1;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int at = pointed();
        if (at >= 0 && event.button() == InputConstants.MOUSE_BUTTON_LEFT && menu.goal == Hack.Goal.TAKE) {
            int hash = menu.entries.get(at).hash();
            menu.send(HackMenu.TAKE, buf -> { buf.writeVarInt(at); buf.writeInt(hash); });
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        status(g, LEFT, STATUS_Y, WIDE, level(), status(), menu.phase == Hack.Phase.ENDED ? Theme.BAD : Theme.TEXT, null);
        for (int i = 0; i < HackMenu.PAGE_SIZE; i++) Theme.slot(g, LEFT + i % COLUMNS * 18, TOP + i / COLUMNS * 18);
        if (!listed()) return;
        for (int i = 0; i < menu.entries.size(); i++) {
            HackMenu.Entry e = menu.entries.get(i);
            int x = LEFT + i % COLUMNS * 18 + 1, y = TOP + i / COLUMNS * 18 + 1;
            // A fluid has no item to show, so its slot carries only the amount.
            if (!e.icon().isEmpty()) g.item(e.icon(), x, y);
            Theme.slotCount(g, font, Text.brief(e.amount()), x - 1, y - 1, Theme.TEXT);
        }
        if (menu.pages > 1) g.centeredText(font, Text.of("hack.page", menu.page + 1, menu.pages), imageWidth / 2, PAGE_Y + 3, Theme.TEXT);
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int at = pointed();
        if (at < 0) return;
        HackMenu.Entry e = menu.entries.get(at);
        List<Component> lines = new ArrayList<>();
        lines.add(e.name());
        lines.add(Text.of("hack.stored", Text.count(e.amount())));
        tip(g, lines);
    }
}
