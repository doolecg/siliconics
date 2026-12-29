package dev.siliconics.network;

import dev.siliconics.core.CableType;
import dev.siliconics.mc.Component;
import java.util.function.Consumer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import org.jspecify.annotations.Nullable;

/** A block entity that owns one or more {@link NetDevice}s. */
public interface DeviceHost {
    void devices(Consumer<NetDevice> seen);

    /** The device that a cable reaching this side plugs into, or null if the side takes no cable. {@code y} is 0 at the bottom of the block and 1 at the top. */
    @Nullable NetDevice deviceAt(EnumFacing side, double y);

    /** The device that a cable of this kind plugs into. For blocks that keep power and data apart. */
    default @Nullable NetDevice deviceAt(EnumFacing side, double y, CableType type) { return deviceAt(side, y); }

    /** The block a cable of this kind goes to when the player clicks this side, for machines of several blocks, or null for the one clicked. */
    default @Nullable BlockPos portBlock(EnumFacing side, CableType type) { return null; }

    /** Why a cable of this kind cannot plug in here, as a translation key, or null if it may. Works on both sides. */
    default @Nullable String refuses(EnumFacing side, double y, CableType type) { return null; }

    /** A click with the crimper. Returns true if there was something to take out. On a client, whether there would be. */
    default boolean crimp(EntityPlayer player, EnumFacing side, double y) { return false; }

    /**
     * Whether a plug fits at this point of a side, for blocks that are narrower than a block there. The point is counted in
     * sixteenths from the corner of the cable's own block, which lies as this one does.
     */
    default boolean takesPlug(EnumFacing side, double[] point) { return true; }

    /** The one side that takes cables, or null if the player may choose. */
    default @Nullable EnumFacing port() { return null; }

    /** True if a cable at this side should end in a port plate, as it would at a block of another mod. */
    default boolean wantsPlate(EnumFacing side) { return false; }

    /** What a cable at this side and height would reach, for blocks that hold several devices, or null to say nothing. */
    default @Nullable Component portName(EnumFacing side, double y) { return null; }

    /** The part of the block that {@link #portName} names, counted from the corner of this block, or null. */
    default @Nullable AxisAlignedBB portBox(EnumFacing side, double y) { return null; }
}
