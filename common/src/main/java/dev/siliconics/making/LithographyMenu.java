package dev.siliconics.making;

import dev.siliconics.core.security.Right;
import dev.siliconics.menu.Layout;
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
    public static final int[][] AT = {{31, 26}, {31, 61}, {86, 25}, {152, 61}};
    public static final int PLAYER_Y = Layout.playerY(Layout.TOP + Layout.GAUGE);

    private final @Nullable Lithography machine;

    public static final int WIDTH = 176;

    public double progress;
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
        upgradeSlots(machine, WIDTH, true);
        sides(machine);
        playerSlots(inventory, 8, PLAYER_Y);
    }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        buf.writeDouble(Math.round(machine.progress() * 100) / 100.0);
        buf.writeEnum(machine.state());
        buf.writeVarLong(machine.energy.stored());
        buf.writeVarLong(machine.energy.capacity());
    }
    @Override public void read(RegistryFriendlyByteBuf buf) {
        progress = buf.readDouble();
        state = buf.readEnum(Lithography.State.class);
        stored = buf.readVarLong();
        capacity = buf.readVarLong();
    }
}
