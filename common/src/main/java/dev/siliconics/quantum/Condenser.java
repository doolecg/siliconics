package dev.siliconics.quantum;

import dev.siliconics.sound.Sounds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Crushes unwanted items, of any mix, into matter pellets. */
public final class Condenser extends MatterMachine {
    public static final int INPUT = 0, OUTPUT = 1;
    private static final int PER_TICK = 4;

    private long crushed;

    public Condenser(BlockPos pos, BlockState state) {
        super(Quantum.CONDENSER.entity().get(), pos, state, "block.siliconics.matter_condenser", 2, 100_000, () -> Quantum.CONDENSE_FE.get() * PER_TICK);
    }

    /** Items counted towards the next pellet. */
    public long crushed() { return crushed; }
    @Override protected Sounds.Cue voice() { return Sounds.CONDENSER_LOOP; }
    @Override public double progress() { return Math.min(1, (double) crushed / Quantum.PER_PELLET.get()); }
    @Override protected int outputSlot() { return OUTPUT; }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return slot == INPUT && MatterCost.makeable(stack); }

    @Override protected Status work(ServerLevel level) {
        ItemStack in = items.get(INPUT), pellet = new ItemStack(Quantum.PELLET.get());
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
        long n = Math.min(Math.min(in.getCount(), PER_TICK * modules.steps(level.getGameTime())), room);
        if (fe > 0) n = Math.min(n, modules.affords(energy) / fe);
        if (n <= 0) return Status.NO_POWER;
        modules.pay(energy, n * fe);
        in.shrink((int) n);
        crushed += n;
        if (crushed >= per && fits(pellet)) {
            output(pellet.copy());
            crushed -= per;
        }
        setChanged();
        return Status.WORKING;
    }

    @Override protected void save(ValueOutput out) { super.save(out); out.putLong("crushed", crushed); }
    @Override protected void load(ValueInput in) { super.load(in); crushed = Math.max(0, in.getLongOr("crushed", 0)); }

    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return MatterMenu.condenser(id, inventory, this); }
}
