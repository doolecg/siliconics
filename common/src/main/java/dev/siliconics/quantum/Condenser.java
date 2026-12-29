package dev.siliconics.quantum;

import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.sound.Sounds;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** Crushes unwanted items, of any mix, into matter pellets. */
public final class Condenser extends MatterMachine {
    public static final int INPUT = 0, OUTPUT = 1;
    private static final int PER_TICK = 4;

    private long crushed;

    /** For the game, which makes one this way when it reads a chunk. */
    public Condenser() { this(BlockPos.ORIGIN, null); }
    public Condenser(BlockPos pos, @Nullable IBlockState state) {
        super(Quantum.CONDENSER.entity().get(), pos, state, "block.siliconics.matter_condenser", 2, 100_000, () -> Quantum.CONDENSE_FE.get() * PER_TICK);
    }

    /** Items counted towards the next pellet. */
    public long crushed() { return crushed; }
    @Override protected Sounds.Cue voice() { return Sounds.CONDENSER_LOOP; }
    @Override public double progress() { return Math.min(1, (double) crushed / Quantum.PER_PELLET.get()); }
    @Override protected int outputSlot() { return OUTPUT; }
    @Override public boolean isItemValidForSlot(int slot, ItemStack stack) { return slot == INPUT && MatterCost.makeable(stack); }

    @Override protected Status work(WorldServer level) {
        ItemStack in = items.get(INPUT), pellet = Stacks.of(Quantum.PELLET.get());
        long per = Quantum.PER_PELLET.get();
        if (crushed >= per && fits(pellet)) {
            output(pellet);
            crushed -= per;
        }
        if (in.isEmpty()) return Status.IDLE;
        if (!MatterCost.makeable(in)) return Status.REFUSED;
        // With no room for the pellet it stops one item short, so nothing is crushed for nothing.
        long room = (fits(pellet) ? per : per - 1) - crushed;
        if (room <= 0) return Status.FULL;
        long fe = Quantum.CONDENSE_FE.get();
        long n = Math.min(Math.min(in.getCount(), PER_TICK * modules.steps(level.getTotalWorldTime())), room);
        if (fe > 0) n = Math.min(n, modules.affords(energy) / fe);
        if (n <= 0) return Status.NO_POWER;
        modules.pay(energy, n * fe);
        in.shrink((int) n);
        crushed += n;
        if (crushed >= per && fits(pellet)) {
            output(pellet.copy());
            crushed -= per;
        }
        markDirty();
        return Status.WORKING;
    }

    @Override protected void save(ValueOutput out) { super.save(out); out.putLong("crushed", crushed); }
    @Override protected void load(ValueInput in) { super.load(in); crushed = Math.max(0, in.getLongOr("crushed", 0)); }

    @Override public Container createMenu(int id, InventoryPlayer inventory, EntityPlayer player) { return MatterMenu.condenser(id, inventory, this); }
}
