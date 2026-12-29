package dev.siliconics.nas;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.block.Slots;
import dev.siliconics.block.Ticks;
import dev.siliconics.block.Upgrades;
import dev.siliconics.computer.DriveItem;
import dev.siliconics.computer.Hardware;
import dev.siliconics.core.storage.Drive;
import dev.siliconics.core.storage.Vault;
import dev.siliconics.core.storage.Wreck;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ContainerHelper;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.MenuProvider;
import dev.siliconics.mc.RecipeHolder;
import dev.siliconics.mc.SingleRecipeInput;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.States;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Networks;
import dev.siliconics.network.PowerGrid;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import java.util.UUID;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** Repairs failed drives and broken parts for materials. It starts by itself when all it needs is there. */
public final class RecoveryBenchEntity extends MachineEntity implements Ticks, Slots, MenuProvider, Faces.Energy, Audible {
    public static final int INPUT = 0, MATERIALS = 3, OUTPUT = 4, SLOTS = 5;

    /** What the bench is doing, or why it is not working. */
    public enum Idle { EMPTY, WORKING, NO_NEED, MATERIALS, BLOCKED, NO_POWER }

    private final NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
    private final Buffer energy = new Buffer(2_000, this::markDirty);
    private final Upgrades modules = new Upgrades(true, this::markDirty);
    private int progress, needed;
    private Idle idle = Idle.EMPTY;

    /** The power socket of the bench. It has no data port. */
    private final NetDevice device = new NetDevice(this, 0) {

        @Override public String kind() { return "block.siliconics.recovery_bench"; }
        @Override public int ports() { return 0; }
        @Override public int powerPorts() { return POWER_SOCKETS; }
        /** Stops asking a little before the buffer is full, because the power grid plans only twice a second. */
        @Override public double wants() {
            long most = Math.min((long) Math.ceil(NasFeature.BENCH_INTAKE.get() * modules.draw()), energy.capacity() / 11);
            return energy.capacity() - energy.stored() < most * 11 ? 0 : most * PowerGrid.WATTS_PER_FE.get();
        }
        @Override public void powered(double watts) {
            energy.insert(wholeFe(watts), true);
        }
    };

    /** For the game, which makes one this way when it reads a chunk. */
    public RecoveryBenchEntity() { this(BlockPos.ORIGIN, null); }
    public RecoveryBenchEntity(BlockPos pos, @Nullable IBlockState state) { super(NasFeature.BENCH.entity().get(), pos, state); }

    @Override public void hum(Audible.Voices out) { if (getBlockState().getValue(MachineBlock.LIT)) out.add(Sounds.BENCH_LOOP, Sounds.AS_MADE); }

    public Idle idle() { return idle; }
    /** 0 to 1. */
    public double progress() { return needed <= 0 ? 0 : (double) progress / needed; }
    @Override protected NetDevice device() { return device; }
    @Override public Upgrades upgrades() { return modules; }
    @Override public @Nullable EnergyPort energyAt(@Nullable EnumFacing side) { return energy.intake(); }

    public @Nullable RecoveryRecipe recipe(WorldServer level) {
        if (items.get(INPUT).isEmpty()) return null;
        return Levels.getRecipeManager(level).getRecipeFor(NasFeature.RECOVERY.get(), new SingleRecipeInput(items.get(INPUT)), level).map(RecipeHolder::value).orElse(null);
    }

    private static @Nullable Drive drive(WorldServer level, ItemStack stack) {
        UUID id = DriveItem.id(stack);
        return id == null ? null : Networks.of(level.getMinecraftServer()).storage().vault().drive(id);
    }

    /** A drive needs the bench if it has failed, or if something lost with it can still be saved. */
    private static boolean worthRepairing(WorldServer level, Drive d) {
        // A drive that is mounted somewhere means this stack is a copy of it.
        if (d.host() != null) return false;
        if (d.state() == Drive.State.FAILED) return true;
        Wreck w = d.wreck() == null ? null : Networks.of(level.getMinecraftServer()).storage().vault().wreck(d.wreck());
        return w != null && !w.salvageOffer().isEmpty();
    }

    /** Takes the materials, or with {@code commit} false only says whether they are all there. */
    private boolean use(RecoveryRecipe recipe, boolean commit) {
        int[] left = new int[MATERIALS];
        for (int i = 0; i < MATERIALS; i++) left[i] = items.get(1 + i).getCount();
        for (RecoveryRecipe.Material m : recipe.materials()) {
            int want = m.count();
            for (int i = 0; i < MATERIALS && want > 0; i++) {
                if (!m.item().apply(items.get(1 + i))) continue;
                int n = Math.min(want, left[i]);
                left[i] -= n;
                want -= n;
            }
            if (want > 0) return false;
        }
        if (commit) for (int i = 0; i < MATERIALS; i++) items.get(1 + i).shrink(items.get(1 + i).getCount() - left[i]);
        return true;
    }

    private Idle check(WorldServer level, @Nullable RecoveryRecipe recipe) {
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

    @Override public void serverTick(WorldServer level) {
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
        for (int i = modules.steps(level.getTotalWorldTime()); i > 0 && progress < needed && modules.affords(energy) >= fe; i--) {
            modules.pay(energy, fe);
            progress++;
        }
        if (progress >= needed) finish(level, recipe);
        markDirty();
    }

    private void finish(WorldServer level, RecoveryRecipe recipe) {
        progress = 0;
        use(recipe, true);
        ItemStack in = items.get(INPUT);
        ItemStack out = recipe.repairs() ? repair(level, in) : recipe.pick(level.rand);
        in.shrink(1);
        items.set(OUTPUT, out);
    }

    private ItemStack repair(WorldServer level, ItemStack in) {
        Vault vault = Networks.of(level.getMinecraftServer()).storage().vault();
        Drive d = drive(level, in);
        d.repair();
        Wreck w = d.wreck() == null ? null : vault.wreck(d.wreck());
        // What the bench saves goes straight back onto the drive, so it is never on the floor.
        if (w != null) w.salvageOffer().forEach((key, n) -> {
            long fits = d.insert(key, w.collect(key, n, false), false);
            d.insert(key, w.collect(key, fits, true), true);
        });
        Networks.of(level.getMinecraftServer()).storage().setDirty();
        ItemStack out = Stacks.copyWithCount(in, 1);
        Stacks.set(out, Hardware.DRIVE_LABEL.get(), DriveItem.Label.of(Networks.of(level.getMinecraftServer()).storage().vault(), Levels.registryAccess(level), d.id(), d));
        return out;
    }

    @Override protected void save(ValueOutput out) { ContainerHelper.saveAllItems(out.tag(), items, true, out.registries()); energy.save(out); out.putInt("progress", progress); }
    @Override protected void load(ValueInput in) { items.clear(); ContainerHelper.loadAllItems(in.tag(), items, in.registries()); energy.load(in); progress = in.getIntOr("progress", 0); }
    @Override protected void broken(WorldServer level, BlockPos pos) { Containers.dropContents(level, pos, (IInventory) this); }

    @Override public void setInventorySlotContents(int slot, ItemStack stack) {
        // Another item starts the work again.
        if (slot == INPUT && !Stacks.isSameItemSameComponents(stack, items.get(INPUT))) progress = 0;
        items.set(slot, stack);
        markDirty();
    }
    @Override public NonNullList<ItemStack> slots() { return items; }
    @Override public boolean isUsableByPlayer(EntityPlayer player) { return Containers.stillValidBlockEntity(this, player); }
    @Override public boolean isItemValidForSlot(int slot, ItemStack stack) { return slot != OUTPUT; }

    @Override public Component title() { return States.getName(getBlockState().getBlock()); }
    @Override public Container createMenu(int id, InventoryPlayer inventory, EntityPlayer player) { return new RecoveryMenu(id, inventory, this); }
}
