package dev.siliconics.automation;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Keys;
import dev.siliconics.Siliconics;
import dev.siliconics.Text;
import dev.siliconics.block.ModelBox;
import dev.siliconics.cable.CableBlock;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.CablePart;
import dev.siliconics.core.CableType;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.Side;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.core.net.NetGraph;
import dev.siliconics.core.security.Right;
import dev.siliconics.network.CraftRunner;
import dev.siliconics.network.GraphCodecs;
import dev.siliconics.network.Mount;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.network.PowerGrid;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import dev.siliconics.platform.Platform;
import dev.siliconics.platform.ResourcePort;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.ToIntFunction;
import java.util.Locale;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/** The flat plate where cables meet a block. Cards inside it decide what moves. */
public final class PortPlate extends CablePart implements MenuProvider {
    /** Cards are kept in groups of four: one for every cable, one for each port, and one for the cable the plate is tapped into. */
    public static final int CARDS = 4, PORTS = 9, GROUPS = PORTS + 2, SLOTS = CARDS * GROUPS;

    /** What a plate item carries: its cards, and whether it came from a cable for nothing. */
    public record Kept(List<ItemStack> cards, boolean free) {
        static final Codec<Kept> CODEC = RecordCodecBuilder.create(i -> i.group(
                ItemStack.OPTIONAL_CODEC.listOf().fieldOf("cards").forGetter(Kept::cards), Codec.BOOL.fieldOf("free").forGetter(Kept::free)).apply(i, Kept::new));
        // Data components are compared, and stacks do not compare by themselves.
        @Override public boolean equals(Object o) { return o instanceof Kept k && k.free == free && ItemStack.listMatches(k.cards, cards); }
        @Override public int hashCode() { return ItemStack.hashStackList(cards) * 31 + Boolean.hashCode(free); }
    }

    public enum Light { OK, WAITING, CUT }


    private final SimpleContainer cards = new SimpleContainer(SLOTS) {
        @Override public int getMaxStackSize() { return 1; }
        @Override public boolean canPlaceItem(int slot, ItemStack stack) { return stack.getItem() instanceof CardItem; }
        @Override public void setChanged() { super.setChanged(); cardsChanged(); }
    };
    private final CardRun[] runs = new CardRun[SLOTS];
    private final Device device;
    private final Buffer power = new Buffer(20L * Automation.FEED.get(), () -> this.cable.setChanged());
    /** What pipes of other mods pushed in, until an import card hands it on. Its room goes by the card, see {@link #energy}. */
    private final Buffer pushed = new Buffer(Long.MAX_VALUE / 4, () -> this.cable.setChanged());
    private static final int PUSH_TICKS = 2, PUSH_LASTS = 100;
    private long pushedAt = Long.MIN_VALUE / 2;
    private final Map<Direction, Platform.Neighbour> neighbours = new EnumMap<>(Direction.class);
    /** What the machine handed over by itself, until a job or storage takes it. */
    private final Map<ResKey, Long> tray = new LinkedHashMap<>();
    private static final int TRAY_KINDS = 9, TRAY_ITEMS = 64, TRAY_FLUID = 16_000;
    private boolean byHand, powerRun;
    /** The cards that stopped after an error, by slot. */
    private long broken;
    /** Whether a task of a computer holds the signal on. */
    private boolean held;
    private Light light = Light.CUT;
    private int signal;

    public PortPlate(CableEntity cable, Side side) {
        super(cable, side, Automation.PLATE);
        this.device = new Device(cable, side.ordinal());
        for (int i = 0; i < SLOTS; i++) runs[i] = new CardRun(this, i);
    }

    @Override public NetDevice device() { return device; }

    // ------------------------------------------------------------------ cards
    /** The port that the cards of a group keep to. The first group uses them all. */
    static int port(int group) { return group == 0 ? NetGraph.ANY : group == GROUPS - 1 ? NetGraph.TAP : group - 1; }
    /** The run that serves a group of cards, or 0 if there is none. */
    int runOf(int group) { return group == 0 ? 0 : device.networks().graph().runAt(device.id(), port(group)); }
    boolean holds(int group) {
        for (int i = 0; i < CARDS; i++) if (!card(group * CARDS + i).isEmpty()) return true;
        return false;
    }
    /** The name of a device, where a plate goes by the block it lies on. */
    public static Component nameOf(@Nullable NetDevice device) {
        if (device == null) return Text.of("plate.tab.far");
        if (!device.customName().isEmpty()) return device.name();
        return device.host instanceof CableEntity c && c.part(Side.ALL[device.slot]) instanceof PortPlate p ? p.targetName() : device.name();
    }
    Component targetName() { return level().isLoaded(target()) ? level().getBlockState(target()).getBlock().getName() : device.name(); }

    public SimpleContainer cards() { return cards; }
    public ItemStack card(int slot) { return cards.getItem(slot); }

    /** Puts one card from the stack into the first free slot of those that use every cable. */
    public boolean fit(ItemStack card) {
        if (!(card.getItem() instanceof CardItem)) return false;
        for (int i = 0; i < CARDS; i++) {
            if (!card(i).isEmpty()) continue;
            cards.setItem(i, card.split(1));
            return true;
        }
        return false;
    }

    /** Takes out the last card. An empty plate that no cable holds goes with it. */
    public ItemStack takeLast() {
        for (int i = SLOTS - 1; i >= 0; i--) {
            if (card(i).isEmpty()) continue;
            ItemStack out = cards.removeItemNoUpdate(i);
            cards.setChanged();
            vanishIfBare();
            return out;
        }
        return ItemStack.EMPTY;
    }

    void vanishIfBare() {
        if (temporary() && cable.strands().stream().noneMatch(s -> s.plugs(side))) cable.remove(this, false, false);
    }

    /** Call after changing a card in place. */
    void cardsChanged() {
        if (!(cable.getLevel() instanceof ServerLevel) || cable.part(side) != this) return;
        sync();
        device.changed();
        // A machine card opens the plate to what the machine pushes out.
        Platform.GET.facesChanged(level(), cable.getBlockPos());
        // So does what a plate on the other side offers this one.
        Platform.GET.facesChanged(level(), target());
        for (CardRun r : runs) r.due = 0;
        device.wake(1);
    }

    /** One line for each card, for any overlay that lists what a plate does. */
    public List<Component> summary() {
        List<Component> out = new ArrayList<>();
        for (int i = 0; i < SLOTS; i++) {
            ItemStack card = card(i);
            if (!(card.getItem() instanceof CardItem item)) continue;
            Component line = item.kind.modes().isEmpty() ? card.getHoverName()
                    : Text.of("plate.line", card.getHoverName(), Component.translatable(item.kind.modeKey(CardItem.settings(card).mode())));
            out.add(runs[i].why.problem() ? Text.of("plate.line.why", line, Text.of(runs[i].why.key())) : line);
        }
        return out;
    }

    public Light light() { return light; }
    /** Why the card in this slot moved nothing at its last run. */
    public Why why(int slot) { return slot < 0 || slot >= SLOTS ? Why.WORKED : runs[slot].why; }

    // ------------------------------------------------------------------ the block touched
    ServerLevel level() { return (ServerLevel) cable.getLevel(); }
    /** A lasting view of one side of the block touched. */
    Platform.Neighbour neighbour(Direction side) {
        return neighbours.computeIfAbsent(side, s -> ForeignPort.at(this, Platform.GET.neighbour(level(), target(), s)));
    }
    /** Stops one card for a while after its block threw. */
    void failed(CardRun r, Throwable e) {
        device.crashed("Card " + (r.slot + 1), e);
        broken |= 1L << r.slot;
        r.due = device.networks().now() + NetDevice.RETRY;
    }
    boolean stopped(CardRun r) { return (broken & 1L << r.slot) != 0; }

    Direction side(CardSettings settings) { return settings.side().orElse(direction().getOpposite()); }
    Platform.Neighbour neighbour(CardSettings settings) { return neighbour(side(settings)); }

    /** The redstone signal around the plate and its block, leaving out what cables give, so that loops cannot hold themselves. */
    int inputSignal() {
        ServerLevel level = level();
        BlockPos at = target(), own = cable.getBlockPos();
        // Nothing is read from a chunk that is not loaded, which would load it.
        int in = level.isLoaded(at) ? level.getBlockState(at).getSignal(level, at, direction()) : 0;
        for (BlockPos around : List.of(at, own)) {
            for (Direction d : Direction.values()) {
                BlockPos next = around.relative(d);
                if (next.equals(at) || next.equals(own) || !level.isLoaded(next) || level.getBlockState(next).getBlock() instanceof CableBlock) continue;
                in = Math.max(in, level.getSignal(next, d));
            }
        }
        return in;
    }

    @Override public int signal() { return signal; }

    @Override public void neighbourChanged() {
        for (CardRun r : runs) { r.due = 0; r.pulse(); }
        device.wake(1);
    }

    /** Works out the signal of all sense and receiving cards and tells the block when it changed. */
    private void giveSignal() {
        int now = held ? 15 : 0;
        for (CardRun r : runs) now = Math.max(now, r.signal());
        if (now == signal) return;
        signal = now;
        cable.lookChanged();
        level().updateNeighborsAt(target(), cable.getBlockState().getBlock());
    }

    /** Holds the signal of this plate on, or lets go of it. */
    void hold(boolean on) {
        if (held == on) return;
        held = on;
        cable.setChanged();
        giveSignal();
    }

    // ------------------------------------------------------------------ storage for the pipes of other mods
    @Override public Faces.@Nullable Access access(boolean fluid) {
        CardKind kind = fluid ? CardKind.FLUID : CardKind.ITEM;
        for (CardRun r : runs) if (r.is(kind, Mode.ACCESS)) return new PlateAccess(this, kind, false, false);
        return null;
    }

    /** The card that serves pipes just now, or null if the plate is gone or no card does. */
    @Nullable CardRun serving(CardKind kind) {
        if (cable.isRemoved() || cable.getLevel() == null || cable.part(direction()) != this) return null;
        for (CardRun r : runs) if (r.is(kind, Mode.ACCESS) && r.enabled()) return r;
        return null;
    }

    /** Keeps what a pipe put in and storage had no room for after all, until it has. */
    void keep(ResKey key, long amount) {
        tray.merge(key, amount, Long::sum);
        cable.setChanged();
        device.wake(1);
    }

    // ------------------------------------------------------------------ results handed over
    @Override public Faces.@Nullable Intake intake() {
        for (CardRun r : runs) if (r.kind() == CardKind.MACHINE) return this::arrive;
        return null;
    }
    private long arrive(ResKey key, long amount, boolean commit) {
        if (commit) {
            tray.merge(key, amount, Long::sum);
            CraftRunner.holds(device.network(), device);
            cable.setChanged();
            device.wake(1);
            return amount;
        }
        if (device.network() == null || tray.size() >= TRAY_KINDS && !tray.containsKey(key)) return 0;
        return Math.max(0, Math.min(amount, (key.kind() == ResKey.Kind.ITEM ? TRAY_ITEMS : TRAY_FLUID) - tray.getOrDefault(key, 0L)));
    }
    private void leave(ResKey key, long n) {
        if (n <= 0) return;
        tray.computeIfPresent(key, (k, had) -> had <= n ? null : had - n);
        for (CardRun r : runs) r.returned(key, n);
        if (tray.isEmpty() && device.network() != null) CraftRunner.holdsNothing(device.network(), device);
        cable.setChanged();
    }
    /** Stores what no job waits for. */
    private void emptyTray(Network network) {
        for (ResKey key : List.copyOf(tray.keySet())) {
            if (network.jobs().awaits(key)) continue;
            long in = network.insert(device, 0, key, tray.get(key), true);
            network.jobs().stored(key, in);
            leave(key, in);
        }
    }
    private List<ItemStack> trayItems(ItemStack plate) {
        List<ItemStack> out = new ArrayList<>();
        if (cable.getLevel() == null) return out;
        Keys keys = Keys.in(cable.getLevel().registryAccess());
        TrayDrops.add(keys, tray, plate, out);
        return out;
    }

    // ------------------------------------------------------------------ clicks
    @Override public boolean wants(Player player, ItemStack held) { return held.isEmpty() || held.getItem() instanceof CardItem; }

    @Override public boolean use(ServerPlayer player, ItemStack held, BlockHitResult hit) {
        boolean card = held.getItem() instanceof CardItem;
        if (!card && !held.isEmpty()) return false;
        if (card || player.isSecondaryUseActive()) {
            if (!allows(player, Right.MANAGE)) player.sendOverlayMessage(Component.translatable("siliconics.refused.manage"));
            else if (card) {
                // In creative mode too, or the card would be in the hand and in the plate.
                if (!fit(held)) player.sendOverlayMessage(Text.of("plate.full"));
            } else {
                ItemStack out = takeLast();
                if (!out.isEmpty()) player.getInventory().placeItemBackInInventory(out, Prediction.SERVER_ONLY);
            }
            return true;
        }
        open(player);
        return true;
    }

    boolean allows(ServerPlayer player, Right right) { return device.networks().allows(player, device.id(), right); }

    void open(ServerPlayer player) {
        if (!allows(player, Right.VIEW)) { player.sendOverlayMessage(Component.translatable("siliconics.refused.view")); return; }
        Platform.GET.openMenu(player, this, (RegistryFriendlyByteBuf buf) -> PlateMenu.open(buf, null, player));
    }

    @Override public Component getDisplayName() { return device.name(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new PlateMenu(id, inventory, this); }

    // ------------------------------------------------------------------ the plate as an item
    private boolean empty() { return cards.isEmpty(); }
    @Override public boolean temporary() { return !byHand && empty() && tray.isEmpty(); }

    @Override public List<ItemStack> contents() {
        return drops(false, false);
    }

    @Override public List<ItemStack> drops(boolean careful) { return drops(careful, true); }

    private List<ItemStack> drops(boolean careful, boolean dropPlate) {
        ItemStack plate = new ItemStack(kind.item().get());
        List<ItemStack> out = trayItems(plate);
        if (careful && !empty()) {
            List<ItemStack> held = new ArrayList<>();
            int last = 0;
            for (int i = 0; i < SLOTS; i++) if (!card(i).isEmpty()) last = i + 1;
            for (int i = 0; i < last; i++) held.add(card(i).copy());
            plate.set(Automation.PLATE_CARDS.get(), new Kept(held, !byHand));
        } else {
            for (int i = 0; i < SLOTS; i++) if (!card(i).isEmpty()) out.add(card(i).copy());
            if (!byHand && plate.has(Automation.TRAY_CONTENTS.get())) plate.set(Automation.PLATE_CARDS.get(), new Kept(List.of(), true));
        }
        if (plate.has(Automation.TRAY_CONTENTS.get()) || dropPlate && (byHand || careful && !empty())) out.add(plate);
        return out;
    }

    @Override public void restore(ItemStack from) {
        Kept kept = from.get(Automation.PLATE_CARDS.get());
        // A plate that a cable made for nothing stays that way, or taking it off would mint plates.
        byHand = kept == null || !kept.free();
        tray.putAll(TrayDrops.saved(from));
        if (kept != null) for (int i = 0; i < Math.min(SLOTS, kept.cards().size()); i++) cards.getItems().set(i, kept.cards().get(i).copy());
    }

    // ------------------------------------------------------------------ look and saving
    private static final String ART = "block/part/port_plate";
    /** How far the body stands out, and the panel on it, on which the sockets sit. */
    private static final double BODY = 1.25, PANEL = 1.5;
    /** What cables keep clear of. */
    private static final List<ModelBox> ROOM = List.of(ModelBox.of(2, 2, 0, 14, 14, PANEL, ART), ModelBox.of(2, 2, PANEL, 14, 3, 1.7, ART), ModelBox.of(2, 13, PANEL, 14, 14, 1.7, ART),
            ModelBox.of(2, 3, PANEL, 3, 13, 1.7, ART), ModelBox.of(13, 3, PANEL, 14, 13, 1.7, ART));
    /** The walls of a box, and how far a picture is turned on each for its top to lie towards the block. */
    private static final Side[] WALLS = {Side.UP, Side.WEST, Side.DOWN, Side.EAST};
    private static final int[] TURNED = {0, 270, 180, 90};
    /** Keeps the edge of one slice from showing specks of the next. */
    private static final double INSET = 0.02;
    private static final Map<Light, List<ModelBox>> LOOKS = looks();

    @Override public List<ModelBox> boxes() { return LOOKS.get(light); }
    @Override protected List<ModelBox> room() { return ROOM; }

    private static Map<Light, List<ModelBox>> looks() {
        Map<Light, List<ModelBox>> all = new EnumMap<>(Light.class);
        for (Light light : Light.values()) {
            String band = ART + "_light_" + switch (light) { case OK -> "green"; case WAITING -> "amber"; case CUT -> "red"; };
            List<ModelBox> out = new ArrayList<>();
            // Glass against the block. A chest is narrower than a block, so the glass reaches on to it.
            // Its light reaches as far as the last of its colour.
            out.add(wall(-1, BODY - 0.25, true, Side.NORTH, ART + "_glass"));
            out.add(wall(BODY - 0.25, BODY, false, Side.SOUTH, ART));
            for (double[] r : new double[][] {{2, 2, 14, 2.5}, {2, 13.5, 14, 14}, {2, 2.5, 2.5, 13.5}, {13.5, 2.5, 14, 13.5}})
                out.add(new ModelBox(r[0], r[1], BODY, r[2], r[3], BODY + 0.25, null, ModelBox.all(new ModelBox.Face(band, null, 0, true))));
            out.add(panel());
            all.put(light, List.copyOf(out));
        }
        return all;
    }
    /** A slice of the body. Each of its four walls takes its own strip of one picture, in which the glass turns into metal from top to bottom. */
    private static ModelBox wall(double z0, double z1, boolean glow, Side end, String picture) {
        Map<Side, ModelBox.Face> m = new EnumMap<>(Side.class);
        m.put(end, new ModelBox.Face(picture, null, 0, glow));
        for (int i = 0; i < WALLS.length; i++) m.put(WALLS[i], new ModelBox.Face(ART + "_side", new ModelBox.Uv(2, (float) (i * 4 + z0 + 1 + INSET), 14, (float) (i * 4 + z1 + 1 - INSET)), TURNED[i], glow));
        return new ModelBox(2, 2, z0, 14, 14, z1, null, m);
    }
    private static ModelBox panel() {
        Map<Side, ModelBox.Face> m = new EnumMap<>(Side.class);
        m.put(Side.SOUTH, new ModelBox.Face(ART));
        for (int i = 0; i < WALLS.length; i++) m.put(WALLS[i], new ModelBox.Face(ART + "_metal", new ModelBox.Uv(3, 0, 13, 1), TURNED[i], false));
        return new ModelBox(3, 3, BODY, 13, 13, PANEL, null, m);
    }

    @Override public void saveLook(ValueOutput out) {
        for (int i = 0; i < SLOTS; i++) if (!card(i).isEmpty()) out.store("card" + i, ItemStack.OPTIONAL_CODEC, card(i));
        out.putByte("light", (byte) light.ordinal());
        out.putBoolean("by_hand", byHand);
    }
    @Override public void loadLook(ValueInput in) {
        for (int i = 0; i < SLOTS; i++) cards.getItems().set(i, in.read("card" + i, ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY));
        light = Light.values()[Math.floorMod(in.getByteOr("light", (byte) Light.CUT.ordinal()), Light.values().length)];
        byHand = in.getBooleanOr("by_hand", false);
    }
    /** Cards that name a face of the block go on meaning the same one. */
    @Override protected void turned(UnaryOperator<Direction> turn) {
        for (int i = 0; i < SLOTS; i++) {
            CardSettings s = CardItem.settings(card(i));
            CardSettings now = s.withSide(s.side().map(turn)).withMachine(s.machine().turned(turn));
            if (!now.equals(s)) CardItem.set(card(i), now);
        }
    }
    @Override public void save(ValueOutput out) {
        power.save(out);
        if (pushed.stored() > 0) out.putLong("pushed", pushed.stored());
        if (held) out.putBoolean("held", true);
        if (!tray.isEmpty()) out.store("tray", GraphCodecs.AMOUNTS, tray);
        for (CardRun r : runs) if (!r.owed.isEmpty()) out.store("owed" + r.slot, GraphCodecs.AMOUNTS, r.owed);
    }
    @Override public void load(ValueInput in) {
        power.load(in);
        pushed.extract(pushed.stored(), true);
        pushed.insert(in.getLongOr("pushed", 0), true);
        held = in.getBooleanOr("held", false);
        tray.clear();
        in.read("tray", GraphCodecs.AMOUNTS).ifPresent(tray::putAll);
        for (CardRun r : runs) {
            r.owed.clear();
            in.read("owed" + r.slot, GraphCodecs.AMOUNTS).ifPresent(r.owed::putAll);
        }
    }

    // ------------------------------------------------------------------ the device
    private void look() {
        boolean fitted = false, working = false;
        for (CardRun r : runs) {
            if (card(r.slot).isEmpty()) continue;
            fitted = true;
            working |= r.working;
        }
        boolean linked = !device.networks().graph().runsOf(device.id()).isEmpty();
        Light now = !linked ? Light.CUT : fitted && !working ? Light.WAITING : Light.OK;
        if (now == light) return;
        light = now;
        cable.lightChanged();
    }

    /**
     * An import power card takes what pipes push, since most pipes do not let anything be drawn out of them. Without that card
     * a plate takes nothing: it feeds its block from a power cable, and a cable of another mod would hand the same energy back.
     */
    @Override public @Nullable EnergyPort energy() {
        for (CardRun r : runs) if (r.is(CardKind.POWER, Mode.IMPORT)) return intake;
        return null;
    }
    private final EnergyPort intake = new EnergyPort() {
        /** A loader makes a handler for each pipe that asks, and together they must not promise more than there is room for. */
        private final Held promised = new Held();
        @Override public Held held() { return promised; }
        @Override public Runnable undo() {
            Runnable back = pushed.undo();
            long before = pushedAt;
            return () -> { back.run(); pushedAt = before; };
        }
        @Override public long stored() { return pushed.stored(); }
        @Override public long capacity() {
            CardRun card = cable.isRemoved() || cable.getLevel() == null ? null : first(CardKind.POWER, Mode.IMPORT);
            return card == null ? 0 : PUSH_TICKS * CardItem.fePerTick(card(card.slot));
        }
        @Override public long insert(long amount, boolean commit) {
            long n = pushed.insert(Math.min(amount, Math.max(0, capacity() - pushed.stored())), commit);
            if (commit && n > 0) pushedAt = level().getGameTime();
            return n;
        }
        @Override public long extract(long amount, boolean commit) { return 0; }
    };

    /** What an import card draws on: first what pipes pushed into the plate, then the block. Null if there is neither. */
    @Nullable EnergyPort drawn(CardSettings settings) {
        EnergyPort block = neighbour(settings).energy();
        // A pipe that pushes only now and then still counts in between, or the power cable would lose its source each time.
        if (pushed.stored() <= 0 && level().getGameTime() - pushedAt > PUSH_LASTS) return block;
        return new EnergyPort() {
            @Override public long stored() { return pushed.stored() + (block == null ? 0 : block.stored()); }
            @Override public long capacity() { return intake.capacity() + (block == null ? 0 : block.capacity()); }
            /** Only what was drawn and found no room comes back this way. */
            @Override public long insert(long amount, boolean commit) { return pushed.insert(amount, commit); }
            @Override public long extract(long amount, boolean commit) {
                long n = pushed.extract(amount, commit);
                return n >= amount || block == null ? n : n + block.extract(amount - n, commit);
            }
        };
    }

    private @Nullable CardRun first(CardKind kind, Mode mode) {
        for (CardRun r : runs) if (r.is(kind, mode) && r.enabled()) return r;
        return null;
    }

    /** Moves what the power cable brought on into the block. */
    private void feed() {
        if (power.stored() <= 0) return;
        EnergyPort block = neighbour(direction().getOpposite()).energy();
        if (block != null) EnergyPort.move(power, block, Automation.FEED.get());
    }

    static List<PortPlate> all(Network network) { return network.all(Device.class).stream().map(Device::plate).toList(); }

    /** Visits every card of every plate in a network. */
    static void each(Network network, Consumer<CardRun> seen) {
        for (PortPlate plate : all(network)) {
            for (CardRun r : plate.runs) if (!plate.card(r.slot).isEmpty()) seen.accept(r);
        }
    }

    private final class Device extends NetDevice implements CraftRunner.Maker, TaskHost {
        Device(CableEntity host, int slot) { super(host, slot); }

        @Override public NetDevice device() { return this; }
        @Override public @Nullable ResourcePort port(String side, boolean fluid) {
            Platform.Neighbour at = neighbour(switch (side) {
                case "" -> PortPlate.this.direction().getOpposite();
                case "top" -> Direction.UP;
                case "bottom" -> Direction.DOWN;
                default -> Objects.requireNonNull(Direction.byName(side));
            });
            return fluid ? at.fluids() : at.items();
        }
        @Override public boolean signalled() { return inputSignal() > 0; }
        @Override public boolean hold(boolean on) { PortPlate.this.hold(on); return true; }
        @Override public long closed(LongSupplier move) { return PlateStore.closed(PortPlate.this, move); }
        @Override public boolean same(TaskHost other) { return other instanceof Device d && d.plate().level() == PortPlate.this.level() && d.plate().target().equals(target()); }

        PortPlate plate() { return PortPlate.this; }
        @Override public BlockPos touches() { return target(); }

        @Override public String kind() { return "item." + Siliconics.ID + ".port_plate"; }
        @Override public int ports() { return PORTS; }
        @Override public int powerPorts() { return PORTS; }

        @Override public double wants() {
            if (!powerRun || power.stored() >= power.capacity() / 2 || first(CardKind.POWER, Mode.IMPORT) != null) return 0;
            EnergyPort block = neighbour(PortPlate.this.direction().getOpposite()).energy();
            return block == null || block.insert(1, false) <= 0 ? 0 : Automation.FEED.get() * PowerGrid.WATTS_PER_FE.get();
        }

        @Override public void powered(double watts) {
            long whole = wholeFe(watts);
            if (whole > 0) power.insert(whole, true);
            feed();
        }

        /** An import card makes the block, and the pipes that push into the plate, a source for the power cables of this plate. */
        @Override public @Nullable EnergyPort source() {
            if (cable.getLevel() == null) return null;
            CardRun from = first(CardKind.POWER, Mode.IMPORT);
            EnergyPort block = from == null ? null : drawn(CardItem.settings(card(from.slot)));
            return block == null ? null : new EnergyPort() {
                @Override public long stored() { return block.stored(); }
                @Override public long capacity() { return block.capacity(); }
                @Override public long insert(long amount, boolean commit) { return 0; }
                @Override public long extract(long amount, boolean commit) {
                    long n = block.extract(Math.min(amount, from.charge()), commit);
                    if (commit) from.charge(n);
                    return n;
                }
            };
        }

        /** Stores of other mods are fed through a plate, so it takes the thick cable as well. */
        @Override public boolean accepts(CableType type) { return true; }
        @Override public List<Mount> mounts() {
            List<Mount> out = new ArrayList<>();
            for (CardRun r : runs) r.mount(network(), out);
            return out;
        }

        @Override public void joined(Network network) {
            if (!tray.isEmpty()) CraftRunner.holds(network, this);
            powerRun = networks().graph().runsOf(id()).stream().anyMatch(r -> !r.type().carriesData());
            wake(1);
        }

        @Override public int work(Network network, long now) {
            int next = SLEEP;
            for (CardRun r : runs) {
                if (card(r.slot).isEmpty()) { r.clear(); broken &= ~(1L << r.slot); continue; }
                if (now >= r.due) runCard(r, network, now);
                int gap = (int) Math.max(1, r.due - now);
                next = next == SLEEP ? gap : Math.min(next, gap);
            }
            if (broken == 0 && crashed() != null) recovered();
            feed();
            emptyTray(network);
            if (power.stored() > 0 || !tray.isEmpty()) next = next == SLEEP ? 5 : Math.min(next, 5);
            giveSignal();
            look();
            return next;
        }

        /** One card that throws is stopped for a while and the others go on, so a bad block of another mod costs one card and not the plate. */
        private void runCard(CardRun r, Network network, long now) {
            long began = System.nanoTime();
            try {
                r.run(network, now);
                broken &= ~(1L << r.slot);
            } catch (RuntimeException | LinkageError e) {
                failed(r, e);
            }
            r.spent += System.nanoTime() - began;
        }

        @Override public void window() {
            super.window();
            for (CardRun r : runs) r.window();
        }

        @Override public @Nullable Component busiest() {
            CardRun worst = null;
            for (CardRun r : runs) if (r.cost > 0 && (worst == null || r.cost > worst.cost)) worst = r;
            return worst == null ? null : Text.of("profile.card", card(worst.slot).getHoverName(), worst.slot + 1, String.format(java.util.Locale.UK, "%.3f", worst.cost / 1e6));
        }

        @Override public List<Recipe> recipes() {
            List<Recipe> out = new ArrayList<>();
            for (CardRun r : runs) out.addAll(r.recipes());
            return out;
        }
        @Override public List<Recipe> known() {
            List<Recipe> out = new ArrayList<>();
            for (CardRun r : runs) out.addAll(r.known());
            return out;
        }
        @Override public List<ItemStack> sticks() {
            List<ItemStack> out = new ArrayList<>();
            for (CardRun r : runs) if (r.kind() == CardKind.MACHINE) out.addAll(CardItem.sticks(card(r.slot)));
            return out;
        }
        @Override public int priority(Recipe recipe) { return priorities().applyAsInt(recipe); }
        /** The highest priority of the cards that have the recipe. */
        @Override public ToIntFunction<Recipe> priorities() {
            Map<String, Integer> out = new HashMap<>();
            for (CardRun r : runs) {
                List<Recipe> known = r.known();
                if (known.isEmpty()) continue;
                int priority = r.settings().priority();
                for (Recipe k : known) out.merge(named(k), priority, Math::max);
            }
            return recipe -> out.getOrDefault(named(recipe), Integer.MIN_VALUE);
        }
        private String named(Recipe r) { return r.id() + "|" + r.maker().toLowerCase(Locale.ROOT); }
        @Override public boolean send(Network network, Recipe recipe) { return send(network, recipe, 1) > 0; }
        @Override public long send(Network network, Recipe recipe, long count) {
            long sent = 0;
            for (CardRun r : runs) if (sent < count) sent += r.send(recipe, count - sent);
            return sent;
        }
        @Override public long collect(ResKey key, long max) {
            long got = Math.min(max, tray.getOrDefault(key, 0L));
            leave(key, got);
            for (CardRun r : runs) if (got < max) got += r.collect(key, max - got);
            return got;
        }

        @Override public boolean open(ServerPlayer player) { PortPlate.this.open(player); return true; }
    }
}
