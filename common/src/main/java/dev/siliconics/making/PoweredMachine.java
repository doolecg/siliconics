package dev.siliconics.making;

import dev.siliconics.block.MachineEntity;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.Faces;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * A machine with a few item slots and a store of energy. Every side shows the same slots; subclasses say what may go in and
 * come out. The game drops the slots' contents when the block breaks.
 */
abstract class PoweredMachine extends MachineEntity implements WorldlyContainer, MenuProvider, Faces.Items, Faces.Energy {
    private final NonNullList<ItemStack> items;
    private final int[] slots;
    protected final Buffer energy;

    PoweredMachine(BlockEntityType<?> type, BlockPos pos, BlockState state, int size, long capacity) {
        super(type, pos, state);
        items = NonNullList.withSize(size, ItemStack.EMPTY);
        slots = IntStream.range(0, size).toArray();
        energy = new Buffer(capacity, this::setChanged);
    }

    @Override public Component getDisplayName() { return Component.translatable(getBlockState().getBlock().getDescriptionId()); }
    @Override public @Nullable Container itemsAt(@Nullable Direction side) { return this; }

    @Override protected void save(ValueOutput out) {
        energy.save(out);
        ContainerHelper.saveAllItems(out.tag(), items, true, out.registries());
    }
    @Override protected void load(ValueInput in) {
        energy.load(in);
        items.clear();
        ContainerHelper.loadAllItems(in.tag(), items, in.registries());
    }

    @Override public int getContainerSize() { return items.size(); }
    @Override public boolean isEmpty() { return items.stream().allMatch(ItemStack::isEmpty); }
    @Override public ItemStack getItem(int slot) { return items.get(slot); }
    @Override public ItemStack removeItem(int slot, int count) {
        ItemStack out = ContainerHelper.removeItem(items, slot, count);
        if (!out.isEmpty()) setChanged();
        return out;
    }
    @Override public ItemStack removeItemNoUpdate(int slot) { return ContainerHelper.takeItem(items, slot); }
    @Override public void setItem(int slot, ItemStack stack) {
        items.set(slot, stack);
        setChanged();
    }
    @Override public boolean stillValid(Player player) { return Container.stillValidBlockEntity(this, player); }
    @Override public void clearContent() { items.clear(); }

    @Override public int[] getSlotsForFace(Direction side) { return slots; }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) { return canPlaceItem(slot, stack); }
}
