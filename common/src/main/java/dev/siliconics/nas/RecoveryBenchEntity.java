package dev.siliconics.nas;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.Upgrades;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.computer.DriveItem;
import dev.siliconics.computer.Hardware;
import dev.siliconics.core.storage.Drive;
import dev.siliconics.core.storage.Vault;
import dev.siliconics.core.storage.Wreck;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Networks;
import dev.siliconics.network.PowerGrid;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/** Repairs failed drives and broken parts for materials. It starts by itself when all it needs is there. */
public final class RecoveryBenchEntity extends MachineEntity implements Container, MenuProvider, Faces.Energy {
    public static final int INPUT = 0, MATERIALS = 3, OUTPUT = 4, SLOTS = 5;

    /** What the bench is doing, or why it is not working. */
    public enum Idle { EMPTY, WORKING, NO_NEED, MATERIALS, BLOCKED, NO_POWER }

    private final NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
    private final Buffer energy = new Buffer(2_000, this::setChanged);
    private final Upgrades modules = new Upgrades(true, this::setChanged);
    private int progress, needed;
    private Idle idle = Idle.EMPTY;

    /** The power socket of the bench. It has no data port. */
    private final NetDevice device = new NetDevice(this, 0) {
        private double carry;

        @Override public String kind() { return "block.siliconics.recovery_bench"; }
        @Override public int ports() { return 0; }
        @Override public int powerPorts() { return POWER_SOCKETS; }
        /** Stops asking a little before the buffer is full, because the power grid plans only twice a second. */
        @Override public double wants() {
            long most = Math.min((long) Math.ceil(NasFeature.BENCH_INTAKE.get() * modules.draw()), energy.capacity() / 11);
            return energy.capacity() - energy.stored() < most * 11 ? 0 : most * PowerGrid.WATTS_PER_FE.get();
        }
        @Override public void powered(double watts) {
            carry += watts / PowerGrid.WATTS_PER_FE.get();
            long whole = (long) carry;
            carry -= whole;
            energy.insert(whole, true);
        }
    };

    public RecoveryBenchEntity(BlockPos pos, BlockState state) { super(NasFeature.BENCH.entity().get(), pos, state); }

    public Idle idle() { return idle; }
    /** 0 to 1. */
    public double progress() { return needed <= 0 ? 0 : (double) progress / needed; }
    @Override protected NetDevice device() { return device; }
    @Override public Upgrades upgrades() { return modules; }
    @Override public @Nullable EnergyPort energyAt(@Nullable Direction side) { return energy.intake(); }

    public @Nullable RecoveryRecipe recipe(ServerLevel level) {
        if (items.get(INPUT).isEmpty()) return null;
        return level.recipeAccess().getRecipeFor(NasFeature.RECOVERY.get(), new SingleRecipeInput(items.get(INPUT)), level).map(RecipeHolder::value).orElse(null);
    }

    private static @Nullable Drive drive(ServerLevel level, ItemStack stack) {
        UUID id = DriveItem.id(stack);
        return id == null ? null : Networks.of(level.getServer()).storage().vault().drive(id);
    }

    /** A drive needs the bench if it has failed, or if something lost with it can still be saved. */
    private static boolean worthRepairing(ServerLevel level, Drive d) {
        // A drive that is mounted somewhere means this stack is a copy of it.
        if (d.host() != null) return false;
        if (d.state() == Drive.State.FAILED) return true;
        Wreck w = d.wreck() == null ? null : Networks.of(level.getServer()).storage().vault().wreck(d.wreck());
        return w != null && !w.salvageOffer().isEmpty();
    }

    /** Takes the materials, or with {@code commit} false only says whether they are all there. */
    private boolean use(RecoveryRecipe recipe, boolean commit) {
        int[] left = new int[MATERIALS];
        for (int i = 0; i < MATERIALS; i++) left[i] = items.get(1 + i).getCount();
        for (RecoveryRecipe.Material m : recipe.materials()) {
            int want = m.count();
            for (int i = 0; i < MATERIALS && want > 0; i++) {
                if (!m.item().test(items.get(1 + i))) continue;
                int n = Math.min(want, left[i]);
                left[i] -= n;
                want -= n;
            }
            if (want > 0) return false;
        }
        if (commit) for (int i = 0; i < MATERIALS; i++) items.get(1 + i).shrink(items.get(1 + i).getCount() - left[i]);
        return true;
    }

    private Idle check(ServerLevel level, @Nullable RecoveryRecipe recipe) {
        if (items.get(INPUT).isEmpty()) return Idle.EMPTY;
        if (recipe == null) return Idle.NO_NEED;
        if (recipe.repairs()) {
            Drive d = drive(level, items.get(INPUT));
            if (d == null || !worthRepairing(level, d)) return Idle.NO_NEED;
        }
        if (!items.get(OUTPUT).isEmpty()) return Idle.BLOCKED;
        if (!use(recipe, false)) return Idle.MATERIALS;
        return modules.affords(energy) < NasFeature.BENCH_FE.get() ? Idle.NO_POWER : Idle.WORKING;
    }

    @Override public void serverTick(ServerLevel level) {
        if (items.get(INPUT).isEmpty()) {
            idle = Idle.EMPTY;
            progress = 0;
            MachineBlock.lit(this, false);
            return;
        }
        RecoveryRecipe recipe = recipe(level);
        idle = check(level, recipe);
        MachineBlock.lit(this, idle == Idle.WORKING);
        if (idle != Idle.WORKING) {
            // A power cut keeps the work done so far; anything else starts it again.
            if (idle != Idle.NO_POWER) progress = 0;
            return;
        }
        needed = recipe.ticks();
        int fe = NasFeature.BENCH_FE.get();
        for (int i = modules.steps(level.getGameTime()); i > 0 && progress < needed && modules.affords(energy) >= fe; i--) {
            modules.pay(energy, fe);
            progress++;
        }
        if (progress >= needed) finish(level, recipe);
        setChanged();
    }

    private void finish(ServerLevel level, RecoveryRecipe recipe) {
        progress = 0;
        use(recipe, true);
        ItemStack in = items.get(INPUT);
        ItemStack out = recipe.repairs() ? repair(level, in) : recipe.pick(level.getRandom());
        in.shrink(1);
        items.set(OUTPUT, out);
    }

    private ItemStack repair(ServerLevel level, ItemStack in) {
        Vault vault = Networks.of(level.getServer()).storage().vault();
        Drive d = drive(level, in);
        d.repair();
        Wreck w = d.wreck() == null ? null : vault.wreck(d.wreck());
        // What the bench saves goes straight back onto the drive, so it is never on the floor.
        if (w != null) w.salvageOffer().forEach((key, n) -> {
            long fits = d.insert(key, w.collect(key, n, false), false);
            d.insert(key, w.collect(key, fits, true), true);
        });
        Networks.of(level.getServer()).storage().setDirty();
        ItemStack out = in.copyWithCount(1);
        out.set(Hardware.DRIVE_LABEL.get(), DriveItem.Label.of(Networks.of(level.getServer()).storage().vault(), level.registryAccess(), d.id(), d));
        return out;
    }

    @Override protected void save(ValueOutput out) { ContainerHelper.saveAllItems(out, items, true); energy.save(out); out.putInt("progress", progress); }
    @Override protected void load(ValueInput in) { items.clear(); ContainerHelper.loadAllItems(in, items); energy.load(in); progress = in.getIntOr("progress", 0); }
    @Override protected void broken(ServerLevel level, BlockPos pos) { Containers.dropContents(level, pos, (Container) this); }

    @Override public int getContainerSize() { return SLOTS; }
    @Override public boolean isEmpty() { return items.stream().allMatch(ItemStack::isEmpty); }
    @Override public ItemStack getItem(int slot) { return items.get(slot); }
    @Override public ItemStack removeItem(int slot, int count) {
        ItemStack out = ContainerHelper.removeItem(items, slot, count);
        if (!out.isEmpty()) setChanged();
        return out;
    }
    @Override public ItemStack removeItemNoUpdate(int slot) { return ContainerHelper.takeItem(items, slot); }
    @Override public void setItem(int slot, ItemStack stack) {
        // Another item starts the work again.
        if (slot == INPUT && !ItemStack.isSameItemSameComponents(stack, items.get(INPUT))) progress = 0;
        items.set(slot, stack);
        setChanged();
    }
    @Override public boolean stillValid(Player player) { return Container.stillValidBlockEntity(this, player); }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return slot != OUTPUT; }
    @Override public void clearContent() { items.clear(); setChanged(); }

    @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new RecoveryMenu(id, inventory, this); }
}
