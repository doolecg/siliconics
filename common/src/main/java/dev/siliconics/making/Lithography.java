package dev.siliconics.making;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.Sides;
import dev.siliconics.block.Ticks;
import dev.siliconics.block.Upgrades;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.RecipeManager;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.PowerGrid;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** The lithography machine. It turns wafers into chips, and does the extra jobs other features add to {@link #JOBS}. */
public final class Lithography extends PoweredMachine implements Ticks, Audible {
    public static final int WAFER = 0, EXTRA = 1, MASK = 2, OUTPUT = 3, SLOTS = 4;

    /** Work that no recipe file can describe, such as mending something with its data kept. */
    public interface Job {
        /** Whether the slot takes this item for the job. */
        boolean takes(int slot, ItemStack stack);
        /** The work to do with what lies in the machine, or null. Must not change the stacks. */
        @Nullable Work match(WorldServer level, ItemStack input, ItemStack extra, ItemStack mask);
    }

    /**
     * @param inputUsed items taken from the wafer slot when done
     * @param extraUsed items taken from the material slot when done
     * @param energy    FE for the whole job
     * @param ticks     how long the job takes with enough power
     */
    public record Work(int inputUsed, int extraUsed, ItemStack result, int energy, int ticks, boolean clean) {}

    /** Asked before the recipes, in this order. */
    public static final List<Job> JOBS = new ArrayList<>();
    /** Whether a job that needs a clean room may run at this place. Nothing is clean until the clean room feature says so. */
    public static BiPredicate<WorldServer, BlockPos> CLEAN = (level, pos) -> false;

    /** What the screen shows about the machine. */
    public enum State { IDLE, WORKING, NO_POWER, NOT_CLEAN, OUTPUT_FULL }

    private final RecipeManager.CachedCheck<LithographyRecipe.Input, LithographyRecipe> recipes = RecipeManager.createCheck(Making.RECIPE_TYPE.get());
    private final EnergyPort intake = energy.intake();
    /** FE used on the job, or ticks worked if the job needs no energy, out of the goal. */
    private long spent, goal;
    /** What is being made, so that work on one thing is never counted towards another. */
    private ItemStack making = ItemStack.EMPTY;
    private State state = State.IDLE;
    private final Sides sides = new Sides(this);
    private final Upgrades modules = new Upgrades(true, this::markDirty);
    /** The steppers are heard again only after this game time, which is about the length of the recording. */
    private long nextSound;

    private final NetDevice device = new NetDevice(this, 0) {

        @Override public String kind() { return "block.siliconics.lithography"; }
        @Override public int ports() { return 0; }
        @Override public int powerPorts() { return POWER_SOCKETS; }
        /** Stops asking a little before the buffer is full, because the power grid plans only twice a second. */
        @Override public double wants() {
            long most = Math.min((long) Math.ceil(Making.LITHOGRAPHY_INTAKE.get() * modules.draw()), energy.capacity() / 11);
            return energy.capacity() - energy.stored() < most * 11 ? 0 : most * PowerGrid.WATTS_PER_FE.get();
        }
        @Override public void powered(double watts) {
            energy.insert(wholeFe(watts), true);
        }
    };

    /** For the game, which makes one this way when it reads a chunk. */
    public Lithography() { this(BlockPos.ORIGIN, null); }
    public Lithography(BlockPos pos, @Nullable IBlockState state) { super(Making.LITHOGRAPHY.entity().get(), pos, state, SLOTS, Making.LITHOGRAPHY_BUFFER.get()); }

    @Override public void hum(Audible.Voices out) { if (getBlockState().getValue(MachineBlock.LIT)) out.add(Sounds.LASER_LOOP, Sounds.AS_MADE); }

    @Override protected NetDevice device() { return device; }
    @Override public Upgrades upgrades() { return modules; }
    @Override public Sides sides() { return sides; }
    @Override public EnergyPort energyAt(@Nullable EnumFacing side) { return intake; }

    /** Whether the slot takes this item, on either side of the game. */
    static boolean takes(World level, int slot, ItemStack stack) {
        if (slot == OUTPUT) return false;
        for (Job job : JOBS) if (job.takes(slot, stack)) return true;
        for (var holder : LithographyRecipe.all(level)) {
            LithographyRecipe r = holder.value();
            if (slot == WAFER && r.input().takes(stack)
                    || slot == EXTRA && r.second().map(p -> p.takes(stack)).orElse(false)
                    || slot == MASK && Stacks.is(stack, r.mask())) return true;
        }
        return false;
    }
    @Override public boolean isItemValidForSlot(int slot, ItemStack stack) { return world != null && takes(world, slot, stack); }
    @Override public boolean canInsertItem(int slot, ItemStack stack, @Nullable EnumFacing side) { return sides.opensIn(side) && isItemValidForSlot(slot, stack); }
    @Override public boolean canExtractItem(int slot, ItemStack stack, EnumFacing side) { return slot == OUTPUT && sides.opensOut(side); }

    private @Nullable Work find(WorldServer level) {
        ItemStack wafer = getStackInSlot(WAFER), extra = getStackInSlot(EXTRA), mask = getStackInSlot(MASK);
        if (wafer.isEmpty()) return null;
        for (Job job : JOBS) {
            Work work = job.match(level, wafer, extra, mask);
            if (work != null) return work;
        }
        var input = new LithographyRecipe.Input(wafer, extra, mask);
        return recipes.getRecipeFor(input, level).map(holder -> {
            LithographyRecipe r = holder.value();
            return new Work(r.input().count(), r.second().map(LithographyRecipe.Portion::count).orElse(0), r.assemble(input, Levels.registryAccess(level)), r.energy(), r.ticks(), r.clean());
        }).orElse(null);
    }

    private boolean fits(ItemStack result) {
        ItemStack there = getStackInSlot(OUTPUT);
        return there.isEmpty() || Stacks.isSameItemSameComponents(there, result) && there.getCount() + result.getCount() <= there.getMaxStackSize();
    }

    @Override public void serverTick(WorldServer level) {
        state = work(level);
        sides.work(level, this);
        MachineBlock.lit(this, state == State.WORKING);
        if (state == State.WORKING && level.getTotalWorldTime() >= nextSound) {
            nextSound = level.getTotalWorldTime() + 60;
            Sounds.play(level, getPos(), Sounds.LITHOGRAPHY);
        }
    }

    private State work(WorldServer level) {
        Work work = find(level);
        if (work == null) {
            spent = goal = 0;
            making = ItemStack.EMPTY;
            return State.IDLE;
        }
        long whole = work.energy() > 0 ? work.energy() : work.ticks();
        if (goal != whole || !ItemStack.areItemStacksEqual(making, work.result())) {
            spent = 0;
            goal = whole;
            making = work.result().copy();
        }
        if (!fits(work.result())) return State.OUTPUT_FULL;
        if (work.clean() && !CLEAN.test(level, getPos())) return State.NOT_CLEAN;
        long step = Math.min(goal - spent, (goal + work.ticks() - 1) / work.ticks() * modules.steps(level.getTotalWorldTime()));
        long got = work.energy() > 0 ? Math.min(step, modules.affords(energy)) : step;
        if (got <= 0) return State.NO_POWER;
        if (work.energy() > 0) modules.pay(energy, got);
        spent += got;
        markDirty();
        if (spent >= goal) {
            ItemStack there = getStackInSlot(OUTPUT);
            if (there.isEmpty()) setInventorySlotContents(OUTPUT, work.result().copy());
            else there.grow(work.result().getCount());
            getStackInSlot(WAFER).shrink(work.inputUsed());
            getStackInSlot(EXTRA).shrink(work.extraUsed());
            spent = 0;
        }
        return State.WORKING;
    }

    public State state() { return state; }
    /** 0 to 1. */
    public double progress() { return goal <= 0 ? 0 : (double) spent / goal; }

    @Override protected void save(ValueOutput out) {
        super.save(out);
        out.putLong("spent", spent);
        out.putLong("goal", goal);
        if (!making.isEmpty()) out.store("making", GameCodecs.STACK, making);
    }
    @Override protected void load(ValueInput in) {
        super.load(in);
        spent = in.getLongOr("spent", 0);
        goal = in.getLongOr("goal", 0);
        making = in.read("making", GameCodecs.STACK).orElse(ItemStack.EMPTY);
    }

    @Override public Container createMenu(int id, InventoryPlayer inventory, EntityPlayer player) { return new LithographyMenu(id, inventory, this); }
}
