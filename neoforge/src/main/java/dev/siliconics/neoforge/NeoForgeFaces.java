package dev.siliconics.neoforge;

import dev.siliconics.Reg;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import dev.siliconics.wifi.Wifi;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.ComponentEnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.items.wrapper.SidedInvWrapper;
import org.jspecify.annotations.Nullable;

/** Offers what this mod's blocks hold to every other mod. */
final class NeoForgeFaces {
    private NeoForgeFaces() {}

    static void register(RegisterCapabilitiesEvent e) {
        // Chargers of other mods fill the portable terminal. Nothing draws from it.
        e.registerItem(Capabilities.EnergyStorage.ITEM, (stack, context) -> new ComponentEnergyStorage(stack, Wifi.ENERGY.get(), Wifi.capacity(), Wifi.capacity(), 0),
                Wifi.PORTABLE.get());
        if (NeoForgePlatform.chemicalMod() != null) NeoForgePlatform.chemicalMod().register(e);
        for (var type : Reg.entities()) {
            e.registerBlockEntity(Capabilities.ItemHandler.BLOCK, type.get(), NeoForgeFaces::items);
            e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, type.get(), NeoForgeFaces::energy);
            e.registerBlockEntity(Capabilities.FluidHandler.BLOCK, type.get(), (be, side) -> {
                if (be instanceof Faces.Proxy p) return StandIn.fluids(Capabilities.FluidHandler.BLOCK, p, side);
                if (be instanceof Faces.Tank tank && be.getLevel() != null && !be.getLevel().isClientSide()) return new TankHandler(tank, be.getLevel().registryAccess());
                Faces.Intake in = intake(be, side);
                if (in != null) return IntakeHandler.fluids(in, be.getLevel().registryAccess());
                Faces.Access access = access(be, side, true);
                return access == null ? null : AccessHandler.fluids(fed(be, side) ? access.whole() : access, be.getLevel().registryAccess(), be.getLevel()::getGameTime);
            });
        }
    }

    private static @Nullable IItemHandler items(BlockEntity be, @Nullable Direction side) {
        if (be instanceof Faces.Proxy p) return StandIn.items(Capabilities.ItemHandler.BLOCK, p, side);
        Faces.Intake in = intake(be, side);
        if (in != null) return IntakeHandler.items(in, be.getLevel().registryAccess());
        Faces.Access access = access(be, side, false);
        if (access != null) {
            return packs(be, side) ? AccessHandler.packages(access.whole(), be.getLevel().registryAccess(), be.getLevel()::getGameTime)
                    : AccessHandler.items(fed(be, side) ? access.whole() : access, be.getLevel().registryAccess(), be.getLevel()::getGameTime);
        }
        Container c = be instanceof Faces.Items f ? f.itemsAt(side) : null;
        return c == null ? null : c instanceof WorldlyContainer w && side != null ? new SidedInvWrapper(w, side) : new InvWrapper(c);
    }

    private static final ResourceLocation PACKAGER = ResourceLocation.fromNamespaceAndPath("create", "packager");
    /** Whether the block that looks at this side is a Packager of Create. */
    private static boolean packs(BlockEntity be, @Nullable Direction side) {
        if (side == null) return false;
        BlockPos at = be.getBlockPos().relative(side);
        return be.getLevel().isLoaded(at) && BuiltInRegistries.BLOCK.getKey(be.getLevel().getBlockState(at).getBlock()).equals(PACKAGER);
    }

    /** Whether a plate with a machine card looks at this side. It puts in all of a recipe at once or nothing, so a card with a speed would never let a large one through. */
    private static boolean fed(BlockEntity be, @Nullable Direction side) {
        if (side == null) return false;
        BlockPos at = be.getBlockPos().relative(side);
        return be.getLevel().isLoaded(at) && be.getLevel().getBlockEntity(at) instanceof CableEntity c && c.intakeAt(side.getOpposite()) != null;
    }

    private static Faces.@Nullable Intake intake(BlockEntity be, @Nullable Direction side) {
        return be instanceof Faces.Intakes i && be.getLevel() != null && !be.getLevel().isClientSide() ? i.intakeAt(side) : null;
    }

    private static Faces.@Nullable Access access(BlockEntity be, @Nullable Direction side, boolean fluid) {
        return be instanceof Faces.Accesses a && be.getLevel() != null && !be.getLevel().isClientSide() ? a.accessAt(side, fluid) : null;
    }

    private static @Nullable IEnergyStorage energy(BlockEntity be, @Nullable Direction side) {
        if (be instanceof Faces.Proxy p) return StandIn.energy(Capabilities.EnergyStorage.BLOCK, p, side);
        EnergyPort port = be instanceof Faces.Energy f ? f.energyAt(side) : null;
        return port == null ? null : new PortEnergy(port);
    }

    /** Our energy store as a loader handler. */
    private record PortEnergy(EnergyPort port) implements IEnergyStorage {
        private static int clamp(long n) { return (int) Math.max(0, Math.min(Integer.MAX_VALUE, n)); }
        @Override public int receiveEnergy(int amount, boolean simulate) { return amount <= 0 ? 0 : clamp(Math.min(amount, port.insert(amount, !simulate))); }
        @Override public int extractEnergy(int amount, boolean simulate) { return amount <= 0 ? 0 : clamp(Math.min(amount, port.extract(amount, !simulate))); }
        @Override public int getEnergyStored() { return clamp(port.stored()); }
        @Override public int getMaxEnergyStored() { return clamp(port.capacity()); }
        @Override public boolean canExtract() { return true; }
        @Override public boolean canReceive() { return true; }
    }
}
