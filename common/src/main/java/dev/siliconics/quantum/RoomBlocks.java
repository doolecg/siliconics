package dev.siliconics.quantum;

import dev.siliconics.mc.BaseBlock;
import dev.siliconics.mc.BlockProperties;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.States;
import dev.siliconics.mc.TransparentBlock;
import dev.siliconics.sound.Sounds;
import java.util.Random;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/** The blocks a clean room is made of. They tell nearby controllers to look again as soon as one of them changes. */
public final class RoomBlocks {
    private RoomBlocks() {}

    public static final class Wall extends BaseBlock {
        Wall(BlockProperties properties) { super(properties); }
        @Override protected void onPlace(IBlockState state, World level, BlockPos pos, IBlockState old, boolean moved) { CleanRooms.changed(level, pos); }
        @Override protected void onRemove(IBlockState state, World level, BlockPos pos, IBlockState now, boolean moved) {
            super.onRemove(state, level, pos, now, moved);
            if (!States.is(state, now.getBlock()) && level instanceof WorldServer server) { CleanRooms.changed(server, pos); }
        }
    }

    public static final class Glass extends TransparentBlock {
        Glass(BlockProperties properties) { super(properties); }
        @Override protected void onPlace(IBlockState state, World level, BlockPos pos, IBlockState old, boolean moved) { CleanRooms.changed(level, pos); }
        @Override protected void onRemove(IBlockState state, World level, BlockPos pos, IBlockState now, boolean moved) {
            super.onRemove(state, level, pos, now, moved);
            if (!States.is(state, now.getBlock()) && level instanceof WorldServer server) { CleanRooms.changed(server, pos); }
        }
    }

    /** Opened by hand or by redstone. The game's own door would add a sound of its own, so both are done here. */
    public static final class Door extends BlockDoor {
        private static final Material PANEL = new Material(MapColor.IRON);
        Door() { super(PANEL); setHardness(2.5f); setResistance(10); setSoundType(SoundType.METAL); }

        private void swing(World level, BlockPos pos, boolean open) {
            BlockPos low = level.getBlockState(pos).getValue(HALF) == EnumDoorHalf.LOWER ? pos : pos.down();
            IBlockState s = level.getBlockState(low);
            if (s.getBlock() != this || s.getValue(OPEN) == open) return;
            level.setBlockState(low, s.withProperty(OPEN, open), 10);
            level.markBlockRangeForRenderUpdate(low, low.up());
            CleanRooms.changed(level, low);
            CleanRooms.changed(level, low.up());
            Sounds.play(level, low, Sounds.DOOR);
        }
        @Override public boolean onBlockActivated(World level, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float x, float y, float z) {
            swing(level, pos, !state.getActualState(level, pos).getValue(OPEN));
            return true;
        }
        @Override public void toggleDoor(World level, BlockPos pos, boolean open) { swing(level, pos, open); }
        @Override public void neighborChanged(IBlockState state, World level, BlockPos pos, Block block, BlockPos from) {
            boolean upper = state.getValue(HALF) == EnumDoorHalf.UPPER;
            BlockPos low = upper ? pos.down() : pos;
            if (level.getBlockState(low).getBlock() != this || level.getBlockState(low.up()).getBlock() != this) { level.setBlockToAir(pos); return; }
            if (!upper && !level.getBlockState(low.down()).isSideSolid(level, low.down(), EnumFacing.UP)) {
                level.setBlockToAir(low);
                level.setBlockToAir(low.up());
                if (!level.isRemote) dropBlockAsItem(level, low, state, 0);
                return;
            }
            boolean on = level.isBlockPowered(low) || level.isBlockPowered(low.up()), was = level.getBlockState(low.up()).getValue(POWERED);
            if (level.isRemote || on == was || block == this) return;
            level.setBlockState(low.up(), level.getBlockState(low.up()).withProperty(POWERED, on), 2);
            swing(level, low, on);
        }
        @Override public void onBlockAdded(World level, BlockPos pos, IBlockState state) { CleanRooms.changed(level, pos); }
        @Override public void breakBlock(World level, BlockPos pos, IBlockState state) {
            super.breakBlock(level, pos, state);
            if (level instanceof WorldServer server) CleanRooms.changed(server, pos);
        }
        @Override public boolean canRenderInLayer(IBlockState state, BlockRenderLayer layer) { return BaseBlock.models == null ? super.canRenderInLayer(state, layer) : BaseBlock.models.draws(state, layer); }
        @Override public Item getItemDropped(IBlockState state, Random random, int fortune) { return state.getValue(HALF) == EnumDoorHalf.UPPER ? Items.AIR : States.asItem(this); }
        @Override public ItemStack getPickBlock(IBlockState state, RayTraceResult hit, World level, BlockPos pos, EntityPlayer player) { return new ItemStack(States.asItem(this)); }
        @Override public String getTranslationKey() { return "block.siliconics.clean_door"; }
        @Override public String getLocalizedName() { return Component.translatable(getTranslationKey()).getString(); }
    }
}
