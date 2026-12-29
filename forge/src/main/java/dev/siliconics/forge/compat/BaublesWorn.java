package dev.siliconics.forge.compat;

import baubles.api.BaubleType;
import baubles.api.BaublesApi;
import baubles.api.IBauble;
import baubles.api.cap.BaublesCapabilities;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.items.IItemHandler;
import org.jspecify.annotations.Nullable;

/** What a player wears in Baubles slots. Nothing may touch this class unless Baubles is loaded. */
public final class BaublesWorn {
    private BaublesWorn() {}

    /** The portable terminal goes on the belt. */
    public static ICapabilityProvider belt() {
        IBauble worn = stack -> BaubleType.BELT;
        return new ICapabilityProvider() {
            @Override public boolean hasCapability(Capability<?> what, @Nullable EnumFacing side) { return what == BaublesCapabilities.CAPABILITY_ITEM_BAUBLE; }
            @Override public <T> @Nullable T getCapability(Capability<T> what, @Nullable EnumFacing side) { return hasCapability(what, side) ? BaublesCapabilities.CAPABILITY_ITEM_BAUBLE.cast(worn) : null; }
        };
    }

    public static List<ItemStack> by(EntityPlayer player) {
        IItemHandler worn = BaublesApi.getBaublesHandler(player);
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; worn != null && i < worn.getSlots(); i++) if (!worn.getStackInSlot(i).isEmpty()) out.add(worn.getStackInSlot(i));
        return out;
    }
}
