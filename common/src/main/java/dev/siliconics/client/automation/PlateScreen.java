package dev.siliconics.client.automation;

import dev.siliconics.mc.GameCodecs;
import dev.siliconics.Keys;
import dev.siliconics.client.ui.FluidPicture;
import dev.siliconics.Text;
import dev.siliconics.automation.CardItem;
import dev.siliconics.automation.CardKind;
import dev.siliconics.automation.CardSettings;
import dev.siliconics.automation.MachineSetup;
import dev.siliconics.automation.Mode;
import dev.siliconics.automation.PlateMenu;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.automation.Sight;
import dev.siliconics.automation.Why;
import dev.siliconics.cable.Cables;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.TextField;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.client.ui.UiButton;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.MouseButtonEvent;
import dev.siliconics.menu.Layout;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * A port plate: a tab for each cable, its four cards, the chosen card's mode, filter, priority and channel, and its other
 * settings on a second page. A card in the hand has the same screen without the tabs.
 */
public final class PlateScreen extends SyncedScreen<PlateMenu> {
    private static final int WIDTH = PlateMenu.WIDTH, LEFT = Layout.MARGIN, WIDE = WIDTH - 2 * LEFT, RIGHT = LEFT + WIDE, ROW = Layout.BUTTON, FILTER_X = PlateMenu.STICK_X, TAB_STEP = ROW + Layout.SPLIT, TABS_X = RIGHT - 10 * TAB_STEP + Layout.SPLIT,
            DYE_W = 8, DYE_X = RIGHT - 17 * DYE_W, STEPS_X = RIGHT - 86, MORE = 34, HALF_X = 89, HALF = RIGHT - HALF_X, PAGE = 54;
    /** The six sides of the block laid out flat, with north in the middle and its neighbours around it. */
    private static final int SIDE_X = LEFT, SIDE_Y = PlateMenu.AMOUNT_Y, SIDE_W = 18, SIDE_H = ROW;
    private static final Map<Direction, int[]> CROSS = Map.of(Direction.UP, new int[] {1, 0}, Direction.WEST, new int[] {0, 1}, Direction.NORTH, new int[] {1, 1},
            Direction.EAST, new int[] {2, 1}, Direction.SOUTH, new int[] {3, 1}, Direction.DOWN, new int[] {1, 2});
    /** The second page has its order or its priority where the first one has its filter. */
    private static final int ORDER_Y = PlateMenu.MODE_Y + ROW + Layout.GAP;
    /** Blue goes in, orange comes out, and purple does both. */
    private static final int IN = Theme.dye(3), OUT = Theme.dye(1), BOTH = Theme.dye(10);

    private final Map<Mode, UiButton> modes = new EnumMap<>(Mode.class);
    private UiButton rule, kindOnly;
    /** The buttons that open a filter: one for each module slot, on the first page and then on the second. */
    private final List<UiButton> filters = new ArrayList<>();
    private TextField maker, host;
    /** Ticks until a changed host name is sent, or 0. Every change builds the network again, so not for each key. */
    private int naming;
    private static final int NAME_PAUSE = 12;

    public PlateScreen(PlateMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, WIDTH, Layout.height(PlateMenu.PLAYER_Y) - menu.up); }

    @Override protected Component heading() { return menu.target; }

    private boolean onPlate() { return menu.hand == null; }
    /** Whether the order among cards changes anything for this one. */
    private boolean ranked() { return main() && (is(CardKind.ITEM) || is(CardKind.FLUID) || is(CardKind.POWER)) && menu.settings.mode() != Mode.ACCESS; }
    /** Where a row of the full window lies in this one. */
    private int y(int row) { return row - menu.up; }

    private boolean main() { return !menu.more && menu.kind != null; }
    private boolean second() { return menu.more && menu.kind != null; }
    private boolean is(CardKind kind) { return menu.kind == kind; }
    private boolean watching() { return main() && is(CardKind.WORLD) && menu.settings.mode() == Mode.SENSE; }
    private boolean filtering() { return main() && menu.kind.filtered() && (!watching() || Sight.of(menu.settings).filtered()); }
    private boolean amounted() {
        return main() && (is(CardKind.REDSTONE) || (menu.kind != CardKind.MACHINE && menu.kind != CardKind.WORLD
                && (menu.settings.mode() == Mode.STOCK || menu.settings.mode() == Mode.SENSE)));
    }
    /** A card that moves things between storage and several samples or blocks, one of which comes first. */
    private boolean ordered() { return second() && (is(CardKind.ITEM) || is(CardKind.FLUID)) && (menu.settings.mode() == Mode.IMPORT || menu.settings.mode() == Mode.EXPORT); }
    private boolean storing() { return ranked() && menu.settings.mode() == Mode.STORE; }
    private int pages() { return Math.max(1, menu.capacity / CardSettings.SAMPLES); }

    @Override protected void build() {
        filters.clear();
        if (onPlate()) light(Text.of("light.link"), this::link, () -> List.of(Text.of("plate.light." + menu.light.name().toLowerCase(Locale.ROOT))));
        if (onPlate()) light(Text.of("light.card"), this::card, () -> List.of(Text.of(menu.why.key())));
        button(LEFT, PlateMenu.TABS_Y, TABS_X - Layout.SPLIT - LEFT, ROW, Text.of("plate.tab.all"), () -> tab(0)).on(() -> menu.tab == 0).tip(() -> List.of(Text.of("plate.tab.all.tip"))).shown(this::onPlate);
        for (int i = 0; i < PortPlate.GROUPS - 1; i++) {
            int at = i;
            button(TABS_X + i * TAB_STEP, PlateMenu.TABS_Y, ROW, ROW, Component.literal(Integer.toString(i + 1)), () -> { if (at < menu.tabs.size()) tab(menu.tabs.get(at).group()); })
                    .on(() -> at < menu.tabs.size() && menu.tabs.get(at).group() == menu.tab).shown(() -> onPlate() && at < menu.tabs.size()).tip(() -> cable(at));
        }
        for (int i = 0; i < PortPlate.CARDS; i++) {
            int slot = i;
            button(HALF_X + i * TAB_STEP, PlateMenu.CARD_Y + 2, ROW, ROW, Component.literal(Integer.toString(i + 1)), () -> {
                menu.page = 0;
                menu.send(PlateMenu.SELECT, buf -> buf.writeVarInt(slot));
            }).on(() -> menu.selected == slot).shown(this::onPlate);
        }
        for (Mode mode : Mode.values()) {
            modes.put(mode, button(LEFT, y(PlateMenu.MODE_Y), 34, ROW, Component.empty(), () -> menu.send(PlateMenu.MODE, buf -> buf.writeVarInt(mode.ordinal())))
                    .label(() -> menu.kind == null || !menu.kind.modes().contains(mode) ? Component.empty() : Component.translatable(menu.kind.modeKey(mode)))
                    .on(() -> menu.settings.mode() == mode)
                    .shown(() -> main() && menu.kind.modes().contains(mode)));
        }
        placeModes();
        button(HALF_X, y(PlateMenu.AMOUNT_Y), HALF, ROW, Component.empty(), () -> menu.send(PlateMenu.AMOUNT, buf -> buf.writeVarLong(Sight.of(menu.settings).next())))
                .label(() -> Text.of("plate.sight." + lower(Sight.of(menu.settings)))).tip(() -> List.of(Text.of("plate.sight." + lower(Sight.of(menu.settings)) + ".tip"))).shown(this::watching);

        rule = button(LEFT, y(PlateMenu.RULE_Y), WIDE, ROW, Component.empty(), () -> menu.send(PlateMenu.DENY))
                .label(() -> Text.of(menu.settings.deny() ? "plate.deny" : "plate.allow")).shown(this::filtering);
        kindOnly = button(RIGHT - PAGE, y(PlateMenu.RULE_Y), PAGE, ROW, Text.of("plate.kind_only"), () -> menu.send(PlateMenu.KIND_ONLY))
                .on(() -> menu.settings.kindOnly()).tip(() -> List.of(Text.of("plate.kind_only.tip"))).shown(this::filtering);
        // The recipe sticks of a machine card have the row that other cards use for their modes.
        for (boolean sticks : new boolean[] {false, true}) {
            button(RIGHT - PAGE, y(sticks ? PlateMenu.MODE_Y : PlateMenu.RULE_Y), PAGE, ROW, Component.empty(), () -> menu.page = (menu.page + 1) % pages())
                    .label(() -> Text.of("plate.page", menu.page + 1, pages())).shown(() -> (sticks ? machine() : filtering()) && pages() > 1);
        }

        // The filters in the module slots, under the samples of the card where there is room, and beside the modules on the second page.
        for (boolean page : new boolean[] {false, true}) for (int i = 0; i < CardItem.MODULES; i++) {
            int module = i;
            UiButton open = button(LEFT, y(page ? PlateMenu.MODULE_Y : PlateMenu.AMOUNT_Y) + (page ? 2 : 0), HALF, ROW, Component.empty(), () -> menu.send(PlateMenu.SET_FILTER, buf -> buf.writeVarInt(module)))
                    .label(() -> fitters().size() == 1 ? Text.of("plate.set_filter") : Text.of("plate.set_filter.one", fitters().indexOf(module) + 1)).tip(() -> List.of(menu.filterIn(module).getHoverName()))
                    .shown(() -> fitters().contains(module) && (page ? second() : filtering() && !amounted() && !watching()));
            filters.add(open);
        }

        maker = field(LEFT, y(PlateMenu.RULE_Y), WIDE - 80 - Layout.SPLIT, Text.of("plate.maker"));
        maker.setMaxLength(32);
        maker.setHint(Text.of("plate.maker"));
        maker.setValue(menu.settings.maker());
        maker.setResponder(name -> {
            if (!name.equals(menu.settings.maker())) menu.send(PlateMenu.MAKER, buf -> buf.writeUtf(name, 32));
        });
        host = field(HALF_X, PlateMenu.PLAYER_Y - 1 - Layout.GAP - ROW, HALF, Text.of("plate.host"));
        host.setMaxLength(24);
        host.setHint(Text.of("plate.host.hint"));
        host.setValue(menu.name);
        host.setVisible(false);
        host.setResponder(name -> naming = NAME_PAUSE);
        naming = 0;
        button(RIGHT - 80, y(PlateMenu.RULE_Y), 80, ROW, Component.empty(), () -> menu.send(PlateMenu.BLOCKING)).label(() -> Text.of("plate.blocking." + lower(menu.settings.machine().blocking())))
                .tip(() -> List.of(Text.of("plate.blocking." + lower(menu.settings.machine().blocking()) + ".tip"))).shown(this::machine);
        button(HALF_X, y(PlateMenu.AMOUNT_Y), HALF, ROW, Component.empty(), () -> menu.send(PlateMenu.PUSH)).label(() -> Text.of(menu.settings.machine().push() ? "plate.push" : "plate.push.off"))
                .tip(() -> List.of(Text.of(menu.settings.machine().push() ? "plate.push.tip" : "plate.push.off.tip"))).shown(this::machine);
        button(HALF_X, y(PlateMenu.PRIORITY_Y), HALF, ROW, Component.empty(), () -> menu.send(PlateMenu.PULL)).label(() -> Text.of("plate.pull." + lower(menu.settings.machine().pull())))
                .tip(() -> List.of(Text.of("plate.pull." + lower(menu.settings.machine().pull()) + ".tip"))).shown(this::machine);
        CROSS.forEach((side, at) -> button(SIDE_X + at[0] * SIDE_W, y(SIDE_Y) + at[1] * TAB_STEP, SIDE_W - Layout.SPLIT, SIDE_H, side(side), () -> side(side, menu.settings.side().orElse(null)))
                .swatch(() -> colour(side)).on(() -> side == menu.own).tip(() -> about(side)).shown(() -> machine() || sided()));

        stepper(STEPS_X, y(PlateMenu.AMOUNT_Y), () -> menu.settings.amount(), this::step, value -> menu.send(PlateMenu.AMOUNT, buf -> buf.writeVarLong(Math.max(1, value))), this::amounted);

        stepper(STEPS_X, y(PlateMenu.PRIORITY_Y), () -> menu.settings.priority(), big -> big ? 10 : 1, this::priority, () -> ranked() && !storing());
        priorities(LEFT, STEPS_X, y(PlateMenu.PRIORITY_Y), () -> menu.settings.priority(), () -> menu.settings.take(), this::priority, value -> menu.send(PlateMenu.TAKE, buf -> buf.writeInt((int) value)), this::storing);
        stepper(STEPS_X, y(ORDER_Y), () -> menu.settings.priority(), big -> big ? 10 : 1, this::priority, () -> second() && is(CardKind.MACHINE));
        button(HALF_X, y(ORDER_Y), HALF, ROW, Component.empty(), () -> menu.send(PlateMenu.ORDER)).label(() -> Text.of("plate.order." + lower(menu.settings.order())))
                .tip(() -> List.of(Text.of("plate.order." + lower(menu.settings.order()) + ".tip"))).shown(this::ordered);
        button(HALF_X, y(PlateMenu.MODE_Y), HALF, ROW, Component.empty(), () -> menu.send(PlateMenu.REDSTONE,
                        buf -> buf.writeVarInt((menu.settings.redstone().ordinal() + 1) % CardSettings.Redstone.values().length)))
                .label(() -> Text.of("plate.redstone." + menu.settings.redstone().name().toLowerCase(Locale.ROOT))).shown(this::second);
        for (int i = 0; i <= 16; i++) {
            int channel = i;
            UiButton dye = button(DYE_X + i * DYE_W, y(PlateMenu.CHANNEL_Y), DYE_W, Layout.DENSE, CardItem.channel(i), () -> menu.send(PlateMenu.VLAN, buf -> buf.writeVarInt(channel)))
                    .swatch(() -> channel == 0 ? 0 : Theme.dye(channel - 1)).on(() -> menu.settings.vlan() == channel)
                    .shown(() -> main() && !is(CardKind.MACHINE));
            dye.tip(() -> List.of(Text.of("plate.channel", CardItem.channel(channel)), Text.of(channel == 0 ? "plate.channel.any.tip" : "plate.channel.tip", channel)));
        }

        button(RIGHT - MORE, y(PlateMenu.CARD_Y) + 2, MORE, ROW, Component.empty(), () -> menu.more = !menu.more)
                .label(() -> Text.of(menu.more ? "plate.back" : "plate.more")).shown(() -> menu.kind != null);
    }

    /** The name belongs to the plate, so it is there without a card too. */
    private boolean hosting() { return onPlate() && (menu.kind == null || menu.more); }
    private void name() {
        naming = 0;
        menu.send(PlateMenu.NAME, buf -> buf.writeUtf(host.getValue(), 32));
    }
    @Override public void onClose() {
        if (naming > 0) name();
        super.onClose();
    }

    private void tab(int group) {
        menu.page = 0;
        menu.send(PlateMenu.TAB, buf -> buf.writeVarInt(group));
    }

    private List<Component> cable(int at) {
        if (at >= menu.tabs.size()) return List.of();
        PlateMenu.Tab t = menu.tabs.get(at);
        if (t.type() == null) return List.of(Text.of("plate.tab.cut"), Text.of("plate.tab.cut.tip"));
        return List.of(Text.of("plate.tab", Cables.item(t.type()).getDefaultInstance().getHoverName(), t.to()), Text.of("plate.tab.tip"));
    }

    /** The module slots with a filter in them. */
    private List<Integer> fitters() {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; menu.kind != null && menu.kind.filtered() && i < CardItem.MODULES; i++) if (!menu.filterIn(i).isEmpty()) out.add(i);
        return out;
    }
    /** They share their row. */
    private void placeFilters() {
        List<Integer> in = fitters();
        for (int i = 0; i < filters.size(); i++) {
            int at = in.indexOf(i % CardItem.MODULES);
            if (at < 0) continue;
            boolean page = i >= CardItem.MODULES;
            int from = page ? HALF_X : LEFT, wide = page ? HALF : WIDE;
            filters.get(i).setX(leftPos + from + Layout.part(at, in.size(), wide));
            filters.get(i).setWidth(Layout.partWidth(at, in.size(), wide));
        }
    }

    /** The button for the page is only there for a longer filter. The other two then make room for it. */
    private void placeRules() {
        int right = pages() > 1 ? RIGHT - PAGE - Layout.SPLIT : RIGHT;
        kindOnly.setX(leftPos + right - PAGE);
        rule.setWidth(right - PAGE - Layout.SPLIT - LEFT);
    }

    /** Together they fill the row. Each mode gets the width of its word, and an equal share of what is left. */
    private void placeModes() {
        if (menu.kind == null || menu.kind.modes().isEmpty()) return;
        var names = menu.kind.modes().stream().map(mode -> font.width(Component.translatable(menu.kind.modeKey(mode)))).toList();
        int spare = WIDE - (names.size() - 1) * Layout.SPLIT - names.stream().mapToInt(Integer::intValue).sum();
        int x = leftPos + LEFT;
        for (int i = 0; i < names.size(); i++) {
            var b = modes.get(menu.kind.modes().get(i));
            b.setX(x);
            b.setWidth(names.get(i) + spare * (i + 1) / names.size() - spare * i / names.size());
            x += b.getWidth() + Layout.SPLIT;
        }
    }

    private void priority(long to) { menu.send(PlateMenu.PRIORITY, buf -> buf.writeInt((int) to)); }
    private long step(boolean big) {
        if (is(CardKind.FLUID)) return big ? 1_000 : 100;
        if (is(CardKind.POWER)) return big ? 100_000 : 1_000;
        if (is(CardKind.REDSTONE)) return big ? 10 : 1;
        return big ? 64 : 1;
    }

    private boolean machine() { return main() && is(CardKind.MACHINE); }
    /** Whether the card reaches into one side of its block. */
    // A card in access mode reaches into no block: pipes come to the face of the plate.
    private boolean sided() { return second() && (is(CardKind.ITEM) || is(CardKind.FLUID) || is(CardKind.POWER)) && menu.settings.mode() != Mode.ACCESS; }
    private static String lower(Enum<?> e) { return e.name().toLowerCase(Locale.ROOT); }

    /** A machine card gives each side a use. Any other card picks one side, and a second click goes back to the side of the plate. */
    private void side(Direction side, Direction chosen) {
        if (is(CardKind.MACHINE)) menu.send(PlateMenu.USE, buf -> buf.writeByte(side.ordinal()));
        else menu.send(PlateMenu.SIDE, buf -> buf.writeByte(side == chosen ? -1 : side.ordinal()));
    }
    private MachineSetup.Use use(Direction side) {
        if (is(CardKind.MACHINE)) return menu.settings.machine().use(side, menu.settings.side());
        if (menu.settings.side().orElse(menu.own) != side) return MachineSetup.Use.OFF;
        return switch (menu.settings.mode()) {
            case IMPORT -> MachineSetup.Use.OUT;
            case EXPORT -> MachineSetup.Use.IN;
            default -> MachineSetup.Use.BOTH;
        };
    }
    private int colour(Direction side) {
        return switch (use(side)) { case OFF -> 0; case IN -> IN; case OUT -> OUT; case BOTH -> BOTH; };
    }
    private List<Component> about(Direction side) {
        List<Component> out = new ArrayList<>(List.of(side(side), Text.of("plate.use." + lower(use(side)))));
        if (side == menu.own) out.add(Text.of("plate.side.here"));
        return out;
    }

    private static Component side(Direction side) {
        return Text.of("plate.side." + (side == null ? "own" : side.getName()));
    }

    private Theme.Level card() {
        return menu.kind == null || menu.why == Why.WORKED ? Theme.Level.OK : menu.why.problem() ? Theme.Level.BAD : Theme.Level.WARN;
    }

    private Theme.Level link() {
        return switch (menu.light) {
            case OK -> Theme.Level.OK;
            case WAITING -> Theme.Level.WARN;
            case CUT -> Theme.Level.BAD;
        };
    }

    @Override protected void containerTick() {
        super.containerTick();
        placeModes();
        placeRules();
        placeFilters();
        menu.page = Math.min(menu.page, pages() - 1);
        maker.visible = main() && is(CardKind.MACHINE);
        host.visible = hosting();
        if (naming > 0) { if (--naming == 0) name(); }
        else if (!host.isFocused() && !host.getValue().equals(menu.name)) {
            host.setValue(menu.name);
            naming = 0;
        }
        if (!maker.isFocused() && !maker.getValue().equals(menu.settings.maker())) maker.setValue(menu.settings.maker());
    }

    private Component amount() {
        long n = menu.settings.amount();
        if (is(CardKind.REDSTONE)) return Text.of("card.channel", n);
        if (is(CardKind.FLUID)) return Text.of("plate.amount.fluid", Text.number(n));
        if (is(CardKind.POWER)) return Text.of("plate.amount.power", Text.number(n));
        return Text.of("plate.amount.items", Text.number(n));
    }

    // ------------------------------------------------------------------ the card holder
    private static final int CASE_X = PlateMenu.HOLDER_X - Layout.MARGIN, CASE_W = 2 - CASE_X, CASE_TITLE = Layout.MARGIN + Layout.LINE, CASE_H = CASE_TITLE + Layout.NINE + Layout.MARGIN;
    private int caseY() { return y(PlateMenu.HOLDER_Y) - CASE_TITLE; }

    @Override public List<Rect2i> covered() {
        List<Rect2i> out = super.covered();
        if (menu.holder) out.add(new Rect2i(leftPos + CASE_X, topPos + caseY(), CASE_W, CASE_H));
        return out;
    }
    /** Without this a click in the holder would throw what is held into the world. */
    @Override protected boolean hasClickedOutside(double x, double y, int left, int top, int button) {
        return super.hasClickedOutside(x, y, left, top, button) && !(menu.holder && x >= leftPos + CASE_X && x < leftPos && y >= topPos + caseY() && y < topPos + caseY() + CASE_H);
    }

    @Override protected List<Component> emptySlot(Slot slot) {
        int at = slot.index - PortPlate.CARDS;
        return at < 0 ? List.of(Text.of("fits.card")) : at < CardItem.MODULES ? List.of(Text.of("fits.module"))
                : at < CardItem.MODULES + CardItem.MOST_STICKS ? List.of(Text.of("fits.stick")) : List.of();
    }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (menu.holder) {
            Theme.draw(g, "panel_plain", CASE_X, caseY(), CASE_W, CASE_H);
            Theme.text(g, font, Theme.fit(font, Text.of("card_holder.title"), 54), PlateMenu.HOLDER_X + 1, caseY() + Layout.MARGIN, Theme.TEXT);
        }
        if (!onPlate()) Theme.text(g, font, Text.of(menu.count == 1 ? "plate.in_hand" : "plate.in_hand.more", menu.count), Layout.WORDS, y(PlateMenu.CARD_Y) + 5, Theme.DIM);
        if (hosting()) Theme.text(g, font, Text.of("plate.host"), HALF_X + 1, host.getY() - topPos - Layout.LINE, Theme.DIM);
        if (menu.kind == null) {
            Theme.text(g, font, Text.of(menu.tab == 0 ? "plate.fit_card" : "plate.tab.empty"), Layout.WORDS, y(PlateMenu.MODE_Y) + 3, Theme.DIM);
            return;
        }
        if (second()) {
            Theme.text(g, font, Text.of("plate.redstone"), Layout.WORDS, y(PlateMenu.MODE_Y) + 3, Theme.TEXT);
            if (ordered()) Theme.text(g, font, Text.of("plate.order"), Layout.WORDS, y(ORDER_Y) + 3, Theme.TEXT);
            if (is(CardKind.MACHINE)) Theme.text(g, font, Text.of("plate.priority", menu.settings.priority()), Layout.WORDS, y(ORDER_Y) + 3, Theme.TEXT);
            if (sided()) {
                Theme.text(g, font, Text.of("plate.side"), HALF_X + 1, y(SIDE_Y), Theme.DIM);
                Theme.text(g, font, side(menu.settings.side().orElse(null)), HALF_X + 1, y(SIDE_Y) + Layout.LINE, Theme.TEXT);
            }
            if (fitters().isEmpty()) Theme.text(g, font, Text.of(menu.count == 1 ? "plate.modules" : "plate.modules.one"), menu.count == 1 ? HALF_X + 1 : Layout.WORDS, y(PlateMenu.MODULE_Y) + 5, Theme.DIM);
            return;
        }
        if (filtering()) {
            int first = menu.page * CardSettings.SAMPLES;
            for (int i = 0; i < CardSettings.SAMPLES; i++) {
                Theme.slot(g, FILTER_X + i * 18, y(PlateMenu.STICK_Y));
                if (first + i < menu.filter.size()) FluidPicture.item(g, menu.filter.get(first + i), FILTER_X + i * 18 + 1, y(PlateMenu.STICK_Y) + 1);
            }
        }
        if (is(CardKind.MACHINE) && menu.count > 1) Theme.text(g, font, Text.of("plate.sticks.one"), Layout.WORDS, y(PlateMenu.STICK_Y) + 5, Theme.DIM);
        if (amounted()) Theme.text(g, font, Theme.fit(font, amount(), STEPS_X - Layout.GAP - Layout.WORDS), Layout.WORDS, y(PlateMenu.AMOUNT_Y) + 3, Theme.TEXT);
        if (machine()) Theme.text(g, font, Text.of("fabricator.sticks"), Layout.WORDS, y(PlateMenu.MODE_Y) + 3, Theme.TEXT);
        if (ranked() && !storing()) Theme.text(g, font, Text.of("plate.priority", menu.settings.priority()), Layout.WORDS, y(PlateMenu.PRIORITY_Y) + 3, Theme.TEXT);
        if (!is(CardKind.MACHINE)) Theme.text(g, font, Text.of("plate.channel.label"), Layout.WORDS, y(PlateMenu.CHANNEL_Y) + 2, Theme.TEXT);
    }

    private int filterAt() {
        if (!filtering()) return -1;
        for (int i = 0; i < CardSettings.SAMPLES; i++) if (over(FILTER_X + i * 18, y(PlateMenu.STICK_Y), 18, 18)) return menu.page * CardSettings.SAMPLES + i;
        return -1;
    }

    @Override public List<Drop> drops() {
        if (!filtering()) return List.of();
        List<Drop> out = new ArrayList<>();
        for (int i = 0; i < CardSettings.SAMPLES; i++) {
            int at = menu.page * CardSettings.SAMPLES + i;
            out.add(new Drop(new Rect2i(leftPos + FILTER_X + i * 18 + 1, topPos + y(PlateMenu.STICK_Y) + 1, 16, 16), stack -> menu.send(PlateMenu.SAMPLE, buf -> {
                buf.writeVarInt(at);
                GameCodecs.STACK_STREAM.encode(buf, stack.copyWithCount(1));
            })));
        }
        return out;
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        // The jacket of each cable, under the number of its tab.
        for (int i = 0; onPlate() && i < menu.tabs.size(); i++) {
            PlateMenu.Tab t = menu.tabs.get(i);
            int x = TABS_X + 2 + i * TAB_STEP, colour = t.type() == null ? Theme.BAD : t.colour() < 0 ? Theme.DIM : Theme.dye(t.colour());
            g.fill(x, PlateMenu.TABS_Y + ROW - 3, x + ROW - 4, PlateMenu.TABS_Y + ROW - 2, colour);
        }
        if (machine() || sided()) CROSS.forEach((side, at) -> {
            Component letter = Text.of("plate.letter." + side.getName());
            Theme.text(g, font, letter, SIDE_X + at[0] * SIDE_W + (SIDE_W - 1 - font.width(letter)) / 2, y(SIDE_Y) + at[1] * TAB_STEP + 3, colour(side) == 0 ? Theme.DIM : 0xFFFFFFFF);
        });
        int at = filterAt();
        if (at < 0) return;
        ItemStack shown = at < menu.filter.size() ? menu.filter.get(at) : ItemStack.EMPTY;
        tip(g, List.of(shown.isEmpty() ? Text.of("plate.filter.tip") : Keys.in(minecraft.player.level().registryAccess()).name(shown)));
    }

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        int at = filterAt();
        if (at >= 0) {
            menu.send(PlateMenu.FILTER, buf -> buf.writeVarInt(at));
            return true;
        }
        return super.mouseClicked(event.x(), event.y(), event.button());
    }
}
