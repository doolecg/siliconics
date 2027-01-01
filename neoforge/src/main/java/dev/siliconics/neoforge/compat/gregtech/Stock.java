package dev.siliconics.neoforge.compat.gregtech;

import com.gregtechceu.gtceu.api.gui.factory.MachineUIFactory;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.client.model.machine.MachineRenderState;
import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.automation.RecipeFiles;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.net.Run;
import dev.siliconics.core.security.Right;
import dev.siliconics.core.storage.StorageIndex;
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
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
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
    /** Whether the lamp on its front burns. The model of a part names it. */
    static final BooleanProperty ACTIVE = BooleanProperty.create("active");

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
    /** Whether it chooses the kinds itself, from what storage holds. */
    private boolean auto;
    /** With {@link #auto}: storage may hold a kind for a free place, or held more kinds at the last search than there were places. */
    private boolean search = true, more;
    /** How often it went through all of storage. */
    private int searches;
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
    boolean auto() { return auto; }
    int searches() { return searches; }
    State state() { return state; }
    long has(int slot) { return has[slot]; }
    /** For a client, which is told these by the open window. */
    void show(int slot, long amount) { has[slot] = amount; }
    void show(boolean auto) { this.auto = auto; }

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
    /** Switched off, it leaves the kinds as they are. */
    void auto(boolean on) {
        if (auto == on) return;
        auto = on;
        set();
    }
    private void set() {
        if (!(machine.getLevel() instanceof ServerLevel)) return;
        machine.markDirty();
        search = true;
        look();
        // At once, as a busy network may make them wait for their turn, and until then they show what is now shown here.
        for (Stock s : others()) {
            s.search = true;
            s.look();
        }
    }

    /** It now counts together with other parts of its multiblock, or no longer does. */
    void regroup() {
        search = true;
        look();
        for (IMultiController c : machine.getControllers()) for (IMultiPart p : c.getParts()) if (p instanceof Part q) q.stock().again();
    }
    /** Looks again in the next tick, and for new kinds as well. */
    void again() {
        search = true;
        wake(1);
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
    /** Two parts of one multiblock with the same thing would count it twice, and a recipe would start with half of its inputs. The first of them shows it, and one set by hand comes before one that can choose something else. */
    private boolean shownElsewhere(ResKey key, List<Stock> others) {
        for (Stock s : others) if (s.network() == network() && (s.auto == auto ? s.pos().compareTo(pos()) < 0 : auto) && Arrays.asList(s.wanted).contains(key)) return true;
        return false;
    }

    // ------------------------------------------------------------------ choosing by itself
    private boolean suits(ResKey key) { return key.kind() == (fluids ? ResKey.Kind.FLUID : ResKey.Kind.ITEM) && !RecipeFiles.is(key); }
    /** The kinds that this part and the others of its multiblock have a place for. */
    private Set<ResKey> taken(List<Stock> others) {
        Set<ResKey> out = new HashSet<>(Arrays.asList(wanted));
        for (Stock s : others) if (s.network() == network()) out.addAll(Arrays.asList(s.wanted));
        return out;
    }
    private boolean full() { return !Arrays.asList(wanted).contains(null); }

    /** Frees the places of kinds that are gone, and gives free places to the kinds there is most of. */
    private void choose(Network n, List<Stock> others) {
        boolean changed = false, left = false;
        for (int i = 0; i < SLOTS; i++) {
            ResKey key = wanted[i];
            if (key == null) continue;
            long there = n.count(stores, key);
            boolean elsewhere = shownElsewhere(key, others);
            if (there > keep && !elsewhere) continue;
            wanted[i] = null;
            changed = true;
            left |= there > 0 && !elsewhere;
        }
        // Another part may be set to keep less of it.
        if (left) for (Stock s : others) if (s.auto) s.again();
        // All of storage is only gone through when there is a place, and something to find for it.
        if (full()) more |= search;
        else if (search || changed && more) changed |= fill(n, others);
        search = false;
        if (changed) machine.markDirty();
    }
    private boolean fill(Network n, List<Stock> others) {
        Set<ResKey> taken = taken(others);
        int free = (int) Arrays.stream(wanted).filter(Objects::isNull).count();
        Comparator<ResAmount> order = Comparator.comparingLong(ResAmount::amount).thenComparing(ResAmount::key, Comparator.reverseOrder());
        PriorityQueue<ResAmount> most = new PriorityQueue<>(free + 1, order);
        more = false;
        searches++;
        n.index().each((key, all) -> {
            if (all <= keep || !suits(key) || taken.contains(key)) return;
            long there = n.count(stores, key);
            if (there <= keep) return;
            most.add(new ResAmount(key, there));
            if (most.size() <= free) return;
            most.poll();
            more = true;
        });
        List<ResAmount> found = new ArrayList<>(most);
        found.sort(order.reversed());
        int next = 0;
        for (ResAmount a : found) {
            while (wanted[next] != null) next++;
            wanted[next] = a.key();
        }
        return !found.isEmpty();
    }

    /** Brings the amounts up to date, and tells the multiblock if they changed. */
    void look() {
        Network n = network();
        boolean may = n != null && networks().ownerAllows(this, Right.TAKE);
        stores = may ? n.within(this) : List.of();
        state = n != null && !may ? State.NO_RIGHT : stores.isEmpty() ? State.NO_STORAGE : State.OK;
        search |= stores.isEmpty();
        List<Stock> others = others();
        // Without storage the places stay as they are, or they would all move whenever the power fails.
        if (auto && !stores.isEmpty()) choose(n, others);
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
        ResKey shown = fluids ? Keys.in(registries()).of(tanks[slot].getFluid(), tanks[slot].getComponentsPatch()) : Keys.in(registries()).of(items[slot]);
        if (now == has[slot] && (now == 0 || key != null && key.equals(shown))) return false;
        has[slot] = now;
        if (fluids) tanks[slot] = now <= 0 ? FluidStack.EMPTY : tank(key, now);
        else items[slot] = now <= 0 ? ItemStack.EMPTY : Keys.in(registries()).stack(key, clamp(now));
        return true;
    }
    net.minecraft.core.RegistryAccess registries() { return machine.getLevel().registryAccess(); }
    private static int clamp(long n) { return (int) Math.min(Integer.MAX_VALUE, n); }
    /** The fluid of a key, or an empty stack if its mod has gone. */
    FluidStack tank(@Nullable ResKey key, long amount) {
        Fluid fluid = key == null ? null : Keys.fluid(key);
        DataComponentPatch patch = fluid == null ? null : Keys.in(registries()).patch(key);
        return patch == null ? FluidStack.EMPTY : new FluidStack(fluid.builtInRegistryHolder(), clamp(amount), patch);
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
        if (auto && !search) {
            if (full()) more = true;
            else {
                Set<ResKey> taken = taken(others());
                search = changes.counts().entrySet().stream().anyMatch(e -> e.getValue() > keep && suits(e.getKey()) && !taken.contains(e.getKey()));
            }
        }
        boolean look = auto && search;
        for (ResKey key : wanted) look |= key != null && changes.counts().containsKey(key);
        if (look) wake((int) Math.max(1, told + GAP - networks().now()));
    }
    @Override public void joined(Network network) {
        if (watched != network) {
            quit();
            watched = network;
            network.watch(watcher);
            search = true;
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
        if (auto) return LOOK;
        for (ResKey key : wanted) if (key != null) return LOOK;
        return SLEEP;
    }
    /** What it takes goes into the recipe, which the controller saves. */
    @Override public BlockPos touches() { return machine.getControllers().isEmpty() ? pos() : machine.getControllers().first().self().getPos(); }

    private void lamp(boolean on) {
        MachineRenderState look = machine.getRenderState();
        if (look.getValue(ACTIVE) != on) machine.setRenderState(look.setValue(ACTIVE, on));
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
    void save(CompoundTag machine, HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        ValueOutput out = ValueOutput.of(tag, registries);
        save(out);
        List<ResAmount> kinds = new ArrayList<>();
        // The number is the slot.
        for (int i = 0; i < SLOTS; i++) if (wanted[i] != null) kinds.add(new ResAmount(wanted[i], i));
        if (!kinds.isEmpty()) out.store("kinds", KINDS, kinds);
        if (keep > 0) out.putLong("keep", keep);
        if (auto) out.putBoolean("auto", true);
        machine.put("stock", tag);
    }
    void load(CompoundTag machine, HolderLookup.Provider registries) {
        ValueInput in = ValueInput.of(machine.getCompound("stock"), registries);
        load(in);
        Arrays.fill(wanted, null);
        for (ResAmount a : in.read("kinds", KINDS).orElse(List.of())) if (a.amount() >= 0 && a.amount() < SLOTS) wanted[(int) a.amount()] = a.key();
        keep = in.getLongOr("keep", 0);
        auto = in.getBooleanOr("auto", false);
        search = true;
        // A command can change it where it stands. One without a kind sleeps until it is told.
        if (id() != 0 && this.machine.getLevel() instanceof ServerLevel) wake(1);
    }
}
