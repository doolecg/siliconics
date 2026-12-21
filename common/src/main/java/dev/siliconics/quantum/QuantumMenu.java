package dev.siliconics.quantum;

import dev.siliconics.core.quantum.Qpu;
import dev.siliconics.core.security.Right;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.platform.Buffer;
import dev.siliconics.pocket.Pocket;
import dev.siliconics.pocket.Pockets;
import dev.siliconics.pocket.WorldBay;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import org.jspecify.annotations.Nullable;

/** A whole quantum computer: its QPU and drives, its capacitor, and the worlds it runs. */
public final class QuantumMenu extends SyncedMenu {
    /** An action turns the world with its number on or off. The one after the last empties the held container into the tank. */
    public static final int WORLDS = WorldBay.SLOTS, POUR = WORLDS, PRIORITY = POUR + 1;
    public static final int QPU_X = 50, DRIVES_X = 80, SLOT_Y = 36, WORLD_X = 9, WORLD_Y = 91, ROW = 20, PLAYER_X = 43, PLAYER_Y = 188;

    private static final int MOST_PORTS = 12;

    private final @Nullable Cryostat computer;
    private int labelled;

    public double kelvin = Cryostat.WARM;
    public int free, total, rated;
    public long stored, capacity, start, coolant, tank;
    public boolean cold, powered, clean, started, formed = true;
    public final WorldBay.Status[] status = new WorldBay.Status[WORLDS];
    public final boolean[] on = new boolean[WORLDS];
    /** Players inside each world. */
    public final int[] inside = new int[WORLDS];
    public final int[] priority = new int[WORLDS];
    /** The named ways into each running world and out of it. */
    public final List<List<Component>> ports = new ArrayList<>(Collections.nCopies(WORLDS, List.of()));

    public QuantumMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, new SimpleContainer(Cryostat.SLOTS), null);
        extra.readBlockPos();
    }
    QuantumMenu(int id, Inventory inventory, Cryostat computer) { this(id, inventory, computer, computer); }

    private QuantumMenu(int id, Inventory inventory, Container held, @Nullable Cryostat computer) {
        super(Quantum.COMPUTER_MENU.get(), id, inventory);
        this.computer = computer;
        java.util.Arrays.fill(status, WorldBay.Status.EMPTY);
        addSlot(new Held(held, Cryostat.QPU, QPU_X, SLOT_Y));
        for (int i = 0; i < Cryostat.WORLDS - Cryostat.DRIVES; i++) addSlot(new Held(held, Cryostat.DRIVES + i, DRIVES_X + i * 18, SLOT_Y));
        for (int i = 0; i < WORLDS; i++) addSlot(new Held(held, Cryostat.WORLDS + i, WORLD_X, WORLD_Y + i * ROW));
        playerSlots(inventory, PLAYER_X, PLAYER_Y);
    }

    private final class Held extends Slot {
        private final Container from;
        Held(Container from, int index, int x, int y) { super(from, index, x, y, Section.CONTAINER); this.from = from; }
        @Override public boolean mayPlace(ItemStack stack) { return mayChange() && (computer == null || from.canPlaceItem(getContainerSlot(), stack)); }
        @Override public boolean mayPickup(Player who) { return mayChange(); }
        @Override public int getMaxStackSize() { return 1; }
        @Override public int getMaxStackSize(ItemStack stack) { return 1; }
    }

    private boolean mayChange() { return computer == null || player instanceof ServerPlayer p && computer.allows(p, Right.MANAGE); }
    public ItemStack disk(int world) { return slots.get(Cryostat.WORLDS + world).getItem(); }

    /** It can be opened at a port, which may be further away than the cryostat inside. */
    @Override public boolean stillValid(Player player) {
        return computer == null || !computer.isRemoved() && player.level() == computer.getLevel() && player.blockPosition().closerThan(computer.getBlockPos(), 12);
    }

    @Override public void broadcastChanges() {
        if (computer != null && labelled++ % 20 == 0) computer.label();
        super.broadcastChanges();
    }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        Qpu qpu = Qpus.of(computer.getLevel().registryAccess(), computer.getItem(Cryostat.QPU));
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
        for (boolean b : new boolean[] {computer.cold(), computer.powered(), computer.clean(), computer.started(), computer.formed()}) buf.writeBoolean(b);
        WorldBay worlds = computer.worlds();
        for (int i = 0; i < WORLDS; i++) {
            buf.writeEnum(worlds.status(i));
            buf.writeBoolean(worlds.on(i));
            Pocket p = Pockets.on(computer.getLevel().getServer(), worlds.disk(i));
            buf.writeVarInt(p == null ? 0 : Pockets.inside(computer.getLevel().getServer(), p));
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

    @Override protected void action(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) {
        if (action < 0 || action > PRIORITY || !mayChange()) return;
        if (action == POUR) {
            ItemStack left = computer.pour(getCarried());
            if (left != null) setCarried(ItemUtils.createFilledResult(getCarried(), player, left));
        } else if (action == PRIORITY) {
            int world = buf.readVarInt(), to = buf.readInt();
            if (world >= 0 && world < WORLDS) computer.worlds().priority(world, to);
        } else {
            computer.worlds().toggle(action);
        }
        syncSoon();
    }
}
