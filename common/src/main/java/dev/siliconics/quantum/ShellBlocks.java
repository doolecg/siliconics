package dev.siliconics.quantum;

import dev.siliconics.Text;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.core.security.Right;
import dev.siliconics.whole.CoreEntity;
import dev.siliconics.whole.Glow;
import dev.siliconics.whole.PieceEntity;
import dev.siliconics.mc.EntityBlock;
import dev.siliconics.whole.Structure;
import dev.siliconics.mc.BaseBlock;
import dev.siliconics.mc.BlockEntityType;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.BlockProperties;
import dev.siliconics.mc.ItemInteractionResult;
import dev.siliconics.mc.ItemUtils;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.StateDefinition;
import dev.siliconics.mc.States;
import dev.siliconics.mc.TransparentBlock;
import java.util.Set;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.tileentity.TileEntity;
import java.util.function.Supplier;
import net.minecraft.block.Block;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/** What the shell of a quantum computer is made of. Every one of them opens the screen of the whole. */
public final class ShellBlocks {
    private ShellBlocks() {}

    /** Whether a cryostat or its capacitor stands in a whole computer and shows a piece of that. */
    public static final PropertyBool FORMED = PropertyBool.create("formed");
    /** The part of a pane in a reactor. It shows nothing, because the frames over and under it show its place. */
    public static final int HIDDEN = 43;
    /** The place of a casing or a pane in a whole shell, counted from 1 as {@link Frame#shell} does, or 0 while it stands alone. */
    public static final PropertyInteger PART = PropertyInteger.create("part", 0, HIDDEN);

    /** Opens the computer, or says what it still needs. */
    private static EnumActionResult use(World level, BlockPos pos, EntityPlayer player) {
        if (!(player instanceof EntityPlayerMP p)) return EnumActionResult.SUCCESS;
        Cryostat c = Frame.near(level, pos);
        if (c == null && Structure.near(level, pos) instanceof CoreEntity whole) whole.use(p);
        else if (c == null) Players.displayClientMessage(p, Text.of("frame.no_cryostat"), true);
        else if (c.fault() instanceof Frame.Fault f) Players.displayClientMessage(p, f.text(), true);
        else c.open(p);
        return EnumActionResult.SUCCESS;
    }

    /** While the shell is open a held block is placed against it, since that is how it gets built. */
    private static ItemInteractionResult hold(ItemStack stack, IBlockState state, World level, BlockPos pos, EntityPlayer player, EnumHand hand) {
        IBlockState at = state.getActualState(level, pos);
        boolean formed = States.hasProperty(at, PART) ? at.getValue(PART) != 0 : at.getValue(MachineBlock.LIT);
        return !formed && stack.getItem() instanceof ItemBlock ? ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION : pour(stack, level, pos, player, hand);
    }

    /** A held bucket of water goes into the cooling tank of the computer. */
    private static ItemInteractionResult pour(ItemStack stack, World level, BlockPos pos, EntityPlayer player, EnumHand hand) {
        if (Cryostat.holdsWater(stack) == null) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!(player instanceof EntityPlayerMP p)) return ItemInteractionResult.SUCCESS;
        Cryostat c = Frame.near(level, pos);
        if (c == null || !c.formed()) { use(level, pos, player); return ItemInteractionResult.SUCCESS; }
        if (!c.allows(p, Right.MANAGE)) { Players.displayClientMessage(p, Text.of("refused.manage"), true); return ItemInteractionResult.SUCCESS; }
        ItemStack left = c.pour(stack);
        if (left == null) Players.displayClientMessage(p, Text.of("quantum.coolant_full"), true);
        else player.setHeldItem(hand, ItemUtils.createFilledResult(stack, player, left));
        return ItemInteractionResult.SUCCESS;
    }

    public static final class Casing extends BaseBlock implements EntityBlock {
        Casing(BlockProperties properties) { super(properties); registerDefaultState(getDefaultState().withProperty(PART, 0).withProperty(MachineBlock.LIT, false).withProperty(Glow.WARN, false)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, IBlockState> b) { b.add(PART, MachineBlock.LIT, Glow.WARN); }
        @Override protected Set<IProperty<?>> shown() { return Set.of(PART, MachineBlock.LIT, Glow.WARN); }
        @Override public TileEntity newBlockEntity(BlockPos pos, IBlockState state) { return new PieceEntity(pos); }
        @Override protected void onPlace(IBlockState state, World level, BlockPos pos, IBlockState old, boolean moved) { if (!States.is(old, this)) Frame.changed(level, pos); }
        @Override protected void onRemove(IBlockState state, World level, BlockPos pos, IBlockState now, boolean moved) {
            if (!States.is(state, now.getBlock()) && level instanceof WorldServer server) Frame.changed(server, pos);
        }
        @Override protected ItemInteractionResult useItemOn(ItemStack stack, IBlockState state, World level, BlockPos pos, EntityPlayer player, EnumHand hand, BlockHitResult hit) { return hold(stack, state, level, pos, player, hand); }
        @Override protected EnumActionResult useWithoutItem(IBlockState state, World level, BlockPos pos, EntityPlayer player, BlockHitResult hit) { return use(level, pos, player); }
    }

    public static final class Glass extends TransparentBlock implements EntityBlock {
        Glass(BlockProperties properties) { super(properties); registerDefaultState(getDefaultState().withProperty(PART, 0).withProperty(MachineBlock.LIT, false).withProperty(Glow.WARN, false)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, IBlockState> b) { b.add(PART, MachineBlock.LIT, Glow.WARN); }
        @Override protected Set<IProperty<?>> shown() { return Set.of(PART, MachineBlock.LIT, Glow.WARN); }
        @Override public TileEntity newBlockEntity(BlockPos pos, IBlockState state) { return new PieceEntity(pos); }
        @Override protected void onPlace(IBlockState state, World level, BlockPos pos, IBlockState old, boolean moved) {
            if (!States.is(old, this)) { Frame.changed(level, pos); Structure.changed(level, pos); }
        }
        @Override protected void onRemove(IBlockState state, World level, BlockPos pos, IBlockState now, boolean moved) {
            if (!States.is(state, now.getBlock()) && level instanceof WorldServer server) { Frame.changed(server, pos); Structure.changed(server, pos); }
        }
        @Override protected ItemInteractionResult useItemOn(ItemStack stack, IBlockState state, World level, BlockPos pos, EntityPlayer player, EnumHand hand, BlockHitResult hit) { return hold(stack, state, level, pos, player, hand); }
        @Override protected EnumActionResult useWithoutItem(IBlockState state, World level, BlockPos pos, EntityPlayer player, BlockHitResult hit) { return use(level, pos, player); }
    }

    public static final class Port extends MachineBlock {
        Port(BlockProperties properties, Supplier<? extends BlockEntityType<?>> type) { super(properties, type, null); }
        @Override protected ItemInteractionResult useItemOn(ItemStack stack, IBlockState state, World level, BlockPos pos, EntityPlayer player, EnumHand hand, BlockHitResult hit) { return hold(stack, state, level, pos, player, hand); }
        @Override protected EnumActionResult useWithoutItem(IBlockState state, World level, BlockPos pos, EntityPlayer player, BlockHitResult hit) { return use(level, pos, player); }
    }
}
