package dev.siliconics.client.pocket;

import dev.siliconics.Text;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.pocket.PortMenu;
import dev.siliconics.pocket.PortMode;
import dev.siliconics.pocket.WorldSocket;
import java.util.ArrayList;
import java.util.List;
import dev.siliconics.mc.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import dev.siliconics.mc.MouseButtonEvent;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jspecify.annotations.Nullable;

/** The name of a world port at the top, then what it does, the things it keeps to and those it holds. */
final class PortScreen extends SyncedScreen<PortMenu> {
    private static final int WIDTH = 192, LEFT = 15, MODE_W = 54, SIDE_W = 100, SAMPLE_Y = 101, HELD_Y = 133;
    /** Ticks until a changed name is sent. Every change builds the network again, so not for each key. */
    private static final int PAUSE = 12;

    private EditBox name;
    private int naming;

    PortScreen(PortMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, WIDTH, PortMenu.PLAYER_Y + 84); }

    private boolean moves() { return menu.mode != PortMode.CABLES; }

    @Override protected void build() {
        light(Text.of("light.link"), () -> menu.running ? Theme.Level.OK : menu.connected ? Theme.Level.WARN : Theme.Level.BAD,
                () -> List.of(Text.of(menu.running ? "overlay.socket.joined" : menu.connected ? "overlay.socket.cable" : "overlay.socket.apart")));
        name = new EditBox(font, leftPos + 46, topPos + 25, PortMenu.CARD_X - 51, 14, Text.of("plate.host"));
        name.setMaxLength(PortMenu.NAME_LENGTH);
        name.setHint(Text.of("port.name.hint"));
        name.setValue(menu.name);
        name.setResponder(to -> naming = PAUSE);
        addRenderableWidget(name);
        naming = 0;
        for (PortMode mode : PortMode.values()) {
            button(LEFT + mode.ordinal() * MODE_W, 43, MODE_W, 16, Text.of("port.mode." + mode.getSerializedName()), () -> menu.send(PortMenu.MODE, buf -> buf.writeEnum(mode))).on(() -> menu.mode == mode);
        }
        button(WIDTH - LEFT - SIDE_W, SAMPLE_Y - 16, SIDE_W, 14, Component.empty(), () -> menu.send(PortMenu.FACE, buf -> buf.writeNullable(next(), Direction.STREAM_CODEC)))
                .label(() -> Text.of("port.side", Text.of("plate.side." + (menu.face == null ? "own" : menu.face.getName()))))
                .tip(() -> List.of(Text.of("port.side.tip"), Text.of("port.side.tip.more")));
    }

    /** The sides in the order a click goes through them, starting with the one the port lies on. */
    private @Nullable Direction next() {
        int at = menu.face == null ? 0 : menu.face.ordinal() + 1;
        return at == Direction.values().length ? null : Direction.values()[at];
    }
    private void name() {
        naming = 0;
        menu.send(PortMenu.NAME, buf -> buf.writeUtf(name.getValue(), PortMenu.NAME_LENGTH));
    }
    @Override public void onClose() {
        if (naming > 0) name();
        super.onClose();
    }
    @Override protected void containerTick() {
        super.containerTick();
        if (naming > 0) { if (--naming == 0) name(); }
        else if (!name.isFocused() && !name.getValue().equals(menu.name)) {
            name.setValue(menu.name);
            naming = 0;
        }
    }

    private Component about() {
        return switch (menu.mode) {
            case CABLES -> Text.of("port.cables.about");
            case INPUT -> Text.of(menu.samples.isEmpty() ? "port.input.empty" : "port.input.about");
            case OUTPUT -> Text.of(menu.samples.isEmpty() ? "port.output.empty" : "port.output.about");
        };
    }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Theme.text(g, font, Text.of("port.name"), LEFT, 28, Theme.DIM);
        var lines = font.split(about(), WIDTH - 2 * LEFT);
        for (int i = 0; i < Math.min(2, lines.size()); i++) g.text(font, lines.get(i), LEFT, 63 + i * 10, Theme.TEXT, false);
        if (!moves()) return;
        Theme.text(g, font, Text.of(menu.mode == PortMode.INPUT ? "port.takes" : "port.only"), LEFT, SAMPLE_Y - 11, Theme.DIM);
        if (menu.recipes > 0) Theme.textRight(g, font, Text.of("port.recipes", menu.recipes), WIDTH - LEFT, HELD_Y - 11, Theme.OK);
        Theme.text(g, font, Text.of("port.holds"), LEFT, HELD_Y - 11, Theme.DIM);
        for (int i = 0; i < WorldSocket.SAMPLES; i++) {
            int x = LEFT + i * 18;
            Theme.slot(g, x, SAMPLE_Y);
            if (i < menu.samples.size()) g.item(menu.samples.get(i), x + 1, SAMPLE_Y + 1);
            Theme.slot(g, x, HELD_Y);
            if (i < menu.held.size()) g.item(menu.held.get(i).shown(), x + 1, HELD_Y + 1);
        }
    }

    private int at(int y) {
        for (int i = 0; moves() && i < WorldSocket.SAMPLES; i++) if (over(LEFT + i * 18, y, 18, 18)) return i;
        return -1;
    }
    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        // With a card in it the slot has the tooltip of the card.
        if (!menu.card() && over(PortMenu.CARD_X - 1, PortMenu.CARD_Y - 1, 18, 18)) tip(g, List.of(Text.of("port.card"), Text.of("port.card.tip")));
        if (!moves()) return;
        for (int i = 0; i < menu.held.size(); i++) {
            PortMenu.Held h = menu.held.get(i);
            Theme.slotCount(g, font, h.fluid() ? Text.brief(h.amount()) : Long.toString(h.amount()), LEFT + i * 18, HELD_Y, 0xFFFFFFFF);
        }
        int sample = at(SAMPLE_Y), held = at(HELD_Y);
        if (sample >= 0) tip(g, sample < menu.samples.size() ? List.of(menu.samples.get(sample).getHoverName()) : List.of(Text.of("plate.filter.tip")));
        if (held >= 0 && held < menu.held.size()) {
            PortMenu.Held h = menu.held.get(held);
            List<Component> lines = new ArrayList<>(List.of(h.shown().getHoverName()));
            lines.add(h.fluid() ? Text.of("plate.amount.fluid", Text.number(h.amount())) : Text.of("plate.amount.items", Text.number(h.amount())));
            tip(g, lines);
        }
    }

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        int sample = at(SAMPLE_Y);
        if (sample < 0) return super.mouseClicked(event.x(), event.y(), event.button());
        menu.send(PortMenu.SAMPLE, buf -> buf.writeVarInt(sample));
        return true;
    }
}
