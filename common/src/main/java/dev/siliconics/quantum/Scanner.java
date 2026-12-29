package dev.siliconics.quantum;

import dev.siliconics.mc.Kind;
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

/** Takes in one kind of item until it has enough, then uses them up to write a scan chip. */
public final class Scanner extends MatterMachine {
    public static final int INPUT = 0, BLANK = 1, OUTPUT = 2;

    private Kind item = Kind.NONE;
    private long held, paid;

    /** For the game, which makes one this way when it reads a chunk. */
    public Scanner() { this(BlockPos.ORIGIN, null); }
    public Scanner(BlockPos pos, @Nullable IBlockState state) {
        super(Quantum.SCANNER.entity().get(), pos, state, "block.siliconics.scanner", 3, 1_000_000, Quantum.SCANNER_RATE::get);
    }

    /** The items taken in so far. The count may be over a stack. */
    public ItemStack held() { return held <= 0 || item.isEmpty() ? ItemStack.EMPTY : item.stack((int) Math.min(held, Integer.MAX_VALUE)); }
    @Override protected ItemStack inside() { return held(); }
    @Override protected void emptied() { item = Kind.NONE; held = 0; paid = 0; }
    @Override protected Sounds.Cue voice() { return Sounds.SCANNER_LOOP; }
    @Override public double progress() {
        long fe = Quantum.SCAN_FE.get();
        double items = Math.min(1, (double) held / Quantum.SCAN_ITEMS.get());
        return (items + (fe <= 0 ? items : Math.min(1, (double) paid / fe))) / 2;
    }
    @Override protected int outputSlot() { return OUTPUT; }
    @Override public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return slot == INPUT ? MatterCost.makeable(stack) : slot == BLANK && ScanChips.blank(stack);
    }

    @Override protected Status work(WorldServer level) {
        ItemStack in = items.get(INPUT);
        long need = Quantum.SCAN_ITEMS.get();
        boolean took = false;
        if (held < need && MatterCost.makeable(in) && (held == 0 || item.is(in))) {
            int n = (int) Math.min(in.getCount(), need - held);
            item = Kind.of(in);
            in.shrink(n);
            held += n;
            took = true;
            markDirty();
        }
        if (held < need) return took ? Status.WORKING : !in.isEmpty() && !MatterCost.makeable(in) ? Status.REFUSED : Status.IDLE;
        ItemStack chip = items.get(BLANK);
        if (!ScanChips.blank(chip)) return Status.NO_CHIP;
        if (!items.get(OUTPUT).isEmpty()) return Status.FULL;
        long fe = Quantum.SCAN_FE.get();
        long draw = Math.min(Math.min(Quantum.SCANNER_RATE.get() * modules.steps(level.getTotalWorldTime()), fe - paid), modules.affords(energy));
        if (draw <= 0 && paid < fe) return Status.NO_POWER;
        modules.pay(energy, draw);
        paid += draw;
        if (paid >= fe) {
            chip.shrink(1);
            output(ScanChips.written(item));
            held -= need;
            paid = 0;
            if (held <= 0) item = Kind.NONE;
        }
        markDirty();
        return Status.WORKING;
    }

    @Override protected void save(ValueOutput out) {
        super.save(out);
        saveCount(out, "held", item, held);
        out.putLong("paid", paid);
    }
    @Override protected void load(ValueInput in) {
        super.load(in);
        item = loadItem(in, "held");
        held = item.isEmpty() ? 0 : Math.max(0, in.getLongOr("held_count", 0));
        paid = Math.max(0, in.getLongOr("paid", 0));
    }

    @Override public Container createMenu(int id, InventoryPlayer inventory, EntityPlayer player) { return MatterMenu.scanner(id, inventory, this); }
}
