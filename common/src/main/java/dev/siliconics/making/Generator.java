package dev.siliconics.making;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.Ticks;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Platform;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** Burns furnace fuel. A piece burns for as long as in a furnace, but waits while the buffer is full, so nothing is wasted. */
public final class Generator extends PoweredMachine implements Ticks, Audible {
    public static final int FUEL = 0;

    private final EnergyPort outlet = energy.outlet();
    private final Platform.Neighbour[] around = new Platform.Neighbour[6];
    /** FE still to come from the burning piece, and all it gives. */
    private long left, whole;

    private final NetDevice device = new NetDevice(this, 0) {
        @Override public String kind() { return "block.siliconics.generator"; }
        @Override public int ports() { return 0; }
        @Override public int powerPorts() { return POWER_SOCKETS; }
        @Override public EnergyPort source() { return outlet; }
    };

    /** For the game, which makes one this way when it reads a chunk. */
    public Generator() { this(BlockPos.ORIGIN, null); }
    public Generator(BlockPos pos, @Nullable IBlockState state) { super(Making.GENERATOR.entity().get(), pos, state, 1, Making.GENERATOR_BUFFER.get()); }

    @Override protected NetDevice device() { return device; }
    @Override public EnergyPort energyAt(@Nullable EnumFacing side) { return outlet; }

    @Override public void hum(Audible.Voices out) {
        if (getBlockState().getValue(MachineBlock.LIT)) out.add(Sounds.GENERATOR_LOOP, 1);
    }

    static boolean isFuel(ItemStack stack) { return Platform.GET.burnTime(stack) > 0; }
    @Override public boolean isItemValidForSlot(int slot, ItemStack stack) { return isFuel(stack); }
    /** Only what is left over, such as an empty bucket. */
    @Override public boolean canExtractItem(int slot, ItemStack stack, EnumFacing side) { return !isFuel(stack); }

    @Override public void serverTick(WorldServer level) {
        if (left <= 0 && energy.stored() < energy.capacity()) light(level);
        long made = energy.insert(Math.min(left, Making.GENERATOR_OUTPUT.get()), true);
        left -= made;
        MachineBlock.lit(this, made > 0);
        if (energy.stored() > 0) push(level);
    }

    private void light(WorldServer level) {
        ItemStack fuel = getStackInSlot(FUEL);
        int ticks = Platform.GET.burnTime(fuel);
        if (ticks <= 0) return;
        left = whole = (long) ticks * Making.GENERATOR_OUTPUT.get();
        ItemStack remainder = Platform.GET.remainder(fuel);
        fuel.shrink(1);
        if (!remainder.isEmpty()) {
            if (fuel.isEmpty()) setInventorySlotContents(FUEL, remainder);
            else Containers.dropItemStack(level, getPos().getX(), getPos().getY(), getPos().getZ(), remainder);
        }
        markDirty();
    }

    private void push(WorldServer level) {
        for (EnumFacing d : EnumFacing.values()) {
            int i = d.ordinal();
            if (around[i] == null) around[i] = Platform.GET.neighbour(level, getPos().offset(d), d.getOpposite());
            EnergyPort to = around[i].energy();
            if (to != null) EnergyPort.move(energy, to, energy.stored());
        }
    }

    /** 0 to 1: how much of the burning piece is left. */
    public double flame() { return whole <= 0 ? 0 : (double) left / whole; }

    @Override protected void save(ValueOutput out) {
        super.save(out);
        out.putLong("left", left);
        out.putLong("whole", whole);
    }
    @Override protected void load(ValueInput in) {
        super.load(in);
        left = in.getLongOr("left", 0);
        whole = in.getLongOr("whole", 0);
    }

    @Override public Container createMenu(int id, InventoryPlayer inventory, EntityPlayer player) { return new GeneratorMenu(id, inventory, this); }
}
