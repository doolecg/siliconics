package dev.siliconics.making;

import dev.siliconics.core.security.Right;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;

public final class LithographyMenu extends MachineMenu {
    /** Top left corners of the slots, in the order of the machine's slots. */
    public static final int[][] AT = {{28, 24}, {28, 59}, {84, 23}, {150, 59}};

    private final @Nullable Lithography machine;

    public static final int EJECT = 0;

    public double progress;
    public @Nullable Direction eject;
    public Lithography.State state = Lithography.State.IDLE;

    public LithographyMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, new SimpleContainer(Lithography.SLOTS), null);
        extra.readBlockPos();
    }
    LithographyMenu(int id, Inventory inventory, Lithography machine) { this(id, inventory, machine, machine); }

    private LithographyMenu(int id, Inventory inventory, Container inside, @Nullable Lithography machine) {
        super(Making.LITHOGRAPHY_MENU.get(), id, inventory, inside, machine);
        this.machine = machine;
        for (int i = 0; i < Lithography.SLOTS; i++) {
            int slot = i;
            machineSlot(i, AT[i][0], AT[i][1], i == Lithography.OUTPUT ? Slot.Section.RESULT : Slot.Section.CONTAINER,
                    stack -> Lithography.takes(inventory.player.level(), slot, stack));
        }
        playerSlots(inventory, 8, 84);
    }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        buf.writeDouble(Math.round(machine.progress() * 100) / 100.0);
        buf.writeEnum(machine.state());
        buf.writeVarLong(machine.energy.stored());
        buf.writeVarLong(machine.energy.capacity());
        buf.writeByte(machine.ejector.side() == null ? -1 : machine.ejector.side().ordinal());
    }
    @Override public void read(RegistryFriendlyByteBuf buf) {
        progress = buf.readDouble();
        state = buf.readEnum(Lithography.State.class);
        stored = buf.readVarLong();
        capacity = buf.readVarLong();
        int side = buf.readByte();
        eject = side < 0 ? null : Direction.values()[side];
    }
    @Override protected void action(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) {
        if (action != EJECT || !may(Right.MANAGE)) return;
        machine.ejector.next();
        machine.setChanged();
        syncSoon();
    }
}
