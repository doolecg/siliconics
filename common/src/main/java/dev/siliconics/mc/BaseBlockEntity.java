package dev.siliconics.mc;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.jspecify.annotations.Nullable;

/**
 * Base of the mod's block entities. Every class that is registered also needs a constructor without arguments, because that is how the
 * game makes one when it reads a chunk; the state is then found once it is in the world.
 */
public abstract class BaseBlockEntity extends TileEntity {
    private final BlockEntityType<?> type;
    private static final String LOOK = "look";
    private @Nullable IBlockState made;
    /** For a block that shows more than 1.12.2 can save, a state with all of it. */
    private @Nullable IBlockState look;

    protected BaseBlockEntity(BlockEntityType<?> type, @Nullable BlockPos pos, @Nullable IBlockState state) {
        this.type = type;
        made = state;
        if (pos != null) this.pos = pos;
        if (state != null && state.getBlock() instanceof BaseBlock b && !b.shown().isEmpty()) look = state;
    }

    public final BlockEntityType<?> getType() { return type; }
    /** The state in the world, or the one it was made with while it is in none. */
    public final IBlockState getBlockState() {
        if (world != null && world.isBlockLoaded(pos)) {
            IBlockState now = world.getBlockState(pos);
            if (made == null || now.getBlock() == made.getBlock() || type.blocks().contains(now.getBlock())) made = look != null && now.getBlock() == look.getBlock() ? ((BaseBlock) now.getBlock()).showing(now, look) : now;
        }
        return made != null ? made : type.blocks().iterator().next().getDefaultState();
    }

    final @Nullable IBlockState look() { return look; }
    /** Puts the block into another of its states, with what 1.12.2 cannot save. */
    public final void become(IBlockState next, int flags) {
        BaseBlock block = (BaseBlock) next.getBlock();
        if (next == getBlockState()) return;
        look = block.shown().isEmpty() ? null : next;
        IBlockState saved = block.saved(next);
        if (world.setBlockState(pos, saved, flags)) return;
        // For the world nothing changed, so it tells nobody.
        world.notifyBlockUpdate(pos, saved, saved, flags);
        if ((flags & 1) != 0) world.notifyNeighborsOfStateChange(pos, block, false);
        markDirty();
    }
    private void writeLook(NBTTagCompound tag) { if (look != null) tag.setTag(LOOK, NBTUtil.writeBlockState(new NBTTagCompound(), look)); }
    private void readLook(NBTTagCompound tag) {
        if (!tag.hasKey(LOOK, Constants.NBT.TAG_COMPOUND)) return;
        IBlockState now = NBTUtil.readBlockState(tag.getCompoundTag(LOOK));
        if (now == look || !type.blocks().contains(now.getBlock())) return;
        look = now;
        // Another half of it may stand above.
        if (world != null && world.isRemote) world.markBlockRangeForRenderUpdate(pos, pos.up());
    }

    protected void saveAdditional(NBTTagCompound tag, HolderLookup.Provider registries) {}
    protected void loadAdditional(NBTTagCompound tag, HolderLookup.Provider registries) {}
    /** What a client gets when it first sees this, and at each {@code sync}. */
    public NBTTagCompound getUpdateTag(HolderLookup.Provider registries) { return new NBTTagCompound(); }
    /** Takes over what the item it was placed with has kept. */
    public final void applyComponentsFromItemStack(ItemStack stack) { applyImplicitComponents(new DataComponentInput(stack)); }
    protected void applyImplicitComponents(DataComponentInput components) {}
    protected void collectImplicitComponents(DataComponentMap.Builder components) {}

    @Override public final NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        writeLook(tag);
        saveAdditional(tag, RegistryAccess.GAME);
        return tag;
    }
    @Override public final void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        readLook(tag);
        loadAdditional(tag, RegistryAccess.GAME);
    }
    @Override public final NBTTagCompound getUpdateTag() {
        NBTTagCompound out = getUpdateTag(RegistryAccess.GAME);
        writeLook(out);
        // The game finds the block entity by these.
        out.setInteger("x", pos.getX());
        out.setInteger("y", pos.getY());
        out.setInteger("z", pos.getZ());
        return out;
    }
    @Override public final SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(pos, 0, getUpdateTag()); }
    @Override public final void onDataPacket(NetworkManager from, SPacketUpdateTileEntity packet) { handleUpdateTag(packet.getNbtCompound()); }
    @Override public final void handleUpdateTag(NBTTagCompound tag) { readFromNBT(tag); }

    /** A machine that lights up has another state, but it is the same machine. */
    @Override public final boolean shouldRefresh(World level, BlockPos at, IBlockState was, IBlockState now) { return was.getBlock() != now.getBlock(); }

    /** How far it can be seen is up to what draws it. */
    @SideOnly(Side.CLIENT) @Override public double getMaxRenderDistanceSquared() {
        return TileEntityRendererDispatcher.instance.getRenderer(this) instanceof BlockEntityRenderer.Special<?> own ? own.reach() : super.getMaxRenderDistanceSquared();
    }
    /** What is drawn may reach a little out of the block. */
    @SideOnly(Side.CLIENT) @Override public AxisAlignedBB getRenderBoundingBox() { return new AxisAlignedBB(pos.add(-1, -1, -1), pos.add(2, 3, 2)); }

    /** Newer versions say so in one call when a block entity goes, whether its block was broken or its chunk was put away. */
    @Override public void onChunkUnload() { invalidate(); }
}
