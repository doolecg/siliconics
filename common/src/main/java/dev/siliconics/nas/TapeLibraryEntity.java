package dev.siliconics.nas;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.block.Slots;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ContainerHelper;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.MenuProvider;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import java.util.UUID;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** A tape library: slots for backup tapes, and the device that writes them. */
public final class TapeLibraryEntity extends MachineEntity implements Slots, MenuProvider, Faces.Energy, Audible {
    public static final int TAPES = 8;

    private final NonNullList<ItemStack> items = NonNullList.withSize(TAPES, ItemStack.EMPTY);
    private final Buffer energy = new Buffer(10_000, this::markDirty);
    private final TapeLibrary library = new TapeLibrary(this, 0, this, this::show) {
        @Override public @Nullable EnergyPort source() { return energy.stored() > 0 ? energy : null; }
        @Override public boolean open(EntityPlayerMP player) { return TapeLibraryEntity.this.open(player); }
    };

    /** For the game, which makes one this way when it reads a chunk. */
    public TapeLibraryEntity() { this(BlockPos.ORIGIN, null); }
    public TapeLibraryEntity(BlockPos pos, @Nullable IBlockState state) { super(NasFeature.LIBRARY.entity().get(), pos, state); }

    @Override public void hum(Audible.Voices out) { if (getBlockState().getValue(MachineBlock.LIT)) out.add(Sounds.LIBRARY_LOOP, Sounds.AS_MADE); }

    private void show() {
        boolean on = library.on();
        if (MachineBlock.lit(this, on)) Sounds.switched(world, getPos(), on, false, false);
    }
    @Override public NetDevice device() { return library; }
    public TapeLibrary library() { return library; }
    @Override public @Nullable EnergyPort energyAt(@Nullable EnumFacing side) { return energy.intake(); }

    @Override protected void save(ValueOutput out) { ContainerHelper.saveAllItems(out.tag(), items, true, out.registries()); energy.save(out); }
    @Override protected void load(ValueInput in) { items.clear(); ContainerHelper.loadAllItems(in.tag(), items, in.registries()); energy.load(in); }
    @Override protected void broken(WorldServer level, BlockPos pos) { Containers.dropContents(level, pos, (IInventory) this); }

    @Override public void setInventorySlotContents(int slot, ItemStack stack) {
        items.set(slot, stack);
        if (Stacks.is(stack, NasFeature.TAPE.get()) && !Stacks.has(stack, NasFeature.TAPE_ID.get())) Stacks.set(stack, NasFeature.TAPE_ID.get(), UUID.randomUUID());
        markDirty();
    }
    @Override public int getInventoryStackLimit() { return 1; }
    @Override public NonNullList<ItemStack> slots() { return items; }
    @Override public boolean isUsableByPlayer(EntityPlayer player) { return Containers.stillValidBlockEntity(this, player); }
    @Override public boolean isItemValidForSlot(int slot, ItemStack stack) { return Stacks.is(stack, NasFeature.TAPE.get()); }

    @Override public Component title() { return library.name(); }
    @Override public Container createMenu(int id, InventoryPlayer inventory, EntityPlayer player) { return new TapeMenu(id, inventory, this); }
}
