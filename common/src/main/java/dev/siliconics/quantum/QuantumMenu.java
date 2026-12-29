package dev.siliconics.quantum;

import dev.siliconics.core.quantum.Qpu;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ComponentSerialization;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.ItemUtils;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.SimpleContainer;
import dev.siliconics.menu.Layout;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.platform.Buffer;
import dev.siliconics.pocket.Pocket;
import dev.siliconics.pocket.Pockets;
import dev.siliconics.pocket.WorldBay;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** A whole quantum computer: its QPU and drives, its capacitor, and the worlds it runs. */
public final class QuantumMenu extends SyncedMenu {
    /** An action turns the world with its number on or off. The one after the last empties the held container into the tank. {@link #REMOTE} turns {@link Pockets.Keeper#remote} on or off. */
    public static final int WORLDS = WorldBay.SLOTS, POUR = WORLDS, PRIORITY = POUR + 1, REMOTE = PRIORITY + 1;
    public static final int WIDTH = 248, QPU_X = 44, DRIVES_X = 80, SLOT_Y = Layout.TOP + Layout.LINE + 1, STATUS_Y = Layout.TOP + Layout.GAUGE + Layout.GAP,
            WORLD_X = Layout.MARGIN + 1, WORLD_Y = STATUS_Y + Layout.STATUS + Layout.GAP + 1, ROW = Layout.SLOT + Layout.SPLIT, PLAYER_Y = Layout.playerY(WORLD_Y - 1 + WORLDS * ROW - Layout.SPLIT);

    private static final int MOST_PORTS = 12, MOST_LOANS = 12;

    /** Something that holds qubits. */
    public record Use(Component name, int qubits) {}

    private final @Nullable Cryostat computer;
    private int labelled;

    public double kelvin = Cryostat.WARM;
    public int free, total, rated, worldQubits;
    /** Who holds qubits beside the worlds, the oldest first. Long lists are cut. */
    public List<Use> uses = List.of();
    public long stored, capacity, start, coolant, tank;
    public boolean cold, powered, clean, started, formed = true, remote;
    public final WorldBay.Status[] status = new WorldBay.Status[WORLDS];
    public final boolean[] on = new boolean[WORLDS];
    /** Players inside each world. */
    public final int[] inside = new int[WORLDS];
    public final int[] priority = new int[WORLDS];
    /** The named ways into each running world and out of it. */
    public final List<List<Component>> ports = new ArrayList<>(Collections.nCopies(WORLDS, List.of()));

    public QuantumMenu(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, new SimpleContainer(Cryostat.SLOTS), null);
        extra.readBlockPos();
    }
    QuantumMenu(int id, InventoryPlayer inventory, Cryostat computer) { this(id, inventory, computer, computer); }

    private QuantumMenu(int id, InventoryPlayer inventory, IInventory held, @Nullable Cryostat computer) {
        super(Quantum.COMPUTER_MENU.get(), id, inventory);
        this.computer = computer;
        java.util.Arrays.fill(status, WorldBay.Status.EMPTY);
        addSlotToContainer(new Held(held, Cryostat.QPU, QPU_X, SLOT_Y));
        for (int i = 0; i < Cryostat.WORLDS - Cryostat.DRIVES; i++) addSlotToContainer(new Held(held, Cryostat.DRIVES + i, DRIVES_X + i * 18, SLOT_Y));
        for (int i = 0; i < WORLDS; i++) addSlotToContainer(new Held(held, Cryostat.WORLDS + i, WORLD_X, WORLD_Y + i * ROW));
        playerSlots(inventory, Layout.playerX(WIDTH), PLAYER_Y);
    }

    private final class Held extends Slot {
        private final IInventory from;
        Held(IInventory from, int index, int x, int y) { super(from, index, x, y); this.from = from; }
        @Override public boolean isItemValid(ItemStack stack) { return mayChange() && (computer == null || from.isItemValidForSlot(getSlotIndex(), stack)); }
        @Override public boolean canTakeStack(EntityPlayer who) { return mayChange(); }
        @Override public int getSlotStackLimit() { return 1; }
        @Override public int getItemStackLimit(ItemStack stack) { return 1; }
    }

    private boolean mayChange() { return computer == null || player instanceof EntityPlayerMP p && computer.allows(p, Right.MANAGE); }
    public ItemStack disk(int world) { return inventorySlots.get(Cryostat.WORLDS + world).getStack(); }

    /** It can be opened at a port, which may be further away than the cryostat inside. */
    @Override public boolean canInteractWith(EntityPlayer player) {
        return computer == null || !computer.isInvalid() && player.world == computer.getWorld() && Positions.closerThan(Entities.blockPosition(player), computer.getPos(), 12);
    }

    @Override public void detectAndSendChanges() {
        if (computer != null && labelled++ % 20 == 0) computer.label();
        super.detectAndSendChanges();
    }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        Qpu qpu = Qpus.of(Levels.registryAccess(computer.getWorld()), computer.getStackInSlot(Cryostat.QPU));
        Buffer capacitor = computer.capacitor();
        buf.writeDouble(Math.round(computer.temperature() * 100) / 100.0);
        buf.writeVarInt(Math.max(0, computer.qubits()));
        buf.writeVarInt(computer.totalQubits());
        buf.writeVarInt(qpu == null ? 0 : qpu.rated() * Quantum.FACTOR.get());
        buf.writeVarLong(capacitor == null ? 0 : capacitor.stored());
        buf.writeVarLong(capacitor == null ? 0 : capacitor.capacity());
        buf.writeVarLong(Quantum.START_FE.get());
        buf.writeVarLong(computer.coolant());
        buf.writeVarLong(Quantum.COOLANT_TANK.get());
        for (boolean b : new boolean[] {computer.cold(), computer.powered(), computer.clean(), computer.started(), computer.formed(), computer.remote()}) buf.writeBoolean(b);
        WorldBay worlds = computer.worlds();
        buf.writeVarInt(worlds.qubits());
        var loans = computer.loans();
        int listed = Math.min(loans.size(), MOST_LOANS);
        buf.writeVarInt(listed);
        for (var loan : loans.subList(0, listed)) {
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, loan.use());
            buf.writeVarInt(loan.qubits());
        }
        for (int i = 0; i < WORLDS; i++) {
            buf.writeEnum(worlds.status(i));
            buf.writeBoolean(worlds.on(i));
            Pocket p = Pockets.on(computer.getWorld().getMinecraftServer(), worlds.disk(i));
            buf.writeVarInt(p == null ? 0 : Pockets.inside(computer.getWorld().getMinecraftServer(), p));
            buf.writeInt(worlds.priority(i));
            List<Component> named = p == null ? List.of() : Pockets.ports(p);
            int shown = Math.min(named.size(), MOST_PORTS);
            buf.writeVarInt(shown);
            for (int n = 0; n < shown; n++) ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, named.get(n));
        }
    }
    @Override public void read(RegistryFriendlyByteBuf buf) {
        kelvin = buf.readDouble();
        free = buf.readVarInt();
        total = buf.readVarInt();
        rated = buf.readVarInt();
        stored = buf.readVarLong();
        capacity = buf.readVarLong();
        start = buf.readVarLong();
        coolant = buf.readVarLong();
        tank = buf.readVarLong();
        cold = buf.readBoolean();
        powered = buf.readBoolean();
        clean = buf.readBoolean();
        started = buf.readBoolean();
        formed = buf.readBoolean();
        remote = buf.readBoolean();
        worldQubits = buf.readVarInt();
        List<Use> held = new ArrayList<>();
        for (int n = buf.readVarInt(); n > 0; n--) held.add(new Use(ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf), buf.readVarInt()));
        uses = held;
        for (int i = 0; i < WORLDS; i++) {
            status[i] = buf.readEnum(WorldBay.Status.class);
            on[i] = buf.readBoolean();
            inside[i] = buf.readVarInt();
            priority[i] = buf.readInt();
            List<Component> named = new ArrayList<>();
            for (int n = buf.readVarInt(); n > 0; n--) named.add(ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf));
            ports.set(i, named);
        }
    }

    @Override protected void action(EntityPlayerMP player, int action, RegistryFriendlyByteBuf buf) {
        if (action < 0 || action > REMOTE || !mayChange()) return;
        if (action == POUR) {
            ItemStack left = computer.pour(getCarried());
            if (left != null) setCarried(ItemUtils.createFilledResult(getCarried(), player, left));
        } else if (action == PRIORITY) {
            int world = buf.readVarInt(), to = buf.readInt();
            if (world >= 0 && world < WORLDS) computer.worlds().priority(world, to);
        } else if (action == REMOTE) {
            computer.toggleRemote();
        } else {
            computer.worlds().toggle(action);
        }
        syncSoon();
    }
}
