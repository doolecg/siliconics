package dev.siliconics.whole;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.mc.BlockEntityType;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.BlockProperties;
import dev.siliconics.mc.CollisionContext;
import dev.siliconics.mc.ItemInteractionResult;
import dev.siliconics.mc.Shapes;
import dev.siliconics.mc.StateDefinition;
import dev.siliconics.mc.VoxelShape;
import dev.siliconics.quantum.ShellBlocks;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/** The block a structure is built round. It shows its piece of the model while the structure is whole, and is lit while that runs. */
public final class CoreBlock extends MachineBlock {
    public final Structure structure;
    private final VoxelShape[] shapes = new VoxelShape[4];

    CoreBlock(BlockProperties properties, Structure structure, Supplier<? extends BlockEntityType<?>> type) {
        super(properties, type, null);
        this.structure = structure;
        registerDefaultState(getDefaultState().withProperty(ShellBlocks.FORMED, false).withProperty(Glow.WARN, false));
        for (int q = 0; q < 4; q++) shapes[q] = FrameBlock.shape(structure.plan.core(), q);
    }

    @Override protected Set<IProperty<?>> shown() { return Set.of(ShellBlocks.FORMED, Glow.WARN); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, IBlockState> b) { super.createBlockStateDefinition(b); b.add(ShellBlocks.FORMED, Glow.WARN); }

    /** The structure is built against it, so a held block is placed and does not ask what is missing. */
    @Override protected ItemInteractionResult useItemOn(ItemStack stack, IBlockState state, World level, BlockPos pos, EntityPlayer player, EnumHand hand, BlockHitResult hit) {
        if (player instanceof EntityPlayerMP p && level.getTileEntity(pos) instanceof CoreEntity c && c.take(p, stack)) return ItemInteractionResult.SUCCESS;
        return stack.getItem() instanceof ItemBlock ? ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION : super.useItemOn(stack, state, level, pos, player, hand, hit);
    }
    @Override protected EnumActionResult useWithoutItem(IBlockState state, World level, BlockPos pos, EntityPlayer player, BlockHitResult hit) {
        if (player instanceof EntityPlayerMP p && level.getTileEntity(pos) instanceof CoreEntity c) c.use(p);
        return EnumActionResult.SUCCESS;
    }

    @Override protected VoxelShape getShape(IBlockState state, IBlockAccess level, BlockPos pos, CollisionContext context) {
        IBlockState at = state.getActualState(level, pos);
        return at.getValue(ShellBlocks.FORMED) ? shapes[Structure.quarters(at.getValue(FACING))] : Shapes.block();
    }
}
