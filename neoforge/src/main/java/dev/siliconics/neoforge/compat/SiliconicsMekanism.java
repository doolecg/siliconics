package dev.siliconics.neoforge.compat;

import dev.siliconics.Reg;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.neoforge.ChemicalMod;
import dev.siliconics.neoforge.ChemicalStore;
import dev.siliconics.platform.Faces;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import mekanism.api.Action;
import mekanism.api.MekanismAPI;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import org.jspecify.annotations.Nullable;

/** Mekanism's chemicals. Nothing may touch this class unless Mekanism is loaded. It uses only the mod's public API. */
public final class SiliconicsMekanism implements ChemicalMod {
    /** Mekanism names both in the documents of its API. Asking for one by name gives the one that Mekanism made. */
    private static final ResourceLocation HANDLER = ResourceLocation.fromNamespaceAndPath("mekanism", "chemical_handler");
    public static final BlockCapability<IChemicalHandler, @Nullable Direction> BLOCK = BlockCapability.createSided(HANDLER, IChemicalHandler.class);
    private static final ItemCapability<IChemicalHandler, @Nullable Void> ITEM = ItemCapability.createVoid(HANDLER, IChemicalHandler.class);

    private static final Map<Chemical, ResKey> KEYS = new IdentityHashMap<>();

    // ------------------------------------------------------------------ names and looks
    /** One mB of it, or null if this game has no such chemical. */
    private static @Nullable ChemicalStack drop(ResKey key) {
        ResourceLocation id = key.kind() == ResKey.Kind.GAS && !key.hasData() ? ResourceLocation.tryParse(key.id()) : null;
        ChemicalStack one = id == null ? null : MekanismAPI.CHEMICAL_REGISTRY.getHolder(id).map(c -> new ChemicalStack(c, 1)).orElse(null);
        // The registry has an entry for nothing at all, and a stack of that is empty.
        return one == null || one.isEmpty() ? null : one;
    }
    private static Chemical known(ResKey key) {
        ChemicalStack one = drop(key);
        if (one == null) throw new IllegalArgumentException(key + " is no chemical of this game");
        return one.getChemical();
    }
    /** The key of what our tanks may hold, or null for nothing and for what is radioactive. */
    public static @Nullable ResKey key(ChemicalStack stack) { return stack.isEmpty() || stack.isRadioactive() ? null : name(stack.getChemical()); }
    private static synchronized ResKey name(Chemical c) { return KEYS.computeIfAbsent(c, k -> ResKey.gas(MekanismAPI.CHEMICAL_REGISTRY.getKey(k).toString())); }
    /** This much of it, or nothing for what our tanks may not hold. */
    private static ChemicalStack stack(@Nullable ResKey key, long amount) {
        ChemicalStack one = key == null || amount <= 0 ? null : drop(key);
        return one == null || one.isRadioactive() ? ChemicalStack.EMPTY : one.copyWithAmount(amount);
    }

    @Override public boolean exists(ResKey key) { return drop(key) != null; }
    @Override public boolean keeps(ResKey key) { return drop(key) instanceof ChemicalStack one && !one.isRadioactive(); }
    @Override public List<ResKey> all() {
        return MekanismAPI.CHEMICAL_REGISTRY.holders().map(c -> key(new ChemicalStack(c, 1))).filter(Objects::nonNull).toList();
    }
    @Override public Component name(ResKey key) { return known(key).getTextComponent(); }
    @Override public ResourceLocation icon(ResKey key) { return known(key).getIcon(); }
    @Override public int tint(ResKey key) { return known(key).getTint(); }
    @Override public @Nullable ResAmount in(ItemStack container) {
        IChemicalHandler handler = container.isEmpty() ? null : container.copyWithCount(1).getCapability(ITEM);
        if (handler != null) for (int i = 0; i < handler.getChemicalTanks(); i++) if (shown(handler.getChemicalInTank(i)) instanceof ResAmount held) return held;
        return null;
    }
    @Override public @Nullable ResAmount shown(Object ingredient) {
        // JEI shows stacks, and EMI names the chemical itself.
        if (ingredient instanceof Chemical c) return shown(new ChemicalStack(c.getAsHolder(), 1));
        return ingredient instanceof ChemicalStack s && key(s) instanceof ResKey key ? new ResAmount(key, s.getAmount()) : null;
    }

    // ------------------------------------------------------------------ blocks of others
    @Override public Supplier<@Nullable ChemicalStore> beside(ServerLevel level, BlockPos pos, Direction side) {
        var cache = BlockCapabilityCache.create(BLOCK, level, pos, side);
        return new Supplier<>() {
            private @Nullable IChemicalHandler last;
            private @Nullable ChemicalStore store;
            @Override public @Nullable ChemicalStore get() {
                IChemicalHandler now = cache.getCapability();
                if (now != last) { last = now; store = now == null ? null : new Store(now); }
                return store;
            }
        };
    }

    private record Store(IChemicalHandler handler) implements ChemicalStore {
        @Override public int tanks() { return handler.getChemicalTanks(); }
        @Override public @Nullable ResKey at(int tank) { return key(handler.getChemicalInTank(tank)); }
        @Override public long amount(int tank) { return handler.getChemicalInTank(tank).getAmount(); }
        @Override public long insert(ResKey key, long amount, boolean commit) {
            ChemicalStack offered = stack(key, amount);
            return offered.isEmpty() ? 0 : amount - handler.insertChemical(offered, Action.get(commit)).getAmount();
        }
        @Override public @Nullable ResAmount extract(int tank, long amount, boolean commit) {
            ChemicalStack out = handler.extractChemical(tank, amount, Action.get(commit));
            return key(out) instanceof ResKey key ? new ResAmount(key, out.getAmount()) : null;
        }
    }

    // ------------------------------------------------------------------ our blocks
    @Override public void register(RegisterCapabilitiesEvent event) {
        for (var type : Reg.entities()) event.registerBlockEntity(BLOCK, type.get(), SiliconicsMekanism::offered);
    }
    private static @Nullable IChemicalHandler offered(BlockEntity be, @Nullable Direction side) {
        if (be.getLevel() == null || be.getLevel().isClientSide()) return null;
        if (be instanceof Faces.Tank tank) return new TankFace(tank);
        if (be instanceof Faces.Intakes i && i.intakeAt(side) instanceof Faces.Intake intake) return new IntakeFace(intake);
        return be instanceof Faces.Accesses a && a.accessAt(side, true) instanceof Faces.Access access ? new AccessFace(access, be.getLevel()::getGameTime) : null;
    }

    /** What the faces of our blocks have in common: nobody sets their content, and each takes in through any of its tanks. */
    private abstract static class Face implements IChemicalHandler {
        /** Moves up to this much in or out, and returns how much. */
        abstract long move(ResKey key, long amount, boolean in, boolean commit);

        @Override public void setChemicalInTank(int tank, ChemicalStack stack) { throw new UnsupportedOperationException("Chemicals only go in and out here"); }
        @Override public boolean isValid(int tank, ChemicalStack stack) { return key(stack) != null; }
        @Override public ChemicalStack insertChemical(int tank, ChemicalStack stack, Action action) {
            ResKey key = key(stack);
            long in = key == null ? 0 : Math.clamp(move(key, stack.getAmount(), true, action.execute()), 0, stack.getAmount());
            return in == 0 ? stack : stack.copyWithAmount(stack.getAmount() - in);
        }
        @Override public ChemicalStack extractChemical(int tank, long amount, Action action) {
            ResKey key = tank < 0 || tank >= getChemicalTanks() ? null : key(getChemicalInTank(tank));
            return key == null || amount <= 0 ? ChemicalStack.EMPTY : stack(key, Math.clamp(move(key, amount, false, action.execute()), 0, amount));
        }
    }

    private static final class TankFace extends Face {
        private final Faces.Tank tank;
        TankFace(Faces.Tank tank) { this.tank = tank; }
        @Override long move(ResKey key, long amount, boolean in, boolean commit) { return in ? tank.insert(key, amount, commit) : tank.extract(key, amount, commit); }
        @Override public int getChemicalTanks() { return 1; }
        @Override public ChemicalStack getChemicalInTank(int index) { return stack(tank.fluid(), tank.stored()); }
        @Override public long getChemicalTankCapacity(int index) { return tank.capacity(); }
    }

    /** One tank that always looks empty and gives nothing out. */
    private static final class IntakeFace extends Face {
        private final Faces.Intake intake;
        IntakeFace(Faces.Intake intake) { this.intake = intake; }
        @Override long move(ResKey key, long amount, boolean in, boolean commit) { return in ? intake.insert(key, amount, commit) : 0; }
        @Override public int getChemicalTanks() { return 1; }
        @Override public ChemicalStack getChemicalInTank(int index) { return ChemicalStack.EMPTY; }
        @Override public long getChemicalTankCapacity(int index) { return Long.MAX_VALUE; }
    }

    /** One tank for each chemical on offer and an empty one at the end to put into. */
    private static final class AccessFace extends Face {
        private final Faces.Access access;
        private final LongSupplier clock;
        private List<ResKey> tanks = List.of();
        private long listed = Long.MIN_VALUE;
        AccessFace(Faces.Access access, LongSupplier clock) { this.access = access; this.clock = clock; }

        /** The list only changes between ticks, so that a tube that asks and then takes finds each thing where it saw it. */
        private List<ResKey> tanks() {
            long now = clock.getAsLong();
            if (now != listed) {
                listed = now;
                tanks = access.offered().stream().filter(key -> key.kind() == ResKey.Kind.GAS).toList();
            }
            return tanks;
        }
        @Override long move(ResKey key, long amount, boolean in, boolean commit) {
            long n = Math.min(amount, access.can(key, amount, in));
            if (n <= 0) return 0;
            if (commit) {
                access.hold(key, n, in);
                access.move(key, n, in);
            }
            return n;
        }
        @Override public int getChemicalTanks() { return tanks().size() + 1; }
        @Override public ChemicalStack getChemicalInTank(int index) {
            List<ResKey> now = tanks();
            return index < 0 || index >= now.size() ? ChemicalStack.EMPTY : stack(now.get(index), access.stored(now.get(index)));
        }
        @Override public long getChemicalTankCapacity(int index) { return Long.MAX_VALUE; }
    }
}
