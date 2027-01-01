package dev.siliconics.terminal;

import dev.siliconics.mc.SlotList;
import dev.siliconics.UnknownItem;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.mc.ItemContainerContents;

/** The recipe being put together in a pattern terminal. Its stacks are samples, so they never drop and nothing is used up. */
public final class Draft {
    /** The places of a processing recipe. A crafting recipe has the first {@link TerminalAccess#GRID} of them. */
    public static final int INPUTS = 81, OUTPUTS = 27, PLACES = INPUTS + OUTPUTS;
    /** The places there were before recipes could be long: nine inputs, with three outputs right after them. */
    private static final int OLD_OUTPUTS = 3, OLD_PLACES = TerminalAccess.GRID + OLD_OUTPUTS;
    /** How many times larger or smaller a recipe can be made at once. */
    public static final List<Integer> FACTORS = List.of(2, 3, 5, 10);

    private final Runnable changed;
    /** The inputs, then the outputs of a processing recipe. */
    public final SimpleContainer samples = new SimpleContainer(PLACES) {
        @Override public void setChanged() {
            super.setChanged();
            changed.run();
        }
    };
    /** Where a file is written to. */
    public enum To { STICK, DRIVES, BOTH }

    private To to = To.STICK;
    private boolean processing;
    private String maker = "", file = "";
    private int cleared;

    Draft(Runnable changed) { this.changed = changed; }

    /** Whether it is a recipe for a machine, set by hand, and not one of the crafting table. */
    public boolean processing() { return processing; }
    public String maker() { return maker; }
    /** The name the player gave the file, or empty to name it after what it makes. */
    public String file() { return file; }

    void processing(boolean to) {
        if (processing == to) return;
        processing = to;
        if (!to) {
            // A crafting table takes one item in each cell, and of a fluid only the bucket it came in.
            for (int i = 0; i < TerminalAccess.GRID; i++) {
                ItemStack one = samples.getItem(i).copyWithCount(1);
                if (one.is(UnknownItem.ITEM.get()) && Ghost.of(one).isFluid()) one = ItemStack.EMPTY;
                else one.remove(Ghost.TYPE.get());
                samples.setItem(i, one);
            }
        }
        changed.run();
    }
    public To to() { return to; }
    void to(To next) { to = next; changed.run(); }
    void maker(String to) { maker = to; changed.run(); }
    void file(String to) { file = to; changed.run(); }
    void clear() {
        samples.clearContent();
        file = "";
        cleared++;
        changed.run();
    }
    /** How often it was cleared, also to open another recipe. A screen that sees this change goes back to the top. */
    int cleared() { return cleared; }

    /** The first output, which is what the recipe is for, or an empty stack. */
    public ItemStack made() {
        for (int i = INPUTS; i < PLACES; i++) if (!samples.getItem(i).isEmpty()) return samples.getItem(i);
        return ItemStack.EMPTY;
    }

    /** Whether an amount goes with the size of a batch. One mould is enough for any batch, so what comes back does not. */
    private boolean scales(int i) { return !samples.getItem(i).isEmpty() && !(i < INPUTS && Ghost.of(samples.getItem(i)).kept()); }

    /** Whether every amount can be made this many times larger, or smaller without a rest. */
    public boolean canScale(int by, boolean divide) {
        if (!processing || !FACTORS.contains(by)) return false;
        boolean any = false;
        for (int i = 0; i < PLACES; i++) {
            if (!scales(i)) continue;
            long amount = Ghost.amount(samples.getItem(i));
            if (divide ? amount % by != 0 : amount > Ghost.MOST / by) return false;
            any = true;
        }
        return any;
    }

    /** Makes every amount this many times larger or smaller, or none of them if one cannot be. */
    void scale(int by, boolean divide) {
        if (!canScale(by, divide)) return;
        for (int i = 0; i < PLACES; i++) {
            if (!scales(i)) continue;
            ItemStack sample = samples.getItem(i).copy();
            long amount = Ghost.amount(sample);
            Ghost.setAmount(sample, divide ? amount / by : amount * by);
            samples.setItem(i, sample);
        }
    }

    /** Lays out the samples of a file. One from before long recipes has no more than {@link #OLD_PLACES}, and a longer one always has an output. */
    void open(ItemContainerContents layout) {
        layout.copyInto(SlotList.items(samples));
        if (layout.stream().count() <= OLD_PLACES) moveOldOutputs();
        samples.setChanged();
    }
    private void moveOldOutputs() {
        NonNullList<ItemStack> items = SlotList.items(samples);
        for (int i = 0; i < OLD_OUTPUTS; i++) items.set(INPUTS + i, items.set(TerminalAccess.GRID + i, ItemStack.EMPTY));
    }

    void save(ValueOutput out) {
        ContainerHelper.saveAllItems(out.tag(), SlotList.items(samples), true);
        out.putInt("inputs", INPUTS);
        out.putBoolean("processing", processing);
        out.putString("maker", maker);
        out.putString("file", file);
        out.putString("to", to.name());
    }
    void load(ValueInput in) {
        NonNullList<ItemStack> items = SlotList.items(samples);
        items.clear();
        ContainerHelper.loadAllItems(in.tag(), items);
        // Drafts from before long recipes do not say how many inputs they have.
        if (in.getIntOr("inputs", TerminalAccess.GRID) == TerminalAccess.GRID) moveOldOutputs();
        processing = in.getBooleanOr("processing", false);
        maker = in.getStringOr("maker", "");
        file = in.getStringOr("file", "");
        String where = in.getStringOr("to", To.STICK.name());
        for (To t : To.values()) if (t.name().equals(where)) to = t;
    }
}
