package dev.siliconics.automation;

import dev.siliconics.Keys;
import dev.siliconics.Siliconics;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.craft.Ingredient;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.network.CraftRunner;
import dev.siliconics.network.NetDevice;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import dev.siliconics.platform.Platform;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;

/** Holds nine recipe sticks and offers their crafting table recipes to craft jobs. */
public final class Fabricator extends MachineEntity implements MenuProvider {
    public static final int STICKS = 9;

    private final SimpleContainer sticks = new SimpleContainer(STICKS) {
        @Override public int getMaxStackSize() { return 1; }
        @Override public boolean canPlaceItem(int slot, ItemStack stack) { return RecipeStick.read(stack) != null; }
        @Override public void setChanged() { super.setChanged(); Fabricator.this.setChanged(); CraftRunner.changed(device().network()); }
        @Override public boolean stillValid(Player player) {
            return !Fabricator.this.isRemoved() && player.canInteractWithBlock(getBlockPos(), 4);
        }
    };
    private final Device device = new Device();

    public Fabricator(BlockPos pos, BlockState state) { super(Automation.FABRICATOR.entity().get(), pos, state); }

    public void setItem(int slot, ItemStack stick) { sticks.setItem(slot, stick); }
    SimpleContainer sticks() { return sticks; }

    @Override protected NetDevice device() { return device; }
    @Override protected void save(ValueOutput out) { ContainerHelper.saveAllItems(out.tag(), sticks.getItems(), true, out.registries()); }
    @Override protected void load(ValueInput in) {
        sticks.getItems().clear();
        ContainerHelper.loadAllItems(in.tag(), sticks.getItems(), in.registries());
    }
    @Override protected void broken(ServerLevel level, BlockPos pos) { Containers.dropContents(level, pos, sticks); }

    @Override public Component getDisplayName() { return device.name(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new FabricatorMenu(id, inventory, this); }

    /**
     * The recipe with every container it empties among what it gives back, so that a stick written without them cannot eat
     * buckets. What the stick already lists is not added twice.
     */
    private Recipe withContainers(Recipe r) {
        Keys keys = Keys.in(level.registryAccess());
        Map<ResKey, Long> emptied = new LinkedHashMap<>();
        for (Ingredient in : r.inputs()) {
            var item = Keys.item(in.options().getFirst());
            ItemStack left = item == null ? ItemStack.EMPTY : Platform.GET.remainder(new ItemStack(item));
            ResKey key = left.isEmpty() ? null : keys.of(left);
            if (key != null) emptied.merge(key, in.count() * left.getCount(), Long::sum);
        }
        if (emptied.isEmpty()) return r;
        Map<ResKey, Long> extras = new LinkedHashMap<>();
        for (ResAmount e : r.extras()) extras.merge(e.key(), e.amount(), Long::sum);
        emptied.forEach((key, n) -> extras.merge(key, n, Math::max));
        List<ResAmount> out = new ArrayList<>();
        extras.forEach((key, n) -> out.add(new ResAmount(key, n)));
        return new Recipe(r.id(), r.result(), r.inputs(), out, r.maker(), true);
    }

    private final class Device extends NetDevice implements CraftRunner.Maker {
        Device() { super(Fabricator.this, 0); }

        @Override public String kind() { return "block." + Siliconics.ID + ".fabricator"; }

        @Override public List<Recipe> recipes() {
            List<Recipe> out = new ArrayList<>();
            for (ItemStack stick : sticks.getItems()) {
                Recipe r = RecipeStick.read(stick);
                if (r != null && r.fabricated()) out.add(withContainers(r));
            }
            if (network() != null) for (RecipeFiles.File f : RecipeFiles.of(network())) if (f.recipe().fabricated()) out.add(withContainers(f.recipe()));
            return out;
        }

        @Override public List<ItemStack> sticks() { return sticks.getItems().stream().filter(s -> !s.isEmpty()).toList(); }

        @Override public boolean open(net.minecraft.server.level.ServerPlayer player) { return Fabricator.this.open(player); }
    }
}
