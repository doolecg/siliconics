package dev.siliconics.neoforge.compat;

import xfacthd.framedblocks.api.block.FramedProperties;
import xfacthd.framedblocks.api.block.blockentity.FramedBlockEntity;
import xfacthd.framedblocks.api.camo.CamoContainerHelper;
import xfacthd.framedblocks.api.util.CamoList;
import xfacthd.framedblocks.api.component.FrameConfig;
import xfacthd.framedblocks.common.FBContent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;

public final class FramedCover {
    private FramedCover() {}

    public static BlockState apply(Level level, BlockEntity entity, ItemStack stack) {
        BlockState state = entity.getBlockState();
        if (!(entity instanceof FramedBlockEntity framed)) return state;
        var camo = stack.getOrDefault(FBContent.DC_TYPE_CAMO_LIST.get(), CamoList.EMPTY).getCamo(0);
        var config = stack.getOrDefault(FBContent.DC_TYPE_FRAME_CONFIG.get(), FrameConfig.DEFAULT);
        // Applying the item components directly would change the block in the world.
        var out = new CompoundTag();
        out.put(FramedBlockEntity.CAMO_NBT_KEY, CamoContainerHelper.writeToDisk(camo));
        out.putBoolean("glowing", config.glowing());
        out.putBoolean("reinforced", config.reinforced());
        framed.loadWithComponents(out, level.registryAccess());
        return state.trySetValue(FramedProperties.SOLID, framed.getCamo().getContent().isSolid(level, entity.getBlockPos()));
    }

    public static ModelData modelData(BlockEntity entity) {
        return entity instanceof FramedBlockEntity framed ? framed.getModelData(false) : entity.getModelData();
    }
}
