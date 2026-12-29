package dev.siliconics.mc;

import java.util.List;
import java.util.Objects;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import org.jspecify.annotations.Nullable;

/** What newer versions can do with a block entity. */
public final class Tiles {
    private Tiles() {}
    public static IBlockState getBlockState(TileEntity e) { return e instanceof BaseBlockEntity own ? own.getBlockState() : e.getWorld().getBlockState(e.getPos()); }
    public static @Nullable BlockEntityType<?> getType(TileEntity e) { return e instanceof BaseBlockEntity own ? own.getType() : null; }
    /** The id a block entity is saved under. */
    public static ResourceLocation id(TileEntity e) { return Objects.requireNonNull(TileEntity.getKey(e.getClass())); }
    public static NBTTagCompound saveWithFullMetadata(TileEntity e, HolderLookup.Provider registries) { return e.writeToNBT(new NBTTagCompound()); }
    public static NBTTagCompound saveWithoutMetadata(TileEntity e, HolderLookup.Provider registries) {
        NBTTagCompound out = saveWithFullMetadata(e, registries);
        for (String key : List.of("id", "x", "y", "z")) out.removeTag(key);
        return out;
    }
    /** Reads saved values into a block entity that stands somewhere, without moving it. */
    public static void loadWithComponents(TileEntity e, NBTTagCompound from, HolderLookup.Provider registries) {
        NBTTagCompound tag = from.copy();
        tag.setInteger("x", e.getPos().getX());
        tag.setInteger("y", e.getPos().getY());
        tag.setInteger("z", e.getPos().getZ());
        e.readFromNBT(tag);
    }
    /** Makes the block entity that a tag describes, at another place, or null if this game does not know it. */
    public static @Nullable TileEntity loadStatic(BlockPos pos, IBlockState state, NBTTagCompound from, HolderLookup.Provider registries) {
        NBTTagCompound tag = from.copy();
        tag.setInteger("x", pos.getX());
        tag.setInteger("y", pos.getY());
        tag.setInteger("z", pos.getZ());
        return TileEntity.create(null, tag);
    }
}
