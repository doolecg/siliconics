package dev.siliconics.world;

import dev.siliconics.Reg;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.mc.BaseBlock;
import dev.siliconics.mc.BlockPlaceContext;
import dev.siliconics.mc.BlockProperties;
import dev.siliconics.mc.HorizontalDirectionalBlock;
import dev.siliconics.mc.StateDefinition;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.init.Enchantments;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.loot.LootContext;
import org.jspecify.annotations.Nullable;

/**
 * The wreckage that only ruins hold. What it drops, the ruins themselves and their chests are data.
 */
public final class Ruins {
    public static final Reg.Entry<Block> RUINED_CASING = Reg.block("ruined_casing", Casing::new, MachineBlock::steel);
    public static final Reg.Entry<Wreck> RUINED_RACK = Reg.block("ruined_rack", Wreck::new, MachineBlock::steel);
    public static final Reg.Entry<Wreck> CRACKED_SCREEN = Reg.block("cracked_screen", Wreck::new, MachineBlock::steel);

    private Ruins() {}

    public static void register() {}

    /** Silk touch lifts such a block whole. Anything else breaks it into scrap, which its loot table names. */
    private static List<ItemStack> scrap(Block block, WorldServer level, ItemStack tool) {
        if (EnchantmentHelper.getEnchantmentLevel(Enchantments.SILK_TOUCH, tool) > 0) return List.of(new ItemStack(block));
        ResourceLocation id = block.getRegistryName();
        return level.getLootTableManager().getLootTableFromLocation(new ResourceLocation(id.getNamespace(), "blocks/" + id.getPath())).generateLootForPools(level.rand, new LootContext.Builder(level).build());
    }

    public static final class Casing extends BaseBlock {
        public Casing(BlockProperties properties) { super(properties); }
        @Override protected List<ItemStack> drops(IBlockState state, WorldServer level, BlockPos pos, @Nullable TileEntity entity, @Nullable Entity by, ItemStack tool) { return scrap(this, level, tool); }
    }

    /** A dead machine that still has a front. */
    public static final class Wreck extends HorizontalDirectionalBlock {
        public Wreck(BlockProperties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().withProperty(FACING, EnumFacing.NORTH));
        }

        @Override protected List<ItemStack> drops(IBlockState state, WorldServer level, BlockPos pos, @Nullable TileEntity entity, @Nullable Entity by, ItemStack tool) { return scrap(this, level, tool); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, IBlockState> b) { b.add(FACING); }
        @Override public IBlockState getStateForPlacement(BlockPlaceContext c) { return getDefaultState().withProperty(FACING, c.getHorizontalDirection().getOpposite()); }
    }
}
