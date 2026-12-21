package dev.siliconics.making;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;

public final class GeneratorMenu extends MachineMenu {
    public static final int SLOT_X = 36, SLOT_Y = 58;

    private final @Nullable Generator machine;

    public double flame;

    public GeneratorMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, new SimpleContainer(1), null);
        extra.readBlockPos();
    }
    GeneratorMenu(int id, Inventory inventory, Generator machine) { this(id, inventory, machine, machine); }

    private GeneratorMenu(int id, Inventory inventory, Container inside, @Nullable Generator machine) {
        super(Making.GENERATOR_MENU.get(), id, inventory, inside, machine);
        this.machine = machine;
        machineSlot(Generator.FUEL, SLOT_X, SLOT_Y, stack -> Generator.isFuel(inventory.player.level(), stack));
        playerSlots(inventory, 8, 84);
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
