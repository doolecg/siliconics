package dev.siliconics.forge.compat;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import dev.siliconics.forge.Caps;
import dev.siliconics.forge.StorageNetworks;
import dev.siliconics.platform.Faces;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import dev.siliconics.mc.DataComponentPatch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import org.jspecify.annotations.Nullable;

/** Storage shared with AE2, both ways. Only loaded when AE2 is there. */
public final class SiliconicsAe2 implements StorageNetworks {
    static final Capability<MEStorage> STORAGE = CapabilityManager.get(new CapabilityToken<>() {});

    private SiliconicsAe2() {}

    public static void install() {
        StorageNetworks.ALL.add(new SiliconicsAe2());
        Caps.EXTRA.put(STORAGE, SiliconicsAe2::offered);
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
        return what instanceof AEFluidKey fluid ? keys.of(fluid.getFluid(), DataComponentPatch.ofTag(fluid.getTag())) : null;
    }

    static @Nullable AEKey key(Keys keys, ResKey name) {
        if (name.kind() == ResKey.Kind.ITEM) {
            ItemStack stack = keys.stack(name, 1);
            return stack.isEmpty() ? null : AEItemKey.of(stack);
        }
        Fluid fluid = Keys.fluid(name);
        DataComponentPatch patch = fluid == null ? null : keys.patch(name);
        return patch == null ? null : AEFluidKey.of(fluid, patch.tag());
    }
}
