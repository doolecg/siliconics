package dev.siliconics.mc;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jspecify.annotations.Nullable;

/** A block about to be placed. The place is the block that was clicked if it gives way, or the one before it. */
public class BlockPlaceContext extends UseOnContext {
    private final BlockPos at;
    public BlockPlaceContext(EntityPlayer player, EnumHand hand, ItemStack stack, BlockHitResult hit) { this(player.world, player, hand, stack, hit); }
    public BlockPlaceContext(World level, @Nullable EntityPlayer player, EnumHand hand, ItemStack stack, BlockHitResult hit) {
        super(level, player, hand, stack, hit);
        at = level.getBlockState(hit.getBlockPos()).getBlock().isReplaceable(level, hit.getBlockPos()) ? hit.getBlockPos() : hit.getBlockPos().offset(hit.getDirection());
    }
    /** For a place that is already known. */
    static BlockPlaceContext at(World level, @Nullable EntityPlayer player, EnumHand hand, ItemStack stack, BlockPos pos, EnumFacing face, Vec3d hit) {
        return new BlockPlaceContext(level, player, hand, stack, new BlockHitResult(hit, face, pos, false), pos);
    }
    private BlockPlaceContext(World level, @Nullable EntityPlayer player, EnumHand hand, ItemStack stack, BlockHitResult hit, BlockPos at) { super(level, player, hand, stack, hit); this.at = at; }
    @Override public BlockPos getClickedPos() { return at; }
}
