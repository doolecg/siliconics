package dev.siliconics.forge.compat.gregtech;

import com.gregtechceu.gtceu.api.gui.factory.MachineUIFactory;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.machine.property.GTMachineModelProperties;
import com.gregtechceu.gtceu.client.model.machine.MachineRenderState;
import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.net.Run;
import dev.siliconics.core.security.Right;
import dev.siliconics.core.storage.StorageIndex;
import dev.siliconics.mc.DataComponentPatch;
import dev.siliconics.mc.Lookups;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.network.GraphCodecs;
import dev.siliconics.network.Mount;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.network.Networks;
import dev.siliconics.network.Warning;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

/**
 * What a stocking bus or hatch shows its multiblock: up to sixteen kinds of thing, as they lie in storage. Nothing leaves
 * storage until a recipe starts. The amounts follow the changes that storage reports, so an idle network costs nothing.
 */
final class Stock extends NetDevice {
    static final int SLOTS = 16;
    /** Ticks between two times the multiblock is told of new amounts, and between two looks for changes that storage does not report, such as rights. */
    private static final int GAP = 10, LOOK = 100;

    enum State { OK, NO_STORAGE, NO_RIGHT }

    /** The bus or hatch itself. */
    interface Part {
        Stock stock();
        /** Whether recipes look at this part without the other parts. */
        boolean apart();
        /** The amounts changed. */
        void stocked();
    }

    private final MultiblockPartMachine machine;
    private final Part part;
    private final String kind;
    final boolean fluids;
    private final @Nullable ResKey[] wanted = new ResKey[SLOTS];
    /** What the multiblock may take of each, and the same as stacks. */
    private final long[] has = new long[SLOTS];
    private final ItemStack[] items = new ItemStack[SLOTS];
    private final FluidStack[] tanks = new FluidStack[SLOTS];
    private long keep;
    private State state = State.NO_STORAGE;

    private @Nullable Network watched;
    private List<Mount> stores = List.of();
    private final Consumer<StorageIndex.Changes> watcher = this::changed;
    private long told = Long.MIN_VALUE / 2;
    /** A store had less to give than it holds, so the multiblock has to be told to try again. */
    private boolean again;

    <M extends MultiblockPartMachine & Part> Stock(M machine, String kind, boolean fluids) {
        super(machine.getHolder().getSelf(), 0);
        this.machine = machine;
        this.part = machine;
        this.kind = kind;
        this.fluids = fluids;
        Arrays.fill(items, ItemStack.EMPTY);
        Arrays.fill(tanks, FluidStack.EMPTY);
    }

    // ------------------------------------------------------------------ settings
    @Nullable ResKey wanted(int slot) { return wanted[slot]; }
    long keep() { return keep; }
    State state() { return state; }
    long has(int slot) { return has[slot]; }
    /** For a client, which is told these by the open window. */
    void show(int slot, long amount) { has[slot] = amount; }

    /** Sets or clears one of the kinds. A kind that is there already is not taken twice. */
    void want(int slot, @Nullable ResKey key) {
        if (key != null && (key.kind() == ResKey.Kind.FLUID) != fluids || java.util.Objects.equals(key, wanted[slot])) return;
        if (key != null && Arrays.asList(wanted).contains(key)) return;
        wanted[slot] = key;
        set();
    }
    void keep(long amount) {
        keep = Math.max(0, amount);
        set();
    }
    private void set() {
        if (!(machine.getLevel() instanceof ServerLevel)) return;
        machine.markDirty();
        look();
        // At once, as a busy network may make them wait for their turn, and until then they show what is now shown here.
        others().forEach(Stock::look);
    }

    /** It now counts together with other parts of its multiblock, or no longer does. */
    void regroup() {
        look();
        for (IMultiController c : machine.getControllers()) for (IMultiPart p : c.getParts()) if (p instanceof Part q) q.stock().wake(1);
    }

    // ------------------------------------------------------------------ what the multiblock sees
    ItemStack item(int slot) { return items[slot]; }
    FluidStack fluid(int slot) { return tanks[slot]; }

    /** Other stocking parts whose things are counted together with these. */
    private List<Stock> others() {
        List<Stock> out = new ArrayList<>();
        if (part.apart()) return out;
        for (IMultiController c : machine.getControllers()) {
            for (IMultiPart p : c.getParts()) if (p != machine && p instanceof Part q && q.stock().fluids == fluids && !q.apart()) out.add(q.stock());
        }
        return out;
    }
    /** Two parts of one multiblock with the same thing would count it twice, and a recipe would start with half of its inputs. The first of them shows it. */
    private boolean shownElsewhere(ResKey key, List<Stock> others) {
        for (Stock s : others) if (s.network() == network() && s.pos().compareTo(pos()) < 0 && Arrays.asList(s.wanted).contains(key)) return true;
        return false;
    }

    /** Brings the amounts up to date, and tells the multiblock if they changed. */
    void look() {
        Network n = network();
        boolean may = n != null && networks().ownerAllows(this, Right.TAKE);
        stores = may ? n.within(this) : List.of();
        state = n != null && !may ? State.NO_RIGHT : stores.isEmpty() ? State.NO_STORAGE : State.OK;
        List<Stock> others = others();
        boolean changed = again;
        again = false;
        for (int i = 0; i < SLOTS; i++) {
            ResKey key = wanted[i];
            long now = key == null || stores.isEmpty() || shownElsewhere(key, others) ? 0 : Math.max(0, n.count(stores, key) - keep);
            changed |= has(i, key, now);
        }
        if (n != null) told = n.now();
        lamp(state == State.OK);
        if (changed) part.stocked();
    }
    private boolean has(int slot, @Nullable ResKey key, long now) {
        ResKey shown = fluids ? Keys.in(registries()).of(tanks[slot].getFluid(), DataComponentPatch.ofTag(tanks[slot].getTag())) : Keys.in(registries()).of(items[slot]);
        if (now == has[slot] && (now == 0 || key != null && key.equals(shown))) return false;
        has[slot] = now;
        if (fluids) tanks[slot] = now <= 0 ? FluidStack.EMPTY : tank(key, now);
        else items[slot] = now <= 0 ? ItemStack.EMPTY : Keys.in(registries()).stack(key, clamp(now));
        return true;
    }
    net.minecraft.core.RegistryAccess registries() { return Lookups.of(machine.getLevel()); }
    private static int clamp(long n) { return (int) Math.min(Integer.MAX_VALUE, n); }
    /** The fluid of a key, or an empty stack if its mod has gone. */
    FluidStack tank(@Nullable ResKey key, long amount) {
        Fluid fluid = key == null ? null : Keys.fluid(key);
        DataComponentPatch patch = fluid == null ? null : Keys.in(registries()).patch(key);
        return patch == null ? FluidStack.EMPTY : new FluidStack(fluid, clamp(amount), patch.tag());
    }

    /** Takes from storage for a recipe. With {@code commit} false it says how much there is to take. */
    int take(int slot, int amount, boolean commit) {
        Network n = network();
        ResKey key = wanted[slot];
        if (n == null || n != watched || key == null || has[slot] <= 0 || amount <= 0) return 0;
        // What it shows can be old: the multiblock was just put together, and another part has the same kind. If both gave
        // it, a recipe would start with half of its inputs.
        if (shownElsewhere(key, others())) {
            wake(1);
            return 0;
        }
        long can = Math.min(amount, Math.min(has[slot], n.count(stores, key) - keep));
        if (can <= 0) return 0;
        long got = n.takeAtOnce(this, stores, key, can, commit);
        if (commit) {
            has(slot, key, has[slot] - got);
            wake(GAP);
        } else if (got < can) {
            again = true;
            wake(GAP);
        }
        return (int) got;
    }

    // ------------------------------------------------------------------ the network
    private void changed(StorageIndex.Changes changes) {
        for (ResKey key : wanted) if (key != null && changes.counts().containsKey(key)) {
            wake((int) Math.max(1, told + GAP - networks().now()));
            return;
        }
    }
    @Override public void joined(Network network) {
        if (watched != network) {
            quit();
            watched = network;
            network.watch(watcher);
        }
        wake(1);
    }
    /** The part leaves the world or its chunk is unloaded. */
    void quit() {
        if (watched != null) watched.unwatch(watcher);
        watched = null;
        stores = List.of();
    }
    @Override public int work(Network network, long now) {
        look();
        for (ResKey key : wanted) if (key != null) return LOOK;
        return SLEEP;
    }
    /** What it takes goes into the recipe, which the controller saves. */
    @Override public BlockPos touches() { return machine.getControllers().isEmpty() ? pos() : machine.getControllers().first().self().getPos(); }

    private void lamp(boolean on) {
        MachineRenderState look = machine.getRenderState();
        if (look.getValue(GTMachineModelProperties.IS_ACTIVE) != on) machine.setRenderState(look.setValue(GTMachineModelProperties.IS_ACTIVE, on));
    }
    /** The front was turned away from the cable. */
    void turned() {
        if (id() == 0 || !(machine.getLevel() instanceof ServerLevel level)) return;
        for (Run r : List.copyOf(networks().graph().runsOf(id()))) if (r.a().device() == id() || r.b().device() == id()) networks().cut(r.id(), level, pos(), true);
    }
    /** The block was broken. */
    void broken() {
        if (!(machine.getLevel() instanceof ServerLevel)) return;
        quit();
        networks().leaving(List.of(this));
        networks().remove(this);
    }

    @Override public String kind() { return "block.siliconics." + kind; }
    @Override public List<Warning> warnings() {
        return state == State.NO_RIGHT ? List.of(new Warning(true, Text.of("plate.why.no_right"))) : super.warnings();
    }
    boolean allows(ServerPlayer player, Right right) { return id() == 0 || networks().allows(player, id(), right); }
    /** Whether a player may see the window. Tells them if not. */
    boolean mayOpen(net.minecraft.world.entity.player.Player player) {
        if (!(player instanceof ServerPlayer p) || allows(p, Right.VIEW)) return true;
        p.displayClientMessage(Component.translatable("siliconics.refused.view"), true);
        return false;
    }
    @Override public boolean open(ServerPlayer player) {
        if (mayOpen(player)) MachineUIFactory.INSTANCE.openUI(machine, player);
        return true;
    }

    // ------------------------------------------------------------------ saving
    private static final com.mojang.serialization.Codec<List<ResAmount>> KINDS = GraphCodecs.AMOUNT.listOf();

    /** Written under a name of its own, beside what GregTech saves of the machine. */
    void save(CompoundTag machine) {
        CompoundTag tag = new CompoundTag();
        ValueOutput out = ValueOutput.of(tag, registries());
        save(out);
        List<ResAmount> kinds = new ArrayList<>();
        // The number is the slot.
        for (int i = 0; i < SLOTS; i++) if (wanted[i] != null) kinds.add(new ResAmount(wanted[i], i));
        if (!kinds.isEmpty()) out.store("kinds", KINDS, kinds);
        if (keep > 0) out.putLong("keep", keep);
        machine.put("stock", tag);
    }
    void load(CompoundTag machine) {
        ValueInput in = ValueInput.of(machine.getCompound("stock"), registries());
        load(in);
        Arrays.fill(wanted, null);
        for (ResAmount a : in.read("kinds", KINDS).orElse(List.of())) if (a.amount() >= 0 && a.amount() < SLOTS) wanted[(int) a.amount()] = a.key();
        keep = in.getLongOr("keep", 0);
        // A command can change it where it stands. One without a kind sleeps until it is told.
        if (id() != 0 && this.machine.getLevel() instanceof ServerLevel) wake(1);
    }
}
