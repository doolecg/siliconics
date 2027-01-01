package dev.siliconics.forge;

import dev.siliconics.Siliconics;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.InvWrapper;
import net.minecraftforge.items.wrapper.SidedInvWrapper;
import org.jspecify.annotations.Nullable;

/** Offers what this mod's blocks hold to every other mod. */
final class ForgeFaces {
    private ForgeFaces() {}

    static void attach(AttachCapabilitiesEvent<BlockEntity> e) {
        BlockEntity be = e.getObject();
        var type = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType());
        if (type == null || !type.getNamespace().equals(Siliconics.ID)) return;
        Caps caps = new Caps(be, (what, side) -> offer(be, what, side));
        e.addCapability(Siliconics.id("faces"), caps);
        e.addListener(caps::invalidate);
    }

    /** Chargers of other mods fill the portable terminal. Nothing draws from it. */
    static void attachItem(AttachCapabilitiesEvent<ItemStack> e) {
        ItemStack stack = e.getObject();
        if (stack.getItem() != Wifi.PORTABLE.get()) return;
        LazyOptional<IEnergyStorage> charge = LazyOptional.of(() -> new Charge(stack));
        e.addCapability(Siliconics.id("charge"), new ICapabilityProvider() {
            @Override public <T> LazyOptional<T> getCapability(Capability<T> what, @Nullable Direction side) { return ForgeCapabilities.ENERGY.orEmpty(what, charge); }
        });
    }

    private record Charge(ItemStack stack) implements IEnergyStorage {
        @Override public int receiveEnergy(int amount, boolean simulate) {
            int in = Math.max(0, Math.min(amount, getMaxEnergyStored() - getEnergyStored()));
            if (in > 0 && !simulate) stack.set(Wifi.ENERGY.get(), getEnergyStored() + in);
            return in;
        }
        @Override public int extractEnergy(int amount, boolean simulate) { return 0; }
        @Override public int getEnergyStored() { return stack.getOrDefault(Wifi.ENERGY.get(), 0); }
        @Override public int getMaxEnergyStored() { return Wifi.capacity(); }
        @Override public boolean canExtract() { return false; }
        @Override public boolean canReceive() { return true; }
    }

    private static @Nullable Object offer(BlockEntity be, Capability<?> what, @Nullable Direction side) {
        var extra = Caps.EXTRA.get(what);
        if (extra != null) return extra.apply(be, side);
        if (what == ForgeCapabilities.ITEM_HANDLER) return items(be, side);
        return what == ForgeCapabilities.ENERGY ? energy(be, side) : fluids(be, side);
    }

    private static @Nullable IFluidHandler fluids(BlockEntity be, @Nullable Direction side) {
        if (be instanceof Faces.Proxy p) return StandIn.fluids(p, side);
        if (be instanceof Faces.Tank tank && be.getLevel() != null && !be.getLevel().isClientSide()) return new TankHandler(tank, be.getLevel().registryAccess());
        Faces.Intake in = intake(be, side);
        if (in != null) return IntakeHandler.fluids(in, be.getLevel().registryAccess());
        Faces.Access access = access(be, side, true);
        return access == null ? null : AccessHandler.fluids(fed(be, side) ? access.whole() : access, be.getLevel().registryAccess(), be.getLevel()::getGameTime);
    }

    private static @Nullable IItemHandler items(BlockEntity be, @Nullable Direction side) {
        if (be instanceof Faces.Proxy p) return StandIn.items(p, side);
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

    private static final ResourceLocation PACKAGER = new ResourceLocation("create", "packager");
    /** Whether the block that looks at this side is a Packager of Create. */
    static boolean packs(BlockEntity be, @Nullable Direction side) {
        if (side == null || be.getLevel() == null || !(be instanceof Faces.Accesses)) return false;
        BlockPos at = be.getBlockPos().relative(side);
        return be.getLevel().isLoaded(at) && BuiltInRegistries.BLOCK.getKey(be.getLevel().getBlockState(at).getBlock()).equals(PACKAGER);
    }

    /** Whether a plate with a machine card looks at this side. It puts in all of a recipe at once or nothing, so a card with a speed would never let a large one through. */
    static boolean fed(BlockEntity be, @Nullable Direction side) {
        if (side == null || be.getLevel() == null || be.getLevel().isClientSide() || !(be instanceof Faces.Accesses)) return false;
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
        if (be instanceof Faces.Proxy p) return StandIn.energy(p, side);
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
