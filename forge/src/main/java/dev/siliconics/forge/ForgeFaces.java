package dev.siliconics.forge;

import dev.siliconics.mc.BaseBlockEntity;
import dev.siliconics.mc.RegistryAccess;
import dev.siliconics.mc.Stacks;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import dev.siliconics.wifi.Wifi;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.InvWrapper;
import net.minecraftforge.items.wrapper.SidedInvWrapper;
import org.jspecify.annotations.Nullable;

/** Offers what this mod's blocks hold to every other mod. */
public final class ForgeFaces {
    private ForgeFaces() {}

    /** What else our blocks offer to one mod that is there, by a capability of its own. */
    public interface Extra { <T> @Nullable T of(BaseBlockEntity be, Capability<T> what, @Nullable EnumFacing side); }
    public static final List<Extra> EXTRAS = new ArrayList<>();

    /** Made while the block entity itself is still being made, so it only looks at it when asked. */
    record Entity(BaseBlockEntity be) implements ICapabilityProvider {
        @Override public boolean hasCapability(Capability<?> what, @Nullable EnumFacing side) { return getCapability(what, side) != null; }
        @Override public <T> @Nullable T getCapability(Capability<T> what, @Nullable EnumFacing side) {
            if (what == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(items(be, side));
            if (what == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(fluids(be, side));
            if (what == CapabilityEnergy.ENERGY) return CapabilityEnergy.ENERGY.cast(energy(be, side));
            for (Extra e : EXTRAS) if (e.of(be, what, side) instanceof Object found) return cast(found);
            return null;
        }
        @SuppressWarnings("unchecked")
        private static <T> T cast(Object found) { return (T) found; }
    }

    private static boolean onServer(BaseBlockEntity be) { return be.getWorld() != null && !be.getWorld().isRemote; }

    private static @Nullable IItemHandler items(BaseBlockEntity be, @Nullable EnumFacing side) {
        if (be instanceof Faces.Proxy p) return StandIn.items(p, side);
        Faces.Intake in = intake(be, side);
        if (in != null) return IntakeHandler.items(in, RegistryAccess.GAME);
        Faces.Access access = access(be, side, false);
        if (access != null) return AccessHandler.items(access, RegistryAccess.GAME, be.getWorld()::getTotalWorldTime);
        IInventory c = be instanceof Faces.Items f ? f.itemsAt(side) : null;
        return c == null ? null : c instanceof ISidedInventory w && side != null ? new SidedInvWrapper(w, side) : new InvWrapper(c);
    }

    private static @Nullable IFluidHandler fluids(BaseBlockEntity be, @Nullable EnumFacing side) {
        if (be instanceof Faces.Proxy p) return StandIn.fluids(p, side);
        if (be instanceof Faces.Tank tank && onServer(be)) return new TankHandler(tank, RegistryAccess.GAME);
        Faces.Intake in = intake(be, side);
        if (in != null) return IntakeHandler.fluids(in, RegistryAccess.GAME);
        Faces.Access access = access(be, side, true);
        return access == null ? null : AccessHandler.fluids(access, RegistryAccess.GAME, be.getWorld()::getTotalWorldTime);
    }

    private static Faces.@Nullable Intake intake(BaseBlockEntity be, @Nullable EnumFacing side) { return be instanceof Faces.Intakes i && onServer(be) ? i.intakeAt(side) : null; }
    private static Faces.@Nullable Access access(BaseBlockEntity be, @Nullable EnumFacing side, boolean fluid) { return be instanceof Faces.Accesses a && onServer(be) ? a.accessAt(side, fluid) : null; }

    private static @Nullable IEnergyStorage energy(BaseBlockEntity be, @Nullable EnumFacing side) {
        if (be instanceof Faces.Proxy p) return StandIn.energy(p, side);
        EnergyPort port = be instanceof Faces.Energy f ? f.energyAt(side) : null;
        return port == null ? null : new PortEnergy(port);
    }

    private static int clamp(long n) { return (int) Math.max(0, Math.min(Integer.MAX_VALUE, n)); }

    /** Our energy store as a loader handler. */
    private record PortEnergy(EnergyPort port) implements IEnergyStorage {
        @Override public int receiveEnergy(int amount, boolean simulate) { return amount <= 0 ? 0 : clamp(Math.min(amount, port.insert(amount, !simulate))); }
        @Override public int extractEnergy(int amount, boolean simulate) { return amount <= 0 ? 0 : clamp(Math.min(amount, port.extract(amount, !simulate))); }
        @Override public int getEnergyStored() { return clamp(port.stored()); }
        @Override public int getMaxEnergyStored() { return clamp(port.capacity()); }
        @Override public boolean canExtract() { return true; }
        @Override public boolean canReceive() { return true; }
    }

    /** Chargers of other mods fill the portable terminal. Nothing draws from it. */
    record Portable(ItemStack stack) implements ICapabilityProvider, IEnergyStorage {
        @Override public boolean hasCapability(Capability<?> what, @Nullable EnumFacing side) { return what == CapabilityEnergy.ENERGY; }
        @Override public <T> @Nullable T getCapability(Capability<T> what, @Nullable EnumFacing side) { return what == CapabilityEnergy.ENERGY ? CapabilityEnergy.ENERGY.cast(this) : null; }

        @Override public int receiveEnergy(int amount, boolean simulate) {
            int in = Math.max(0, Math.min(amount, Wifi.capacity() - getEnergyStored()));
            if (in > 0 && !simulate) Stacks.set(stack, Wifi.ENERGY.get(), getEnergyStored() + in);
            return in;
        }
        @Override public int extractEnergy(int amount, boolean simulate) { return 0; }
        @Override public int getEnergyStored() { return Stacks.getOrDefault(stack, Wifi.ENERGY.get(), 0); }
        @Override public int getMaxEnergyStored() { return Wifi.capacity(); }
        @Override public boolean canExtract() { return false; }
        @Override public boolean canReceive() { return true; }
    }
}
