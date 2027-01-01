package dev.siliconics.client.pocket;

import dev.siliconics.mc.GameCodecs;
import dev.siliconics.Keys;
import dev.siliconics.client.ui.FluidPicture;
import dev.siliconics.Text;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.TextField;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.MouseButtonEvent;
import dev.siliconics.menu.Layout;
import dev.siliconics.pocket.PortMenu;
import dev.siliconics.pocket.PortMode;
import dev.siliconics.pocket.WorldSocket;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;

/** The name of a world port at the top, then what it does, the things it keeps to and those it holds. */
final class PortScreen extends SyncedScreen<PortMenu> {
    private static final int WIDTH = 176, LEFT = Layout.MARGIN, NAME_X = 38, SIDE_W = 100, SAMPLE_Y = PortMenu.SAMPLE_Y, HELD_Y = PortMenu.HELD_Y;
    /** Ticks until a changed name is sent. Every change builds the network again, so not for each key. */
    private static final int PAUSE = 12;

    private TextField name;
    private int naming;

    PortScreen(PortMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, WIDTH, Layout.height(PortMenu.PLAYER_Y)); }

    @Override protected boolean quantum() { return true; }

    private boolean moves() { return menu.mode != PortMode.CABLES; }

    @Override protected void build() {
        light(Text.of("light.link"), () -> menu.running ? Theme.Level.OK : menu.connected ? Theme.Level.WARN : Theme.Level.BAD,
                () -> List.of(Text.of(menu.running ? "overlay.socket.joined" : menu.connected ? "overlay.socket.cable" : "overlay.socket.apart")));
        name = field(NAME_X, PortMenu.CARD_Y - 1 + (Layout.SLOT - Layout.BUTTON) / 2, PortMenu.CARD_X - 1 - Layout.GAP - NAME_X, Text.of("plate.host"));
        name.setMaxLength(PortMenu.NAME_LENGTH);
        name.setHint(Text.of("port.name.hint"));
        name.setValue(menu.name);
        name.setResponder(to -> naming = PAUSE);
        naming = 0;
        for (PortMode mode : PortMode.values()) {
            button(LEFT + Layout.part(mode.ordinal(), PortMode.values().length, Layout.NINE), PortMenu.MODE_Y, Layout.partWidth(mode.ordinal(), PortMode.values().length, Layout.NINE), Layout.BUTTON, Text.of("port.mode." + mode.getSerializedName()), () -> menu.send(PortMenu.MODE, buf -> buf.writeEnum(mode))).on(() -> menu.mode == mode);
        }
        button(WIDTH - LEFT - SIDE_W, PortMenu.SIDE_Y, SIDE_W, Layout.BUTTON, Component.empty(), () -> menu.send(PortMenu.FACE, buf -> buf.writeNullable(next(), GameCodecs.DIRECTION_STREAM::encode)))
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
        Theme.text(g, font, Text.of("port.name"), Layout.WORDS, PortMenu.CARD_Y + 4, Theme.DIM);
        note(g, LEFT, PortMenu.NOTE_Y, Layout.NINE, 2, about(), Theme.TEXT);
        if (!moves()) return;
        Theme.text(g, font, Text.of(menu.mode == PortMode.INPUT ? "port.takes" : "port.only"), Layout.WORDS, PortMenu.SIDE_Y + 3, Theme.DIM);
        if (menu.recipes > 0) Theme.textRight(g, font, Text.of("port.recipes", menu.recipes), WIDTH - Layout.WORDS, HELD_Y - Layout.LINE + 1, Theme.OK);
        Theme.text(g, font, Text.of("port.holds"), Layout.WORDS, HELD_Y - Layout.LINE + 1, Theme.DIM);
        for (int i = 0; i < WorldSocket.SAMPLES; i++) {
            int x = LEFT + i * 18;
            Theme.slot(g, x, SAMPLE_Y);
            if (i < menu.samples.size()) FluidPicture.item(g, menu.samples.get(i), x + 1, SAMPLE_Y + 1);
            Theme.slot(g, x, HELD_Y);
            if (i < menu.held.size()) FluidPicture.item(g, menu.held.get(i).shown(), x + 1, HELD_Y + 1);
        }
    }

    private int at(int y) {
        for (int i = 0; moves() && i < WorldSocket.SAMPLES; i++) if (over(LEFT + i * 18, y, 18, 18)) return i;
        return -1;
    }
    @Override protected List<Component> emptySlot(Slot slot) { return slot.index == 0 ? List.of(Text.of("port.card"), Text.of("port.card.tip")) : List.of(); }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (!moves()) return;
        for (int i = 0; i < menu.held.size(); i++) {
            PortMenu.Held h = menu.held.get(i);
            Theme.slotCount(g, font, h.fluid() ? Text.brief(h.amount()) : Long.toString(h.amount()), LEFT + i * 18, HELD_Y, 0xFFFFFFFF);
        }
        int sample = at(SAMPLE_Y), held = at(HELD_Y);
        if (sample >= 0) tip(g, sample < menu.samples.size() ? List.of(menu.samples.get(sample).getHoverName()) : List.of(Text.of("plate.filter.tip")));
        if (held >= 0 && held < menu.held.size()) {
            PortMenu.Held h = menu.held.get(held);
            List<Component> lines = new ArrayList<>(List.of(Keys.in(minecraft.player.level().registryAccess()).name(h.shown())));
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
