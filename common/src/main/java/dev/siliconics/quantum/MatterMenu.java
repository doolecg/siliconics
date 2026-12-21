package dev.siliconics.quantum;

import dev.siliconics.core.security.Right;
import dev.siliconics.menu.SyncedMenu;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The inside of a matter condenser, scanner or replicator: its slots, one bar and one line. */
public final class MatterMenu extends SyncedMenu {
    public static final int EJECT = 0, SIDE = 1;
    public static final int SLOT_Y = 36, PLAYER_Y = 92, OUTPUT_X = 134;

    private final @Nullable MatterMachine machine;
    /** Whether the machine takes things into itself that a button can give back. */
    public final boolean keeps;

    public MatterMachine.Status status = MatterMachine.Status.IDLE;
    public double progress;
    public @Nullable Direction eject;
    /** What the machine has taken in: items in a scanner, pellets in a replicator, counted items in a condenser. */
    public long held, needed;

    private MatterMenu(MenuType<MatterMenu> type, int id, Inventory inventory, @Nullable MatterMachine machine, boolean keeps, int... slotsAt) {
        super(type, id, inventory);
        this.machine = machine;
        this.keeps = keeps;
        Container slots = machine == null ? new SimpleContainer(slotsAt.length + 1) : machine;
        for (int i = 0; i < slotsAt.length; i++) addSlot(new Guarded(slots, i, slotsAt[i]));
        addSlot(new Guarded(slots, slotsAt.length, OUTPUT_X) {
            @Override public boolean mayPlace(ItemStack stack) { return false; }
        });
        playerSlots(inventory, 8, PLAYER_Y);
    }

    private static @Nullable MatterMachine none(RegistryFriendlyByteBuf extra) { extra.readBlockPos(); return null; }

    static MatterMenu condenser(int id, Inventory inventory, RegistryFriendlyByteBuf extra) { return new MatterMenu(Quantum.CONDENSER_MENU.get(), id, inventory, none(extra), false, 26); }
    static MatterMenu scanner(int id, Inventory inventory, RegistryFriendlyByteBuf extra) { return new MatterMenu(Quantum.SCANNER_MENU.get(), id, inventory, none(extra), true, 26, 44); }
    static MatterMenu replicator(int id, Inventory inventory, RegistryFriendlyByteBuf extra) { return new MatterMenu(Quantum.REPLICATOR_MENU.get(), id, inventory, none(extra), true, 26, 44); }
    static MatterMenu condenser(int id, Inventory inventory, Condenser machine) { return new MatterMenu(Quantum.CONDENSER_MENU.get(), id, inventory, machine, false, 26); }
    static MatterMenu scanner(int id, Inventory inventory, Scanner machine) { return new MatterMenu(Quantum.SCANNER_MENU.get(), id, inventory, machine, true, 26, 44); }
    static MatterMenu replicator(int id, Inventory inventory, Replicator machine) { return new MatterMenu(Quantum.REPLICATOR_MENU.get(), id, inventory, machine, true, 26, 44); }

    private class Guarded extends Slot {
        Guarded(Container from, int index, int x) { super(from, index, x, SLOT_Y, Section.CONTAINER); }
        @Override public boolean mayPlace(ItemStack stack) { return allows(Right.INSERT) && (machine == null || machine.canPlaceItem(getContainerSlot(), stack)); }
        @Override public boolean mayPickup(Player who) { return allows(Right.TAKE); }
    }

    private boolean allows(Right right) { return machine == null || player instanceof ServerPlayer p && machine.allows(p, right); }

    @Override public boolean stillValid(Player player) { return machine == null || machine.stillValid(player); }

    /** Server side: what pressing a button does, after checking the right of the player. */
    public void act(ServerPlayer player, int action) {
        if (action == SIDE && machine != null && machine.allows(player, Right.MANAGE)) {
            machine.ejector.next();
            machine.setChanged();
            syncSoon();
            return;
        }
        if (action != EJECT || machine == null || !(player instanceof ServerPlayer p) || !machine.allows(p, Right.TAKE)) return;
        machine.eject(p);
        syncSoon();
    }

    @Override protected void action(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) { act(player, action); }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        buf.writeEnum(machine.status());
        buf.writeDouble(Math.round(machine.progress() * 100) / 100.0);
        long have = 0, need = 0;
        if (machine instanceof Condenser c) {
            have = c.crushed();
            need = Quantum.PER_PELLET.get();
        } else if (machine instanceof Scanner s) {
            have = s.held().getCount();
            need = Quantum.SCAN_ITEMS.get();
        } else if (machine instanceof Replicator r) {
            have = r.heldPellets();
            need = r.cost() == null ? 0 : r.cost().pellets();
        }
        buf.writeVarLong(have);
        buf.writeVarLong(need);
        buf.writeByte(machine.ejector.side() == null ? -1 : machine.ejector.side().ordinal());
    }

    @Override public void read(RegistryFriendlyByteBuf buf) {
        status = buf.readEnum(MatterMachine.Status.class);
        progress = buf.readDouble();
        held = buf.readVarLong();
        needed = buf.readVarLong();
        int side = buf.readByte();
        eject = side < 0 ? null : Direction.values()[side];
    }
}
