package dev.siliconics.mc;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jspecify.annotations.Nullable;

/** An item used on a block. */
public class UseOnContext {
    private final World level;
    private final @Nullable EntityPlayer player;
    private final EnumHand hand;
    private final ItemStack stack;
    protected final BlockHitResult hit;
    public UseOnContext(World level, @Nullable EntityPlayer player, EnumHand hand, ItemStack stack, BlockHitResult hit) { this.level = level; this.player = player; this.hand = hand; this.stack = stack; this.hit = hit; }
    public BlockPos getClickedPos() { return hit.getBlockPos(); }
    public EnumFacing getClickedFace() { return hit.getDirection(); }
    public Vec3d getClickLocation() { return hit.getLocation(); }
    public World getLevel() { return level; }
    public @Nullable EntityPlayer getPlayer() { return player; }
    public EnumHand getHand() { return hand; }
    public ItemStack getItemInHand() { return stack; }
    public EnumFacing getHorizontalDirection() { return player == null ? EnumFacing.NORTH : player.getHorizontalFacing(); }
    public boolean isSecondaryUseActive() { return player != null && player.isSneaking(); }
}
