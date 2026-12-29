package dev.siliconics.client.far;

import dev.siliconics.Text;
import dev.siliconics.client.ClientReg;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.TextField;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.far.DishEntity.Dish.Status;
import dev.siliconics.far.DishMenu;
import dev.siliconics.far.Far;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Fonts;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.KeyEvent;
import dev.siliconics.menu.Layout;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.text.TextFormatting;

/** A dish shows its partner, or a list of dishes it could have and a field for the address of one that belongs to somebody else. The wheel moves through a long list. */
public final class DishScreen extends SyncedScreen<DishMenu> {
    private static final int WIDTH = 186, LEFT = Layout.MARGIN, WIDE = WIDTH - 2 * LEFT, DONE = 38, NAME_X = 36, NAME_Y = Layout.TOP + Layout.LINE + 1, STATUS_Y = NAME_Y + Layout.BUTTON + Layout.GAP,
            BODY_Y = STATUS_Y + Layout.STATUS + Layout.GAP, ROWS = 5, ROW = Layout.BUTTON + Layout.SPLIT, LIST_Y = BODY_Y + Layout.LINE, ASK_Y = LIST_Y + ROWS * ROW - Layout.SPLIT + Layout.GAP, FOOT_Y = ASK_Y + Layout.LINE;

    private TextField name, other;
    private String sent = "";
    private int top;

    private DishScreen(DishMenu menu, InventoryPlayer inventory, Component title) { super(menu, inventory, title, WIDTH, FOOT_Y + Layout.BUTTON + Layout.MARGIN); }

    public static void register() { ClientReg.screen(Far.DISH_MENU, DishScreen::new); }

    @Override protected void build() {
        String typed = name == null ? menu.name : name.getValue();
        name = field(NAME_X, NAME_Y, LEFT + WIDE - DONE - Layout.GAP - NAME_X, Text.of("dish.name"));
        name.setMaxLength(32);
        name.setValue(typed);
        button(LEFT + WIDE - DONE, NAME_Y, DONE, Layout.BUTTON, Component.translatable("gui.done"), () -> {
            sent = name.getValue();
            menu.send(DishMenu.RENAME, buf -> buf.writeUtf(sent, 32));
        });
        button(LEFT, FOOT_Y, WIDE, Layout.BUTTON, Text.of("dish.unpair"), () -> menu.send(DishMenu.UNPAIR)).danger().shown(() -> menu.partner != null || menu.stranger != null);
        String address = other == null ? "" : other.getValue();
        Component ask = Text.of("dish.ask"), back = Text.of("dish.take_back");
        int askW = Fonts.width(font, ask) + 20, backW = Fonts.width(font, back) + 12;
        other = field(LEFT, FOOT_Y, WIDE - askW - Layout.SPLIT, Text.of("dish.messages.hint"));
        other.setMaxLength(15);
        other.setHint(Text.of("dish.messages.hint"));
        other.setValue(address);
        button(LEFT + WIDE - askW, FOOT_Y, askW, Layout.BUTTON, ask, () -> menu.send(DishMenu.ASK, buf -> buf.writeUtf(other.getValue(), 32))).shown(this::mayAsk).usable(() -> !other.getValue().isBlank()).tip(DishScreen::about);
        button(LEFT + WIDE - backW, FOOT_Y, backW, Layout.BUTTON, back, () -> { other.setValue(menu.asked); menu.send(DishMenu.TAKE_BACK); }).shown(() -> !menu.asked.isEmpty());
        for (int i = 0; i < ROWS; i++) {
            int slot = i;
            button(LEFT, LIST_Y + i * ROW, WIDE, Layout.BUTTON, Component.empty(), () -> {
                DishMenu.Row row = row(slot);
                if (row != null) menu.send(DishMenu.PAIR, buf -> buf.writeVarLong(row.id()));
            }).shown(() -> row(slot) != null)
              .label(() -> row(slot) == null ? Component.empty() : called(row(slot)))
              .tip(() -> row(slot) == null ? List.of() : List.of(Text.of("dish.distance", Text.count(row(slot).distance()))));
        }
        light(Text.of("light.link"), this::level, this::figures);
    }

    private boolean mayAsk() { return menu.partner == null && menu.stranger == null && menu.asked.isEmpty(); }
    private static List<Component> about() { return List.of(Text.of("dish.messages.tip"), Text.of("dish.messages.tip2").copy().withStyle(TextFormatting.GRAY)); }

    /** The warning that this relay will unload takes the place of the last rows. */
    private int rows() { return menu.limited ? ROWS - 2 : ROWS; }
    private DishMenu.Row row(int slot) {
        top = Math.max(0, Math.min(top, menu.choices.size() - rows()));
        return menu.partner == null && menu.stranger == null && slot < rows() && top + slot < menu.choices.size() ? menu.choices.get(top + slot) : null;
    }

    private static Component called(DishMenu.Row row) {
        return row.name().isEmpty() ? Text.of("dish.unnamed", row.pos().getX(), row.pos().getY(), row.pos().getZ()) : Component.literal(row.name());
    }

    private Theme.Level level() {
        return menu.status == Status.LINKED ? Theme.Level.OK : menu.partner == null && menu.stranger == null ? Theme.Level.OFF : Theme.Level.WARN;
    }

    private List<Component> figures() {
        List<Component> lines = new ArrayList<>();
        lines.add(status());
        if (menu.mbps > 0) lines.add(Text.of("dish.speed", Text.number(menu.mbps / 1_000.0)));
        lines.add(Text.of("dish.weather." + menu.weather.name().toLowerCase(Locale.ROOT)));
        return lines;
    }

    private Component status() { return Text.of("dish.status." + menu.status.name().toLowerCase(Locale.ROOT)); }

    @Override protected Component heading() { return menu.name.isEmpty() ? Text.of("device.dish") : Component.literal(menu.name); }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        // The name arrives after the screen opens. It is filled in until the player starts typing.
        if (!name.isFocused() && !menu.name.equals(sent)) { sent = menu.name; name.setValue(menu.name); }
        other.visible = mayAsk();
        Theme.text(g, font, Text.of("dish.this", menu.address), Layout.WORDS, Layout.TOP, Theme.LINK);
        Theme.text(g, font, Text.of("dish.name"), Layout.WORDS, NAME_Y + 3, Theme.DIM);
        status(g, LEFT, STATUS_Y, WIDE, level(), status(), menu.status == Status.LINKED ? Theme.OK : Theme.WARN, null);
        if (menu.stranger != null) {
            DishMenu.Stranger s = menu.stranger;
            Theme.draw(g, "inset", LEFT, BODY_Y, WIDE, Layout.note(3));
            int x = LEFT + Layout.PAD, y = BODY_Y + Layout.PAD, room = WIDE - 2 * Layout.PAD;
            Theme.text(g, font, Theme.fit(font, Text.of("dish.partner", s.name().isEmpty() ? Text.of("dish.stranger", s.owner()) : s.name()), room), x, y, Theme.TEXT);
            Theme.text(g, font, Theme.fit(font, Text.of("dish.owner_address", s.owner(), s.address()), room), x, y + Layout.LINE, Theme.DIM);
            Theme.text(g, font, Text.of("dish.messages_only"), x, y + 2 * Layout.LINE, Theme.GOLD);
            return;
        }
        if (menu.partner != null) {
            Theme.draw(g, "inset", LEFT, BODY_Y, WIDE, Layout.note(3));
            int x = LEFT + Layout.PAD, y = BODY_Y + Layout.PAD;
            Theme.text(g, font, Theme.fit(font, Text.of("dish.partner", called(menu.partner)), WIDE - 2 * Layout.PAD), x, y, Theme.TEXT);
            Theme.text(g, font, Text.of("dish.distance", Text.count(menu.partner.distance())), x, y + Layout.LINE, Theme.DIM);
            if (menu.mbps > 0) Theme.text(g, font, Text.of("dish.speed", Text.number(menu.mbps / 1_000.0)), x, y + 2 * Layout.LINE, Theme.DIM);
        } else Theme.text(g, font, Text.of(menu.choices.isEmpty() ? "dish.none" : "dish.pair_with"), Layout.WORDS, BODY_Y, Theme.DIM);
        if (menu.partner == null) {
            Theme.text(g, font, Text.of("dish.messages"), Layout.WORDS, ASK_Y, Theme.DIM);
            if (over(LEFT, ASK_Y, WIDE, Layout.LINE)) tip(g, about());
            if (!menu.asked.isEmpty()) Theme.text(g, font, Text.of("dish.asked", menu.asked), Layout.WORDS, FOOT_Y + 3, Theme.TEXT);
        }
        if (menu.limited) words(g, Layout.WORDS, LIST_Y + (ROWS - 2) * ROW + Layout.SPLIT, WIDE - 2, 2, Text.of("dish.limit", menu.relays), Theme.WARN);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical != 0 && menu.partner == null) {
            top -= (int) Math.signum(vertical);
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        KeyEvent event = new KeyEvent(keyCode, scanCode, modifiers);
        // Otherwise the inventory key would close the screen while a name is typed.
        for (TextField typing : List.of(name, other)) if (typing.canConsumeInput() && !event.isEscape()) { typing.keyPressed(event.key(), event.scancode(), event.modifiers()); return true; }
        return super.keyPressed(event.key(), event.scancode(), event.modifiers());
    }
}
