package dev.siliconics.nas;

import dev.siliconics.sound.Sounds;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import org.jspecify.annotations.Nullable;

/** A tape library: slots for backup tapes, and the device that writes them. */
public final class TapeLibraryEntity extends MachineEntity implements Container, MenuProvider, Faces.Energy {
    public static final int TAPES = 8;

    private final NonNullList<ItemStack> items = NonNullList.withSize(TAPES, ItemStack.EMPTY);
    private final Buffer energy = new Buffer(10_000, this::setChanged);
    private final TapeLibrary library = new TapeLibrary(this, 0, this, this::show) {
        @Override public @Nullable EnergyPort source() { return energy.stored() > 0 ? energy : null; }
        @Override public boolean open(ServerPlayer player) { return TapeLibraryEntity.this.open(player); }
    };

    public TapeLibraryEntity(BlockPos pos, BlockState state) { super(NasFeature.LIBRARY.entity().get(), pos, state); }

    private void show() {
        boolean on = library.on();
        if (MachineBlock.lit(this, on)) Sounds.switched(level, getBlockPos(), on, false, false);
    }
    @Override public NetDevice device() { return library; }
    public TapeLibrary library() { return library; }
    @Override public @Nullable EnergyPort energyAt(@Nullable Direction side) { return energy.intake(); }

    @Override protected void save(ValueOutput out) { ContainerHelper.saveAllItems(out.tag(), items, true, out.registries()); energy.save(out); }
    @Override protected void load(ValueInput in) { items.clear(); ContainerHelper.loadAllItems(in.tag(), items, in.registries()); energy.load(in); }
    @Override protected void broken(ServerLevel level, BlockPos pos) { Containers.dropContents(level, pos, (Container) this); }

    @Override public int getContainerSize() { return TAPES; }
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
        if (stack.is(NasFeature.TAPE.get()) && !stack.has(NasFeature.TAPE_ID.get())) stack.set(NasFeature.TAPE_ID.get(), UUID.randomUUID());
        setChanged();
    }
    @Override public int getMaxStackSize() { return 1; }
    @Override public boolean stillValid(Player player) { return Container.stillValidBlockEntity(this, player); }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return stack.is(NasFeature.TAPE.get()); }
    @Override public void clearContent() { items.clear(); setChanged(); }

    @Override public Component getDisplayName() { return library.name(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new TapeMenu(id, inventory, this); }
}
