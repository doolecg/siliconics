package dev.siliconics.gear;

import dev.siliconics.Packets;
import dev.siliconics.computer.OsDrives;
import dev.siliconics.core.net.NetGraph;
import dev.siliconics.core.net.PortRef;
import dev.siliconics.core.net.Run;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.SimpleContainer;
import dev.siliconics.mc.Stacks;
import dev.siliconics.menu.Layout;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.Networks;
import dev.siliconics.network.Remote;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The front of a switch or router: its ports, what is at the other end of each, and the settings of the managed ones. */
public final class SwitchMenu extends SyncedMenu {
    public static final int VLAN = 0, LABEL = 1, JOIN = 2, MAP = 3, ACCESS = 4;
    public static final int WIDTH = 190, GRID_TOP = Layout.TOP + Layout.PAD;
    private static final int MOST_LISTED = 64;

    /** A port as the screen shows it. {@code load} is a percentage. */
    public record Port(boolean linked, String name, String kind, String address, double gb, int load, int vlan, String label) {
        public static final Port EMPTY = new Port(false, "", "", "", 0, 0, 0, "");
    }
    public record Listed(String name, String kind, String address) {}

    public final Switch.Model model;
    private final IInventory parts;
    private final @Nullable Switch unit;

    public final List<Port> ports = new ArrayList<>();
    public final List<Listed> devices = new ArrayList<>();
    public boolean running, hasAccess;
    /** Bit 1 to 16 set for each VLAN a router was told to join. */
    public int joins;

    public SwitchMenu(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, extra.readEnum(Switch.Model.class), null);
    }
    public SwitchMenu(int id, InventoryPlayer inventory, Switch unit) { this(id, inventory, unit.model(), unit); }

    private SwitchMenu(int id, InventoryPlayer inventory, Switch.Model model, @Nullable Switch unit) {
        super(Gear.SWITCH_MENU.get(), id, inventory);
        this.model = model;
        this.unit = unit;
        this.parts = unit == null ? new SimpleContainer(model.slots()) : unit;
        for (int i = 0; i < model.slots(); i++) {
            // A router keeps its firewall modules apart from its transceivers.
            int x = i < model.fibre ? Layout.MARGIN + i * Layout.SLOT : WIDTH - Layout.MARGIN - Layout.SLOT * (model.slots() - i);
            addSlotToContainer(new PartSlot(i, x + 1, slotsTop(model) + 1));
        }
        for (int i = 0; i < model.ports(); i++) ports.add(Port.EMPTY);
        playerSlots(inventory, Layout.playerX(WIDTH), inventoryTop(model));
    }

    // ------------------------------------------------------------------ layout, shared with the screen
    /** A model with one row of ports has room for a number under each light. */
    public static boolean numbered(Switch.Model m) { return m.ports() <= 10; }
    public static int columns(Switch.Model m) { return numbered(m) ? m.ports() : 12; }
    public static int portWidth(Switch.Model m) { return m == Switch.Model.SWITCH_8 ? 19 : m == Switch.Model.ROUTER ? 14 : 12; }
    public static int portHeight(Switch.Model m) { return numbered(m) ? 24 : 12; }
    private static int rows(Switch.Model m) { return (m.ports() + columns(m) - 1) / columns(m); }
    /** The height of the sunken box with the ports. */
    public static int gridHeight(Switch.Model m) { return rows(m) * (portHeight(m) + Layout.SPLIT) - Layout.SPLIT + 2 * Layout.PAD; }
    public static int slotsTop(Switch.Model m) { return Layout.TOP + gridHeight(m) + Layout.GAP; }
    public static int editorTop(Switch.Model m) { return slotsTop(m) + (m.slots() > 0 ? Layout.SLOT + Layout.GAP : 0); }
    public static int joinsTop(Switch.Model m) { return editorTop(m) + (m.managed() ? Layout.BUTTON + Layout.GAP : 0); }
    /** The sunken box with the VLANs a router joins, and under it a mark for each device. */
    public static int vlansTop(Switch.Model m) { return joinsTop(m) + Layout.LINE; }
    public static final int VLANS_HIGH = 2 * Layout.DENSE + Layout.SPLIT + 2 * Layout.PAD;
    public static int devicesTop(Switch.Model m) { return vlansTop(m) + VLANS_HIGH + Layout.GAP; }
    public static int inventoryTop(Switch.Model m) { return m == Switch.Model.ROUTER ? Layout.playerY(devicesTop(m) + 11) : joinsTop(m) + 1; }
    public static int height(Switch.Model m) { return Layout.height(inventoryTop(m)); }

    private final class PartSlot extends Slot {
        PartSlot(int index, int x, int y) { super(parts, index, x, y); }
        @Override public boolean isItemValid(ItemStack stack) {
            if (unit == null) return getSlotIndex() < model.fibre ? Stacks.is(stack, Gear.TRANSCEIVER.get()) || Stacks.is(stack, Gear.FAST_TRANSCEIVER.get()) : Stacks.is(stack, Gear.FIREWALL_MODULE.get());
            return mayHandle(player) && unit.isItemValidForSlot(getSlotIndex(), stack);
        }
        @Override public boolean canTakeStack(EntityPlayer who) {
            if (unit == null) return true;
            // A transceiver stays in while a fibre cable is plugged into it.
            return mayHandle(who) && !(getSlotIndex() < model.fibre && unit.plugged(model.copper + getSlotIndex()));
        }
        @Override public int getSlotStackLimit() { return 1; }
        @Override public int getItemStackLimit(ItemStack stack) { return 1; }
    }

    private boolean mayHandle(EntityPlayer who) { return allows(who, Right.MANAGE) && Remote.near(who, unit.host); }
    private boolean allows(EntityPlayer who, Right right) {
        return who instanceof EntityPlayerMP p && Networks.of(p.world.getMinecraftServer()).allows(p, unit.id(), right);
    }

    @Override public boolean canInteractWith(EntityPlayer who) { return unit == null || Remote.stillValid(who, unit); }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        Networks networks = unit.networks();
        NetGraph graph = networks.graph();
        Port[] view = new Port[model.ports()];
        for (Run r : graph.runsOf(unit.id())) {
            if (!r.type().carriesData()) continue;
            for (PortRef here : List.of(r.a(), r.b())) {
                if (here.device() != unit.id() || here.port() >= view.length) continue;
                long other = here.equals(r.a()) ? r.b().device() : r.a().device();
                Networks.Entry e = networks.entry(other);
                view[here.port()] = new Port(true, e == null ? "" : e.name(), e == null ? "" : e.kind(), OsDrives.address(networks, other),
                        graph.linkGb(r), (int) Math.round(networks.meter().load(r.id(), networks.now()) * 20) * 5, 0, "");
            }
        }
        buf.writeBoolean(unit.on());
        buf.writeBoolean(Router.ACCESS != null);
        for (int i = 0; i < view.length; i++) {
            Port p = view[i] == null ? Port.EMPTY : view[i];
            buf.writeBoolean(p.linked());
            buf.writeUtf(p.name());
            buf.writeUtf(p.kind());
            buf.writeUtf(p.address());
            buf.writeDouble(p.gb());
            buf.writeVarInt(p.load());
            buf.writeVarInt(unit.vlan(i));
            buf.writeUtf(unit.label(i));
        }
        int mask = 0;
        List<Networks.Entry> listed = new ArrayList<>();
        if (unit instanceof Router router) {
            for (int vlan : router.joins()) mask |= 1 << vlan;
            for (long id : graph.networkOf(unit.id()).stream().sorted().toList()) {
                Networks.Entry e = networks.entry(id);
                if (e != null && id != unit.id() && listed.size() < MOST_LISTED) listed.add(e);
            }
        }
        buf.writeVarInt(mask);
        buf.writeVarInt(listed.size());
        for (Networks.Entry e : listed) {
            buf.writeUtf(e.name());
            buf.writeUtf(e.kind());
            buf.writeUtf(OsDrives.address(networks, e.id()));
        }
    }

    @Override public void read(RegistryFriendlyByteBuf buf) {
        running = buf.readBoolean();
        hasAccess = buf.readBoolean();
        ports.clear();
        for (int i = 0; i < model.ports(); i++) {
            ports.add(new Port(buf.readBoolean(), buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readDouble(), buf.readVarInt(), buf.readVarInt(), buf.readUtf()));
        }
        joins = buf.readVarInt();
        devices.clear();
        for (int i = buf.readVarInt(); i > 0; i--) devices.add(new Listed(buf.readUtf(), buf.readUtf(), buf.readUtf()));
    }

    @Override protected void action(EntityPlayerMP from, int action, RegistryFriendlyByteBuf buf) { handle(from, action, buf); }

    /** Server side: does what a screen asked. Returns false if it was refused. */
    public boolean perform(EntityPlayerMP from, int action, Consumer<RegistryFriendlyByteBuf> arguments) {
        return handle(from, action, Packets.unpack(Entities.registryAccess(from), Packets.pack(Entities.registryAccess(from), arguments)));
    }

    private boolean handle(EntityPlayerMP from, int action, RegistryFriendlyByteBuf buf) {
        if (unit == null) return false;
        switch (action) {
            case VLAN -> {
                int port = buf.readVarInt(), vlan = buf.readVarInt();
                if (!mayConfigure(from, port) || vlan < 0 || vlan > 16) return false;
                unit.vlan(port, vlan);
            }
            case LABEL -> {
                int port = buf.readVarInt();
                String label = buf.readUtf(64);
                if (!mayConfigure(from, port)) return false;
                unit.label(port, label);
            }
            case JOIN -> {
                int vlan = buf.readVarInt();
                if (!(unit instanceof Router router) || vlan < 1 || vlan > 16 || !allows(from, Right.MANAGE)) return false;
                router.join(vlan);
            }
            case MAP -> { return MapMenu.open(from, unit); }
            case ACCESS -> {
                if (!(unit instanceof Router) || Router.ACCESS == null || !allows(from, Right.MANAGE)) return false;
                Router.ACCESS.accept(from, unit);
            }
            default -> { return false; }
        }
        syncSoon();
        return true;
    }

    private boolean mayConfigure(EntityPlayer who, int port) {
        return model.managed() && port >= 0 && port < model.ports() && allows(who, Right.MANAGE);
    }
}
