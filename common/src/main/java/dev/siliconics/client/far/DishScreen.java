package dev.siliconics.client.far;

import dev.siliconics.Text;
import dev.siliconics.client.ClientReg;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.TextField;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.far.DishEntity.Dish.Status;
import dev.siliconics.far.DishMenu;
import dev.siliconics.far.Far;
import dev.siliconics.menu.Layout;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** A dish shows its partner, or a list of dishes it could have. The wheel moves through a long list. */
public final class DishScreen extends SyncedScreen<DishMenu> {
    private static final int WIDTH = 186, LEFT = Layout.MARGIN, WIDE = WIDTH - 2 * LEFT, DONE = 38, NAME_X = 36, STATUS_Y = Layout.TOP + Layout.BUTTON + Layout.GAP,
            BODY_Y = STATUS_Y + Layout.STATUS + Layout.GAP, ROWS = 5, ROW = Layout.BUTTON + Layout.SPLIT, LIST_Y = BODY_Y + Layout.LINE, FOOT_Y = LIST_Y + ROWS * ROW - Layout.SPLIT + Layout.GAP;

    private TextField name;
    private String sent = "";
    private int top;

    private DishScreen(DishMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, WIDTH, FOOT_Y + Layout.BUTTON + Layout.MARGIN); }

    public static void register() { ClientReg.screen(Far.DISH_MENU, DishScreen::new); }

    @Override protected void build() {
        String typed = name == null ? menu.name : name.getValue();
        name = field(NAME_X, Layout.TOP, LEFT + WIDE - DONE - Layout.GAP - NAME_X, Text.of("dish.name"));
        name.setMaxLength(32);
        name.setValue(typed);
        button(LEFT + WIDE - DONE, Layout.TOP, DONE, Layout.BUTTON, Component.translatable("gui.done"), () -> {
            sent = name.getValue();
            menu.send(DishMenu.RENAME, buf -> buf.writeUtf(sent, 32));
        });
        button(LEFT, FOOT_Y, WIDE, Layout.BUTTON, Text.of("dish.unpair"), () -> menu.send(DishMenu.UNPAIR)).danger().shown(() -> menu.partner != null);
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

    /** The warning that this relay will unload takes the place of the last rows. */
    private int rows() { return menu.limited ? ROWS - 2 : ROWS; }
    private DishMenu.Row row(int slot) {
        top = Math.max(0, Math.min(top, menu.choices.size() - rows()));
        return menu.partner == null && slot < rows() && top + slot < menu.choices.size() ? menu.choices.get(top + slot) : null;
    }

    private static Component called(DishMenu.Row row) {
        return row.name().isEmpty() ? Text.of("dish.unnamed", row.pos().getX(), row.pos().getY(), row.pos().getZ()) : Component.literal(row.name());
    }

    private Theme.Level level() {
        return menu.status == Status.LINKED ? Theme.Level.OK : menu.partner == null ? Theme.Level.OFF : Theme.Level.WARN;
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
        Theme.text(g, font, Text.of("dish.name"), Layout.WORDS, Layout.TOP + 3, Theme.DIM);
        status(g, LEFT, STATUS_Y, WIDE, level(), status(), menu.status == Status.LINKED ? Theme.OK : Theme.WARN, null);
        if (menu.partner != null) {
            Theme.draw(g, "inset", LEFT, BODY_Y, WIDE, Layout.note(3));
            int x = LEFT + Layout.PAD, y = BODY_Y + Layout.PAD;
            Theme.text(g, font, Theme.fit(font, Text.of("dish.partner", called(menu.partner)), WIDE - 2 * Layout.PAD), x, y, Theme.TEXT);
            Theme.text(g, font, Text.of("dish.distance", Text.count(menu.partner.distance())), x, y + Layout.LINE, Theme.DIM);
            if (menu.mbps > 0) Theme.text(g, font, Text.of("dish.speed", Text.number(menu.mbps / 1_000.0)), x, y + 2 * Layout.LINE, Theme.DIM);
        } else Theme.text(g, font, Text.of(menu.choices.isEmpty() ? "dish.none" : "dish.pair_with"), Layout.WORDS, BODY_Y, Theme.DIM);
        if (menu.limited) words(g, Layout.WORDS, LIST_Y + (ROWS - 2) * ROW + Layout.SPLIT, WIDE - 2, 2, Text.of("dish.limit", menu.relays), Theme.WARN);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical != 0 && menu.partner == null) {
            top -= (int) Math.signum(vertical);
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        // Otherwise the inventory key would close the screen while a name is typed.
        if (name.canConsumeInput() && !event.isEscape()) { name.keyPressed(event); return true; }
        return super.keyPressed(event);
    }
}
