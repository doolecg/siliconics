package dev.siliconics.pocket;

import dev.siliconics.Config;
import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.automation.Automation;
import dev.siliconics.automation.CardItem;
import dev.siliconics.automation.RecipeFiles;
import dev.siliconics.automation.TaskHost;
import dev.siliconics.automation.TrayDrops;
import dev.siliconics.block.ModelBox;
import dev.siliconics.cable.CableBlock;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.CablePart;
import dev.siliconics.core.CableType;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.Side;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.core.cron.Task;
import dev.siliconics.core.net.Role;
import dev.siliconics.core.security.Right;
import dev.siliconics.far.Bridges;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.MenuProvider;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.SimpleContainer;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.network.CraftRunner;
import dev.siliconics.network.GraphCodecs;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.network.PowerGrid;
import dev.siliconics.overlay.Look;
import dev.siliconics.overlay.Overlay;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import dev.siliconics.platform.Platform;
import dev.siliconics.platform.ResourcePort;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/**
 * The way in and out of a stored world, called a world port in the game: a plate on one side of a block. Inside a running
 * world it is on the network and the power of the computer that runs it. Anywhere else it only joins its own cables, so a
 * world can be tried on its pad with a cable to the port. As an input or an output it also moves things between the network
 * and the block it lies on. With a power card it gives that block energy, whatever else it does.
 */
public final class WorldSocket extends CablePart implements Overlay, MenuProvider {
    public static final int SAMPLES = 9;
    static final Config.Option<Integer> RATE = Config.number("pocket.portItemsPerTick", 64, 1, 65_536, "Items a world port moves in one tick at most. For fluids it is this many times cards.fluidPerMove.");
    private static final double GB = 100;
    private static final int DATA = 4, BUSY = 4, IDLE = 20;

    private Pockets.@Nullable Keeper computer;
    private int bridge;

    private PortMode mode = PortMode.CABLES;
    private List<ResKey> samples = List.of();
    private final Tray tray = new Tray(this::setChanged);
    /** The side of the block it works on, or null for the one it lies on. A furnace gives its ingots out at the bottom only. */
    private @Nullable EnumFacing face;
    private Platform.@Nullable Neighbour beside;
    /** Whether a computer runs the world it is in. */
    private boolean lit;
    /** Samples it had room for and storage had too few of, which ports of less urgent worlds leave alone. */
    private final Set<ResKey> lacking = new HashSet<>();
    private double credit;

    private final SimpleContainer card = new SimpleContainer(1) {
        @Override public boolean isItemValidForSlot(int slot, ItemStack stack) { return CardItem.isPower(stack); }
        @Override public int getInventoryStackLimit() { return 1; }
        @Override public void markDirty() { WorldSocket.this.setChanged(); }
        @Override public boolean isUsableByPlayer(EntityPlayer player) { return WorldSocket.this.stillValid(player); }
    };
    /** Energy on its way from the network to the block. The grid plans half a second ahead, and this has room for that twice over with the best card. */
    private final Buffer energy = new Buffer(20 * CardItem.mostFePerTick(), this::setChanged);

    private final Link device;

    private final class Link extends NetDevice implements CraftRunner.Maker, TaskHost {
        Link() { super(WorldSocket.this.cable, WorldSocket.this.side.ordinal()); }
        WorldSocket socket() { return WorldSocket.this; }
        @Override public BlockPos touches() { return target(); }

        @Override public String kind() { return "item.siliconics.world_socket"; }
        @Override public Role role() { return Role.SWITCH; }
        @Override public int ports() { return DATA; }
        @Override public int powerPorts() { return POWER_SOCKETS; }
        @Override public boolean takesFibre(int port) { return true; }
        @Override public boolean tappable() { return false; }
        @Override public boolean accepts(CableType type) { return true; }
        @Override public boolean canWait() { return true; }
        @Override public double wants() {
            if (card().isEmpty() || energy.stored() >= 10 * CardItem.fePerTick(card())) return 0;
            return block() instanceof Platform.Neighbour at && at.energy() instanceof EnergyPort to && to.insert(1, false) > 0 ? CardItem.fePerTick(card()) * PowerGrid.WATTS_PER_FE.get() : 0;
        }
        @Override public void powered(double watts) {
            long whole = wholeFe(watts);
            if (whole > 0) energy.insert(whole, true);
            feed();
            if (energy.stored() > 0) wake(BUSY);
        }
        @Override public List<NetDevice> powerLinks() { return computer == null || computer.gone() || gone() ? List.of() : List.of(computer.link()); }
        @Override public void attached() {
            Pockets.arrived(WorldSocket.this);
            // After a move or a restart it stays cut off until a computer says that it runs this world.
            if (computer == null) part();
        }
        @Override public void joined(Network network) {
            if (mode == PortMode.OUTPUT && !tray.isEmpty()) CraftRunner.holds(network, this);
            wake(1);
        }
        @Override public int work(Network network, long now) {
            // What came in while the block was full goes on once it takes more.
            feed();
            int next = run(network);
            return energy.stored() <= 0 || card().isEmpty() ? next : next == SLEEP ? BUSY : Math.min(next, BUSY);
        }
        @Override public boolean open(EntityPlayerMP player) { WorldSocket.this.open(player); return true; }

        // -------------------------------------------------------------- orders: recipes whose machine has the name of this port
        private @Nullable List<RecipeFiles.File> from;
        private String named = "";
        private List<Recipe> does = List.of();
        @Override public List<Recipe> recipes() {
            Network n = network();
            if (n == null || mode != PortMode.INPUT || customName().isEmpty()) return List.of();
            List<RecipeFiles.File> files = RecipeFiles.of(n);
            String name = Task.host(customName());
            if (files != from || !name.equals(named)) {
                from = files;
                named = name;
                does = files.stream().map(RecipeFiles.File::recipe).filter(r -> !r.fabricated() && Task.host(r.maker()).equals(name)).toList();
            }
            return does;
        }
        @Override public int priority(Recipe recipe) { return WorldSocket.this.priority(); }
        @Override public boolean send(Network network, Recipe recipe) {
            if (recipes().stream().noneMatch(r -> r.id().equals(recipe.id()) && r.maker().equalsIgnoreCase(recipe.maker()))) return false;
            List<ResAmount> in = recipe.inputs().stream().map(i -> new ResAmount(i.options().getFirst(), i.count())).toList();
            // Two sets of several things could leave a machine with all of one and none of the other.
            if (in.size() > 1 && in.stream().anyMatch(a -> tray.count(a.key()) > 0) || !tray.addAll(in)) return false;
            wake(1);
            return true;
        }
        @Override public long collect(ResKey key, long max) {
            long got = mode == PortMode.OUTPUT ? tray.extract(key, max, true) : 0;
            if (tray.isEmpty() && network() != null) CraftRunner.holdsNothing(network(), this);
            return got;
        }

        // -------------------------------------------------------------- scripts
        @Override public NetDevice device() { return this; }
        @Override public ResourcePort port(String side, boolean fluid) { wake(1); return tray; }
        @Override public boolean signalled() { return level().isBlockPowered(pos()); }
        @Override public boolean hold(boolean on) { return false; }
    }

    WorldSocket(CableEntity cable, Side side) {
        super(cable, side, Pockets.SOCKET);
        device = new Link();
    }

    @Override public NetDevice device() { return device; }
    private void setChanged() { cable.markDirty(); }
    /** Whether it has been taken off or unloaded. A part gets no notice of that. */
    boolean gone() { return cable.isInvalid() || cable.part(side) != this; }
    boolean stillValid(EntityPlayer player) { return !gone() && Containers.stillValidBlockEntity(cable, player); }
    boolean allows(EntityPlayerMP player, Right right) { return device.networks().allows(player, device.id(), right); }
    Pockets.@Nullable Keeper computer() { return computer; }
    public PortMode mode() { return mode; }
    public List<ResKey> samples() { return samples; }
    Map<ResKey, Long> held() { return tray.held(); }
    /** How many recipes on the drives name this port as their machine. */
    int recipes() { return device.recipes().size(); }
    /** Whether it is on a network that can work, be it through the computer that runs its world or through a cable. */
    boolean connected() { return device.network() != null && device.network().hasComputer(); }
    /** How urgent its world is. A world that stands on its pad has the usual priority of 0. */
    int priority() { return computer == null ? 0 : computer.worlds().priorityOf(Pocket.idAt(cable.getPos())); }

    public void mode(PortMode to) {
        if (to == mode) return;
        mode = to;
        lacking.clear();
        sync();
        device.changed();
        device.wake(1);
    }
    public void samples(List<ResKey> to) {
        samples = List.copyOf(to);
        lacking.clear();
        setChanged();
        device.wake(1);
    }
    public @Nullable EnumFacing face() { return face; }
    public void face(@Nullable EnumFacing to) {
        face = to;
        beside = null;
        setChanged();
        device.wake(1);
    }
    @Override protected void turned(UnaryOperator<EnumFacing> turn) { if (face != null) face = turn.apply(face); }
    public void rename(String name) {
        String to = Task.host(name);
        if (!to.equals(device.customName())) device.rename(to);
    }

    IInventory cards() { return card; }
    ItemStack card() { return card.getStackInSlot(0); }
    /** Fits a power card from a hand. Returns false if it has one. */
    boolean fit(ItemStack held) {
        if (!card().isEmpty() || !card.isItemValidForSlot(0, held)) return false;
        card.setInventorySlotContents(0, Stacks.copyWithCount(held, 1));
        return true;
    }
    /** Gives the block what has come in. */
    private void feed() {
        if (energy.stored() > 0 && !card().isEmpty() && block() instanceof Platform.Neighbour at && at.energy() instanceof EnergyPort to) EnergyPort.move(energy, to, CardItem.fePerTick(card()));
    }

    // ------------------------------------------------------------------ moving
    private int run(Network n) {
        if (mode == PortMode.CABLES && tray.isEmpty()) return NetDevice.SLEEP;
        // A network short of CPU or RAM moves less, as everywhere.
        credit = Math.min(credit, 1) + RATE.get() * BUSY * n.speed();
        long can = (long) credit;
        if (can <= 0) return BUSY;
        credit -= can;
        long taken = 0, passed = 0;
        switch (mode) {
            case INPUT -> { taken = supply(n, can); passed = give(can); }
            case OUTPUT -> {
                taken = gather(can);
                if (!tray.isEmpty()) CraftRunner.holds(n, device);
                unload(n);
            }
            case CABLES -> unload(n);
        }
        if (taken > 0) n.worked(taken);
        return taken + passed > 0 || !tray.isEmpty() ? BUSY : IDLE;
    }
    private static long unit(ResKey.Kind kind) { return kind == ResKey.Kind.ITEM ? 1 : Automation.FLUID.get(); }
    /** What an amount counts for, where a part of a unit of fluid is a whole one. */
    private static long units(ResKey.Kind kind, long amount) { return (amount + unit(kind) - 1) / unit(kind); }

    /** Takes its samples out of storage, as many as it has room for. */
    private long supply(Network n, long can) {
        long left = can;
        lacking.clear();
        for (ResKey key : samples) {
            if (left <= 0) break;
            long want = Math.min(tray.room(key), left * unit(key.kind()));
            if (want <= 0 || outranked(n, key)) continue;
            long got = tray.fill(key, want, (k, x, commit) -> n.extract(device, 0, k, x, commit));
            if (got < want) lacking.add(key);
            left -= units(key.kind(), got);
        }
        return can - left;
    }
    /** Whether a port of a more urgent world still waits for this. */
    private boolean outranked(Network n, ResKey key) {
        int mine = priority();
        for (Link other : n.memo(Ports.class, x -> new Ports(x.all(Link.class))).all) if (other.socket().lacking.contains(key) && other.socket().priority() > mine) return true;
        return false;
    }
    private record Ports(List<Link> all) {}

    /** The block it lies on, or null for another cable block, which would pass things straight back. */
    private Platform.@Nullable Neighbour block() {
        WorldServer level = (WorldServer) cable.getWorld();
        if (!level.isBlockLoaded(target()) || level.getBlockState(target()).getBlock() instanceof CableBlock) return null;
        if (beside == null) beside = Platform.GET.neighbour(level, target(), face == null ? direction().getOpposite() : face);
        return beside;
    }
    private static @Nullable ResourcePort of(Platform.Neighbour n, ResKey.Kind kind) { return kind == ResKey.Kind.ITEM ? n.items() : n.fluids(); }

    private long give(long can) {
        long left = can;
        Platform.Neighbour at = tray.isEmpty() ? null : block();
        if (at != null) for (ResKey key : tray.kinds()) {
            ResourcePort into = left <= 0 ? null : of(at, key.kind());
            if (into != null) left -= units(key.kind(), into.fill(key, Math.min(left * unit(key.kind()), tray.count(key)), tray::extract));
        }
        return can - left;
    }
    private long gather(long can) {
        long left = can;
        Predicate<ResKey> wanted = key -> samples.isEmpty() || samples.contains(key);
        Platform.Neighbour at = block();
        if (at != null) for (ResKey.Kind kind : List.of(ResKey.Kind.ITEM, ResKey.Kind.FLUID)) {
            ResourcePort from = left <= 0 ? null : of(at, kind);
            if (from != null) left -= units(kind, from.take(wanted, left * unit(kind), tray::insert));
        }
        return can - left;
    }
    /** Stores what no order waits for. Orders fetch the rest themselves. */
    private void unload(Network n) {
        for (ResKey key : tray.kinds()) if (!n.jobs().awaits(key)) tray.extract(key, n.insert(device, 0, key, tray.count(key), true), true);
        if (tray.isEmpty()) CraftRunner.holdsNothing(n, device);
    }

    /** A machine that pushes can fill an output. */
    @Override public Faces.@Nullable Intake intake() {
        return mode != PortMode.OUTPUT ? null : (key, amount, commit) -> {
            if (!commit) return samples.isEmpty() || samples.contains(key) ? tray.insert(key, amount, false) : 0;
            tray.add(key, amount);
            device.wake(1);
            return amount;
        };
    }

    // ------------------------------------------------------------------ the computer that runs its world
    void join(Pockets.Keeper to) {
        NetDevice hub = to.hub();
        if (hub == null || hub.id() == 0 || device.id() == 0) return;
        if (bridge == 0) { bridge = device.networks().newRunId(); setChanged(); }
        boolean fresh = computer != to;
        computer = to;
        Bridges.join(device.networks(), bridge, device, hub, GB);
        if (!fresh) return;
        device.changed();
        to.link().changed();
        lit(true);
    }
    void part() {
        Pockets.Keeper was = computer;
        computer = null;
        if (device.id() == 0 || gone()) return;
        Bridges.cut(device.networks(), bridge);
        if (was != null) {
            device.changed();
            if (!was.gone()) was.link().changed();
        }
        lit(false);
    }
    private void lit(boolean on) {
        if (lit == on) return;
        lit = on;
        sync();
    }

    /** What it is called and does, as in "ore (input)". */
    Component label() {
        Component does = Text.of("port.mode." + mode.getName());
        return device.customName().isEmpty() ? does : Text.of("port.label", device.customName(), does);
    }
    @Override public void lines(Look look, Consumer<Component> out) {
        out.accept(label());
        out.accept(Text.of(computer != null ? "overlay.socket.joined" : connected() ? "overlay.socket.cable" : "overlay.socket.apart"));
        if (!card().isEmpty()) out.accept(Text.of("port.gives", Text.count(CardItem.fePerTick(card()))));
    }

    // ------------------------------------------------------------------ clicks
    @Override public boolean wants(EntityPlayer player, ItemStack held) { return held.isEmpty() || CardItem.isPower(held); }
    /** A power card goes in as it does with a port plate, and comes out with a sneaking click. */
    @Override public boolean use(EntityPlayerMP player, ItemStack held, BlockHitResult hit) {
        boolean fits = CardItem.isPower(held);
        if (!fits && !held.isEmpty()) return false;
        if (!fits && !player.isSneaking()) {
            open(player);
            return true;
        }
        if (!allows(player, Right.MANAGE)) Players.displayClientMessage(player, Component.translatable("siliconics.refused.manage"), true);
        else if (!fits) {
            ItemStack out = card.removeStackFromSlot(0);
            setChanged();
            if (!out.isEmpty()) Players.giveBack(player.inventory, out);
        } else if (fit(held)) held.shrink(1);
        else Players.displayClientMessage(player, Text.of("plate.full"), true);
        return true;
    }
    private void open(EntityPlayerMP player) {
        if (allows(player, Right.VIEW)) Platform.GET.openMenu(player, this, buf -> buf.writeBlockPos(cable.getPos()));
        else Players.displayClientMessage(player, Component.translatable("siliconics.refused.view"), true);
    }

    @Override public List<ItemStack> contents() {
        return drops(false, false);
    }

    @Override public List<ItemStack> drops(boolean careful) { return drops(careful, true); }

    private List<ItemStack> drops(boolean careful, boolean dropSocket) {
        List<ItemStack> out = new ArrayList<>();
        if (cable.getWorld() == null) return out;
        if (!card().isEmpty()) out.add(card().copy());
        Keys keys = Keys.in(Levels.registryAccess(cable.getWorld()));
        ItemStack socket = super.drops(careful).getFirst();
        TrayDrops.add(keys, tray.held(), socket, out);
        if (dropSocket || Stacks.has(socket, Automation.TRAY_CONTENTS.get())) out.add(socket);
        return out;
    }

    @Override public void restore(ItemStack from) { tray.set(TrayDrops.saved(from)); }

    // ------------------------------------------------------------------ look and saving
    /** The two bars and the ring of the lit face, as left, bottom, right and top. */
    private static final int[][] LAMPS = {{5, 2, 11, 3}, {5, 13, 11, 14}, {7, 5, 9, 7}, {7, 9, 9, 11}, {6, 6, 7, 10}, {9, 6, 10, 10}, {5, 7, 6, 9}, {10, 7, 11, 9}};

    @Override public List<ModelBox> boxes() {
        String face = "block/" + switch (mode) { case CABLES -> "world_socket"; case INPUT -> "world_port_in"; case OUTPUT -> "world_port_out"; } + (lit ? "_on" : "");
        String steel = "block/part/plate1";
        // A raised rim that no plug reaches, so that the face lies deeper than its edge.
        List<ModelBox> out = new ArrayList<>(List.of(ModelBox.of(1, 1, 0, 15, 15, 1.4, steel).with(Side.SOUTH, new ModelBox.Face(face)),
                ModelBox.of(1, 1, 1.4, 15, 2, 2, steel), ModelBox.of(1, 14, 1.4, 15, 15, 2, steel),
                ModelBox.of(1, 2, 1.4, 2, 14, 2, steel), ModelBox.of(14, 2, 1.4, 15, 14, 2, steel)));
        if (lit) for (int[] l : LAMPS) {
            out.add(new ModelBox(l[0], l[1], 1.4, l[2], l[3], 1.42, null, Map.of(Side.SOUTH, new ModelBox.Face(face, null, 0, true))));
        }
        return out;
    }
    @Override public void saveLook(ValueOutput out) {
        out.putInt("mode", mode.ordinal());
        if (lit) out.putBoolean("lit", true);
    }
    @Override public void loadLook(ValueInput in) {
        mode = PortMode.values()[Math.floorMod(in.getIntOr("mode", 0), PortMode.values().length)];
        lit = in.getBooleanOr("lit", false);
    }
    @Override public void save(ValueOutput out) {
        out.putInt("bridge", bridge);
        out.storeNullable("face", GameCodecs.DIRECTION, face);
        if (!samples.isEmpty()) out.store("samples", GraphCodecs.KEY.listOf(), samples);
        if (!tray.isEmpty()) out.store("tray", Tray.CODEC, tray.held());
        if (!card().isEmpty()) out.store("card", GameCodecs.STACK, card());
        energy.save(out);
    }
    @Override public void load(ValueInput in) {
        bridge = in.getIntOr("bridge", 0);
        face = in.read("face", GameCodecs.DIRECTION).orElse(null);
        beside = null;
        samples = in.read("samples", GraphCodecs.KEY.listOf()).orElse(List.of());
        tray.set(in.read("tray", Tray.CODEC).orElse(Map.of()));
        card.getItems().set(0, in.read("card", GameCodecs.STACK).orElse(ItemStack.EMPTY));
        energy.load(in);
    }

    @Override public Component title() { return device.name(); }
    @Override public Container createMenu(int id, InventoryPlayer inventory, EntityPlayer player) { return new PortMenu(id, inventory, this); }
}
