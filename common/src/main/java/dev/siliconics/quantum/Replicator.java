package dev.siliconics.quantum;

import dev.siliconics.core.quantum.Cost;
import dev.siliconics.mc.Kind;
import dev.siliconics.mc.Levels;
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

/** Makes the item on a scan chip out of matter pellets and a great deal of energy, inside a clean room. */
public final class Replicator extends MatterMachine {
    public static final int CHIP = 0, PELLETS = 1, OUTPUT = 2;

    private long pellets, paid;
    /** The item the energy paid so far was for. */
    private Kind making = Kind.NONE;

    /** For the game, which makes one this way when it reads a chunk. */
    public Replicator() { this(BlockPos.ORIGIN, null); }
    public Replicator(BlockPos pos, @Nullable IBlockState state) {
        super(Quantum.REPLICATOR.entity().get(), pos, state, "block.siliconics.replicator", 3, 3_000_000, Quantum.REPLICATOR_RATE::get);
    }

    public long heldPellets() { return pellets; }
    /** What the item on the chip costs, or null if there is no chip or the item may not be made. */
    public @Nullable Cost cost() {
        Kind target = ScanChips.scanned(items.get(CHIP));
        if (world == null || target == null) return null;
        ItemStack stack = target.stack(1);
        return MatterCost.makeable(stack) ? MatterCost.of(Levels.registryAccess(world), stack) : null;
    }
    @Override protected ItemStack inside() { return pellets <= 0 ? ItemStack.EMPTY : Stacks.of(Quantum.PELLET.get(), (int) Math.min(pellets, Integer.MAX_VALUE)); }
    @Override protected void emptied() { pellets = 0; paid = 0; }
    @Override protected Sounds.Cue voice() { return Sounds.REPLICATOR_LOOP; }
    @Override public double progress() {
        Cost cost = cost();
        return cost == null ? 0 : Math.min(1, (double) paid / cost.fe());
    }
    @Override protected int outputSlot() { return OUTPUT; }
    @Override public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return slot == CHIP ? ScanChips.scanned(stack) != null : slot == PELLETS && Stacks.is(stack, Quantum.PELLET.get()) && Stacks.plain(stack);
    }

    @Override protected Status work(WorldServer level) {
        Kind target = ScanChips.scanned(items.get(CHIP));
        if (!making.equals(target == null ? Kind.NONE : target)) {
            making = target == null ? Kind.NONE : target;
            paid = 0;
        }
        if (target == null) return Status.NO_CHIP;
        Cost cost = cost();
        if (cost == null) return Status.REFUSED;
        ItemStack in = items.get(PELLETS);
        if (pellets < cost.pellets() && isItemValidForSlot(PELLETS, in)) {
            int n = (int) Math.min(in.getCount(), cost.pellets() - pellets);
            in.shrink(n);
            pellets += n;
            markDirty();
        }
        if (pellets < cost.pellets()) return Status.NO_PELLETS;
        ItemStack made = target.stack(1);
        if (!fits(made)) return Status.FULL;
        if (!CleanRooms.cleanAt(level, getPos())) return Status.NOT_CLEAN;
        long draw = Math.max(0, Math.min(Math.min(Quantum.REPLICATOR_RATE.get() * modules.steps(level.getTotalWorldTime()), cost.fe() - paid), modules.affords(energy)));
        if (draw == 0 && paid < cost.fe()) return Status.NO_POWER;
        modules.pay(energy, draw);
        paid += draw;
        if (paid >= cost.fe()) {
            pellets -= cost.pellets();
            paid = 0;
            output(made);
        }
        markDirty();
        return Status.WORKING;
    }

    @Override protected void save(ValueOutput out) {
        super.save(out);
        out.putLong("pellets", pellets);
        saveCount(out, "making", making, paid);
    }
    @Override protected void load(ValueInput in) {
        super.load(in);
        pellets = Math.max(0, in.getLongOr("pellets", 0));
        making = loadItem(in, "making");
        paid = Math.max(0, in.getLongOr("making_count", 0));
    }

    @Override public Container createMenu(int id, InventoryPlayer inventory, EntityPlayer player) { return MatterMenu.replicator(id, inventory, this); }
}
