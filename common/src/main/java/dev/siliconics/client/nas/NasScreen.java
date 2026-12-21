package dev.siliconics.client.nas;

import dev.siliconics.Text;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.client.ui.UiButton;
import dev.siliconics.core.storage.RaidArray;
import dev.siliconics.core.storage.RaidLevel;
import dev.siliconics.nas.Nas;
import dev.siliconics.nas.NasMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The NAS manager: the drive bays, the arrays made from them, and the backups. */
final class NasScreen extends SyncedScreen<NasMenu> {
    private static final int BAYS = 0, ARRAY = 1, SNAPS = 2;
    private static final int LEFT = 6, INNER = NasMenu.WIDTH - 2 * LEFT;
    private static final int MAP_TOP = 84, STRIPES = 4, ROW = 10, LIST_TOP = 80, LIST_STEP = 15, LISTED = 3;
    private static final int DATA = 0xFF2F4A63, COPY = 0xFF35584A, PARITY = 0xFF6B5326;

    /** Bays ticked for a new array, one bit each. */
    private int chosen;
    private RaidLevel level = RaidLevel.RAID5;
    private @Nullable UUID picked, armed;
    private int scroll;

    NasScreen(NasMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, NasMenu.WIDTH, 240); }

    @Override protected Component heading() { return Component.literal(menu.name); }

    @Override protected void slotClicked(@Nullable SlotWidget widget, int slot, int button, ContainerInput input) {
        // The bays are hidden on the other tabs, so a shift-click there must not fill one.
        if (menu.tab != BAYS && input == ContainerInput.QUICK_MOVE) return;
        super.slotClicked(widget, slot, button, input);
    }

    @Override protected void build() {
        String[] tabs = {"nas.tab.bays", "nas.tab.array", "nas.tab.snaps"};
        for (int i = 0; i < tabs.length; i++) {
            int tab = i;
            tab(i, Text.of(tabs[i]), () -> { menu.tab = tab; armed = null; }).on(() -> menu.tab == tab);
        }
        light(Text.of("nas.light.raid"), this::raidLevel, this::raidFigures);
        light(Text.of("nas.light.disk"), this::diskLevel, () -> List.of(used(menu.usedKb, menu.capacityKb)));
        light(Text.of("nas.light.backup"), this::backupLevel, this::backupFigures);
        buildBays();
        buildArray();
        buildSnaps();
    }

    private void buildBays() {
        priorities(4, NasMenu.WIDTH - 88, 138, () -> menu.priority, () -> menu.take,
                to -> menu.send(NasMenu.PRIORITY, b -> b.writeInt((int) to)), to -> menu.send(NasMenu.TAKE, b -> b.writeInt((int) to)), () -> menu.tab == BAYS);
        for (int i = 0; i < menu.bays; i++) {
            int bay = i;
            button(NasMenu.bayX(menu.bays, i), NasMenu.bayY(i) + 26, 18, 11, Text.of("nas.spare"), () -> menu.send(NasMenu.SPARE, b -> b.writeVarInt(bay)))
                    .shown(() -> menu.tab == BAYS).on(() -> bay(bay) != null && bay(bay).spare()).tip(() -> List.of(Text.of("nas.spare.tip")));
        }
    }

    private void buildArray() {
        int step = Math.min(28, INNER / menu.bays);
        int first = (NasMenu.WIDTH - menu.bays * step) / 2;
        for (int i = 0; i < menu.bays; i++) {
            int bay = i;
            button(first + i * step, 24, step - 1, 16, Component.literal(Integer.toString(i + 1)), () -> tick(bay))
                    .shown(() -> menu.tab == ARRAY)
                    .on(() -> (chosen & 1 << bay) != 0 || chosen == 0 && shown() != null && shown().bay().contains(bay))
                    .usable(() -> holding(bay) != null || free(bay))
                    .tip(() -> List.of(Text.of("nas.bay", bay + 1), state(bay)));
        }
        List<RaidLevel> offered = new ArrayList<>();
        for (RaidLevel l : RaidLevel.values()) if (Nas.offers(menu.bays, l)) offered.add(l);
        int label = font.width(Text.of("nas.light.raid")) + 6, w = (INNER - label) / offered.size();
        for (int i = 0; i < offered.size(); i++) {
            RaidLevel l = offered.get(i);
            button(LEFT + label + i * w, 44, w - 1, 16, Component.literal(l.name().substring(4)), () -> level = l).tip(() -> List.of(name(l)))
                    .shown(() -> menu.tab == ARRAY && shown() == null).on(() -> level == l).usable(() -> l.allows(Integer.bitCount(chosen)));
        }
        button(LEFT, 137, INNER, 16, Text.of("nas.array.make"), () -> {
            int mask = chosen;
            menu.send(NasMenu.MAKE, b -> { b.writeVarInt(level.ordinal()); b.writeVarInt(mask); });
            chosen = 0;
            picked = null;
        }).shown(() -> menu.tab == ARRAY && shown() == null).usable(() -> level.allows(Integer.bitCount(chosen)) && Nas.offers(menu.bays, level));
        button(LEFT, 137, INNER, 16, Text.of("nas.array.remove"), this::remove)
                .shown(() -> menu.tab == ARRAY && shown() != null)
                .label(() -> Text.of(confirming() ? "nas.array.confirm" : "nas.array.remove"))
                .tip(() -> confirming() ? List.of(Text.of("nas.array.confirm.tip")) : List.of());
    }

    private void buildSnaps() {
        button(LEFT, 24, INNER, 16, Text.of("nas.schedule.off"), () -> {
            int next = (menu.schedule.ordinal() + 1) % Nas.Schedule.values().length;
            menu.send(NasMenu.SCHEDULE, b -> b.writeVarInt(next));
        }).shown(() -> menu.tab == SNAPS).label(() -> Text.of("nas.schedule." + menu.schedule.name().toLowerCase(Locale.ROOT)));
        button(LEFT, 42, INNER, 16, Text.of("nas.target.none"), this::nextTarget).shown(() -> menu.tab == SNAPS).label(this::targetLabel);
        button(LEFT, 60, INNER, 16, Text.of("nas.backup.now"), () -> menu.send(NasMenu.SNAPSHOT)).shown(() -> menu.tab == SNAPS).usable(() -> menu.running);
        for (int i = 0; i < LISTED; i++) {
            int row = i;
            button(LEFT + INNER - 48, LIST_TOP + i * LIST_STEP, 48, 14, Text.of("nas.backup.restore"), () -> {
                NasMenu.BackupView b = listed(row);
                if (b != null) menu.send(NasMenu.RESTORE, out -> UUIDUtil.STREAM_CODEC.encode(out, b.id()));
            }).shown(() -> menu.tab == SNAPS && listed(row) != null).usable(() -> menu.running).tip(() -> List.of(Text.of("nas.backup.restore.tip")));
        }
    }

    /** Puts "Click to eject" on the drives in the bays, and says what an empty bay takes. */
    @Override protected void updateSlotWidgets() {
        SlotWidget.TooltipProvider other = SlotWidget.defaultTooltip(minecraft);
        SlotWidget.TooltipProvider inBay = new SlotWidget.TooltipProvider() {
            @Override public Tooltip forFilledSlot(Slot slot, ItemStack contents) {
                List<Component> lines = new ArrayList<>(Screen.getTooltipFromItem(minecraft, contents));
                lines.add(Text.of("nas.eject"));
                return Tooltip.createForItem(lines, contents);
            }
            @Override public Tooltip forEmptySlot(Slot slot) { return Tooltip.create(Text.of("nas.empty_bay")); }
        };
        List<SlotWidget> widgets = new ArrayList<>();
        for (Slot slot : menu.slots) widgets.add(new SlotWidget(slot, minecraft, imageWidth, leftPos, topPos, slot.index < menu.bays ? inBay : other));
        setSlotWidgets(widgets);
    }

    // ------------------------------------------------------------------ what the view says
    private NasMenu.@Nullable BayView bay(int i) { return i < menu.view.size() ? menu.view.get(i) : null; }

    private NasMenu.@Nullable ArrayView holding(int bay) {
        for (NasMenu.ArrayView a : menu.arrayViews) if (a.bay().contains(bay)) return a;
        return null;
    }

    private boolean free(int bay) {
        NasMenu.BayView v = bay(bay);
        return v != null && holding(bay) == null && (v.light() == Nas.Light.HEALTHY || v.light() == Nas.Light.WORN);
    }

    /** The array on show in the array tab, or null while a new one is being put together. */
    private NasMenu.@Nullable ArrayView shown() {
        if (chosen != 0 || menu.arrayViews.isEmpty()) return null;
        for (NasMenu.ArrayView a : menu.arrayViews) if (a.id().equals(picked)) return a;
        return menu.arrayViews.getFirst();
    }

    private void tick(int bay) {
        NasMenu.ArrayView in = holding(bay);
        armed = null;
        if (in != null) {
            picked = in.id();
            chosen = 0;
        } else chosen ^= 1 << bay;
    }

    private boolean confirming() { return shown() != null && shown().id().equals(armed); }

    private void remove() {
        NasMenu.ArrayView a = shown();
        if (a == null) return;
        boolean sure = confirming();
        menu.send(NasMenu.REMOVE, b -> { UUIDUtil.STREAM_CODEC.encode(b, a.id()); b.writeBoolean(sure); });
        // Only an array that cannot be read can be removed with things on it, and that takes a second press.
        armed = !sure && a.state() == RaidArray.State.OFFLINE ? a.id() : null;
    }

    private void nextTarget() {
        if (menu.targets.isEmpty()) return;
        int at = 0;
        for (int i = 0; i < menu.targets.size(); i++) if (menu.targets.get(i).id() == menu.target) at = i + 1;
        long next = menu.targets.get(at % menu.targets.size()).id();
        menu.send(NasMenu.TARGET, b -> b.writeVarLong(next));
        scroll = 0;
    }

    private Component targetLabel() {
        for (NasMenu.Choice c : menu.targets) if (c.id() == menu.target) return Text.of("nas.target", c.name());
        return Text.of("nas.target.none");
    }

    private NasMenu.@Nullable BackupView listed(int row) {
        int i = Math.min(scroll, Math.max(0, menu.backups.size() - LISTED)) + row;
        return i < menu.backups.size() ? menu.backups.get(i) : null;
    }

    private static Component name(RaidLevel level) { return Text.of("nas.level." + level.name().toLowerCase(Locale.ROOT)); }
    private static Component used(double used, double capacity) { return Text.of("nas.capacity", Text.size(used), Text.size(capacity)); }
    private Component state(int bay) {
        NasMenu.BayView v = bay(bay);
        return Text.of("nas.drive." + (v == null ? Nas.Light.EMPTY : v.light()).name().toLowerCase(Locale.ROOT));
    }
    private static Component survives(NasMenu.ArrayView a) {
        if (a.state() == RaidArray.State.OFFLINE) return Text.of("nas.array.offline");
        return a.survives() == 0 ? Text.of("nas.array.survives_none") : a.survives() == 1 ? Text.of("nas.array.survives_one") : Text.of("nas.array.survives", a.survives());
    }
    private static Component rebuilding(long ticks) {
        long seconds = ticks / 20;
        return Text.of("nas.array.rebuilding", String.format(Locale.UK, "%d:%02d", seconds / 60, seconds % 60));
    }

    private Theme.Level raidLevel() {
        if (!menu.running || menu.arrayViews.isEmpty()) return Theme.Level.OFF;
        Theme.Level out = Theme.Level.OK;
        for (NasMenu.ArrayView a : menu.arrayViews) {
            if (a.state() == RaidArray.State.OFFLINE) return Theme.Level.BAD;
            if (a.state() == RaidArray.State.DEGRADED) out = Theme.Level.WARN;
            else if (a.state() == RaidArray.State.REBUILDING && out == Theme.Level.OK) out = Theme.Level.LINK;
        }
        return out;
    }
    private List<Component> raidFigures() {
        List<Component> out = new ArrayList<>();
        for (NasMenu.ArrayView a : menu.arrayViews) {
            out.add(name(a.level()).copy().append(" ").append(used(a.usedKb(), a.capacityKb())));
            out.add(survives(a));
        }
        return out.isEmpty() ? List.of(Text.of("nas.array.none")) : out;
    }
    private Theme.Level diskLevel() {
        if (!menu.running) return Theme.Level.OFF;
        Theme.Level out = Theme.Level.OFF;
        for (NasMenu.BayView v : menu.view) {
            if (v.light() == Nas.Light.FAILED) return Theme.Level.BAD;
            if (v.light() == Nas.Light.WORN) out = Theme.Level.WARN;
            else if (v.light() == Nas.Light.REBUILDING && out != Theme.Level.WARN) out = Theme.Level.LINK;
            else if (v.light() != Nas.Light.EMPTY && out == Theme.Level.OFF) out = Theme.Level.OK;
        }
        return out;
    }
    private Theme.Level backupLevel() {
        if (!menu.running) return Theme.Level.OFF;
        if (menu.progress > 0) return Theme.Level.LINK;
        if (!menu.backups.isEmpty()) return Theme.Level.OK;
        return menu.schedule == Nas.Schedule.OFF ? Theme.Level.OFF : Theme.Level.WARN;
    }
    private List<Component> backupFigures() {
        if (menu.backups.isEmpty()) return List.of(Text.of("nas.backup.none"));
        NasMenu.BackupView b = menu.backups.getFirst();
        return List.of(Text.of("nas.backup.row", b.source(), b.minutes()));
    }

    // ------------------------------------------------------------------ drawing
    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        switch (menu.tab) {
            case BAYS -> drawBays(g);
            case ARRAY -> drawArray(g);
            default -> drawSnaps(g);
        }
    }

    private void drawBays(GuiGraphicsExtractor g) {
        for (int i = 0; i < menu.bays; i++) {
            NasMenu.BayView v = bay(i);
            Theme.Level light = v == null || !menu.running ? Theme.Level.OFF : switch (v.light()) {
                case EMPTY -> Theme.Level.OFF;
                case HEALTHY -> Theme.Level.OK;
                case WORN, FOREIGN -> Theme.Level.WARN;
                case FAILED -> Theme.Level.BAD;
                case REBUILDING -> Theme.Level.LINK;
            };
            Theme.led(g, light, NasMenu.bayX(menu.bays, i) + 6, NasMenu.bayY(i) + 20);
        }
        Theme.meter(g, menu.capacityKb <= 0 ? 0 : menu.usedKb / menu.capacityKb, menu.usedKb >= menu.capacityKb ? Theme.Level.WARN : Theme.Level.OK, LEFT, 108, INNER);
        List<Component> attention = new ArrayList<>();
        if (!menu.running) attention.add(Text.of("nas.off"));
        for (int i = 0; i < menu.view.size(); i++) if (menu.view.get(i).light() == Nas.Light.FAILED) attention.add(Text.of("nas.has_failed", i + 1));
        if (menu.arrayViews.stream().anyMatch(a -> a.state() == RaidArray.State.OFFLINE)) attention.add(Text.of("nas.array_offline"));
        if (!menu.note.isEmpty()) attention.add(Text.of("nas." + menu.note));
        int y = 120;
        for (Component line : attention) {
            int lines = font.split(line, INNER).size();
            if (y + lines * 9 > 138) break;
            g.textWithWordWrap(font, line, LEFT, y, INNER, Theme.WARN, false);
            y += lines * 9 + 2;
        }
    }

    private void drawArray(GuiGraphicsExtractor g) {
        NasMenu.ArrayView a = shown();
        if (a != null) {
            Theme.text(g, font, name(a.level()), LEFT, 46, Theme.TEXT);
            Theme.textRight(g, font, Component.literal(Text.size(a.usedKb()) + " / " + Text.size(a.capacityKb())), LEFT + INNER, 46, Theme.DIM);
            Theme.text(g, font, Theme.fit(font, survives(a), INNER), LEFT, 56, a.survives() == 0 ? Theme.WARN : Theme.TEXT);
            Component line = !menu.note.isEmpty() ? Text.of("nas." + menu.note) : a.ticksLeft() > 0 ? rebuilding(a.ticksLeft()) : null;
            if (line != null) g.textWithWordWrap(font, line, LEFT, 66, INNER, menu.note.isEmpty() ? Theme.LINK : Theme.WARN, false);
            List<Component> heads = new ArrayList<>();
            List<Integer> colours = new ArrayList<>();
            for (int i = 0; i < a.slots().size(); i++) {
                heads.add(Component.literal(a.bay().get(i) < 0 ? "-" : Integer.toString(a.bay().get(i) + 1)));
                colours.add(switch (a.slots().get(i)) {
                    case OK -> Theme.OK;
                    case REBUILDING -> Theme.LINK;
                    case FAILED, MISSING -> Theme.BAD;
                });
            }
            stripes(g, a.level(), heads, colours);
            return;
        }
        Theme.text(g, font, Text.of("nas.light.raid"), LEFT, 48, Theme.TEXT);
        int count = Integer.bitCount(chosen);
        boolean fits = level.allows(count) && Nas.offers(menu.bays, level);
        Component line = !menu.note.isEmpty() ? Text.of("nas." + menu.note) : !fits ? Text.of("nas.array.none") : Text.of("nas.array.after", survivors(level, count));
        g.textWithWordWrap(font, line, LEFT, 66, INNER, menu.note.isEmpty() ? Theme.DIM : Theme.WARN, false);
        if (!fits) return;
        List<Component> heads = new ArrayList<>();
        List<Integer> colours = new ArrayList<>();
        for (int i = 0; i < menu.bays; i++) {
            if ((chosen & 1 << i) == 0) continue;
            heads.add(Component.literal(Integer.toString(i + 1)));
            colours.add(Theme.DIM);
        }
        stripes(g, level, heads, colours);
    }

    private static int survivors(RaidLevel level, int drives) {
        return switch (level) {
            case RAID0 -> 0;
            case RAID1 -> drives - 1;
            case RAID5, RAID10 -> 1;
            case RAID6 -> 2;
        };
    }

    /** Where the data and the parity of the first few stripes go. Equal numbers are copies of one another. */
    private void stripes(GuiGraphicsExtractor g, RaidLevel level, List<Component> heads, List<Integer> colours) {
        int slots = heads.size();
        int w = Math.min(20, INNER / slots);
        int left = (NasMenu.WIDTH - slots * w) / 2;
        for (int s = 0; s < slots; s++) {
            Theme.text(g, font, heads.get(s), left + s * w + (w - font.width(heads.get(s))) / 2, MAP_TOP, colours.get(s));
        }
        int block = 1;
        for (int r = 0; r < STRIPES; r++) {
            int p = level == RaidLevel.RAID5 ? slots - 1 - r % slots : level == RaidLevel.RAID6 ? Math.floorMod(slots - 2 - r, slots) : -1;
            int q = level == RaidLevel.RAID6 ? (p + 1) % slots : -1;
            for (int s = 0; s < slots; s++) {
                String text = s == p ? "P" : s == q ? "Q" : Integer.toString(switch (level) {
                    case RAID0, RAID5, RAID6 -> block++;
                    case RAID1 -> r + 1;
                    case RAID10 -> r * (slots / 2) + s / 2 + 1;
                });
                int x = left + s * w, y = MAP_TOP + 10 + r * ROW;
                g.fill(x + 1, y, x + w, y + ROW - 1, s == p || s == q ? PARITY : level == RaidLevel.RAID1 || level == RaidLevel.RAID10 ? COPY : DATA);
                Theme.text(g, font, Component.literal(text), x + (w - font.width(text) + 1) / 2, y + 1, Theme.TEXT);
            }
        }
    }

    private void drawSnaps(GuiGraphicsExtractor g) {
        for (int i = 0; i < LISTED; i++) {
            NasMenu.BackupView b = listed(i);
            if (b != null) Theme.text(g, font, Theme.fit(font, Text.of("nas.backup.row", b.source(), b.minutes()), INNER - 52), LEFT, LIST_TOP + i * LIST_STEP + 3, Theme.TEXT);
        }
        if (menu.backups.isEmpty()) Theme.text(g, font, Theme.fit(font, Text.of("nas.backup.none"), INNER), LEFT, LIST_TOP + 3, Theme.DIM);
        if (menu.progress > 0) {
            Theme.text(g, font, Text.of("nas.backup.working", Text.percent(menu.progress)), LEFT, 128, Theme.LINK);
            Theme.meter(g, menu.progress, Theme.Level.OK, LEFT, 139, INNER);
        } else if (!menu.note.isEmpty()) g.textWithWordWrap(font, Text.of("nas." + menu.note), LEFT, 128, INNER, Theme.WARN, false);
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (menu.tab == BAYS) {
            if (over(LEFT, 108, INNER, 8)) tip(g, List.of(used(menu.usedKb, menu.capacityKb)));
            for (int i = 0; i < menu.bays; i++) {
                NasMenu.BayView v = bay(i);
                if (v == null || !over(NasMenu.bayX(menu.bays, i), NasMenu.bayY(i) + 19, 18, 7)) continue;
                tip(g, v.light() == Nas.Light.EMPTY ? List.of(Text.of("nas.bay", i + 1), state(i))
                        : List.of(Text.of("nas.bay", i + 1), state(i), Text.of("nas.health", v.health() + "%")));
            }
        } else if (menu.tab == SNAPS) {
            for (int i = 0; i < LISTED; i++) {
                NasMenu.BackupView b = listed(i);
                if (b != null && over(LEFT, LIST_TOP + i * LIST_STEP, INNER - 52, 14)) {
                    tip(g, List.of(Text.of("nas.backup.row", b.source(), b.minutes()), Component.literal(Text.size(b.sizeKb()))));
                }
            }
        }
    }

    @Override public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (menu.tab == SNAPS && menu.backups.size() > LISTED) {
            scroll = Math.max(0, Math.min(menu.backups.size() - LISTED, scroll - (int) Math.signum(scrollY)));
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }
}
