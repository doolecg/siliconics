package dev.siliconics.neoforge.compat;

import appeng.api.AECapabilities;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import dev.siliconics.Keys;
import dev.siliconics.Reg;
import dev.siliconics.core.ResKey;
import dev.siliconics.neoforge.StorageNetworks;
import dev.siliconics.platform.Faces;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

/** Storage shared with AE2, both ways. Only loaded when AE2 is there. */
public final class SiliconicsAe2 implements StorageNetworks {
    private SiliconicsAe2() {}

    public static void install(IEventBus bus) {
        StorageNetworks.ALL.add(new SiliconicsAe2());
        bus.addListener((RegisterCapabilitiesEvent e) -> {
            for (var type : Reg.entities()) e.registerBlockEntity(AECapabilities.ME_STORAGE, type.get(), SiliconicsAe2::offered);
        });
    }

    @Override public Link link(ServerLevel level, BlockPos pos, Direction side) { return new Ae2Network(level, pos, side); }

    private static @Nullable MEStorage offered(BlockEntity be, @Nullable Direction side) {
        if (!(be instanceof Faces.Accesses a) || be.getLevel() == null || be.getLevel().isClientSide()) return null;
        // With a machine card on the plate it takes results, and AE2 finds that by the handlers of the loader.
        if (be instanceof Faces.Intakes i && i.intakeAt(side) != null) return null;
        Faces.Access items = a.accessAt(side, false), fluids = a.accessAt(side, true);
        return items == null && fluids == null ? null
                : new Ae2Plate(items == null ? null : items.own(), fluids == null ? null : fluids.own(), Keys.in(be.getLevel().registryAccess()));
    }

    /** Our name for a thing of AE2, or null for kinds we do not have, such as those of its addons. */
    static @Nullable ResKey name(Keys keys, AEKey what) {
        if (what instanceof AEItemKey item) return keys.of(item.getReadOnlyStack());
        if (!(what instanceof AEFluidKey fluid)) return null;
        FluidStack stack = fluid.toStack(1);
        return keys.of(stack.getFluid(), stack.getComponentsPatch());
    }

    static @Nullable AEKey key(Keys keys, ResKey name) {
        if (name.kind() == ResKey.Kind.ITEM) {
            ItemStack stack = keys.stack(name, 1);
            return stack.isEmpty() ? null : AEItemKey.of(stack);
        }
        Fluid fluid = Keys.fluid(name);
        DataComponentPatch patch = fluid == null ? null : keys.patch(name);
        return patch == null ? null : AEFluidKey.of(new FluidStack(fluid.builtInRegistryHolder(), 1, patch));
    }
}
