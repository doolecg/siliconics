package dev.siliconics.making;

import dev.siliconics.block.MachineEntity;
import dev.siliconics.block.Slots;
import dev.siliconics.mc.BlockEntityType;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ContainerHelper;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.MenuProvider;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.mc.WorldlyContainer;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.Faces;
import java.util.stream.IntStream;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.BlockPos;
import org.jspecify.annotations.Nullable;

/**
 * A machine with a few item slots and a store of energy. Every side shows the same slots; subclasses say what may go in and
 * come out. The game drops the slots' contents when the block breaks.
 */
abstract class PoweredMachine extends MachineEntity implements WorldlyContainer, MenuProvider, Faces.Items, Faces.Energy, Slots {
    private final NonNullList<ItemStack> items;
    private final int[] slots;
    protected final Buffer energy;

    PoweredMachine(BlockEntityType<?> type, BlockPos pos, IBlockState state, int size, long capacity) {
        super(type, pos, state);
        items = NonNullList.withSize(size, ItemStack.EMPTY);
        slots = IntStream.range(0, size).toArray();
        energy = new Buffer(capacity, this::markDirty);
    }

    @Override public Component title() { return Component.translatable(getBlockState().getBlock().getTranslationKey()); }
    @Override public @Nullable IInventory itemsAt(@Nullable EnumFacing side) { return this; }

    @Override protected void save(ValueOutput out) {
        energy.save(out);
        ContainerHelper.saveAllItems(out.tag(), items, true, out.registries());
    }
    @Override protected void load(ValueInput in) {
        energy.load(in);
        items.clear();
        ContainerHelper.loadAllItems(in.tag(), items, in.registries());
    }

    @Override public void setInventorySlotContents(int slot, ItemStack stack) {
        items.set(slot, stack);
        markDirty();
    }
    @Override public NonNullList<ItemStack> slots() { return items; }
    @Override public boolean isUsableByPlayer(EntityPlayer player) { return Containers.stillValidBlockEntity(this, player); }
    @Override public void clear() { items.clear(); }

    @Override public int[] getSlotsForFace(EnumFacing side) { return slots; }
    @Override public boolean canInsertItem(int slot, ItemStack stack, @Nullable EnumFacing side) { return isItemValidForSlot(slot, stack); }
}
