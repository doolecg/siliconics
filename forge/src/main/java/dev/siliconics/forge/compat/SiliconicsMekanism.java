package dev.siliconics.forge.compat;

import dev.siliconics.core.Maths;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.forge.Caps;
import dev.siliconics.forge.ChemicalMod;
import dev.siliconics.forge.ChemicalStore;
import dev.siliconics.platform.Faces;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import mekanism.api.Action;
import mekanism.api.MekanismAPI;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import mekanism.api.chemical.gas.Gas;
import mekanism.api.chemical.gas.GasStack;
import mekanism.api.chemical.gas.IGasHandler;
import mekanism.api.chemical.gas.attribute.GasAttributes;
import mekanism.api.chemical.infuse.IInfusionHandler;
import mekanism.api.chemical.infuse.InfuseType;
import mekanism.api.chemical.infuse.InfusionStack;
import mekanism.api.chemical.pigment.IPigmentHandler;
import mekanism.api.chemical.pigment.Pigment;
import mekanism.api.chemical.pigment.PigmentStack;
import mekanism.api.chemical.slurry.ISlurryHandler;
import mekanism.api.chemical.slurry.Slurry;
import mekanism.api.chemical.slurry.SlurryStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.registries.IForgeRegistry;
import org.jspecify.annotations.Nullable;

/**
 * Mekanism's chemicals. Nothing may touch this class unless Mekanism is loaded. It uses only the mod's public API. Before
 * Minecraft 1.21 Mekanism has four sorts of them, each with its own list, stacks and handlers. Our keys do not tell the sorts
 * apart, as they are one on newer versions, so a name that two sorts share stands for the first of them only.
 */
public final class SiliconicsMekanism implements ChemicalMod {
    /** One of the four sorts. */
    public static final class Sort<C extends Chemical<C>, S extends ChemicalStack<C>, H extends IChemicalHandler<C, S>> {
        public final Capability<H> handler;
        private final Supplier<IForgeRegistry<C>> registry;
        private final BiFunction<C, Long, S> make;
        /** Asked for late, as a stack cannot be made before the list it belongs to. */
        private final Supplier<S> empty;

        private Sort(Capability<H> handler, Supplier<IForgeRegistry<C>> registry, BiFunction<C, Long, S> make, Supplier<S> empty) {
            this.handler = handler;
            this.registry = registry;
            this.make = make;
            this.empty = empty;
        }

        private @Nullable C named(ResourceLocation id) {
            C found = registry.get().containsKey(id) ? registry.get().getValue(id) : null;
            // Each list has an entry for nothing at all.
            return found == null || found.isEmptyType() ? null : found;
        }
        /** This much of it, or nothing for another sort and for what our tanks may not hold. */
        private S stack(@Nullable ResKey key, long amount) {
            C found = key == null || amount <= 0 || sort(key) != this ? null : named(new ResourceLocation(key.id()));
            return found == null || radioactive(found) ? empty.get() : make.apply(found, amount);
        }
    }

    public static final Sort<Gas, GasStack, IGasHandler> GAS =
            new Sort<>(CapabilityManager.get(new CapabilityToken<>() {}), MekanismAPI::gasRegistry, GasStack::new, () -> GasStack.EMPTY);
    public static final Sort<InfuseType, InfusionStack, IInfusionHandler> INFUSION =
            new Sort<>(CapabilityManager.get(new CapabilityToken<>() {}), MekanismAPI::infuseTypeRegistry, InfusionStack::new, () -> InfusionStack.EMPTY);
    public static final Sort<Slurry, SlurryStack, ISlurryHandler> SLURRY =
            new Sort<>(CapabilityManager.get(new CapabilityToken<>() {}), MekanismAPI::slurryRegistry, SlurryStack::new, () -> SlurryStack.EMPTY);
    public static final Sort<Pigment, PigmentStack, IPigmentHandler> PIGMENT =
            new Sort<>(CapabilityManager.get(new CapabilityToken<>() {}), MekanismAPI::pigmentRegistry, PigmentStack::new, () -> PigmentStack.EMPTY);
    private static final List<Sort<?, ?, ?>> SORTS = List.of(GAS, INFUSION, SLURRY, PIGMENT);

    // ------------------------------------------------------------------ names and looks
    private static boolean radioactive(Chemical<?> c) { return c.has(GasAttributes.Radiation.class); }

    /** The sort a name stands for, or null if this game has no such chemical. */
    private static @Nullable Sort<?, ?, ?> sort(ResKey key) {
        ResourceLocation id = key.kind() == ResKey.Kind.GAS && !key.hasData() ? ResourceLocation.tryParse(key.id()) : null;
        if (id != null) for (Sort<?, ?, ?> s : SORTS) if (s.named(id) != null) return s;
        return null;
    }
    private static @Nullable Chemical<?> find(ResKey key) {
        Sort<?, ?, ?> s = sort(key);
        return s == null ? null : s.named(new ResourceLocation(key.id()));
    }
    private static Chemical<?> known(ResKey key) {
        Chemical<?> found = find(key);
        if (found == null) throw new IllegalArgumentException(key + " is no chemical of this game");
        return found;
    }
    /** The key of what our tanks may hold, or null for nothing and for what is radioactive. */
    public static @Nullable ResKey key(ChemicalStack<?> stack) { return stack.isEmpty() ? null : key(stack.getType()); }
    private static @Nullable ResKey key(Chemical<?> c) {
        if (c.isEmptyType() || radioactive(c)) return null;
        ResKey key = ResKey.gas(c.getRegistryName().toString());
        return find(key) == c ? key : null;
    }

    @Override public boolean exists(ResKey key) { return find(key) != null; }
    @Override public boolean keeps(ResKey key) {
        Chemical<?> found = find(key);
        return found != null && !radioactive(found);
    }
    @Override public List<ResKey> all() {
        List<ResKey> out = new ArrayList<>();
        for (Sort<?, ?, ?> s : SORTS) for (Chemical<?> c : s.registry.get().getValues()) {
            ResKey key = key(c);
            if (key != null) out.add(key);
        }
        return List.copyOf(out);
    }
    @Override public Component name(ResKey key) { return known(key).getTextComponent(); }
    @Override public ResourceLocation icon(ResKey key) { return known(key).getIcon(); }
    @Override public int tint(ResKey key) { return known(key).getTint(); }
    @Override public @Nullable ResAmount in(ItemStack container) {
        if (container.isEmpty()) return null;
        ItemStack one = container.copyWithCount(1);
        for (Sort<?, ?, ?> s : SORTS) {
            IChemicalHandler<?, ?> handler = one.getCapability(s.handler).resolve().orElse(null);
            if (handler != null) for (int i = 0; i < handler.getTanks(); i++) {
                ResAmount held = shown(handler.getChemicalInTank(i));
                if (held != null) return held;
            }
        }
        return null;
    }
    @Override public @Nullable ResAmount shown(Object ingredient) {
        // JEI shows stacks, and EMI names the chemical itself.
        ResKey key = ingredient instanceof Chemical<?> c ? key(c) : ingredient instanceof ChemicalStack<?> s ? key(s) : null;
        return key == null ? null : new ResAmount(key, ingredient instanceof ChemicalStack<?> s ? s.getAmount() : 1);
    }

    // ------------------------------------------------------------------ blocks of others
    /** The handlers of one side of a block, one for each sort it has. */
    @Override public Supplier<@Nullable ChemicalStore> beside(ServerLevel level, BlockPos pos, Direction side) {
        List<Beside<?, ?, ?>> all = SORTS.stream().<Beside<?, ?, ?>>map(s -> Beside.of(s, level, pos, side)).toList();
        return new Supplier<>() {
            private List<Part<?, ?>> last = List.of();
            private @Nullable ChemicalStore store;
            @Override public @Nullable ChemicalStore get() {
                boolean changed = false;
                for (Beside<?, ?, ?> b : all) changed |= b.look();
                if (changed) {
                    last = new ArrayList<>();
                    for (Beside<?, ?, ?> b : all) if (b.part != null) last.add(b.part);
                    store = last.isEmpty() ? null : new Store(last);
                }
                return store;
            }
        };
    }

    private static final class Beside<C extends Chemical<C>, S extends ChemicalStack<C>, H extends IChemicalHandler<C, S>> {
        private final Sort<C, S, H> sort;
        private final Caps.Watch<H> watch;
        private @Nullable Part<C, S> part;

        private Beside(Sort<C, S, H> sort, Caps.Watch<H> watch) { this.sort = sort; this.watch = watch; }
        static <C extends Chemical<C>, S extends ChemicalStack<C>, H extends IChemicalHandler<C, S>> Beside<C, S, H> of(Sort<C, S, H> sort, ServerLevel level, BlockPos pos, Direction side) {
            return new Beside<>(sort, new Caps.Watch<>(level, pos, sort.handler, side));
        }
        /** Returns whether there is another handler than before. */
        boolean look() {
            H now = watch.get();
            if (now == (part == null ? null : part.handler)) return false;
            part = now == null ? null : new Part<>(sort, now);
            return true;
        }
    }

    private record Part<C extends Chemical<C>, S extends ChemicalStack<C>>(Sort<C, S, ?> sort, IChemicalHandler<C, S> handler) {
        long insert(ResKey key, long amount, boolean commit) {
            S offered = sort.stack(key, amount);
            return offered.isEmpty() ? 0 : amount - handler.insertChemical(offered, Action.get(commit)).getAmount();
        }
        @Nullable ResAmount extract(int tank, long amount, boolean commit) {
            // Looked at first, as what we have no name for could not be given back.
            if (key(handler.getChemicalInTank(tank)) == null) return null;
            S out = handler.extractChemical(tank, amount, Action.get(commit));
            ResKey key = key(out);
            return key == null ? null : new ResAmount(key, out.getAmount());
        }
    }

    private record Store(List<Part<?, ?>> parts) implements ChemicalStore {
        private <R> R tank(int index, BiFunction<Part<?, ?>, Integer, R> ask) {
            int at = index;
            for (Part<?, ?> p : parts) {
                int size = p.handler.getTanks();
                if (at < size) return ask.apply(p, at);
                at -= size;
            }
            throw new IndexOutOfBoundsException(index);
        }
        @Override public int tanks() { return parts.stream().mapToInt(p -> p.handler.getTanks()).sum(); }
        @Override public @Nullable ResKey at(int tank) { return tank(tank, (p, i) -> key(p.handler.getChemicalInTank(i))); }
        @Override public long amount(int tank) { return tank(tank, (p, i) -> p.handler.getChemicalInTank(i).getAmount()); }
        @Override public long insert(ResKey key, long amount, boolean commit) {
            for (Part<?, ?> p : parts) if (p.sort == sort(key)) return p.insert(key, amount, commit);
            return 0;
        }
        @Override public @Nullable ResAmount extract(int tank, long amount, boolean commit) { return tank(tank, (p, i) -> p.extract(i, amount, commit)); }
    }

    // ------------------------------------------------------------------ our blocks
    @Override public void install() {
        offer(GAS, GasFace::new);
        offer(INFUSION, InfusionFace::new);
        offer(SLURRY, SlurryFace::new);
        offer(PIGMENT, PigmentFace::new);
    }
    private static <C extends Chemical<C>, S extends ChemicalStack<C>, H extends IChemicalHandler<C, S>> void offer(Sort<C, S, H> sort, Function<Content, H> face) {
        Caps.EXTRA.put(sort.handler, (be, side) -> {
            Content content = content(be, side, sort);
            return content == null ? null : face.apply(content);
        });
    }
    private static @Nullable Content content(BlockEntity be, @Nullable Direction side, Sort<?, ?, ?> sort) {
        if (be.getLevel() == null || be.getLevel().isClientSide()) return null;
        if (be instanceof Faces.Tank tank) return new TankContent(tank);
        Faces.Intake intake = be instanceof Faces.Intakes i ? i.intakeAt(side) : null;
        if (intake != null) return new IntakeContent(intake);
        Faces.Access access = be instanceof Faces.Accesses a ? a.accessAt(side, true) : null;
        return access == null ? null : new AccessContent(access, sort, be.getLevel()::getGameTime);
    }

    /** What is behind a face, in our own names. */
    private interface Content {
        /** Moves up to this much in or out, and returns how much. */
        long move(ResKey key, long amount, boolean in, boolean commit);
        int tanks();
        @Nullable ResKey at(int tank);
        long amount(int tank);
        long capacity();
    }

    private record TankContent(Faces.Tank tank) implements Content {
        @Override public long move(ResKey key, long amount, boolean in, boolean commit) { return in ? tank.insert(key, amount, commit) : tank.extract(key, amount, commit); }
        @Override public int tanks() { return 1; }
        @Override public @Nullable ResKey at(int index) { return tank.fluid(); }
        @Override public long amount(int index) { return tank.stored(); }
        @Override public long capacity() { return tank.capacity(); }
    }

    /** One tank that always looks empty and gives nothing out. */
    private record IntakeContent(Faces.Intake intake) implements Content {
        @Override public long move(ResKey key, long amount, boolean in, boolean commit) { return in ? intake.insert(key, amount, commit) : 0; }
        @Override public int tanks() { return 1; }
        @Override public @Nullable ResKey at(int index) { return null; }
        @Override public long amount(int index) { return 0; }
        @Override public long capacity() { return Long.MAX_VALUE; }
    }

    /** One tank for each chemical of the sort on offer and an empty one at the end to put into. */
    private static final class AccessContent implements Content {
        private final Faces.Access access;
        private final Sort<?, ?, ?> sort;
        private final LongSupplier clock;
        private List<ResKey> tanks = List.of();
        private long listed = Long.MIN_VALUE;
        AccessContent(Faces.Access access, Sort<?, ?, ?> sort, LongSupplier clock) { this.access = access; this.sort = sort; this.clock = clock; }

        /** The list only changes between ticks, so that a tube that asks and then takes finds each thing where it saw it. */
        private List<ResKey> list() {
            long now = clock.getAsLong();
            if (now != listed) {
                listed = now;
                tanks = access.offered().stream().filter(key -> key.kind() == ResKey.Kind.GAS && sort(key) == sort).toList();
            }
            return tanks;
        }
        @Override public long move(ResKey key, long amount, boolean in, boolean commit) {
            long n = Math.min(amount, access.can(key, amount, in));
            if (n <= 0) return 0;
            if (commit) {
                access.hold(key, n, in);
                access.move(key, n, in);
            }
            return n;
        }
        @Override public int tanks() { return list().size() + 1; }
        @Override public @Nullable ResKey at(int index) { return index < 0 || index >= list().size() ? null : list().get(index); }
        @Override public long amount(int index) {
            ResKey key = at(index);
            return key == null ? 0 : access.stored(key);
        }
        @Override public long capacity() { return Long.MAX_VALUE; }
    }

    /** What the faces of our blocks have in common: nobody sets their content, and each takes in through any of its tanks. */
    private abstract static class Face<C extends Chemical<C>, S extends ChemicalStack<C>> implements IChemicalHandler<C, S> {
        private final Sort<C, S, ?> sort;
        private final Content content;
        Face(Sort<C, S, ?> sort, Content content) { this.sort = sort; this.content = content; }

        @Override public S getEmptyStack() { return sort.empty.get(); }
        @Override public int getTanks() { return content.tanks(); }
        @Override public S getChemicalInTank(int tank) { return sort.stack(content.at(tank), content.amount(tank)); }
        @Override public long getTankCapacity(int tank) { return content.capacity(); }
        @Override public void setChemicalInTank(int tank, S stack) { throw new UnsupportedOperationException("Chemicals only go in and out here"); }
        @Override public boolean isValid(int tank, S stack) { return key(stack) != null; }
        @Override public S insertChemical(int tank, S stack, Action action) {
            ResKey key = key(stack);
            long in = key == null ? 0 : Maths.clamp(content.move(key, stack.getAmount(), true, action.execute()), 0, stack.getAmount());
            return in == 0 ? stack : sort.stack(key, stack.getAmount() - in);
        }
        @Override public S extractChemical(int tank, long amount, Action action) {
            ResKey key = tank < 0 || tank >= getTanks() ? null : key(getChemicalInTank(tank));
            return key == null || amount <= 0 ? sort.empty.get() : sort.stack(key, Maths.clamp(content.move(key, amount, false, action.execute()), 0, amount));
        }
    }
    private static final class GasFace extends Face<Gas, GasStack> implements IGasHandler { GasFace(Content c) { super(GAS, c); } }
    private static final class InfusionFace extends Face<InfuseType, InfusionStack> implements IInfusionHandler { InfusionFace(Content c) { super(INFUSION, c); } }
    private static final class SlurryFace extends Face<Slurry, SlurryStack> implements ISlurryHandler { SlurryFace(Content c) { super(SLURRY, c); } }
    private static final class PigmentFace extends Face<Pigment, PigmentStack> implements IPigmentHandler { PigmentFace(Content c) { super(PIGMENT, c); } }
}
