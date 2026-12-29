package dev.siliconics.test;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fml.common.registry.GameRegistry;
import org.jspecify.annotations.Nullable;

/** A tank of another mod, or a store of energy. The game has no block of its own in this version that fluid can be piped into, and none that gives energy away. */
final class TestTank extends Block {
    static final Block BLOCK = new TestTank().setRegistryName("siliconics_tests", "tank");
    private TestTank() { super(Material.IRON); }

    static void register(RegistryEvent.Register<Block> e) {
        e.getRegistry().register(BLOCK);
        GameRegistry.registerTileEntity(Holds.class, new ResourceLocation("siliconics_tests", "tank"));
    }
    static FluidTank at(GameTestHelper h, BlockPos pos) { return ((Holds) h.getBlockEntity(pos)).tank; }

    static void power(GameTestHelper h, BlockPos pos, EnergyStorage store) { ((Holds) h.getBlockEntity(pos)).energy = store; }

    @Override public boolean hasTileEntity(IBlockState state) { return true; }
    @Override public TileEntity createTileEntity(World level, IBlockState state) { return new Holds(); }

    public static final class Holds extends TileEntity {
        final FluidTank tank = new FluidTank(4_000);
        @Nullable EnergyStorage energy;
        @Override public boolean hasCapability(Capability<?> what, @Nullable EnumFacing side) { return getCapability(what, side) != null; }
        @Override public <T> @Nullable T getCapability(Capability<T> what, @Nullable EnumFacing side) {
            if (energy != null) return what == CapabilityEnergy.ENERGY ? CapabilityEnergy.ENERGY.cast(energy) : super.getCapability(what, side);
            return what == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY ? CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(tank) : super.getCapability(what, side);
        }
    }
}
