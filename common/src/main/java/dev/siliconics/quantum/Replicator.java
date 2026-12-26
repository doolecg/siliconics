package dev.siliconics.quantum;

import dev.siliconics.core.quantum.Cost;
import dev.siliconics.sound.Sounds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/** Makes the item on a scan chip out of matter pellets and a great deal of energy, inside a clean room. */
public final class Replicator extends MatterMachine {
    public static final int CHIP = 0, PELLETS = 1, OUTPUT = 2;

    private long pellets, paid;
    /** The item the energy paid so far was for. */
    private Item making = Items.AIR;

    public Replicator(BlockPos pos, BlockState state) {
        super(Quantum.REPLICATOR.entity().get(), pos, state, "block.siliconics.replicator", 3, 3_000_000, Quantum.REPLICATOR_RATE::get);
    }

    public long heldPellets() { return pellets; }
    /** What the item on the chip costs, or null if there is no chip or the item may not be made. */
    public @Nullable Cost cost() {
        Item target = ScanChips.scanned(items.get(CHIP));
        if (level == null || target == null) return null;
        ItemStack stack = new ItemStack(target);
        return MatterCost.makeable(stack) ? MatterCost.of(level.registryAccess(), stack) : null;
    }
    @Override protected ItemStack inside() { return pellets <= 0 ? ItemStack.EMPTY : new ItemStack(Quantum.PELLET.get(), (int) Math.min(pellets, Integer.MAX_VALUE)); }
    @Override protected void emptied() { pellets = 0; paid = 0; }
    @Override protected Sounds.Cue voice() { return Sounds.REPLICATOR_LOOP; }
    @Override public double progress() {
        Cost cost = cost();
        return cost == null ? 0 : Math.min(1, (double) paid / cost.fe());
    }
    @Override protected int outputSlot() { return OUTPUT; }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot == CHIP ? ScanChips.scanned(stack) != null : slot == PELLETS && stack.is(Quantum.PELLET.get()) && stack.getComponentsPatch().isEmpty();
    }

    @Override protected Status work(ServerLevel level) {
        Item target = ScanChips.scanned(items.get(CHIP));
        if (target != making) {
            making = target == null ? Items.AIR : target;
            paid = 0;
        }
        if (target == null) return Status.NO_CHIP;
        Cost cost = cost();
        if (cost == null) return Status.REFUSED;
        ItemStack in = items.get(PELLETS);
        if (pellets < cost.pellets() && canPlaceItem(PELLETS, in)) {
            int n = (int) Math.min(in.getCount(), cost.pellets() - pellets);
            in.shrink(n);
            pellets += n;
            setChanged();
        }
        if (pellets < cost.pellets()) return Status.NO_PELLETS;
        ItemStack made = new ItemStack(target);
        if (!fits(made)) return Status.FULL;
        if (!CleanRooms.cleanAt(level, getBlockPos())) return Status.NOT_CLEAN;
        long draw = Math.max(0, Math.min(Math.min(Quantum.REPLICATOR_RATE.get() * modules.steps(level.getGameTime()), cost.fe() - paid), modules.affords(energy)));
        if (draw == 0 && paid < cost.fe()) return Status.NO_POWER;
        modules.pay(energy, draw);
        paid += draw;
        if (paid >= cost.fe()) {
            pellets -= cost.pellets();
            paid = 0;
            output(made);
        }
        setChanged();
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

    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return MatterMenu.replicator(id, inventory, this); }
}
