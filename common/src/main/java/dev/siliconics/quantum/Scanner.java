package dev.siliconics.quantum;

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

/** Takes in one kind of item until it has enough, then uses them up to write a scan chip. */
public final class Scanner extends MatterMachine {
    public static final int INPUT = 0, BLANK = 1, OUTPUT = 2;

    private Item item = Items.AIR;
    private long held, paid;

    public Scanner(BlockPos pos, BlockState state) {
        super(Quantum.SCANNER.entity().get(), pos, state, "block.siliconics.scanner", 3, 1_000_000, Quantum.SCANNER_RATE::get);
    }

    /** The items taken in so far. The count may be over a stack. */
    public ItemStack held() { return held <= 0 || item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item, (int) Math.min(held, Integer.MAX_VALUE)); }
    @Override protected ItemStack inside() { return held(); }
    @Override protected void emptied() { item = Items.AIR; held = 0; paid = 0; }
    @Override protected Sounds.Cue voice() { return Sounds.SCANNER_LOOP; }
    @Override public double progress() {
        long fe = Quantum.SCAN_FE.get();
        double items = Math.min(1, (double) held / Quantum.SCAN_ITEMS.get());
        return (items + (fe <= 0 ? items : Math.min(1, (double) paid / fe))) / 2;
    }
    @Override protected int outputSlot() { return OUTPUT; }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot == INPUT ? MatterCost.makeable(stack) : slot == BLANK && ScanChips.blank(stack);
    }

    @Override protected Status work(ServerLevel level) {
        ItemStack in = items.get(INPUT);
        long need = Quantum.SCAN_ITEMS.get();
        boolean took = false;
        if (held < need && MatterCost.makeable(in) && (held == 0 || in.is(item))) {
            int n = (int) Math.min(in.getCount(), need - held);
            item = in.getItem();
            in.shrink(n);
            held += n;
            took = true;
            setChanged();
        }
        if (held < need) return took ? Status.WORKING : !in.isEmpty() && !MatterCost.makeable(in) ? Status.REFUSED : Status.IDLE;
        ItemStack chip = items.get(BLANK);
        if (!ScanChips.blank(chip)) return Status.NO_CHIP;
        if (!items.get(OUTPUT).isEmpty()) return Status.FULL;
        long fe = Quantum.SCAN_FE.get();
        long draw = Math.min(Math.min(Quantum.SCANNER_RATE.get() * modules.steps(level.getGameTime()), fe - paid), modules.affords(energy));
        if (draw <= 0 && paid < fe) return Status.NO_POWER;
        modules.pay(energy, draw);
        paid += draw;
        if (paid >= fe) {
            chip.shrink(1);
            output(ScanChips.written(item));
            held -= need;
            paid = 0;
            if (held <= 0) item = Items.AIR;
        }
        setChanged();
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
        held = item == Items.AIR ? 0 : Math.max(0, in.getLongOr("held_count", 0));
        paid = Math.max(0, in.getLongOr("paid", 0));
    }

    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return MatterMenu.scanner(id, inventory, this); }
}
