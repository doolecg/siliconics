package dev.siliconics.client.far;

import dev.siliconics.Text;
import dev.siliconics.client.ClientReg;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.far.DishEntity.Dish.Status;
import dev.siliconics.far.DishMenu;
import dev.siliconics.far.Far;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import dev.siliconics.mc.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import dev.siliconics.mc.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** A dish shows its partner, or a list of dishes it could have. The wheel moves through a long list. */
public final class DishScreen extends SyncedScreen<DishMenu> {
    private static final int ROWS = 5, ROW = 18, LIST = 68;

    private EditBox name;
    private String sent = "";
    private int top;

    private DishScreen(DishMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, 186, 184); }

    public static void register() { ClientReg.screen(Far.DISH_MENU, DishScreen::new); }

    @Override protected void build() {
        String typed = name == null ? menu.name : name.getValue();
        name = addRenderableWidget(new EditBox(font, leftPos + 40, topPos + 24, 100, 14, Text.of("dish.name")));
        name.setMaxLength(32);
        name.setValue(typed);
        button(144, 23, 34, 16, Component.translatable("gui.done"), () -> {
            sent = name.getValue();
            menu.send(DishMenu.RENAME, buf -> buf.writeUtf(sent, 32));
        });
        button(8, 160, 170, 18, Text.of("dish.unpair"), () -> menu.send(DishMenu.UNPAIR)).shown(() -> menu.partner != null);
        for (int i = 0; i < ROWS; i++) {
            int slot = i;
            button(8, LIST + i * ROW, 170, ROW, Component.empty(), () -> {
                DishMenu.Row row = row(slot);
                if (row != null) menu.send(DishMenu.PAIR, buf -> buf.writeVarLong(row.id()));
            }).shown(() -> row(slot) != null)
              .label(() -> row(slot) == null ? Component.empty() : called(row(slot)))
              .tip(() -> row(slot) == null ? List.of() : List.of(Text.of("dish.distance", Text.count(row(slot).distance()))));
        }
        light(Text.of("light.link"), this::level, this::figures);
    }

    private DishMenu.Row row(int slot) {
        top = Math.max(0, Math.min(top, menu.choices.size() - ROWS));
        return menu.partner == null && top + slot < menu.choices.size() ? menu.choices.get(top + slot) : null;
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
        Theme.text(g, font, Text.of("dish.name"), 8, 27, Theme.DIM);
        Theme.text(g, font, Theme.fit(font, status(), 170), 8, 44, menu.status == Status.LINKED ? Theme.TEXT : Theme.WARN);
        if (menu.partner != null) {
            Theme.text(g, font, Theme.fit(font, Text.of("dish.partner", called(menu.partner)), 170), 8, 60, Theme.TEXT);
            Theme.text(g, font, Text.of("dish.distance", Text.count(menu.partner.distance())), 8, 72, Theme.TEXT);
            if (menu.mbps > 0) Theme.text(g, font, Text.of("dish.speed", Text.number(menu.mbps / 1_000.0)), 8, 84, Theme.TEXT);
        } else {
            Theme.text(g, font, Text.of(menu.choices.isEmpty() ? "dish.none" : "dish.pair_with"), 8, 56, Theme.DIM);
        }
        if (menu.limited) g.textWithWordWrap(font, Text.of("dish.limit", menu.relays), 8, menu.partner != null ? 100 : 160, 170, Theme.WARN, false);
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
        if (name.canConsumeInput() && !event.isEscape()) { name.keyPressed(event.key(), event.scancode(), event.modifiers()); return true; }
        return super.keyPressed(event.key(), event.scancode(), event.modifiers());
    }
}
