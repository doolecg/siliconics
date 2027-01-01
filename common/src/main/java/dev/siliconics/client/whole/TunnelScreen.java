package dev.siliconics.client.whole;

import com.mojang.blaze3d.platform.InputConstants;
import dev.siliconics.Text;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.TextField;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.menu.Layout;
import dev.siliconics.whole.TunnelEnd.Status;
import dev.siliconics.whole.TunnelMenu;
import java.util.ArrayList;
import java.util.List;
import dev.siliconics.mc.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** One end of a tunnel. A Broadcaster lists its Receivers, and the chosen one is where players come out. The wheel moves through a long list. */
final class TunnelScreen extends SyncedScreen<TunnelMenu> {
    private static final int WIDTH = 200, LEFT = Layout.MARGIN, WIDE = WIDTH - 2 * LEFT, DONE = 38, NAME_X = 36, NAME_Y = Layout.TOP, STATUS_Y = NAME_Y + Layout.BUTTON + Layout.GAP,
            BODY_Y = STATUS_Y + Layout.STATUS + Layout.GAP, ROWS = 5, ROW = Layout.BUTTON + Layout.SPLIT, LIST_Y = BODY_Y + Layout.LINE, LED = 10, FOOT_Y = LIST_Y + ROWS * ROW - Layout.SPLIT + Layout.GAP;

    private TextField name;
    private String sent = "";
    private int top;

    TunnelScreen(TunnelMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, WIDTH, FOOT_Y + Layout.LINE + Layout.MARGIN); }

    @Override protected boolean quantum() { return true; }
    @Override protected Component heading() { return menu.name.isEmpty() ? title : Component.literal(menu.name); }

    @Override protected void build() {
        String typed = name == null ? menu.name : name.getValue();
        name = field(NAME_X, NAME_Y, LEFT + WIDE - DONE - Layout.GAP - NAME_X, Text.of("dish.name"));
        name.setMaxLength(TunnelMenu.NAME_LENGTH);
        name.setValue(typed);
        button(LEFT + WIDE - DONE, NAME_Y, DONE, Layout.BUTTON, Component.translatable("gui.done"), () -> {
            sent = name.getValue();
            menu.send(TunnelMenu.RENAME, buf -> buf.writeUtf(sent, TunnelMenu.NAME_LENGTH));
        });
        for (int i = 0; i < ROWS; i++) {
            int slot = i, y = LIST_Y + i * ROW;
            button(LEFT + LED, y, WIDE - LED - Layout.BUTTON - Layout.SPLIT, Layout.BUTTON, Component.empty(), () -> {
                TunnelMenu.Row row = row(slot);
                if (row != null && !menu.receiver) menu.send(TunnelMenu.EXIT, buf -> buf.writeVarLong(row.id()));
            }).shown(() -> row(slot) != null).label(() -> row(slot) == null ? Component.empty() : called(row(slot)))
              .on(() -> row(slot) != null && !menu.receiver && row(slot).id() == menu.exit).tip(() -> row(slot) == null ? List.of() : about(row(slot)));
            button(LEFT + WIDE - Layout.BUTTON, y, Layout.BUTTON, Layout.BUTTON, Component.literal("x"), () -> {
                TunnelMenu.Row row = row(slot);
                if (row != null) menu.send(TunnelMenu.PART, buf -> buf.writeVarLong(row.id()));
            }).danger().shown(() -> row(slot) != null).tip(() -> List.of(Text.of("tunnel.part")));
        }
        light(Text.of("light.link"), () -> level(menu.status), () -> List.of(menu.status.text(), needs()));
    }

    private TunnelMenu.Row row(int slot) {
        top = Math.max(0, Math.min(top, menu.rows.size() - ROWS));
        return top + slot < menu.rows.size() ? menu.rows.get(top + slot) : null;
    }
    private static Theme.Level level(Status s) { return s == Status.OPEN ? Theme.Level.OK : s == Status.UNLINKED ? Theme.Level.OFF : Theme.Level.WARN; }
    private Component called(TunnelMenu.Row row) {
        return row.name().isEmpty() ? Text.of(menu.receiver ? "tunnel.unnamed.broadcaster" : "tunnel.unnamed.receiver", row.pos().getX(), row.pos().getY(), row.pos().getZ()) : Component.literal(row.name());
    }
    private List<Component> about(TunnelMenu.Row row) {
        List<Component> out = new ArrayList<>(List.of(row.status().text(), Text.of("tunnel.place", dimension(row), row.pos().getX(), row.pos().getY(), row.pos().getZ())));
        if (!menu.receiver) out.add(Text.of(row.id() == menu.exit ? "tunnel.exit.this" : "tunnel.exit.choose"));
        return out;
    }
    /** The name of a dimension, or its id where no pack names it. */
    private static Component dimension(TunnelMenu.Row row) { return Component.translatableWithFallback(row.dimension().toLanguageKey("dimension"), row.dimension().toString()); }
    private Component needs() { return Text.of("tunnel.needs", menu.qubits, menu.fe); }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        // The name arrives after the screen opens. It is filled in until the player starts typing.
        if (!name.isFocused() && !menu.name.equals(sent)) { sent = menu.name; name.setValue(menu.name); }
        Theme.text(g, font, Text.of("dish.name"), Layout.WORDS, NAME_Y + 3, Theme.DIM);
        status(g, LEFT, STATUS_Y, WIDE, level(menu.status), menu.status.text(), menu.status == Status.OPEN ? Theme.OK : Theme.WARN, null);
        if (menu.rows.isEmpty()) words(g, Layout.WORDS, BODY_Y, WIDE - 2, 4, Text.of(menu.receiver ? "tunnel.how.receiver" : "tunnel.how.broadcaster"), Theme.DIM);
        else Theme.text(g, font, Text.of(menu.receiver ? "tunnel.leads_back" : "tunnel.leads_to"), Layout.WORDS, BODY_Y, Theme.DIM);
        for (int i = 0; i < ROWS; i++) if (row(i) != null) Theme.led(g, level(row(i).status()), LEFT + 1, LIST_Y + i * ROW + 4);
        Theme.text(g, font, Theme.fit(font, needs(), WIDE), Layout.WORDS, FOOT_Y, Theme.DIM);
    }

    @Override public boolean mouseScrolled(double x, double y, double vertical) {
        double horizontal = 0;
        if (vertical == 0) return super.mouseScrolled(x, y, vertical);
        top -= (int) Math.signum(vertical);
        return true;
    }
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        // Otherwise the inventory key would close the screen while a name is typed.
        return name.canConsumeInput() && key != InputConstants.KEY_ESCAPE ? name.keyPressed(key, scan, modifiers) || true : super.keyPressed(key, scan, modifiers);
    }
}
