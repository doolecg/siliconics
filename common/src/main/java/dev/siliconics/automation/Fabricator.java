package dev.siliconics.automation;

import dev.siliconics.Keys;
import dev.siliconics.Siliconics;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.block.Upgrades;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.craft.Ingredient;
import dev.siliconics.core.craft.Job;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ContainerHelper;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.MenuProvider;
import dev.siliconics.mc.SimpleContainer;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.network.CraftRunner;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.network.Networks;
import dev.siliconics.platform.Platform;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/**
 * Crafts for the jobs of its network, one batch at a time, from the recipes on the drives. The job keeps the items, so there is
 * never anything in the block but what players put there: speed modules, and a stick for an order of its own.
 */
public final class Fabricator extends MachineEntity implements MenuProvider, Audible {
    /** Sticks that a fabricator held before memory readers. */
    private static final int OLD_STICKS = 9;
    /** Ticks without work before the arm goes home, so that it does not jump at every pause between two crafts. */
    private static final int REST = 20;
    /** Ticks between two tries to put old sticks away, and the least between two looks sent to clients. */
    private static final int RETRY_STICKS = 600, LOOK_EVERY = 10;

    private final Upgrades modules = new Upgrades(false, this::markDirty);
    private final SimpleContainer stick = new SimpleContainer(1) {
        @Override public int getInventoryStackLimit() { return 1; }
        @Override public boolean isItemValidForSlot(int slot, ItemStack stack) { return isOwn(stack); }
        @Override public void markDirty() { super.markDirty(); Fabricator.this.markDirty(); }
    };
    private final NonNullList<ItemStack> old = NonNullList.withSize(OLD_STICKS, ItemStack.EMPTY);
    private long amount = 1;
    private final Device device = new Device();

    /** What it makes now, or made until a moment ago. */
    private @Nullable Job job;
    private Job.@Nullable Batch batch;
    private long lastWork = Long.MIN_VALUE / 2, lastLook;

    /** For clients: what grows on the bed, how long one takes, and when that began. */
    private ItemStack making = ItemStack.EMPTY;
    private int pace;
    private long since;

    /** For the game, which makes one this way when it reads a chunk. */
    public Fabricator() { this(BlockPos.ORIGIN, null); }
    public Fabricator(BlockPos pos, @Nullable IBlockState state) { super(Automation.FABRICATOR.entity().get(), pos, state); }

    @Override public void hum(Audible.Voices out) { if (getBlockState().getValue(MachineBlock.LIT)) out.add(Sounds.FABRICATOR_LOOP, Sounds.AS_MADE); }

    /** Whether this is a stick for the slot in a fabricator: one with a crafting recipe. */
    static boolean isOwn(ItemStack stack) {
        Recipe r = RecipeStick.read(stack);
        return r != null && r.fabricated();
    }

    @Override public Upgrades upgrades() { return modules; }
    public SimpleContainer stick() { return stick; }
    /** How much the next order from its own stick makes. */
    public long amount() { return amount; }
    public void amount(long amount) { this.amount = amount; markDirty(); }
    /** The recipe on its own stick, or null. */
    public @Nullable Recipe own() {
        Recipe r = RecipeStick.read(stick.getStackInSlot(0));
        return r == null ? null : withContainers(r);
    }
    /** Puts back a stick as fabricators held them before memory readers. */
    public void oldStick(int slot, ItemStack stack) { old.set(slot, stack); markDirty(); CraftRunner.changed(device.network()); device.wake(1); }
    /** How many of the sticks from before memory readers still wait for room on the drives. */
    int oldSticks() { return (int) old.stream().filter(s -> !s.isEmpty()).count(); }

    @Nullable Job job() { return job; }
    Job.@Nullable Batch batch() { return batch; }
    int ticks() { return modules.ticks(Networks.FABRICATOR_TICKS.get()); }

    public ItemStack making() { return making; }
    /** Client side: from 0 to 1, how far the thing on the bed has grown. */
    public float grown(float partialTicks) {
        if (world == null || making.isEmpty()) return 0;
        // Faster than this it would only flicker.
        int one = Math.max(LOOK_EVERY, pace);
        return (Math.floorMod(world.getTotalWorldTime() - since, one) + partialTicks) / one;
    }

    private float reach, reachedAt;
    /** Client side: from 0 to 1, how far the arm has left its place at the back. It takes half a second either way. */
    public float reach(float time, boolean working) {
        float passed = time - reachedAt;
        reachedAt = time;
        reach = Math.clamp(reach + (passed > 0 && passed < 20 ? working ? passed / 10 : -passed / 10 : working ? 1 : -1), 0, 1);
        return reach;
    }

    @Override public NetDevice device() { return device; }

    @Override protected void saveLook(ValueOutput out) {
        if (making.isEmpty()) return;
        out.store("making", GameCodecs.STACK, making);
        out.putInt("pace", pace);
        out.putLong("since", since);
    }
    @Override protected void loadLook(ValueInput in) {
        making = in.read("making", GameCodecs.STACK).orElse(ItemStack.EMPTY);
        pace = in.getIntOr("pace", 0);
        since = in.getLongOr("since", 0);
    }

    @Override protected void save(ValueOutput out) {
        ContainerHelper.saveAllItems(out.tag(), old, true, out.registries());
        ContainerHelper.saveAllItems(out.child("stick").tag(), stick.getItems(), true, out.child("stick").registries());
        out.putLong("amount", amount);
    }
    @Override protected void load(ValueInput in) {
        old.clear();
        ContainerHelper.loadAllItems(in.tag(), old, in.registries());
        stick.getItems().clear();
        in.child("stick").ifPresent(i -> ContainerHelper.loadAllItems(i.tag(), stick.getItems(), i.registries()));
        amount = in.getLongOr("amount", 1);
    }
    @Override protected void broken(WorldServer level, BlockPos pos) {
        Containers.dropContents(level, pos, stick);
        Containers.dropContents(level, pos, old);
    }

    @Override public Component title() { return device.name(); }
    @Override public Container createMenu(int id, InventoryPlayer inventory, EntityPlayer player) { return new FabricatorMenu(id, inventory, this); }

    /** Installs the recipes of the sticks from before memory readers and puts the sticks into storage. What finds no room stays. */
    private void putAway(Network n) {
        boolean changed = false;
        for (int i = 0; i < old.size(); i++) {
            ItemStack stack = old.get(i);
            if (stack.isEmpty() || isOwn(stack) && !RecipeFiles.install(n, Levels.registryAccess(world), stack)) continue;
            ResKey key = Keys.in(Levels.registryAccess(world)).of(stack);
            if (key == null || n.insert(null, 0, key, stack.getCount(), true) < stack.getCount()) continue;
            old.set(i, ItemStack.EMPTY);
            changed = true;
        }
        if (!changed) return;
        markDirty();
        CraftRunner.changed(n);
    }

    /**
     * The recipe with every container it empties among what it gives back, so that a stick written without them cannot eat
     * buckets. What the stick already lists is not added twice.
     */
    private Recipe withContainers(Recipe r) {
        Keys keys = Keys.in(Levels.registryAccess(world));
        Map<ResKey, Long> emptied = new LinkedHashMap<>();
        for (Ingredient in : r.inputs()) {
            var item = Keys.item(in.options().getFirst());
            ItemStack left = item == null ? ItemStack.EMPTY : Platform.GET.remainder(item.stack(1));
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

    private final class Device extends NetDevice implements CraftRunner.Maker, CraftRunner.Bench {
        Device() { super(Fabricator.this, 0); }

        @Override public String kind() { return "block." + Siliconics.ID + ".fabricator"; }
        @Override public int ticks() { return Fabricator.this.ticks(); }

        @Override public List<Recipe> recipes() {
            List<Recipe> out = new ArrayList<>();
            for (ItemStack stack : old) if (isOwn(stack)) out.add(withContainers(RecipeStick.read(stack)));
            Network n = network();
            // One speaks for all of them, so that a hall full of fabricators does not list every recipe once for each.
            if (n == null || n.all(Device.class).getFirst() != this) return out;
            for (RecipeFiles.File f : RecipeFiles.of(n)) if (f.recipe().fabricated()) out.add(withContainers(f.recipe()));
            return out;
        }

        @Override public List<ItemStack> sticks() { return old.stream().filter(s -> !s.isEmpty()).toList(); }

        @Override public void making(Job now, Job.Batch made) {
            job = now;
            batch = made;
            lastWork = networks().now();
            if (MachineBlock.lit(Fabricator.this, true)) wake(REST);
            ResAmount result = made.recipe().result();
            ItemStack shown = Keys.in(Levels.registryAccess(level())).shown(result.key());
            if (Stacks.isSameItemSameComponents(shown, making) && pace == ticks() || lastWork - lastLook < LOOK_EVERY && lastWork >= lastLook) return;
            making = shown;
            pace = ticks();
            since = level().getTotalWorldTime();
            lastLook = lastWork;
            sync();
        }

        @Override public void joined(Network network) {
            if (getBlockState().getValue(MachineBlock.LIT)) wake(REST);
            if (oldSticks() > 0) wake(REST);
        }

        @Override public int work(Network network, long now) {
            if (oldSticks() > 0) putAway(network);
            if (now - lastWork < REST && now >= lastWork) return REST;
            if (job != null || getBlockState().getValue(MachineBlock.LIT)) {
                job = null;
                batch = null;
                making = ItemStack.EMPTY;
                MachineBlock.lit(Fabricator.this, false);
                sync();
            }
            return oldSticks() > 0 ? RETRY_STICKS : SLEEP;
        }

        @Override public boolean open(EntityPlayerMP player) { return Fabricator.this.open(player); }
    }
}
