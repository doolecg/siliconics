package dev.siliconics.gear;

import com.mojang.serialization.Codec;
import dev.siliconics.core.CableType;
import dev.siliconics.core.net.PortRef;
import dev.siliconics.core.net.Role;
import dev.siliconics.core.net.Run;
import dev.siliconics.core.security.Right;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.Platform;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;

/**
 * A switch, whether it is a block or a unit in a rack. Ports are numbered copper first, then the fibre slots. Its container
 * slots are one transceiver for each fibre slot, followed on a router by its firewall modules.
 */
public class Switch extends NetDevice implements Container, MenuProvider {
    public enum Model {
        SWITCH_8("switch_8", 8, 0, 1, () -> Gear.SWITCH_8_WATTS.get()),
        SWITCH_24("switch_24", 24, 2, 10, () -> Gear.SWITCH_24_WATTS.get()),
        SWITCH_48("switch_48", 48, 6, 10, () -> Gear.SWITCH_48_WATTS.get()),
        ROUTER("router", 8, 2, 10, () -> Gear.ROUTER_WATTS.get());

        public final String id;
        /** Numbers of ports. */
        public final int copper, fibre;
        /** Speed of a copper port in Gb. */
        public final double gb;
        private final Supplier<Double> watts;

        Model(String id, int copper, int fibre, double gb, Supplier<Double> watts) {
            this.id = id; this.copper = copper; this.fibre = fibre; this.gb = gb; this.watts = watts;
        }
        public int ports() { return copper + fibre; }
        /** Whether ports can be given a VLAN and a label. */
        public boolean managed() { return this != SWITCH_8; }
        /** Container slots: transceivers, then firewall modules. */
        public int slots() { return fibre + (this == ROUTER ? Router.MODULES : 0); }
    }

    private static final int LABEL_LENGTH = 24;
    private static final Codec<Map<String, String>> LABELS = Codec.unboundedMap(Codec.STRING, Codec.STRING);
    private static final Codec<Map<String, Integer>> VLANS = Codec.unboundedMap(Codec.STRING, Codec.intRange(1, 16));

    private final Model model;
    private final Runnable look;
    private final NonNullList<ItemStack> items;
    private final Map<Integer, String> labels = new HashMap<>();
    private boolean running;

    /** @param look called on the server when the switch turns on or off, and once when it loads */
    public Switch(BlockEntity host, int slot, Model model, Runnable look) {
        super(host, slot);
        this.model = model;
        this.look = look;
        this.items = NonNullList.withSize(model.slots(), ItemStack.EMPTY);
    }

    public Model model() { return model; }

    @Override public String kind() { return "siliconics.device." + model.id; }
    @Override public Role role() { return Role.SWITCH; }
    @Override public int ports() { return model.ports(); }
    @Override public int powerPorts() { return POWER_SOCKETS; }
    @Override public boolean takesFibre(int port) { return port >= model.copper && port < model.ports() && !items.get(port - model.copper).isEmpty(); }
    @Override public boolean takesCopper(int port) { return port < model.copper; }
    @Override public double portGb(int port) {
        if (port < model.copper) return model.gb;
        return items.get(port - model.copper).is(Gear.FAST_TRANSCEIVER.get()) ? FAST_GB : SFP_GB;
    }
    /** The speeds of the two transceivers. */
    public static final double SFP_GB = 100, FAST_GB = 800;
    @Override public boolean tappable() { return false; }
    @Override public boolean copperFed() { return false; }
    @Override public boolean on() { return running; }
    @Override public double wants() { return model.watts.get(); }
    @Override public void powered(double watts) {
        if (watts > 0 == running) return;
        running = watts > 0;
        look.run();
        changed();
    }
    @Override public void attached() { look.run(); }

    /** The VLAN of a port, 0 for any. */
    public int vlan(int port) { return networks().graph().portVlan(new PortRef(id(), port)); }
    public void vlan(int port, int vlan) { networks().setPortVlan(this, port, vlan); }
    public String label(int port) { return labels.getOrDefault(port, ""); }
    public void label(int port, String label) {
        String text = label.strip();
        if (text.length() > LABEL_LENGTH) text = text.substring(0, LABEL_LENGTH);
        if (text.isEmpty()) labels.remove(port);
        else labels.put(port, text);
        host.setChanged();
    }

    /** Whether a cable is in this port. */
    public boolean plugged(int port) {
        PortRef here = new PortRef(id(), port);
        for (Run r : networks().graph().runsOf(id())) if (r.a().equals(here) || r.b().equals(here)) return true;
        return false;
    }

    @Override public boolean open(ServerPlayer player) {
        if (!networks().allows(player, id(), Right.VIEW)) { player.displayClientMessage(Component.translatable("siliconics.refused.view"), true); return true; }
        Platform.GET.openMenu(player, this, buf -> buf.writeEnum(model));
        return true;
    }
    @Override public Component getDisplayName() { return name(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new SwitchMenu(id, inventory, this); }

    @Override public void save(ValueOutput out) {
        super.save(out);
        ContainerHelper.saveAllItems(out.tag(), items, true, out.registries());
        Map<String, String> named = new HashMap<>();
        labels.forEach((port, text) -> named.put(Integer.toString(port), text));
        out.store("labels", LABELS, named);
    }
    @Override public void load(ValueInput in) {
        super.load(in);
        items.clear();
        ContainerHelper.loadAllItems(in.tag(), items, in.registries());
        labels.clear();
        in.read("labels", LABELS).ifPresent(m -> m.forEach((port, text) -> labels.put(Integer.parseInt(port), text)));
    }

    @Override public void pack(ValueOutput out) {
        Map<String, Integer> vlans = new HashMap<>();
        for (int i = 0; i < ports(); i++) if (vlan(i) != 0) vlans.put(Integer.toString(i), vlan(i));
        if (!vlans.isEmpty()) out.store("vlans", VLANS, vlans);
    }
    @Override public void unpack(ValueInput in) {
        in.read("vlans", VLANS).ifPresent(m -> m.forEach((port, vlan) -> vlan(Integer.parseInt(port), vlan)));
    }

    // ------------------------------------------------------------------ container
    @Override public int getContainerSize() { return items.size(); }
    @Override public boolean isEmpty() { return items.stream().allMatch(ItemStack::isEmpty); }
    @Override public ItemStack getItem(int slot) { return items.get(slot); }
    @Override public ItemStack removeItem(int slot, int count) {
        ItemStack out = ContainerHelper.removeItem(items, slot, count);
        if (!out.isEmpty()) setChanged();
        return out;
    }
    @Override public ItemStack removeItemNoUpdate(int slot) { return ContainerHelper.takeItem(items, slot); }
    @Override public void setItem(int slot, ItemStack stack) { items.set(slot, stack); setChanged(); }
    @Override public int getMaxStackSize() { return 1; }
    @Override public void setChanged() { host.setChanged(); changed(); }
    @Override public boolean stillValid(Player player) { return !host.isRemoved() && Container.stillValidBlockEntity(host, player); }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot < model.fibre ? stack.is(Gear.TRANSCEIVER.get()) || stack.is(Gear.FAST_TRANSCEIVER.get()) : stack.is(Gear.FIREWALL_MODULE.get());
    }
    @Override public void clearContent() { items.clear(); setChanged(); }
}
