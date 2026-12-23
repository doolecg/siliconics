package dev.siliconics.quantum;

import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.block.Sides;
import dev.siliconics.block.Upgrades;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * A machine with slots, a store of energy and an output. Pipes and hoppers may put what a slot accepts into any side, and
 * take only from the output. What it has taken into itself is given back when it is broken or a player asks for it.
 */
public abstract class MatterMachine extends MachineEntity implements MenuProvider, WorldlyContainer, Faces.Energy, Faces.Items, Audible {
    /** What a machine is doing or waiting for. The name is part of a translation key. */
    public enum Status { IDLE, WORKING, NO_POWER, NO_PELLETS, FULL, NOT_CLEAN, NO_CHIP, REFUSED }

    protected final NonNullList<ItemStack> items;
    protected final Buffer energy;
    private final PowerFeed feed;
    protected Status status = Status.IDLE;
    private final Sides sides = new Sides(this);
    protected final Upgrades modules = new Upgrades(true, this::setChanged);

    protected MatterMachine(BlockEntityType<?> type, BlockPos pos, BlockState state, String kind, int slots, long store, java.util.function.LongSupplier rate) {
        super(type, pos, state);
        this.items = NonNullList.withSize(slots, ItemStack.EMPTY);
        this.energy = new Buffer(store, this::setChanged);
        this.feed = new PowerFeed(this, kind, energy, () -> (long) Math.ceil(rate.getAsLong() * modules.draw())) {
            // Its store takes far more than a whole base draws, and would leave everything else on the cable without power.
            @Override public boolean canWait() { return true; }
            @Override public boolean open(ServerPlayer player) { return MatterMachine.this.open(player); }
        };
    }

    protected abstract int outputSlot();
    /** Does one tick of work and says what the machine is doing. */
    protected abstract Status work(ServerLevel level);
    /** 0 to 1: how far the thing being made has come. */
    public abstract double progress();
    /** What the machine has taken in and would give back. */
    protected ItemStack inside() { return ItemStack.EMPTY; }
    /** Forgets what {@link #inside} listed, once it has been handed over. */
    protected void emptied() {}

    public Status status() { return status; }

    @Override public void hum(Audible.Voices out) {
        if (getBlockState().getValue(MachineBlock.LIT)) out.add(Sounds.MATTER_LOOP, 1);
    }

    @Override public void serverTick(ServerLevel level) {
        status = work(level);
        sides.work(level, this);
        MachineBlock.lit(this, status == Status.WORKING);
    }

    /** Puts one more of {@code item} in the output slot. */
    protected void output(ItemStack item) {
        ItemStack there = items.get(outputSlot());
        if (there.isEmpty()) items.set(outputSlot(), item);
        else there.grow(item.getCount());
        setChanged();
    }

    protected boolean fits(ItemStack item) {
        ItemStack there = items.get(outputSlot());
        return there.isEmpty() || ItemStack.isSameItemSameComponents(there, item) && there.getCount() + item.getCount() <= there.getMaxStackSize();
    }

    /** Gives a player what the machine has taken into itself. */
    void eject(ServerPlayer player) {
        ItemStack all = inside();
        if (all.isEmpty()) return;
        emptied();
        setChanged();
        for (ItemStack part : split(all)) {
            player.getInventory().add(part);
            if (!part.isEmpty()) Containers.dropItemStack(player.level(), player.getX(), player.getY(), player.getZ(), part);
        }
    }

    /** A count that may be over the stack size, as stacks that are not. */
    private static java.util.List<ItemStack> split(ItemStack all) {
        java.util.List<ItemStack> out = new java.util.ArrayList<>();
        for (int left = all.getCount(); left > 0; ) {
            int n = Math.min(left, all.getMaxStackSize());
            out.add(all.copyWithCount(n));
            left -= n;
        }
        return out;
    }

    @Override protected void broken(ServerLevel level, BlockPos pos) {
        Containers.dropContents(level, pos, this);
        for (ItemStack part : split(inside())) Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, part);
        emptied();
    }

    @Override protected NetDevice device() { return feed; }
    @Override public Upgrades upgrades() { return modules; }
    @Override public Sides sides() { return sides; }
    @Override public EnergyPort energyAt(@Nullable Direction side) { return energy.intake(); }
    @Override public MatterMachine itemsAt(@Nullable Direction side) { return this; }

    /** Saves an item and a count that may be far over a stack. */
    protected static void saveCount(ValueOutput out, String name, Item item, long count) {
        out.putString(name + "_item", BuiltInRegistries.ITEM.getKey(item).toString());
        out.putLong(name + "_count", count);
    }
    protected static Item loadItem(ValueInput in, String name) {
        net.minecraft.resources.Identifier id = net.minecraft.resources.Identifier.tryParse(in.getStringOr(name + "_item", ""));
        return id == null ? Items.AIR : BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
    }

    @Override protected void save(ValueOutput out) {
        ContainerHelper.saveAllItems(out, items, true);
        energy.save(out);
    }
    @Override protected void load(ValueInput in) {
        items.clear();
        ContainerHelper.loadAllItems(in, items);
        energy.load(in);
    }

    // ------------------------------------------------------------------ container
    @Override public int getContainerSize() { return items.size(); }
    @Override public boolean isEmpty() { return items.stream().allMatch(ItemStack::isEmpty); }
    @Override public ItemStack getItem(int slot) { return items.get(slot); }
    @Override public ItemStack removeItem(int slot, int count) {
        ItemStack out = ContainerHelper.removeItem(items, slot, count);
        if (!out.isEmpty()) setChanged();
        return out;
    }
    @Override public ItemStack removeItemNoUpdate(int slot) { return ContainerHelper.takeItem(items, slot); }
    @Override public void setItem(int slot, ItemStack stack) { items.set(slot, stack); setChanged(); }
    @Override public boolean stillValid(Player player) { return net.minecraft.world.Container.stillValidBlockEntity(this, player); }
    @Override public void clearContent() { items.clear(); setChanged(); }

    @Override public int[] getSlotsForFace(Direction side) { return java.util.stream.IntStream.range(0, items.size()).toArray(); }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) { return sides.opensIn(side) && canPlaceItem(slot, stack); }
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) { return slot == outputSlot() && sides.opensOut(side); }

    @Override public Component getDisplayName() { return feed.name(); }
}
