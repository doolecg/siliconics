package dev.siliconics.forge.compat;

import appeng.api.AEApi;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.parts.IPartHost;
import appeng.api.storage.IStorageChannel;
import appeng.api.storage.IStorageMonitorable;
import appeng.api.storage.IStorageMonitorableAccessor;
import appeng.api.storage.channels.IFluidStorageChannel;
import appeng.api.storage.channels.IItemStorageChannel;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IAEStack;
import appeng.capabilities.Capabilities;
import appeng.fluids.helper.IFluidInterfaceHost;
import appeng.fluids.util.IAEFluidTank;
import appeng.helpers.IInterfaceHost;
import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import dev.siliconics.forge.FluidStacks;
import dev.siliconics.forge.ForgeFaces;
import dev.siliconics.forge.StorageNetworks;
import dev.siliconics.mc.BaseBlockEntity;
import dev.siliconics.mc.RegistryAccess;
import dev.siliconics.platform.Faces;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.items.IItemHandler;
import org.jspecify.annotations.Nullable;

/** Storage shared with AE2, both ways. Only loaded when AE2 is there. */
public final class SiliconicsAe2 implements StorageNetworks, ForgeFaces.Extra {
    static final IActionSource SOURCE = new IActionSource() {
        @Override public Optional<EntityPlayer> player() { return Optional.empty(); }
        @Override public Optional<IActionHost> machine() { return Optional.empty(); }
        @Override public <T> Optional<T> context(Class<T> key) { return Optional.empty(); }
    };

    /** A storage bus looks at a block anew when it is handed something else, so each side keeps what it once gave. */
    private final Map<TileEntity, @Nullable IStorageMonitorableAccessor[]> given = new WeakHashMap<>();

    private SiliconicsAe2() {}

    public static void install() {
        SiliconicsAe2 both = new SiliconicsAe2();
        StorageNetworks.ALL.add(both);
        ForgeFaces.EXTRAS.add(both);
    }

    // ------------------------------------------------------------------ their network
    @Override public Link link(WorldServer level, BlockPos pos, EnumFacing side) { return new Ae2Network(level, pos, side); }

    /**
     * What the grid behind a side of a block keeps, if that side is an ME Interface or a Fluid Interface without settings. With settings
     * an interface shows its own slots, and those Forge's handlers show as well.
     */
    static @Nullable IStorageGrid grid(WorldServer level, BlockPos pos, EnumFacing side) {
        TileEntity block = level.isBlockLoaded(pos) ? level.getTileEntity(pos) : null;
        Object host = block instanceof IPartHost parts ? parts.getPart(side) : block;
        boolean plain = host instanceof IInterfaceHost items ? empty(items.getInterfaceDuality().getConfig()) : host instanceof IFluidInterfaceHost fluids && empty(fluids.getDualityFluidInterface().getConfig());
        IGridNode node = plain && host instanceof IActionHost h ? h.getActionableNode() : null;
        return node != null && node.isActive() ? node.getGrid().getCache(IStorageGrid.class) : null;
    }
    private static boolean empty(IItemHandler config) {
        for (int i = 0; i < config.getSlots(); i++) if (!config.getStackInSlot(i).isEmpty()) return false;
        return true;
    }
    private static boolean empty(IAEFluidTank config) {
        for (int i = 0; i < config.getSlots(); i++) if (config.getFluidInSlot(i) != null) return false;
        return true;
    }

    // ------------------------------------------------------------------ our plates
    @Override public <T> @Nullable T of(BaseBlockEntity be, Capability<T> what, @Nullable EnumFacing side) {
        if (what != Capabilities.STORAGE_MONITORABLE_ACCESSOR || side == null || offered(be, side) == null) return null;
        IStorageMonitorableAccessor[] sides = given.computeIfAbsent(be, b -> new IStorageMonitorableAccessor[6]);
        if (sides[side.ordinal()] == null) {
            IStorageMonitorable plate = new Ae2Plate(fluid -> offered(be, side) instanceof Faces.Accesses a && a.accessAt(side, fluid) instanceof Faces.Access access ? access.own() : null, be);
            sides[side.ordinal()] = source -> plate;
        }
        return Capabilities.STORAGE_MONITORABLE_ACCESSOR.cast(sides[side.ordinal()]);
    }
    private static Faces.@Nullable Accesses offered(BaseBlockEntity be, EnumFacing side) {
        if (!(be instanceof Faces.Accesses a) || be.isInvalid() || be.getWorld() == null || be.getWorld().isRemote) return null;
        // With a machine card on the plate it takes results, and AE2 finds that by Forge's handlers.
        if (be instanceof Faces.Intakes i && i.intakeAt(side) != null) return null;
        return a.accessAt(side, false) == null && a.accessAt(side, true) == null ? null : a;
    }

    // ------------------------------------------------------------------ names
    static IItemStorageChannel items() { return AEApi.instance().storage().getStorageChannel(IItemStorageChannel.class); }
    static IFluidStorageChannel fluids() { return AEApi.instance().storage().getStorageChannel(IFluidStorageChannel.class); }
    static IStorageChannel<?> channel(boolean fluid) { return fluid ? fluids() : items(); }

    /** Our name for a thing of AE2, or null for kinds we do not have, such as those of its addons. */
    static @Nullable ResKey name(IAEStack<?> what) {
        Keys keys = Keys.in(RegistryAccess.GAME);
        if (what instanceof IAEItemStack item) return keys.of(item.getDefinition());
        if (!(what instanceof IAEFluidStack fluid)) return null;
        FluidStack one = fluid.getFluidStack().copy();
        one.amount = 1;
        return FluidStacks.key(keys, one);
    }
    static @Nullable IAEStack<?> stack(ResKey name, long amount) {
        Keys keys = Keys.in(RegistryAccess.GAME);
        IAEStack<?> out;
        if (name.kind() == ResKey.Kind.ITEM) {
            ItemStack one = keys.stack(name, 1);
            out = one.isEmpty() ? null : items().createStack(one);
        } else {
            FluidStack one = FluidStacks.of(keys, name, 1);
            out = one == null ? null : fluids().createStack(one);
        }
        if (out != null) out.setStackSize(amount);
        return out;
    }
}
