package dev.siliconics.client.automation;

import dev.siliconics.core.Maths;
import dev.siliconics.client.ui.FluidPicture;
import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.UnknownItem;
import dev.siliconics.automation.Filter;
import dev.siliconics.automation.FilterItem;
import dev.siliconics.automation.FilterMenu;
import dev.siliconics.client.Suggest;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.TextField;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.core.ResKey;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.KeyEvent;
import dev.siliconics.mc.MouseButtonEvent;
import dev.siliconics.menu.Layout;
import dev.siliconics.platform.Platform;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The lines of an advanced filter. An item put in the slot offers itself, its tags and its mod, and a name can be typed as well. */
final class AdvancedFilterScreen extends SyncedScreen<FilterMenu> {
    private static final int LEFT = Layout.MARGIN, WIDE = FilterMenu.LINES_WIDTH - 2 * LEFT, FIELD_X = LEFT + Layout.SLOT + Layout.SPLIT, FIELD_Y = FilterMenu.ADD_Y + 2, ADD = 40,
            FIELD_W = WIDE - Layout.SLOT - 2 * Layout.SPLIT - ADD, INNER_X = LEFT + 2, INNER_Y = FilterMenu.LINES_Y + 2, INNER_W = WIDE - 4,
            CROSS_X = INNER_X + INNER_W - 3 - Layout.BUTTON, RULE = 36, RULE_X = CROSS_X - Layout.SPLIT - RULE, NAME_X = INNER_X + 22, SIDE = WIDE - Layout.NINE - 2 * Layout.GAP;

    private TextField name;
    private @Nullable Suggest suggest;
    /** The example whose names are offered, so that a new one opens the list. */
    private ItemStack offered = ItemStack.EMPTY;
    private int scroll;
    private boolean unknown;

    /** What a line looks like. Finding the first item of a tag for every line and every frame would be slow. */
    private record Look(ItemStack icon, Component name, Component kind, Component count) {}
    private final Map<Filter.Line, Look> looks = new HashMap<>();

    AdvancedFilterScreen(FilterMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, menu.width(), Layout.height(menu.playerY())); }

    @Override protected void build() {
        String typed = name == null ? "" : name.getValue();
        name = field(FIELD_X, FIELD_Y, FIELD_W, Text.of("filter.hint"));
        name.setMaxLength(Filter.LONGEST);
        name.setHint(Text.of("filter.hint"));
        name.setValue(typed);
        name.setResponder(text -> {
            unknown = false;
            suggest = Suggest.filter(text.strip().toLowerCase(Locale.ROOT), this::add, font, name.getX(), name.getY() - 1, name.getY() + name.getHeight() + 1, width - 2, height - 2);
        });
        button(FIELD_X + FIELD_W + Layout.SPLIT, FIELD_Y, ADD, Layout.BUTTON, Text.of("filter.add"), this::add).usable(() -> !name.getValue().isBlank() && menu.filter.lines().size() < Filter.LINES);
        for (int i = 0; i < FilterMenu.ROWS; i++) {
            int row = i, y = INNER_Y + i * FilterMenu.ROW + 1;
            button(RULE_X, y, RULE, Layout.BUTTON, Component.empty(), () -> menu.send(FilterMenu.NOT, buf -> buf.writeVarInt(row + scroll)))
                    .label(() -> line(row) == null ? Component.empty() : line(row).not() ? Text.of("filter.not").copy().withStyle(s -> s.withColor(Theme.WARN)) : Text.of("filter.allow").copy().withStyle(s -> s.withColor(Theme.OK)))
                    .tip(() -> List.of(Text.of(line(row) != null && line(row).not() ? "filter.not.tip" : "filter.allow.tip"))).shown(() -> line(row) != null);
            button(CROSS_X, y, Layout.BUTTON, Layout.BUTTON, Component.literal("x"), () -> menu.send(FilterMenu.REMOVE, buf -> buf.writeVarInt(row + scroll))).danger()
                    .tip(() -> List.of(Text.of("filter.remove"))).shown(() -> line(row) != null);
        }
        button(LEFT, FilterMenu.LINES_RULE_Y, SIDE, Layout.BUTTON, Text.of("plate.kind_only"), () -> menu.send(FilterMenu.KIND_ONLY)).on(() -> menu.filter.kindOnly()).tip(() -> List.of(Text.of("filter.kind_only.tip")));
        FilterScreens.wayBack(menu, () -> tab(0, Text.of("plate.back"), () -> menu.send(FilterMenu.BACK)));
    }

    private Filter.@Nullable Line line(int row) {
        List<Filter.Line> lines = menu.filter.lines();
        return row + scroll < lines.size() ? lines.get(row + scroll) : null;
    }

    // ------------------------------------------------------------------ adding
    /** Adds what is typed. Words that name nothing take the best suggestion. */
    private void add() {
        String typed = name.getValue().strip().toLowerCase(Locale.ROOT);
        if (FilterMenu.read(typed) != null) add(typed);
        else if (suggest != null) suggest.take();
        else unknown = !typed.isEmpty();
    }
    private void add(String word) {
        ItemStack example = menu.example();
        // The example may have data of its own, such as an enchantment, which its id does not tell.
        boolean itself = name.getValue().isBlank() && !example.isEmpty() && (Object) FilterMenu.read(word) instanceof Filter.Line line && !line.keys().isEmpty()
                && line.keys().get(0).equals(ResKey.item(BuiltInRegistries.ITEM.getKey(example.getItem()).toString()));
        if (itself) menu.send(FilterMenu.ADD_EXAMPLE);
        else menu.send(FilterMenu.ADD, buf -> buf.writeUtf(word, Filter.LONGEST));
        name.setValue("");
        suggest = null;
        scroll = Math.max(0, menu.filter.lines().size() + 1 - FilterMenu.ROWS);
    }

    @Override protected void containerTick() {
        super.containerTick();
        scroll = Maths.clamp(scroll, 0, Math.max(0, menu.filter.lines().size() - FilterMenu.ROWS));
        ItemStack now = menu.example();
        if (ItemStack.isSameItemSameTags(now, offered)) return;
        offered = now.copy();
        suggest = null;
        name.setValue("");
        if (!now.isEmpty()) offer();
    }
    private void offer() {
        ResKey holds = Keys.marked(offered);
        if (holds == null) holds = Platform.GET.fluidIn(minecraft.player.level().registryAccess(), offered);
        suggest = Suggest.example(offered, holds, this::add, font, name.getX(), name.getY() - 1, name.getY() + name.getHeight() + 1, width - 2, height - 2);
    }

    @Override public List<Drop> drops() { return FilterScreens.drops(menu, window()); }

    // ------------------------------------------------------------------ input
    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        KeyEvent event = new KeyEvent(keyCode, scanCode, modifiers);
        if (suggest != null) {
            if (event.isEscape()) { suggest = null; return true; }
            if (suggest.key(event, true)) return true;
        }
        if (name.isFocused() && event.isConfirmation()) { add(); return true; }
        // The key of the inventory is a letter while something is typed.
        if (name.isFocused() && !event.isEscape()) return name.keyPressed(event.key(), event.scancode(), event.modifiers()) || true;
        return super.keyPressed(event.key(), event.scancode(), event.modifiers());
    }
    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        if (suggest != null) {
            if (suggest.over(event.x(), event.y())) { suggest.click(event.y()); return true; }
            suggest = null;
        }
        // A click on the example without anything in the hand offers its names again.
        if (menu.getCarried().isEmpty() && !offered.isEmpty() && event.isLeftMouse() && over(LEFT, FilterMenu.ADD_Y, Layout.SLOT, Layout.SLOT)) { offer(); return true; }
        return super.mouseClicked(event.x(), event.y(), event.button());
    }
    @Override public boolean mouseScrolled(double x, double y, double scrollY) {
        double scrollX = 0;
        if (suggest != null && suggest.over(x, y)) { suggest.scroll(scrollY); return true; }
        if (over(LEFT, FilterMenu.LINES_Y, WIDE, FilterMenu.LINES_H)) {
            scroll = Maths.clamp(scroll - (int) Math.signum(scrollY), 0, Math.max(0, menu.filter.lines().size() - FilterMenu.ROWS));
            return true;
        }
        return super.mouseScrolled(x, y, scrollY);
    }

    // ------------------------------------------------------------------ drawing
    private Look look(Filter.Line line) {
        return looks.computeIfAbsent(line, l -> {
            Keys keys = Keys.in(minecraft.player.level().registryAccess());
            Component name = FilterItem.name(keys, l);
            if (!l.keys().isEmpty()) return new Look(keys.shown(l.keys().get(0)), name, Text.of(switch (l.keys().get(0).kind()) { case ITEM -> "filter.item"; case FLUID -> "filter.fluid"; case GAS -> "filter.chemical"; }), Component.empty());
            return new Look(first(keys, l), name, Text.of(l.mod() ? "filter.mod" : "filter.tag"), Suggest.count(l.text()));
        });
    }
    /** How wide a name may be before the word for its kind. */
    private int room(Look look) { return RULE_X - 2 * Layout.GAP - font.width(look.kind) - NAME_X; }
    private static ItemStack first(Keys keys, Filter.Line line) {
        if (line.mod()) {
            String mod = line.text().substring(1);
            return BuiltInRegistries.ITEM.stream().filter(i -> BuiltInRegistries.ITEM.getKey(i).getNamespace().equals(mod) && !(i instanceof UnknownItem)).map(ItemStack::new).filter(s -> !s.isEmpty()).findFirst().orElse(ItemStack.EMPTY);
        }
        ResourceLocation id = line.tagId();
        if (id == null) return ItemStack.EMPTY;
        var items = BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, id));
        if (items.isPresent() && items.get().size() > 0) return new ItemStack(items.get().get(0).value());
        return BuiltInRegistries.FLUID.getTag(TagKey.create(Registries.FLUID, id)).flatMap(t -> t.stream().findFirst()).map(f -> keys.shown(ResKey.fluid(BuiltInRegistries.FLUID.getKey(f.value()).toString()))).orElse(ItemStack.EMPTY);
    }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        List<Filter.Line> lines = menu.filter.lines();
        Theme.textRight(g, font, Text.of("filter.count", lines.size(), Filter.LINES), menu.width() - Layout.WORDS, 8, Theme.DIM);
        Theme.draw(g, "inset", LEFT, FilterMenu.LINES_Y, WIDE, FilterMenu.LINES_H);
        for (int i = 0; i < FilterMenu.ROWS; i++) {
            Filter.Line line = line(i);
            if (line == null) break;
            int y = INNER_Y + i * FilterMenu.ROW;
            Look look = look(line);
            if (over(INNER_X, y, INNER_W, FilterMenu.ROW)) g.fill(INNER_X, y, INNER_X + INNER_W, y + FilterMenu.ROW, Theme.PLATE);
            if (!look.icon.isEmpty() && !FluidPicture.marked(g, look.icon, INNER_X + 2, y)) g.fakeItem(look.icon, INNER_X + 2, y);
            Theme.textRight(g, font, look.kind, RULE_X - Layout.GAP, y + 4, Theme.MUTED);
            Theme.text(g, font, Theme.fit(font, look.name, room(look)), NAME_X, y + 4, Theme.TEXT);
        }
        if (lines.isEmpty()) words(g, LEFT + Layout.PAD, FilterMenu.LINES_Y + Layout.PAD, WIDE - 2 * Layout.PAD, 4, Text.of("filter.empty"), Theme.DIM);
        if (lines.size() > FilterMenu.ROWS) {
            int high = FilterMenu.LINES_H - 4, length = Math.max(6, high * FilterMenu.ROWS / lines.size()), from = (high - length) * scroll / (lines.size() - FilterMenu.ROWS);
            g.fill(INNER_X + INNER_W - 2, INNER_Y + from, INNER_X + INNER_W, INNER_Y + from + length, Theme.DIM);
        }
        words(g, Layout.WORDS, FilterMenu.LINES_RULE_Y + Layout.BUTTON + Layout.GAP + 2, SIDE, 4, Text.of(unknown ? "filter.unknown" : "filter.rule"), unknown ? Theme.WARN : Theme.DIM);
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (menu.example().isEmpty() && over(LEFT, FilterMenu.ADD_Y, Layout.SLOT, Layout.SLOT)) tip(g, List.of(Text.of("filter.example")));
        for (int i = 0; i < FilterMenu.ROWS && suggest == null; i++) {
            Filter.Line line = line(i);
            // How many things a tag or mod has is only said here, and so is a name that is too long for its row.
            if (line == null || !over(INNER_X, INNER_Y + i * FilterMenu.ROW, RULE_X - INNER_X, FilterMenu.ROW)) continue;
            Look look = look(line);
            if (!look.count.getString().isEmpty()) tip(g, List.of(look.name, look.count));
            else if (font.width(look.name) > room(look)) tip(g, List.of(look.name));
        }
        if (suggest == null) return;
        // The list is placed on the screen, and this is drawn in the window.
        g.pose().pushMatrix();
        g.pose().translate(-leftPos, -topPos);
        suggest.draw(g, font, mouseX, mouseY);
        g.pose().popMatrix();
    }
}
