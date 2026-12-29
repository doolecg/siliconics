package dev.siliconics.forge;

import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.InvWrapper;
import net.minecraftforge.items.wrapper.SidedInvWrapper;
import org.jspecify.annotations.Nullable;

/** What a block entity offers through one side, whichever mod it is from. */
public final class Far {
    private Far() {}

    private static <H> @Nullable H of(@Nullable TileEntity entity, Capability<H> what, @Nullable EnumFacing side) {
        return entity == null || entity.isInvalid() || !entity.hasCapability(what, side) ? null : entity.getCapability(what, side);
    }

    /** Some mods of this time only have the game's own inventory, without Forge's view of it. */
    public static @Nullable IItemHandler items(@Nullable TileEntity entity, @Nullable EnumFacing side) {
        IItemHandler own = of(entity, CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, side);
        if (own != null || entity == null || entity.isInvalid()) return own;
        return entity instanceof ISidedInventory sided && side != null ? new SidedInvWrapper(sided, side) : entity instanceof IInventory plain ? new InvWrapper(plain) : null;
    }
    public static @Nullable IFluidHandler fluids(@Nullable TileEntity entity, @Nullable EnumFacing side) { return of(entity, CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, side); }
    public static @Nullable IEnergyStorage energy(@Nullable TileEntity entity, @Nullable EnumFacing side) { return of(entity, CapabilityEnergy.ENERGY, side); }
}
