package dev.siliconics.terminal;

import net.minecraft.core.NonNullList;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;

/** The recipe being put together in a pattern terminal. Its stacks are samples, so they never drop and nothing is used up. */
public final class Draft {
    public static final int INPUTS = TerminalAccess.GRID, OUTPUTS = 3;

    private final Runnable changed;
    /** The inputs, then the outputs of a processing recipe. */
    public final SimpleContainer samples = new SimpleContainer(INPUTS + OUTPUTS) {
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
            // A crafting table takes one item in each cell.
            for (int i = 0; i < INPUTS; i++) if (samples.getItem(i).getCount() > 1) samples.setItem(i, samples.getItem(i).copyWithCount(1));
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
        changed.run();
    }

    void save(ValueOutput out) {
        ContainerHelper.saveAllItems(out.tag(), samples.getItems(), true, out.registries());
        out.putBoolean("processing", processing);
        out.putString("maker", maker);
        out.putString("file", file);
        out.putString("to", to.name());
    }
    void load(ValueInput in) {
        NonNullList<ItemStack> items = samples.getItems();
        items.clear();
        ContainerHelper.loadAllItems(in.tag(), items, in.registries());
        processing = in.getBooleanOr("processing", false);
        maker = in.getStringOr("maker", "");
        file = in.getStringOr("file", "");
        String where = in.getStringOr("to", To.STICK.name());
        for (To t : To.values()) if (t.name().equals(where)) to = t;
    }
}
