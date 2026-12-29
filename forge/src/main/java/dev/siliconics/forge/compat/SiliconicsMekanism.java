package dev.siliconics.forge.compat;

import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.forge.ChemicalMod;
import dev.siliconics.forge.ChemicalStore;
import dev.siliconics.forge.ForgeFaces;
import dev.siliconics.mc.BaseBlockEntity;
import dev.siliconics.mc.Component;
import dev.siliconics.platform.Faces;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import mekanism.api.gas.Gas;
import mekanism.api.gas.GasRegistry;
import mekanism.api.gas.GasStack;
import mekanism.api.gas.GasTankInfo;
import mekanism.api.gas.IGasHandler;
import mekanism.api.gas.IGasItem;
import mekanism.api.gas.ITubeConnection;
import mekanism.common.capabilities.Capabilities;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.capabilities.Capability;
import org.jspecify.annotations.Nullable;

/** Mekanism's gases. Nothing may touch this class unless Mekanism is loaded. On 1.12.2 none of them is radioactive. */
public final class SiliconicsMekanism implements ChemicalMod, ForgeFaces.Extra {
    private static final String OWNER = "mekanism:";
    /** Gases by their names in small letters, as {@code mekanism:sulfurdioxide}. */
    private static final Map<String, Gas> GASES = new HashMap<>();

    // ------------------------------------------------------------------ names and looks
    private static synchronized @Nullable Gas gas(ResKey key) {
        if (key.kind() != ResKey.Kind.GAS || key.hasData() || !key.id().startsWith(OWNER)) return null;
        List<Gas> all = GasRegistry.getRegisteredGasses();
        // Mods and scripts can add gases late.
        if (all.size() != GASES.size()) for (Gas g : all) GASES.put(g.getName().toLowerCase(Locale.ROOT), g);
        return GASES.get(key.id().substring(OWNER.length()));
    }
    private static Gas known(ResKey key) {
        Gas g = gas(key);
        if (g == null) throw new IllegalArgumentException(key + " is no gas of this game");
        return g;
    }
    private static ResKey key(Gas g) { return ResKey.gas(OWNER + g.getName().toLowerCase(Locale.ROOT)); }
    private static @Nullable ResKey key(@Nullable GasStack stack) { return stack == null || stack.getGas() == null || stack.amount <= 0 ? null : key(stack.getGas()); }
    private static @Nullable GasStack stack(@Nullable ResKey key, long amount) {
        Gas g = key == null || amount <= 0 ? null : gas(key);
        return g == null ? null : new GasStack(g, clamp(amount));
    }
    private static int clamp(long n) { return (int) Math.max(0, Math.min(Integer.MAX_VALUE, n)); }

    @Override public boolean exists(ResKey key) { return gas(key) != null; }
    @Override public boolean keeps(ResKey key) { return gas(key) != null; }
    @Override public List<ResKey> all() { return GasRegistry.getRegisteredGasses().stream().map(SiliconicsMekanism::key).toList(); }
    @Override public Component name(ResKey key) { return Component.translatable(known(key).getTranslationKey()); }
    @Override public ResourceLocation icon(ResKey key) { return known(key).getIcon(); }
    @Override public int tint(ResKey key) { return known(key).getTint(); }
    @Override public @Nullable ResAmount in(ItemStack container) { return container.getItem() instanceof IGasItem tank ? shown(tank.getGas(container)) : null; }
    @Override public @Nullable ResAmount shown(@Nullable Object ingredient) { return ingredient instanceof GasStack s && key(s) instanceof ResKey key ? new ResAmount(key, s.amount) : null; }

    // ------------------------------------------------------------------ blocks of others
    @Override public Supplier<@Nullable ChemicalStore> beside(WorldServer level, BlockPos pos, EnumFacing side) {
        return new Supplier<>() {
            private @Nullable IGasHandler last;
            private @Nullable ChemicalStore store;
            @Override public @Nullable ChemicalStore get() {
                TileEntity block = level.isBlockLoaded(pos) ? level.getTileEntity(pos) : null;
                IGasHandler now = block == null ? null : block.getCapability(Capabilities.GAS_HANDLER_CAPABILITY, side);
                if (now != last) { last = now; store = now == null ? null : new Store(now, side); }
                return store;
            }
        };
    }

    /** Its tanks can be looked into, but it alone chooses which one it gives from. */
    private record Store(IGasHandler handler, EnumFacing side) implements ChemicalStore {
        @Override public int tanks() { return handler.getTankInfo().length; }
        private @Nullable GasTankInfo tank(int i) {
            GasTankInfo[] all = handler.getTankInfo();
            return i < 0 || i >= all.length ? null : all[i];
        }
        @Override public @Nullable ResKey at(int tank) { return tank(tank) instanceof GasTankInfo t ? key(t.getGas()) : null; }
        @Override public long amount(int tank) { return tank(tank) instanceof GasTankInfo t ? t.getStored() : 0; }
        @Override public long insert(ResKey key, long amount, boolean commit) {
            GasStack offered = stack(key, amount);
            return offered == null || !handler.canReceiveGas(side, offered.getGas()) ? 0 : handler.receiveGas(side, offered, commit);
        }
        @Override public @Nullable ResAmount extract(int tank, long amount, boolean commit) {
            ResKey want = at(tank);
            Gas g = want == null ? null : gas(want);
            if (g == null || amount <= 0 || !handler.canDrawGas(side, g)) return null;
            // Asked first, as it could hand out the gas of another tank.
            GasStack out = handler.drawGas(side, clamp(amount), false);
            if (out == null || out.getGas() != g) return null;
            return shown(commit ? handler.drawGas(side, clamp(amount), true) : out);
        }
        private static @Nullable ResAmount shown(@Nullable GasStack out) { return key(out) instanceof ResKey key ? new ResAmount(key, out.amount) : null; }
    }

    // ------------------------------------------------------------------ our blocks
    @Override public <T> @Nullable T of(BaseBlockEntity be, Capability<T> what, @Nullable EnumFacing side) {
        boolean tube = what == Capabilities.TUBE_CONNECTION_CAPABILITY;
        if (!tube && what != Capabilities.GAS_HANDLER_CAPABILITY || be.getWorld() == null) return null;
        // A tube asks on both sides whether it joins, and only the server knows what is on a plate.
        IGasHandler face = offered(be, side);
        if (face == null) return null;
        return tube ? Capabilities.TUBE_CONNECTION_CAPABILITY.cast((ITubeConnection) from -> true) : Capabilities.GAS_HANDLER_CAPABILITY.cast(face);
    }
    private static @Nullable IGasHandler offered(BaseBlockEntity be, @Nullable EnumFacing side) {
        if (be instanceof Faces.Tank tank) return new TankFace(tank);
        if (be.getWorld().isRemote) return null;
        if (be instanceof Faces.Intakes i && i.intakeAt(side) instanceof Faces.Intake intake) return new IntakeFace(intake);
        return be instanceof Faces.Accesses a && a.accessAt(side, true) instanceof Faces.Access access ? new AccessFace(access) : null;
    }

    /** What the faces of our blocks have in common. */
    private abstract static class Face implements IGasHandler {
        /** Moves up to this much in or out, and returns how much. */
        abstract long move(ResKey key, long amount, boolean in, boolean commit);
        /** What it gives next, or null. */
        abstract @Nullable ResKey next();

        @Override public int receiveGas(EnumFacing side, GasStack stack, boolean commit) {
            ResKey key = key(stack);
            return key == null ? 0 : clamp(Math.min(stack.amount, move(key, stack.amount, true, commit)));
        }
        @Override public @Nullable GasStack drawGas(EnumFacing side, int amount, boolean commit) {
            ResKey key = amount <= 0 ? null : next();
            return key == null || gas(key) == null ? null : stack(key, Math.min(amount, move(key, amount, false, commit)));
        }
        @Override public boolean canReceiveGas(EnumFacing side, Gas gas) { return move(key(gas), 1, true, false) > 0; }
        @Override public boolean canDrawGas(EnumFacing side, Gas gas) { return key(gas).equals(next()); }
    }
    private record Info(@Nullable GasStack getGas, int getMaxGas) implements GasTankInfo {
        @Override public int getStored() { return getGas == null ? 0 : getGas.amount; }
    }

    private static final class TankFace extends Face {
        private final Faces.Tank tank;
        TankFace(Faces.Tank tank) { this.tank = tank; }
        @Override long move(ResKey key, long amount, boolean in, boolean commit) { return in ? tank.insert(key, amount, commit) : tank.extract(key, amount, commit); }
        @Override @Nullable ResKey next() { return tank.fluid() instanceof ResKey key && key.kind() == ResKey.Kind.GAS && tank.stored() > 0 ? key : null; }
        @Override public GasTankInfo[] getTankInfo() { return new GasTankInfo[] {new Info(next() instanceof ResKey key ? stack(key, tank.stored()) : null, clamp(tank.capacity()))}; }
    }
    /** Always looks empty and gives nothing out. */
    private static final class IntakeFace extends Face {
        private final Faces.Intake intake;
        IntakeFace(Faces.Intake intake) { this.intake = intake; }
        @Override long move(ResKey key, long amount, boolean in, boolean commit) { return in ? intake.insert(key, amount, commit) : 0; }
        @Override @Nullable ResKey next() { return null; }
        @Override public GasTankInfo[] getTankInfo() { return new GasTankInfo[] {new Info(null, Integer.MAX_VALUE)}; }
    }
    /** One tank for each gas on offer and an empty one at the end to put into. It gives the first of them. */
    private static final class AccessFace extends Face {
        private final Faces.Access access;
        AccessFace(Faces.Access access) { this.access = access; }
        private List<ResKey> offered() { return access.offered().stream().filter(key -> key.kind() == ResKey.Kind.GAS).toList(); }
        @Override long move(ResKey key, long amount, boolean in, boolean commit) {
            long n = Math.min(amount, access.can(key, amount, in));
            if (n <= 0) return 0;
            if (commit) {
                access.hold(key, n, in);
                access.move(key, n, in);
            }
            return n;
        }
        @Override @Nullable ResKey next() { return offered().stream().filter(key -> access.can(key, 1, false) > 0).findFirst().orElse(null); }
        @Override public GasTankInfo[] getTankInfo() {
            List<ResKey> all = offered();
            GasTankInfo[] out = new GasTankInfo[all.size() + 1];
            for (int i = 0; i < out.length; i++) out[i] = new Info(i < all.size() ? stack(all.get(i), access.stored(all.get(i))) : null, Integer.MAX_VALUE);
            return out;
        }
    }
}
