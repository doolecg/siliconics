package dev.siliconics.block;

import dev.siliconics.automation.Automation;
import dev.siliconics.platform.Buffer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** The module slots of a machine: speed modules make it faster, and efficiency modules make the same work cost less energy. */
public final class Upgrades extends SimpleContainer {
    public static final int SLOTS = 4;
    /** Tenths of the usual time, by the number of speed modules. */
    private static final int[] TENTHS = {10, 7, 5, 3, 2};
    /** The share of the energy that is left with each efficiency module. */
    private static final double SAVING = 0.75;

    /** Whether the machine uses energy, so that efficiency modules do something in it. */
    public final boolean powered;
    private final Runnable changed;
    /** Part of an FE that the work so far cost beyond what was taken. */
    private double owed;

    public Upgrades(boolean powered, Runnable changed) {
        super(SLOTS);
        this.powered = powered;
        this.changed = changed;
    }

    @Override public int getMaxStackSize() { return 1; }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        return stack.is(Automation.SPEED_MODULE.get()) || powered && stack.is(Automation.EFFICIENCY_MODULE.get());
    }
    @Override public void setChanged() { super.setChanged(); changed.run(); }

    private int count(Item module) { return (int) dev.siliconics.mc.SlotList.items(this).stream().filter(s -> s.is(module)).count(); }

    /** How many times faster than without modules. */
    public double speed() { return 10.0 / TENTHS[count(Automation.SPEED_MODULE.get())]; }
    /** Ticks left of a time that takes this many without modules. */
    public int ticks(int usual) { return usual <= 0 ? 0 : Math.max(1, usual * TENTHS[count(Automation.SPEED_MODULE.get())] / 10); }
    /** The usual ticks' worth of work to do in the tick at this time. Over time they add up to {@link #speed}. */
    public int steps(long time) {
        int tenths = TENTHS[count(Automation.SPEED_MODULE.get())];
        long at = Math.floorMod(time, 1_000_000L);
        return (int) ((at + 1) * 10 / tenths - at * 10 / tenths);
    }

    /** From 0 to 1: what the same work costs, against a machine without modules. */
    public double cost() { return Math.pow(SAVING, count(Automation.EFFICIENCY_MODULE.get())); }
    /** Energy per tick while it works, against a machine without modules. */
    public double draw() { return speed() * cost(); }
    /** What a single payment of this much comes to. */
    public long cost(long usual) { return (long) Math.ceil(usual * cost()); }
    /** For how much work, in FE as it costs without modules, the energy in store pays. */
    public long affords(Buffer energy) { return (long) Math.max(0, (energy.stored() - owed) / cost()); }
    /** Pays for work that {@link #affords} allowed. */
    public void pay(Buffer energy, long usual) {
        owed += usual * cost();
        long whole = (long) owed;
        energy.extract(whole, true);
        owed -= whole;
    }
}
