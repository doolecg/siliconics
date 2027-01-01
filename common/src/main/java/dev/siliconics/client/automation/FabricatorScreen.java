package dev.siliconics.client.automation;

import dev.siliconics.core.Maths;
import dev.siliconics.client.ui.FluidPicture;
import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.automation.FabricatorMenu.Current;
import dev.siliconics.automation.FabricatorMenu.Order;
import dev.siliconics.automation.FabricatorMenu.State;
import dev.siliconics.automation.FabricatorMenu;
import dev.siliconics.automation.RecipeStick;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.TextField;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.client.ui.UiButton;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.menu.Layout;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.Util;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** A fabricator at work: what goes in, the arm that welds it, and what comes out. Under it the order from its own stick. */
public final class FabricatorScreen extends SyncedScreen<FabricatorMenu> {
    /** The dark screen, and what lies in it from left to right. */
    private static final int X = Layout.MARGIN, Y = Layout.TOP, W = FabricatorMenu.WIDTH - 2 * Layout.MARGIN, H = FabricatorMenu.SCREEN;
    private static final int CELL = 17, ZONE = Y + Layout.PAD + Layout.LINE, GRID_X = X + Layout.PAD, WELD_X = GRID_X + 3 * CELL + 9, WELD_W = 82, MADE_X = WELD_X + WELD_W + 8;
    private static final int NAME_Y = ZONE + 3 * CELL + 3, BAR_Y = Y + H - Layout.PAD - 7;
    /** The controls under it. */
    private static final int STEP = 14, FIELD = 36, START = 42, MINUS_X = X + Layout.SLOT + Layout.GAP, FIELD_X = MINUS_X + STEP + Layout.SPLIT, PLUS_X = FIELD_X + FIELD + Layout.SPLIT,
            START_X = PLUS_X + STEP + Layout.GAP, SAY_X = START_X + START + Layout.GAP + 2, CONTROLS_Y = FabricatorMenu.STICK_Y + (Layout.SLOT - Layout.BUTTON) / 2;
    private static final int GLASS = 0xFF15161A, GLASS_CELL = 0xFF24262B, HOT = 0xFFFFF6E0, WARM = 0xFFF7B04A, RIM = 0xFFDA6A20;

    private @Nullable TextField amount;
    /** What the bed held last and since when, for the pace of the drawing. */
    private @Nullable ResKey making;
    private long since;

    public FabricatorScreen(FabricatorMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, FabricatorMenu.WIDTH, Layout.height(FabricatorMenu.PLAYER_Y)); }

    private Keys keys() { return Keys.in(minecraft.level.registryAccess()); }
    private Component name(ResKey key) { return keys().name(key); }
    private @Nullable Recipe own() { return RecipeStick.read(menu.slots.get(0).getItem()); }
    private boolean ready() { return menu.mayCraft && menu.state != State.NO_NETWORK && (menu.order == Order.RUNNING || own() != null && menu.order != Order.PLANNING); }

    @Override protected void build() {
        light(Text.of("light.work"), () -> switch (menu.state) { case WORKING -> Theme.Level.OK; case IDLE -> Theme.Level.OFF; default -> Theme.Level.BAD; }, () -> List.of(state()));
        String typed = amount == null ? Long.toString(menu.amount) : amount.getValue();
        amount = field(FIELD_X, CONTROLS_Y, FIELD, Text.of("fabricator.amount"));
        amount.setMaxLength(6);
        amount.setValue(typed);
        amount.setResponder(text -> { if (parsed(text) > 0) menu.send(FabricatorMenu.AMOUNT, buf -> buf.writeVarLong(parsed(text))); });
        step(MINUS_X, "-", -1);
        step(PLUS_X, "+", 1);
        UiButton start = button(START_X, CONTROLS_Y, START, Layout.BUTTON, Component.empty(), () -> menu.send(menu.order == Order.RUNNING ? FabricatorMenu.STOP : FabricatorMenu.START));
        start.label(() -> Text.of(menu.order == Order.RUNNING ? "fabricator.stop" : "fabricator.start")).usable(this::ready)
                .tip(() -> own() == null && menu.order != Order.RUNNING ? List.of(Text.of("fabricator.stick.tip")) : List.of());
    }

    /** One more craft or one less, and sixteen with shift. */
    private void step(int x, String sign, int direction) {
        button(x, CONTROLS_Y, STEP, Layout.BUTTON, Component.literal(sign), () -> {
            long each = own() == null ? 1 : own().result().amount(), by = each * (hasShiftDown() ? 16 : 1), now = Math.max(0, parsed(amount.getValue()));
            // From 1 a step up leads to a whole craft and not to one item more than it.
            long to = direction > 0 ? now / each * each + by : (now + each - 1) / each * each - by;
            amount.setValue(Long.toString(Maths.clamp(to, 1, 999_999)));
        }).usable(() -> menu.mayCraft).tip(() -> List.of(Text.of("fabricator.step.tip")));
    }
    private static long parsed(String text) {
        try { return Long.parseLong(text.strip()); } catch (NumberFormatException e) { return 0; }
    }

    @Override protected void containerTick() {
        super.containerTick();
        // Someone else at the same machine may have changed it.
        if (amount != null && !amount.isFocused() && parsed(amount.getValue()) != menu.amount && ++stale > 10) { amount.setValue(Long.toString(menu.amount)); stale = 0; }
    }
    private int stale;

    // ------------------------------------------------------------------ drawing
    private Component state() {
        return Text.of(switch (menu.state) { case WORKING -> "fabricator.state.working"; case IDLE -> "fabricator.state.idle"; case NO_NETWORK -> "fabricator.state.no_network"; case NO_COMPUTER -> "terminal.down.no_computer"; });
    }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Theme.draw(g, "inset", X, Y, W, H);
        g.fill(X + 1, Y + 1, X + W - 1, Y + H - 1, GLASS);
        Current now = menu.current;
        boolean lacking = now == null && menu.order == Order.MISSING;
        Theme.text(g, font, Text.of(lacking ? "fabricator.missing" : "fabricator.current"), GRID_X, Y + Layout.PAD, lacking ? Theme.BAD : Theme.DIM);
        for (int i = 0; i < 9; i++) g.fill(GRID_X + i % 3 * CELL, ZONE + i / 3 * CELL, GRID_X + i % 3 * CELL + CELL - 1, ZONE + i / 3 * CELL + CELL - 1, GLASS_CELL);
        items(g, now != null ? now.takes() : lacking ? menu.missing : List.of(), mouseX, mouseY);
        g.fill(MADE_X - 2, ZONE + 2, MADE_X + 34, ZONE + 38, GLASS_CELL);
        weld(g, now);
        if (now == null) {
            words(g, GRID_X, NAME_Y, W - 2 * Layout.PAD, 2, menu.oldSticks > 0 && !lacking ? Text.of("fabricator.old_sticks", menu.oldSticks) : lacking ? Text.of("fabricator.missing.more") : state(),
                    menu.state == State.IDLE ? menu.oldSticks > 0 || lacking ? Theme.WARN : Theme.DIM : Theme.BAD);
            // Longer words take the place of the empty meter.
            if (menu.oldSticks == 0 && !lacking) Theme.meter(g, 0, Theme.Level.OFF, GRID_X, BAR_Y, W - 2 * Layout.PAD);
        } else {
            Component count = Text.of("fabricator.done", Text.count(now.done()), Text.count(now.total()));
            Theme.textRight(g, font, count, X + W - Layout.PAD, Y + Layout.PAD, Theme.TEXT);
            Theme.text(g, font, Theme.fit(font, name(now.makes().key()), W - 2 * Layout.PAD), GRID_X, NAME_Y, 0xFFFFFFFF);
            Theme.text(g, font, Theme.fit(font, Text.of("fabricator.order", Text.count(now.order().amount()), name(now.order().key())), W - 2 * Layout.PAD), GRID_X, NAME_Y + Layout.LINE - 1, Theme.DIM);
            Theme.meter(g, now.total() == 0 ? 0 : (double) now.done() / now.total(), Theme.Level.OK, GRID_X, BAR_Y, W - 2 * Layout.PAD);
        }
        say(g);
    }

    /** The ingredients of one craft, or what an order lacks. */
    private void items(GuiGraphicsExtractor g, List<ResAmount> all, int mouseX, int mouseY) {
        for (int i = 0; i < all.size(); i++) {
            ResAmount a = all.get(i);
            int x = GRID_X + i % 3 * CELL, y = ZONE + i / 3 * CELL;
            FluidPicture.item(g, keys().shown(a.key()), x, y);
            if (a.amount() > 1) Theme.slotCount(g, font, Text.brief(a.amount()), x - 1, y - 1, Theme.TEXT);
            if (over(x, y, CELL - 1, CELL - 1)) tip(g, List.of(name(a.key()), Text.of("fabricator.times", Text.count(a.amount()))));
        }
    }

    /** The arm over its bed. It moves as the one in the block does, and stands still in the middle without work. */
    private void weld(GuiGraphicsExtractor g, @Nullable Current now) {
        ResKey key = now == null ? null : now.makes().key();
        if (!Objects.equals(key, making)) {
            making = key;
            since = Util.getMillis();
        }
        int middle = WELD_X + WELD_W / 2, bed = ZONE + 3 * CELL - 9;
        double t = Util.getMillis() / 50.0;
        int head = middle + (now == null ? 0 : (int) Math.round(18 * Math.sin(t * 0.16)));
        Theme.draw(g, "weld_rail", WELD_X, ZONE - 6, WELD_W, 14);
        Theme.draw(g, "weld_bed", middle - 28, bed, 56, 8);
        if (now != null) {
            ItemStack made = keys().shown(now.makes().key());
            double one = Math.max(500, now.ticks() * 50.0), grown = (Util.getMillis() - since) % one / one;
            int up = 1 + (int) (grown * 16);
            g.enableScissor(middle - 8, bed - up, middle + 8, bed);
            FluidPicture.item(g, made, middle - 8, bed - 16);
            g.disableScissor();
            int nozzle = ZONE - 9 + 24, hit = bed - (Math.abs(head - middle) < 8 ? up / 2 : 0);
            g.fill(head - 2, nozzle, head + 2, hit, RIM);
            g.fill(head - 1, nozzle, head + 1, hit, HOT);
            g.fill(head - 5, hit - 1, head + 5, hit, WARM);
            g.fill(head - 3, hit - 2, head + 3, hit, HOT);
            sparks(g, head, hit, (int) t);
            g.nextStratum();
            big(g, made, now);
        }
        Theme.draw(g, "weld_head", head - 9, ZONE - 9);
    }

    /** Sparks fly up in a small arc. Each lives a few ticks, and its number gives its way. */
    private static void sparks(GuiGraphicsExtractor g, int x, int y, int tick) {
        for (int i = 0; i < 7; i++) {
            int age = Math.floorMod(tick + i * 3, 9), way = (tick + i * 3) / 9 * 31 + i * 57;
            double dx = (Math.floorMod(way, 13) - 6) * 0.4 * age, dy = -1.6 * age + 0.19 * age * age;
            int px = x + (int) Math.round(dx), py = y - 2 + (int) Math.round(dy);
            g.fill(px, py, px + 1, py + 1, age < 3 ? HOT : age < 6 ? WARM : RIM);
        }
    }

    /** The finished thing at twice its size. */
    private void big(GuiGraphicsExtractor g, ItemStack made, Current now) {
        g.pose().pushMatrix();
        g.pose().translate(MADE_X, ZONE + 4);
        g.pose().scale(2, 2);
        FluidPicture.item(g, made, 0, 0);
        g.pose().popMatrix();
        if (now.makes().amount() * now.runs() > 1) Theme.textRight(g, font, Component.literal("x" + Text.brief(now.makes().amount() * now.runs())), MADE_X + 34, ZONE + 41, Theme.TEXT);
        if (over(MADE_X, ZONE + 4, 32, 32)) tip(g, Keys.marked(made) == null ? Screen.getTooltipFromItem(minecraft, made) : List.of(keys().name(made)));
    }

    /** What the order from the stick is up to. */
    private void say(GuiGraphicsExtractor g) {
        Recipe own = own();
        int colour = Theme.DIM;
        List<Component> more = new ArrayList<>();
        Component words = switch (menu.order) {
            case PLANNING -> Text.of("fabricator.planning");
            case RUNNING -> Text.of("fabricator.running");
            case CHANGED -> Text.of("fabricator.changed");
            case FAILED -> Text.of("fabricator.failed");
            case MISSING -> Text.of("fabricator.short");
            case NONE -> Text.of(own == null ? "fabricator.no_stick" : "fabricator.makes");
        };
        if (menu.order == Order.MISSING || menu.order == Order.FAILED || menu.order == Order.CHANGED) colour = Theme.BAD;
        if (menu.order == Order.RUNNING) colour = Theme.OK;
        if (menu.order == Order.MISSING) {
            more.add(Text.of("fabricator.missing"));
            for (ResAmount a : menu.missing) more.add(Text.of("fabricator.missing.line", Text.count(a.amount()), name(a.key())));
            if (menu.missingKinds > menu.missing.size()) more.add(Text.of("fabricator.missing.rest", menu.missingKinds - menu.missing.size()));
        }
        int room = X + W - SAY_X;
        if (menu.order == Order.NONE && own != null) {
            // Its picture says more in this place than half of its name.
            int at = SAY_X + Math.min(font.width(words) + Layout.GAP, room - 16);
            FluidPicture.item(g, keys().shown(own.result().key()), at, FabricatorMenu.STICK_Y + 1);
            if (own.result().amount() > 1) Theme.slotCount(g, font, Text.brief(own.result().amount()), at - 1, FabricatorMenu.STICK_Y, Theme.TEXT);
            more.add(Text.of("fabricator.times", Text.count(own.result().amount())));
            more.add(0, name(own.result().key()));
            room = at - Layout.SPLIT - SAY_X;
        }
        Theme.text(g, font, Theme.fit(font, words, room), SAY_X, CONTROLS_Y + 3, colour);
        if (over(SAY_X, CONTROLS_Y, room, Layout.BUTTON)) tip(g, more.isEmpty() ? font.width(words) > room ? List.of(words) : List.of() : more);
    }
}
