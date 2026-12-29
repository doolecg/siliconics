package dev.siliconics.rack;

import dev.siliconics.Packets;
import dev.siliconics.block.BoxCache;
import dev.siliconics.block.BoxSource;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.block.ModelBox;
import dev.siliconics.cable.Laying;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.CableType;
import dev.siliconics.core.net.PortRef;
import dev.siliconics.core.net.Run;
import dev.siliconics.core.security.Right;
import dev.siliconics.gear.Router;
import dev.siliconics.gear.Switch;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.CustomData;
import dev.siliconics.mc.DataComponents;
import dev.siliconics.mc.ItemLore;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.MenuConstructor;
import dev.siliconics.mc.MenuProvider;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.ProblemReporter;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.Servers;
import dev.siliconics.mc.SimpleMenuProvider;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.States;
import dev.siliconics.mc.TagValueInput;
import dev.siliconics.mc.TagValueOutput;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.nas.Nas;
import dev.siliconics.nas.NasMenu;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.network.Networks;
import dev.siliconics.network.RunInfo;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import dev.siliconics.platform.Platform;
import dev.siliconics.security.Protection;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.TreeMap;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.Constants;
import org.jspecify.annotations.Nullable;

/**
 * A server rack: up to twelve rack units, each a device of its own. Units are counted from the top, and a unit is known by the
 * highest one it takes, which is also the slot of its device.
 */
public final class RackEntity extends MachineEntity implements MenuProvider, Faces.Energy, BoxSource {
    public static final int UNITS = 12;
    /** Stands for the sockets at the foot of the back where a unit is meant. It is also the slot of their device. */
    public static final int SOCKET = UNITS;

    /** A fitted unit: {@code at} is its highest rack unit. */
    public record Fitted(UnitType type, int at, NetDevice device) {}

    /** For each player, the unit screen they opened from a rack and may go back from. */
    private record Back(Container menu, RackEntity rack) {}
    private static final Map<EntityPlayerMP, Back> BACK = new WeakHashMap<>();

    private final Fitted[] units = new Fitted[UNITS];
    private final RackSocket socket = new RackSocket(this);
    /** What clients were last told, and what a saved rack is rebuilt from. */
    private List<RackLook> looks = List.of();
    private List<RackLook.Lead> leads = List.of();
    private final BoxCache boxes = new BoxCache();
    /** What falls out of a rack that is being broken. */
    private final List<ItemStack> spilled = new ArrayList<>();

    /** For the game, which makes one this way when it reads a chunk. */
    public RackEntity() { this(BlockPos.ORIGIN, null); }
    RackEntity(BlockPos pos, @Nullable IBlockState state) { super(Rack.ENTITY.get(), pos, state); }

    private boolean onClient() { return world != null && world.isRemote; }

    // ------------------------------------------------------------------ places
    /** The rack unit at a height above the floor of the rack, which runs from 0 to 2. */
    public static int unitAt(double y) { return Math.max(0, Math.min(UNITS - 1, (int) Math.floor((RackLook.TOP - y * 16) / RackLook.UNIT))); }

    /** As {@link #unitAt}, but below the units are the sockets of the rack itself. */
    public static int socketAt(double y) { return y * 16 < RackLook.FOOT ? SOCKET : unitAt(y); }

    /** The unit that covers a rack unit, or null. */
    public @Nullable Fitted covering(int place) {
        for (Fitted f : units) if (f != null && place >= f.at && place < f.at + f.type.height) return f;
        return null;
    }
    public List<Fitted> fitted() {
        List<Fitted> out = new ArrayList<>();
        for (Fitted f : units) if (f != null) out.add(f);
        return out;
    }
    /** The device of the unit that starts at a rack unit, if a patch panel can lead to it. */
    @Nullable NetDevice linkable(int at) {
        Fitted f = at < 0 || at >= UNITS ? null : units[at];
        return f == null || f.type == UnitType.PATCH_PANEL || f.device.ports() == 0 ? null : f.device;
    }

    /** Where a unit of this height goes if the player clicks a rack unit, or -1. */
    private int room(int place, int height) {
        for (int at = place; at > place - height; at--) {
            if (at < 0 || at + height > UNITS) continue;
            boolean free = true;
            for (int i = at; i < at + height; i++) free &= covering(i) == null;
            if (free) return at;
        }
        return -1;
    }

    @Override public void devices(Consumer<NetDevice> seen) {
        for (Fitted f : units) if (f != null) seen.accept(f.device);
        seen.accept(socket);
    }

    /** Whether this side shows the units: the front and the back. */
    public boolean facesUnits(EnumFacing side) { return side.getAxis() == getBlockState().getValue(RackBlock.FACING).getAxis(); }

    /** The unit at the height that was clicked, at the front or the back. */
    @Override public @Nullable NetDevice deviceAt(EnumFacing side, double y) {
        return facesUnits(side) ? end(socketAt(y)) : null;
    }

    /** Thick cables go in through the casing: power to the strip, data to the sockets of the rack. A patch panel takes data cables itself. */
    @Override public @Nullable NetDevice deviceAt(EnumFacing side, double y, CableType type) {
        if (refuses(side, y, type) != null) return null;
        if (facesUnits(side)) return deviceAt(side, y);
        if (type.carriesData()) return socket;
        for (Fitted f : units) if (f != null && f.type == UnitType.POWER_STRIP) return f.device;
        return null;
    }
    /** The power entry is in the lower half of either side, the network entry in the upper half. The top takes both. */
    @Override public @Nullable BlockPos portBlock(EnumFacing side, CableType type) {
        return facesUnits(side) ? null : side == EnumFacing.UP || type.carriesData() ? getPos().up() : getPos();
    }
    @Override public @Nullable String refuses(EnumFacing side, double y, CableType type) {
        if (facesUnits(side)) return type.carriesData() && look(socketAt(y)) instanceof RackLook look && look.type() == UnitType.PATCH_PANEL ? null : "siliconics.lay.rack_unit";
        return type.carriesData() || looks().stream().anyMatch(l -> l.type() == UnitType.POWER_STRIP) ? null : "siliconics.lay.no_strip";
    }
    /** The look of the unit that covers a place, also on a client, or null. */
    private @Nullable RackLook look(int place) {
        for (RackLook look : looks()) if (place >= look.at() && place < look.at() + look.type().height) return look;
        return null;
    }

    /** What a click or a cable at this height would reach. */
    @Override public @Nullable Component portName(EnumFacing side, double y) { return facesUnits(side) ? placeName(socketAt(y)) : null; }
    /** The name of a unit by its place, also on a client. */
    public Component placeName(int place) {
        if (place == SOCKET) return socket.name();
        RackLook look = look(place);
        return Component.translatable("siliconics.rack.unit", place + 1, Component.translatable(look == null ? "siliconics.rack.free" : look.type().item().getTranslationKey()));
    }

    @Override public @Nullable AxisAlignedBB portBox(EnumFacing side, double y) {
        return facesUnits(side) ? placeBox(socketAt(y)) : null;
    }
    /** The part of the rack a place takes up, counted from the corner of the lower half. */
    public AxisAlignedBB placeBox(int place) {
        if (place == SOCKET) return new AxisAlignedBB(0, 1 / 16.0, 0, 1, RackLook.FOOT / 16, 1);
        RackLook look = look(place);
        int at = look == null ? place : look.at(), height = look == null ? 1 : look.type().height;
        double top = RackLook.TOP - at * RackLook.UNIT;
        return new AxisAlignedBB(0, (top - height * RackLook.UNIT) / 16, 0, 1, top / 16, 1);
    }

    // ------------------------------------------------------------------ leads
    private @Nullable NetDevice end(int place) {
        if (place == SOCKET) return socket;
        Fitted f = place < 0 || place > UNITS ? null : covering(place);
        return f == null ? null : f.device;
    }
    /** Why a lead cannot plug in at a place, or null. */
    @Nullable String leadProblem(int place) {
        NetDevice d = end(place);
        if (d == null) return "siliconics.lead.empty";
        if (d instanceof PatchPanel) return "siliconics.lead.panel";
        return d.ports() == 0 ? "siliconics.lead.no_ports" : null;
    }
    boolean sameEnd(int a, int b) { return end(a) == end(b); }

    /** Joins two places with a lead. Returns why not, or null when done. Does not take the lead from the player. */
    public @Nullable String lead(EntityPlayerMP player, int from, int to, CableType type) {
        if (!(world instanceof WorldServer server) || isInvalid()) return "siliconics.lay.refused";
        for (int place : new int[] {from, to}) if (leadProblem(place) instanceof String why) return why;
        NetDevice a = end(from), b = end(to);
        if (a == b) return "siliconics.lay.same";
        Networks n = Networks.of(server.getMinecraftServer());
        n.attach(this);
        if (!Players.mayInteract(player, server, getPos())) return "siliconics.lay.protected";
        if (!n.allows(player, a.id(), Right.REWIRE) || !n.allows(player, b.id(), Right.REWIRE)) return "siliconics.refused.rewire";
        OptionalInt p = n.freePort(a, type), q = n.freePort(b, type);
        if (p.isEmpty() || q.isEmpty()) return Laying.full(p.isEmpty() ? a : b, type);
        var cell = RunInfo.cell(getPos());
        RunInfo info = new RunInfo(n.newRunId(), type, -1, Levels.dimension(server), List.of(), List.of(new RunInfo.Plug(a.id(), cell, null), new RunInfo.Plug(b.id(), cell, null)), 0);
        if (!n.addRun(info, new PortRef(a.id(), p.getAsInt()), new PortRef(b.id(), q.getAsInt()))) return "siliconics.lay.refused";
        changedLook();
        return null;
    }

    /** Whether a lead goes from a unit to the sockets of the rack, and so to the room. */
    public boolean uplinked() { return !leadsOf(socket).isEmpty(); }

    /** The leads that end at a device, the newest last. */
    private static List<Run> leadsOf(NetDevice d) {
        if (d.id() == 0 || d.level() == null) return List.of();
        Networks n = d.networks();
        return n.graph().runsOf(d.id()).stream().filter(r -> n.run(r.id()) instanceof RunInfo i && i.lead()).sorted(Comparator.comparingInt(Run::id)).toList();
    }
    /** Pulls every lead out of a unit and returns them as items. */
    private static List<ItemStack> pull(NetDevice d) {
        List<ItemStack> out = new ArrayList<>();
        for (Run r : leadsOf(d)) {
            d.networks().cut(r.id(), null, null, false);
            out.add(Rack.lead(r.type()));
        }
        return out;
    }

    /** Takes out the newest lead of the unit that was clicked. */
    @Override public boolean crimp(EntityPlayer player, EnumFacing side, double y) {
        if (!facesUnits(side)) return false;
        int place = socketAt(y);
        if (!(player instanceof EntityPlayerMP p)) {
            int at = look(place) instanceof RackLook look ? look.at() : place;
            return leads.stream().anyMatch(l -> l.from() == at || l.to() == at);
        }
        NetDevice d = end(place);
        List<Run> all = d == null ? List.of() : leadsOf(d);
        if (all.isEmpty()) return false;
        if (!Players.mayInteract(p, p.world, getPos()) || !d.networks().allows(p, d.id(), Right.REWIRE)) {
            Players.displayClientMessage(p, Component.translatable("siliconics.refused.rewire"), true);
            return true;
        }
        d.networks().cut(all.getLast().id(), null, null, false);
        if (!p.isCreative()) Players.giveBack(p.inventory, Rack.lead(all.getLast().type()));
        changedLook();
        return true;
    }

    /** Every lead as a client needs to see it. */
    List<RackLook.Lead> leads() {
        if (onClient()) return leads;
        Map<Long, Integer> places = new HashMap<>();
        TreeMap<Integer, Run> runs = new TreeMap<>();
        devices(d -> {
            if (d.id() != 0) places.put(d.id(), d.slot);
            for (Run r : leadsOf(d)) runs.put(r.id(), r);
        });
        List<RackLook.Lead> out = new ArrayList<>();
        for (Run r : runs.values()) if (places.get(r.a().device()) instanceof Integer a && places.get(r.b().device()) instanceof Integer b) {
            out.add(new RackLook.Lead(a, b, r.type() == CableType.FIBRE));
        }
        return out;
    }

    // ------------------------------------------------------------------ units
    private Fitted make(UnitType type, int at) {
        NetDevice device = switch (type) {
            case SERVER -> server(at);
            case NAS_4 -> nas(at, 4);
            case NAS_8 -> nas(at, 8);
            case NAS_12 -> nas(at, 12);
            case SWITCH_24, SWITCH_48 -> new Switch(this, at, type.model(), this::changedLook) {
                @Override public List<NetDevice> powerLinks() { return RackEntity.this.powerLinks(this); }
                @Override public void joined(Network network) { repatch(); changedLook(); }
            };
            case ROUTER -> new Router(this, at, this::changedLook) {
                @Override public List<NetDevice> powerLinks() { return RackEntity.this.powerLinks(this); }
                @Override public void joined(Network network) { repatch(); changedLook(); }
            };
            case PATCH_PANEL -> new PatchPanel(this, at) {
                @Override public boolean open(EntityPlayerMP player) {
                    PatchPanel panel = this;
                    return show(player, panel, (id, inventory, p) -> new PatchMenu(id, inventory, RackEntity.this, panel), buf -> {});
                }
            };
            case POWER_STRIP -> new PowerStrip(this, at);
            case BATTERY -> new Battery(this, at);
            case FAN -> new FanUnit(this, at);
        };
        return new Fitted(type, at, device);
    }

    private Computer server(int at) {
        return new Computer(this, at, this::changedLook) {
            @Override public String kind() { return "siliconics.device.rack_server"; }
            @Override protected double airflow() { return super.airflow() + fanCooling(); }
            @Override public List<NetDevice> powerLinks() { return RackEntity.this.powerLinks(this); }
            @Override public void joined(Network network) { super.joined(network); repatch(); }
            // By way of the rack, so that the screen keeps its tab back to it.
            @Override protected boolean reopen(EntityPlayerMP player) { return openUnit(player, at); }
            @Override public boolean open(EntityPlayerMP player) {
                return show(player, this, (id, inventory, p) -> menu(id, inventory), buf -> buf.writeBlockPos(getPos()));
            }
        };
    }

    private Nas nas(int at, int bays) {
        return new Nas(this, at, bays, this::changedLook) {
            @Override public List<NetDevice> powerLinks() { return RackEntity.this.powerLinks(this); }
            @Override public void joined(Network network) { super.joined(network); repatch(); }
            @Override public boolean open(EntityPlayerMP player) {
                Nas nas = this;
                return show(player, nas, (id, inventory, p) -> new NasMenu(id, inventory, nas), buf -> buf.writeBlockPos(getPos()));
            }
        };
    }

    /** Opens the screen of a unit, or says why not. Either way the unit has been answered for. */
    private boolean show(EntityPlayerMP player, NetDevice device, MenuConstructor menu, Consumer<RegistryFriendlyByteBuf> extra) {
        if (!device.networks().allows(player, device.id(), Right.VIEW)) Players.displayClientMessage(player, Component.translatable("siliconics.refused.view"), true);
        else {
            Platform.GET.openMenu(player, new SimpleMenuProvider(menu, device.name()), extra);
            SyncedMenu.opened(player, this);
        }
        return true;
    }

    /** The strip and everything it feeds, as seen from one unit. Nothing without a strip. */
    List<NetDevice> powerLinks(NetDevice from) {
        List<NetDevice> out = new ArrayList<>();
        for (Fitted f : units) {
            if (f == null || f.device == from || f.device.id() == 0) continue;
            if (from instanceof PowerStrip || f.device instanceof PowerStrip) out.add(f.device);
        }
        return out;
    }
    boolean stripped() { return fitted().stream().anyMatch(f -> f.type == UnitType.POWER_STRIP); }

    /** Watts of cooling the running fan units add to each computer. */
    double fanCooling() {
        double watts = 0;
        for (Fitted f : units) if (f != null && f.device instanceof FanUnit fan && fan.running()) watts += Rack.FAN_COOLING.get();
        return watts;
    }

    private List<PatchPanel> panels() {
        List<PatchPanel> out = new ArrayList<>();
        for (Fitted f : units) if (f != null && f.device instanceof PatchPanel panel) out.add(panel);
        return out;
    }
    /** Asks the panels to look at their cables again, once the networks have settled. */
    private void repatch() {
        for (PatchPanel panel : panels()) panel.wake(1);
        changedLook();
    }

    // ------------------------------------------------------------------ rights
    private boolean owns(EntityPlayerMP player) {
        return owner() == null || owner().equals(player.getUniqueID()) || player.isCreative() && Servers.isOp(player.world.getMinecraftServer().getPlayerList(), player.getGameProfile());
    }
    /** An empty rack is its owner's. A rack with units asks each of them; looking needs only one that may be looked at. */
    @Override public boolean allows(EntityPlayerMP player, Right right) {
        List<Fitted> all = fitted();
        if (all.isEmpty()) return right == Right.VIEW || owns(player);
        Networks n = Networks.of(player.world.getMinecraftServer());
        java.util.function.Predicate<Fitted> may = f -> n.allows(player, f.device.id(), right);
        return right == Right.VIEW ? all.stream().anyMatch(may) : all.stream().allMatch(may);
    }

    // ------------------------------------------------------------------ fitting and taking out
    /** Fits the unit in the stack at or around a rack unit. Returns why not as a translation key, or null when done. */
    public @Nullable String fit(EntityPlayerMP player, ItemStack stack, int place) {
        UnitType type = UnitType.of(stack);
        if (type == null || !(world instanceof WorldServer server) || isInvalid()) return "siliconics.rack.not_a_unit";
        if (!Players.mayInteract(player, server, getPos()) || !allows(player, Right.MANAGE)) return "siliconics.refused.manage";
        int at = place < 0 || place >= UNITS ? -1 : room(place, type.height);
        if (at < 0) return "siliconics.rack.no_room";
        Fitted f = make(type, at);
        CustomData data = Stacks.get(stack, Rack.UNIT.get());
        if (data != null) f.device.load(TagValueInput.create(ProblemReporter.DISCARDING, Levels.registryAccess(server), data.copyTag()));
        units[at] = f;
        if (!player.isCreative()) stack.shrink(1);
        Networks.of(server.getMinecraftServer()).attach(this);
        if (data != null) f.device.unpack(TagValueInput.create(ProblemReporter.DISCARDING, Levels.registryAccess(server), data.copyTag()));
        settle(f.type);
        return null;
    }

    /** After a unit came or went: the others may have gained or lost a strip, and a panel somewhere to lead. */
    private void settle(UnitType changed) {
        for (Fitted f : fitted()) f.device.changed();
        repatch();
        changedLook();
        markDirty();
        if (changed == UnitType.POWER_STRIP) {
            Platform.GET.facesChanged(world, getPos());
            Platform.GET.facesChanged(world, getPos().up());
        }
    }

    /** The item for a unit, with what is inside it. Call while the unit still has its id. */
    private ItemStack pack(Fitted f, WorldServer server) {
        ItemStack stack = Stacks.of(f.type.item());
        // Where the cables of a panel led means nothing in another rack.
        if (f.type == UnitType.PATCH_PANEL && f.device.customName().isEmpty()) return stack;
        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, Levels.registryAccess(server));
        f.device.save(out);
        f.device.pack(out);
        NBTTagCompound tag = carried(out);
        // A unit that is as it was made stacks with new ones.
        TagValueOutput plain = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, Levels.registryAccess(server));
        make(f.type, f.at).device.save(plain);
        if (tag.equals(carried(plain))) return stack;
        int things = tag.getTagList("Items", Constants.NBT.TAG_COMPOUND).tagCount();
        Stacks.set(stack, Rack.UNIT.get(), CustomData.of(tag));
        if (things > 0) {
            Stacks.set(stack, DataComponents.MAX_STACK_SIZE, 1);
            Stacks.set(stack, DataComponents.LORE, new ItemLore(List.of(Component.translatable("siliconics.rack.holds", things).withStyle(s -> s.withColor(TextFormatting.GRAY).withItalic(false)))));
        }
        return stack;
    }

    /** The part of saved data that still means something once a unit is out of its rack. */
    private static NBTTagCompound carried(TagValueOutput out) {
        NBTTagCompound tag = out.buildResult();
        for (String place : List.of("device", "to", "runs", "holders")) tag.removeTag(place);
        // An empty unit has no use for these, and they would keep it from stacking with a new one.
        if (tag.getTagList("Items", Constants.NBT.TAG_COMPOUND).isEmpty()) for (String past : List.of("last_snapshot", "celsius", "job", "unsaid")) tag.removeTag(past);
        return tag;
    }

    /** Lets the drives of a unit go, so that they can be mounted wherever the item ends up. */
    private static void release(NetDevice d) {
        if (d.id() == 0) return;
        if (d instanceof Computer c) c.release();
        if (d instanceof Nas nas) nas.releaseDrives();
    }

    /** Takes the unit at a rack unit out and gives it to the player. Returns why not, or null when done. */
    public @Nullable String take(EntityPlayerMP player, int place) {
        Fitted f = covering(place);
        if (f == null || !(world instanceof WorldServer server) || isInvalid()) return "siliconics.rack.nothing";
        Networks n = Networks.of(server.getMinecraftServer());
        if (!Players.mayInteract(player, server, getPos()) || !n.allows(player, f.device.id(), Right.MANAGE)) return "siliconics.refused.manage";
        if (Protection.protects() && !n.allows(player, f.device.id(), Right.REWIRE)) return "siliconics.refused.rewire";
        // Cables that came through a panel go back to it before the unit goes.
        for (PatchPanel panel : panels()) {
            if (panel == f.device) panel.unpatch(null);
            else {
                panel.unpatch(f.device);
                panel.forget(f.at);
            }
        }
        for (ItemStack lead : pull(f.device)) if (!player.isCreative()) Players.giveBack(player.inventory, lead);
        release(f.device);
        ItemStack stack = pack(f, server);
        n.remove(f.device);
        units[f.at] = null;
        // A screen still open on the unit must not hand out a second copy of what went into the item.
        if (f.device instanceof IInventory c) c.clear();
        Players.giveBack(player.inventory, stack);
        settle(f.type);
        return null;
    }

    @Override protected void breaking(WorldServer level) {
        spilled.clear();
        for (PatchPanel panel : panels()) panel.unpatch(null);
        for (Fitted f : fitted()) {
            spilled.addAll(pull(f.device));
            release(f.device);
            spilled.add(pack(f, level));
        }
    }
    @Override protected void broken(WorldServer level, BlockPos pos) {
        for (ItemStack stack : spilled) States.popResource(level, pos, stack);
        spilled.clear();
        for (Fitted f : fitted()) if (f.device instanceof IInventory c) c.clear();
        Arrays.fill(units, null);
    }

    // ------------------------------------------------------------------ screens
    /** A click on the rack: the screen of the unit there, or else of the rack. */
    public void openAt(EntityPlayerMP player, int place) {
        Fitted f = covering(place);
        if (f == null || !openUnit(player, f.at)) open(player);
    }

    /** Opens the screen of the unit that starts at a rack unit. Returns false if it has none. */
    boolean openUnit(EntityPlayerMP player, int at) {
        Fitted f = at < 0 || at >= UNITS ? null : units[at];
        Container before = player.openContainer;
        if (f == null || !f.device.open(player)) return false;
        Container now = player.openContainer;
        if (now != before && now != player.inventoryContainer) {
            BACK.put(player, new Back(now, this));
            Packets.send(player, "rack_unit", buf -> buf.writeVarInt(now.windowId));
        }
        return true;
    }

    /** A window holds its player, so the weak keys of the map never let one go by themselves. */
    static void forget(@Nullable EntityPlayerMP player) { if (player == null) BACK.clear(); else BACK.remove(player); }

    /** The Back tab of a unit screen that was opened from a rack. */
    static void back(EntityPlayerMP player, int container) {
        Back back = BACK.get(player);
        if (back == null || back.menu != player.openContainer || back.menu.windowId != container || back.rack.isInvalid()) return;
        if (back.menu.canInteractWith(player) && Containers.stillValidBlockEntity(back.rack, player)) back.rack.open(player);
    }

    @Override public Component title() { return Component.translatable("block.siliconics.server_rack"); }
    @Override public Container createMenu(int id, InventoryPlayer inventory, EntityPlayer player) { return new RackMenu(id, inventory, this); }

    // ------------------------------------------------------------------ power from other blocks
    @Override public @Nullable EnergyPort energyAt(@Nullable EnumFacing side) {
        for (Fitted f : units) if (f != null && f.device instanceof PowerStrip strip) return strip.energy().intake();
        return null;
    }

    // ------------------------------------------------------------------ look
    private static RackLook look(Fitted f) {
        NetDevice d = f.device;
        int light, bars = -1;
        if (d instanceof Battery b) {
            bars = b.bars();
            light = bars > 1 ? 1 : 2;
        } else if (d instanceof PatchPanel p) light = p.light();
        else if (d instanceof PowerStrip s) light = s.running() ? 1 : 0;
        else if (d instanceof FanUnit fan) light = fan.running() ? 1 : 0;
        else {
            boolean fault = d instanceof Computer c && c.id() != 0 && c.fault() != null;
            light = d.on() ? fault ? 2 : 1 : 0;
        }
        return new RackLook(f.type, f.at, light, bars, d instanceof PatchPanel ? 0 : Math.min(RackLook.SOCKETS, d.ports()), bays(d));
    }

    /** The most lamps a row of ports has. Each then stands for a few ports next to each other. */
    private static final int LAMPS = 6;
    private static List<Nas.Light> bays(NetDevice d) {
        if (d instanceof Nas nas) return nas.lights();
        if (d instanceof Computer c) return c.filled().stream().map(full -> full ? Nas.Light.HEALTHY : Nas.Light.EMPTY).toList();
        if (!(d instanceof Switch s)) return List.of();
        Nas.Light[] out = new Nas.Light[Math.min(LAMPS, s.ports())];
        Arrays.fill(out, Nas.Light.EMPTY);
        if (d.id() != 0) for (var run : d.networks().graph().runsOf(d.id())) for (var p : List.of(run.a(), run.b())) {
            if (p.device() == d.id() && p.port() < s.ports()) out[p.port() * out.length / s.ports()] = Nas.Light.HEALTHY;
        }
        return List.of(out);
    }

    /** What the rack shows now: from the units on the server, from the last message on a client. */
    public List<RackLook> looks() {
        if (onClient()) return looks;
        List<RackLook> out = new ArrayList<>();
        for (Fitted f : units) if (f != null) out.add(look(f));
        return out;
    }

    /** Sends the look of both halves if it differs from what was last sent. */
    void changedLook() {
        if (!(world instanceof WorldServer server) || isInvalid()) return;
        List<RackLook> now = looks();
        List<RackLook.Lead> joined = leads();
        if (now.equals(looks) && joined.equals(leads)) return;
        looks = now;
        leads = joined;
        sync();
        BlockPos above = getPos().up();
        server.notifyBlockUpdate(above, server.getBlockState(above), server.getBlockState(above), 2);
    }

    @Override public List<ModelBox> boxes() { return boxes.get(() -> RackLook.boxes(looks, leads, getBlockState().getValue(RackBlock.FACING), false)); }

    @Override protected void saveLook(ValueOutput out) {
        out.store("units", RackLook.CODEC.listOf(), looks());
        out.store("leads", RackLook.Lead.CODEC.listOf(), leads());
    }
    @Override protected void loadLook(ValueInput in) {
        looks = in.read("units", RackLook.CODEC.listOf()).orElse(List.of());
        leads = in.read("leads", RackLook.Lead.CODEC.listOf()).orElse(List.of());
        boxes.changed();
        if (onClient()) world.notifyBlockUpdate(getPos(), getBlockState(), getBlockState(), 8);
    }
    /** The units come back from the saved look. Their devices are loaded right after. */
    @Override protected void load(ValueInput in) {
        for (RackLook look : looks) {
            int at = look.at();
            if (at >= 0 && at < UNITS && (units[at] == null || units[at].type != look.type())) units[at] = make(look.type(), at);
        }
    }
}
