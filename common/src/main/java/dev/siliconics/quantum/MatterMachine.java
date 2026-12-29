package dev.siliconics.quantum;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.block.Sides;
import dev.siliconics.block.Slots;
import dev.siliconics.block.Ticks;
import dev.siliconics.block.Upgrades;
import dev.siliconics.mc.BlockEntityType;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ContainerHelper;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.Ids;
import dev.siliconics.mc.Kind;
import dev.siliconics.mc.MenuProvider;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.mc.WorldlyContainer;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/**
 * A machine with slots, a store of energy and an output. Pipes and hoppers may put what a slot accepts into any side, and
 * take only from the output. What it has taken into itself is given back when it is broken or a player asks for it.
 */
public abstract class MatterMachine extends MachineEntity implements Ticks, MenuProvider, WorldlyContainer, Faces.Energy, Faces.Items, Audible, Slots {
    /** What a machine is doing or waiting for. The name is part of a translation key. */
    public enum Status { IDLE, WORKING, NO_POWER, NO_PELLETS, FULL, NOT_CLEAN, NO_CHIP, REFUSED }

    protected final NonNullList<ItemStack> items;
    protected final Buffer energy;
    private final PowerFeed feed;
    protected Status status = Status.IDLE;
    private final Sides sides = new Sides(this);
    protected final Upgrades modules = new Upgrades(true, this::markDirty);

    protected MatterMachine(BlockEntityType<?> type, BlockPos pos, IBlockState state, String kind, int slots, long store, java.util.function.LongSupplier rate) {
        super(type, pos, state);
        this.items = NonNullList.withSize(slots, ItemStack.EMPTY);
        this.energy = new Buffer(store, this::markDirty);
        this.feed = new PowerFeed(this, kind, energy, () -> (long) Math.ceil(rate.getAsLong() * modules.draw())) {
            // Its store takes far more than a whole base draws, and would leave everything else on the cable without power.
            @Override public boolean canWait() { return true; }
            @Override public boolean open(EntityPlayerMP player) { return MatterMachine.this.open(player); }
        };
    }

    protected abstract int outputSlot();
    /** Does one tick of work and says what the machine is doing. */
    protected abstract Status work(WorldServer level);
    /** 0 to 1: how far the thing being made has come. */
    public abstract double progress();
    /** What the machine has taken in and would give back. */
    protected ItemStack inside() { return ItemStack.EMPTY; }
    /** Forgets what {@link #inside} listed, once it has been handed over. */
    protected void emptied() {}

    public Status status() { return status; }

    @Override public void hum(Audible.Voices out) {
        if (getBlockState().getValue(MachineBlock.LIT)) out.add(voice(), Sounds.AS_MADE);
    }
    /** What it sounds like at work. */
    protected abstract Sounds.Cue voice();

    @Override public void serverTick(WorldServer level) {
        status = work(level);
        sides.work(level, this);
        MachineBlock.lit(this, status == Status.WORKING);
    }

    /** Puts one more of {@code item} in the output slot. */
    protected void output(ItemStack item) {
        ItemStack there = items.get(outputSlot());
        if (there.isEmpty()) items.set(outputSlot(), item);
        else there.grow(item.getCount());
        markDirty();
    }

    protected boolean fits(ItemStack item) {
        ItemStack there = items.get(outputSlot());
        return there.isEmpty() || Stacks.isSameItemSameComponents(there, item) && there.getCount() + item.getCount() <= there.getMaxStackSize();
    }

    /** Gives a player what the machine has taken into itself. */
    void eject(EntityPlayerMP player) {
        ItemStack all = inside();
        if (all.isEmpty()) return;
        emptied();
        markDirty();
        for (ItemStack part : split(all)) {
            player.inventory.addItemStackToInventory(part);
            if (!part.isEmpty()) Containers.dropItemStack(player.world, player.posX, player.posY, player.posZ, part);
        }
    }

    /** A count that may be over the stack size, as stacks that are not. */
    private static java.util.List<ItemStack> split(ItemStack all) {
        java.util.List<ItemStack> out = new java.util.ArrayList<>();
        for (int left = all.getCount(); left > 0; ) {
            int n = Math.min(left, all.getMaxStackSize());
            out.add(Stacks.copyWithCount(all, n));
            left -= n;
        }
        return out;
    }

    @Override protected void broken(WorldServer level, BlockPos pos) {
        Containers.dropContents(level, pos, this);
        for (ItemStack part : split(inside())) Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, part);
        emptied();
    }

    @Override protected NetDevice device() { return feed; }
    @Override public Upgrades upgrades() { return modules; }
    @Override public Sides sides() { return sides; }
    @Override public EnergyPort energyAt(@Nullable EnumFacing side) { return energy.intake(); }
    @Override public MatterMachine itemsAt(@Nullable EnumFacing side) { return this; }

    /** Saves an item and a count that may be far over a stack. */
    protected static void saveCount(ValueOutput out, String name, Kind item, long count) {
        out.putString(name + "_item", item.id().toString());
        out.putLong(name + "_count", count);
    }
    protected static Kind loadItem(ValueInput in, String name) {
        ResourceLocation id = Ids.tryParse(in.getStringOr(name + "_item", ""));
        return id == null ? Kind.NONE : Kind.of(id);
    }

    @Override protected void save(ValueOutput out) {
        ContainerHelper.saveAllItems(out.tag(), items, true, out.registries());
        energy.save(out);
    }
    @Override protected void load(ValueInput in) {
        items.clear();
        ContainerHelper.loadAllItems(in.tag(), items, in.registries());
        energy.load(in);
    }

    // ------------------------------------------------------------------ container
    @Override public NonNullList<ItemStack> slots() { return items; }
    @Override public boolean isUsableByPlayer(EntityPlayer player) { return Containers.stillValidBlockEntity(this, player); }

    @Override public int[] getSlotsForFace(EnumFacing side) { return java.util.stream.IntStream.range(0, items.size()).toArray(); }
    @Override public boolean canInsertItem(int slot, ItemStack stack, @Nullable EnumFacing side) { return sides.opensIn(side) && isItemValidForSlot(slot, stack); }
    @Override public boolean canExtractItem(int slot, ItemStack stack, EnumFacing side) { return slot == outputSlot() && sides.opensOut(side); }

    @Override public Component title() { return feed.name(); }
}
