package dev.siliconics.making;

import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.SimpleContainer;
import dev.siliconics.menu.Layout;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import org.jspecify.annotations.Nullable;

public final class GeneratorMenu extends MachineMenu {
    public static final int X = 21, SLOT_X = X + 8, SLOT_Y = Layout.TOP + 37, PLAYER_Y = Layout.playerY(Layout.TOP + Layout.GAUGE);

    private final @Nullable Generator machine;

    public double flame;

    public GeneratorMenu(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, new SimpleContainer(1), null);
        extra.readBlockPos();
    }
    GeneratorMenu(int id, InventoryPlayer inventory, Generator machine) { this(id, inventory, machine, machine); }

    private GeneratorMenu(int id, InventoryPlayer inventory, IInventory inside, @Nullable Generator machine) {
        super(Making.GENERATOR_MENU.get(), id, inventory, inside, machine);
        this.machine = machine;
        machineSlot(Generator.FUEL, SLOT_X, SLOT_Y, Generator::isFuel);
        playerSlots(inventory, 8, PLAYER_Y);
    }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        buf.writeDouble(Math.round(machine.flame() * 20) / 20.0);
        buf.writeVarLong(machine.energy.stored());
        buf.writeVarLong(machine.energy.capacity());
    }
    @Override public void read(RegistryFriendlyByteBuf buf) {
        flame = buf.readDouble();
        stored = buf.readVarLong();
        capacity = buf.readVarLong();
    }
}
